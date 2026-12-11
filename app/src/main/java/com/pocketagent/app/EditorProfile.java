package com.pocketagent.app;

import java.io.IOException;
import org.json.JSONObject;

final class EditorProfile {
    static final EditorProfile STANDARD = new EditorProfile("standard", "Standard", 14, false, true);

    final String id;
    final String name;
    final int fontSize;
    final boolean wrap;
    final boolean syntax;

    private EditorProfile(String id, String name, int fontSize, boolean wrap, boolean syntax) {
        this.id = id;
        this.name = name;
        this.fontSize = fontSize;
        this.wrap = wrap;
        this.syntax = syntax;
    }

    static EditorProfile parse(JSONObject source) throws Exception {
        String id = source.getString("id");
        String name = source.getString("name").trim();
        int fontSize = source.optInt("fontSize", 14);
        if (!id.matches("[a-z][a-z0-9-]{0,39}") || name.isEmpty() || name.length() > 64
                || fontSize < 12 || fontSize > 22) throw new IOException("Invalid editor profile");
        return new EditorProfile(id, name, fontSize, source.optBoolean("wrap"), source.optBoolean("syntax", true));
    }

    JSONObject json() throws Exception {
        return new JSONObject().put("id", id).put("name", name).put("fontSize", fontSize)
                .put("wrap", wrap).put("syntax", syntax);
    }
}
