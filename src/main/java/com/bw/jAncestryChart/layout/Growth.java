package com.bw.jAncestryChart.layout;

/**
 * How naturally the wood of the {@link LineStyle#TRUNK trunk} style grows. Every value runs from 0 (off) to
 * 1 (strong). All irregularities are derived from the people's ids, so a chart always looks the same, and
 * they fade out where pieces of wood meet, so the tree stays continuous.
 *
 * @param sway         a gentle, irregular sideways wave along the branches
 * @param irregularity small changes of the thickness along the branches
 * @param collar       the swelling where a thinner bough leaves the trunk ("branch collar")
 * @param foliage      twigs with leaves where the tree ends (0: the wood ends inside the outermost boxes)
 * @param shoots       small shoots with leaves growing from the wood into free space (0: none)
 */
public record Growth(double sway, double irregularity, double collar, double foliage, double shoots) {

    public static final double DEFAULT_SWAY = 0.5;
    public static final double DEFAULT_IRREGULARITY = 0.4;
    public static final double DEFAULT_COLLAR = 0.5;
    public static final double DEFAULT_FOLIAGE = 0.6;
    public static final double DEFAULT_SHOOTS = 0.5;

    public Growth {
        sway = clamp(sway, DEFAULT_SWAY);
        irregularity = clamp(irregularity, DEFAULT_IRREGULARITY);
        collar = clamp(collar, DEFAULT_COLLAR);
        foliage = clamp(foliage, DEFAULT_FOLIAGE);
        shoots = clamp(shoots, DEFAULT_SHOOTS);
    }

    /** With the usual shoots. */
    public Growth(double sway, double irregularity, double collar, double foliage) {
        this(sway, irregularity, collar, foliage, DEFAULT_SHOOTS);
    }

    /** With the usual foliage. */
    public Growth(double sway, double irregularity, double collar) {
        this(sway, irregularity, collar, DEFAULT_FOLIAGE, DEFAULT_SHOOTS);
    }

    public static Growth defaults() {
        return new Growth(DEFAULT_SWAY, DEFAULT_IRREGULARITY, DEFAULT_COLLAR, DEFAULT_FOLIAGE, DEFAULT_SHOOTS);
    }

    /** Perfectly regular wood, without crowns and shoots. */
    public static Growth none() {
        return new Growth(0, 0, 0, 0, 0);
    }

    private static double clamp(double value, double fallback) {
        return Double.isNaN(value) ? fallback : Math.max(0, Math.min(1, value));
    }
}
