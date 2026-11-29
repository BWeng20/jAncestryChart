package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.model.Person;

import java.util.function.Function;

/**
 * Sizes of the person boxes and the marriage seals. The layout reserves exactly this space and the renderer
 * draws into it. The boxes have fixed sizes (the renderer fits their text in), but for those hanging below a chart,
 * each as wide as its own text needs ({@link #fittedWidth}); a seal is as wide as its text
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
    /** Usual distance of the portrait from the left edge of a wide box (it can be set: {@code portraitInset}). */
    public static final double PORTRAIT_INSET = 8;
    /** The distance of the portrait from the left edge of a wide box can be set within these limits. */
    public static final double MIN_PORTRAIT_INSET = 0;
    public static final double MAX_PORTRAIT_INSET = 40;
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
    /**
     * Room of a wide box beside its text: without a portrait the text is centred with this much left free (both sides
     * together); with one it stands right of the portrait, with {@link #TEXT_GAP} on either side.
     */
    public static final double TEXT_ROOM = 20;
    /** Gap between the portrait and the text, and between the text and the right edge of a wide box. */
    public static final double TEXT_GAP = 9;
    /** A box fitted to its text ({@link #fittedWidth}) gets this much more, so that no line is cut short. */
    private static final double TEXT_SLACK = 6;
    /** A box fitted to its text is at least this wide (with a portrait: this much beside it). */
    private static final double LEAST_TEXT = 48;
    /** A box fitted to its text is at most this wide (beside a portrait). */
    private static final double MOST_TEXT = 2 * WIDTH;
    /** Room left between the dates and a marriage seal on the box's lower edge. */
    private static final double SEAL_GAP = 4;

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
     * @param inset       distance of the portrait from the left edge of a wide box; the box grows or shrinks with
     *                    it, so that its text keeps its room
     * @param own         the distances chosen for a person's box by hand, or {@code null} for the usual ones
     *                    ({@link BoxSpacing#usual}); the box grows or shrinks with them too
     */
    static void assignSizes(BranchNode node, boolean portraits, int compactFrom, double seal, double inset,
                            Function<Person, BoxSpacing> own) {
        size(node, portraits, compactFrom, seal, inset, own);
        for (BranchNode p : node.partners) {
            size(p, portraits, compactFrom, seal, inset, own);
        }
        for (BranchNode c : node.outer) {
            assignSizes(c, portraits, compactFrom, seal, inset, own);
        }
    }

    private static void size(BranchNode node, boolean portraits, int compactFrom, double seal, double inset,
                             Function<Person, BoxSpacing> own) {
        node.narrow = !node.isRoot() && node.generation() >= compactFrom;
        boolean slot = hasPortraitSlot(node, portraits);
        BoxSpacing usual = BoxSpacing.usual(slot, inset);
        BoxSpacing chosen = own.apply(node.person());
        BoxSpacing spacing = chosen != null ? chosen : usual;
        node.leftMargin = spacing.left();
        node.textGap = spacing.gap();
        node.rightMargin = spacing.right();
        if (node.narrow) {
            node.width = NARROW_WIDTH;
            node.height = NARROW_TEXT + (slot ? NARROW_PORTRAIT : 0);
            node.overhang = slot ? PORTRAIT_OUT : 0;
            node.underhang = seal > 0 ? seal / 2 + 1 : 0;
            return;
        }
        double s = scale(node);
        // the box grows or shrinks as far as its distances differ from those it was made for
        BoxSpacing made = BoxSpacing.usual(slot, PORTRAIT_INSET);
        double more = spacing.left() - made.left() + spacing.right() - made.right()
                + (slot ? spacing.gap() - made.gap() : 0);
        node.width = (WIDTH + (slot ? PORTRAIT_EXTRA : 0) + more) * s;
        node.height = HEIGHT * s;
        double out = slot ? PORTRAIT_OUT * s : 0;
        node.overhang = out;
        node.underhang = Math.max(out, seal > 0 ? seal / 2 + 1 : 0);
    }

    /**
     * How wide the text of a wide box is: its names (the wider of the given names and the surname) and its dates (the
     * lowest line, the one a marriage seal on the box's lower edge may reach over).
     */
    public record TextWidth(double names, double dates) {
    }

    /**
     * The width of a wide box fitted to its {@code text}: as much as the renderer leaves beside the text (portrait,
     * gaps), within limits, and so much more that the dates end before a marriage seal sitting on the box's lower
     * left or right corner, reaching {@code sealLeft} or {@code sealRight} into the box (0 if there is none).
     */
    static double fittedWidth(BranchNode node, boolean portraits, TextWidth text, double sealLeft,
                              double sealRight) {
        double width;
        if (hasPortraitSlot(node, portraits)) {
            // the text starts right of the portrait (a seal on the left reaches only under the portrait)
            double dates = text.dates() + Math.max(0, sealRight + SEAL_GAP - node.rightMargin);
            double t = Math.max(LEAST_TEXT, Math.min(MOST_TEXT, Math.max(text.names(), dates) + TEXT_SLACK));
            width = node.leftMargin + PORTRAIT_WIDTH + node.textGap + t + node.rightMargin;
        } else {
            // the text is centred between the margins: a seal on either side takes as much from both
            double margins = node.leftMargin + node.rightMargin;
            double names = Math.max(LEAST_TEXT, Math.min(MOST_TEXT, text.names() + TEXT_SLACK)) + margins;
            double dates = text.dates() + TEXT_SLACK + 2 * (Math.max(sealLeft, sealRight) + SEAL_GAP)
                    + Math.abs(node.leftMargin - node.rightMargin);
            width = Math.max(names, Math.min(MOST_TEXT + margins, dates));
        }
        return width;
    }

    /** How wide the text of {@code person}'s wide box is in the usual fonts. */
    static TextWidth textWidth(Person person) {
        Fonts f = Fonts.get();
        String surname = person.surname().isEmpty() && person.givenNames().isEmpty() ? person.fullName()
                : person.surname();
        return new TextWidth(Math.max(f.width(f.given, person.givenNames()), f.width(f.surname, surname)),
                f.width(f.years, person.lifeSpan()));
    }
}
