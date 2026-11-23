package com.bw.jAncestryChart.layout;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.util.Arrays;

/**
 * One piece of wood of the {@link LineStyle#TRUNK trunk} style: a spine (base first) with a half-width at
 * every point. The renderer uses limbs for shading and bark; their outlines make up the tree's silhouette.
 *
 * <p>The spine always moves on in the same vertical direction, so the normals of a limb all point to the
 * same side of the screen; {@link #band} and {@link #line} measure offsets from the screen's left edge of
 * the limb (-1) to its right edge (1), whichever way the limb grows.
 */
public final class Limb {

    private final double[] x;
    private final double[] y;
    private final double[] half;
    private final double[] nx;
    private final double[] ny;
    private final long seed;
    private final boolean front;
    /** For a limb in front: how far along its spine (from its base) it is hidden in the wood it grows from. */
    private final double hidden;
    /** For a limb in front: the part of it inside the wood it grows from (not painted), or {@code null}. */
    private final Shape inside;
    private final double side;
    /** How far outline and shading strips reach beyond the ends of the limb, so meeting limbs overlap. */
    private static final double BAND_OVERRUN = 0.8;
    /** How far inside the parent's edge the paint of a limb growing out of it ends (covering the edge line). */
    private static final double INSET = 1.0;

    private Path2D outline;
    private Path2D stroke;
    private Path2D[] bands;
    private Path2D[] barkLines;

    /**
     * @param seed for irregularities derived from this limb (the same limb always looks the same)
     */
    Limb(double[] x, double[] y, double[] half, long seed) {
        this(x, y, half, seed, false);
    }

    /**
     * @param seed  for irregularities derived from this limb (the same limb always looks the same)
     * @param front painted in front of the other wood (the twigs of crowns)
     */
    Limb(double[] x, double[] y, double[] half, long seed, boolean front) {
        this(x, y, half, seed, front, 0, null);
    }

    private Limb(double[] x, double[] y, double[] half, long seed, boolean front, double hidden, Limb parent) {
        this(x, y, half, seed, front, hidden, parent, null);
    }

    /** {@code inside} is taken as given if not {@code null}; otherwise it is derived from {@code parent}. */
    private Limb(double[] x, double[] y, double[] half, long seed, boolean front, double hidden, Limb parent,
                 Shape inside) {
        this.front = front;
        this.hidden = hidden;
        if (x.length < 2 || x.length != y.length || x.length != half.length) {
            throw new IllegalArgumentException("A limb needs at least two points with a width each");
        }
        this.x = x.clone();
        this.y = y.clone();
        this.half = half.clone();
        this.seed = seed;
        int n = x.length;
        nx = new double[n];
        ny = new double[n];
        for (int i = 0; i < n; i++) {
            // tangent from the neighbours (central differences; forward and backward at the ends)
            int a = Math.max(0, i - 1);
            int b = Math.min(n - 1, i + 1);
            double tx = x[b] - x[a];
            double ty = y[b] - y[a];
            double len = Math.hypot(tx, ty);
            if (len == 0) {
                tx = 0;
                ty = -1;
                len = 1;
            }
            nx[i] = -ty / len;                  // the tangent turned by 90 degrees
            ny[i] = tx / len;
        }
        side = nx[n / 2] > 0 ? 1 : -1;          // offset -1 must lead to the left: against a rightward normal
        this.inside = inside != null ? inside : parent == null || hidden <= 0 ? null : insideOf(parent);
    }

    /** This limb moved, turned (or mirrored) by {@code t}; it keeps its width. */
    Limb transformed(AffineTransform t) {
        double[] tx = new double[x.length];
        double[] ty = new double[y.length];
        double[] p = new double[2];
        for (int i = 0; i < x.length; i++) {
            p[0] = x[i];
            p[1] = y[i];
            t.transform(p, 0, p, 0, 1);
            tx[i] = p[0];
            ty[i] = p[1];
        }
        return new Limb(tx, ty, half, seed, front, hidden, null,
                inside == null ? null : t.createTransformedShape(inside));
    }

    /** This limb upside down (y to -y). */
    Limb mirrored() {
        double[] my = new double[y.length];
        for (int i = 0; i < y.length; i++) {
            my[i] = -y[i];
        }
        Shape flipped = inside == null ? null
                : new Path2D.Double(inside, AffineTransform.getScaleInstance(1, -1));
        return new Limb(x, my, half, seed, front, hidden, null, flipped);
    }

    /**
     * The part of this limb inside {@code parent}, a pixel short of its edge: there the parent shows (the
     * limb's paint ends along the parent's edge, still covering the parent's edge line).
     */
    private Shape insideOf(Limb parent) {
        double nearest = Double.MAX_VALUE;
        double parentHalf = 1;
        for (int i = 0; i < parent.x.length; i++) {
            double d = Math.hypot(parent.x[i] - x[0], parent.y[i] - y[0]);
            if (d < nearest) {
                nearest = d;
                parentHalf = parent.half[i];
            }
        }
        double inset = Math.min(0.5, INSET / Math.max(1e-9, parentHalf));
        Area area = new Area(outline());
        area.intersect(new Area(parent.bandNear(-1 + inset, 1 - inset, 0, area.getBounds2D())));
        return area;
    }

