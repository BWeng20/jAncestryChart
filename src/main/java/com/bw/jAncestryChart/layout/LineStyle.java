package com.bw.jAncestryChart.layout;

import java.util.Locale;

/**
 * How parents and children are connected. The style also decides where married ancestors stand,
 * because curves only show if the lines have something to bend around.
 */
public enum LineStyle {
    /** Ancestors: parents stand right above their child, so the lines are straight. */
    STRAIGHT("Straight"),
    /** Married parents always stand close together; right-angled lines bend to reach them. */
    BENT("Bent"),
    /** Like {@link #BENT}, but the lines are smooth, tree-like branches. */
    CURVED("Curved"),
    /**
     * Like {@link #BENT}, but the links are wood: every bough is a trunk grown along its own spline from the
     * child to the parent; the boughs of a child share their trunk and part gradually, and they get thinner
     * towards the outer generations (see {@link WoodenTree} and {@link TrunkShapes}).
     */
    TRUNK("Trunk");

    private final String label;

    LineStyle(String label) {
        this.label = label;
    }

    /** {@code true} if parents stand right above their child (otherwise married parents always touch). */
    public boolean parentsAboveChild() {
        return this == STRAIGHT;
    }

    /** {@code true} if the connections are drawn as curves instead of right-angled lines. */
    public boolean curved() {
        return this == CURVED;
    }

    /** {@code true} if the links are closed branch outlines (to be filled) instead of lines. */
    public boolean filled() {
        return this == TRUNK;
    }

    public static LineStyle parse(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        for (LineStyle s : values()) {
            if (!t.isEmpty() && s.name().toLowerCase(Locale.ROOT).startsWith(t)) {
                return s;
            }
        }
        throw new IllegalArgumentException("Unknown line style '" + text + "' (use straight, bent, curved or trunk)");
    }

    @Override
    public String toString() {
        return label;
    }
}
