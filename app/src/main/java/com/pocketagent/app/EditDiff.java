package com.pocketagent.app;

/** Bounded, read-only review preview. It never turns preview text into applied edits. */
final class EditDiff {
    private static final int MAX_LINES = 2_000;
    private static final int MAX_CELLS = 180_000;
    private static final int MAX_PREVIEW = 36_000;

    private EditDiff() {}

    /** Returns null if an accurate bounded preview is not possible. */
    static String preview(String before, String after) {
        if (before.equals(after)) return "No text changes.";
        String[] oldLines = lines(before), newLines = lines(after);
        if (oldLines.length > MAX_LINES || newLines.length > MAX_LINES) return null;
        int prefix = 0, oldEnd = oldLines.length, newEnd = newLines.length;
        while (prefix < oldEnd && prefix < newEnd && oldLines[prefix].equals(newLines[prefix])) prefix++;
        while (oldEnd > prefix && newEnd > prefix && oldLines[oldEnd - 1].equals(newLines[newEnd - 1])) {
            oldEnd--; newEnd--;
        }
        int oldCount = oldEnd - prefix, newCount = newEnd - prefix;
        if ((long)(oldCount + 1) * (newCount + 1) > MAX_CELLS) return null;
        int width = newCount + 1;
        int[] lcs = new int[(oldCount + 1) * width];
        for (int i = oldCount - 1; i >= 0; i--) {
            for (int j = newCount - 1; j >= 0; j--) {
                int pos = i * width + j;
                lcs[pos] = oldLines[prefix+i].equals(newLines[prefix+j]) ? 1 + lcs[pos + width + 1]
                        : Math.max(lcs[pos + width], lcs[pos + 1]);
            }
        }
        StringBuilder out = new StringBuilder("− removed   + added   · unchanged\n");
        out.append("From original line ").append(prefix+1).append(" / proposed line ").append(prefix+1).append("\n\n");
        int i = 0, j = 0;
        while (i < oldCount || j < newCount) {
            if (i < oldCount && j < newCount && oldLines[prefix+i].equals(newLines[prefix+j])) {
                if (!append(out, "· ", oldLines[prefix+i])) return null;
                i++; j++;
            } else if (i < oldCount && (j == newCount || lcs[(i+1)*width + j] >= lcs[i*width + j + 1])) {
                if (!append(out, "− ", oldLines[prefix+i++])) return null;
            } else {
                if (!append(out, "+ ", newLines[prefix+j++])) return null;
            }
        }
        return out.toString();
    }

    private static String[] lines(String value) {
        return value.isEmpty() ? new String[0] : value.split("\\n", MAX_LINES + 1);
    }

    private static boolean append(StringBuilder out, String marker, String line) {
        if (out.length() + marker.length() + line.length() + 8 > MAX_PREVIEW) return false;
        // A trailing CR is significant (CRLF vs LF), and invisible without a marker.
        out.append(marker);
        if (line.endsWith("\r")) out.append(line, 0, line.length() - 1).append(" [CR]");
        else if (line.isEmpty()) out.append("[empty]");
        else out.append(line);
        out.append('\n');
        return true;
    }
}
