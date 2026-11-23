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
import java.util.Random;

/**
 * Decoration of free space for the {@link LineStyle#TRUNK trunk} style: small shoots with leaves that grow
 * from the wood into the empty areas of the chart.
 *
 * <p><b>Free space.</b> A coarse grid ({@value #CELL} px) marks the wood (the boughs and the twigs of the
 * crowns) and what shoots must never touch: the boxes (up to {@value #BOX_INSET} px inside their border),
 * portraits, seals, buds and the lines between partners. Leaves are not marked: a shoot may reach into the
 * outer leaves of a crown or of another shoot, so that the free space fills up.
 *
 * <p><b>Where shoots grow.</b> Along every bough, every {@value #STEP} px, both sides are tried: a shoot
 * would leave the wood sideways, turned towards the light (upwards in an ancestor chart, downwards in a
 * descendant chart, which is grown hanging and then turned upright) by at most 35&deg;. Three rays &ndash; straight ahead and 32&deg; to either side, from where
 * the shoot has left the wood &ndash; tell how much free space lies there. The roomiest places win; a shoot keeps a distance from the shoots already placed
 * (Poisson-disk sampling), so they spread evenly instead of clumping.
 *
 * <p><b>Big branches.</b> Thick boughs get real branches first: a strong stem (about 40% of the bough's
 * width) bending towards the light and a crown of its own, up to {@value #BRANCH_MAX} px long, apart
 * from each other. They fill the tree; only boxes, seals, lines and the twigs of crowns limit them, not the
 * wood &ndash; their crowns may reach over a bough and show in front of it; stem and crown are painted
 * together, the stem's edges beginning where it leaves the wood it grows from.
 * The small shoots follow, on the thinner boughs only, and keep clear of them.
 *
 * <p><b>Growing.</b> Each shoot is a small crown ({@link Crowns#shoot}) as long as the free space allows.
 * It is kept only if none of its twigs and leaves touches a box, a portrait, a seal, a bud or a line between
 * partners &ndash; checked exactly, not on the grid (if it would, it is tried smaller); then its twigs are
 * marked in the grid, so that later shoots keep clear of them. A shoot whose twigs would cross twigs grown
 * before is tried smaller as well (leaves may overlap, twigs may not). Everything is seeded, so a chart always gets the same shoots.
 */
final class Shoots {

    /** Size of a grid cell. */
    static final double CELL = 6;
    /** Leaves and twigs may cover this much of a box's border (the box is protected only inside it). */
    static final double BOX_INSET = 3;
    /** Space kept around portraits, seals, buds and the lines between partners. */
    static final double MARGIN = 1.5;
    /** The sizes a shoot or branch is tried at, as shares of the room it has, until it fits. */
    private static final double[] SIZES = {1, 0.85, 0.7, 0.58, 0.46, 0.36};
    /** Distance between the places tried along a bough. */
    static final double STEP = 26;
    /** The shortest and the longest shoot. */
    static final double MIN_LENGTH = 22;
    static final double MAX_LENGTH = 140;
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
    static final double BRANCH_MAX = 220;

    private Shoots() {
    }

    /** A place where a shoot could grow, and where the light comes from there. */
    private record Spot(double x, double y, double heading, double room, double width, long seed, Limb bough,
                        double light) {
    }

    /** Where the light comes from at a point (radians, screen coordinates). */
    interface Light {
        double at(double x, double y);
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
        double light = Crowns.light(dir);
        grow(amount, foliage, (x, y) -> light, area, boxes, couples, boughs, limbs, leaves);
    }

