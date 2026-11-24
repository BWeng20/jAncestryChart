package com.bw.jAncestryChart.layout;

/**
 * Sizes of the person boxes and the marriage seals. The layout reserves exactly this space and the renderer
 * draws into it. The boxes have fixed sizes (the renderer fits their text in); a seal is as wide as its text
 * ({@link SealStyle}).
 *
 * <p>There are two kinds of boxes: the normal wide box (portrait on the left, text to the right) and,
 * in the compact outer generations, a narrow upright box (portrait on top, text below).
 */
public final class LabelGeometry {

    public static final double WIDTH = 176;
    public static final double HEIGHT = 58;
    /** The portrait is an upright oval, a little taller than the wide box it sits on. */
    public static final double PORTRAIT_WIDTH = 58;
    public static final double PORTRAIT_HEIGHT = 74;
    /** How far the portrait sticks out above (and, on a wide box, below) the box. */
    public static final double PORTRAIT_OUT = (PORTRAIT_HEIGHT - HEIGHT) / 2;
    /** Distance of the portrait from the left edge of a wide box. */
    public static final double PORTRAIT_INSET = 8;
    public static final double PORTRAIT_EXTRA = 64;
    /**
     * Width of a narrow box, and the height of its text part. The text runs vertically (bottom to top),
     * so the lines (up to two of given names, surname, years) stand side by side as columns.
     */
    public static final double NARROW_WIDTH = 66;
    public static final double NARROW_TEXT = 132;
    /** Part of a narrow box taken by the portrait (which sticks out {@link #PORTRAIT_OUT} above it). */
    public static final double NARROW_PORTRAIT = PORTRAIT_HEIGHT - PORTRAIT_OUT + 2;
    /** The root person's box is drawn larger. */
    public static final double ROOT_SCALE = 1.2;

    private LabelGeometry() {
    }

    /**
     * {@code true} if the box shows a portrait, i.e. only if there is a picture.
     */
    public static boolean hasPortraitSlot(BranchNode node, boolean portraits) {
        return portraits && node.person().portrait() != null;
    }

    public static double scale(BranchNode node) {
        return node.isRoot() ? ROOT_SCALE : 1;
    }

    /**
     * Sizes the node, its partner boxes and everything further out.
     *
     * @param compactFrom first generation drawn with narrow boxes
     * @param seal        height of the tallest marriage seal; 0 if seals are not shown (they sit on the lower
     *                    edge of touching boxes)
     */
    static void assignSizes(BranchNode node, boolean portraits, int compactFrom, double seal) {
        size(node, portraits, compactFrom, seal);
        for (BranchNode p : node.partners) {
            size(p, portraits, compactFrom, seal);
        }
        for (BranchNode c : node.outer) {
            assignSizes(c, portraits, compactFrom, seal);
        }
    }

    private static void size(BranchNode node, boolean portraits, int compactFrom, double seal) {
        node.narrow = !node.isRoot() && node.generation() >= compactFrom;
        boolean slot = hasPortraitSlot(node, portraits);
        if (node.narrow) {
            node.width = NARROW_WIDTH;
            node.height = NARROW_TEXT + (slot ? NARROW_PORTRAIT : 0);
            node.overhang = slot ? PORTRAIT_OUT : 0;
            node.underhang = seal > 0 ? seal / 2 + 1 : 0;
            return;
        }
        double s = scale(node);
        node.width = (WIDTH + (slot ? PORTRAIT_EXTRA : 0)) * s;
        node.height = HEIGHT * s;
        double out = slot ? PORTRAIT_OUT * s : 0;
        node.overhang = out;
        node.underhang = Math.max(out, seal > 0 ? seal / 2 + 1 : 0);
    }
}
