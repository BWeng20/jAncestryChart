package com.bw.jAncestryChart.layout;

import static com.bw.jAncestryChart.I18n.tr;

import java.util.Locale;

/**
 * How the generations of a {@link LineStyle#TRUNK trunk} chart are arranged (the other line styles always use
 * {@link #STANDARD}).
 */
public enum ChartShape {
    /** Every generation is a straight row; the rows are stacked. */
    STANDARD,
    /**
     * Every generation is a half-ring around the root person, like a tree crown: the outer generations get more
     * room the further out they are. The boxes turn with their ring, and the wood grows outwards.
     */
    FAN;

    public static ChartShape parse(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        for (ChartShape s : values()) {
            if (!t.isEmpty() && s.name().toLowerCase(Locale.ROOT).startsWith(t)) {
                return s;
            }
        }
        throw new IllegalArgumentException(tr("cli.unknownLayout", text));
    }

    @Override
    public String toString() {
        return tr("shape." + name());
    }
}
