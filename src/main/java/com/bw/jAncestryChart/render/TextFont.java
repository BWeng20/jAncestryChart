package com.bw.jAncestryChart.render;

import java.awt.Font;

/**
 * Size and style of one kind of text in the boxes (the given names, the surname, the dates); the font family stays
 * the chart's own.
 *
 * @param size  in points, from {@value #MIN_SIZE} to {@value #MAX_SIZE}
 * @param style normal, bold, italic or both
 */
public record TextFont(double size, FontStyle style) {

    public static final double MIN_SIZE = 6;
    public static final double MAX_SIZE = 30;
    /** The usual fonts: the given names small, the surname large and bold, the dates small. */
    public static final TextFont GIVEN = new TextFont(11, FontStyle.NORMAL);
    public static final TextFont SURNAME = new TextFont(15, FontStyle.BOLD);
    public static final TextFont DATES = new TextFont(10.5, FontStyle.NORMAL);

    public TextFont {
        size = Double.isNaN(size) ? 11 : Math.max(MIN_SIZE, Math.min(MAX_SIZE, size));
        style = style == null ? FontStyle.NORMAL : style;
    }

    /** {@code family} (a font of the chart) in this size and style. */
    Font of(Font family) {
        return family.deriveFont(style.awt(), (float) size);
    }
}
