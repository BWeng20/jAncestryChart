package com.bw.jAncestryChart.layout;

import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Twigs with leaves for the {@link LineStyle#TRUNK trunk} style: the crowns where the tree ends (at the
 * outermost people of the chart) and the shoots that grow from the wood into free space ({@link Shoots}).
 *
 * <p><b>Crowns.</b> The wood to an outermost person does not stop: its stem branches deep inside the box.
 * The first twigs fan out evenly over a wide angle (up to about 60&deg;); each rises in the middle of the
 * box first, leaves it through its top edge (not its side) and only then swings out, with its own length.
 * Then the wood branches on, {@value #DEPTH} levels deep in all.
 *
 * <p><b>Twigs.</b> Every twig forks into two (now and then three) thinner ones, each about
 * {@value #SHORTER} as long and {@value #THINNER} as thick as the twig it grows from (so the pipe model goes
 * on into the twigs). They spread at 22&ndash;38&deg;, but turn back towards the light (upwards in an
 * ancestor chart, downwards in a descendant chart, which is grown hanging and then turned upright): each keeps only
 * {@value #UPRIGHT} of its twig's tilt away from the light, so a crown stays round; never more than
 * {@value #MAX_ANGLE}&deg; from the light. Twigs start exactly where their twig ends, each with its own length
 * (70&ndash;130%); every twig ends rounded, so no corner shows in a fork and the outermost twigs end
 * naturally.
 *
 * <p><b>Around the box.</b> Where there is room beside an outermost box, twigs also grow out of its sides
 * and turn towards the light beside it, so the crown wraps round the box. Crowns differ in height, so that a
 * row of them does not form an even line. Leaves may lie on a box: they are painted behind it.
 *
 * <p><b>Room.</b> A crown may grow on behind the boxes of the next row (they are painted over it). Sideways,
 * every crown gets its own territory: the space to a neighbouring crown at the same height is shared in proportion
 * to their sizes, and each may reach {@value #OVERLAP} times its share into it, so neighbouring crowns overlap a
 * little. A crown wider than its territory is narrowed on that side; one with more room on one side leans a little
 * towards it. The leaves move with their twigs and keep their shape.
 *
 * <p><b>Leaves</b> sit at the ends of the outermost twigs (one along the twig, two to the sides) and along
 * the outer twigs, varying a little in size, angle and colour. Everything is seeded, so the crowns always
 * look the same.
 *
 * <p>These leaves give the crowns their shape (crowns and shoots are fitted by them). The foliage that is painted
 * grows from them ({@link Foliage}).
 */
final class Crowns {

    /** Height of a full crown at foliage 1. */
    static final double HEIGHT = 110;
    /**
     * Neighbouring crowns overlap: each may reach this much further into the space between them than its share
     * (1: they would just touch).
     */
    static final double OVERLAP = 1.35;
    /** Distance kept from the boxes of the next row. */
    static final double MARGIN = 6;
    /** Levels of branching after the stem of a crown. */
    static final int DEPTH = 3;
    static final double SHORTER = 0.72;
    static final double THINNER = 0.72;
    /** The widest a twig may turn from the light, in degrees. */
    static final double MAX_ANGLE = 62;
    /** How much of its parent's tilt away from the light a twig keeps. */
    static final double UPRIGHT = 0.55;
    /** Thinnest twig. */
    static final double MIN_TWIG = 0.9;
    /** Shoots longer than this branch three levels deep. */
    static final double SHOOT_DEEP = 70;
    /** Points of a twig's curve; its rounded end follows. */
    private static final int POINTS = 9;
    /** Index of a twig's end (where its own twigs start); the rounded end lies beyond it. */
    static final int END = POINTS - 1;
    /** Points of the rounded end. */
    private static final int CAP = 4;
    /** Where the stem branches: this share of its way from the fork to the box's edge, at most. */
    static final double BRANCH_DEPTH = 0.55;
    /**
     * How much of its angle to the light the stem of a shoot or big branch turns along its length, and the most
     * it turns.
     */
    static final double SHOOT_BEND = 0.55;
    static final double SHOOT_BEND_MAX = Math.toRadians(70);
    /** The same for a big branch: it reaches out further before it rises (its crown needs room beside the boxes). */
    static final double BRANCH_BEND = 0.3;
    /** Points of the stem of a shoot or big branch (more than a twig's: its collar must be smooth). */
    private static final int STEM_POINTS = 25;
    /** How much the stem of a shoot or big branch swells where it leaves its bough (the branch collar). */
    static final double COLLAR = 0.7;
    /** The most of a stem that may run inside its bough (as a share of its length). */
    private static final double MOST_INSIDE = 0.45;
    /**
     * How long a stem is taken to be (beyond its part in the bough) when deciding how far it swings out: the same
     * for every length, so a shoot keeps its direction when it is made longer or shorter.
     */
    private static final double SWING_REACH = 60;
    /** The end of a stem points at least this far from its bough, on its own side (it never turns across it). */
    static final double OFF_BOUGH = Math.toRadians(25);
    /** How far a crown leans towards the side where it has more room, as a share of its height. */
    static final double LEAN = 0.25;
    /** The least free space beside a box for a twig to grow out of its side. */
    static final double SIDE_MIN = 18;

    private Crowns() {
    }

    /**
     * A crown to grow: where the wood ends inside an outermost box.
     *
     * @param x       the stem's position (the box's centre)
     * @param forkY   where the wood ends inside the box (the stem starts there)
     * @param edgeY   the box's edge the crown grows out through
     * @param dir     -1: the crown grows upwards (ancestors), 1: it hangs downwards (descendants)
     * @param width   the wood's width at the stem
     * @param room    free space beyond the edge
     * @param halfBox half the box's width: the first twigs leave the box through its edge, not its side
     * @param sideLeft  free space beside the box on the left (shared with a crown on the other side of a gap)
     * @param sideRight free space beside the box on the right
     * @param seed    the person's seed
     */
    record Request(double x, double forkY, double edgeY, double dir, double width, double room, double halfBox,
                   double sideLeft, double sideRight, long seed) {
    }

    /** How far a crown may reach sideways from its stem, as a share of its height. */
    static double span(double height) {
        return span(height, 1);
    }

    /** As above, for crowns spread wider ({@code spread} > 1) or narrower than usual. */
    static double span(double height, double spread) {
        return 0.9 * height * spread;
    }

    /** The height a crown wants at the given foliage, before the room limits it. */
    static double wanted(double foliage) {
        return HEIGHT * (0.45 + 0.55 * foliage);
    }

    /** The direction of the light (radians, screen coordinates): up for -1, down for 1. */
    static double light(double dir) {
        return dir < 0 ? -Math.PI / 2 : Math.PI / 2;
    }

    /** The longest leaf at the given foliage. */
    static double leafLength(double foliage) {
        return 12 * (0.85 + 0.3 * foliage);
    }

    /** The height of a crown: as wanted, but within the room beyond its box (0: no room for a crown). */
    static double height(Request r, double foliage) {
        double height = Math.min(wanted(foliage), r.room() - MARGIN - (7 + 3 * foliage));
        return height < 8 ? 0 : height;
    }

    /**
     * Grows all crowns of a chart, each within its territory.
     *
     * @param twigs  receives the twigs (painted in front of the other wood)
     * @param leaves receives the leaves
     */
    static void growAll(List<Request> requests, double foliage, List<Limb> twigs, List<Leaf> leaves) {
        growAll(requests, foliage, twigs, leaves, null, null);
    }

    /**
     * As above; {@code twigOwners} and {@code leafOwners} (if not {@code null}) receive, for every twig and leaf
     * added, the index of the request it belongs to.
     */
    static void growAll(List<Request> requests, double foliage, List<Limb> twigs, List<Leaf> leaves,
                        List<Integer> twigOwners, List<Integer> leafOwners) {
        growAll(requests, foliage, 1, twigs, leaves, twigOwners, leafOwners);
    }

    /**
     * As above, the crowns spread sideways by {@code spread} (1: as they grow; more: wider, reaching into the
     * neighbouring crowns' territory as far; less: narrower). Their height stays.
     */
    static void growAll(List<Request> requests, double foliage, double spread, List<Limb> twigs, List<Leaf> leaves,
                        List<Integer> twigOwners, List<Integer> leafOwners) {
        growAll(requests, foliage, spread, null, twigs, leaves, twigOwners, leafOwners);
    }

    /**
     * As above; a crown reaches sideways no further than {@code envelope} (if not {@code null}) at its middle height,
     * nor do the twigs out of its box's sides: at the sides of the tree the crowns are narrower.
     */
    static void growAll(List<Request> requests, double foliage, double spread, Envelope envelope, List<Limb> twigs,
                        List<Leaf> leaves, List<Integer> twigOwners, List<Integer> leafOwners) {
        if (envelope != null) {
            List<Request> within = new ArrayList<>(requests.size());
            for (Request r : requests) {
                // beside the box only as far as the outline reaches there
                double y = r.edgeY() - r.dir() * 0.25 * Math.abs(r.edgeY() - r.forkY());
                within.add(new Request(r.x(), r.forkY(), r.edgeY(), r.dir(), r.width(), r.room(), r.halfBox(),
                        Math.max(0, Math.min(r.sideLeft(), r.x() - r.halfBox() - envelope.left(y))),
                        Math.max(0, Math.min(r.sideRight(), envelope.right(y) - r.x() - r.halfBox())), r.seed()));
            }
            requests = within;
        }
        int n = requests.size();
        double[] heights = new double[n];
        for (int i = 0; i < n; i++) {
            // crowns differ in height, so that they do not form an even line
            double vary = 0.6 + 0.4 * new Random(requests.get(i).seed() * 0x5DEECE66DL + 11).nextDouble();
            heights[i] = height(requests.get(i), foliage) * vary;
            if (heights[i] < 8) {
                heights[i] = 0;
            }
        }
        for (int i = 0; i < n; i++) {
            if (heights[i] <= 0) {
                continue;
            }
            Request r = requests.get(i);
            double[] territory = territory(requests, heights, i, spread);
            if (envelope != null) {
                // within the outline at the crown's middle height (but always a little over its box)
                double mid = r.edgeY() + r.dir() * heights[i] / 2;
                double least = 0.6 * r.halfBox();
                territory[0] = Math.max(least, Math.min(territory[0], r.x() - envelope.left(mid)));
                territory[1] = Math.max(least, Math.min(territory[1], envelope.right(mid) - r.x()));
            }
            List<Limb> crownTwigs = new ArrayList<>();
            List<Leaf> crownLeaves = new ArrayList<>();
            Limb stem = grow(r, heights[i], foliage, crownTwigs, crownLeaves);
            spread(r, heights[i], spread, crownTwigs, crownLeaves);
            fit(r, heights[i], territory[0], territory[1], crownTwigs, crownLeaves);
            // twigs out of the box's sides, where there is room beside it: the crown wraps round the box
            sides(r, stem, heights[i], foliage, crownTwigs, crownLeaves);
            for (Limb twig : crownTwigs) {
                twigs.add(twig.toFront());
                if (twigOwners != null) {
                    twigOwners.add(i);
                }
            }
            for (Leaf leaf : crownLeaves) {
                leaves.add(leaf);
                if (leafOwners != null) {
                    leafOwners.add(i);
                }
            }
        }
    }

    /**
     * How far crown {@code i} may reach to the left and to the right: up to the neighbouring crowns at the
     * same height (the space between two crowns shared in proportion to their sizes), at most
     * {@link #span}.
     */
    static double[] territory(List<Request> requests, double[] heights, int i) {
        return territory(requests, heights, i, 1);
    }

    /** As above, for crowns spread by {@code spread}: wider ones reach into their neighbours' share as far. */
    static double[] territory(List<Request> requests, double[] heights, int i, double spread) {
        Request r = requests.get(i);
        double h = heights[i];
        double left = span(h, spread);
        double right = span(h, spread);
        double from = Math.min(r.edgeY(), r.edgeY() + r.dir() * h);
        double to = Math.max(r.edgeY(), r.edgeY() + r.dir() * h);
        for (int j = 0; j < requests.size(); j++) {
            Request o = requests.get(j);
            if (j == i || heights[j] <= 0 || o.dir() != r.dir()) {
                continue;
            }
            double oFrom = Math.min(o.edgeY(), o.edgeY() + o.dir() * heights[j]);
            double oTo = Math.max(o.edgeY(), o.edgeY() + o.dir() * heights[j]);
            if (oTo <= from || oFrom >= to) {
                continue;                              // not at the same height
            }
            double dx = o.x() - r.x();
            double share = dx * h / (h + heights[j]) * OVERLAP * Math.max(1, spread);
            if (dx > 0) {
                right = Math.min(right, share);
            } else if (dx < 0) {
                left = Math.min(left, -share);
            }
        }
        return new double[] {left, right};
    }

    /**
     * Twigs growing out of the sides of the box (where there is room beside it): each leaves the stem inside
     * the box, comes out through the box's side and turns towards the light beside it, with twigs and leaves
     * of its own. They stay within the free space beside the box.
     */
    private static void sides(Request r, Limb stem, double height, double foliage, List<Limb> twigs,
                              List<Leaf> leaves) {
        double dir = r.dir();
        double light = light(dir);
        double w = Math.max(MIN_TWIG, r.width() * 0.8 * THINNER * 0.9);
        for (int side = -1; side <= 1; side += 2) {
            // each side draws its own random numbers: whether one side grows (which depends on the foliage) does
            // not change the other
            Random random = new Random(r.seed() * 0x9E3779B97F4A7C15L + 23 + side);
            double free = side < 0 ? r.sideLeft() : r.sideRight();
            if (free < SIDE_MIN || random.nextDouble() > 0.4 + 0.6 * foliage) {
                continue;
            }
            // from the stem inside the box, out through its side, then up (or down) beside it
            int at = (int) Math.round(END * (0.35 + 0.4 * random.nextDouble()));
            double sx = stem.x(at);
            double sy = stem.y(at);
            double exitX = r.x() + side * r.halfBox();
            double exitY = sy + dir * 4;
            double outX = exitX + side * free * (0.35 + 0.2 * random.nextDouble());
            double outY = exitY + dir * height * (0.2 + 0.15 * random.nextDouble());
            Limb twig = curve(sx, sy, sx + side * r.halfBox() * 0.5, sy, exitX, exitY, outX, outY, w,
                    Math.max(MIN_TWIG, w * THINNER), r.seed() * 31 + 200 + side);
            twigs.add(twig);
            double heading = Math.atan2(outY - exitY, outX - exitX);
            branch(twig, heading, light, Math.min(0.24 * height, 0.4 * free), w * THINNER, 2, foliage, random,
                    r.seed() + side, twigs, leaves);
        }
    }

    /** One crown, before it is fitted into its territory; returns its stem. */
    private static Limb grow(Request r, double height, double foliage, List<Limb> twigs, List<Leaf> leaves) {
        Random random = new Random(r.seed() * 0x2545F4914F6CDD1DL + 17);
        double dir = r.dir();
        double light = light(dir);
        // the stem branches deep inside the box
        double toEdge = Math.abs(r.edgeY() - r.forkY());
        double inside = toEdge * BRANCH_DEPTH * (0.7 + 0.3 * random.nextDouble());
        double by = r.edgeY() - dir * inside;
        Limb stem = twig(r.x(), r.forkY(), light, Math.abs(by - r.forkY()), r.width(), r.width() * 0.8, 0,
                r.seed());
        twigs.add(stem);

        // the first twigs fan out evenly over a wide angle; each rises in the middle of the box, leaves it
        // through its edge and swings out only then
        int count = random.nextDouble() < 0.55 + 0.3 * foliage ? 3 : 2;
        double fan = Math.toRadians(42 + 18 * random.nextDouble());
        double w = Math.max(MIN_TWIG, r.width() * 0.8 * THINNER);
        double room = Math.max(0, r.halfBox() - w / 2 - 4);
        for (int i = 0; i < count; i++) {
            double a = -fan + 2 * fan * i / (count - 1) + Math.toRadians((random.nextDouble() - 0.5) * 12);
            double h = light + a;
            double exitX = r.x() + Math.max(-room, Math.min(room, Math.tan(a) * inside * 0.8));
            double out = 0.34 * height * (0.7 + 0.6 * random.nextDouble());
            double endX = exitX + Math.cos(h) * out;
            double endY = r.edgeY() + Math.sin(h) * out;
            Limb twig = curve(stem.x(END), stem.y(END), r.x(), stem.y(END) - dir * 0.55 * inside, exitX, r.edgeY(),
                    endX, endY, w, Math.max(MIN_TWIG, w * THINNER), r.seed() * 31 + 100 + i);
            twigs.add(twig);
            branch(twig, h, light, 0.27 * height, w * THINNER, DEPTH - 1, foliage, random, r.seed(), twigs, leaves);
        }
        return stem;
    }

    /**
     * Fits a grown crown into its territory: narrowed on a side where it reaches too far, leaning a little
     * towards the side with more room. Only what lies beyond the box's edge leans; the leaves move with their
     * twigs and keep their shape.
     */
    private static void fit(Request r, double height, double left, double right, List<Limb> twigs,
                             List<Leaf> leaves) {
        double reachLeft = 0;
        double reachRight = 0;
        for (Limb twig : twigs) {
            for (int k = 0; k < twig.size(); k++) {
                double d = twig.x(k) - r.x();
                reachLeft = Math.max(reachLeft, -d);
                reachRight = Math.max(reachRight, d);
            }
        }
        for (Leaf leaf : leaves) {
            double d = leaf.midrib().getX1() - r.x();
            reachLeft = Math.max(reachLeft, -d);
            reachRight = Math.max(reachRight, d);
        }
        // the lean moves the crown towards the roomier side: that much less room is left on that side
        double lean = LEAN * height * Math.max(-1, Math.min(1, (right - left) / Math.max(1, right + left)));
        double roomLeft = Math.max(1, left + Math.min(0, lean));
        double roomRight = Math.max(1, right - Math.max(0, lean));
        double squeezeLeft = reachLeft > roomLeft ? roomLeft / reachLeft : 1;
        double squeezeRight = reachRight > roomRight ? roomRight / reachRight : 1;
        if (squeezeLeft == 1 && squeezeRight == 1 && Math.abs(lean) < 0.5) {
            return;
        }
        Shift shift = (x, y) -> {
            double d = x - r.x();
            double beyond = Math.max(0, (r.edgeY() - y) * -r.dir());     // how far beyond the box's edge
            return r.x() + d * (d < 0 ? squeezeLeft : squeezeRight) + lean * Math.min(1, beyond / height);
        };
        move(shift, twigs, leaves);
    }

    /**
     * Spreads a grown crown sideways by {@code spread}: what lies beyond the box's edge moves away from the stem (or
     * towards it), the more the further out, fully from a third of the crown's height on; the twigs leave the box as
     * before. The leaves move with their twigs and keep their shape.
     */
    private static void spread(Request r, double height, double spread, List<Limb> twigs, List<Leaf> leaves) {
        if (spread == 1) {
            return;
        }
        move((x, y) -> {
            double beyond = Math.max(0, (r.edgeY() - y) * -r.dir());
            return r.x() + (x - r.x()) * (1 + (spread - 1) * Math.min(1, beyond / (height / 3)));
        }, twigs, leaves);
    }

    /** Moves the twigs and leaves of a crown sideways by {@code shift}; a leaf moves as the point it grows from. */
    private static void move(Shift shift, List<Limb> twigs, List<Leaf> leaves) {
        for (int t = 0; t < twigs.size(); t++) {
            Limb twig = twigs.get(t);
            double[] x = new double[twig.size()];
            double[] y = new double[twig.size()];
            double[] half = new double[twig.size()];
            for (int k = 0; k < twig.size(); k++) {
                x[k] = shift.x(twig.x(k), twig.y(k));
                y[k] = twig.y(k);
                half[k] = twig.halfWidth(k);
            }
            twigs.set(t, new Limb(x, y, half, twig.seed()));
        }
        for (int l = 0; l < leaves.size(); l++) {
            Leaf leaf = leaves.get(l);
            Line2D rib = leaf.midrib();
            double dx = shift.x(rib.getX1(), rib.getY1()) - rib.getX1();
            leaves.set(l, new Leaf(new Path2D.Double(AffineTransform.getTranslateInstance(dx, 0)
                    .createTransformedShape(leaf.shape())),
                    new Line2D.Double(rib.getX1() + dx, rib.getY1(), rib.getX2() + dx, rib.getY2()), leaf.tone(),
                    leaf.behind()));
        }
    }

    /** Where a point of a crown goes when the crown is spread or fitted into its territory. */
    private interface Shift {
        double x(double x, double y);
    }

    /**
     * A shoot growing from the wood into free space: a stem leaving in the direction {@code heading} and
     * bending up towards the light, then branching two levels deep (three if it is long), its twigs turning
     * towards the light. Its first twigs fork evenly around the stem's end, so the crown goes on straight from
     * the stem.
     *
     * @param base    where its stem starts, inside the bough
     * @param length  how far the shoot may reach
     * @param deep    it branches three levels deep (a long shoot), otherwise two; decided by the room it has,
     *                not by {@code length}, so a shoot made smaller to fit keeps its shape
     * @param width   the stem's width
     * @param light   where the light comes from (radians, screen coordinates; see {@link #light})
     */
    static void shoot(Base base, double x, double y, double heading, double length, boolean deep, double width,
                      double light, double foliage, long seed, List<Limb> twigs, List<Leaf> leaves) {
        Random random = new Random(seed * 0x2545F4914F6CDD1DL + 29);
        double end = offBough(base, heading, bentEnd(heading, light, SHOOT_BEND, random));
        Limb stem = stem(base, x, y, heading, end, 0.45 * length, width, width * 0.85, seed);
        twigs.add(stem);
        int depth = deep ? 3 : 2;
        double first = 0.55 * length / (depth == 3 ? 1 + SHORTER + SHORTER * SHORTER : 1 + SHORTER);
        // its first twigs fork evenly around the stem's end: the crown goes on straight from the stem
        branch(stem, end, light, first, width * 0.85 * THINNER, depth, foliage, random, seed, twigs, leaves, 1);
    }

    /**
     * Where the stem of a shoot or big branch starts: inside the bough it grows from, leaving it at a slant in
     * the direction the bough grows ("departure"), so it swings out of the bough instead of standing across it.
     */
    record Base(double x, double y, double departure, double along, Limb bough) {
    }

    /**
     * {@code end}, but kept at least {@link #OFF_BOUGH} away from the bough's direction ({@code base.along()}) on
     * the side where the shoot heads: bent towards the light, a stem must not turn across its own bough.
     */
    static double offBough(Base base, double heading, double end) {
        return offBough(base.along(), heading, end);
    }

    /** As above, for a bough growing in the direction {@code along}. */
    static double offBough(double along, double heading, double end) {
        double side = Math.signum(angleBetween(along, heading));
        double off = angleBetween(along, end) * side;
        return off >= OFF_BOUGH ? end : along + side * OFF_BOUGH;
    }

    /**
     * A big branch growing from a thick bough: a stem that swings out of the bough and bends up towards the
     * light, then a crown of its own, branching three levels deep; its first twigs fork evenly around the stem's
     * end, so the crown goes on straight from the stem. Stem and crown are part of the wood (not in front).
     *
     * @param base   where its stem starts, inside the bough
     * @param length how far the branch may reach
     * @param width  the stem's width (without its collar)
     * @param stems  receives the stem
     * @param light  where the light comes from (radians, screen coordinates; see {@link #light})
     * @param twigs  receives the twigs of its crown
     */
    static void bigBranch(Base base, double x, double y, double heading, double length, double width, double light,
                          double foliage, long seed, List<Limb> stems, List<Limb> twigs, List<Leaf> leaves) {
        Random random = new Random(seed * 0x2545F4914F6CDD1DL + 41);
        // the stem swings out of the bough and bends up towards the light; its crown forks evenly around its
        // end, so it goes on straight from the stem
        double end = offBough(base, heading, bentEnd(heading, light, BRANCH_BEND, random));
        Limb stem = stem(base, x, y, heading, end, (0.32 + 0.1 * random.nextDouble()) * length, width,
                width * 0.75, seed);
        stems.add(stem);
        List<Limb> crown = new ArrayList<>();
        branch(stem, end, light, 0.42 * length / (1 + SHORTER), width * 0.75 * THINNER, DEPTH, foliage, random,
                seed, crown, leaves, 1);
        twigs.addAll(crown);
    }

    /**
     * A stem from the base leaving in the direction {@code start} and ending, {@code reach} away in the direction
     * {@code chord}, in the direction {@code end}.
     */
    private static Limb arc(Base base, double start, double chord, double end, double reach, double w1, double w2,
                            long seed) {
        double ex = base.x() + Math.cos(chord) * reach * 0.97;
        double ey = base.y() + Math.sin(chord) * reach * 0.97;
        return curve(base.x(), base.y(), base.x() + Math.cos(start) * reach / 3,
                base.y() + Math.sin(start) * reach / 3, ex - Math.cos(end) * reach / 3,
                ey - Math.sin(end) * reach / 3, ex, ey, w1, w2, seed, STEM_POINTS);
    }

    /** The index of the end of a twig or stem's spine, where its own twigs start (its rounded end follows). */
    static int end(Limb limb) {
        return limb.size() - 1 - CAP;
    }

    /**
     * Where the stem of a shoot or branch leaving in the direction {@code heading} ends up pointing: turned
     * towards the light by the share {@code share} (plus up to 0.1) of its angle to it, by at most
     * {@link #SHOOT_BEND_MAX}.
     */
    private static double bentEnd(double heading, double light, double share, Random random) {
        double turn = angleBetween(heading, light) * (share + 0.1 * random.nextDouble());
        return heading + Math.max(-SHOOT_BEND_MAX, Math.min(SHOOT_BEND_MAX, turn));
    }

    /**
     * The stem of a shoot or big branch. Its crown sits where a stem leaving the wood at {@code (x, y)} in the
     * direction {@code heading} and bending in an even arc until it points to {@code end} would end
     * ({@code length} long). The stem itself starts at the {@link Base} inside the bough and leaves it at a
     * slant, in the bough's direction; it swings out towards its crown, tapering from {@code w1} to {@code w2},
     * and swells where it leaves the bough (its collar), so that its edges run smoothly into the bough's.
     */
    private static Limb stem(Base base, double x, double y, double heading, double end, double length, double w1,
                             double w2, long seed) {
        // an even arc from the departure to the end's direction, as long as the stem plus its part in the bough;
        // if most of it would run inside the bough (where the bough itself grows towards the light), it swings
        // further out, towards the heading it leaves the wood in
        double start = base.departure();
        double inBough = Math.hypot(x - base.x(), y - base.y());
        double even = start + angleBetween(start, end) / 2;
        // how far it swings out is decided at one length for all (so its direction does not change with it)
        double chord = even;
        for (double share = 0; share <= 1 + 1e-9; share += 0.25) {
            chord = even + angleBetween(even, heading) * share;
            double test = inBough + SWING_REACH;
            if (arc(base, start, chord, end, test, w1, w2, seed).lengthInside(base.bough()) <= MOST_INSIDE * test) {
                break;
            }
        }
        Limb plain = arc(base, start, chord, end, length + inBough, w1, w2, seed);
        double out = plain.lengthInside(base.bough());
        // the collar: full inside the bough, fading over about the stem's width outside it
        double[] px = new double[plain.size()];
        double[] py = new double[plain.size()];
        double[] half = new double[plain.size()];
        double along = 0;
        int fork = end(plain);
        for (int i = 0; i < plain.size(); i++) {
            if (i > 0) {
                along += Math.hypot(plain.x(i) - plain.x(i - 1), plain.y(i) - plain.y(i - 1));
            }
            px[i] = plain.x(i);
            py[i] = plain.y(i);
            double beyond = Math.max(0, along - out) / Math.max(1, w1);
            half[i] = plain.halfWidth(i) * (i > fork ? 1 : 1 + COLLAR * Math.exp(-beyond * beyond));
        }
        // its twigs go on from its end, as wide as it is there: its rounded end is shaded as theirs
        return new Limb(px, py, half, seed).shadedTo(fork);
    }

    /**
     * The twigs growing from the end of {@code parent} (whose direction is {@code heading}), and their
     * leaves. They start exactly where the parent ends (its rounded end lies in their fork), each with its
     * own length.
     */
    private static void branch(Limb parent, double heading, double light, double length, double width, int depth,
                               double foliage, Random random, long seed, List<Limb> twigs, List<Leaf> leaves) {
        branch(parent, heading, light, length, width, depth, foliage, random, seed, twigs, leaves, UPRIGHT);
    }

    /**
     * As above; the twigs keep the share {@code keep} of their parent's tilt from the light at this fork (deeper
     * forks keep {@link #UPRIGHT}).
     */
    private static void branch(Limb parent, double heading, double light, double length, double width, int depth,
                               double foliage, Random random, long seed, List<Limb> twigs, List<Leaf> leaves,
                               double keep) {
        int fork = end(parent);
        double bx = parent.x(fork);
        double by = parent.y(fork);
        // the first twigs of a shoot or branch (keep 1) start as wide as its stem ends: the fork shows no step
        double from = keep == 1 ? 2 * parent.halfWidth(fork) : 0;
        int count = random.nextDouble() < 0.2 ? 3 : 2;
        double spread = Math.toRadians(22 + 16 * random.nextDouble());
        double tilt = angleBetween(light, heading);
        for (int i = 0; i < count; i++) {
            double offset = count == 2 ? (i == 0 ? -spread : spread) : (i - 1) * spread * 1.1;
            // twigs turn back towards the light: each keeps only part of its parent's tilt, so the crown
            // stays round instead of spreading flat
            double a = tilt * keep + offset + Math.toRadians((random.nextDouble() - 0.5) * 14);
            a = Math.max(-Math.toRadians(MAX_ANGLE), Math.min(Math.toRadians(MAX_ANGLE), a));
            double h = light + a;
            double len = length * (0.7 + 0.6 * random.nextDouble());
            double w = Math.max(MIN_TWIG, width);
            Limb twig = twig(bx, by, h, len, Math.max(w, from), Math.max(MIN_TWIG, w * THINNER),
                    (random.nextDouble() - 0.5) * 0.5, seed * 31 + depth * 7 + i);
            twigs.add(twig);
            // the leaves draw from their own random numbers: how many there are depends on the foliage, and the
            // twigs (drawing from the others) must grow the same at any foliage
            long leafSeed = random.nextLong();
            Random forLeaves = new Random(leafSeed);
            if (depth <= 2) {
                alongTwig(twig, h, foliage, depth == 1 ? 2 : 1, forLeaves, leaves);
            }
            if (depth > 1) {
                branch(twig, h, light, length * SHORTER, w * THINNER, depth - 1, foliage, random, seed, twigs,
                        leaves);
            } else {
                atEnd(twig, h, foliage, forLeaves, leaves);
            }
        }
    }

    /** The angle from {@code from} to {@code to}, between -pi and pi. */
    private static double angleBetween(double from, double to) {
        double a = to - from;
        while (a > Math.PI) {
            a -= 2 * Math.PI;
        }
        while (a < -Math.PI) {
            a += 2 * Math.PI;
        }
        return a;
    }

    /** One leaf along the end of a twig and two to its sides. */
    private static void atEnd(Limb twig, double heading, double foliage, Random random, List<Leaf> leaves) {
        leaves.add(leaf(twig.x(END), twig.y(END), heading, foliage, random));
        for (int side = -1; side <= 1; side += 2) {
            double a = heading + side * Math.toRadians(40 + 20 * random.nextDouble());
            leaves.add(leaf(twig.x(END), twig.y(END), a, foliage, random));
        }
    }

    /**
     * Leaves along a twig, alternating sides: {@code count}, and with more foliage one more, the outermost. Every
     * leaf has its place, side, angle and shape whatever the foliage, so the foliage only adds that leaf and
     * makes them all larger.
     */
    private static void alongTwig(Limb twig, double heading, double foliage, int count, Random random,
                                  List<Leaf> leaves) {
        boolean extra = random.nextDouble() < foliage;
        for (int k = 0; k <= count; k++) {
            int at = (int) Math.round(END * (0.35 + 0.5 * (k + 1) / (count + 2)));
            double side = (k % 2 == 0) == random.nextBoolean() ? 1 : -1;
            double a = heading + side * Math.toRadians(45 + 20 * random.nextDouble());
            Leaf leaf = leaf(twig.x(at), twig.y(at), a, foliage, random);
            if (k < count || extra) {
                leaves.add(leaf);
            }
        }
    }

    private static Leaf leaf(double x, double y, double angle, double foliage, Random random) {
        double length = (7 + 5 * random.nextDouble()) * (0.85 + 0.3 * foliage);
        double width = length * (0.3 + 0.1 * random.nextDouble());
        return Leaf.grow(x, y, angle + Math.toRadians((random.nextDouble() - 0.5) * 16), length, width,
                random.nextDouble());
    }

    /**
     * A twig from {@code (x, y)} in the direction {@code heading} (radians, screen coordinates), slightly
     * bent by {@code bend} (radians, at its middle), tapering from {@code w1} to {@code w2}, with a rounded
     * end: where twigs branch, no corner of the parent's end shows, and the outermost twigs end naturally.
     */
    private static Limb twig(double x, double y, double heading, double length, double w1, double w2, double bend,
                             long seed) {
        double ex = x + Math.cos(heading) * length;
        double ey = y + Math.sin(heading) * length;
        // a quadratic curve whose control point is turned by the bend (as a cubic with both inner points there)
        double cx = x + Math.cos(heading + bend) * length * 0.5;
        double cy = y + Math.sin(heading + bend) * length * 0.5;
        double c1x = x + (cx - x) * 2 / 3;
        double c1y = y + (cy - y) * 2 / 3;
        double c2x = ex + (cx - ex) * 2 / 3;
        double c2y = ey + (cy - ey) * 2 / 3;
        return curve(x, y, c1x, c1y, c2x, c2y, ex, ey, w1, w2, seed);
    }

    /**
     * A twig along the cubic curve from {@code (x0, y0)} to {@code (x3, y3)}, tapering from {@code w1} to
     * {@code w2}, with a rounded end.
     */
    private static Limb curve(double x0, double y0, double x1, double y1, double x2, double y2, double x3, double y3,
                              double w1, double w2, long seed) {
        return curve(x0, y0, x1, y1, x2, y2, x3, y3, w1, w2, seed, POINTS);
    }

    /** As above, with {@code points} points along the curve (before its rounded end). */
    private static Limb curve(double x0, double y0, double x1, double y1, double x2, double y2, double x3, double y3,
                              double w1, double w2, long seed, int points) {
        int end = points - 1;
        double[] px = new double[points + CAP];
        double[] py = new double[points + CAP];
        double[] half = new double[points + CAP];
        for (int i = 0; i < points; i++) {
            double t = (double) i / (points - 1);
            double u = 1 - t;
            px[i] = u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3;
            py[i] = u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3;
            half[i] = (w1 + (w2 - w1) * t) / 2;
        }
        // the rounded end: a half circle in the direction the twig ends in
        double tx = x3 - x2;
        double ty = y3 - y2;
        if (Math.hypot(tx, ty) < 1e-9) {
            tx = x3 - px[end - 1];
            ty = y3 - py[end - 1];
        }
        roundEnd(px, py, half, end, tx, ty);
        return new Limb(px, py, half, seed);
    }

    /**
     * A twig along the points given (at least two), with a rounded end added: as the twigs of crowns and shoots,
     * its own twigs start at {@link #end}.
     */
    static Limb rounded(double[] x, double[] y, double[] half, long seed) {
        int points = x.length;
        int end = points - 1;
        double[] px = java.util.Arrays.copyOf(x, points + CAP);
        double[] py = java.util.Arrays.copyOf(y, points + CAP);
        double[] ph = java.util.Arrays.copyOf(half, points + CAP);
        roundEnd(px, py, ph, end, x[end] - x[end - 1], y[end] - y[end - 1]);
        return new Limb(px, py, ph, seed);
    }

    /** Fills in the {@link #CAP} points after {@code end}: a half circle in the direction {@code (tx, ty)}. */
    private static void roundEnd(double[] px, double[] py, double[] half, int end, double tx, double ty) {
        double len = Math.max(1e-9, Math.hypot(tx, ty));
        tx /= len;
        ty /= len;
        double r = half[end];
        for (int k = 1; k <= CAP; k++) {
            double t = (double) k / CAP;
            px[end + k] = px[end] + tx * r * t;
            py[end + k] = py[end] + ty * r * t;
            half[end + k] = r * Math.sqrt(Math.max(0, 1 - t * t));
        }
    }
}
