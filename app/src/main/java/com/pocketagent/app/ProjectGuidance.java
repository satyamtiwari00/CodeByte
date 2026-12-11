package com.pocketagent.app;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Root-only, project-local Markdown. These files are model context, not permissions. */
final class ProjectGuidance {
    static final String PRIMARY = "AGENTS.md";
    static final String LEGACY = "SKILL.md";
    static final int MAX_CHARS = 4_000;

    private ProjectGuidance() {}

    static boolean isGuidancePath(String path) {
        return PRIMARY.equals(path) || LEGACY.equals(path);
    }

    static Path pathFor(File workspace, String name) throws IOException {
        if (!isGuidancePath(name)) throw new IOException("Invalid project guidance filename");
        Path root = workspace.toPath();
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Workspace is not a local directory");
        Path target = root.resolve(name);
        if (Files.isSymbolicLink(target)) throw new IOException("Project guidance cannot be a symbolic link");
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                && !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Project guidance must be a regular file");
        return target;
    }

    static String load(File workspace) {
        StringBuilder result = new StringBuilder();
        append(result, workspace, PRIMARY);
        append(result, workspace, LEGACY);
        return result.toString();
    }

    private static void append(StringBuilder result, File workspace, String name) {
        try {
            Path path = pathFor(workspace, name);
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return;
            try (BufferedReader reader = new BufferedReader(Channels.newReader(
                    Files.newByteChannel(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS),
                    StandardCharsets.UTF_8.newDecoder(), -1))) {
                char[] prefix = new char[MAX_CHARS];
                int used = 0;
                while (used < prefix.length) {
                    int count = reader.read(prefix, used, prefix.length - used);
                    if (count < 0) break;
                    used += count;
                }
                boolean clipped = used == prefix.length && reader.read() >= 0;
                if (used > 0 && Character.isHighSurrogate(prefix[used - 1])) used--;
                String guidance = new String(prefix, 0, used);
                if (guidance.trim().isEmpty()) return;
                result.append("Project guidance (").append(name).append("):\n")
                        .append(guidance).append('\n');
                if (clipped) result.append("[Project guidance truncated]\n");
            }
        } catch (IOException ignored) {
            // Invalid or inaccessible guidance must not prevent the rest of the workspace from loading.
        }
    }
}
