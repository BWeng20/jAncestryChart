package com.bw.jAncestryChart.layout;

import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * The outline the whole crown of the tree keeps within: a rounded box (a superellipse) around the boxes of the
 * chart (not the root person's), reaching a little beyond them at the sides and further beyond the outermost rows.
 * Crowns at the sides of the tree are narrowed to it ({@link Crowns}), and the twigs filling the crown grow only
 * inside it ({@link Canopy}): the tree gets round flanks instead of wide outermost crowns.
 */
final class Envelope {

    /** How square the outline is: 2 an ellipse, more a rounder box. */
    private static final double SQUARE = 2.5;

    private final double cx;
    private final double cy;
    private final double a;
    private final double b;

    private Envelope(double cx, double cy, double a, double b) {
        this.cx = cx;
        this.cy = cy;
        this.a = a;
        this.b = b;
    }

    /** An outline around {@code (cx, cy)}, {@code a} wide and {@code b} high on either side. */
    static Envelope of(double cx, double cy, double a, double b) {
        return new Envelope(cx, cy, a, b);
    }

    /**
     * The outline around the boxes (all but the root person's, unless there are no others), {@code sides} beyond
     * them to the left and right and {@code ends} beyond the first and last row.
     */
    static Envelope around(List<BranchNode> boxes, double sides, double ends) {
        double x0 = Double.MAX_VALUE;
        double y0 = Double.MAX_VALUE;
        double x1 = -Double.MAX_VALUE;
        double y1 = -Double.MAX_VALUE;
        boolean others = boxes.stream().anyMatch(n -> n.generation() > 0);
        for (BranchNode n : boxes) {
            if (others && n.generation() == 0) {
                continue;
            }
            Rectangle2D r = n.collisionBounds();
            x0 = Math.min(x0, r.getMinX());
            y0 = Math.min(y0, r.getMinY());
            x1 = Math.max(x1, r.getMaxX());
            y1 = Math.max(y1, r.getMaxY());
        }
        return new Envelope((x0 + x1) / 2, (y0 + y1) / 2, (x1 - x0) / 2 + sides, (y1 - y0) / 2 + ends);
    }

    /** Half the outline's width at the height {@code y} (0 above and below it). */
    double halfWidth(double y) {
        double t = Math.abs(y - cy) / b;
        if (t >= 1) {
            return 0;
        }
        return a * Math.pow(1 - Math.pow(t, SQUARE), 1 / SQUARE);
    }

    /** The outline's left edge at the height {@code y}. */
    double left(double y) {
        return cx - halfWidth(y);
    }

    /** The outline's right edge at the height {@code y}. */
    double right(double y) {
        return cx + halfWidth(y);
    }

    boolean contains(double x, double y) {
        return Math.abs(x - cx) <= halfWidth(y);
    }
}
