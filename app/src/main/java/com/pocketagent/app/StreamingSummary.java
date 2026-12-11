package com.pocketagent.app;

/** Reads only the initial top-level summary string, not the model's raw JSON or actions. */
final class StreamingSummary {
    private static final int MAX_PREFIX = 30_000;
    private static final int MAX_PREVIEW = 4_000;
    private static final String KEY = "\"summary\"";

    static String preview(CharSequence raw) {
        int limit = Math.min(raw.length(), MAX_PREFIX);
        int start = afterWhitespace(raw, 0, limit);
        if (startsAt(raw, start, limit, "```json")) {
            start = afterWhitespace(raw, start + 7, limit);
        } else if (startsAt(raw, start, limit, "```\n")) {
            start = afterWhitespace(raw, start + 4, limit);
        } else if (startsAt(raw, start, limit, "```\r\n")) {
            start = afterWhitespace(raw, start + 5, limit);
        }
        if (!startsAt(raw, start, limit, "{")) return "";
        int key = afterWhitespace(raw, start + 1, limit);
        if (!startsAt(raw, key, limit, KEY)) return "";
        int colon = afterWhitespace(raw, key + KEY.length(), limit);
        if (!startsAt(raw, colon, limit, ":")) return "";
        int opening = afterWhitespace(raw, colon + 1, limit);
        if (!startsAt(raw, opening, limit, "\"")) return "";

        StringBuilder decoded = new StringBuilder();
        for (int i = opening + 1; i < limit; i++) {
            char next = raw.charAt(i);
            if (next == '"') break; // Never read later fields.
            if (next < ' ') return "";
            if (next == '\\') {
                if (++i == limit) break;
                next = raw.charAt(i);
                switch (next) {
                    case '"': case '\\': case '/': break;
                    case 'n': next = '\n'; break;
                    case 'r': next = '\r'; break;
                    case 't': next = '\t'; break;
                    case 'b': case 'f': next = ' '; break;
                    case 'u':
                        if (limit - i <= 4) return visible(decoded);
                        int code = 0;
                        for (int digits = 0; digits < 4; digits++) {
                            int hex = Character.digit(raw.charAt(++i), 16);
                            if (hex < 0) return "";
                            code = (code << 4) | hex;
                        }
                        next = (char) code;
                        break;
                    default: return "";
                }
            }
            if (Character.isLowSurrogate(next)
                    && (decoded.length() == 0 || !Character.isHighSurrogate(decoded.charAt(decoded.length() - 1)))) return "";
            if (decoded.length() > 0 && Character.isHighSurrogate(decoded.charAt(decoded.length() - 1))
                    && !Character.isLowSurrogate(next)) return "";
            decoded.append(next);
            if (decoded.length() == MAX_PREVIEW) return visible(decoded) + "…";
        }
        return visible(decoded);
    }

    private static String visible(StringBuilder out) {
        if (out.length() > 0 && Character.isHighSurrogate(out.charAt(out.length() - 1))) {
            out.setLength(out.length() - 1);
        }
        return out.toString();
    }

    private static int afterWhitespace(CharSequence raw, int start, int limit) {
        while (start < limit && Character.isWhitespace(raw.charAt(start))) start++;
        return start;
    }

    private static boolean startsAt(CharSequence raw, int start, int limit, String expected) {
        if (limit - start < expected.length()) return false;
        for (int i = 0; i < expected.length(); i++) if (raw.charAt(start + i) != expected.charAt(i)) return false;
        return true;
    }

    private StreamingSummary() {}
}
