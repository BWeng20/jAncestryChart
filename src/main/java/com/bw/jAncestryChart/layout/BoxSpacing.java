package com.bw.jAncestryChart.layout;

/**
 * The distances inside a person's wide box, chosen for that box by hand ("Spacing …" in the menu of a box); boxes
 * without a choice of their own take the usual ones ({@link #usual}). The box grows or shrinks with them, so that
 * its text keeps its room.
 *
 * @param left  distance from the left edge to the portrait (or, without one, to the room of the text)
 * @param gap   distance between the portrait and the text (not used without a portrait)
 * @param right distance from the text to the right edge
 */
public record BoxSpacing(double left, double gap, double right) {

    /** Each distance can be chosen within these limits. */
    public static final double MIN = 0;
    public static final double MAX = 80;

    public BoxSpacing {
        left = clamp(left);
        gap = clamp(gap);
        right = clamp(right);
    }

    /**
     * The usual distances: with a portrait it stands {@code portraitInset} from the left edge (a setting of the
     * whole chart), without one the text is centred with {@link LabelGeometry#TEXT_ROOM} left free.
     */
    public static BoxSpacing usual(boolean portrait, double portraitInset) {
        return portrait ? new BoxSpacing(portraitInset, LabelGeometry.TEXT_GAP, LabelGeometry.TEXT_GAP)
                : new BoxSpacing(LabelGeometry.TEXT_ROOM / 2, LabelGeometry.TEXT_GAP, LabelGeometry.TEXT_ROOM / 2);
    }

    private static double clamp(double v) {
        return Double.isNaN(v) ? 0 : Math.max(MIN, Math.min(MAX, v));
    }
}
