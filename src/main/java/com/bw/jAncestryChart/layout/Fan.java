package com.bw.jAncestryChart.layout;

import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bends a chart laid out in rows into a fan ({@link ChartShape#FAN}): the root person's row stays as it is, at
 * the foot of the fan, and every further generation becomes a half-ring around a centre just beyond the root's
 * row. The outer generations, which hold the most people, get the longest rings.
 *
 * <p><b>Angles.</b> A box's place along its row becomes an angle, the same for every ring ({@code k·x}), so
 * people stand right above the place they stood above in the rows, and the wood between them keeps its course.
 * The angles are counted from where the wood leaves the root's row: the root, or in a descendant chart the seal
 * of the root's couple. Partners stand beside their person as close as in the row (their distance along the
 * ring kept), not as far as their distance in the row would be as an angle.
 * The widest generation reaches a half circle (90&deg; to either side); a chart that is not wide is bent less, so
 * that its outer ring keeps the room its row had.
 *
 * <p><b>Radii.</b> Every ring lies just far enough out for its boxes: beyond the ring before it (with the usual
 * gap between rows), and wide enough that neighbouring boxes, turned to face outwards, keep their usual
 * distance at their inner edges, where turned boxes come closest. Boxes near the ends of a ring keep clear of
 * the root's row.
 *
 * <p><b>Bending.</b> Every point of the rows is mapped: within a row (and its boxes) the way outwards keeps its
 * length, so the wood inside a box stays inside it; between two rows the way outwards stretches smoothly
 * (a cubic with the rows' own slope at both ends), so the wood bends without a kink. The wood is bent along its
 * spine and keeps its width; leaves are only moved and turned.
 */
final class Fan {

    /** The outermost boxes stand at most this far from upright (radians): the fan is a half circle. */
    static final double HALF_SPAN = Math.PI / 2;
    /** Longest step along a bent spine or line (pixels): bent wood is sampled at least this finely. */
    private static final double STEP = 10;
    /**
     * The furthest a box is pushed from its wanted angle (radians) by its neighbours: a ring that would push one
     * further moves out, where it is longer.
     */
    static final double MAX_SHIFT = Math.toRadians(15);
    /**
     * A box the tree ends at (nobody beyond it) may stand at most this far (radians) from the person it grows
     * out of before its ring moves out: only that person's wood leads to it.
     */
    static final double MAX_END_SHIFT = Math.toRadians(45);
    /**
     * In an ancestor chart the first ring holds the root's parents: they move apart alike and may stand anywhere in
     * the half circle (the root's own wood leads to them), so the ring lies as close to the root as their boxes
     * allow. Else a parent carrying all the known ancestors would keep the middle, and the other parent, pushed
     * aside, would push the ring far out.
     */
    static final double PARENTS_SHIFT = HALF_SPAN;
    /** How much a box the tree ends at counts against the boxes that carry the tree further, where they meet. */
    private static final double END_WEIGHT = 1e-3;
    /** A crowded ring moves out to at most this many times its least radius (or the outermost ring's). */
    static final double MAX_GROWTH = 1.5;
    /** How far beyond the root's row the wood leaving it may reach sideways. */
    private static final double FOOT_MARGIN = 40;
    /**
     * The way from the root's row to the first ring is stretched in the rows at most this many times (see
     * {@link #restack}).
     */
    static final double MAX_FOOT_STRETCH = 8;
    /** Light near the centre comes from above at least this much (pixels), not from the side. */
    private static final double LIGHT_LIFT = 40;

    /** The least gap between two neighbouring boxes of a row, given the gap they have in the rows. */
    interface MinGap {
        double between(BranchNode left, BranchNode right, double flatGap);
    }

    /** -1: the rows grow upwards (ancestors), 1: downwards (descendants, before they are turned upright). */
    private final double outward;
    private final int count;
    /** Per row: its centre, and how far its band reaches inwards and outwards, along the way outwards. */
    private final double[] u;
    private final double[] lo;
    private final double[] hi;
    /** Per ring: its radius (row 0: unused). */
    private final double[] radius;
    /** The angle of every box beyond the root's row. */
    private final Map<BranchNode, Double> angles = new IdentityHashMap<>();
    /** The gap between every box of a ring and its right neighbour, at their inner edges. */
    private final Map<BranchNode, Double> gapRight = new IdentityHashMap<>();
    private final double rootX;
    private final double k;
    private final double centerX;
    private final double centerY;
    /** How far the root's row reaches to either side of the root. */
    private final double footHalf;

    /**
     * @param rows    the boxes row by row, the root first
     * @param rowY    the centre of every row
     * @param above   how far every row reaches upwards from its centre (including brackets)
     * @param below   how far every row reaches downwards
     * @param upwards the rows grow upwards (ancestors)
     * @param rowGap  the gap between two rows
     * @param boxGap  the gap kept between a ring's boxes and the root's row
     * @param footX   where in the root's row the fan grows from: the root, or in a descendant chart the seal of
     *                the root and the partner whose children come first (where their trunk leaves)
     */
    Fan(List<List<BranchNode>> rows, double[] rowY, double[] above, double[] below, boolean upwards, double rowGap,
        double boxGap, MinGap minGap, double footX) {
        outward = upwards ? -1 : 1;
        count = rows.size();
        u = new double[count];
        lo = new double[count];
        hi = new double[count];
        double[] inner = new double[count];
        for (int g = 0; g < count; g++) {
            u[g] = outward * rowY[g];
            double in = upwards ? below[g] : above[g];
            double out = upwards ? above[g] : below[g];
            lo[g] = u[g] - in;
            hi[g] = u[g] + out;
            inner[g] = in;
            for (BranchNode n : rows.get(g)) {
                inner[g] = Math.max(inner[g], n.height / 2 + n.underhang);
            }
        }
        rootX = footX;
        // the centre lies just beyond the root's row (its brackets included); the root's row keeps its place
        centerX = rootX;
        centerY = -(hi[0] - u[0]);
        double half = 0;
        for (BranchNode n : rows.get(0)) {
            half = Math.max(half, Math.abs(n.x - rootX) + n.width / 2);
        }
        footHalf = half;

        // the radii if only the rows' heights counted: how far out the outermost ring lies at least
        double edge = 0;
        double outermost = 0;
        for (int g = 1; g < count; g++) {
            double r = edge + rowGap + inner[g];
            edge = r + outerReach(rows.get(g), r, hi[g] - u[g]);
            outermost = r;
        }
        double widest = 0;
        for (int g = 1; g < count; g++) {
            for (BranchNode n : rows.get(g)) {
                widest = Math.max(widest, Math.abs(n.x - rootX));
            }
        }
        // a wide chart fills the half circle; a narrow one is bent less, keeping its outer ring's room
        k = outermost <= 0 ? 0 : widest > HALF_SPAN * outermost ? HALF_SPAN / widest : 1 / outermost;

        radius = new double[count];
        List<Rectangle2D> foot = new ArrayList<>();
        for (BranchNode n : rows.get(0)) {
            Rectangle2D b = n.collisionBounds();
            // the root's row as it will stand (a descendant chart is turned upright: the portraits stay on top)
            double y = -outward * n.y;
            foot.add(new Rectangle2D.Double(b.getX() - boxGap, y - n.height / 2 - n.overhang - boxGap,
                    b.getWidth() + 2 * boxGap, n.height + n.overhang + n.underhang + 2 * boxGap));
        }
        Map<BranchNode, double[]> extents = new IdentityHashMap<>();
        edge = 0;
        for (int g = 1; g < count; g++) {
            List<BranchNode> row = new ArrayList<>(rows.get(g));
            row.sort(Comparator.comparingDouble(n -> n.x));
            int n = row.size();
            double[] gaps = new double[Math.max(0, n - 1)];
            double[] ins = new double[Math.max(0, n - 1)];
            for (int i = 0; i + 1 < n; i++) {
                BranchNode a = row.get(i);
                BranchNode b = row.get(i + 1);
                double flatGap = (b.x - b.width / 2) - (a.x + a.width / 2);
                gaps[i] = Math.max(0, minGap.between(a, b, flatGap));
                ins[i] = Math.max(a.height / 2 + a.underhang, b.height / 2 + b.underhang);
            }
            // a person stands in the middle of the people beyond them (their ancestors or descendants), as in a
            // classic fan chart; a person with partners: the person and the partners together, side by side as
            // in the row (their distances along the ring kept, so partners stand as close as in the row)
            double[] middles = new double[n];
            double[] beside = new double[n];
            // where boxes meet, those carrying the tree further keep their place and the ends of the tree give
            // way: they need only stay near the person they grow out of
            double[] weights = new double[n];
            double[] from = new double[n];
            boolean carries = false;
            for (int i = 0; i < n; i++) {
                BranchNode b = row.get(i);
                BranchNode person = b.isPartner() && b.inner() != null ? b.inner() : b;
                middles[i] = k * (middle(person, extents) - rootX);
                beside[i] = person.partners.isEmpty() ? 0 : b.x - withPartners(person);
                boolean end = person.outer.isEmpty();
                weights[i] = end ? END_WEIGHT : 1;
                carries |= !end;
                BranchNode in = person.inner();
                from[i] = in == null ? 0 : angles.getOrDefault(in, k * (in.x - rootX));
            }
            boolean parents = g == 1 && outward < 0;
            if (!carries || parents) {
                // a ring the tree ends on, or the root's parents: all of them alike, each to stay near their place
                Arrays.fill(weights, 1);
            }
            double shift = parents ? PARENTS_SHIFT : MAX_SHIFT;
            double r = edge + rowGap + inner[g];
            double[] ring = null;
            double[] wanted = new double[n];
            double limit = Math.max(r, outermost) * MAX_GROWTH;
            for (int tries = 0; tries < 4000; tries++) {
                for (int i = 0; i < n; i++) {
                    wanted[i] = middles[i] + beside[i] / r;
                }
                ring = spread(row, wanted, weights, gaps, ins, r);
                // the ends of a ring keep clear of the root's row; a crowded ring moves out until nobody is pushed
                // far from their place (or it has grown far enough)
                if (ring != null && !hitsFoot(row, ring, r, foot)
                        && (!pushedFar(ring, wanted, carries ? weights : null, from, shift) || r >= limit)) {
                    break;
                }
                r += ring == null ? Math.max(8, 0.04 * r) : Math.max(8, 0.02 * r);
            }
            if (ring == null) {
                ring = wanted;
            }
            radius[g] = r;
            for (int i = 0; i < n; i++) {
                angles.put(row.get(i), ring[i]);
                if (i + 1 < n) {
                    // how much more than the least angle they are apart, as a gap at their inner edges
                    double extra = ring[i + 1] - ring[i] - least(row, gaps, ins, r, i);
                    gapRight.put(row.get(i), gaps[i] + Math.max(0, extra) * (r - ins[i]));
                }
            }
            edge = r + outerReach(rows.get(g), r, hi[g] - u[g]);
        }
    }

    /**
     * The angles of the boxes of a ring at radius {@code r} (sorted along the row): as close as possible to
     * the {@code wanted} ones, but far enough apart that neighbouring boxes, turned to face
     * outwards, keep their gap at their inner edges, where they come closest; all within the half circle.
     * {@code null} if they do not fit.
     */
    private double[] spread(List<BranchNode> row, double[] wanted, double[] weights, double[] gaps, double[] ins,
                            double r) {
        int n = row.size();
        double[] least = new double[n];          // the least angle from the first box to each box
        for (int i = 1; i < n; i++) {
            double inside = r - ins[i - 1];
            if (inside <= 1) {
                return null;
            }
            least[i] = least[i - 1] + least(row, gaps, ins, r, i - 1);
        }
        if (least[n - 1] > 2 * HALF_SPAN) {
            return null;
        }
        double[] angles = closest(wanted, least, weights);
        // within the half circle
        double shift = Math.max(0, -HALF_SPAN - angles[0]) - Math.max(0, angles[n - 1] - HALF_SPAN);
        for (int j = 0; j < n; j++) {
            angles[j] += shift;
        }
        return angles;
    }

    /**
     * The angles closest to the {@code wanted} ones (weighted, least squares) that keep at least the distances
     * {@code least[i] - least[i - 1]} between neighbours: isotonic regression (pool adjacent violators) of the
     * wanted angles minus the least distances. Where boxes meet, the heavier ones move less.
     */
    static double[] closest(double[] wanted, double[] least, double[] weights) {
        int n = wanted.length;
        double[] value = new double[n];
        double[] weight = new double[n];
        int[] size = new int[n];
        int blocks = 0;
        for (int i = 0; i < n; i++) {
            value[blocks] = wanted[i] - least[i];
            weight[blocks] = weights[i];
            size[blocks] = 1;
            blocks++;
            while (blocks > 1 && value[blocks - 2] > value[blocks - 1]) {
                double w = weight[blocks - 2] + weight[blocks - 1];
                value[blocks - 2] = (value[blocks - 2] * weight[blocks - 2] + value[blocks - 1] * weight[blocks - 1])
                        / w;
                weight[blocks - 2] = w;
                size[blocks - 2] += size[blocks - 1];
                blocks--;
            }
        }
        double[] angles = new double[n];
        int i = 0;
        for (int b = 0; b < blocks; b++) {
            for (int j = 0; j < size[b]; j++, i++) {
                angles[i] = value[b] + least[i];
            }
        }
        return angles;
    }

    /**
     * {@code true} if a box was pushed too far from its place: a box carrying the tree further more than
     * {@code shift} ({@link #MAX_SHIFT}, or {@link #PARENTS_SHIFT}) from its wanted angle, a box the tree ends at
     * (a small weight) also more than {@link #MAX_END_SHIFT} from the person it grows out of ({@code from}).
     * Without weights every box counts like one carrying the tree.
     */
    private static boolean pushedFar(double[] ring, double[] wanted, double[] weights, double[] from,
                                     double shift) {
        for (int i = 0; i < ring.length; i++) {
            if (Math.abs(ring[i] - wanted[i]) <= shift) {
                continue;
            }
            if (weights == null || weights[i] >= 1 || Math.abs(ring[i] - from[i]) > MAX_END_SHIFT) {
                return true;
            }
        }
        return false;
    }

    /** The least angle between box {@code i} and box {@code i + 1} of a ring at radius {@code r}. */
    private static double least(List<BranchNode> row, double[] gaps, double[] ins, double r, int i) {
        double inside = r - ins[i];
        return halfAngle(row.get(i), r, inside) + halfAngle(row.get(i + 1), r, inside) + gaps[i] / inside;
    }

    /**
     * Half the angle a box on a ring at radius {@code r} takes: a bent box keeps its width along the ring, a
     * straight one (turned to face outwards) is widest, as an angle, at its inner edge ({@code inside}).
     */
    private static double halfAngle(BranchNode n, double r, double inside) {
        return bent(n) ? n.width / 2 / r : Math.atan(n.width / 2 / inside);
    }

    /** The wide boxes on the rings are bent along them; the narrow ones (and the root's row) stay straight. */
    static boolean bent(BranchNode n) {
        return n.generation() > 0 && !n.isNarrow();
    }

    /**
     * Moves every box beyond the root's row to the place along its row that becomes its angle in the fan
     * ({@code angle / k}): the wood is then grown between the boxes where they will stand, and bending it keeps
     * its course.
     */
    void moveBoxes() {
        for (Map.Entry<BranchNode, Double> e : angles.entrySet()) {
            e.getKey().x = rootX + e.getValue() / k;
        }
    }

    /**
     * Moves the rows apart as far as the rings will be (row {@code g} to {@code rowY[g]}, its boxes with it): the
     * wood is then grown with the proportions it will have, and bending only turns it.
     *
     * <p>Only the way from the root's row to the first ring is made longer in the rows: along the rows the first
     * ring is as long as the outermost ({@code angle / k}), but it lies close to the centre, much shorter. The wood
     * would spread out flat between the root and their first ring and be squeezed into a knot on bending; made as
     * much longer as the ring is shorter, it rises steeply, and bending squeezes it into its true proportions.
     */
    void restack(List<List<BranchNode>> rows, double[] rowY) {
        double first = radius[1] - (u[1] - lo[1]);
        double stretch = Math.max(1, Math.min(MAX_FOOT_STRETCH, 1 / (k * first)));
        for (int g = 1; g < count; g++) {
            double moved = hi[0] + radius[g] + (stretch - 1) * first - u[g];
            u[g] += moved;
            lo[g] += moved;
            hi[g] += moved;
            rowY[g] = outward * u[g];
            for (BranchNode n : rows.get(g)) {
                n.y = rowY[g];
            }
        }
    }

    /**
     * The gap between a box of a ring and its right neighbour, at their inner edges (where turned boxes come
     * closest); infinite if {@code right} is not its neighbour.
     */
    double gap(BranchNode left, BranchNode right) {
        Double gap = gapRight.get(left);
        return gap == null || angles.get(right) == null || angles.get(right) < angles.get(left)
                ? Double.POSITIVE_INFINITY : gap;
    }

    /** The middle of a person's box and their partners' boxes in the row. */
    private static double withPartners(BranchNode n) {
        double left = n.x - n.width / 2;
        double right = n.x + n.width / 2;
        for (BranchNode p : n.partners) {
            left = Math.min(left, p.x - p.width / 2);
            right = Math.max(right, p.x + p.width / 2);
        }
        return (left + right) / 2;
    }

    /** The middle of the part of the rows taken by a person, their partners and everybody beyond them. */
    private static double middle(BranchNode n, Map<BranchNode, double[]> extents) {
        double[] e = extent(n, extents);
        return (e[0] + e[1]) / 2;
    }

    private static double[] extent(BranchNode n, Map<BranchNode, double[]> extents) {
        double[] known = extents.get(n);
        if (known != null) {
            return known;
        }
        double[] e = {n.x - n.width / 2, n.x + n.width / 2};
        for (BranchNode p : n.partners) {
            e[0] = Math.min(e[0], p.x - p.width / 2);
            e[1] = Math.max(e[1], p.x + p.width / 2);
        }
        for (BranchNode c : n.outer) {
            double[] o = extent(c, extents);
            e[0] = Math.min(e[0], o[0]);
            e[1] = Math.max(e[1], o[1]);
        }
        extents.put(n, e);
        return e;
    }

    /** How far beyond a ring at radius {@code r} its boxes (turned to face outwards) and brackets reach. */
    private static double outerReach(List<BranchNode> row, double r, double band) {
        double reach = band;
        for (BranchNode n : row) {
            double out = n.height / 2 + n.overhang;
            reach = Math.max(reach, Math.hypot(r + out, n.width / 2) - r);
        }
        return reach;
    }

    /** {@code true} if a box of the ring at radius {@code r} would touch a box of the root's row. */
    private boolean hitsFoot(List<BranchNode> row, double[] angles, double r, List<Rectangle2D> foot) {
        for (int i = 0; i < row.size(); i++) {
            BranchNode n = row.get(i);
            double angle = angles[i];
            double x = centerX + r * Math.sin(angle);
            double y = centerY - r * Math.cos(angle);
            if (y - n.width - n.height < centerY - 1e-9 && Math.abs(angle) < HALF_SPAN / 2) {
                continue;                              // well above the root's row
            }
            Rectangle2D upright = new Rectangle2D.Double(x - n.width / 2, y - n.height / 2 - n.overhang, n.width,
                    n.height + n.overhang + n.underhang);
            Area box = new Area(AffineTransform.getRotateInstance(angle, x, y).createTransformedShape(upright));
            for (Rectangle2D f : foot) {
                if (box.intersects(f)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** {@code true} if there is anything to bend (more than the root's row). */
    boolean bends() {
        return count > 1 && k > 0;
    }

    /** The direction of the light at a point (radians, screen coordinates): outwards from the centre. */
    double light(double x, double y) {
        return Math.atan2(Math.min(y - centerY, -LIGHT_LIFT), x - centerX);
    }

    // ------------------------------------------------------------------ the mapping

    /** Where the point {@code (x, y)} of the rows lies in the fan. */
    double[] map(double x, double y) {
        double w = outward * y;
        if (w <= hi[0]) {
            return new double[] {x, -w};                     // the root's row (turned upright)
        }
        if (w < lo[1]) {
            // from the root's row (straight) to the first ring (bent): a cubic between the two, leaving the row
            // upwards and reaching the ring outwards
            double angle = k * (x - rootX);
            double sin = Math.sin(angle);
            double cos = Math.cos(angle);
            // (the way is longer in the rows than in the fan, see restack)
            double s = (w - hi[0]) / (lo[1] - hi[0]);
            double first = radius[1] - (u[1] - lo[1]);
            double length = first;
            double h00 = 2 * s * s * s - 3 * s * s + 1;
            double h01 = -2 * s * s * s + 3 * s * s;
            double h10 = s * s * s - 2 * s * s + s;
            double h11 = s * s * s - s * s;
            // the wood leaves the root's row where it is in the row, but soon the way along the rows counts as
            // little as on the first ring (where it becomes an angle): else wood spreading out in the rows would
            // first run far out along the foot of the fan and then back to the ring. Far places are not taken as
            // they are either, they would lead the wood far out along the foot.
            double ring = Math.min(1, k * first);
            double t = 1 - s;
            double ax = rootX + withinFoot((x - rootX) * (ring + (1 - ring) * t * t * t));
            return new double[] {h00 * ax + h01 * (centerX + first * sin) + h11 * length * sin,
                    h00 * centerY + h01 * (centerY - first * cos) - h10 * length - h11 * length * cos};
        }
        double r = 0;
        double angle = 0;
        for (int g = 1; g < count; g++) {
            if (w <= hi[g] || g == count - 1) {
                if (w >= lo[g] || g == 1) {
                    r = radius[g] + (w - u[g]);              // within a row the way outwards keeps its length
                    angle = k * (x - rootX);
                } else {
                    // between ring g-1 and ring g: a cubic with slope 1 at both ends
                    double a = radius[g - 1] + (hi[g - 1] - u[g - 1]);
                    double b = radius[g] - (u[g] - lo[g]);
                    double length = lo[g] - hi[g - 1];
                    double s = (w - hi[g - 1]) / length;
                    double h00 = 2 * s * s * s - 3 * s * s + 1;
                    double h01 = -2 * s * s * s + 3 * s * s;
                    double h10 = s * s * s - 2 * s * s + s;
                    double h11 = s * s * s - s * s;
                    r = h00 * a + h01 * b + (h10 + h11) * length;
                    angle = k * (x - rootX);
                }
                break;
            }
        }
        return new double[] {centerX + r * Math.sin(angle), centerY - r * Math.cos(angle)};
    }

    /**
     * A distance from the root along its row: as it is within the root's row, and growing ever more slowly
     * beyond it (smoothly), so that it stays close to the row.
     */
    private double withinFoot(double d) {
        double a = Math.abs(d);
        if (a <= footHalf) {
            return d;
        }
        return Math.signum(d) * (footHalf + FOOT_MARGIN * Math.tanh((a - footHalf) / FOOT_MARGIN));
    }

    /**
     * How the neighbourhood of the point {@code (x, y)} of the rows is moved into the fan: moved and turned
     * (mirrored for a descendant chart, whose rows grow downwards), without stretching.
     */
    AffineTransform frame(double x, double y) {
        double d = 0.5;
        double[] p = map(x, y);
        double[] x1 = map(x + d, y);
        double[] x0 = map(x - d, y);
        double[] y1 = map(x, y + d);
        double[] y0 = map(x, y - d);
        double ex = x1[0] - x0[0];
        double ey = x1[1] - x0[1];
        double length = Math.hypot(ex, ey);
        if (length < 1e-12) {
            ex = 1;
            ey = 0;
        } else {
            ex /= length;
            ey /= length;
        }
        // the second axis upright on the first, on the side the mapping puts it (a mirror for descendants)
        double cross = ex * (y1[1] - y0[1]) - ey * (y1[0] - y0[0]);
        double side = cross >= 0 ? 1 : -1;
        double fx = -ey * side;
        double fy = ex * side;
        AffineTransform t = new AffineTransform(ex, ey, fx, fy, p[0], p[1]);
        t.translate(-x, -y);
        return t;
    }

    /** The angle of the fan's rings at the point {@code (x, y)} of the rows: how far a box there is turned. */
    double angleAt(double x, double y) {
        AffineTransform t = frame(x, y);
        return Math.atan2(t.getShearY(), t.getScaleX());
    }

    /** A limb bent into the fan: its spine is mapped (more finely where it stretches); it keeps its width. */
    Limb map(Limb limb) {
        List<double[]> points = new ArrayList<>();
        double[] last = null;
        for (int i = 0; i < limb.size(); i++) {
            double[] q = map(limb.x(i), limb.y(i));
            if (last != null) {
                int parts = (int) Math.ceil(Math.hypot(q[0] - last[0], q[1] - last[1]) / STEP);
                for (int j = 1; j < parts; j++) {
                    double t = (double) j / parts;
                    double x = limb.x(i - 1) + t * (limb.x(i) - limb.x(i - 1));
                    double y = limb.y(i - 1) + t * (limb.y(i) - limb.y(i - 1));
                    double[] m = map(x, y);
                    points.add(new double[] {m[0], m[1],
                            limb.halfWidth(i - 1) + t * (limb.halfWidth(i) - limb.halfWidth(i - 1))});
                }
            }
            points.add(new double[] {q[0], q[1], limb.halfWidth(i)});
            last = q;
        }
        double[] x = new double[points.size()];
        double[] y = new double[points.size()];
        double[] half = new double[points.size()];
        for (int i = 0; i < points.size(); i++) {
            x[i] = points.get(i)[0];
            y[i] = points.get(i)[1];
            half[i] = points.get(i)[2];
        }
        return new Limb(x, y, half, limb.seed(), limb.inFront(), limb.behind());
    }

    /** A path bent into the fan, sampled finely enough to follow the rings. */
    Path2D map(Path2D path) {
        Path2D.Double out = new Path2D.Double(path.getWindingRule());
        double[] c = new double[6];
        double lastX = 0;
        double lastY = 0;
        for (PathIterator it = path.getPathIterator(null, 0.5); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            switch (type) {
                case PathIterator.SEG_MOVETO -> {
                    double[] p = map(c[0], c[1]);
                    out.moveTo(p[0], p[1]);
                    lastX = c[0];
                    lastY = c[1];
                }
                case PathIterator.SEG_LINETO -> {
                    double[] a = map(lastX, lastY);
                    double[] b = map(c[0], c[1]);
                    int parts = Math.max(1, (int) Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) / STEP));
                    for (int j = 1; j <= parts; j++) {
                        double t = (double) j / parts;
                        double[] p = map(lastX + t * (c[0] - lastX), lastY + t * (c[1] - lastY));
                        out.lineTo(p[0], p[1]);
                    }
                    lastX = c[0];
                    lastY = c[1];
                }
                case PathIterator.SEG_CLOSE -> out.closePath();
                default -> throw new IllegalStateException();
            }
        }
        return out;
    }

    /** A straight line of the rows from {@code (x1, y)} to {@code (x2, y)}, bent into the fan. */
    Path2D mapLine(double x1, double x2, double y) {
        Path2D.Double line = new Path2D.Double();
        line.moveTo(x1, y);
        line.lineTo(x2, y);
        return map(line);
    }

    /** How far a box (still in the rows) will be turned in the fan. */
    double boxAngle(BranchNode n) {
        return n.generation() == 0 ? 0 : k * (n.x - rootX);
    }

    /** Moves the box into the fan and turns it to face outwards; a wide box is bent along its ring. */
    void place(BranchNode n) {
        double angle = n.generation() == 0 ? 0 : k * (n.x - rootX);
        double[] p = map(n.x, n.y);
        n.x = p[0];
        n.y = p[1];
        n.angle = angle;
        double r = Math.hypot(n.x - centerX, n.y - centerY);
        n.bend = bent(n) && r > n.height ? 1 / r : 0;
    }

    // ------------------------------------------------------------------ rings in the fan

    /** The angle of a point of the fan around its centre (radians, clockwise from straight up). */
    double angleOf(Point2D p) {
        return Math.atan2(p.getX() - centerX, centerY - p.getY());
    }

    /** The distance of a point of the fan from its centre. */
    double distanceOf(Point2D p) {
        return Math.hypot(p.getX() - centerX, p.getY() - centerY);
    }

    /**
     * The point a share {@code t} of the way from {@code a} to {@code b} around the centre of the fan: the
     * angle and the distance from the centre change evenly.
     */
    Point2D.Double between(Point2D a, Point2D b, double t) {
        double angle = angleOf(a) + t * (angleOf(b) - angleOf(a));
        double r = distanceOf(a) + t * (distanceOf(b) - distanceOf(a));
        return new Point2D.Double(centerX + r * Math.sin(angle), centerY - r * Math.cos(angle));
    }

    /** The line from {@code a} to {@code b} around the centre of the fan, following the rings. */
    Path2D arc(Point2D a, Point2D b) {
        Path2D.Double arc = new Path2D.Double();
        arc.moveTo(a.getX(), a.getY());
        double length = Math.abs(angleOf(b) - angleOf(a)) * Math.max(distanceOf(a), distanceOf(b));
        int parts = Math.max(1, (int) Math.ceil(length / STEP));
        for (int j = 1; j <= parts; j++) {
            Point2D.Double p = between(a, b, (double) j / parts);
            arc.lineTo(p.x, p.y);
        }
        return arc;
    }
}
