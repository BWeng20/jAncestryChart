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
 * @param shoots       how many shoots with leaves grow from the wood into free space (0: none)
 * @param shootLength  how long the shoots (and the big branches on thick boughs) may grow
 * @param rootWidth    how far the roots below the root person's box spread sideways
 * @param rootLength   how deep the roots go (0: no roots; the trunk flares at the root person's box)
 */
public record Growth(double sway, double irregularity, double collar, double foliage, double shoots,
                     double shootLength, double rootWidth, double rootLength) {

    public static final double DEFAULT_SWAY = 0.5;
    public static final double DEFAULT_IRREGULARITY = 0.4;
    public static final double DEFAULT_COLLAR = 0.5;
    public static final double DEFAULT_FOLIAGE = 0.6;
    public static final double DEFAULT_SHOOTS = 0.5;
    public static final double DEFAULT_SHOOT_LENGTH = 0.5;
    public static final double DEFAULT_ROOT_WIDTH = 0.5;
    public static final double DEFAULT_ROOT_LENGTH = 0.5;

    public Growth {
        sway = clamp(sway, DEFAULT_SWAY);
        irregularity = clamp(irregularity, DEFAULT_IRREGULARITY);
        collar = clamp(collar, DEFAULT_COLLAR);
        foliage = clamp(foliage, DEFAULT_FOLIAGE);
        shoots = clamp(shoots, DEFAULT_SHOOTS);
        shootLength = clamp(shootLength, DEFAULT_SHOOT_LENGTH);
        rootWidth = clamp(rootWidth, DEFAULT_ROOT_WIDTH);
        rootLength = clamp(rootLength, DEFAULT_ROOT_LENGTH);
    }

    /** With the usual roots. */
    public Growth(double sway, double irregularity, double collar, double foliage, double shoots,
                  double shootLength) {
        this(sway, irregularity, collar, foliage, shoots, shootLength, DEFAULT_ROOT_WIDTH, DEFAULT_ROOT_LENGTH);
    }

    /** With shoots of the usual length. */
    public Growth(double sway, double irregularity, double collar, double foliage, double shoots) {
        this(sway, irregularity, collar, foliage, shoots, DEFAULT_SHOOT_LENGTH);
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
        return new Growth(DEFAULT_SWAY, DEFAULT_IRREGULARITY, DEFAULT_COLLAR, DEFAULT_FOLIAGE, DEFAULT_SHOOTS,
                DEFAULT_SHOOT_LENGTH, DEFAULT_ROOT_WIDTH, DEFAULT_ROOT_LENGTH);
    }

    /** Perfectly regular wood, without crowns, shoots and roots. */
    public static Growth none() {
        return new Growth(0, 0, 0, 0, 0, 0, 0, 0);
    }

    private static double clamp(double value, double fallback) {
        return Double.isNaN(value) ? fallback : Math.max(0, Math.min(1, value));
    }
}