    public int size() {
        return x.length;
    }

    public double x(int i) {
        return x[i];
    }

    public double y(int i) {
        return y[i];
    }

    public double halfWidth(int i) {
        return half[i];
    }

    /** The widest point of the limb (half-width). */
    public double maxHalfWidth() {
        return Arrays.stream(half).max().orElse(0);
    }

    public long seed() {
        return seed;
    }

    /** {@code true} for the twigs of a crown: they are painted in front of the other wood. */
    public boolean inFront() {
        return front;
    }

    /** This limb, painted in front of the other wood. */
    Limb toFront() {
        return front ? this : new Limb(x, y, half, seed, true, 0, null);
    }

    /**
     * This limb, painted in front of the other wood, growing out of {@code parent}: its edges are drawn only
     * from where it leaves the parent, so no line runs across the parent's wood.
     */
    Limb joinedTo(Limb parent) {
        Path2D body = parent.bandNear(-1, 1, BAND_OVERRUN, outline().getBounds2D());
        double length = 0;
        for (int i = 1; i < x.length; i++) {
            double step = Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
            if (!body.contains(x[i], y[i])) {
                // where exactly the spine leaves the parent, between the two points
                double lo = 0;
                double hi = 1;
                for (int k = 0; k < 20; k++) {
                    double t = 0.5 * (lo + hi);
                    if (body.contains(x[i - 1] + t * (x[i] - x[i - 1]), y[i - 1] + t * (y[i] - y[i - 1]))) {
                        lo = t;
                    } else {
                        hi = t;
                    }
                }
                double at = i == 1 && !body.contains(x[0], y[0]) ? 0 : length + hi * step;
                return new Limb(x, y, half, seed, true, at, parent);
            }
            length += step;
        }
        return new Limb(x, y, half, seed, true, length, parent);
    }

    /** For a limb in front: how far along its spine (from its base) it is hidden in the wood it grows from. */
    public double hidden() {
        return hidden;
    }

    /**
     * For a limb in front that grows out of other wood: its part inside that wood, which is not painted (the
     * wood shows there); {@code null} if there is none.
     */
    public Shape inside() {
        return inside;
    }

    /** The x of the spine at height {@code y} (linear between the points; clamped to the ends). */
    double xAt(double atY) {
        int n = x.length;
        boolean up = y[n - 1] < y[0];
        for (int i = 1; i < n; i++) {
            boolean past = up ? y[i] <= atY : y[i] >= atY;
            if (past) {
                double span = y[i] - y[i - 1];
                double t = span == 0 ? 0 : (atY - y[i - 1]) / span;
                return x[i - 1] + (x[i] - x[i - 1]) * Math.max(0, Math.min(1, t));
            }
        }
        return x[n - 1];
    }

    /**
     * The closed outline of the limb (non-zero winding: tight bends may cross the inner edge). It reaches a
     * little beyond both ends: the end cuts of two meeting limbs are never exactly parallel, and without the
     * overlap a hairline wedge would stay open between them.
     */
    public Path2D outline() {
        if (outline == null) {
            outline = band(-1, 1, BAND_OVERRUN);
        }
        return outline;
    }

    /**
     * The edges to draw: the closed {@link #outline()} for the wood itself; for a limb in front (which always
     * grows out of other wood) its two sides and its end only, beginning where it leaves the wood it grows from
     * ({@link #hidden()}): it joins that wood without a line across.
     */
    public Path2D stroke() {
        if (!front) {
            return outline();
        }
        if (stroke == null) {
            stroke = openBand();
        }
        return stroke;
    }

    private Path2D openBand() {
        int n = x.length;
        // the first point beyond the hidden part, and where between it and the one before the edges begin
        int first = 1;
        double length = 0;
        double t = 0;
        while (first < n) {
            double step = Math.hypot(x[first] - x[first - 1], y[first] - y[first - 1]);
            if (length + step >= hidden) {
                t = step == 0 ? 0 : (hidden - length) / step;
                break;
            }
            length += step;
            first++;
        }
        Path2D.Double p = new Path2D.Double();
        if (first >= n) {
            return p;
        }
        double ex = ny[n - 1] * BAND_OVERRUN;
        double ey = -nx[n - 1] * BAND_OVERRUN;
        p.moveTo(px(first - 1, -1) + t * (px(first, -1) - px(first - 1, -1)),
                py(first - 1, -1) + t * (py(first, -1) - py(first - 1, -1)));
        for (int i = first; i < n - 1; i++) {
            p.lineTo(px(i, -1), py(i, -1));
        }
        p.lineTo(px(n - 1, -1) + ex, py(n - 1, -1) + ey);
        p.lineTo(px(n - 1, 1) + ex, py(n - 1, 1) + ey);
        for (int i = n - 2; i >= first; i--) {
            p.lineTo(px(i, 1), py(i, 1));
        }
        p.lineTo(px(first - 1, 1) + t * (px(first, 1) - px(first - 1, 1)),
                py(first - 1, 1) + t * (py(first, 1) - py(first - 1, 1)));
        return p;
    }

