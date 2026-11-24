package com.bw.jAncestryChart.layout;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The roots of the {@link LineStyle#TRUNK trunk} style, below the root person's box: a few main roots start
 * together inside the box (where the trunk goes on behind it), come out below it side by side as one swelling
 * foot and part there, each with a couple of thinner rootlets.
 *
 * <p><b>Shape.</b> The middle roots go down steeply, the outer ones spread out flat to the sides, as roots do near
 * the ground. Every root leaves the foot straight down and bends outwards in one even curve, tapering to a point;
 * it never turns back up. Their
 * cross-sections together are about the trunk's (pipe model, as in the crown).
 *
 * <p><b>Size.</b> How far the roots reach sideways ({@code width}) and how deep they go ({@code length}) are
 * settings; a root that would run into a box is made shorter. Everything is seeded with the root person, so the
 * roots always look the same.
 *
 * <p>The roots are wood like the boughs (painted with them, the thinner ones behind the thicker ones), but no
 * shoots grow on them.
 */
final class Roots {

    /** How many main roots part from the foot. */
    static final int MAIN_ROOTS = 5;
    /** Rootlets on every main root. */
    static final int ROOTLETS = 2;
    /** The narrowest and widest spread of the roots, as a share of the root person's box width (each side). */
    static final double MIN_SPREAD = 0.2;
    static final double MAX_SPREAD = 1.2;
    /** How deep the roots go at the shortest and the longest setting. */
    static final double MIN_DEPTH = 25;
    static final double MAX_DEPTH = 200;
    /** How steeply the middle and the outermost roots leave the foot, and how flat they end (from upright). */
    static final double LEAVE = Math.toRadians(35);
    static final double END = Math.toRadians(78);
    /** Points along a root. */
    private static final int POINTS = 24;
    /** Width of the tips. */
    static final double TIP = 1.0;

    private Roots() {
    }

    /**
     * Grows the roots below the root person's box.
     *
     * @param x      where the trunk stands
     * @param edge   the edge of the box the roots come out of (its lower edge, if they grow downwards)
     * @param inside where the trunk starts (inside the box or at its seal): the roots start there too
     * @param dir    1: the roots grow downwards (on the screen), -1: upwards (a chart turned upright later)
     * @param trunk  the trunk's width
     * @param box    the width of the root person's box
     * @param width  how far the roots spread: 0 (narrow) to 1 (wide)
     * @param length how deep they go: 0 (shallow) to 1 (deep); with 0 there are no roots
     * @param boxes  the boxes the roots keep clear of
     * @param seed   the root person's seed
     * @param limbs  receives the wood of the roots
     */
    static void grow(double x, double edge, double inside, double dir, double trunk, double box, double width,
                     double length, List<Rectangle2D> boxes, long seed, List<Limb> limbs) {
        if (length <= 0 || trunk <= 0) {
            return;
        }
        Random random = new Random(seed * 0x9E3779B97F4A7C15L + 71);
        // the rootlets need the main root's own random numbers, whatever happens to it
        double spread = box * (MIN_SPREAD + (MAX_SPREAD - MIN_SPREAD) * width);
        double depth = MIN_DEPTH + (MAX_DEPTH - MIN_DEPTH) * length;
        // the main roots start together inside the box (where the trunk goes on behind it), come out below it
        // side by side as one swelling foot and only then part: the middle ones steep and deep, the outer ones
        // flat and wide
        double rootWidth = trunk * Math.sqrt(1.4 / MAIN_ROOTS);
        double together = 0.4 * trunk + 4;
        for (int k = 0; k < MAIN_ROOTS; k++) {
            double u = -1 + 2.0 * k / (MAIN_ROOTS - 1) + (random.nextDouble() - 0.5) * 0.3 / (MAIN_ROOTS - 1);
            u = Math.max(-1, Math.min(1, u));
            double a = Math.abs(u);
            // the middle root swings a little to one side, the others away from the middle
            double side = a < 0.2 ? (random.nextBoolean() ? 1 : -1) : Math.signum(u);
            double sx = x + u * trunk * 0.28;
            double reachX = u * spread * (0.8 + 0.2 * random.nextDouble())
                    + (a < 0.2 ? side * 0.15 * depth * random.nextDouble() : 0);
            double reachY = depth * (0.35 + 0.65 * Math.pow(1 - a, 1.4)) * (0.85 + 0.3 * random.nextDouble());
            double w = rootWidth * (1.1 - 0.3 * a);
            double end = side * Math.max(Math.toRadians(12), (LEAVE + (END - LEAVE) * a) * a);
            Limb root = null;
            List<double[]> spine = null;
            // a root that would run into a box is made shorter
            for (double scale = 1; scale >= 0.3 - 1e-9 && root == null; scale -= 0.1) {
                spine = root(sx, inside, edge + dir * together, x + reachX * scale,
                        edge + dir * Math.max(reachY * scale, together + 8), end,
                        dir);
                Limb candidate = limb(spine, w, TIP, seed * 31 + k);
                if (!touches(candidate, boxes) || scale <= 0.3 + 1e-9) {
                    root = candidate;
                }
            }
            limbs.add(root);
            // rootlets: thinner roots leaving it further out, outwards and down
            for (int r = 0; r < ROOTLETS; r++) {
                double at = 0.3 + 0.45 * (r + random.nextDouble()) / ROOTLETS;
                int i = (int) Math.round(at * (spine.size() - 1));
                double[] p = spine.get(i);
                double tangent = Math.atan2(spine.get(Math.min(spine.size() - 1, i + 1))[0] - spine.get(Math.max(0,
                        i - 1))[0], (spine.get(Math.min(spine.size() - 1, i + 1))[1] - spine.get(Math.max(0, i - 1))[1])
                        * dir);
                // turned away from the middle (or to either side for the middle root), never upwards
                double turn = (side == 0 ? (r % 2 == 0 ? 1 : -1) : side) * Math.toRadians(25 + 25 * random.nextDouble());
                double angle = Math.max(-END, Math.min(END, tangent + turn));
                double remaining = Math.hypot(reachX, reachY) * (1 - at);
                double len = remaining * (0.35 + 0.25 * random.nextDouble());
                double ex = p[0] + Math.sin(angle) * len;
                double ey = p[1] + dir * Math.cos(angle) * len;
                double arrive = Math.max(-END, Math.min(END, angle + 0.3 * turn));
                List<double[]> twig = curve(p[0], p[1], ex, ey, tangent, arrive, dir);
                Limb rootlet = limb(twig, Math.max(TIP, 2 * root.halfWidth(i) * 0.55), TIP, seed * 131 + k * 7 + r);
                if (!touches(rootlet, boxes)) {
                    limbs.add(rootlet);
                }
            }
        }
    }

    /**
     * Points {@code (x, y)} of a main root: from {@code (x0, y0)} inside the box straight down (or up, for
     * {@code dir} -1) to {@code part}, where it starts to bend, and on to {@code (x1, y1)}, arriving at the angle
     * {@code end} (from straight down; positive: to the right). It always goes on downwards, so its edges never fold.
     */
    private static List<double[]> root(double x0, double y0, double part, double x1, double y1, double end,
                                       double dir) {
        double rest = Math.abs(y1 - part);
        double c2x = x1 - Math.sin(end) * Math.min(Math.abs(x1 - x0), 0.6 * Math.hypot(x1 - x0, rest));
        double c2y = y1 - dir * Math.min(Math.cos(end) * Math.hypot(x1 - x0, rest) * 0.35, 0.8 * rest);
        List<double[]> points = new ArrayList<>();
        for (int i = 0; i < POINTS; i++) {
            double t = (double) i / (POINTS - 1);
            double v = 1 - t;
            points.add(new double[] {
                    v * v * v * x0 + 3 * v * v * t * x0 + 3 * v * t * t * c2x + t * t * t * x1,
                    v * v * v * y0 + 3 * v * v * t * part + 3 * v * t * t * c2y + t * t * t * y1});
        }
        return points;
    }

    /**
     * Points {@code (x, y)} of a root from {@code (x0, y0)} to {@code (x1, y1)}, leaving at the angle {@code leave}
     * and arriving at {@code end} (from straight down, or up for {@code dir} -1; positive: to the right), as a
     * cubic curve; the root always goes on downwards (or upwards), so its edges never fold.
     */
    private static List<double[]> curve(double x0, double y0, double x1, double y1, double leave, double end,
                                        double dir) {
        double length = Math.hypot(x1 - x0, y1 - y0);
        double down = Math.abs(y1 - y0);
        double c1x = x0 + Math.sin(leave) * length * 0.4;
        double c1y = y0 + dir * Math.min(Math.cos(leave) * length * 0.4, 0.5 * down);
        double c2x = x1 - Math.sin(end) * length * 0.35;
        double c2y = y1 - dir * Math.min(Math.cos(end) * length * 0.35, 0.5 * down);
        List<double[]> points = new ArrayList<>();
        for (int i = 0; i < POINTS; i++) {
            double t = (double) i / (POINTS - 1);
            double v = 1 - t;
            points.add(new double[] {
                    v * v * v * x0 + 3 * v * v * t * c1x + 3 * v * t * t * c2x + t * t * t * x1,
                    v * v * v * y0 + 3 * v * v * t * c1y + 3 * v * t * t * c2y + t * t * t * y1});
        }
        return points;
    }

    /** A root along the points, tapering from {@code w1} to a tip {@code w2} wide. */
    private static Limb limb(List<double[]> points, double w1, double w2, long seed) {
        int n = points.size();
        double[] x = new double[n];
        double[] y = new double[n];
        double[] half = new double[n];
        for (int i = 0; i < n; i++) {
            double t = (double) i / (n - 1);
            x[i] = points.get(i)[0];
            y[i] = points.get(i)[1];
            half[i] = 0.5 * (w1 * Math.pow(1 - t, 0.9) + w2 * t);
        }
        return new Limb(x, y, half, seed);
    }

    /** {@code true} if the root touches one of the boxes. */
    private static boolean touches(Limb root, List<Rectangle2D> boxes) {
        for (int i = 0; i < root.size(); i++) {
            double r = root.halfWidth(i);
            for (Rectangle2D b : boxes) {
                if (b.intersects(root.x(i) - r, root.y(i) - r, 2 * r, 2 * r)) {
                    return true;
                }
            }
        }
        return false;
    }
}
