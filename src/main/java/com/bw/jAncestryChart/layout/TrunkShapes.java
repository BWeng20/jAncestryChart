package com.bw.jAncestryChart.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Geometry of one bough of the {@link LineStyle#TRUNK trunk} style: its spine and how its width changes.
 *
 * <p><b>Spine.</b> A spline through a few control points: from the base (where the wood leaves a box)
 * through the next box to where the wood leaves that box again (or, at the outermost generation, to a tip
 * inside the box). It is a monotone cubic spline (Catmull&ndash;Rom tangents limited against overshooting,
 * after Fritsch and Carlson): it never sways back, and it starts and ends exactly upright, so the pieces of
 * wood join without a kink. The spine always moves on in the same vertical direction, so it is a
 * function {@code x(y)}.
 * <ul>
 *   <li><b>Forks.</b> At the foot of the tree the boughs rise straight up together first, as one trunk, and
 *       part gradually. Elsewhere they leave the fork at an angle, as in real trees asymmetrically: the bough
 *       that carries more people continues the trunk almost straight, thinner boughs leave at a wider angle
 *       and swing out sooner. Each bough still starts upright and bends out within about its own width, so
 *       the crotch is rounded. A fork inside a box lets its boughs
 *       cross the box's edge, not its side, at a moderate angle ({@code MAX_EXIT}): they swing out only above
 *       the box. Between that box and the next one the bough is one even arc: its angle swells smoothly to
 *       its steepest in the middle and back, so it enters the next box at a moderate angle as well.</li>
 *   <li><b>Sag.</b> A bough that travels far sideways sags a little: it makes more of its way sideways low,
 *       as if pulled down by its weight, and rises at the end.</li>
 *   <li><b>Through the box.</b> The wood enters the box leaning in from the side it comes from and
 *       straightens up inside, instead of running through it as a straight tube.</li>
 * </ul>
 *
 * <p><b>Width.</b> The half-width tapers from the base to the box as {@code (base·(1−t)^0.85 + tip·t) / 2}
 * and keeps the tip's width through the box; at the foot of the whole tree a flare is added. A bough that tapers
 * on inside the box ({@link Bough#taperInBox()}) reaches the tip's width only at the fork in the box. A thin
 * side bough (low dominance) does not narrow from the trunk's width like a cone: it sheds the trunk's width
 * while it still runs inside the trunk, leaves it about as thick as itself and tapers gently from there on
 * ({@link #sideHalfWidth}).
 *
 * <p><b>Growth</b> ({@link Growth}): a sideways sway, irregular thickness and a branch collar, all from
 * smooth waves seeded with the person's id. They are zero where the bough still overlaps its trunk and fade out smoothly
 * towards the end, so every joint keeps its exact position, width and direction.
 */
final class TrunkShapes {

    /** Taper exponent: a little fuller than linear near the base. */
    static final double TAPER_POWER = 0.85;
    /**
     * A thin side bough, where it leaves the trunk, is this much wider than at its tip (a share of the tip's
     * width); see {@link #sideHalfWidth}.
     */
    static final double SIDE_TAPER = 0.6;
    /** Part of the bough (from the base) that flares at the foot of the tree, at least. */
    static final double FLARE_LENGTH = 0.15;
    /** How much the flare adds to the half-width at the very base, as a share of the base width. */
    static final double FLARE = 0.25;
    /** The flare reaches at most this share of the bough up. */
    static final double MAX_FLARE_LENGTH = 0.35;
    /** How far the wood enters a box from the side it comes from, as a share of its sideways way. */
    static final double LEAN = 0.12;
    /** The largest sag: how much earlier (as a share of its height) a far-reaching bough makes its way. */
    static final double SAG = 0.08;
    /**
     * How a bough leaves a fork: its starting slope as a share of its average slope, from the dominant bough
     * (which continues the trunk almost straight) to the thinnest one (which leaves at the widest angle).
     */
    static final double ANGLE_DOMINANT = 0.3;
    static final double ANGLE_THIN = 1.1;
    /**
     * The widest angle (from upright) at which a bough crosses the edge of the box it forks in: it comes out
     * of the edge, not of the box's side, and swings out only above it.
     */
    static final double MAX_EXIT = Math.toRadians(30);
    /** The steepest slant (from upright) at which a {@link Bough#swung() swung} bough ends. */
    static final double SWUNG_END = Math.toRadians(35);
    /** Points along a swung bough's curve. */
    private static final int SWUNG_SAMPLES = 64;
    /** Points along the arc between two boxes (the spline runs through them), and steps to integrate it. */
    static final int BRIDGE_POINTS = 16;
    private static final int BRIDGE_STEPS = 128;
    /** The shapes of the swell tried, from the most even bend to the broadest (for very flat ways). */
    private static final double[] SWELL_SHAPES = {2, 1.4, 1, 0.7, 0.5, 0.35, 0.25};
    /** Points along the curve inside a box (from the fork to the edge, from the edge to the fork). */
    private static final int INSIDE_POINTS = 6;
    /** Largest sideways sway at sway 1, as a share of the bough's height (and in pixels at most). */
    static final double SWAY_SHARE = 0.06;
    static final double SWAY_MAX = 16;
    /** Largest change of the width at irregularity 1. */
    static final double IRREGULARITY = 0.14;
    /** Largest swelling of a thin bough at collar 1. */
    static final double COLLAR = 0.35;
    /** Spine points per spline segment. */
    static final int SAMPLES_PER_SEGMENT = 14;

    private TrunkShapes() {
    }

    /**
     * Where a bough starts, where it goes and how thick it is.
     *
     * @param bx         base: where the wood forks (inside the box below in an ancestor chart, at the seal in a
     *                   descendant chart, at the top of the root person's box)
     * @param by         base height
     * @param baseWidth  width at the base
     * @param foot       {@code true} at the foot of the whole tree: the wood rises as one upright trunk first
     *                   and flares at its foot; elsewhere the boughs leave the fork at an angle
     * @param baseTop    if the base lies inside a box: the height of the box edge the bough leaves through,
     *                   otherwise {@code NaN}
     * @param topRoom    how far from {@code bx} the bough may cross that edge (it stays inside the box)
     * @param tx         the target box's centre
     * @param entryY     where the bough reaches the target box (its edge; or the tip inside, see {@code through})
     * @param tipWidth   width from where the bough reaches the box on
     * @param through    the wood goes on through the box to {@code (exitX, exitY)}
     * @param maxLean    how far from the box's centre the wood may enter (stays inside the box)
     * @param dominance  1 for the thickest bough of the base, less for thinner ones
     * @param seed       for the person's irregularities
     * @param taperInBox the bough (if it goes on {@code through} the box) tapers on inside the box and reaches the
     *                   tip's width only at {@code (exitX, exitY)}, not where it reaches the box
     * @param swung      the bough is one smooth curve from the fork to {@code (exitX, exitY)} ({@link #swung}),
     *                   not a spline through control points; for the other way hanging below a chart
     */
    record Bough(double bx, double by, double baseWidth, boolean foot, double baseTop, double topRoom,
                 double tx, double entryY, double tipWidth, boolean through, double exitX, double exitY,
                 double maxLean, double dominance, long seed, boolean taperInBox, boolean swung) {

        /** A bough drawn as a spline through control points. */
        Bough(double bx, double by, double baseWidth, boolean foot, double baseTop, double topRoom,
              double tx, double entryY, double tipWidth, boolean through, double exitX, double exitY,
              double maxLean, double dominance, long seed, boolean taperInBox) {
            this(bx, by, baseWidth, foot, baseTop, topRoom, tx, entryY, tipWidth, through, exitX, exitY, maxLean,
                    dominance, seed, taperInBox, false);
        }

        /** A bough that has the tip's width from where it reaches the box on. */
        Bough(double bx, double by, double baseWidth, boolean foot, double baseTop, double topRoom,
              double tx, double entryY, double tipWidth, boolean through, double exitX, double exitY,
              double maxLean, double dominance, long seed) {
            this(bx, by, baseWidth, foot, baseTop, topRoom, tx, entryY, tipWidth, through, exitX, exitY, maxLean,
                    dominance, seed, false);
        }
    }

    /** The limb of a bough. */
    static Limb limb(Bough b, Growth growth) {
        double endY = b.through() ? b.exitY() : b.entryY();
        double height = endY - b.by();
        double sEntry = b.through() ? (b.entryY() - b.by()) / height : 1;
        double lean = b.through()
                ? Math.max(-b.maxLean(), Math.min(b.maxLean(), LEAN * (b.bx() - b.tx()))) : 0;
        double entryX = b.tx() + lean;
        double way = entryX - b.bx();
        double dominance = Math.max(0, Math.min(1, b.dominance()));
        if (b.swung() && b.through()) {
            return finish(b, growth, swung(b), height, sEntry, 0, dominance);
        }

        // at the foot of the tree the boughs rise together as an upright trunk first; the dominant one stays
        // with it longer
        double s1 = b.foot() ? (0.12 + 0.2 * dominance) * sEntry : 0;
        // sag: far-reaching boughs make their way sideways a little lower; gravity points down on the screen,
        // so a bough growing upwards sags towards its base, one growing downwards towards its end
        double reach = Math.abs(way) / Math.max(1, Math.abs(b.entryY() - b.by()));
        double sag = SAG * Math.max(0, Math.min(1, (reach - 0.8) / 2.5));
        double middle = 0.55 + (b.entryY() < b.by() ? -sag : sag);
        double sideways = 0.5 + 0.15 * (1 - dominance);         // thinner boughs swing out sooner

        List<Double> s = new ArrayList<>();
        List<Double> v = new ArrayList<>();
        s.add(0.0);
        v.add(b.bx());
        if (s1 > 0) {
            s.add(s1);
            v.add(b.bx());
        }
        double last = s1;
        double sTop0 = Double.isNaN(b.baseTop()) ? Double.NaN : (b.baseTop() - b.by()) / height;
        if (b.foot() && b.through()) {
            // at the foot of the tree the boughs rise upright from the root's box and part in one even arc each:
            // they leave the trunk gradually (together at first), and no bough turns more tightly than it is
            // thick (a tight turn would fold its inner edge into a corner)
            List<double[]> spine = monotoneCubic(bridged(b, height, 0, sEntry, entryX, way, middle, sideways),
                    SAMPLES_PER_SEGMENT);
            return finish(b, growth, spine, height, sEntry, s1, dominance);
        }
        if (!b.foot() && b.through() && sTop0 > 0.05 && sTop0 < sEntry - 0.12) {
            // forked in a box, on into the next box: the whole way is drawn as smooth curves
            List<double[]> spine = monotoneCubic(bridged(b, height, sTop0, sEntry, entryX, way, middle, sideways),
                    SAMPLES_PER_SEGMENT);
            return finish(b, growth, spine, height, sEntry, s1, dominance);
        }
        // a bough leaves a fork at an angle (the dominant one almost straight, thin ones wider), but it does
        // not start at that angle: it starts upright like the trunk it grows from and bends out within about
        // its own width, so its first cross-section lines up with the trunk's end (no corner sticking out)
        double angle = b.foot() ? 0
                : (ANGLE_DOMINANT + (ANGLE_THIN - ANGLE_DOMINANT) * (1 - dominance)) * way / sEntry;
        double bend = Math.min(0.25 * sEntry, 1.2 * b.baseWidth() / Math.abs(height));
        if (!b.foot() && angle != 0) {
            s.add(bend);
            v.add(b.bx() + angle * bend * 0.5);
            last = bend;
        }
        if (!Double.isNaN(b.baseTop())) {
            // the bough leaves the box it forks in through the box's edge, not through its side
            double sTop = (b.baseTop() - b.by()) / height;
            if (sTop > last + 0.02 && sTop < middle * sEntry - 0.05) {
                double along = way * sTop / (middle * sEntry) * sideways * 0.9;
                double room = Math.max(0, b.topRoom());
                s.add(sTop);
                v.add(b.bx() + Math.max(-room, Math.min(room, along)));
                last = sTop;
            }
        }
        middle = Math.max(last / sEntry + 0.1, Math.min(0.86, middle)) * sEntry;
        s.add(middle);
        v.add(b.bx() + way * sideways);
        if (b.through()) {
            s.add(sEntry);
            v.add(entryX);
            s.add(1.0);
            v.add(b.exitX());
        } else {
            s.add(0.88);
            v.add(b.tx());
            s.add(1.0);
            v.add(b.tx());
        }
        // upright at both ends, so the pieces join without a kink
        List<double[]> spine = monotoneCubic(toArray(s), toArray(v), SAMPLES_PER_SEGMENT, 0, 0);
        return finish(b, growth, spine, height, sEntry, s1, dominance);
    }

    /**
     * The spine {@code {s, x}} of a {@link Bough#swung() swung} bough: one cubic B&eacute;zier curve from the fork
     * {@code (bx, by)} to {@code (exitX, exitY)}, finely sampled. It leaves the fork straight along the wood, with
     * a long handle, so the boughs of a fork leave it together, as one stem, and part gradually; it ends at a
     * slant of at most {@link #SWUNG_END} (and no more than the way itself slants), so it runs into the next box
     * at a slant. In between it bends evenly, without kinks.
     */
    static List<double[]> swung(Bough b) {
        double x0 = b.bx();
        double y0 = b.by();
        double x3 = b.exitX();
        double y3 = b.exitY();
        double dy = y3 - y0;
        double rise = Math.abs(dy);
        double dir = Math.signum(dy);
        double dx = x3 - x0;
        double slant = Math.min(SWUNG_END, Math.atan2(Math.abs(dx), rise));
        double cos = Math.cos(slant);
        // the handles keep the curve moving on in the same vertical direction (so it is a function x(y))
        double h3 = Math.min(0.4 * Math.hypot(dx, dy), 0.5 * rise / Math.max(1e-9, cos));
        double h0 = Math.min(0.5 * rise, rise - cos * h3);
        double x1 = x0;
        double y1 = y0 + dir * h0;
        double x2 = x3 - Math.signum(dx) * Math.sin(slant) * h3;
        double y2 = y3 - dir * cos * h3;
        List<double[]> spine = new ArrayList<>(SWUNG_SAMPLES + 1);
        for (int i = 0; i <= SWUNG_SAMPLES; i++) {
            double t = (double) i / SWUNG_SAMPLES;
            double u = 1 - t;
            double a = u * u * u;
            double c1 = 3 * u * u * t;
            double c2 = 3 * u * t * t;
            double d = t * t * t;
            double x = a * x0 + c1 * x1 + c2 * x2 + d * x3;
            double y = a * y0 + c1 * y1 + c2 * y2 + d * y3;
            spine.add(new double[] {rise == 0 ? t : (y - y0) / dy, x});
        }
        return spine;
    }

    /**
     * The control points {@code {s, v}} of a bough that forks inside a box and goes on into the next box:
     * inside the box it bends smoothly from upright to a moderate angle and leaves through the box's edge (not
     * its side); between the boxes it is one even arc ({@link #bridge}); inside the next box it straightens
     * up smoothly again. The angles at the edges match on both sides, so there is no corner anywhere.
     */
    private static double[][] bridged(Bough b, double height, double sTop, double sEntry, double entryX,
                                      double way, double middle, double sideways) {
        double abs = Math.abs(height);
        // where the bough crosses the edge: towards where it goes, within the room the box leaves
        double midS = Math.max(middle * sEntry, sTop + 0.45 * (sEntry - sTop));
        double along = way * sTop / midS * sideways * 0.9;
        double room = Math.max(0, b.topRoom());
        double xTop = b.bx() + Math.max(-room, Math.min(room, along));
        double rise = (sEntry - sTop) * abs;
        double across = entryX - xTop;
        double side = Math.signum(across);
        double mean = Math.atan2(Math.abs(across), rise);
        // the angle (from upright) at the lower box's edge: moderate, below the arc's mean angle, and no
        // steeper than the way inside the box allows without swinging back (a Hermite curve with an end slope
        // of at most 2.5 times its mean slope does not)
        double inRise = sTop * abs;
        double inWay = (xTop - b.bx()) * side;
        double phiA = inWay > 0 && inRise > 0
                ? Math.min(Math.min(MAX_EXIT, 0.6 * mean), Math.atan(2.5 * inWay / inRise)) : 0;
        // the same at the upper box's edge, where the bough straightens up towards its fork
        double parRise = (1 - sEntry) * abs;
        double parWay = (b.exitX() - entryX) * side;
        double phiB = parWay > 0 ? Math.min(Math.min(MAX_EXIT, 0.6 * mean), Math.atan(2.5 * parWay / parRise)) : 0;

        List<double[]> points = new ArrayList<>();
        points.add(new double[] {0, b.bx()});
        if (sTop > 0) {
            for (int i = 1; i < INSIDE_POINTS; i++) {
                double t = (double) i / INSIDE_POINTS;
                points.add(new double[] {t * sTop, hermite(t, b.bx(), 0, xTop, side * Math.tan(phiA) * inRise)});
            }
            points.add(new double[] {sTop, xTop});
        }
        double lastS = sTop;
        for (double[] p : bridge(Math.abs(across), rise, phiA, phiB)) {
            double si = sTop + p[1] / abs;
            if (si > lastS + 1e-4 && si < sEntry - 1e-4) {
                points.add(new double[] {si, xTop + side * p[0]});
                lastS = si;
            }
        }
        points.add(new double[] {sEntry, entryX});
        for (int i = 1; i < INSIDE_POINTS; i++) {
            double t = (double) i / INSIDE_POINTS;
            points.add(new double[] {sEntry + t * (1 - sEntry),
                    hermite(t, entryX, side * Math.tan(phiB) * parRise, b.exitX(), 0)});
        }
        points.add(new double[] {1, b.exitX()});
        double[][] result = new double[2][points.size()];
        for (int i = 0; i < points.size(); i++) {
            result[0][i] = points.get(i)[0];
            result[1][i] = points.get(i)[1];
        }
        return result;
    }

    private static List<double[]> monotoneCubic(double[][] sv, int perSegment) {
        return monotoneCubic(sv[0], sv[1], perSegment, 0, 0);
    }

    /** The cubic Hermite curve from {@code p0} (slope {@code m0}) to {@code p1} (slope {@code m1}) at {@code t}. */
    private static double hermite(double t, double p0, double m0, double p1, double m1) {
        double t2 = t * t;
        double t3 = t2 * t;
        return (2 * t3 - 3 * t2 + 1) * p0 + (t3 - 2 * t2 + t) * m0 + (-2 * t3 + 3 * t2) * p1 + (t3 - t2) * m1;
    }

    /** The limb along a spine {@code {s, x}}: sway, width, irregular thickness and collar. */
    private static Limb finish(Bough b, Growth growth, List<double[]> spine, double height, double sEntry,
                               double s1, double dominance) {
        Random random = new Random(b.seed());
        Wave sway = new Wave(random);
        Wave thickness = new Wave(random);
        double amplitude = growth.sway() * Math.min(SWAY_MAX, SWAY_SHARE * Math.abs(height));
        int n = spine.size();
        // sway and irregular thickness begin only where the bough has left the trunk: while sibling boughs
        // still overlap, waving edges would cross each other again and again, and that part is hidden in the
        // shared wood anyway; the collar sits there too
        // (a bough that continues the trunk almost straight never leaves its width: its wave begins early);
        // it begins half-way at the latest, so it always has room to stay gentle
        double free = 0.15 * sEntry;
        for (double[] p : spine) {
            if (Math.abs(p[1] - b.bx()) >= b.baseWidth() / 2) {
                free = p[0];
                break;
            }
        }
        double begin = Math.min(Math.max(s1, free), 0.5 * sEntry);
        // where the bough has reached the tip's width: at the box, or (tapering on inside it) at the fork in it
        double tipFrom = b.taperInBox() && b.through() ? 1 : sEntry;
        // the flare at the foot reaches about one and a half times the trunk's width up (however long the way
        // to the parents is), so it swells gently; with roots below the box the foot is there, not here
        boolean flare = b.foot() && growth.rootLength() <= 0;
        double flareLength = Math.max(FLARE_LENGTH,
                Math.min(MAX_FLARE_LENGTH, 1.5 * b.baseWidth() / Math.max(1, Math.abs(height) * sEntry)));
        double[] x = new double[n];
        double[] y = new double[n];
        double[] half = new double[n];
        for (int i = 0; i < n; i++) {
            double si = spine.get(i)[0];
            double u = si <= begin ? 0 : (si - begin) / (1 - begin);   // 0 along the shared trunk
            double fade = Math.pow(Math.sin(Math.PI * u), 2);          // 0 with zero slope at both ends
            x[i] = spine.get(i)[1] + amplitude * fade * sway.at(u);
            y[i] = b.by() + si * height;
            double t = Math.min(1, si / tipFrom);
            double h = halfWidth(t, b.baseWidth(), b.tipWidth(), flare, flareLength);
            if (dominance < 1) {
                // a thin bough sheds the trunk's width while it still runs inside the trunk and leaves it as
                // thick as itself, tapering gently from there on; the thinner, the more so
                double side = sideHalfWidth(t, si / Math.max(1e-9, free), b.baseWidth(), b.tipWidth());
                double plain = halfWidth(t, b.baseWidth(), b.tipWidth(), false);
                double w = 1 - dominance * dominance;
                h += w * (side - plain);
            }
            h *= 1 + growth.irregularity() * IRREGULARITY * fade * thickness.at(u);
            // the collar swells where the bough leaves the trunk; it grows from nothing at the fork itself,
            // so the bough still starts exactly as wide as the trunk
            double centre = Math.max(1e-9, free * 0.8);
            double c = (si - centre) / (0.05 * sEntry);
            double ramp = Math.min(1, si / centre);
            h *= 1 + growth.collar() * COLLAR * (1 - dominance) * Math.exp(-c * c) * ramp * ramp;
            half[i] = h;
        }
        return new Limb(x, y, half, b.seed());
    }

    /**
     * The arc between two boxes, as points {@code (across, up)} from its start towards {@code (across, rise)}
     * (the end point itself is not included). Along it the angle from upright changes smoothly from
     * {@code phiA} at the start to {@code phiB} at the end, swelling to its steepest in the middle (by
     * {@code A·sin(πu)^q} over its length), so it bends evenly, without corners or straight pieces; {@code A}
     * is what makes it reach the end. A very flat way needs a broad swell: {@code q} goes down from 2 until the
     * arc can reach.
     */
    static List<double[]> bridge(double across, double rise, double phiA, double phiB) {
        double target = across / Math.max(1e-9, rise);
        double steepest = Math.toRadians(89) - Math.max(phiA, phiB);
        double q = 2;
        for (double tryQ : SWELL_SHAPES) {
            q = tryQ;
            double[] d = bridgeIntegrals(phiA, phiB, steepest, q);
            if (d[0] / d[1] >= target) {
                break;
            }
        }
        double lo = -Math.min(phiA, phiB);
        double hi = steepest;
        for (int k = 0; k < 40; k++) {
            double mid = 0.5 * (lo + hi);
            double[] d = bridgeIntegrals(phiA, phiB, mid, q);
            if (d[0] / d[1] < target) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        double swell = 0.5 * (lo + hi);
        double[] d = bridgeIntegrals(phiA, phiB, swell, q);
        double length = rise / d[1];
        double stretch = d[0] > 1e-9 ? across / (length * d[0]) : 0;    // 1 unless even the broadest is too steep
        List<double[]> points = new ArrayList<>();
        double x = 0;
        double y = 0;
        int n = BRIDGE_STEPS;
        int every = n / BRIDGE_POINTS;
        for (int i = 0; i < n; i++) {
            double phi = bridgeAngle(phiA, phiB, swell, q, (i + 0.5) / n);
            x += Math.sin(phi) * length / n * stretch;
            y += Math.cos(phi) * length / n;
            if ((i + 1) % every == 0 && i + 1 < n) {
                points.add(new double[] {x, y});
            }
        }
        return points;
    }

    /** The angle (from upright) at {@code u} (0..1 along its length) of the arc between two boxes. */
    private static double bridgeAngle(double phiA, double phiB, double swell, double q, double u) {
        return phiA + (phiB - phiA) * (1 - Math.cos(Math.PI * u)) / 2 + swell * Math.pow(Math.sin(Math.PI * u), q);
    }

    /** The way across and up of an arc between two boxes of length 1. */
    private static double[] bridgeIntegrals(double phiA, double phiB, double swell, double q) {
        double x = 0;
        double y = 0;
        for (int i = 0; i < BRIDGE_STEPS; i++) {
            double phi = bridgeAngle(phiA, phiB, swell, q, (i + 0.5) / BRIDGE_STEPS);
            x += Math.sin(phi) / BRIDGE_STEPS;
            y += Math.cos(phi) / BRIDGE_STEPS;
        }
        return new double[] {x, y};
    }

    private static double[] toArray(List<Double> values) {
        return values.stream().mapToDouble(Double::doubleValue).toArray();
    }

    /** A smooth irregular wave between about -1 and 1: two sines with random frequencies and phases. */
    private record Wave(double f1, double p1, double f2, double p2) {

        Wave(Random random) {
            this(0.7 + 0.6 * random.nextDouble(), random.nextDouble() * 2 * Math.PI,
                    1.8 + random.nextDouble(), random.nextDouble() * 2 * Math.PI);
        }

        double at(double u) {
            return 0.65 * Math.sin(2 * Math.PI * f1 * u + p1) + 0.35 * Math.sin(2 * Math.PI * f2 * u + p2);
        }
    }

    /**
     * Half the width at {@code t} (0 at the base, 1 at the tip): power taper, plus (if wanted) the flare at
     * the base.
     */
    static double halfWidth(double t, double baseWidth, double tipWidth, boolean flare) {
        return halfWidth(t, baseWidth, tipWidth, flare, FLARE_LENGTH);
    }

    /** As above, with a flare reaching {@code flareLength} (a share of the bough) up. */
    static double halfWidth(double t, double baseWidth, double tipWidth, boolean flare, double flareLength) {
        double half = 0.5 * (baseWidth * Math.pow(1 - t, TAPER_POWER) + tipWidth * t);
        if (flare && t < flareLength) {
            double f = (flareLength - t) / flareLength;
            half += f * f * baseWidth * FLARE;
        }
        return half;
    }

    /**
     * Half the width of a thin side bough at {@code t} (0 at the base, 1 at the tip): its own width, a little
     * more towards the base ({@link #SIDE_TAPER}), plus what it has of the trunk's width at the base. That share
     * is gone at {@code inTrunk} 1, where the bough leaves the trunk (0 at the base), so it shows as a bough of
     * its own, not as a cone narrowing from the trunk's width.
     */
    static double sideHalfWidth(double t, double inTrunk, double baseWidth, double tipWidth) {
        double own0 = Math.min(baseWidth, tipWidth * (1 + SIDE_TAPER));
        double own = Math.min(own0, tipWidth * (1 + SIDE_TAPER * (1 - t)));
        double rest = Math.max(0, 1 - inTrunk);
        return 0.5 * (own + (baseWidth - own0) * rest * rest);
    }

    /**
     * Samples the monotone cubic spline (Fritsch&ndash;Carlson) through the points {@code (s[k], v[k])}:
     * a cubic Hermite spline with Catmull&ndash;Rom-like tangents that are limited so that the curve never
     * overshoots &ndash; between two control points it stays between their values, and where two
     * neighbouring values are equal it runs flat.
     *
     * @param s          increasing parameter values
     * @param perSegment samples per segment; the last control point is added at the end
     * @param flatEnds   the curve starts and ends flat (for the spine: upright)
     * @return {@code {s, v}} pairs
     */
    static List<double[]> monotoneCubic(double[] s, double[] v, int perSegment, boolean flatEnds) {
        return flatEnds ? monotoneCubic(s, v, perSegment, 0, 0)
                : monotoneCubic(s, v, perSegment, Double.NaN, Double.NaN);
    }

    /**
     * Like {@link #monotoneCubic(double[], double[], int, boolean)}, with the slopes at the start and the
     * end given ({@code NaN}: the slope of the first or last segment); they are limited like all others.
     */
    static List<double[]> monotoneCubic(double[] s, double[] v, int perSegment, double startSlope,
                                        double endSlope) {
        int n = s.length;
        double[] d = new double[n - 1];
        for (int k = 0; k < n - 1; k++) {
            d[k] = (v[k + 1] - v[k]) / (s[k + 1] - s[k]);
        }
        double[] m = new double[n];
        m[0] = Double.isNaN(startSlope) ? d[0] : startSlope;
        m[n - 1] = Double.isNaN(endSlope) ? d[n - 2] : endSlope;
        for (int k = 1; k < n - 1; k++) {
            m[k] = d[k - 1] * d[k] <= 0 ? 0 : (d[k - 1] + d[k]) / 2;
        }
        for (int k = 0; k < n - 1; k++) {
            if (d[k] == 0) {
                m[k] = 0;
                m[k + 1] = 0;
                continue;
            }
            double a = m[k] / d[k];
            double b = m[k + 1] / d[k];
            double r = a * a + b * b;
            if (r > 9) {
                double tau = 3 / Math.sqrt(r);
                m[k] = tau * a * d[k];
                m[k + 1] = tau * b * d[k];
            }
        }
        List<double[]> out = new ArrayList<>();
        for (int k = 0; k < n - 1; k++) {
            double h = s[k + 1] - s[k];
            for (int i = 0; i < perSegment; i++) {
                // denser near the control points: the curve turns upright exactly at the ends of a bough, and
                // the samples there show it
                double t = (1 - Math.cos(Math.PI * i / perSegment)) / 2;
                double t2 = t * t;
                double t3 = t2 * t;
                double value = (2 * t3 - 3 * t2 + 1) * v[k] + (t3 - 2 * t2 + t) * h * m[k]
                        + (-2 * t3 + 3 * t2) * v[k + 1] + (t3 - t2) * h * m[k + 1];
                out.add(new double[] {s[k] + h * t, value});
            }
        }
        out.add(new double[] {s[n - 1], v[n - 1]});
        return out;
    }
}
