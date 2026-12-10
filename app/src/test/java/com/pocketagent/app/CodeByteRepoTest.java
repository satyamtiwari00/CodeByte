package com.pocketagent.app;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.json.JSONObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class CodeByteRepoTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void readOnlyCallsAreRestrictedToCodeByte() throws Exception {
        JSONObject args = CodeByteRepo.example("get_file_contents");
        CodeByteRepo.checkCall("get_file_contents", args);
        assertEquals("README.md", args.getString("path"));
        assertThrows(IOException.class, () -> CodeByteRepo.checkCall("push_files", args));
        assertThrows(IOException.class, () -> CodeByteRepo.checkCall("search_repositories", args));
        assertThrows(IOException.class, () -> CodeByteRepo.checkCall("get_file_contents",
                new JSONObject().put("owner", "another-owner").put("repo", "CodeByte")));
        assertThrows(IOException.class, () -> CodeByteRepo.checkCall("get_file_contents",
                new JSONObject().put("owner", CodeByteRepo.OWNER).put("repo", "Other")));
        assertThrows(IOException.class, () -> CodeByteRepo.checkCall("get_file_contents", new JSONObject()));
    }

    @Test public void scopedClientRejectsCallsBeforeAnyNetworkRequest() throws Exception {
        McpClient client = new McpClient(CodeByteRepo.MCP, "Authorization", "fixture-only",
                new ApiTransport.RequestGroup(), true);
        assertEquals(0, client.prompts().length());
        assertEquals(0, client.resources().length());
        assertThrows(IOException.class, () -> client.call("create_pull_request", CodeByteRepo.example("list_pull_requests")));
        assertThrows(IOException.class, () -> client.readResource("file:///example"));
        assertThrows(IOException.class, () -> client.getPrompt("example", new JSONObject()));
    }

    @Test public void zipImportsSourcePathsWithoutTheArchiveRoot() throws Exception {
        File stage = temp.newFolder();
        CodeByteRepo.extract(zip("CodeByte-main/README.md", "CodeByte-main/app/build.gradle",
                        "CodeByte-main/.github/workflows/build.yml"), stage, new ApiTransport.RequestGroup());
        assertEquals("sample", new String(Files.readAllBytes(new File(stage, "README.md").toPath()),
                StandardCharsets.UTF_8));
        assertTrue(new File(stage, ".github/workflows/build.yml").isFile());
        assertFalse(new File(stage, "CodeByte-main").exists());
    }

    @Test public void rejectsTraversalAndInvalidOrDuplicateSnapshots() throws Exception {
        File stage = temp.newFolder();
        assertThrows(IOException.class, () -> CodeByteRepo.extract(zip("CodeByte-main/../escape.txt"),
                stage, new ApiTransport.RequestGroup()));
        assertFalse(new File(stage.getParentFile(), "escape.txt").exists());
        assertThrows(IOException.class, () -> CodeByteRepo.extract(zip("CodeByte-main/README.md"),
                stage, new ApiTransport.RequestGroup()));
        assertThrows(IOException.class, () -> CodeByteRepo.extract(zip("CodeByte-main/README.md",
                "CodeByte-main/app/build.gradle"), stage, new ApiTransport.RequestGroup()));
    }

    private static ByteArrayInputStream zip(String... entries) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write("sample".getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }
}
