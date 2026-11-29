package com.bw.jAncestryChart.layout;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The foliage of the {@link LineStyle#TRUNK trunk} style: masses of leaves filling the crowns and the tree, not
 * bound to single twigs. It grows from the leaves on the twigs (which give every crown and shoot its shape) and from
 * the boughs below them.
 *
 * <p><b>1. Zones.</b> Every leaf on a twig (they sit at the ends of the skeleton) is the centre of a soft round
 * blob; overlapping blobs melt into one zone ("metaballs": a field adding up a smooth bump per centre, the zone
 * where it exceeds a threshold). The threshold is roughened with two octaves of value noise, so the rim of a crown
 * is not a row of circles but looks grown. Further centres fill the tree:
 * <ul>
 * <li><b>Along the twigs.</b> The outermost twigs (those that do not fork on) carry blobs all along them; the
 * twigs and stems below the forks at a quarter of the places, evenly spread.</li>
 * <li><b>Concave hulls.</b> The leaves on twigs whose boxes share a father stem (the box their wood comes from:
 * the crowns of a couple, the shoots on their boughs) form a group; its α-hull (the concave hull: what is left when
 * every empty disc of radius α ({@value #ALPHA} leaves) is taken away, a closing of the points) is filled with
 * centres, so neighbouring crowns and shoots grow into one mass.</li>
 * <li><b>Along the boughs.</b> The boughs below the crowns carry clusters of leaves too, fewer the further they are
 * from the crowns: on a bough leading to a crown at half the places tried, one bough further in at
 * {@value #ALONG_DEEPER} of them, further in none.</li>
 * </ul>
 *
 * <p><b>2. Points.</b> The zones are filled with points at an even, random spacing (Poisson-disk sampling,
 * Bridson's algorithm): a closed mass of leaves without holes. Towards the rim fewer points are kept, and a few
 * lie just beyond it, so the crowns end airily, with single leaves sticking out.
 *
 * <p><b>3. Leaves.</b> Each point is the middle of a plain leaf (three forms, no veins). It points out of the
 * crown (away from where the field rises, i.e. away from the local centre of the mass) and along the leaf on the
 * twig nearest to it (on a bough: away from the bough), turned by up to {@value #JITTER}°. Leaves deep in a mass
 * are bigger (up to {@value #CORE_SIZE} times), those at its rim smaller (down to {@value #RIM_SIZE}), the same for
 * the crowns as for the shoots and the twigs filling the crown (so also at the rim of the whole tree), every one
 * varies by up to {@value #SIZE_JITTER}, and leaves on thick boughs are a little bigger. Young sprouts of three
 * to five leaves sit right on the boughs (at {@value #SPROUT_SHARE} of the places tried along the inner boughs) and
 * loosen the skeleton.
 *
 * <p><b>Wind.</b> If asked for, single leaves blow about the tree: in its gaps and a little beyond, within the oval
 * of the whole crown, from a few to many, pointing away from its middle.
 *
 * <p><b>4. Layers.</b> The light comes from one direction for the whole chart (by default from the upper left, as
 * on the wood), or from above every crown (in a fan chart: from outside). Which side of a crown faces it is
 * measured on a second, coarse field as wide as a crown (on the fine one every bump of the rim would face its own
 * way). Leaves on the side facing the light, mostly at the rim, belong to the lit layer (lighter, warmer greens,
 * painted over the wood, which they partly cover); those on the far side and deep inside to the shaded layer
 * (darker, muted greens). Most shaded leaves are painted below the wood, some over it ({@link Leaf.Layer#OVER}:
 * from {@value #OVER_RIM} at the rim of a mass to {@value #OVER_DEEP} deep in it), so the twigs show only here and
 * there instead of lying on top of all the shade. The tones come in a few steps; leaves growing further inside
 * the tree (in the hulls, on the boughs) are darker and cooler, the crown's own shadow.
 *
 * <p><b>In front or behind.</b> A leaf goes with the leaf on the twig nearest to it: where that is painted behind
 * the wood (a shoot growing behind its bough), both layers of the foliage there are too, with the shoot's wood
 * between them (its lit layer over the shade of the rest, but under the bough). The twigs filling the crown
 * ({@link Canopy}) lie behind their bough with their wood only: their foliage stays in front.
 *
 * <p>The foliage changes nothing else: the crowns and shoots are grown and fitted by their twigs' leaves. It keeps
 * clear of the seals and of the lines between partners standing apart, and grows nothing that a box would hide
 * entirely. Everything is seeded: the foliage is always the same.
 */
final class Foliage {

    /** The coarse field that tells the sides of a crown apart: its blobs' radius, in longest leaves. */
    private static final double CROWN = 4.5;
    /** The blob around a leaf on a twig: its radius, as a share of the longest leaf (at density 0 and 1). */
    private static final double BLOB = 1.0;
    private static final double BLOB_DENSE = 2.0;
    /**
     * The blobs of all centres, as a share of the above: the same for the crowns, the shoots and the twigs filling
     * the crown, so their foliage looks alike.
     */
    private static final double BLOB_SHARE = 1.6;
    /** The distance between the centres along a twig, in blob radii, and how far inside the tree they count. */
    private static final double TWIG_STEP = 0.8;
    private static final double TWIG_INNER = 0.15;
    /** Along twigs and stems below their forks only this share of the places get foliage. */
    private static final double STEM_SHARE = 0.25;
    /** The cells in which the starts of the twigs are looked up. */
    private static final double FORK_CELL = 2;
    /** The field's threshold: inside the zone where the blobs add up to more. */
    private static final double THRESHOLD = 0.5;
    /** How much the noise changes the threshold (two octaves, as shares of it). */
    private static final double ROUGH = 0.32;
    private static final double ROUGH_FINE = 0.16;
    /** The wavelengths of the noise, as multiples of the longest leaf. */
    private static final double WAVE = 2.6;
    private static final double WAVE_FINE = 1.1;
    /** The spacing of the points, as a share of a leaf's width (at density 0 and 1). */
    private static final double SPACING = 1.6;
    private static final double SPACING_DENSE = 0.72;
    /** Candidates tried around each point before it is given up (Bridson). */
    private static final int TRIES = 18;
    /** Where the field is this much above the threshold (as a share of it), a point lies deep in the crown. */
    private static final double DEEP = 1.2;
    /** At the rim only this share of the points is kept; it grows to all points within this depth. */
    private static final double RIM_KEEP = 0.4;
    private static final double RIM_DEPTH = 0.45;
    /** Points just beyond the rim (down to this share of the threshold) are kept as single leaves this often. */
    private static final double BEYOND = 0.65;
    private static final double BEYOND_KEEP = 0.12;
    /** The leaves: their length and width as shares of the longest leaf on a twig. */
    private static final double LENGTH = 0.72;
    private static final double WIDTH = 0.36;
    /** The size of a leaf at the rim of a mass and deep in it, and how much each varies (up and down). */
    private static final double RIM_SIZE = 0.8;
    private static final double CORE_SIZE = 1.2;
    private static final double SIZE_JITTER = 0.15;
    /**
     * A leaf this far (in longest leaves) from the rim of its mass is as big as in the core; the rim is where the
     * field is less than this many times the threshold.
     */
    private static final double SIZE_DEPTH = 2.5;
    private static final double RIM_LEVEL = 1.3;
    /** Leaves on thick boughs are this much bigger; the full amount from this half-width of the bough. */
    private static final double THICK_SIZE = 0.1;
    private static final double THICK_HALF = 8;
    /** How far a leaf may turn from its direction (degrees). */
    private static final int JITTER = 25;
    /** How much a leaf follows the twig's leaf next to it, compared to pointing out of the crown. */
    private static final double ALONG_TWIG = 0.8;
    /** The radius α of the concave hulls, in longest leaves, and the size of the grid they are found on. */
    private static final double ALPHA = 5;
    private static final double HULL_CELL = 0.5;
    /** The spacing of the centres filling a hull, in blob radii (none closer to a leaf on a twig). */
    private static final double HULL_FILL = 0.75;
    /** The clusters along the boughs: how often one grows at a place tried, by the bough's rank. */
    private static final double ALONG_TIPS = 0.5;
    private static final double ALONG_DEEPER = 0.15;
    private static final double[] ALONG = {ALONG_TIPS, ALONG_DEEPER};
    /** The distance between the places tried along a bough, in blob radii. */
    private static final double ALONG_STEP = 1.1;
    /** Sprouts on the boughs: how often one grows at a place tried, and the distance of these, in longest leaves. */
    private static final double SPROUT_SHARE = 0.15;
    private static final double SPROUT_STEP = 1.6;
    /** Sprouts grow on the boughs up to this rank. */
    private static final int SPROUT_RANKS = 3;
    /** A sprout's leaves are this long (as a share of a leaf) and fan out by up to this (degrees, both ways). */
    private static final double SPROUT_LENGTH = 0.8;
    private static final double SPROUT_SPREAD = 50;
    /**
     * Leaves in the wind: the grid they are tried on (in longest leaves) and how often one is kept there, at the
     * least wind and at the most.
     */
    private static final double WIND_SPACING = 5;
    private static final double WIND_SPACING_STRONG = 2;
    private static final double WIND_KEEP = 0.15;
    private static final double WIND_KEEP_STRONG = 0.7;
    /** They stay within about this many longest leaves of the foliage and the wood (at the least and most wind). */
    private static final double WIND_REACH = 4;
    private static final double WIND_REACH_STRONG = 8;
    private static final double WIND_NEAR = 0.2;
    /**
     * How far inside the tree a leaf grows (0 at the tips, 1 deep inside): it is darker and cooler then. In a
     * hull, on a bough by its rank, in the wind.
     */
    private static final double HULL_INNER = 0.3;
    private static final double[] ALONG_INNER = {0.5, 0.85};
    private static final double WIND_INNER = 0.6;
    /**
     * How often a leaf is lit: on the side of its crown away from the light, and at the rim of the side facing it
     * (deep inside that side half as often, and inside the tree less often).
     */
    private static final double LIT_AWAY = 0.15;
    private static final double LIT_FACING = 0.95;
    private static final double LIT_INNER = 0.5;
    /**
     * How often a shaded leaf lies over the wood ({@link Leaf.Layer#OVER}): at the rim of its mass and deep in it.
     */
    private static final double OVER_RIM = 0.1;
    private static final double OVER_DEEP = 0.5;
    /** The tones of a layer: how much the light, the depth and chance decide them. */
    private static final double BY_LIGHT = 0.45;
    private static final double BY_DEPTH = 0.4;
    private static final double BY_CHANCE = 0.15;
    /**
     * Each layer has three tones; they overlap by one (the lit layer's darkest is the shaded one's lightest). Below
     * them lies one more, darker and cooler, for leaves inside the tree: six in all.
     */
    private static final int TONES = 3;
    private static final int STEPS = 2 * TONES;
    /** Space kept around the seals and lines (beyond half a leaf). */
    private static final double CLEAR = 2;

    private Foliage() {
    }

    /** The foliage grown from the leaves on the twigs alone (no boughs, no groups, no boxes). */
    static List<Leaf> grow(List<Leaf> twigLeaves, double density, double foliage, Shoots.Light light,
                           List<Couple> couples) {
        return grow(twigLeaves, null, List.of(), List.of(), List.of(), density, 0, foliage, light, couples);
    }

    /**
     * The foliage grown from the leaves on the twigs and the boughs.
     *
     * @param twigLeaves the leaves on the twigs
     * @param stems      for every leaf on a twig its father stem (leaves with the same one form a group, filled
     *                   as a whole); negative: none. {@code null}: no groups
     * @param twigs      the twigs of the crowns, shoots and branches: foliage grows all along them
     * @param boughs     the boughs of the family tree, with their ranks
     * @param boxes      the boxes: nothing grows where one would hide it entirely
     * @param density    how dense the foliage is (0 to 1)
     * @param wind       how many leaves blow about the tree (0: none, 1: many)
     * @param foliage    the foliage setting (the size of the leaves)
     * @param light      where the light comes from at a point (radians, screen coordinates)
     * @param couples    their seals and the lines between partners standing apart stay clear of leaves
     * @return the leaves of both layers, the shaded ones first, each layer from dark to light
     */
    static List<Leaf> grow(List<Leaf> twigLeaves, long[] stems, List<Limb> twigs, List<Bough> boughs,
                           List<BranchNode> boxes, double density, double wind, double foliage, Shoots.Light light,
                           List<Couple> couples) {
        List<Leaf> result = new ArrayList<>();
        if (twigLeaves.isEmpty()) {
            return result;
        }
        double longest = Crowns.leafLength(foliage);
        double radius = longest * (BLOB + (BLOB_DENSE - BLOB) * density);
        double leafLength = longest * LENGTH;
        List<Shape> clear = clear(couples, leafLength / 2 + CLEAR);

        // x, y, direction, behind, inner, size, blob (its radius as a share of the usual)
        List<double[]> centres = tips(twigLeaves);
        if (stems != null) {
            centres.addAll(hulls(centres, stems, radius, longest, boxes));
        }
        centres.addAll(alongTwigs(twigs, radius, boxes));
        centres.addAll(alongBoughs(boughs, radius, light, boxes));
        // all blobs alike: the crowns' foliage grows as the shoots' does
        for (double[] c : centres) {
            c[6] = BLOB_SHARE;
        }
        Field field = new Field(centres, radius, longest, true);
        Field crowns = new Field(centres, longest * CROWN, longest, false);
        double spacing = leafLength * WIDTH * (SPACING + (SPACING_DENSE - SPACING) * density);
        List<double[]> points = sample(field, spacing, clear);
        double[] inward = inward(points, field, SIZE_DEPTH * longest);

        Random random = new Random(0x51F01A6EL);
        List<double[]> kept = new ArrayList<>();       // x, y, angle, length, width, step, form, lit, behind
        double[] at = new double[7];
        for (int n = 0; n < points.size(); n++) {
            double[] p = points.get(n);
            field.at(p[0], p[1], at);
            double threshold = field.threshold(p[0], p[1]);
            double depth = Math.max(0, Math.min(1, (at[0] - threshold) / (DEEP * threshold)));
            double chance = random.nextDouble();
            boolean beyond = at[0] < threshold;
            if (beyond ? chance > BEYOND_KEEP
                    : chance > RIM_KEEP + (1 - RIM_KEEP) * smooth(depth / RIM_DEPTH)) {
                continue;
            }
            // out of the crown (down the field), and along the twig's leaf next to it
            double gx = -at[1];
            double gy = -at[2];
            double g = Math.hypot(gx, gy);
            double out = g < 1e-12 ? at[3] : Math.atan2(gy, gx);
            double outWeight = g < 1e-12 ? 0 : 1 - 0.5 * depth;
            double vx = outWeight * Math.cos(out) + ALONG_TWIG * Math.cos(at[3]);
            double vy = outWeight * Math.sin(out) + ALONG_TWIG * Math.sin(at[3]);
            double angle = Math.atan2(vy, vx) + Math.toRadians((random.nextDouble() * 2 - 1) * JITTER);
            // bigger deep in its mass, smaller at its rim (so at the rim of the tree too), wherever the mass is
            double length = leafLength * at[6] * (RIM_SIZE + (CORE_SIZE - RIM_SIZE) * smooth(inward[n]))
                    * jitter(random);
            leaf(kept, random, crowns, light, p[0], p[1], angle, length, depth, smooth(inward[n]), at[5],
                    at[4] > 0);
        }
        sprouts(kept, random, boughs, crowns, light, leafLength, boxes, clear);
        if (wind > 0) {
            double reach = (WIND_REACH + (WIND_REACH_STRONG - WIND_REACH) * wind) * longest;
            inTheWind(kept, wind, field, crowns, tree(centres, boughs, longest, reach), light, leafLength, longest,
                    boxes, clear);
        }

        // from dark to light: the lighter leaves on top (of the leaves of the same tone, the shaded ones first)
        kept.sort(Comparator.<double[]>comparingDouble(k -> k[5]).thenComparingDouble(k -> k[7]));
        for (double[] k : kept) {
            Leaf.Layer layer = k[7] == 1 ? Leaf.Layer.LIGHT : k[7] == 2 ? Leaf.Layer.OVER : Leaf.Layer.SHADE;
            double tone = 1 - k[5] / (STEPS - 1);
            double length = k[3];
            double bx = k[0] - Math.cos(k[2]) * length / 2;
            double by = k[1] - Math.sin(k[2]) * length / 2;
            result.add(Leaf.of(Leaf.Form.values()[(int) k[6]], bx, by, k[2], length, k[4], tone,
                    layer, k[8] > 0));
        }
        // no leaf on a seal (its middle keeps clear of it, but a long leaf may still reach it)
        List<java.awt.geom.Rectangle2D> seals = new ArrayList<>();
        for (Couple c : couples) {
            if (c.hasSeal()) {
                seals.add(c.sealBounds());
            }
        }
        result.removeIf(leaf -> {
            java.awt.geom.Rectangle2D b = leaf.shape().getBounds2D();
            return seals.stream().anyMatch(b::intersects);
        });
        // the shaded layer first (it is painted first anyway); within each layer from dark to light
        List<Leaf> ordered = new ArrayList<>(result.size());
        result.stream().filter(Leaf::backdrop).forEach(ordered::add);
        result.stream().filter(l -> !l.backdrop()).forEach(ordered::add);
        return ordered;
    }

    /**
     * A leaf with its middle at {@code (x, y)}, added to {@code kept}: its form and width, its layer (lit on the
     * side of its crown facing the light, mostly at the rim, rarely inside the tree) and its tone.
     *
     * @param depth how deep in its mass it lies (0 at the rim, 1 deep inside), by the field
     * @param cover how deep in its mass it lies by the distance to its rim: deep inside, a shaded leaf lies over the
     *              wood more often
     * @param inner how far inside the tree it grows (0 at the tips): darker then
     */
    private static void leaf(List<double[]> kept, Random random, Field crowns, Shoots.Light light, double x,
                             double y, double angle, double length, double depth, double cover, double inner,
                             boolean behind) {
        Leaf.Form form = Leaf.Form.values()[random.nextInt(Leaf.Form.values().length)];
        double width = length * WIDTH * (form == Leaf.Form.ROUND ? 1.75 : form == Leaf.Form.OVATE ? 1.3 : 1)
                * (0.9 + 0.2 * random.nextDouble());
        if (form == Leaf.Form.ROUND) {
            length *= 0.8;
        }
        double[] crown = new double[7];
        crowns.at(x, y, crown);
        double c = Math.hypot(crown[1], crown[2]);
        double facing = c < 1e-12 ? 0.5 : 0.5 + 0.5 * Math.cos(Math.atan2(-crown[2], -crown[1]) - light.at(x, y));
        boolean lit = random.nextDouble() < (LIT_AWAY + (LIT_FACING - LIT_AWAY) * facing * facing
                * (1 - 0.5 * depth)) * (1 - LIT_INNER * inner);
        double brightness = BY_LIGHT * facing + BY_DEPTH * (1 - depth) + BY_CHANCE * random.nextDouble();
        int step = 1 + (lit ? TONES - 1 : 0) + Math.min(TONES - 1, (int) (brightness * TONES));
        if (random.nextDouble() < inner) {
            step--;                                 // inside the tree: in its own shadow
        }
        // of the shaded leaves, some lie over the wood: more of them deep in the mass, where the twigs are
        boolean over = !lit && random.nextDouble() < OVER_RIM + (OVER_DEEP - OVER_RIM) * cover;
        kept.add(new double[] {x, y, angle, length, width, Math.max(0, step), form.ordinal(), lit ? 1 : over ? 2 : 0,
                behind ? 1 : 0});
    }

    /**
     * How far inside its mass every point lies: its distance to the nearest point at the rim (where the field is
     * barely above the threshold), as a share of {@code deep} (1 at that distance and beyond).
     */
    private static double[] inward(List<double[]> points, Field field, double deep) {
        double[] inward = new double[points.size()];
        Map<Long, List<double[]>> rim = new java.util.HashMap<>();
        for (double[] p : points) {
            if (field.value(p[0], p[1]) < RIM_LEVEL * field.threshold(p[0], p[1])) {
                rim.computeIfAbsent(cell(p[0], p[1], deep), k -> new ArrayList<>()).add(p);
            }
        }
        for (int n = 0; n < points.size(); n++) {
            double[] p = points.get(n);
            int ci = (int) Math.floor(p[0] / deep);
            int cj = (int) Math.floor(p[1] / deep);
            double best = deep * deep;
            for (int j = cj - 1; j <= cj + 1; j++) {
                for (int i = ci - 1; i <= ci + 1; i++) {
                    for (double[] q : rim.getOrDefault(((long) i << 32) ^ (j & 0xFFFFFFFFL), List.of())) {
                        best = Math.min(best, (q[0] - p[0]) * (q[0] - p[0]) + (q[1] - p[1]) * (q[1] - p[1]));
                    }
                }
            }
            inward[n] = Math.sqrt(best) / deep;
        }
        return inward;
    }

    private static long cell(double x, double y, double size) {
        return ((long) Math.floor(x / size) << 32) ^ ((long) Math.floor(y / size) & 0xFFFFFFFFL);
    }

    /** A random factor for a leaf's size: 1 ± {@link #SIZE_JITTER}. */
    private static double jitter(Random random) {
        return 1 - SIZE_JITTER + 2 * SIZE_JITTER * random.nextDouble();
    }

    /** The centres of the leaves on the twigs: x, y, direction, behind, inner (0), size (1). */
    private static List<double[]> tips(List<Leaf> leaves) {
        List<double[]> tips = new ArrayList<>();
        for (Leaf leaf : leaves) {
            Line2D rib = leaf.midrib();
            // the middle of the leaf (its midrib reaches 0.85 of its length)
            double x = rib.getX1() + (rib.getX2() - rib.getX1()) * 0.5 / 0.85;
            double y = rib.getY1() + (rib.getY2() - rib.getY1()) * 0.5 / 0.85;
            tips.add(new double[] {x, y, Math.atan2(rib.getY2() - rib.getY1(), rib.getX2() - rib.getX1()),
                    leaf.behind() ? 1 : 0, 0, 1, 1});
        }
        return tips;
    }

    /**
     * Centres filling the concave hull of every group of leaves on twigs with the same father stem. The α-hull is
     * found on a grid as a closing: the cells within α of a leaf, less those within α of a cell that is not.
     */
    private static List<double[]> hulls(List<double[]> tips, long[] stems, double radius, double longest,
                                        List<BranchNode> boxes) {
        Map<Long, List<double[]>> groups = new LinkedHashMap<>();
        for (int i = 0; i < tips.size() && i < stems.length; i++) {
            if (stems[i] >= 0) {
                groups.computeIfAbsent(stems[i], k -> new ArrayList<>()).add(tips.get(i));
            }
        }
        List<double[]> fill = new ArrayList<>();
        double alpha = ALPHA * longest;
        double cell = HULL_CELL * longest;
        int reach = (int) Math.ceil(alpha / cell);
        List<int[]> disc = new ArrayList<>();
        for (int dj = -reach; dj <= reach; dj++) {
            for (int di = -reach; di <= reach; di++) {
                if ((di * di + dj * dj) * cell * cell <= alpha * alpha) {
                    disc.add(new int[] {di, dj});
                }
            }
        }
        double gap = HULL_FILL * radius;
        int every = Math.max(1, (int) Math.round(gap / cell));
        for (Map.Entry<Long, List<double[]>> e : groups.entrySet()) {
            List<double[]> group = e.getValue();
            if (group.size() < 3) {
                continue;
            }
            double x0 = Double.MAX_VALUE;
            double y0 = Double.MAX_VALUE;
            double x1 = -Double.MAX_VALUE;
            double y1 = -Double.MAX_VALUE;
            for (double[] p : group) {
                x0 = Math.min(x0, p[0]);
                y0 = Math.min(y0, p[1]);
                x1 = Math.max(x1, p[0]);
                y1 = Math.max(y1, p[1]);
            }
            double pad = alpha + 2 * cell;
            double ox = x0 - pad;
            double oy = y0 - pad;
            int cols = (int) Math.ceil((x1 - x0 + 2 * pad) / cell) + 1;
            int rows = (int) Math.ceil((y1 - y0 + 2 * pad) / cell) + 1;
            // the cells within α of a leaf
            boolean[] near = new boolean[cols * rows];
            for (double[] p : group) {
                int ci = (int) ((p[0] - ox) / cell);
                int cj = (int) ((p[1] - oy) / cell);
                for (int[] d : disc) {
                    int i = ci + d[0];
                    int j = cj + d[1];
                    if (i >= 0 && j >= 0 && i < cols && j < rows) {
                        double dx = ox + (i + 0.5) * cell - p[0];
                        double dy = oy + (j + 0.5) * cell - p[1];
                        if (dx * dx + dy * dy <= alpha * alpha) {
                            near[j * cols + i] = true;
                        }
                    }
                }
            }
            Random random = new Random(e.getKey() * 0x9E3779B97F4A7C15L + 5);
            for (int j = every / 2; j < rows; j += every) {
                for (int i = every / 2; i < cols; i += every) {
                    if (!near[j * cols + i] || !closed(near, cols, rows, i, j, disc)) {
                        continue;
                    }
                    double x = ox + (i + 0.5 + (random.nextDouble() - 0.5) * 0.6 * every) * cell;
                    double y = oy + (j + 0.5 + (random.nextDouble() - 0.5) * 0.6 * every) * cell;
                    double[] nearest = null;
                    double best = Double.MAX_VALUE;
                    for (double[] p : group) {
                        double d = (p[0] - x) * (p[0] - x) + (p[1] - y) * (p[1] - y);
                        if (d < best) {
                            best = d;
                            nearest = p;
                        }
                    }
                    if (best < 0.8 * gap * 0.8 * gap || hidden(boxes, x, y, 0.5 * radius)) {
                        continue;                       // covered by the leaves on the twigs, or by a box
                    }
                    fill.add(new double[] {x, y, nearest[2], nearest[3], HULL_INNER, 1, 1});
                }
            }
        }
        return fill;
    }

    /** {@code true} if every cell within α of the cell {@code (i, j)} is near a leaf (it is in the hull). */
    private static boolean closed(boolean[] near, int cols, int rows, int i, int j, List<int[]> disc) {
        for (int[] d : disc) {
            int a = i + d[0];
            int b = j + d[1];
            if (a < 0 || b < 0 || a >= cols || b >= rows || !near[b * cols + a]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Clusters of centres along the boughs below the crowns, beside the wood: fewer the further a bough is from
     * the crowns. Their leaves point away from the bough, a little towards the light.
     */
    private static List<double[]> alongBoughs(List<Bough> boughs, double radius, Shoots.Light light,
                                              List<BranchNode> boxes) {
        List<double[]> centres = new ArrayList<>();
        double step = ALONG_STEP * radius;
        for (Bough b : boughs) {
            if (b.rank() < 0 || b.rank() >= ALONG.length) {
                continue;
            }
            Limb limb = b.limb();
            Random random = new Random(limb.seed() * 0x9E3779B97F4A7C15L + 17);
            for (double[] s : along(limb, step, random.nextDouble())) {
                boolean grows = random.nextDouble() < ALONG[b.rank()];
                double side = random.nextBoolean() ? 1 : -1;
                double off = random.nextDouble();
                int count = 3 + random.nextInt(3);
                if (!grows) {
                    continue;
                }
                double half = s[4];
                double cx = s[0] + s[2] * side * (half + radius * (0.2 + 0.6 * off));
                double cy = s[1] + s[3] * side * (half + radius * (0.2 + 0.6 * off));
                if (hidden(boxes, cx, cy, 0.5 * radius)) {
                    continue;
                }
                double l = light.at(cx, cy);
                double dir = Math.atan2(s[3] * side + 0.5 * Math.sin(l), s[2] * side + 0.5 * Math.cos(l));
                double size = 1 + THICK_SIZE * Math.min(1, half / THICK_HALF);
                for (int k = 0; k < count; k++) {
                    double a = random.nextDouble() * 2 * Math.PI;
                    double d = random.nextDouble() * 0.7 * radius;
                    centres.add(new double[] {cx + Math.cos(a) * d, cy + Math.sin(a) * d, dir, 0,
                            ALONG_INNER[b.rank()], size, 1});
                }
            }
        }
        return centres;
    }

    /**
     * Centres all along the twigs of the crowns, shoots and branches (not only at their ends), where no box hides
     * them: along the outermost twigs everywhere, along twigs and stems that fork on (below the forks) at only
     * {@value #STEM_SHARE} of the places, evenly from base to fork (about a quarter of the foliage).
     */
    private static List<double[]> alongTwigs(List<Limb> twigs, double radius, List<BranchNode> boxes) {
        // where twigs start: a twig with others starting at its end forks there
        Map<Long, List<double[]>> starts = new java.util.HashMap<>();
        for (Limb twig : twigs) {
            starts.computeIfAbsent(cell(twig.x(0), twig.y(0), FORK_CELL), k -> new ArrayList<>())
                    .add(new double[] {twig.x(0), twig.y(0)});
        }
        List<double[]> centres = new ArrayList<>();
        int every = (int) Math.round(1 / STEM_SHARE);
        for (Limb twig : twigs) {
            boolean stem = forks(twig, starts);
            Random random = new Random(twig.seed() * 0x9E3779B97F4A7C15L + 41);
            // along a stem: every fourth place, evenly from its base to its fork (chosen by chance, they could all
            // lie at its base)
            int first = random.nextInt(every);
            List<double[]> places = along(twig, TWIG_STEP * radius, 0.5);
            for (int k = 0; k < places.size(); k++) {
                double[] s = places.get(k);
                if (stem && (k - first) % every != 0 || hidden(boxes, s[0], s[1], 0.5 * radius)) {
                    continue;
                }
                // the twig's direction: the normal turned back
                double dir = Math.atan2(-s[2], s[3]);
                // a twig filling the crown lies behind its bough with its wood only, its foliage in front
                double behind = twig.behind() && !twig.filler() ? 1 : 0;
                centres.add(new double[] {s[0], s[1], dir, behind, TWIG_INNER, 1, 1});
            }
        }
        return centres;
    }

    /** {@code true} if other twigs start at the end of this one (it forks there). */
    private static boolean forks(Limb twig, Map<Long, List<double[]>> starts) {
        int end = Math.max(1, Crowns.end(twig));
        double x = twig.x(end);
        double y = twig.y(end);
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                for (double[] s : starts.getOrDefault(cell(x + i * FORK_CELL, y + j * FORK_CELL, FORK_CELL),
                        List.of())) {
                    if (Math.hypot(s[0] - x, s[1] - y) < 0.5) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Places along a limb's spine, {@code step} apart (the first {@code start} steps from its base): x, y, the
     * normal (length 1) and the half-width there.
     */
    private static List<double[]> along(Limb limb, double step, double start) {
        List<double[]> places = new ArrayList<>();
        double next = step * start;
        double walked = 0;
        for (int i = 1; i < limb.size(); i++) {
            double x0 = limb.x(i - 1);
            double y0 = limb.y(i - 1);
            double dx = limb.x(i) - x0;
            double dy = limb.y(i) - y0;
            double len = Math.hypot(dx, dy);
            if (len < 1e-12) {
                continue;
            }
            while (next <= walked + len) {
                double t = (next - walked) / len;
                places.add(new double[] {x0 + dx * t, y0 + dy * t, -dy / len, dx / len,
                        limb.halfWidth(i - 1) + (limb.halfWidth(i) - limb.halfWidth(i - 1)) * t});
                next += step;
            }
            walked += len;
        }
        return places;
    }

    /**
     * Young sprouts right on the boughs, where no branch of the family tree leaves: three to five small leaves
     * fanning out from the edge of the wood, at a few of the places tried along the inner boughs.
     */
    private static void sprouts(List<double[]> kept, Random random, List<Bough> boughs, Field crowns,
                                Shoots.Light light, double leafLength, List<BranchNode> boxes, List<Shape> clear) {
        double step = SPROUT_STEP * leafLength / LENGTH;
        for (Bough b : boughs) {
            if (b.rank() < 0 || b.rank() >= SPROUT_RANKS) {
                continue;
            }
            Limb limb = b.limb();
            Random place = new Random(limb.seed() * 0x9E3779B97F4A7C15L + 29);
            for (double[] s : along(limb, step, place.nextDouble())) {
                boolean grows = place.nextDouble() < SPROUT_SHARE;
                double side = place.nextBoolean() ? 1 : -1;
                if (!grows) {
                    continue;
                }
                double[] n = {s[2], s[3]};
                double half = s[4];
                double x = s[0] + n[0] * side * half * 0.85;
                double y = s[1] + n[1] * side * half * 0.85;
                if (hidden(boxes, x, y, 0.3 * leafLength) || inside(clear, x, y)) {
                    continue;
                }
                double l = light.at(x, y);
                double out = Math.atan2(n[1] * side + 0.7 * Math.sin(l), n[0] * side + 0.7 * Math.cos(l));
                double size = 1 + THICK_SIZE * Math.min(1, half / THICK_HALF);
                double inner = Math.min(1, 0.4 + 0.25 * b.rank());
                int count = 3 + place.nextInt(3);
                for (int k = 0; k < count; k++) {
                    double a = out + Math.toRadians(-SPROUT_SPREAD + 2 * SPROUT_SPREAD * (k + 0.5) / count
                            + (place.nextDouble() * 2 - 1) * 8);
                    double length = leafLength * SPROUT_LENGTH * size * jitter(place);
                    double mx = x + Math.cos(a) * length * 0.55;
                    double my = y + Math.sin(a) * length * 0.55;
                    if (inside(clear, mx, my)) {
                        continue;
                    }
                    leaf(kept, random, crowns, light, mx, my, a, length, 0.3, 0.3, inner, false);
                }
            }
        }
    }

    /**
     * Single leaves blowing about the tree: in its gaps and a little beyond, within the oval of the whole crown
     * (around all centres); {@code wind} from 0 (a few) to 1 (many, reaching further).
     */
    private static void inTheWind(List<double[]> kept, double wind, Field field, Field crowns, Field tree,
                                  Shoots.Light light, double leafLength, double longest, List<BranchNode> boxes,
                                  List<Shape> clear) {
        double cx = (field.minX + field.maxX) / 2;
        double cy = (field.minY + field.maxY) / 2;
        double ax = (field.maxX - field.minX) / 2 - field.radius;
        double ay = (field.maxY - field.minY) / 2 - field.radius;
        if (ax <= 0 || ay <= 0) {
            return;
        }
        double spacing = (WIND_SPACING + (WIND_SPACING_STRONG - WIND_SPACING) * wind) * longest;
        double keepShare = WIND_KEEP + (WIND_KEEP_STRONG - WIND_KEEP) * wind;
        Random random = new Random(0x2F1A7E5L);
        double[] at = new double[7];
        for (double y = cy - ay; y < cy + ay; y += spacing) {
            for (double x = cx - ax; x < cx + ax; x += spacing) {
                double px = x + random.nextDouble() * spacing;
                double py = y + random.nextDouble() * spacing;
                boolean keep = random.nextDouble() < keepShare;
                double turn = (random.nextDouble() * 2 - 1) * Math.toRadians(60);
                double size = jitter(random);
                double ex = (px - cx) / ax;
                double ey = (py - cy) / ay;
                if (!keep || ex * ex + ey * ey > 1 || tree.value(px, py) < WIND_NEAR
                        || field.value(px, py) >= BEYOND * field.threshold(px, py)
                        || hidden(boxes, px, py, 0.5 * leafLength) || inside(clear, px, py)) {
                    continue;
                }
                crowns.at(px, py, at);
                double angle = Math.atan2(py - cy, px - cx) + turn;
                leaf(kept, random, crowns, light, px, py, angle, leafLength * 0.9 * size, 0, 0, WIND_INNER,
                        at[4] > 0);
            }
        }
    }

    /**
     * A coarse field around the whole tree, its foliage and its wood (without the roots), its blobs {@code reach}
     * wide: leaves in the wind stay where it is at least {@link #WIND_NEAR}, about the tree, not out in the free
     * space beside it.
     */
    private static Field tree(List<double[]> centres, List<Bough> boughs, double longest, double reach) {
        List<double[]> all = new ArrayList<>(centres);
        for (Bough b : boughs) {
            for (double[] s : along(b.limb(), 2 * longest, 0.5)) {
                all.add(new double[] {s[0], s[1], 0, 0, 0, 1, 1});
            }
        }
        return new Field(all, reach, longest, false);
    }

    /** {@code true} if a box hides the point and everything within {@code margin} of it. */
    private static boolean hidden(List<BranchNode> boxes, double x, double y, double margin) {
        for (BranchNode b : boxes) {
            if (b.contains(x, y) && b.contains(x - margin, y) && b.contains(x + margin, y)
                    && b.contains(x, y - margin) && b.contains(x, y + margin)) {
                return true;
            }
        }
        return false;
    }

    /** {@code true} if the point lies in one of the shapes. */
    static boolean inside(List<Shape> clear, double x, double y) {
        for (Shape s : clear) {
            if (s.contains(x, y)) {
                return true;
            }
        }
        return false;
    }

    /** The areas no leaf's middle may lie in: seals and lines, grown by {@code keepOff}. */
    static List<Shape> clear(List<Couple> couples, double keepOff) {
        List<Shape> clear = new ArrayList<>();
        BasicStroke band = new BasicStroke((float) (2 * keepOff));
        for (Couple c : couples) {
            if (c.hasSeal()) {
                clear.add(c.sealShape(keepOff));
            }
            if (c.bracket() != null) {
                clear.add(band.createStrokedShape(c.bracket()));
            } else if (c.line() != null) {
                clear.add(band.createStrokedShape(c.line()));
            } else if (!c.glued()) {
                clear.add(band.createStrokedShape(new Line2D.Double(c.first().x(), c.y(), c.second().x(), c.y())));
            }
        }
        return clear;
    }

    /**
     * Points filling the zones, no two closer than {@code spacing} (Bridson's Poisson-disk sampling), starting
     * from the centres. Points in a clear area are left out.
     */
    private static List<double[]> sample(Field field, double spacing, List<Shape> clear) {
        double cell = spacing / Math.sqrt(2);
        double minX = field.minX;
        double minY = field.minY;
        int cols = (int) Math.ceil((field.maxX - minX) / cell) + 1;
        int rows = (int) Math.ceil((field.maxY - minY) / cell) + 1;
        Grid grid = new Grid(cols, rows);
        List<double[]> points = new ArrayList<>();
        List<double[]> active = new ArrayList<>();
        Random random = new Random(0x7F01A6EL);
        // the seeds: the centres, so that every crown and cluster is reached
        for (double[] c : field.centres) {
            tryPoint(c[0], c[1], field, grid, cell, spacing, clear, points, active);
        }
        while (!active.isEmpty()) {
            int i = random.nextInt(active.size());
            double[] p = active.get(i);
            boolean placed = false;
            for (int t = 0; t < TRIES; t++) {
                double a = random.nextDouble() * 2 * Math.PI;
                double d = spacing * (1 + random.nextDouble());
                if (tryPoint(p[0] + Math.cos(a) * d, p[1] + Math.sin(a) * d, field, grid, cell, spacing, clear,
                        points, active)) {
                    placed = true;
                }
            }
            if (!placed) {
                active.set(i, active.get(active.size() - 1));
                active.remove(active.size() - 1);
            }
        }
        return points;
    }

    /** Adds the point if it lies in a zone (or just beyond, then not to grow from) and has room. */
    private static boolean tryPoint(double x, double y, Field field, Grid grid, double cell, double spacing,
                                    List<Shape> clear, List<double[]> points,
                                    List<double[]> active) {
        int cx = (int) Math.floor((x - field.minX) / cell);
        int cy = (int) Math.floor((y - field.minY) / cell);
        if (cx < 0 || cy < 0 || cx >= grid.cols || cy >= grid.rows) {
            return false;
        }
        double value = field.value(x, y);
        double threshold = field.threshold(x, y);
        if (value < BEYOND * threshold) {
            return false;
        }
        for (int j = Math.max(0, cy - 2); j <= Math.min(grid.rows - 1, cy + 2); j++) {
            for (int i = Math.max(0, cx - 2); i <= Math.min(grid.cols - 1, cx + 2); i++) {
                int k = grid.get(i, j);
                if (k >= 0) {
                    double[] q = points.get(k);
                    if ((q[0] - x) * (q[0] - x) + (q[1] - y) * (q[1] - y) < spacing * spacing) {
                        return false;
                    }
                }
            }
        }
        if (inside(clear, x, y)) {
            return false;
        }
        double[] p = {x, y};
        grid.set(cx, cy, points.size());
        points.add(p);
        if (value >= threshold) {
            active.add(p);                       // beyond the rim: a single leaf, nothing grows from it
        }
        return true;
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** The cells of the sampling: the index of the point in each (or -1). */
    private static final class Grid {
        final int cols;
        final int rows;
        private final int[] cells;

        Grid(int cols, int rows) {
            this.cols = cols;
            this.rows = rows;
            this.cells = new int[cols * rows];
            java.util.Arrays.fill(cells, -1);
        }

        int get(int i, int j) {
            return cells[j * cols + i];
        }

        void set(int i, int j, int k) {
            cells[j * cols + i] = k;
        }
    }

    /**
     * The field of the blobs: a smooth bump {@code (1 - d²/r²)²} around each centre, added up, and its threshold
     * roughened by noise.
     */
    private static final class Field {
        /** x, y, direction of the leaf, behind, inner, size, blob. */
        final List<double[]> centres;
        /** The widest blob's radius (the size of the buckets). */
        final double radius;
        /** The usual blob's radius; {@code scaled}: each centre's blob is its share of it. */
        private final double base;
        private final boolean scaled;
        final double minX;
        final double minY;
        final double maxX;
        final double maxY;
        private final double wave;
        private final double waveFine;
        private final int cols;
        private final int rows;
        private final int[][] buckets;

        Field(List<double[]> centres, double base, double longest, boolean scaled) {
            this.centres = centres;
            this.base = base;
            this.scaled = scaled;
            double widest = 1;
            for (double[] c : centres) {
                widest = Math.max(widest, scaled ? c[6] : 1);
            }
            double radius = base * widest;
            this.radius = radius;
            this.wave = longest * WAVE;
            this.waveFine = longest * WAVE_FINE;
            double x0 = Double.MAX_VALUE;
            double y0 = Double.MAX_VALUE;
            double x1 = -Double.MAX_VALUE;
            double y1 = -Double.MAX_VALUE;
            for (double[] c : centres) {
                x0 = Math.min(x0, c[0]);
                y0 = Math.min(y0, c[1]);
                x1 = Math.max(x1, c[0]);
                y1 = Math.max(y1, c[1]);
            }
            minX = x0 - radius;
            minY = y0 - radius;
            maxX = x1 + radius;
            maxY = y1 + radius;
            cols = (int) Math.ceil((maxX - minX) / radius) + 1;
            rows = (int) Math.ceil((maxY - minY) / radius) + 1;
            int[] counts = new int[cols * rows];
            for (double[] c : centres) {
                counts[bucket(c[0], c[1])]++;
            }
            buckets = new int[cols * rows][];
            for (int b = 0; b < counts.length; b++) {
                buckets[b] = new int[counts[b]];
                counts[b] = 0;
            }
            for (int k = 0; k < centres.size(); k++) {
                double[] c = centres.get(k);
                int b = bucket(c[0], c[1]);
                buckets[b][counts[b]++] = k;
            }
        }

        private int bucket(double x, double y) {
            int i = Math.max(0, Math.min(cols - 1, (int) ((x - minX) / radius)));
            int j = Math.max(0, Math.min(rows - 1, (int) ((y - minY) / radius)));
            return j * cols + i;
        }

        double value(double x, double y) {
            double[] at = new double[7];
            at(x, y, at);
            return at[0];
        }

        /**
         * The field at a point: {@code at[0]} its value, {@code at[1..2]} its gradient; of the centre whose blob
         * adds the most, {@code at[3]} its leaf's direction, {@code at[4]} 1 if it is painted behind the wood (else
         * 0), {@code at[5]} how far inside the tree it lies and {@code at[6]} the size of its leaves (1 where no
         * centre reaches).
         */
        void at(double x, double y, double[] at) {
            at[0] = 0;
            at[1] = 0;
            at[2] = 0;
            at[3] = 0;
            at[4] = 0;
            at[5] = 0;
            at[6] = 1;
            double most = 0;
            int ci = (int) Math.floor((x - minX) / radius);
            int cj = (int) Math.floor((y - minY) / radius);
            for (int j = Math.max(0, cj - 1); j <= Math.min(rows - 1, cj + 1); j++) {
                for (int i = Math.max(0, ci - 1); i <= Math.min(cols - 1, ci + 1); i++) {
                    for (int k : buckets[j * cols + i]) {
                        double[] c = centres.get(k);
                        double r = scaled ? base * c[6] : base;
                        double r2 = r * r;
                        double dx = x - c[0];
                        double dy = y - c[1];
                        double d2 = dx * dx + dy * dy;
                        if (d2 >= r2) {
                            continue;
                        }
                        double s = 1 - d2 / r2;
                        double bump = s * s;
                        at[0] += bump;
                        // d/dx (1 - d²/r²)² = -4 s dx / r²
                        at[1] += -4 * s * dx / r2;
                        at[2] += -4 * s * dy / r2;
                        if (bump > most) {
                            most = bump;
                            at[3] = c[2];
                            at[4] = c[3];
                            at[5] = c[4];
                            at[6] = c[5];
                        }
                    }
                }
            }
        }

        /** The threshold at a point, roughened by the noise. */
        double threshold(double x, double y) {
            double n = ROUGH * noise(x / wave, y / wave, 17) + ROUGH_FINE * noise(x / waveFine, y / waveFine, 71);
            return THRESHOLD * (1 + n);
        }

        /** Smooth value noise between -1 and 1. */
        private static double noise(double x, double y, int salt) {
            int x0 = (int) Math.floor(x);
            int y0 = (int) Math.floor(y);
            double fx = x - x0;
            double fy = y - y0;
            double sx = fx * fx * (3 - 2 * fx);
            double sy = fy * fy * (3 - 2 * fy);
            double a = lattice(x0, y0, salt);
            double b = lattice(x0 + 1, y0, salt);
            double c = lattice(x0, y0 + 1, salt);
            double d = lattice(x0 + 1, y0 + 1, salt);
            return (a + (b - a) * sx) + ((c + (d - c) * sx) - (a + (b - a) * sx)) * sy;
        }

        private static double lattice(int x, int y, int salt) {
            long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
            h ^= h >>> 31;
            h *= 0xBF58476D1CE4E5B9L;
            h ^= h >>> 29;
            return (h >>> 11) * 0x1.0p-53 * 2 - 1;
        }
    }
}
