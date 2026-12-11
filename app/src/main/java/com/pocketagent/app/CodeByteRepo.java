package com.pocketagent.app;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONObject;

final class CodeByteRepo {
    static final String OWNER = "satyamtiwari00";
    static final String REPO = "CodeByte";
    static final String CONNECTOR = "CodeByte GitHub (read only)";
    static final String MCP = "https://api.githubcopilot.com/mcp/x/all/readonly";
    static final String ZIP = "https://codeload.github.com/satyamtiwari00/CodeByte/zip/refs/heads/main";
    static final String PROJECT = "codebyte-source";
    static final String TOOL_HEADER = "get_file_contents,list_branches,list_commits,list_pull_requests,list_issues";
    private static final Set<String> TOOLS = new java.util.HashSet<>(java.util.Arrays.asList(TOOL_HEADER.split(",")));

    static boolean allowedTool(String name) {
        return TOOLS.contains(name);
    }

    static void checkCall(String name, JSONObject arguments) throws IOException {
        if (!allowedTool(name) || !(arguments.opt("owner") instanceof String)
                || !(arguments.opt("repo") instanceof String)
                || !OWNER.equalsIgnoreCase(arguments.optString("owner"))
                || !REPO.equalsIgnoreCase(arguments.optString("repo"))) {
            throw new IOException("This connector permits only supported read tools on " + OWNER + "/" + REPO);
        }
    }

    static JSONObject example(String name) throws Exception {
        JSONObject args = new JSONObject().put("owner", OWNER).put("repo", REPO);
        if (name.equals("get_file_contents")) args.put("path", "README.md");
        return args;
    }

    static void extract(InputStream input, File staging, ApiTransport.RequestGroup group) throws Exception {
        Path base = staging.toPath().toAbsolutePath().normalize();
        long total = 0;
        int count = 0;
        String root = null;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(input)) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; zip.closeEntry()) {
                group.check();
                if (++count > 200) throw new IOException("Repository ZIP has too many entries");
                String name = entry.getName();
                if (name.endsWith("/")) name = name.substring(0, name.length() - 1);
                String[] pieces = name.split("/", -1);
                for (String piece : pieces) {
                    if (piece.isEmpty() || piece.equals(".") || piece.equals("..")
                            || piece.equalsIgnoreCase(".git") || piece.contains("\\") || piece.contains(":")
                            || piece.matches("(?s).*[\\p{Cntrl}].*")) {
                        throw new IOException("Unsafe path in repository ZIP");
                    }
                }
                if (root == null) root = pieces[0];
                if (!pieces[0].equals(root)) throw new IOException("Unexpected archive root");
                if (pieces.length == 1) {
                    if (!entry.isDirectory() || zip.read() != -1) throw new IOException("Unexpected root file in repository ZIP");
                    continue;
                }
                Path dest = base.resolve(name.substring(root.length() + 1)).normalize();
                if (!dest.startsWith(base) || dest.equals(base)) throw new IOException("Unsafe archive path");
                if (entry.isDirectory()) {
                    if (zip.read() != -1) throw new IOException("Invalid directory entry");
                    Files.createDirectories(dest);
                    continue;
                }
                Files.createDirectories(dest.getParent());
                long fileBytes = 0;
                try (OutputStream output = Files.newOutputStream(dest, StandardOpenOption.CREATE_NEW)) {
                    for (int read; (read = zip.read(buffer)) != -1;) {
                        group.check();
                        fileBytes += read;
                        total += read;
                        if (fileBytes > 250_000 || total > 4_000_000) {
                            throw new IOException("Repository ZIP exceeds the import size limit");
                        }
                        output.write(buffer, 0, read);
                    }
                }
            }
        }
        if (!Files.isRegularFile(base.resolve("README.md"))
                || !Files.isRegularFile(base.resolve("app/build.gradle"))) {
            throw new IOException("The download was not a CodeByte source ZIP");
        }
    }

    static void discard(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) discard(child);
        file.delete();
    }

    private CodeByteRepo() {}
}
