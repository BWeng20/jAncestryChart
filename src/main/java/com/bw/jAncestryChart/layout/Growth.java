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
 * @param density      how dense the foliage of the crowns is ({@link Foliage})
 * @param fillCrowns   whether the crowns get their foliage ({@link Foliage}); without it they show only the
 *                     leaves on their twigs, and the density changes nothing (for now a switch to compare)
 * @param uniformLight the light falls on the foliage from one direction for the whole chart ({@code lightFrom});
 *                     otherwise every crown is lit from above (in a fan chart: from outside)
 * @param lightFrom    where the uniform light comes from: 0 the left, 0.5 above, 1 the right
 * @param crownWidth   how wide the crowns spread, whatever their height: 0 narrow, 0.5 as they grow, 1 wide (they
 *                     then reach into each other)
 * @param wind         how many single leaves blow about the tree ({@link Foliage}): 0 none, 1 many
 */
public record Growth(double sway, double irregularity, double collar, double foliage, double shoots,
                     double shootLength, double rootWidth, double rootLength, double density,
                     boolean fillCrowns, boolean uniformLight, double lightFrom, double crownWidth,
                     double wind) {

    public static final double DEFAULT_SWAY = 0.5;
    public static final double DEFAULT_IRREGULARITY = 0.4;
    public static final double DEFAULT_COLLAR = 0.5;
    public static final double DEFAULT_FOLIAGE = 0.6;
    public static final double DEFAULT_SHOOTS = 0.5;
    public static final double DEFAULT_SHOOT_LENGTH = 0.5;
    public static final double DEFAULT_ROOT_WIDTH = 0.5;
    public static final double DEFAULT_ROOT_LENGTH = 0.5;
    public static final double DEFAULT_DENSITY = 0.3;
    /** The uniform light comes from the upper left. */
    public static final double DEFAULT_LIGHT_FROM = 0.25;
    /** The crowns spread as they grow. */
    public static final double DEFAULT_CROWN_WIDTH = 0.5;
    /** No leaves in the wind. */
    public static final double DEFAULT_WIND = 0;

    public Growth {
        sway = clamp(sway, DEFAULT_SWAY);
        irregularity = clamp(irregularity, DEFAULT_IRREGULARITY);
        collar = clamp(collar, DEFAULT_COLLAR);
        foliage = clamp(foliage, DEFAULT_FOLIAGE);
        shoots = clamp(shoots, DEFAULT_SHOOTS);
        shootLength = clamp(shootLength, DEFAULT_SHOOT_LENGTH);
        rootWidth = clamp(rootWidth, DEFAULT_ROOT_WIDTH);
        rootLength = clamp(rootLength, DEFAULT_ROOT_LENGTH);
        density = clamp(density, DEFAULT_DENSITY);
        lightFrom = clamp(lightFrom, DEFAULT_LIGHT_FROM);
        crownWidth = clamp(crownWidth, DEFAULT_CROWN_WIDTH);
        wind = clamp(wind, DEFAULT_WIND);
    }

    /** Without wind. */
    public Growth(double sway, double irregularity, double collar, double foliage, double shoots,
                  double shootLength, double rootWidth, double rootLength, double density, boolean fillCrowns,
                  boolean uniformLight, double lightFrom, double crownWidth) {
        this(sway, irregularity, collar, foliage, shoots, shootLength, rootWidth, rootLength, density, fillCrowns,
                uniformLight, lightFrom, crownWidth, DEFAULT_WIND);
    }

    /** With crowns of the usual width. */
    public Growth(double sway, double irregularity, double collar, double foliage, double shoots,
                  double shootLength, double rootWidth, double rootLength, double density, boolean fillCrowns,
                  boolean uniformLight, double lightFrom) {
        this(sway, irregularity, collar, foliage, shoots, shootLength, rootWidth, rootLength, density, fillCrowns,
                uniformLight, lightFrom, DEFAULT_CROWN_WIDTH);
    }

    /** How much wider the crowns spread than they grow: from 0.5 (narrow) over 1 to 1.5 (wide). */
    public double crownSpread() {
        return 0.5 + crownWidth;
    }

    /** With the uniform light from the upper left. */
    public Growth(double sway, double irregularity, double collar, double foliage, double shoots,
                  double shootLength, double rootWidth, double rootLength, double density, boolean fillCrowns) {
        this(sway, irregularity, collar, foliage, shoots, shootLength, rootWidth, rootLength, density, fillCrowns,
                true, DEFAULT_LIGHT_FROM);
    }

    /**
     * Where the uniform light comes from: radians, screen coordinates (y down), from the left ({@code -pi}) over
     * above ({@code -pi/2}) to the right (0).
     */
    public double lightAngle() {
        return -Math.PI + lightFrom * Math.PI;
    }

    /** Only the leaves on the twigs, without the foliage. */
    public Growth(double sway, double irregularity, double collar, double foliage, double shoots,
                  double shootLength, double rootWidth, double rootLength, double density) {
        this(sway, irregularity, collar, foliage, shoots, shootLength, rootWidth, rootLength, density, false);
    }

    /** With crowns of the usual density. */
    public Growth(double sway, double irregularity, double collar, double foliage, double shoots,
                  double shootLength, double rootWidth, double rootLength) {
        this(sway, irregularity, collar, foliage, shoots, shootLength, rootWidth, rootLength, DEFAULT_DENSITY);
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
                DEFAULT_SHOOT_LENGTH, DEFAULT_ROOT_WIDTH, DEFAULT_ROOT_LENGTH, DEFAULT_DENSITY, true, true,
                DEFAULT_LIGHT_FROM, DEFAULT_CROWN_WIDTH, DEFAULT_WIND);
    }

    /** Perfectly regular wood, without crowns, shoots and roots. */
    public static Growth none() {
        return new Growth(0, 0, 0, 0, 0, 0, 0, 0, 0, false, true, DEFAULT_LIGHT_FROM, DEFAULT_CROWN_WIDTH, 0);
    }

    private static double clamp(double value, double fallback) {
        return Double.isNaN(value) ? fallback : Math.max(0, Math.min(1, value));
    }
}
