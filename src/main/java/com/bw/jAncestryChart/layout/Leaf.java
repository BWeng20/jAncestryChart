package com.bw.jAncestryChart.layout;

import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;

/**
 * A leaf of the {@link LineStyle#TRUNK trunk} style's crowns: an almond shape (two curved edges meeting at
 * base and tip) with its midrib.
 *
 * @param shape  the outline, to be filled
 * @param midrib the vein from the base towards the tip
 * @param tone   0 (light green) to 1 (dark green), varying from leaf to leaf
 * @param behind it grows where its twig passes behind other wood: it is painted before the wood (and hidden by it
 *               like its twig), not on top of it
 */
public record Leaf(Path2D shape, Line2D midrib, double tone, boolean behind) {

    /** In front of the wood. */
    public Leaf(Path2D shape, Line2D midrib, double tone) {
        this(shape, midrib, tone, false);
    }

    /** This leaf, painted behind the wood. */
    Leaf behindTheWood() {
        return new Leaf(shape, midrib, tone, true);
    }

    /**
     * A leaf growing from {@code (x, y)} in the direction {@code angle} (radians, screen coordinates).
     *
     * @param length from base to tip
     * @param width  across the widest part
     */
    static Leaf grow(double x, double y, double angle, double length, double width, double tone) {
        double dx = Math.cos(angle);
        double dy = Math.sin(angle);
        double nx = -dy;
        double ny = dx;
        double tipX = x + dx * length;
        double tipY = y + dy * length;
        double midX = x + dx * length * 0.45;
        double midY = y + dy * length * 0.45;
        // the edges are quadratic curves; their control points lie twice as far out as the widest point
        Path2D.Double shape = new Path2D.Double();
        shape.moveTo(x, y);
        shape.quadTo(midX + nx * width, midY + ny * width, tipX, tipY);
        shape.quadTo(midX - nx * width, midY - ny * width, x, y);
        shape.closePath();
        return new Leaf(shape, new Line2D.Double(x, y, x + dx * length * 0.85, y + dy * length * 0.85), tone);
    }

    /** This leaf moved, turned (or mirrored) by {@code t}. */
    Leaf transformed(AffineTransform t) {
        Line2D m = midrib;
        java.awt.geom.Point2D a = t.transform(m.getP1(), null);
        java.awt.geom.Point2D b = t.transform(m.getP2(), null);
        return new Leaf(new Path2D.Double(shape, t), new Line2D.Double(a, b), tone, behind);
    }

    /** This leaf upside down (y to -y). */
    Leaf mirrored() {
        Line2D m = midrib;
        return new Leaf(new Path2D.Double(shape, AffineTransform.getScaleInstance(1, -1)),
                new Line2D.Double(m.getX1(), -m.getY1(), m.getX2(), -m.getY2()), tone, behind);
    }
}
