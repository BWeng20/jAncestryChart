package com.bw.jAncestryChart.layout;

import java.awt.geom.AffineTransform;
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
    private final boolean back;
    /** A twig grown into the gaps of the crown ({@link Canopy}). */
    private boolean filler;
    private final double side;
    /**
     * The last point whose part of the limb is shaded; -1: all. A stem whose twigs go on from its end leaves its
     * rounded end unshaded: the twigs' shading shows there, so the fork shows no seam.
     */
    private int shadedTo = -1;
    /** How far outline and shading strips reach beyond the ends of the limb, so meeting limbs overlap. */
    private static final double BAND_OVERRUN = 0.8;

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
        this(x, y, half, seed, front, false);
    }

    /**
     * @param seed  for irregularities derived from this limb (the same limb always looks the same)
     * @param front painted in front of the other wood (the twigs of crowns)
     * @param back  painted behind the other wood (a shoot growing behind its bough)
     */
    Limb(double[] x, double[] y, double[] half, long seed, boolean front, boolean back) {
        this.front = front;
        this.back = back && !front;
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
        return new Limb(tx, ty, half, seed, front, back).shadedTo(shadedTo).asFiller(filler);
    }

    /** This limb upside down (y to -y). */
    Limb mirrored() {
        double[] my = new double[y.length];
        for (int i = 0; i < y.length; i++) {
            my[i] = -y[i];
        }
        return new Limb(x, my, half, seed, front, back).shadedTo(shadedTo).asFiller(filler);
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

    /**
     * How far the light comes from the limb's right edge (see {@link #band}): 1 if it falls on that edge straight
     * across the limb, -1 on its left edge, 0 along the limb. {@code (lx, ly)}: the direction towards the light
     * (screen coordinates, length 1). The mean along the spine.
     */
    public double across(double lx, double ly) {
        double sum = 0;
        double length = 0;
        for (int i = 1; i < x.length; i++) {
            double step = Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
            double a = side * (nx[i] * lx + ny[i] * ly);
            double b = side * (nx[i - 1] * lx + ny[i - 1] * ly);
            sum += step * 0.5 * (a + b);
            length += step;
        }
        return length == 0 ? -side * lx : sum / length;
    }

    /** {@code true} for the twigs of a crown: they are painted in front of the other wood. */
    public boolean inFront() {
        return front;
    }

    /** This limb, shaded only up to the point {@code last} (-1: all of it); see {@link #bands}. */
    Limb shadedTo(int last) {
        shadedTo = last;
        bands = null;
        return this;
    }

    /** This limb, painted in front of the other wood. */
    Limb toFront() {
        return front ? this : new Limb(x, y, half, seed, true);
    }

    /** {@code true} for a limb painted behind the other wood: the wood of a shoot growing behind its bough. */
    public boolean behind() {
        return back;
    }

    /** This limb, painted behind the other wood (it keeps its shading). */
    Limb toBack() {
        return back ? this : new Limb(x, y, half, seed, false, true).shadedTo(shadedTo).asFiller(filler);
    }

    /** {@code true} for a twig grown into the gaps of the crown ({@link Canopy}), not a shoot or a crown's. */
    public boolean filler() {
        return filler;
    }

    /** This limb, marked as a twig grown into the gaps of the crown (or not). */
    Limb asFiller(boolean filler) {
        this.filler = filler;
        return this;
    }

    /** How far along its spine (from its base) this limb runs inside {@code parent} before it leaves it. */
    double lengthInside(Limb parent) {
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
                return i == 1 && !body.contains(x[0], y[0]) ? 0 : length + hi * step;
            }
            length += step;
        }
        return length;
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
     * grows out of other wood) its two sides and its end only: it joins that wood without a line across.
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
        Path2D.Double p = new Path2D.Double();
        double ex = ny[n - 1] * BAND_OVERRUN;
        double ey = -nx[n - 1] * BAND_OVERRUN;
        p.moveTo(px(0, -1), py(0, -1));
        for (int i = 1; i < n - 1; i++) {
            p.lineTo(px(i, -1), py(i, -1));
        }
        p.lineTo(px(n - 1, -1) + ex, py(n - 1, -1) + ey);
        p.lineTo(px(n - 1, 1) + ex, py(n - 1, 1) + ey);
        for (int i = n - 2; i >= 0; i--) {
            p.lineTo(px(i, 1), py(i, 1));
        }
        return p;
    }

    /**
     * The limb cut lengthwise into {@code count} strips of equal width, from its left edge to its right (for the
     * shading; only up to the point set by {@link #shadedTo}, if any).
     */
    public Path2D[] bands(int count) {
        Path2D[] cached = bands;
        if (cached == null || cached.length != count) {
            cached = new Path2D[count];
            int last = shadedTo < 0 ? x.length - 1 : shadedTo;
            for (int k = 0; k < count; k++) {
                cached[k] = band(-1 + 2.0 * k / count, -1 + 2.0 * (k + 1) / count, BAND_OVERRUN, 0, last, true);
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
        return band(from, to, overrun, first, last, false);
    }

    /** As above; with {@code cut}, the strip also reaches {@code overrun} beyond {@code last}. */
    private Path2D band(double from, double to, double overrun, int first, int last, boolean cut) {
        int n = x.length;
        double so = first == 0 ? overrun : 0;
        double eo = last == n - 1 || cut ? overrun : 0;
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
