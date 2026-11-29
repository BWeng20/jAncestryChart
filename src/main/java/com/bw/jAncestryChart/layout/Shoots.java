package com.bw.jAncestryChart.layout;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Decoration of free space for the {@link LineStyle#TRUNK trunk} style: small shoots with leaves that grow
 * from the wood into the empty areas of the chart.
 *
 * <p><b>Free space.</b> A coarse grid ({@value #CELL} px) marks the boughs and what shoots must never touch: the
 * boxes (up to {@value #BOX_INSET} px inside their border), portraits, seals, buds and the lines between partners.
 * Where shoots go, and how long they may be, is measured on it alone: it does not change with the foliage, so
 * neither do the places of the shoots (the crowns and the leaves, which do change, only make a shoot smaller
 * when it is grown, see below).
 *
 * <p><b>Where shoots grow.</b> Along every bough, every {@value #STEP} px, both sides are tried: a shoot
 * would leave the wood sideways, turned towards the light (upwards in an ancestor chart, downwards in a
 * descendant chart, which is grown hanging and then turned upright) by at most 35&deg;. Three rays &ndash; straight ahead and 32&deg; to either side, from where
 * the shoot has left the wood &ndash; tell how much free space lies there. The roomiest places win; a shoot keeps a distance from the shoots already placed
 * (Poisson-disk sampling), so they spread evenly instead of clumping.
 *
 * <p><b>Settings.</b> How many shoots grow sets that distance (from dense to sparse); how long they may grow sets
 * the longest a shoot or branch may reach. Each shoot reaches its own share of that (always the same for the same
 * shoot), so they differ in length; where something is in the way it stops there.
 *
 * <p><b>Big branches.</b> Thick boughs get real branches first: a stem bending towards the light and a crown of
 * its own, up to {@value #BRANCH_MAX} px long, apart from each other. They fill the tree; only boxes, seals,
 * lines and the twigs of crowns limit them, not the wood &ndash; a crown may reach over a bough (its twigs pass
 * behind it, its leaves show in front). The small shoots follow, on the thinner boughs only, and keep clear of
 * them.
 *
 * <p><b>In front or behind.</b> Every shoot and branch grows either in front of its bough or behind it (half of
 * them, decided by its seed, so always the same). One behind is painted before all other wood, with its leaves:
 * the bough hides it where it passes, foliage and all. One in front shows its foliage over the bough.
 *
 * <p><b>How they leave the wood.</b> A stem is as thick as its crown needs (about {@value #LOAD_PER_100} px per
 * 100 px of length), but never more than a share of its bough. It starts inside its bough and leaves it at a slant
 * of at most {@value #DEPART_DEGREES}&deg; in the direction the bough grows, then swings out towards its crown; where
 * it leaves the bough it swells (its collar), so its edges run smoothly into the bough's. The stem is part of the
 * wood, like the boughs, so no seam shows where it joins.
 *
 * <p><b>Growing.</b> Each shoot is a small crown ({@link Crowns#shoot}). It grows as a real one does: from the
 * shortest length ({@value #MIN_LENGTH} px, a big branch {@value #BRANCH_MIN} px) step by step, until one of its
 * twigs would touch a box, a portrait, a seal, a bud or a line between partners, or one of its leaves a seal or a
 * line between partners (checked exactly, not on the grid; leaves may lie on a box, which is painted over them),
 * cross a twig grown before (leaves may overlap, twigs may not) or come back into its own bough
 * &ndash; or until it is as long as it may be. A shoot that does not fit even at its shortest is left out. Its
 * twigs are then marked, so that later shoots keep clear of them. A longer setting only lets a shoot grow on
 * where it has room; one that stopped at something stays as it is. Everything is seeded, so a chart always gets
 * the same shoots.
 */
final class Shoots {

    /** Size of a grid cell. */
    static final double CELL = 6;
    /** Leaves and twigs may cover this much of a box's border (the box is protected only inside it). */
    static final double BOX_INSET = 3;
    /** Space kept around portraits, seals, buds and the lines between partners. */
    static final double MARGIN = 1.5;
    /**
     * A shoot or branch grows from its shortest length in steps of this factor until it would touch something
     * (or reaches the length it may have); then the length where it would is found by halving the last step
     * {@value #REFINE_STEPS} times.
     */
    private static final double GROWTH = 1.15;
    private static final int REFINE_STEPS = 4;
    /** Distance between the places tried along a bough. */
    static final double STEP = 26;
    /** The shortest shoot, and the longest (at the longest setting). */
    static final double MIN_LENGTH = 22;
    static final double MAX_LENGTH = 160;
    /**
     * Shoots and branches differ in length: each may reach at most a share between this and 1 of the longest the
     * setting allows (always the same share for the same shoot).
     */
    static final double SHORTEST_SHARE = 0.55;
    /** The share of the shoots and branches growing behind their bough. */
    static final double BEHIND_SHARE = 0.5;
    /** The most a shoot is turned from leaving its bough straight sideways towards the light. */
    static final double TURN = Math.toRadians(35);
    /**
     * How far below level shoots and branches may leave their bough (the cosine of their angle to the light):
     * their stems bend up towards the light before they branch.
     */
    private static final double LOWEST = -0.2;
    /** The rays that look for room beside the shoot's way. */
    static final double SIDE_RAY = Math.toRadians(32);
    /** How much more than the side rays' free way a shoot may get (they only hint at the room). */
    private static final double SIDE_TRUST = 1.6;
    /** Boughs at least this thick (half-width) get big branches instead of small shoots. */
    static final double THICK = 5;
    /** Distance between the places tried along a thick bough. */
    static final double BRANCH_STEP = 40;
    /** The shortest and the longest big branch. */
    static final double BRANCH_MIN = 35;
    /** Big branches turn towards the light by at most this (they grow up into the gaps between boxes). */
    static final double BRANCH_TURN = Math.toRadians(55);
    /** The rays that look for room beside a big branch's way (its crown is checked when grown). */
    static final double BRANCH_SIDE_RAY = Math.toRadians(15);
    /** The turns towards the light tried at every place, as shares of the angle to the light. */
    private static final double[] TURNS = {0.15, 0.4, 0.65};
    /** The longest big branch (at the longest setting). */
    static final double BRANCH_MAX = 240;
    /** The widest angle at which a stem leaves its bough (in the direction the bough grows). */
    static final double DEPART_DEGREES = 30;
    static final double DEPART = Math.toRadians(DEPART_DEGREES);
    /** How thick a stem is for the length of its shoot or branch: px per 100 px. */
    static final double LOAD_PER_100 = 6;
    /** Where a stem starts inside its bough: this share of the bough's half-width off its spine. */
    private static final double BASE_OFFSET = 0.35;

    private Shoots() {
    }

    /**
     * A place where a shoot could grow, and where the light comes from there: it leaves the wood at
     * {@code (x, y)} towards {@code heading}; its stem starts at {@code base}.
     */
    private record Spot(double x, double y, double heading, double room, double width, long seed, Limb bough,
                        double light, Crowns.Base base) {
    }

    /**
     * Grows a shoot or branch as a real one grows: from {@code least} on, in steps of {@link #GROWTH}, until it would
     * touch something or reaches {@code full}. {@code grow} grows it at a share of {@code full} (into lists of the
     * caller) and tells whether it fits. The steps are the same lengths whatever {@code full} is, so a shoot is as
     * long for every setting that lets it reach its obstacle, and once it grows it grows at every longer setting.
     * Afterwards it is grown at the length found; {@code false} if it does not fit even at {@code least}.
     */
    private static boolean grownUntilItTouches(double full, double least,
                                               java.util.function.DoublePredicate grow) {
        if (full < least || !grow.test(least / full)) {
            return false;
        }
        double fit = least;
        double fail = Double.NaN;
        double tried = least;
        for (double step = least * GROWTH; fit < full; step *= GROWTH) {
            tried = Math.min(step, full);
            if (!grow.test(tried / full)) {
                fail = tried;
                break;
            }
            fit = tried;
        }
        if (!Double.isNaN(fail)) {
            for (int k = 0; k < REFINE_STEPS; k++) {
                tried = 0.5 * (fit + fail);
                if (grow.test(tried / full)) {
                    fit = tried;
                } else {
                    fail = tried;
                }
            }
        }
        return tried == fit || grow.test(fit / full);
    }

    /**
     * The part of the chart's {@code area} around the boxes, seals and boughs: unlike the whole chart, it does not
     * grow with the crowns (and so with the foliage).
     */
    private static Rectangle2D steadyArea(Rectangle2D area, List<BranchNode> boxes, List<Couple> couples,
                                          List<Limb> limbs) {
        Rectangle2D steady = null;
        for (BranchNode n : boxes) {
            steady = union(steady, n.collisionBounds());
        }
        for (Couple c : couples) {
            if (c.hasSeal()) {
                steady = union(steady, c.sealBounds());
            }
        }
        for (Limb limb : limbs) {
            if (!limb.inFront()) {
                steady = union(steady, limb.outline().getBounds2D());
            }
        }
        if (steady == null) {
            return area;
        }
        double pad = 24;
        return area.createIntersection(new Rectangle2D.Double(steady.getX() - pad, steady.getY() - pad,
                steady.getWidth() + 2 * pad, steady.getHeight() + 2 * pad));
    }

    private static Rectangle2D union(Rectangle2D a, Rectangle2D b) {
        if (a == null) {
            return (Rectangle2D) b.clone();
        }
        a.add(b);
        return a;
    }

    /**
     * {@code true} if a shoot (its stem first) runs through the bough it grows from: its stem starts inside the bough
     * and leaves it, but nothing may come back into it (it would pass under the bough).
     */
    private static boolean throughBough(List<Limb> twigs, Limb bough) {
        Shape wood = bough.outline();
        for (int t = 0; t < twigs.size(); t++) {
            Limb twig = twigs.get(t);
            boolean left = t > 0;
            for (int i = 0; i <= Crowns.end(twig); i++) {
                boolean in = wood.contains(twig.x(i), twig.y(i));
                if (in && left) {
                    return true;
                }
                left |= !in;
            }
        }
        return false;
    }

    /**
     * The leaves of a shoot, those growing where its twigs pass behind other wood (a bough, or a branch grown
     * before) marked to be painted behind the wood too: a leaf goes with its twig.
     *
     * @param wood all wood so far (only the wood the shoots belong to counts, not the crowns in front of it)
     * @param own  the shoot's own wood (its leaves are not behind that)
     */
    private static List<Leaf> withTheirTwigs(List<Leaf> leaves, List<Limb> wood, List<Limb> own) {
        List<Limb> behind = new ArrayList<>();
        List<Rectangle2D> bounds = new ArrayList<>();
        for (Limb limb : wood) {
            if (!limb.inFront() && !limb.behind() && !own.contains(limb)) {
                behind.add(limb);
                bounds.add(limb.outline().getBounds2D());
            }
        }
        List<Leaf> placed = new ArrayList<>(leaves.size());
        for (Leaf leaf : leaves) {
            double x = leaf.midrib().getX1();
            double y = leaf.midrib().getY1();
            boolean hidden = false;
            for (int i = 0; i < behind.size() && !hidden; i++) {
                hidden = bounds.get(i).contains(x, y) && behind.get(i).outline().contains(x, y);
            }
            placed.add(hidden ? leaf.behindTheWood() : leaf);
        }
        return placed;
    }

    /** {@code true} if the shoot or branch with this seed grows behind its bough (see {@link #BEHIND_SHARE}). */
    static boolean behind(long seed) {
        return new Random(seed * 0x9E3779B97F4A7C15L + 57).nextDouble() < BEHIND_SHARE;
    }

    /** The wood of a shoot or branch: painted behind the other wood if it grows behind its bough. */
    private static List<Limb> woodBehindItsBough(long seed, List<Limb> wood) {
        return behind(seed) ? wood.stream().map(Limb::toBack).toList() : wood;
    }

    /** The leaves of a shoot or branch: all of them behind the wood if it grows behind its bough. */
    private static List<Leaf> leavesBehindItsBough(long seed, List<Leaf> leaves) {
        return behind(seed) ? leaves.stream().map(Leaf::behindTheWood).toList() : leaves;
    }

    /** The share of the longest length a shoot or branch may reach (see {@link #SHORTEST_SHARE}). */
    private static double share(long seed) {
        return SHORTEST_SHARE + (1 - SHORTEST_SHARE) * new Random(seed * 0x5DEECE66DL + 11).nextDouble();
    }

    /** The width of a stem for a shoot or branch {@code length} long, at most {@code most}. */
    private static double stemWidth(double length, double most) {
        return Math.max(Crowns.MIN_TWIG, Math.min(most, LOAD_PER_100 / 100 * length));
    }

    /** Where the light comes from at a point (radians, screen coordinates). */
    interface Light {
        double at(double x, double y);
    }

    /**
     * Grows shoots into the free space of a chart.
     *
     * @param amount  how many shoots and branches grow: 0 (none) to 1 (many)
     * @param length  how long they may grow: 0 (short) to 1 (long)
     * @param dir     -1: the light is above (ancestors), 1: below (descendants)
     * @param area    the chart's area; shoots stay inside it
     * @param boughs  the boughs shoots may grow from
     * @param limbs   all wood so far; receives the twigs of the shoots
     * @param leaves  all leaves so far; receives the leaves of the shoots
     */
    static void grow(double amount, double length, double foliage, double dir, Rectangle2D area,
                     List<BranchNode> boxes, List<Couple> couples, List<Limb> boughs, List<Limb> limbs,
                     List<Leaf> leaves) {
        double light = Crowns.light(dir);
        grow(amount, length, foliage, (x, y) -> light, area, boxes, couples, boughs, limbs, leaves);
    }

    /**
     * Grows shoots into the free space of a chart, with the light coming from where {@code light} says (in a
     * fan chart: from outside, all around).
     */
    static void grow(double amount, double length, double foliage, Light light, Rectangle2D area,
                     List<BranchNode> boxes, List<Couple> couples, List<Limb> boughs, List<Limb> limbs,
                     List<Leaf> leaves) {
        grow(amount, length, foliage, light, area, boxes, couples, boughs, limbs, leaves, null);
    }

    /** As above; {@code leafBoughs} (if not {@code null}) receives the bough every new leaf grows from. */
    static void grow(double amount, double length, double foliage, Light light, Rectangle2D area,
                     List<BranchNode> boxes, List<Couple> couples, List<Limb> boughs, List<Limb> limbs,
                     List<Leaf> leaves, Map<Leaf, Limb> leafBoughs) {
        if (amount <= 0 || boughs.isEmpty()) {
            return;
        }
        Solids solids = new Solids(boxes, couples);
        // what shoots must never touch, on the grid; over the part of the chart that does not change with the
        // foliage (the crowns make the chart taller), so the room measured on it does not either
        Grid solid = new Grid(steadyArea(area, boxes, couples, limbs));
        solids.markInto(solid);
        // ... and the boughs: where shoots go is measured on this (not on the crowns or the shoots and branches
        // grown here: they change with the foliage, and the shoots would move with them)
        Grid blocked = new Grid(steadyArea(area, boxes, couples, limbs));
        blocked.markAll(solid);
        for (Limb limb : limbs) {
            if (!limb.inFront()) {
                blocked.mark(limb);
            }
        }
        Grid twigGrid = new Grid(area);       // the twigs of crowns, branches and shoots: never crossed
        for (Limb limb : limbs) {
            if (limb.inFront()) {
                twigGrid.mark(limb);
            }
        }

        branches(amount, length, foliage, light, area, solids, solid, twigGrid, boughs, limbs, leaves, leafBoughs);
        double maxLength = MAX_LENGTH * (0.3 + 0.7 * length);
        List<Spot> spots = new ArrayList<>();
        double total = 0;
        for (Limb bough : boughs) {
            total += spots(bough, light, MAX_LENGTH, blocked, spots, STEP, 0, THICK, 0.6, 3.2, TURN, SIDE_RAY,
                    LOWEST, Crowns.SHOOT_BEND);
        }
        // the roomiest places first (ties broken by the seed, so the order is always the same)
        spots.sort(Comparator.comparingDouble((Spot s) -> -s.room()).thenComparingLong(Spot::seed));
        // the setting decides how many grow: it sets how far apart they keep (from dense to sparse)
        double spacing = 28 + 130 * (1 - amount);
        int most = (int) Math.round(amount * total / 36);
        Spacing placed = new Spacing(spacing);
        for (Spot s : spots) {
            if (placed.size() >= most) {
                break;
            }
            if (placed.near(s.x(), s.y())) {
                continue;
            }
            // the leaves at the tip may reach on into other leaves: only half a leaf is kept back
            double longest = maxLength * share(s.seed());
            double reach = Math.min(longest, s.room() - 0.5 * Crowns.leafLength(foliage));
            if (reach < MIN_LENGTH) {
                continue;
            }
            // a shoot spreads wider than the rays look: it grows until it would touch something; how deep it
            // branches depends only on its room, so it keeps its shape whatever length it reaches
            List<Limb> twigs = new ArrayList<>();
            List<Leaf> newLeaves = new ArrayList<>();
            boolean deep = s.room() > Crowns.SHOOT_DEEP;
            final double full = reach;
            boolean fits = grownUntilItTouches(reach, MIN_LENGTH, size -> {
                twigs.clear();
                newLeaves.clear();
                Crowns.shoot(s.base(), s.x(), s.y(), s.heading(), full * size, deep,
                        stemWidth(full * size, s.width()), s.light(), foliage, s.seed(), twigs, newLeaves);
                return !solids.touched(twigs, newLeaves, area, s.bough()) && !crosses(twigGrid, twigs)
                        && !throughBough(twigs, s.bough());
            });
            if (!fits) {
                continue;
            }
            List<Limb> grown = woodBehindItsBough(s.seed(), twigs);
            limbs.addAll(grown);
            add(leavesBehindItsBough(s.seed(), withTheirTwigs(newLeaves, limbs, grown)), s.bough(), leaves,
                    leafBoughs);
            for (Limb twig : twigs) {
                twigGrid.mark(twig);
            }
            placed.add(s.x(), s.y());
        }
    }

    /** Adds the leaves of a shoot or branch grown from {@code bough} (and remembers it, if asked). */
    private static void add(List<Leaf> grown, Limb bough, List<Leaf> leaves, Map<Leaf, Limb> leafBoughs) {
        leaves.addAll(grown);
        if (leafBoughs != null) {
            for (Leaf leaf : grown) {
                leafBoughs.put(leaf, bough);
            }
        }
    }

    /**
     * Big branches on the thick boughs: they fill the tree. Only boxes, seals, lines and the twigs of crowns
     * limit them, not the wood: a branch may reach over a bough (its twigs pass behind it, its leaves show in
     * front). Stem and crown are part of the wood, like the small shoots.
     */
    private static void branches(double amount, double reachSetting, double foliage, Light light, Rectangle2D area,
                                 Solids solids,
                                 Grid solid, Grid twigGrid, List<Limb> boughs, List<Limb> limbs,
                                 List<Leaf> leaves, Map<Leaf, Limb> leafBoughs) {
        // where branches go is measured on what never changes with the foliage (not on the crowns' twigs, which
        // only make a branch smaller when it is grown)
        double maxLength = BRANCH_MAX * (0.3 + 0.7 * reachSetting);
        List<Spot> spots = new ArrayList<>();
        double thick = 0;
        for (Limb bough : boughs) {
            thick += spots(bough, light, BRANCH_MAX, solid, spots, BRANCH_STEP, THICK, Double.MAX_VALUE, 0.5, 8,
                    BRANCH_TURN, BRANCH_SIDE_RAY, LOWEST, Crowns.BRANCH_BEND);
        }
        spots.sort(Comparator.comparingDouble((Spot s) -> -s.room()).thenComparingLong(Spot::seed));
        double spacing = 60 + 200 * (1 - amount);
        int most = (int) Math.round(amount * thick / 50);
        Spacing placed = new Spacing(spacing);
        for (Spot s : spots) {
            if (placed.size() >= most) {
                break;
            }
            if (placed.near(s.x(), s.y())) {
                continue;
            }
            double length = Math.min(maxLength * share(s.seed()), s.room() - 0.5 * Crowns.leafLength(foliage));
            List<Limb> stems = new ArrayList<>();
            List<Limb> twigs = new ArrayList<>();
            List<Leaf> newLeaves = new ArrayList<>();
            final double full = length;
            boolean fits = grownUntilItTouches(length, BRANCH_MIN, size -> {
                stems.clear();
                twigs.clear();
                newLeaves.clear();
                Crowns.bigBranch(s.base(), s.x(), s.y(), s.heading(), full * size, stemWidth(full * size, s.width()),
                        s.light(), foliage, s.seed(), stems, twigs, newLeaves);
                List<Limb> all = new ArrayList<>(stems);
                all.addAll(twigs);
                return !solids.touched(all, newLeaves, area, s.bough()) && !crosses(twigGrid, all)
                        && !throughBough(all, s.bough());
            });
            if (!fits) {
                continue;
            }
            List<Limb> own = new ArrayList<>(stems);
            own.addAll(twigs);
            own = woodBehindItsBough(s.seed(), own);
            limbs.addAll(own);
            add(leavesBehindItsBough(s.seed(), withTheirTwigs(newLeaves, limbs, own)), s.bough(), leaves,
                    leafBoughs);
            for (Limb twig : twigs) {
                twigGrid.mark(twig);
            }
            for (Limb stem : stems) {
                twigGrid.mark(stem);
            }
            placed.add(s.x(), s.y());
        }
    }

    /**
     * The places along a bough where a shoot could grow (added to {@code spots}): every {@code step}, where
     * the bough is at least {@code minHalf} and less than {@code maxHalf} thick (half-width); the shoot's width
     * is {@code share} of the bough's half-width, at most {@code maxWidth}. Returns the length of the bough
     * that is as thick as that.
     */
    private static double spots(Limb bough, Light lights, double maxLength, Grid blocked, List<Spot> spots,
                                double step0, double minHalf, double maxHalf, double share, double maxWidth,
                                double maxTurn, double sideRay, double rising, double bend) {
        Random random = new Random(bough.seed() * 0x9E3779B97F4A7C15L + 3);
        double length = 0;
        double since = STEP / 2;
        for (int i = 1; i < bough.size() - 1; i++) {
            double step = Math.hypot(bough.x(i) - bough.x(i - 1), bough.y(i) - bough.y(i - 1));
            if (bough.halfWidth(i) < minHalf || bough.halfWidth(i) >= maxHalf) {
                continue;
            }
            length += step;
            since += step;
            if (since < step0) {
                continue;
            }
            since = 0;
            double tx = bough.x(i + 1) - bough.x(i - 1);
            double ty = bough.y(i + 1) - bough.y(i - 1);
            double along = Math.atan2(ty, tx);
            double light = lights.at(bough.x(i), bough.y(i));
            for (int side = -1; side <= 1; side += 2) {
                double out = along + side * Math.PI / 2;
                double half = bough.halfWidth(i);
                // turned towards the light, but never against it, and by at most maxTurn: the shoot must leave the
                // wood clearly sideways (else it would run along its bough); of a few turns, the one with the most
                // room ahead wins (a gap may lie rather sideways or rather above)
                double bestRoom = -1;
                double bestHeading = 0;
                double bestX = 0;
                double bestY = 0;
                double bestDeparture = 0;
                // the stem starts inside the bough and leaves it at a slant, in the direction the bough grows
                double baseX = bough.x(i) + Math.cos(out) * half * BASE_OFFSET;
                double baseY = bough.y(i) + Math.sin(out) * half * BASE_OFFSET;
                for (double turnShare : TURNS) {
                    double turn = Math.max(-maxTurn, Math.min(maxTurn, angle(out, light) * turnShare));
                    double heading = out + turn;
                    if (Math.cos(heading - light) < rising) {
                        continue;
                    }
                    // the way the shoot really grows (as its stem is grown, see Crowns): it departs along the bough,
                    // swings out towards the heading and bends towards the light; its crown lies on the chord
                    double fromBough = angle(along, heading);
                    double departure = along + Math.signum(fromBough) * Math.min(DEPART, Math.abs(fromBough));
                    double bent = Math.max(-Crowns.SHOOT_BEND_MAX,
                            Math.min(Crowns.SHOOT_BEND_MAX, angle(heading, light) * (bend + 0.05)));
                    double way = departure + angle(departure, Crowns.offBough(along, heading, heading + bent)) / 2;
                    // the wood around the start is marked too: look only from where the shoot has left it (the
                    // flatter it leaves, the further that is); the rays to the sides start there as well
                    double slant = Math.max(0.3, Math.abs(Math.sin(angle(along, way))));
                    double leave = ((1 - BASE_OFFSET) * half + 2 + 1.5 * CELL) / slant;
                    double far = maxLength * 1.5;
                    double ex = baseX + Math.cos(way) * leave;
                    double ey = baseY + Math.sin(way) * leave;
                    // the side rays only hint at how wide it is there: the shoot is checked exactly when grown
                    // and made smaller if it touches something. They spread around the heading, away from the
                    // bough (around the way, one of them would run along the bough and meet it at once)
                    double room = Math.min(blocked.ray(baseX, baseY, way, leave, far),
                            leave + SIDE_TRUST * Math.min(blocked.ray(ex, ey, heading - sideRay, 0, far - leave),
                                    blocked.ray(ex, ey, heading + sideRay, 0, far - leave))) - leave;
                    if (room > bestRoom) {
                        bestRoom = room;
                        bestHeading = heading;
                        bestX = ex;
                        bestY = ey;
                        bestDeparture = departure;
                    }
                }
                if (bestRoom >= MIN_LENGTH) {
                    double width = Math.max(Crowns.MIN_TWIG, Math.min(maxWidth, half * share));
                    Crowns.Base base = new Crowns.Base(baseX, baseY, bestDeparture, along, bough);
                    spots.add(new Spot(bestX, bestY, bestHeading, bestRoom + random.nextDouble() * 4, width,
                            bough.seed() * 131 + i * 2L + (side + 1) / 2, bough, light, base));
                }
            }
        }
        return length;
    }

    /**
     * {@code true} if one of the twigs would cross a twig grown before (leaves may overlap, twigs may not: a
     * twig running across another one looks like a tangle).
     */
    private static boolean crosses(Grid twigGrid, List<Limb> twigs) {
        for (Limb twig : twigs) {
            for (int i = 1; i < twig.size(); i++) {
                if (twigGrid.occupied(twig.x(i), twig.y(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The angle from {@code from} to {@code to}, between -pi and pi. */
    private static double angle(double from, double to) {
        double a = to - from;
        while (a > Math.PI) {
            a -= 2 * Math.PI;
        }
        while (a < -Math.PI) {
            a += 2 * Math.PI;
        }
        return a;
    }

    /**
     * What shoots must never touch, as exact shapes: the boxes (all but a rim of {@value #BOX_INSET} px at their
     * border), the portraits sticking out of them, the buds of people with more generations, the seals and the
     * lines between partners standing apart (with {@value #MARGIN} px around them). Leaves may lie on a box, its
     * portrait and its bud (they are painted behind them), not on a seal or a line.
     */
    private static final class Solids {

        private final List<Shape> shapes = new ArrayList<>();
        private final List<Rectangle2D> bounds = new ArrayList<>();
        /** For each shape: part of a box (its portrait, its bud), which leaves may lie on. */
        private final List<Boolean> ofBox = new ArrayList<>();

        Solids(List<BranchNode> boxes, List<Couple> couples) {
            for (BranchNode n : boxes) {
                // around the box's centre, upright; then turned as the box is (in a fan chart)
                double bw = n.width();
                double bh = n.height();
                add(n, new Rectangle2D.Double(-bw / 2 + BOX_INSET, -bh / 2 + BOX_INSET,
                        Math.max(0, bw - 2 * BOX_INSET), Math.max(0, bh - 2 * BOX_INSET)));
                double top = -bh / 2 - n.overhang();
                if (n.overhang() > 0) {
                    // the portrait: an oval on the left of a wide box, on top of a narrow one
                    double s = n.isNarrow() ? 1 : LabelGeometry.scale(n);
                    double w = LabelGeometry.PORTRAIT_WIDTH * s;
                    double h = LabelGeometry.PORTRAIT_HEIGHT * s;
                    double left = n.isNarrow() ? -w / 2 : -bw / 2 + LabelGeometry.PORTRAIT_INSET * s;
                    add(n, new Ellipse2D.Double(left - MARGIN, top - MARGIN, w + 2 * MARGIN, h + 2 * MARGIN));
                }
                if (n.isTruncated()) {
                    add(n, new Rectangle2D.Double(-6.5 - MARGIN, top - 13 - MARGIN, 13 + 2 * MARGIN,
                            13 + 2 * MARGIN));
                }
            }
            for (Couple c : couples) {
                if (c.hasSeal()) {
                    add(c.sealShape(MARGIN), false);
                }
                if (c.bracket() != null) {
                    addPath(c.bracket());
                } else if (c.line() != null) {
                    addPath(c.line());
                } else if (!c.glued()) {
                    addPath(new Line2D.Double(c.first().x(), c.y(), c.second().x(), c.y()));
                }
            }
        }

        private void add(Shape shape, boolean box) {
            shapes.add(shape);
            bounds.add(shape.getBounds2D());
            ofBox.add(box);
        }

        /** A shape around the centre of a box, moved (and, in a fan chart, turned and bent) as the box is. */
        private void add(BranchNode n, Shape local) {
            if (n.bend() == 0) {
                add(local, n.toChart());
            } else {
                add(n.toChart(local), true);
            }
        }

        /** A shape of a box around the origin, moved (and, in a fan chart, turned) into place. */
        private void add(Shape shape, AffineTransform place) {
            boolean turned = place.getShearX() != 0 || place.getShearY() != 0 || place.getScaleX() != 1;
            if (!turned && shape instanceof Rectangle2D r) {
                add(new Rectangle2D.Double(r.getX() + place.getTranslateX(), r.getY() + place.getTranslateY(),
                        r.getWidth(), r.getHeight()), true);
            } else if (!turned && shape instanceof Ellipse2D e) {
                add(new Ellipse2D.Double(e.getX() + place.getTranslateX(), e.getY() + place.getTranslateY(),
                        e.getWidth(), e.getHeight()), true);
            } else {
                add(new Path2D.Double(shape, place), true);
            }
        }

        /** A thin band around each straight piece of a line. */
        private void addPath(Shape path) {
            double[] c = new double[6];
            double lx = 0;
            double ly = 0;
            for (PathIterator it = path.getPathIterator(null, 1); !it.isDone(); it.next()) {
                int type = it.currentSegment(c);
                if (type == PathIterator.SEG_LINETO) {
                    double pad = 1 + MARGIN;
                    add(new Rectangle2D.Double(Math.min(lx, c[0]) - pad, Math.min(ly, c[1]) - pad,
                            Math.abs(c[0] - lx) + 2 * pad, Math.abs(c[1] - ly) + 2 * pad), false);
                }
                if (type != PathIterator.SEG_CLOSE) {
                    lx = c[0];
                    ly = c[1];
                }
            }
        }

        /** Marks the cells of all shapes in the grid. */
        void markInto(Grid grid) {
            for (int i = 0; i < shapes.size(); i++) {
                if (shapes.get(i) instanceof Path2D turned) {
                    grid.mark(turned);              // a turned shape: only the cells it covers
                } else {
                    grid.mark(bounds.get(i));
                }
            }
        }

        /** {@code true} if a twig or a leaf touches something solid or leaves the chart. */
        boolean touched(List<Limb> twigs, List<Leaf> leaves, Rectangle2D area, Limb bough) {
            Rectangle2D all = null;
            for (Leaf leaf : leaves) {
                Rectangle2D b = leaf.shape().getBounds2D();
                if (!area.contains(b)) {
                    return true;
                }
                all = union(all, b);
            }
            for (Limb twig : twigs) {
                for (int i = 0; i < twig.size(); i++) {
                    double r = twig.halfWidth(i);
                    all = union(all, new Rectangle2D.Double(twig.x(i) - r, twig.y(i) - r, 2 * r, 2 * r));
                }
            }
            if (all == null) {
                return false;
            }
            // only what lies near the shoot is looked at
            List<Shape> near = new ArrayList<>();
            List<Shape> nearForLeaves = new ArrayList<>();          // leaves may lie on boxes
            for (int i = 0; i < shapes.size(); i++) {
                if (bounds.get(i).intersects(all)) {
                    near.add(shapes.get(i));
                    if (!ofBox.get(i)) {
                        nearForLeaves.add(shapes.get(i));
                    }
                }
            }
            if (near.isEmpty()) {
                return false;
            }
            for (Leaf leaf : leaves) {
                Rectangle2D b = leaf.shape().getBounds2D();
                for (Shape solid : nearForLeaves) {
                    if (solid.intersects(b) && overlaps(leaf.shape(), solid)) {
                        return true;
                    }
                }
            }
            Shape wood = bough.outline();
            for (Limb twig : twigs) {
                for (int i = 0; i < twig.size(); i++) {
                    if (wood.contains(twig.x(i), twig.y(i))) {
                        continue;                 // hidden in the bough (which may run into a box)
                    }
                    double r = twig.halfWidth(i);
                    for (Shape solid : near) {
                        if (solid.intersects(twig.x(i) - r, twig.y(i) - r, 2 * r, 2 * r)) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        /** {@code true} if the two shapes share some area. */
        private static boolean overlaps(Shape a, Shape b) {
            Area area = new Area(a);
            area.intersect(new Area(b));
            return !area.isEmpty();
        }

        private static Rectangle2D union(Rectangle2D a, Rectangle2D b) {
            if (a == null) {
                return b.getBounds2D();
            }
            a.add(b);
            return a;
        }
    }

    /**
     * The places of the shoots grown so far, in cells as large as the distance they keep, so that only the
     * neighbouring cells need to be looked at.
     */
    private static final class Spacing {

        private final double distance;
        private final java.util.Map<Long, List<double[]>> cells = new java.util.HashMap<>();
        private int size;

        Spacing(double distance) {
            this.distance = distance;
        }

        int size() {
            return size;
        }

        void add(double x, double y) {
            cells.computeIfAbsent(key(cell(x), cell(y)), k -> new ArrayList<>()).add(new double[] {x, y});
            size++;
        }

        /** {@code true} if a shoot grown so far lies closer than the distance. */
        boolean near(double x, double y) {
            long cx = cell(x);
            long cy = cell(y);
            for (long i = cx - 1; i <= cx + 1; i++) {
                for (long j = cy - 1; j <= cy + 1; j++) {
                    for (double[] p : cells.getOrDefault(key(i, j), List.of())) {
                        if (Math.hypot(p[0] - x, p[1] - y) < distance) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        private long cell(double v) {
            return (long) Math.floor(v / distance);
        }

        private static long key(long i, long j) {
            return (i << 32) ^ (j & 0xFFFFFFFFL);
        }
    }

    /** A coarse grid of occupied cells over the chart; everything outside counts as occupied. */
    private static final class Grid {

        private final double x0;
        private final double y0;
        private final int columns;
        private final int rows;
        private final boolean[] cells;

        Grid(Rectangle2D area) {
            // the cells lie at multiples of their size, wherever the area begins: grids over slightly different
            // areas mark the same cells
            x0 = Math.floor(area.getX() / CELL) * CELL;
            y0 = Math.floor(area.getY() / CELL) * CELL;
            columns = Math.max(1, (int) Math.ceil((area.getMaxX() - x0) / CELL));
            rows = Math.max(1, (int) Math.ceil((area.getMaxY() - y0) / CELL));
            cells = new boolean[columns * rows];
        }

        static double diagonal() {
            return CELL * Math.sqrt(2);
        }

        /** Marks every cell that is marked in {@code other} (a grid over the same area). */
        void markAll(Grid other) {
            for (int i = 0; i < cells.length; i++) {
                cells[i] |= other.cells[i];
            }
        }

        void mark(Rectangle2D r) {
            int c1 = column(r.getMinX());
            int c2 = column(r.getMaxX());
            int r1 = row(r.getMinY());
            int r2 = row(r.getMaxY());
            for (int row = Math.max(0, r1); row <= Math.min(rows - 1, r2); row++) {
                for (int col = Math.max(0, c1); col <= Math.min(columns - 1, c2); col++) {
                    cells[row * columns + col] = true;
                }
            }
        }

        /** Marks the cells a shape touches. */
        void mark(Shape shape) {
            Rectangle2D r = shape.getBounds2D();
            for (int row = Math.max(0, row(r.getMinY())); row <= Math.min(rows - 1, row(r.getMaxY())); row++) {
                for (int col = Math.max(0, column(r.getMinX())); col <= Math.min(columns - 1, column(r.getMaxX()));
                     col++) {
                    if (shape.intersects(x0 + col * CELL, y0 + row * CELL, CELL, CELL)) {
                        cells[row * columns + col] = true;
                    }
                }
            }
        }

        /** Marks the cells covered by a limb (each point with its width). */
        void mark(Limb limb) {
            for (int i = 0; i < limb.size(); i++) {
                double r = limb.halfWidth(i) + 1;
                mark(new Rectangle2D.Double(limb.x(i) - r, limb.y(i) - r, 2 * r, 2 * r));
            }
        }

        boolean occupied(double x, double y) {
            int col = column(x);
            int row = row(y);
            return col < 0 || row < 0 || col >= columns || row >= rows || cells[row * columns + col];
        }

        boolean any(Rectangle2D r) {
            for (int row = row(r.getMinY()); row <= row(r.getMaxY()); row++) {
                for (int col = column(r.getMinX()); col <= column(r.getMaxX()); col++) {
                    if (col < 0 || row < 0 || col >= columns || row >= rows || cells[row * columns + col]) {
                        return true;
                    }
                }
            }
            return false;
        }

        /**
         * How far one can go from {@code (x, y)} in the direction {@code heading} before reaching an occupied
         * cell (the first {@code skip} are not looked at: the shoot's own bough lies there); at most
         * {@code max}.
         */
        double ray(double x, double y, double heading, double skip, double max) {
            double dx = Math.cos(heading);
            double dy = Math.sin(heading);
            for (double d = skip; d <= max; d += CELL / 2) {
                if (occupied(x + dx * d, y + dy * d)) {
                    return d;
                }
            }
            return max;
        }

        private int column(double x) {
            return (int) Math.floor((x - x0) / CELL);
        }

        private int row(double y) {
            return (int) Math.floor((y - y0) / CELL);
        }
    }
}
