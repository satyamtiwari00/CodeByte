package com.pocketagent.app;

import org.junit.Test;
import static org.junit.Assert.*;

public class EditDiffTest {
    @Test public void showsEditsWithoutRepeatingUnchangedPrefixOrSuffix() {
        String out = EditDiff.preview("prefix\nold\ninside\nend\nsuffix", "prefix\nnew\ninside\nadd\nsuffix");
        assertTrue(out.contains("original line 2 / proposed line 2"));
        assertTrue(out.contains("− old\n+ new\n· inside\n− end\n+ add\n"));
        assertFalse(out.contains("prefix"));
        assertFalse(out.contains("suffix"));
    }

    @Test public void showsNewFilesAndLineEndingOnlyChanges() {
        assertTrue(EditDiff.preview("", "new").contains("+ new"));
        assertTrue(EditDiff.preview("same", "same\n").contains("+ [empty]"));
        assertTrue(EditDiff.preview("first\r\nsecond", "first\nsecond").contains("− first [CR]"));
        assertEquals("No text changes.", EditDiff.preview("a", "a"));
    }

    @Test public void oversizedComparisonsExplicitlyFallBack() {
        assertNull(EditDiff.preview("", "a".repeat(40_000)));
        assertNull(EditDiff.preview("old\n".repeat(500), "new\n".repeat(500)));
        assertNull(EditDiff.preview("old\n".repeat(3_000), "new"));
    }
}
