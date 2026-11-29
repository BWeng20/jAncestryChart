package com.bw.jAncestryChart.render;

import static com.bw.jAncestryChart.I18n.tr;

import java.awt.Font;
import java.util.Locale;

/** The style of a text in the boxes. */
public enum FontStyle {
    NORMAL(Font.PLAIN),
    BOLD(Font.BOLD),
    ITALIC(Font.ITALIC),
    BOLD_ITALIC(Font.BOLD | Font.ITALIC);

    private final int awt;

    FontStyle(int awt) {
        this.awt = awt;
    }

    /** The style as {@link Font} knows it. */
    public int awt() {
        return awt;
    }

    /** The style named (case and {@code -} or {@code _} between the words do not matter; {@code plain} is normal). */
    public static FontStyle parse(String text) {
        String t = text.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        if (t.equals("PLAIN")) {
            return NORMAL;
        }
        for (FontStyle s : values()) {
            if (s.name().equals(t)) {
                return s;
            }
        }
        throw new IllegalArgumentException(tr("cli.unknownFontStyle", text));
    }

    @Override
    public String toString() {
        return tr("fontStyle." + name());
    }
}