    /**
     * Grows shoots into the free space of a chart, with the light coming from where {@code light} says (in a
     * fan chart: from outside, all around).
     */
    static void grow(double amount, double foliage, Light light, Rectangle2D area, List<BranchNode> boxes,
                     List<Couple> couples, List<Limb> boughs, List<Limb> limbs, List<Leaf> leaves) {
        if (amount <= 0 || boughs.isEmpty()) {
            return;
        }
        Solids solids = new Solids(boxes, couples);
        Grid solid = new Grid(area);          // what shoots must never touch, on the grid
        solids.markInto(solid);
        Grid blocked = new Grid(area);        // ... and the wood: the boughs and the twigs of the crowns
        blocked.markAll(solid);
        for (Limb limb : limbs) {
            blocked.mark(limb);
        }
        Grid twigGrid = new Grid(area);       // the twigs of crowns, branches and shoots: never crossed
        for (Limb limb : limbs) {
            if (limb.inFront()) {
                twigGrid.mark(limb);
            }
        }

        branches(amount, foliage, light, area, solids, solid, blocked, twigGrid, boughs, limbs, leaves);
        double maxLength = MAX_LENGTH * (0.6 + 0.4 * amount);
        List<Spot> spots = new ArrayList<>();
        double total = 0;
        for (Limb bough : boughs) {
            total += spots(bough, light, maxLength, blocked, spots, STEP, 0, THICK, 0.6, 3.2, TURN, SIDE_RAY,
                    LOWEST);
        }
        // the roomiest places first (ties broken by the seed, so the order is always the same)
        spots.sort(Comparator.comparingDouble((Spot s) -> -s.room()).thenComparingLong(Spot::seed));
        double spacing = 28 + 40 * (1 - amount);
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
            double length = Math.min(maxLength, s.room() - 0.5 * Crowns.leafLength(foliage));
            if (length < MIN_LENGTH) {
                continue;
            }
            // a shoot spreads wider than the rays look: if it would touch something, try it smaller
            List<Limb> twigs = new ArrayList<>();
            List<Leaf> newLeaves = new ArrayList<>();
            boolean fits = false;
            for (int k = 0; k < SIZES.length && length * SIZES[k] >= MIN_LENGTH && !fits; k++) {
                twigs.clear();
                newLeaves.clear();
                Crowns.shoot(s.x(), s.y(), s.heading(), length * SIZES[k], s.width(), s.light(), foliage, s.seed(), twigs,
                        newLeaves);
                fits = !solids.touched(twigs, newLeaves, area) && !crosses(twigGrid, twigs);
            }
            if (!fits) {
                continue;
            }
            limbs.addAll(twigs);
            leaves.addAll(newLeaves);
            for (Limb twig : twigs) {
                blocked.mark(twig);
                twigGrid.mark(twig);
            }
            placed.add(s.x(), s.y());
        }
    }

    /**
     * Big branches on the thick boughs: they fill the tree. Only boxes, seals, lines and the twigs of crowns
     * limit them, not the wood: a branch may reach over a bough, its crown showing in front of it. Its stem
     * joins the wood it grows from.
     */
    private static void branches(double amount, double foliage, Light light, Rectangle2D area, Solids solids,
                                 Grid solid, Grid blocked, Grid twigGrid, List<Limb> boughs, List<Limb> limbs,
                                 List<Leaf> leaves) {
        Grid open = new Grid(area);
        open.markAll(solid);
        for (Limb limb : limbs) {
            if (limb.inFront()) {
                open.mark(limb);              // the twigs of the crowns (their leaves may be reached into)
            }
        }
        double maxLength = BRANCH_MAX * (0.6 + 0.4 * amount);
        List<Spot> spots = new ArrayList<>();
        double thick = 0;
        for (Limb bough : boughs) {
            thick += spots(bough, light, maxLength, open, spots, BRANCH_STEP, THICK, Double.MAX_VALUE, 0.8, 12,
                    BRANCH_TURN, BRANCH_SIDE_RAY, LOWEST);
        }
        spots.sort(Comparator.comparingDouble((Spot s) -> -s.room()).thenComparingLong(Spot::seed));
        double spacing = 60 + 60 * (1 - amount);
        int most = (int) Math.round(amount * thick / 50);
        Spacing placed = new Spacing(spacing);
        for (Spot s : spots) {
            if (placed.size() >= most) {
                break;
            }
            if (placed.near(s.x(), s.y())) {
                continue;
            }
            double length = Math.min(maxLength, s.room() - 0.5 * Crowns.leafLength(foliage));
            List<Limb> stems = new ArrayList<>();
            List<Limb> twigs = new ArrayList<>();
            List<Leaf> newLeaves = new ArrayList<>();
            boolean fits = false;
            for (int k = 0; k < SIZES.length && length * SIZES[k] >= BRANCH_MIN && !fits; k++) {
                stems.clear();
                twigs.clear();
                newLeaves.clear();
                Crowns.bigBranch(s.x(), s.y(), s.heading(), length * SIZES[k], s.width(), s.light(), foliage, s.seed(),
                        stems, twigs, newLeaves);
                List<Limb> all = new ArrayList<>(stems);
                all.addAll(twigs);
                fits = !solids.touched(all, newLeaves, area) && !crosses(twigGrid, all);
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
                open.mark(twig);
                twigGrid.mark(twig);
            }
            for (Limb stem : stems) {
                blocked.mark(stem);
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
                    // the side rays only hint at how wide it is there: the shoot is checked exactly when grown
                    // and made smaller if it touches something
                    double room = Math.min(blocked.ray(sx, sy, heading, reach, far),
                            reach + SIDE_TRUST * Math.min(blocked.ray(ex, ey, heading - sideRay, 0, far - reach),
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
                            bough.seed() * 131 + i * 2L + (side + 1) / 2, bough, light));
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
     * lines between partners standing apart (with {@value #MARGIN} px around them).
     */
    private static final class Solids {

        private final List<Shape> shapes = new ArrayList<>();
        private final List<Rectangle2D> bounds = new ArrayList<>();

        Solids(List<BranchNode> boxes, List<Couple> couples) {
            for (BranchNode n : boxes) {
                // around the box's centre, upright; then turned as the box is (in a fan chart)
                AffineTransform place = n.toChart();
                double bw = n.width();
                double bh = n.height();
                add(new Rectangle2D.Double(-bw / 2 + BOX_INSET, -bh / 2 + BOX_INSET, Math.max(0, bw - 2 * BOX_INSET),
                        Math.max(0, bh - 2 * BOX_INSET)), place);
                double top = -bh / 2 - n.overhang();
                if (n.overhang() > 0) {
                    // the portrait: an oval on the left of a wide box, on top of a narrow one
                    double s = n.isNarrow() ? 1 : LabelGeometry.scale(n);
                    double w = LabelGeometry.PORTRAIT_WIDTH * s;
                    double h = LabelGeometry.PORTRAIT_HEIGHT * s;
                    double left = n.isNarrow() ? -w / 2 : -bw / 2 + LabelGeometry.PORTRAIT_INSET * s;
                    add(new Ellipse2D.Double(left - MARGIN, top - MARGIN, w + 2 * MARGIN, h + 2 * MARGIN), place);
                }
                if (n.isTruncated()) {
                    add(new Rectangle2D.Double(-6.5 - MARGIN, top - 13 - MARGIN, 13 + 2 * MARGIN, 13 + 2 * MARGIN),
                            place);
                }
            }
            for (Couple c : couples) {
                if (c.hasSeal()) {
                    double h = LabelGeometry.BADGE_HEIGHT;
                    AffineTransform place = AffineTransform.getTranslateInstance(c.x(), c.y());
                    place.rotate(c.angle());
                    add(new Rectangle2D.Double(-c.sealWidth() / 2 - MARGIN, -h / 2 - MARGIN,
                            c.sealWidth() + 2 * MARGIN, h + 2 * MARGIN), place);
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

        private void add(Shape shape) {
            shapes.add(shape);
            bounds.add(shape.getBounds2D());
        }

        /** A shape around the origin, moved (and, in a fan chart, turned) into place. */
        private void add(Shape shape, AffineTransform place) {
            boolean turned = place.getShearX() != 0 || place.getShearY() != 0 || place.getScaleX() != 1;
            if (!turned && shape instanceof Rectangle2D r) {
                add(new Rectangle2D.Double(r.getX() + place.getTranslateX(), r.getY() + place.getTranslateY(),
                        r.getWidth(), r.getHeight()));
            } else if (!turned && shape instanceof Ellipse2D e) {
                add(new Ellipse2D.Double(e.getX() + place.getTranslateX(), e.getY() + place.getTranslateY(),
                        e.getWidth(), e.getHeight()));
            } else {
                add(new Path2D.Double(shape, place));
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
                            Math.abs(c[0] - lx) + 2 * pad, Math.abs(c[1] - ly) + 2 * pad));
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
        boolean touched(List<Limb> twigs, List<Leaf> leaves, Rectangle2D area) {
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
            for (int i = 0; i < shapes.size(); i++) {
                if (bounds.get(i).intersects(all)) {
                    near.add(shapes.get(i));
                }
            }
            if (near.isEmpty()) {
                return false;
            }
            for (Leaf leaf : leaves) {
                Rectangle2D b = leaf.shape().getBounds2D();
                for (Shape solid : near) {
                    if (solid.intersects(b) && overlaps(leaf.shape(), solid)) {
                        return true;
                    }
                }
            }
            for (Limb twig : twigs) {
                for (int i = 0; i < twig.size(); i++) {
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