    /** The limb cut lengthwise into {@code count} strips of equal width, from its left edge to its right. */
    public Path2D[] bands(int count) {
        Path2D[] cached = bands;
        if (cached == null || cached.length != count) {
            cached = new Path2D[count];
            for (int k = 0; k < count; k++) {
                cached[k] = band(-1 + 2.0 * k / count, -1 + 2.0 * (k + 1) / count, BAND_OVERRUN);
            }
            bands = cached;
        }
        return cached;
    }

    /**
     * Lines of bark along the limb: two inner ones where the limb is at least {@code minHalf} wide, two outer
     * ones where it is twice as wide; always the same for the same limb.
     */
    public Path2D[] barkLines(double minHalf) {
        Path2D[] cached = barkLines;
        if (cached == null) {
            double[] offsets = {-0.62, -0.22, 0.2, 0.6};
            cached = new Path2D[offsets.length];
            for (int k = 0; k < offsets.length; k++) {
                double need = Math.abs(offsets[k]) > 0.5 ? 2 * minHalf : minHalf;
                cached[k] = line(offsets[k], 0.07, need, seed * 31 + k);
            }
            barkLines = cached;
        }
        return cached;
    }

    /**
     * The strip of the limb between two offsets across it, from -1 (the limb's left edge on the screen) to
     * 1 (its right edge).
     */
    public Path2D band(double from, double to) {
        return band(from, to, 0);
    }

    /**
     * The strip between two offsets, reaching {@code overrun} further at both ends along the limb: strips
     * of two limbs that meet then overlap a little instead of leaving a faint seam where they touch.
     */
    private Path2D band(double from, double to, double overrun) {
        return band(from, to, overrun, 0, x.length - 1);
    }

    /**
     * The strip between two offsets along the points {@code first} to {@code last} only (reaching
     * {@code overrun} further where these are the limb's own ends).
     */
    private Path2D band(double from, double to, double overrun, int first, int last) {
        int n = x.length;
        double so = first == 0 ? overrun : 0;
        double eo = last == n - 1 ? overrun : 0;
        double sx = ny[first] * so;                   // the tangent is the normal turned back by 90 degrees
        double sy = -nx[first] * so;
        double ex = ny[last] * eo;
        double ey = -nx[last] * eo;
        Path2D.Double p = new Path2D.Double(Path2D.WIND_NON_ZERO);
        p.moveTo(px(first, from) - sx, py(first, from) - sy);
        for (int i = first + 1; i < last; i++) {
            p.lineTo(px(i, from), py(i, from));
        }
        p.lineTo(px(last, from) + ex, py(last, from) + ey);
        p.lineTo(px(last, to) + ex, py(last, to) + ey);
        for (int i = last - 1; i > first; i--) {
            p.lineTo(px(i, to), py(i, to));
        }
        p.lineTo(px(first, to) - sx, py(first, to) - sy);
        p.closePath();
        return p;
    }

    /**
     * The strip between two offsets, only the part of the limb near the area {@code near} (a long limb is
     * cut short: shapes made of it stay small, and working with them fast).
     */
    private Path2D bandNear(double from, double to, double overrun, java.awt.geom.Rectangle2D near) {
        int first = -1;
        int last = -1;
        for (int i = 0; i < x.length; i++) {
            double r = half[i] + overrun + 1;
            if (near.intersects(x[i] - r, y[i] - r, 2 * r, 2 * r)) {
                first = first < 0 ? i : first;
                last = i;
            }
        }
        if (first < 0) {
            return new Path2D.Double();
        }
        first = Math.max(0, first - 1);
        last = Math.min(x.length - 1, last + 1);
        return first == last ? new Path2D.Double() : band(from, to, overrun, first, last);
    }

    /**
     * A line along the limb at the given offset across it (-1 left edge, 1 right edge), wavering by up to
     * {@code waver} (in the same units), only where the limb is at least {@code minHalf} wide.
     */
    public Path2D line(double offset, double waver, double minHalf, long lineSeed) {
        java.util.Random random = new java.util.Random(lineSeed);
        double phase = random.nextDouble() * Math.PI * 2;
        double frequency = 2 + random.nextDouble() * 3;
        Path2D.Double p = new Path2D.Double();
        boolean drawing = false;
        int n = x.length;
        for (int i = 0; i < n; i++) {
            if (half[i] < minHalf) {
                drawing = false;
                continue;
            }
            double o = offset + waver * Math.sin(phase + frequency * Math.PI * i / (n - 1));
            if (drawing) {
                p.lineTo(px(i, o), py(i, o));
            } else {
                p.moveTo(px(i, o), py(i, o));
                drawing = true;
            }
        }
        return p;
    }

    private double px(int i, double offset) {
        return x[i] + nx[i] * half[i] * offset * side;
    }

    private double py(int i, double offset) {
        return y[i] + ny[i] * half[i] * offset * side;
    }
}
