package com.pocketagent.app;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

public class ProjectGuidanceTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void loadsBothRootGuidesInOrderButDoesNotReadOtherProjects() throws IOException {
        File project = temporary.newFolder("project");
        Path root = project.toPath();
        Path other = temporary.newFolder("other").toPath();
        Path nested = Files.createDirectory(root.resolve("src"));
        writeUtf8(root.resolve("AGENTS.md"), "Primary");
        writeUtf8(root.resolve("SKILL.md"), "Legacy");
        writeUtf8(nested.resolve("AGENTS.md"), "Nested");
        writeUtf8(other.resolve("AGENTS.md"), "Other");
        assertEquals("Project guidance (AGENTS.md):\nPrimary\n"
                + "Project guidance (SKILL.md):\nLegacy\n", ProjectGuidance.load(project));
    }

    @Test public void doesNotReadLinksOrDirectoryAsGuidance() throws IOException {
        File project = temporary.newFolder("project");
        Path outside = writeUtf8(temporary.newFile("outside.md").toPath(), "Private marker");
        Files.createSymbolicLink(project.toPath().resolve("AGENTS.md"), outside);
        Files.createDirectory(project.toPath().resolve("SKILL.md"));
        assertEquals("", ProjectGuidance.load(project));
        assertThrows(IOException.class, () -> ProjectGuidance.pathFor(project, "AGENTS.md"));
        assertThrows(IOException.class, () -> ProjectGuidance.pathFor(project, "SKILL.md"));
    }

    @Test public void rejectsSymlinkWorkspaceAndPathTraversal() throws IOException {
        File project = temporary.newFolder("project");
        writeUtf8(project.toPath().resolve("AGENTS.md"), "Private marker");
        Path link = Files.createSymbolicLink(temporary.getRoot().toPath().resolve("link"), project.toPath());
        assertEquals("", ProjectGuidance.load(link.toFile()));
        assertThrows(IOException.class, () -> ProjectGuidance.pathFor(project, "../AGENTS.md"));
        assertEquals(project.toPath().resolve("SKILL.md"), ProjectGuidance.pathFor(project, "SKILL.md"));
    }

    @Test public void largeGuidanceIsClippedWithoutSplittingSurrogatePairOrReplacingLegacy() throws IOException {
        File project = temporary.newFolder("project");
        String prefix = "x".repeat(ProjectGuidance.MAX_CHARS - 1);
        writeUtf8(project.toPath().resolve("AGENTS.md"), prefix + "\uD83D\uDE80\nhidden");
        writeUtf8(project.toPath().resolve("SKILL.md"), "Legacy");
        assertEquals("Project guidance (AGENTS.md):\n" + prefix + "\n[Project guidance truncated]\n"
                + "Project guidance (SKILL.md):\nLegacy\n", ProjectGuidance.load(project));
    }

    @Test public void malformedGuideDoesNotPreventLegacyGuidance() throws IOException {
        File project = temporary.newFolder("project");
        Files.write(project.toPath().resolve("AGENTS.md"), new byte[]{(byte) 0xff});
        writeUtf8(project.toPath().resolve("SKILL.md"), "Legacy");
        assertEquals("Project guidance (SKILL.md):\nLegacy\n", ProjectGuidance.load(project));
    }
    private static Path writeUtf8(Path path, String contents) throws java.io.IOException {
        return Files.write(path, contents.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
