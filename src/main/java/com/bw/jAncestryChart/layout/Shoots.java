package com.bw.jAncestryChart.layout;

import java.awt.geom.Line2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Decoration of free space for the {@link LineStyle#TRUNK trunk} style: small shoots with leaves that grow
 * from the wood into the empty areas of the chart.
 *
 * <p><b>Free space.</b> A coarse grid ({@value #CELL} px) marks everything already drawn: the boxes (with
 * a margin, portraits included), seals and marriage lines, the wood and the leaves of the crowns.
 *
 * <p><b>Where shoots grow.</b> Along every bough, every {@value #STEP} px, both sides are tried: a shoot
 * would leave the wood sideways, turned towards the light (upwards in an ancestor chart, downwards in a
 * descendant chart, which is grown hanging and then turned upright) by at most 35&deg;. Three rays &ndash; straight ahead and 32&deg; to either side, from where
 * the shoot has left the wood &ndash; tell how much free space lies there. The roomiest places win; a shoot keeps a distance from the shoots already placed
 * (Poisson-disk sampling), so they spread evenly instead of clumping.
 *
 * <p><b>Big branches.</b> Thick boughs get real branches first: a strong stem (about 40% of the bough's
 * width) bending towards the light and a crown of its own, up to {@value #BRANCH_MAX} px long, far apart
 * from each other. They fill the tree; only boxes, seals and leaves limit them, not the wood &ndash; their
 * crowns may reach over a bough and show in front of it; stem and crown are painted together, the stem's
 * edges beginning where it leaves the wood it grows from.
 * The small shoots follow, on the thinner boughs only, and keep clear of them.
 *
 * <p><b>Growing.</b> Each shoot is a small crown ({@link Crowns#shoot}) as long as the free space allows.
 * It is kept only if none of its twigs and leaves touches a box or a seal (if it would, it is tried smaller);
 * then it is marked in the grid,
 * so that later shoots keep clear of it. Everything is seeded, so a chart always gets the same shoots.
 */
final class Shoots {

    /** Size of a grid cell. */
    static final double CELL = 6;
    /** Space kept around boxes and seals. */
    static final double MARGIN = 6;
    /** Distance between the places tried along a bough. */
    static final double STEP = 26;
    /** The shortest and the longest shoot. */
    static final double MIN_LENGTH = 22;
    static final double MAX_LENGTH = 120;
    /** The most a shoot is turned from leaving its bough straight sideways towards the light. */
    static final double TURN = Math.toRadians(35);
    /**
     * How far below level shoots and branches may leave their bough (the cosine of their angle to the light):
     * their stems bend up towards the light before they branch.
     */
    private static final double LOWEST = -0.2;
    /** The rays that look for room beside the shoot's way. */
    static final double SIDE_RAY = Math.toRadians(32);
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
    static final double BRANCH_MAX = 220;

    private Shoots() {
    }

    /** A place where a shoot could grow. */
    private record Spot(double x, double y, double heading, double room, double width, long seed, Limb bough) {
    }

    /**
     * Grows shoots into the free space of a chart.
     *
     * @param amount  0 (none) to 1 (many and big)
     * @param dir     -1: the light is above (ancestors), 1: below (descendants)
     * @param area    the chart's area; shoots stay inside it
     * @param boughs  the boughs shoots may grow from
     * @param limbs   all wood so far; receives the twigs of the shoots
     * @param leaves  all leaves so far; receives the leaves of the shoots
     */
    static void grow(double amount, double foliage, double dir, Rectangle2D area, List<BranchNode> boxes,
                     List<Couple> couples, List<Limb> boughs, List<Limb> limbs, List<Leaf> leaves) {
        if (amount <= 0 || boughs.isEmpty()) {
            return;
        }
        Grid blocked = new Grid(area);        // everything drawn
        Grid solid = new Grid(area);          // what shoots must never touch: boxes and seals
        for (BranchNode n : boxes) {
            Rectangle2D b = grown(n.collisionBounds(), MARGIN);
            blocked.mark(b);
            solid.mark(b);
        }
        for (Couple c : couples) {
            if (c.hasSeal()) {
                Rectangle2D seal = grown(c.sealBounds(), MARGIN);
                blocked.mark(seal);
                solid.mark(seal);
            }
            if (c.bracket() != null) {
                markPath(blocked, c.bracket());
                markPath(solid, c.bracket());
            } else {
                Line2D line = new Line2D.Double(c.first().x(), c.y(), c.second().x(), c.y());
                markPath(blocked, line);
            }
        }
        for (Limb limb : limbs) {
            blocked.mark(limb);
        }
        for (Leaf leaf : leaves) {
            blocked.mark(leaf.shape().getBounds2D());
        }

        double light = Crowns.light(dir);
        branches(amount, foliage, dir, area, solid, blocked, boughs, limbs, leaves);
        double maxLength = MAX_LENGTH * (0.6 + 0.4 * amount);
        List<Spot> spots = new ArrayList<>();
        double total = 0;
        for (Limb bough : boughs) {
            total += spots(bough, light, maxLength, blocked, spots, STEP, 0, THICK, 0.6, 3.2, TURN, SIDE_RAY,
                    LOWEST);
        }
        // the roomiest places first (ties broken by the seed, so the order is always the same)
        spots.sort(Comparator.comparingDouble((Spot s) -> -s.room()).thenComparingLong(Spot::seed));
        double spacing = 40 + 60 * (1 - amount);
        int most = (int) Math.round(amount * total / 60);
        List<Spot> placed = new ArrayList<>();
        for (Spot s : spots) {
            if (placed.size() >= most) {
                break;
            }
            if (placed.stream().anyMatch(p -> Math.hypot(p.x() - s.x(), p.y() - s.y()) < spacing)) {
                continue;
            }
            double length = Math.min(maxLength, s.room() * 0.85 - Crowns.leafLength(foliage));
            if (length < MIN_LENGTH) {
                continue;
            }
            // a shoot spreads wider than the rays look: if it would touch something, try it smaller
            List<Limb> twigs = new ArrayList<>();
            List<Leaf> newLeaves = new ArrayList<>();
            boolean fits = false;
            for (double size = 1; size >= 0.5 && length * size >= MIN_LENGTH && !fits; size -= 0.25) {
                twigs.clear();
                newLeaves.clear();
                Crowns.shoot(s.x(), s.y(), s.heading(), length * size, s.width(), dir, foliage, s.seed(), twigs,
                        newLeaves);
                fits = !touches(solid, twigs, newLeaves, area);
            }
            if (!fits) {
                continue;
            }
            limbs.addAll(twigs);
            leaves.addAll(newLeaves);
            for (Limb twig : twigs) {
                blocked.mark(twig);
            }
            for (Leaf leaf : newLeaves) {
                blocked.mark(leaf.shape().getBounds2D());
            }
            placed.add(s);
        }
    }

    /**
     * Big branches on the thick boughs: they fill the tree. Only boxes, seals and leaves limit them, not the
     * wood: a branch may reach over a bough, its crown showing in front of it. Its stem joins the wood it
     * grows from.
     */
    private static void branches(double amount, double foliage, double dir, Rectangle2D area, Grid solid,
                                 Grid blocked, List<Limb> boughs, List<Limb> limbs, List<Leaf> leaves) {
        Grid open = new Grid(area);
        open.markAll(solid);
        for (Leaf leaf : leaves) {
            open.mark(leaf.shape().getBounds2D());
        }
        double light = Crowns.light(dir);
        double maxLength = BRANCH_MAX * (0.6 + 0.4 * amount);
        List<Spot> spots = new ArrayList<>();
        double thick = 0;
        for (Limb bough : boughs) {
            thick += spots(bough, light, maxLength, open, spots, BRANCH_STEP, THICK, Double.MAX_VALUE, 0.8, 12,
                    BRANCH_TURN, BRANCH_SIDE_RAY, LOWEST);
        }
        spots.sort(Comparator.comparingDouble((Spot s) -> -s.room()).thenComparingLong(Spot::seed));
        double spacing = 100 + 80 * (1 - amount);
        int most = (int) Math.round(amount * thick / 110);
        List<Spot> placed = new ArrayList<>();
        for (Spot s : spots) {
            if (placed.size() >= most) {
                break;
            }
            if (placed.stream().anyMatch(p -> Math.hypot(p.x() - s.x(), p.y() - s.y()) < spacing)) {
                continue;
            }
            double length = Math.min(maxLength, s.room() * 0.85 - Crowns.leafLength(foliage));
            List<Limb> stems = new ArrayList<>();
            List<Limb> twigs = new ArrayList<>();
            List<Leaf> newLeaves = new ArrayList<>();
            boolean fits = false;
            for (double size = 1; size >= 0.3 && length * size >= BRANCH_MIN && !fits; size -= 0.14) {
                stems.clear();
                twigs.clear();
                newLeaves.clear();
                Crowns.bigBranch(s.x(), s.y(), s.heading(), length * size, s.width(), dir, foliage, s.seed(), stems,
                        twigs, newLeaves);
                List<Limb> all = new ArrayList<>(stems);
                all.addAll(twigs);
                fits = !touches(solid, all, newLeaves, area);
            }
            if (!fits) {
                continue;
            }
            // stem and crown are painted together in front of the wood: the crown's twigs join the stem without
            // a line across it, and the stem's edges begin where it leaves its bough
            stems.replaceAll(stem -> stem.joinedTo(s.bough()));
            limbs.addAll(stems);
            limbs.addAll(twigs);
            leaves.addAll(newLeaves);
            for (Limb twig : twigs) {
                blocked.mark(twig);
            }
            for (Limb stem : stems) {
                blocked.mark(stem);
            }
            for (Leaf leaf : newLeaves) {
                blocked.mark(leaf.shape().getBounds2D());
                open.mark(leaf.shape().getBounds2D());
            }
            placed.add(s);
        }
    }

    /**
     * The places along a bough where a shoot could grow (added to {@code spots}): every {@code step}, where
     * the bough is at least {@code minHalf} and less than {@code maxHalf} thick (half-width); the shoot's width
     * is {@code share} of the bough's half-width, at most {@code maxWidth}. Returns the length of the bough
     * that is as thick as that.
     */
    private static double spots(Limb bough, double light, double maxLength, Grid blocked, List<Spot> spots,
                                double step0, double minHalf, double maxHalf, double share, double maxWidth,
                                double maxTurn, double sideRay, double rising) {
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
                double reach = 0.4 * half + 2 + 1.5 * CELL;
                for (double turnShare : TURNS) {
                    double turn = Math.max(-maxTurn, Math.min(maxTurn, angle(out, light) * turnShare));
                    double heading = out + turn;
                    if (Math.cos(heading - light) < rising) {
                        continue;
                    }
                    double sx = bough.x(i) + Math.cos(heading) * half * 0.6;
                    double sy = bough.y(i) + Math.sin(heading) * half * 0.6;
                    // the wood around the start is marked too: look only from where the shoot has left it; the
                    // rays to the sides start there as well (from the start they would cross the bough)
                    double far = maxLength * 1.5;
                    double ex = sx + Math.cos(heading) * reach;
                    double ey = sy + Math.sin(heading) * reach;
                    double room = Math.min(blocked.ray(sx, sy, heading, reach, far),
                            reach + Math.min(blocked.ray(ex, ey, heading - sideRay, 0, far - reach),
                                    blocked.ray(ex, ey, heading + sideRay, 0, far - reach)));
                    if (room > bestRoom) {
                        bestRoom = room;
                        bestHeading = heading;
                        bestX = sx;
                        bestY = sy;
                    }
                }
                if (bestRoom - reach >= MIN_LENGTH) {
                    double width = Math.max(Crowns.MIN_TWIG, Math.min(maxWidth, half * share));
                    spots.add(new Spot(bestX, bestY, bestHeading, bestRoom - reach + random.nextDouble() * 4, width,
                            bough.seed() * 131 + i * 2L + (side + 1) / 2, bough));
                }
            }
        }
        return length;
    }

    /** {@code true} if a twig or a leaf touches something solid or leaves the chart. */
    private static boolean touches(Grid solid, List<Limb> twigs, List<Leaf> leaves, Rectangle2D area) {
        for (Leaf leaf : leaves) {
            Rectangle2D b = leaf.shape().getBounds2D();
            if (solid.any(b) || !area.contains(b)) {
                return true;
            }
        }
        for (Limb twig : twigs) {
            for (int i = 1; i < twig.size(); i++) {
                if (solid.occupied(twig.x(i), twig.y(i))) {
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

    private static Rectangle2D grown(Rectangle2D r, double by) {
        return new Rectangle2D.Double(r.getX() - by, r.getY() - by, r.getWidth() + 2 * by, r.getHeight() + 2 * by);
    }

    /** Marks the cells along a path (its corner points and the lines between them). */
    private static void markPath(Grid grid, java.awt.Shape path) {
        double[] c = new double[6];
        double lx = 0;
        double ly = 0;
        for (PathIterator it = path.getPathIterator(null, 1); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_LINETO) {
                double len = Math.hypot(c[0] - lx, c[1] - ly);
                int steps = Math.max(1, (int) Math.ceil(len / (CELL / 2)));
                for (int k = 0; k <= steps; k++) {
                    double t = (double) k / steps;
                    grid.mark(new Rectangle2D.Double(lx + (c[0] - lx) * t - 2, ly + (c[1] - ly) * t - 2, 4, 4));
                }
            }
            if (type != PathIterator.SEG_CLOSE) {
                lx = c[0];
                ly = c[1];
            }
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
            x0 = area.getX();
            y0 = area.getY();
            columns = Math.max(1, (int) Math.ceil(area.getWidth() / CELL));
            rows = Math.max(1, (int) Math.ceil(area.getHeight() / CELL));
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
