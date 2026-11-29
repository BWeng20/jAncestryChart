package com.bw.jAncestryChart.layout;

import java.awt.Shape;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Twigs growing from the boughs into the tree's crown, so that it is filled inside too ("space colonization",
 * after Runions, Lane and Prusinkiewicz, 2007), for the {@link LineStyle#TRUNK trunk} style.
 *
 * <p><b>Where they grow to.</b> Target points are spread evenly over the convex hull of the leaves grown so far
 * (the crowns and the shoots), and a little beyond it, within the outline of the tree's crown ({@link Envelope}).
 * Points the foliage already covers (near a leaf on a twig), inside the wood or on a seal or a line between
 * partners are left out: the twigs fill the gaps. Those behind a box pull less: twigs may grow through behind a box
 * to the gaps beyond it, but foliage there would be hidden, so twigs ending only behind boxes are left out again
 * (free space and foliage behind boxes count against the result).
 *
 * <p><b>How they grow.</b> Along every bough there are buds, on both sides (not behind a box). Every target point pulls at the bud or
 * twig nearest to it, if that is near enough; each one pulled grows a step towards the mean of its pulls (and a
 * little towards the light; only a few hang further down than a little below level). A target point reached is used
 * up. So the twigs grow into the gaps, fork where their targets part, and stop where none are left. A bud grows one
 * twig; twigs never step onto a seal, and onto a line between partners only those growing behind their bough (they
 * pass under it); they may pass behind a box (it is painted over them). Deep inside the hull the steps are longer than at its rim:
 * the inner twigs are longer, the outer ones finer.
 *
 * <p><b>Wood and leaves.</b> Each twig is as thick as the twigs it carries need (the pipe model: the squared
 * widths add up), within its bough's share; its spine is smoothed. Every twig ends with three leaves, and the
 * outermost twigs carry leaves along them too. Like the shoots, half of them grow behind their bough, but only with
 * their wood: their leaves stay in front, else they would lie under all other foliage. Everything is
 * seeded, so a chart always grows the same twigs.
 */
final class Canopy {

    /** The distance between the target points, in longest leaves: few targets and many. */
    private static final double SPACING_FEW = 3.5;
    private static final double SPACING_MANY = 1.4;
    /** How far a target point pulls, in longest leaves. */
    private static final double INFLUENCE = 5;
    /** A target point this near a twig (in longest leaves) is reached. */
    private static final double REACHED = 1.4;
    /** The length of a step at the rim of the hull and deep in it, in longest leaves. */
    private static final double STEP_RIM = 0.5;
    private static final double STEP_CORE = 0.9;
    /** How deep in the hull (in longest leaves) its core begins. */
    private static final double DEEP = 10;
    /** A target point this near a leaf on a twig (in longest leaves) is covered already. */
    private static final double COVERED = 2.2;
    /** How far beyond the hull of the leaves the targets reach (in longest leaves), at the shortest and longest. */
    private static final double BEYOND_SHORT = 0.5;
    private static final double BEYOND_LONG = 3;
    /** The distance between the buds along a bough, in longest leaves. */
    private static final double BUD_STEP = 3;
    /** How long a twig may grow from its bud, in longest leaves: at the shortest and the longest setting. */
    private static final double REACH_SHORT = 6;
    private static final double REACH_LONG = 18;
    /** A twig thickens towards its base: this much width per unit of its length beyond (on to its farthest tip). */
    private static final double TAPER = 0.035;
    /** How much the twigs turn towards the light at every step. */
    private static final double LIGHT_PULL = 0.25;
    /** The most steps; growing stops earlier when no twig grows any more. */
    private static final int MAX_STEPS = 250;
    /** The width of a twig at its tip, and the widest a twig may be as a share of its bough's width. */
    private static final double TIP_WIDTH = Crowns.MIN_TWIG;
    private static final double BOUGH_SHARE = 0.6;
    /** Twigs with fewer points than this (from their bud) are left out: stubs. */
    private static final int LEAST_POINTS = 4;
    /** Along the outermost twigs a leaf at every so many points. */
    private static final int LEAF_EVERY = 2;
    /**
     * Target points behind a box pull this much less than those in the open: the twigs may grow through behind the
     * box to the gaps beyond, but foliage there would be hidden.
     */
    private static final double THROUGH_BOX = 0.4;
    /** The furthest a twig turns away from the light (degrees; 90: level), but for the few that hang. */
    private static final double MOST_AWAY = 115;
    /** The share of the buds whose twigs may hang (turn further away from the light). */
    private static final double HANGING = 0.15;

    private Canopy() {
    }

    /** One point of the growing wood: a bud on a bough or a step of a twig. */
    private static final class Node {
        double x;
        double y;
        final int parent;
        /** The bough it grows from (its bud's). */
        final Limb bough;
        /** Its bud's seed: the twigs of one bud share it. */
        final long seed;
        /** The width of the bough at its bud (the twigs stay within its share). */
        final double boughWidth;
        int children;
        boolean stuck;
        /** How far it lies along the twig from its bud. */
        double along;
        /** The pulls of this step: their sum, and their weight. */
        double pullX;
        double pullY;
        double pulls;

        Node(double x, double y, int parent, Limb bough, long seed, double boughWidth) {
            this.x = x;
            this.y = y;
            this.parent = parent;
            this.bough = bough;
            this.seed = seed;
            this.boughWidth = boughWidth;
        }

        boolean bud() {
            return parent < 0;
        }
    }

    /**
     * Grows the twigs into the crown.
     *
     * @param amount     how many: 0 (none) to 1 (many target points)
     * @param length     how far beyond the leaves grown so far they may reach: 0 (a little) to 1 (further)
     * @param foliage    the foliage setting (the size of the leaves)
     * @param light      where the light comes from at a point (radians, screen coordinates)
     * @param boughs     the boughs the twigs grow from
     * @param boxes      the boxes: no target point lies inside one
     * @param couples    their seals stay free of twigs, the lines between partners standing apart of all but
     *                   the twigs growing behind their bough (they pass under them); both free of leaves
     * @param envelope   the outline of the tree's crown: no target point lies beyond it
     * @param limbs      all wood so far; receives the twigs
     * @param leaves     all leaves so far (they set the hull); receives the twigs' leaves
     * @param leafBoughs if not {@code null}, receives the bough every new leaf grows from
     */
    static void grow(double amount, double length, double foliage, Shoots.Light light, List<Limb> boughs,
                     List<BranchNode> boxes, List<Couple> couples, Envelope envelope, List<Limb> limbs,
                     List<Leaf> leaves, Map<Leaf, Limb> leafBoughs) {
        if (amount <= 0 || boughs.isEmpty() || leaves.size() < 3) {
            return;
        }
        double longest = Crowns.leafLength(foliage);
        List<double[]> leafPoints = new ArrayList<>();
        for (Leaf leaf : leaves) {
            leafPoints.add(new double[] {leaf.midrib().getX1(), leaf.midrib().getY1()});
        }
        Hull hull = Hull.of(leafPoints, DEEP * longest);
        double beyond = longest * (BEYOND_SHORT + (BEYOND_LONG - BEYOND_SHORT) * length);
        List<Shape> clear = Foliage.clear(couples, Shoots.MARGIN + 1);
        List<Shape> seals = new ArrayList<>();
        for (Couple c : couples) {
            if (c.hasSeal()) {
                seals.add(c.sealShape(Shoots.MARGIN + 1));
            }
        }

        List<double[]> targets = targets(hull, beyond, longest * (SPACING_FEW + (SPACING_MANY - SPACING_FEW) * amount),
                longest, leafPoints, boughs, boxes, clear, envelope);
        if (targets.isEmpty()) {
            return;
        }
        List<Node> nodes = buds(boughs, boxes, clear, longest);
        double reach = longest * (REACH_SHORT + (REACH_LONG - REACH_SHORT) * length);
        colonize(nodes, targets, hull, longest, reach, light, seals, clear);
        List<Shape> keepFree = new ArrayList<>(Foliage.clear(couples, 1));
        for (Couple c : couples) {
            if (c.hasSeal()) {
                keepFree.add(c.sealBounds());          // not even the leaf's bounds on a seal
            }
        }
        build(nodes, foliage, keepFree, boxes, limbs, leaves, leafBoughs);
    }

    /**
     * The target points ({x, y, pull}): evenly spread (a jittered grid) over the hull and {@code beyond} it, within
     * the envelope, where nothing is; behind a box they pull less ({@link #THROUGH_BOX}).
     */
    private static List<double[]> targets(Hull hull, double beyond, double spacing, double longest,
                                          List<double[]> leafPoints, List<Limb> boughs, List<BranchNode> boxes,
                                          List<Shape> clear, Envelope envelope) {
        PointGrid covered = new PointGrid(COVERED * longest);
        for (double[] p : leafPoints) {
            covered.add(p[0], p[1], 0);
        }
        // the wood: points along the boughs with their half-width
        PointGrid wood = new PointGrid(2 * longest);
        for (Limb bough : boughs) {
            for (int i = 0; i < bough.size(); i++) {
                wood.add(bough.x(i), bough.y(i), bough.halfWidth(i));
            }
        }
        double[] b = hull.bounds();
        Random random = new Random(0xC4A0B1L);
        List<double[]> targets = new ArrayList<>();
        for (double y = b[1] - beyond; y < b[3] + beyond; y += spacing) {
            for (double x = b[0] - beyond; x < b[2] + beyond; x += spacing) {
                double px = x + random.nextDouble() * spacing;
                double py = y + random.nextDouble() * spacing;
                if (hull.inside(px, py) < -beyond || (envelope != null && !envelope.contains(px, py))
                        || covered.near(px, py, COVERED * longest) || wood.withinHalf(px, py, longest)
                        || Foliage.inside(clear, px, py)) {
                    continue;
                }
                targets.add(new double[] {px, py, inBox(boxes, px, py) ? THROUGH_BOX : 1});
            }
        }
        return targets;
    }

    private static boolean inBox(List<BranchNode> boxes, double x, double y) {
        for (BranchNode box : boxes) {
            if (box.contains(x, y)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The buds along the boughs: every {@link #BUD_STEP} leaves, on both sides, just inside the wood; none where a
     * box hides the bough (twigs from there would comb out from under the box), none on a seal or a line.
     */
    private static List<Node> buds(List<Limb> boughs, List<BranchNode> boxes, List<Shape> clear, double longest) {
        List<Node> nodes = new ArrayList<>();
        double step = BUD_STEP * longest;
        for (Limb bough : boughs) {
            Random random = new Random(bough.seed() * 0x9E3779B97F4A7C15L + 61);
            double next = step * random.nextDouble();
            double walked = 0;
            for (int i = 1; i < bough.size(); i++) {
                double dx = bough.x(i) - bough.x(i - 1);
                double dy = bough.y(i) - bough.y(i - 1);
                double len = Math.hypot(dx, dy);
                if (len < 1e-12) {
                    continue;
                }
                while (next <= walked + len) {
                    double t = (next - walked) / len;
                    double x = bough.x(i - 1) + dx * t;
                    double y = bough.y(i - 1) + dy * t;
                    double half = bough.halfWidth(i - 1) + (bough.halfWidth(i) - bough.halfWidth(i - 1)) * t;
                    if (inBox(boxes, x, y) || Foliage.inside(clear, x, y)) {
                        next += step;
                        continue;
                    }
                    for (int side = -1; side <= 1; side += 2) {
                        // just inside the wood: the twig leaves it
                        double nx = -dy / len * side;
                        double ny = dx / len * side;
                        long seed = bough.seed() * 1_000_003L + nodes.size();
                        nodes.add(new Node(x + nx * half * 0.4, y + ny * half * 0.4, -1, bough, seed, 2 * half));
                    }
                    next += step;
                }
                walked += len;
            }
        }
        return nodes;
    }

    /** Lets the twigs grow until no target pulls any more (or {@link #MAX_STEPS}). */
    private static void colonize(List<Node> nodes, List<double[]> targets, Hull hull, double longest, double reach,
                                 Shoots.Light light, List<Shape> seals, List<Shape> clear) {
        double influence = INFLUENCE * longest;
        double reached = REACHED * longest;
        NodeGrid grid = new NodeGrid(influence);
        for (int i = 0; i < nodes.size(); i++) {
            grid.add(nodes.get(i), i);
        }
        boolean[] used = new boolean[targets.size()];
        for (int step = 0; step < MAX_STEPS; step++) {
            for (Node n : nodes) {
                n.pullX = 0;
                n.pullY = 0;
                n.pulls = 0;
            }
            // every target pulls at the nearest node near enough; one reached is used up
            for (int t = 0; t < targets.size(); t++) {
                if (used[t]) {
                    continue;
                }
                double[] p = targets.get(t);
                int nearest = grid.nearest(nodes, p[0], p[1], influence);
                if (nearest < 0) {
                    continue;
                }
                Node n = nodes.get(nearest);
                double dx = p[0] - n.x;
                double dy = p[1] - n.y;
                double d = Math.hypot(dx, dy);
                if (d < reached) {
                    used[t] = true;
                    continue;
                }
                n.pullX += p[2] * dx / d;
                n.pullY += p[2] * dy / d;
                n.pulls += p[2];
            }
            boolean grew = false;
            int count = nodes.size();
            for (int i = 0; i < count; i++) {
                Node n = nodes.get(i);
                if (n.pulls == 0 || n.stuck || (n.bud() && n.children > 0) || n.children >= 2 || n.along >= reach) {
                    continue;
                }
                double mx = n.pullX / n.pulls;
                double my = n.pullY / n.pulls;
                double m = Math.hypot(mx, my);
                if (m < 0.2) {
                    n.stuck = true;                     // pulled to both sides alike: it would not move
                    continue;
                }
                double l = light.at(n.x, n.y);
                double gx = mx / m + LIGHT_PULL * Math.cos(l);
                double gy = my / m + LIGHT_PULL * Math.sin(l);
                double heading = Math.atan2(gy, gx);
                if (!hangs(n.seed)) {
                    // most twigs do not turn further away from the light than a little below level
                    double away = angleBetween(l, heading);
                    double most = Math.toRadians(MOST_AWAY);
                    if (Math.abs(away) > most) {
                        heading = l + Math.signum(away) * most;
                    }
                }
                double size = longest * (STEP_RIM + (STEP_CORE - STEP_RIM) * hull.depth(n.x, n.y));
                double x = n.x + Math.cos(heading) * size;
                double y = n.y + Math.sin(heading) * size;
                // never onto a seal; across a line only behind the bough (under the line)
                boolean blocked = Foliage.inside(seals, x, y)
                        || (!Shoots.behind(n.seed) && Foliage.inside(clear, x, y));
                if (blocked || tooClose(nodes, grid, i, x, y, 0.5 * size)) {
                    n.stuck = true;
                    continue;
                }
                Node child = new Node(x, y, i, n.bough, n.seed, n.boughWidth);
                child.along = n.along + size;
                n.children++;
                nodes.add(child);
                grid.add(child, nodes.size() - 1);
                grew = true;
            }
            if (!grew) {
                break;
            }
        }
    }

    /** {@code true} if the twigs of the bud with this seed may hang (see {@link #HANGING}). */
    private static boolean hangs(long seed) {
        return new Random(seed * 0x9E3779B97F4A7C15L + 71).nextDouble() < HANGING;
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

    /** {@code true} if another node than {@code self} (or its parent) lies closer than {@code least} to the point. */
    private static boolean tooClose(List<Node> nodes, NodeGrid grid, int self, double x, double y, double least) {
        int near = grid.nearest(nodes, x, y, least);
        return near >= 0 && near != self && near != nodes.get(self).parent;
    }

    /**
     * Turns the grown nodes into twigs (limbs from fork to fork, smoothed, as thick as the pipe model says) and
     * leaves (at the tips, and along the outermost twigs).
     */
    private static void build(List<Node> nodes, double foliage, List<Shape> clear, List<BranchNode> boxes,
                              List<Limb> limbs, List<Leaf> leaves, Map<Leaf, Limb> leafBoughs) {
        int n = nodes.size();
        List<List<Integer>> children = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            children.add(new ArrayList<>());
        }
        for (int i = 0; i < n; i++) {
            if (!nodes.get(i).bud()) {
                children.get(nodes.get(i).parent).add(i);
            }
        }
        // how many points hang on each node (children come after their parents), how many tips and how far the
        // farthest one is
        int[] size = new int[n];
        int[] tips = new int[n];
        double[] beyond = new double[n];
        for (int i = n - 1; i >= 0; i--) {
            size[i] += 1;
            // only a tip that shows counts: twigs ending behind boxes only are left out (their leaves would be
            // hidden)
            if (children.get(i).isEmpty() && !nodes.get(i).bud() && !inBox(boxes, nodes.get(i).x, nodes.get(i).y)) {
                tips[i] = 1;
            }
            Node node = nodes.get(i);
            if (!node.bud()) {
                size[node.parent] += size[i];
                tips[node.parent] += tips[i];
                Node p = nodes.get(node.parent);
                beyond[node.parent] = Math.max(beyond[node.parent],
                        beyond[i] + Math.hypot(node.x - p.x, node.y - p.y));
            }
        }
        // the spine smoothed: every point between its parent and its only child moves towards their middle
        double[] sx = new double[n];
        double[] sy = new double[n];
        for (int i = 0; i < n; i++) {
            sx[i] = nodes.get(i).x;
            sy[i] = nodes.get(i).y;
        }
        for (int pass = 0; pass < 2; pass++) {
            double[] tx = sx.clone();
            double[] ty = sy.clone();
            for (int i = 0; i < n; i++) {
                Node node = nodes.get(i);
                if (node.bud() || children.get(i).size() != 1) {
                    continue;
                }
                int c = children.get(i).get(0);
                tx[i] = 0.25 * sx[node.parent] + 0.5 * sx[i] + 0.25 * sx[c];
                ty[i] = 0.25 * sy[node.parent] + 0.5 * sy[i] + 0.25 * sy[c];
            }
            sx = tx;
            sy = ty;
        }
        // the twigs: from a bud or a fork along the only children to the next fork or tip
        for (int i = 0; i < n; i++) {
            Node node = nodes.get(i);
            boolean start = node.bud() || children.get(i).size() > 1;
            if (!start || (node.bud() && size[i] < LEAST_POINTS)) {
                continue;
            }
            for (int first : children.get(i)) {
                if (tips[first] == 0) {
                    continue;
                }
                List<Integer> chain = new ArrayList<>();
                chain.add(i);
                int at = first;
                while (true) {
                    chain.add(at);
                    if (children.get(at).size() != 1) {
                        break;
                    }
                    at = children.get(at).get(0);
                }
                Limb twig = twig(chain, nodes, tips, beyond, sx, sy);
                boolean behind = Shoots.behind(node.seed);
                limbs.add(behind ? twig.toBack() : twig);
                List<Leaf> own = leaves(chain, nodes, sx, sy, children.get(at).isEmpty(), foliage,
                        new Random(node.seed * 31 + first));
                for (Leaf leaf : own) {
                    if (onSomething(leaf, clear) || inBox(boxes, leaf.midrib().getX1(), leaf.midrib().getY1())) {
                        continue;                       // no leaf on a seal or a line, none hidden behind a box
                    }
                    // only the wood lies behind the bough: the leaves of a twig filling the crown stay in front (else
                    // they would lie under all other foliage)
                    leaves.add(leaf);
                    if (leafBoughs != null) {
                        leafBoughs.put(leaf, node.bough);
                    }
                }
            }
        }
    }

    /** {@code true} if the leaf lies on one of the shapes. */
    private static boolean onSomething(Leaf leaf, List<Shape> clear) {
        java.awt.geom.Rectangle2D b = leaf.shape().getBounds2D();
        for (Shape s : clear) {
            if (s instanceof java.awt.geom.Rectangle2D r && r.intersects(b)) {
                return true;
            }
            if (s.intersects(b)) {
                java.awt.geom.Area overlap = new java.awt.geom.Area(leaf.shape());
                overlap.intersect(new java.awt.geom.Area(s));
                if (!overlap.isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The limb along a chain of nodes, its width after the pipe model (and thickening towards its base), within its
     * bough's share.
     */
    private static Limb twig(List<Integer> chain, List<Node> nodes, int[] tips, double[] beyond, double[] sx,
                             double[] sy) {
        int m = chain.size();
        double[] x = new double[m];
        double[] y = new double[m];
        double[] half = new double[m];
        Node first = nodes.get(chain.get(0));
        double most = Math.max(TIP_WIDTH, BOUGH_SHARE * first.boughWidth);
        for (int k = 0; k < m; k++) {
            int i = chain.get(k);
            x[k] = sx[i];
            y[k] = sy[i];
            // the bud's own count is that of all its twigs: the twig starts as wide as the point after it
            int at = chain.get(Math.max(1, k));
            double pipe = TIP_WIDTH * Math.sqrt(Math.max(1, tips[at]));
            double taper = TIP_WIDTH + TAPER * beyond[at];
            half[k] = Math.min(most, Math.max(pipe, taper)) / 2;
        }
        return Crowns.rounded(x, y, half, first.seed * 7 + chain.get(1)).asFiller(true);
    }

    /** The leaves of a twig: three at its tip (if it ends there), and along it if it is one of the outermost. */
    private static List<Leaf> leaves(List<Integer> chain, List<Node> nodes, double[] sx, double[] sy, boolean tip,
                                     double foliage, Random random) {
        List<Leaf> leaves = new ArrayList<>();
        int m = chain.size();
        if (!tip) {
            return leaves;
        }
        for (int k = 2; k < m - 1; k += LEAF_EVERY) {
            int i = chain.get(k);
            int p = chain.get(k - 1);
            double heading = Math.atan2(sy[i] - sy[p], sx[i] - sx[p]);
            double side = (k / LEAF_EVERY) % 2 == 0 ? 1 : -1;
            leaves.add(leaf(sx[i], sy[i], heading + side * Math.toRadians(45 + 20 * random.nextDouble()), foliage,
                    random));
        }
        int end = chain.get(m - 1);
        int before = chain.get(m - 2);
        double heading = Math.atan2(sy[end] - sy[before], sx[end] - sx[before]);
        leaves.add(leaf(sx[end], sy[end], heading, foliage, random));
        for (int side = -1; side <= 1; side += 2) {
            leaves.add(leaf(sx[end], sy[end], heading + side * Math.toRadians(40 + 20 * random.nextDouble()), foliage,
                    random));
        }
        return leaves;
    }

    private static Leaf leaf(double x, double y, double angle, double foliage, Random random) {
        double length = (7 + 5 * random.nextDouble()) * (0.85 + 0.3 * foliage);
        double width = length * (0.3 + 0.1 * random.nextDouble());
        return Leaf.grow(x, y, angle + Math.toRadians((random.nextDouble() - 0.5) * 16), length, width,
                random.nextDouble());
    }

    /** Points in square cells, each with a value (a half-width), for looking up what lies near. */
    private static final class PointGrid {
        private final double cell;
        private final Map<Long, List<double[]>> cells = new HashMap<>();

        PointGrid(double cell) {
            this.cell = cell;
        }

        private long key(int i, int j) {
            return ((long) i << 32) ^ (j & 0xFFFFFFFFL);
        }

        void add(double x, double y, double value) {
            cells.computeIfAbsent(key((int) Math.floor(x / cell), (int) Math.floor(y / cell)),
                    k -> new ArrayList<>()).add(new double[] {x, y, value});
        }

        /** {@code true} if a point lies within {@code distance} (at most one cell). */
        boolean near(double x, double y, double distance) {
            return any(x, y, distance, 0);
        }

        /** {@code true} if a point lies within its value plus {@code margin} (values up to about a cell). */
        boolean withinHalf(double x, double y, double margin) {
            return any(x, y, margin + cell, 1);
        }

        /** Within {@code reach} cells: a point within {@code distance}, or within its value ({@code byValue} 1). */
        private boolean any(double x, double y, double reachDistance, double byValue) {
            int ci = (int) Math.floor(x / cell);
            int cj = (int) Math.floor(y / cell);
            int reach = (int) Math.ceil(reachDistance / cell);
            double distance = byValue > 0 ? reachDistance - cell : reachDistance;
            for (int j = cj - reach; j <= cj + reach; j++) {
                for (int i = ci - reach; i <= ci + reach; i++) {
                    for (double[] p : cells.getOrDefault(key(i, j), List.of())) {
                        double r = distance + byValue * p[2];
                        if ((p[0] - x) * (p[0] - x) + (p[1] - y) * (p[1] - y) < r * r) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }
    }

    /** The nodes in square cells, for finding the nearest. */
    private static final class NodeGrid {
        private final double cell;
        private final Map<Long, List<Integer>> cells = new HashMap<>();

        NodeGrid(double cell) {
            this.cell = cell;
        }

        private long key(int i, int j) {
            return ((long) i << 32) ^ (j & 0xFFFFFFFFL);
        }

        void add(Node n, int index) {
            cells.computeIfAbsent(key((int) Math.floor(n.x / cell), (int) Math.floor(n.y / cell)),
                    k -> new ArrayList<>()).add(index);
        }

        /** The index of the nearest node within {@code within} of the point, or -1. */
        int nearest(List<Node> nodes, double x, double y, double within) {
            int ci = (int) Math.floor(x / cell);
            int cj = (int) Math.floor(y / cell);
            int best = -1;
            double bestD = within * within;
            for (int j = cj - 1; j <= cj + 1; j++) {
                for (int i = ci - 1; i <= ci + 1; i++) {
                    for (int k : cells.getOrDefault(key(i, j), List.of())) {
                        Node n = nodes.get(k);
                        double d = (n.x - x) * (n.x - x) + (n.y - y) * (n.y - y);
                        if (d < bestD) {
                            bestD = d;
                            best = k;
                        }
                    }
                }
            }
            return best;
        }
    }
}
