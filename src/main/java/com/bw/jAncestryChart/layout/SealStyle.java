package com.bw.jAncestryChart.layout;

import static com.bw.jAncestryChart.I18n.tr;

import java.util.Locale;

/**
 * How a marriage seal shows its text (the date). A seal without text shows only the rings and looks the same in
 * both styles. The layout reserves the seal's room from these sizes, the renderer draws into it.
 */
public enum SealStyle {
    /** The rings and the text beside them, in one line: a flat pill, wide with a full date. */
    ONE_LINE,
    /** The rings above, the text below in a smaller font: a medal, narrower but taller. */
    TWO_LINES;

    /** Height of a seal with only the rings (and of a one-line seal). */
    public static final double HEIGHT = 17;
    /** Height of a two-line seal. */
    public static final double TALL_HEIGHT = 28;
    /** Width of a seal with only the rings. */
    public static final double RINGS = 26;
    /** One-line seal: the room before the text (with the rings) and after it. */
    public static final double BEFORE_TEXT = 23;
    public static final double AFTER_TEXT = 8;
    /** Two-line seal: the room left and right of the text. */
    public static final double BESIDE_TEXT = 7;
    /** How much wider the rings of a divorce are: they stand apart, a bar between them ("O | O"). */
    public static final double DIVORCE_EXTRA = 13;

    public static SealStyle parse(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        for (SealStyle s : values()) {
            if (!t.isEmpty() && s.name().toLowerCase(Locale.ROOT).startsWith(t)) {
                return s;
            }
        }
        throw new IllegalArgumentException(tr("cli.unknownSeal", text));
    }

    /** Width of a seal of a marriage (not divorced) showing the given text (empty: rings only). */
    public double width(String text) {
        return width(text, false);
    }

    /**
     * Width of a seal showing the given text (empty: rings only), as the renderer draws it; the rings of a divorce
     * take {@link #DIVORCE_EXTRA} more room.
     */
    public double width(String text, boolean divorced) {
        double rings = RINGS + (divorced ? DIVORCE_EXTRA : 0);
        if (text.isEmpty()) {
            return rings;
        }
        Fonts fonts = Fonts.get();
        return this == ONE_LINE ? rings - RINGS + BEFORE_TEXT + 4 + fonts.width(fonts.seal, text) + AFTER_TEXT
                : Math.max(rings, fonts.width(fonts.sealSmall, text) + 2 * BESIDE_TEXT);
    }

    /** Height of a seal showing the given text (empty: rings only). */
    public double height(String text) {
        return this == TWO_LINES && !text.isEmpty() ? TALL_HEIGHT : HEIGHT;
    }

    /** Height of the tallest seal of this style. */
    public double tallest() {
        return this == TWO_LINES ? TALL_HEIGHT : HEIGHT;
    }

    @Override
    public String toString() {
        return tr("sealStyle." + name());
    }
}
