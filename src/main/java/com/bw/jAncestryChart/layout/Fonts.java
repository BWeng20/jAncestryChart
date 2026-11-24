package com.bw.jAncestryChart.layout;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.font.FontRenderContext;
import java.util.Set;

/**
 * The fonts of the chart, with a fallback to logical fonts for characters a font cannot show. The layout measures
 * text with them where its room depends on the text (the marriage seals), the renderer draws with them.
 */
public final class Fonts {

    /** Measures as the renderer draws: antialiased, with fractional metrics. */
    private static final FontRenderContext MEASURE = new FontRenderContext(null, true, true);
    private static volatile Fonts shared;

    public final Font given;
    public final Font surname;
    public final Font years;
    public final Font initials;
    public final Font seal;
    /** The text below the rings on a two-line seal. */
    public final Font sealSmall;

    private final String serif;

    private Fonts() {
        Set<String> families = Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        serif = families.contains("Georgia") ? "Georgia" : Font.SERIF;
        String sans = families.contains("Segoe UI") ? "Segoe UI" : Font.SANS_SERIF;
        given = new Font(sans, Font.PLAIN, 11);
        surname = new Font(serif, Font.BOLD, 15);
        years = new Font(sans, Font.PLAIN, 11).deriveFont(10.5f);
        initials = new Font(serif, Font.BOLD, 16);
        seal = new Font(sans, Font.BOLD, 10);
        sealSmall = seal.deriveFont(9f);
    }

    /** The fonts (looking up the installed fonts once). */
    public static Fonts get() {
        Fonts f = shared;
        if (f == null) {
            synchronized (Fonts.class) {
                f = shared;
                if (f == null) {
                    f = new Fonts();
                    shared = f;
                }
            }
        }
        return f;
    }

    /** {@code font}, or a logical font of the same kind if {@code font} lacks glyphs for {@code text}. */
    public Font forText(Font font, String text) {
        if (font.canDisplayUpTo(text) == -1) {
            return font;
        }
        String logical = font.getFamily().equals(serif) || font.getName().equals(serif) ? Font.SERIF : Font.SANS_SERIF;
        return new Font(logical, font.getStyle(), 12).deriveFont(font.getSize2D());
    }

    /** How wide {@code text} is in {@code font} (or the font standing in for it), as the renderer draws it. */
    public double width(Font font, String text) {
        return text.isEmpty() ? 0 : forText(font, text).getStringBounds(text, MEASURE).getWidth();
    }
}
