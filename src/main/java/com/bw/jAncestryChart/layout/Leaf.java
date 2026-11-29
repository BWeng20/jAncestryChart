package com.bw.jAncestryChart.layout;

import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;

/**
 * A leaf of the {@link LineStyle#TRUNK trunk} style's crowns.
 *
 * @param shape  the outline, to be filled
 * @param midrib the vein from the base towards the tip
 * @param tone   0 (light green) to 1 (dark green), varying from leaf to leaf
 * @param behind it grows where its twig passes behind other wood, or on a shoot growing behind its bough: it is
 *               painted before the wood (and hidden by it like its twig), not on top of it; of the foliage, both
 *               layers are painted before the wood, with the wood of such shoots between them
 * @param layer  where it belongs: on a twig, or in a shaded or the lit layer of the foliage ({@link Foliage})
 */
public record Leaf(Path2D shape, Line2D midrib, double tone, boolean behind, Layer layer) {

    /** Where a leaf belongs, and so how and when it is painted. */
    public enum Layer {
        /** On a twig, with its midrib; the leaves that shape the crowns. */
        TWIG,
        /** The shaded layer of the foliage: darker, muted greens, painted before (below) all wood. */
        SHADE,
        /**
         * Shaded leaves painted after (over) the wood, but before the lit layer: they cover the twigs (and the boughs
         * inside the crowns) here and there, so the wood does not lie on top of all the shade.
         */
        OVER,
        /** The lit layer of the foliage: lighter, warmer greens, painted after (over) the wood. */
        LIGHT
    }

    /** The shapes of the leaves of the foliage (plain, without veins). */
    enum Form {
        /** Pointed at both ends. */
        ALMOND,
        /** Round at the base, widest near it, pointed at the tip. */
        OVATE,
        /** Nearly round. */
        ROUND
    }

    /** On a twig, in front of the wood. */
    public Leaf(Path2D shape, Line2D midrib, double tone) {
        this(shape, midrib, tone, false, Layer.TWIG);
    }

    /** On a twig. */
    public Leaf(Path2D shape, Line2D midrib, double tone, boolean behind) {
        this(shape, midrib, tone, behind, Layer.TWIG);
    }

    /** {@code true} for a leaf of the shaded layer of the foliage, painted before all wood. */
    public boolean backdrop() {
        return layer == Layer.SHADE;
    }

    /** {@code true} for a leaf on a twig (not of the foliage). */
    public boolean onTwig() {
        return layer == Layer.TWIG;
    }

    /** This leaf, painted behind the wood. */
    Leaf behindTheWood() {
        return new Leaf(shape, midrib, tone, true, layer);
    }

    /**
     * A leaf growing from {@code (x, y)} in the direction {@code angle} (radians, screen coordinates): an almond
     * shape (two curved edges meeting at base and tip).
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

    /**
     * A leaf of the foliage growing from {@code (x, y)} in the direction {@code angle}: two edges (cubic curves)
     * from base to tip, shaped by its form.
     *
     * @param width across the widest part
     */
    static Leaf of(Form form, double x, double y, double angle, double length, double width, double tone,
                   Layer layer, boolean behind) {
        double half = width / 2;
        // the control points of an edge along the leaf (u) and out from its axis (v), as shares of length and
        // half width; an edge with both control points 4/3 out is as wide as they say at its middle
        double u1;
        double v1;
        double u2;
        double v2;
        switch (form) {
            case ALMOND -> {
                u1 = 0.25;
                v1 = 1.25;
                u2 = 0.6;
                v2 = 1.4;
            }
            case OVATE -> {
                u1 = 0.02;
                v1 = 1.45;
                u2 = 0.55;
                v2 = 1.2;
            }
            default -> {
                u1 = 0;
                v1 = 1.35;
                u2 = 0.78;
                v2 = 1.35;
            }
        }
        double dx = Math.cos(angle);
        double dy = Math.sin(angle);
        double nx = -dy;
        double ny = dx;
        Path2D.Double shape = new Path2D.Double();
        shape.moveTo(x, y);
        for (int side = 1; side >= -1; side -= 2) {
            double a1 = side > 0 ? u1 : u2;
            double b1 = side > 0 ? v1 : v2;
            double a2 = side > 0 ? u2 : u1;
            double b2 = side > 0 ? v2 : v1;
            double ex = side > 0 ? length : 0;
            shape.curveTo(x + dx * a1 * length + nx * side * b1 * half, y + dy * a1 * length + ny * side * b1 * half,
                    x + dx * a2 * length + nx * side * b2 * half, y + dy * a2 * length + ny * side * b2 * half,
                    x + dx * ex, y + dy * ex);
        }
        shape.closePath();
        return new Leaf(shape, new Line2D.Double(x, y, x + dx * length * 0.85, y + dy * length * 0.85), tone, behind,
                layer);
    }

    /** This leaf moved, turned (or mirrored) by {@code t}. */
    Leaf transformed(AffineTransform t) {
        Line2D m = midrib;
        java.awt.geom.Point2D a = t.transform(m.getP1(), null);
        java.awt.geom.Point2D b = t.transform(m.getP2(), null);
        return new Leaf(new Path2D.Double(shape, t), new Line2D.Double(a, b), tone, behind, layer);
    }

    /** This leaf upside down (y to -y). */
    Leaf mirrored() {
        Line2D m = midrib;
        return new Leaf(new Path2D.Double(shape, AffineTransform.getScaleInstance(1, -1)),
                new Line2D.Double(m.getX1(), -m.getY1(), m.getX2(), -m.getY2()), tone, behind, layer);
    }
}
