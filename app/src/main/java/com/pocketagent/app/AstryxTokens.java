package com.pocketagent.app;

// Semantic roles adapted to native Android from Meta Astryx Neutral (MIT).
final class AstryxTokens {
    static final int CONTROL_RADIUS = 12;
    static final int PANEL_RADIUS = 18;
    static final int TOUCH = 48;

    static final AstryxTokens DARK = new AstryxTokens(true,
            0xff131714, 0xff1d241f, 0xff343e36, 0xfff2f5ef, 0xffb9c6ba, 0xffc4efbd,
            0xff14291b, 0xff304737, 0xff111612, 0xffa7bca8, 0xffffb183, 0xffe7b6ff);
    static final AstryxTokens LIGHT = new AstryxTokens(false,
            0xfff7f8f4, 0xffffffff, 0xffd7e1d6, 0xff18231b, 0xff546659, 0xff235d41,
            0xffffffff, 0xffd9ecdb, 0xffedf2eb, 0xff506659, 0xff8a4524, 0xff763886);

    final boolean dark;
    final int canvas, surface, border, text, muted, accent, onAccent, selected, code, comment, number, keyword;

    private AstryxTokens(boolean dark, int canvas, int surface, int border, int text, int muted,
                         int accent, int onAccent, int selected, int code, int comment, int number, int keyword) {
        this.dark = dark;
        this.canvas = canvas;
        this.surface = surface;
        this.border = border;
        this.text = text;
        this.muted = muted;
        this.accent = accent;
        this.onAccent = onAccent;
        this.selected = selected;
        this.code = code;
        this.comment = comment;
        this.number = number;
        this.keyword = keyword;
    }

    static AstryxTokens resolve(String preference, boolean systemDark) {
        return "Dark".equals(preference) || ("System".equals(preference) && systemDark) ? DARK : LIGHT;
    }
}
