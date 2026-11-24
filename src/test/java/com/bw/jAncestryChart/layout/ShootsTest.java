package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.model.FamilyTree;
import org.junit.jupiter.api.Test;

import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShootsTest {

    /** The root's parents are divorced and stand far apart: long boughs with much room above them. */
    private static final FamilyTree TREE = TestData.families("F1 div: I2 + I3 > I1", "F2: I4 + I5 > I2",
            "F3: I6 + I7 > I3", "F4: I8 + I9 > I4", "F5: I10 + I11 > I5", "F6: I12 + I13 > I6",
            "F7: I14 + I15 > I7");

    /** A full pedigree of five generations: its outer boughs are thin enough for small shoots. */
    private static TreeLayout pedigree(double shoots) {
        FamilyTree tree = TestData.fullPedigree(5);
        BranchNode nodes = new TreeBuilder().build(tree.person("I1").orElseThrow(), TreeMode.ANCESTORS, 5);
        return new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                .withGrowth(new Growth(0.5, 0.4, 0.5, 0, shoots))).layout(nodes, TreeMode.ANCESTORS);
    }

    /**
     * The stems of the shoots and big branches grown in {@code layout} on top of {@code bare}: the limbs added that
     * do not grow from the end of another added limb.
     */
    private static List<Limb> stems(TreeLayout bare, TreeLayout layout) {
        List<Limb> added = added(bare, layout);
        return added.stream().filter(l -> added.stream().noneMatch(o -> o != l
                && Math.hypot(o.x(Crowns.end(o)) - l.x(0), o.y(Crowns.end(o)) - l.y(0)) < 1e-9)).toList();
    }

    /** The limbs grown in {@code layout} on top of {@code bare}. */
    private static List<Limb> added(TreeLayout bare, TreeLayout layout) {
        return layout.limbs().subList(bare.limbs().size(), layout.limbs().size());
    }

    /** The twigs growing from the end of {@code stem}. */
    private static List<Limb> crown(TreeLayout layout, Limb stem) {
        int fork = Crowns.end(stem);
        return layout.limbs().stream().filter(l -> l != stem
                && Math.hypot(l.x(0) - stem.x(fork), l.y(0) - stem.y(fork)) < 1e-9).toList();
    }
    private static TreeLayout layout(double shoots) {
        BranchNode nodes = new TreeBuilder().build(TREE.person("I1").orElseThrow(), TreeMode.ANCESTORS, 6);
        return new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                .withGrowth(new Growth(0.5, 0.4, 0.5, 0, shoots))).layout(nodes, TreeMode.ANCESTORS);
    }

    @Test
    void shootsGrowIntoFreeSpace() {
        assertFalse(layout(0.5).leaves().isEmpty(), "without crowns, all leaves come from shoots");
        assertTrue(layout(0).leaves().isEmpty(), "no shoots at 0");
    }

    @Test
    void moreShootsAtAHigherSetting() {
        assertTrue(layout(1).leaves().size() > layout(0.1).leaves().size());
    }

    /** A box without the rim at its border that leaves and twigs may cover. */
    static Rectangle2D inside(BranchNode n) {
        Rectangle2D b = n.bounds();
        double in = Shoots.BOX_INSET;
        return new Rectangle2D.Double(b.getX() + in, b.getY() + in, b.getWidth() - 2 * in, b.getHeight() - 2 * in);
    }

    @Test
    void shootsNeverTouchABoxOrASeal() {
        for (double amount : new double[] {0.5, 1}) {
            TreeLayout layout = layout(amount);
            for (Leaf leaf : layout.leaves()) {
                Rectangle2D b = leaf.shape().getBounds2D();
                assertTrue(layout.bounds().contains(b), "inside the chart");
                for (BranchNode n : layout.nodes()) {
                    // the rim at the border may be covered, the box itself not
                    Area overlap = new Area(leaf.shape());
                    overlap.intersect(new Area(inside(n)));
                    assertTrue(overlap.isEmpty(), "a leaf covers " + n);
                }
                for (Couple c : layout.couples()) {
                    assertFalse(c.hasSeal() && b.intersects(c.sealBounds()), "a leaf covers a seal");
                }
            }
        }
    }

    @Test
    void shootsComeCloserToTheBoxesThanTheirMarginUsedToAllow() {
        // leaves may now reach the border of a box (only its inside is protected): some lie within 6 px of one
        TreeLayout layout = layout(1);
        boolean close = layout.leaves().stream().anyMatch(leaf -> layout.nodes().stream().anyMatch(n -> {
            Rectangle2D b = n.bounds();
            Rectangle2D near = new Rectangle2D.Double(b.getX() - 6, b.getY() - 6, b.getWidth() + 12,
                    b.getHeight() + 12);
            return leaf.shape().intersects(near);
        }));
        assertTrue(close, "shoots fill the space up to the boxes");
    }

    @Test
    void shootsNeverCrossTheLineBetweenPartnersStandingApart() {
        TreeLayout layout = layout(1);
        Couple divorced = layout.couples().stream().filter(c -> c.family().isDivorced()).findFirst().orElseThrow();
        Rectangle2D line = new Rectangle2D.Double(divorced.first().x(), divorced.y() - 1,
                divorced.second().x() - divorced.first().x(), 2);
        for (Leaf leaf : layout.leaves()) {
            Area overlap = new Area(leaf.shape());
            overlap.intersect(new Area(line));
            assertTrue(overlap.isEmpty(), "a leaf lies on the line between the divorced parents");
        }
        for (Limb twig : layout.limbs()) {
            if (!twig.inFront() && twig.halfWidth(0) > 1.6 + 1e-9) {
                continue;                      // the boughs themselves run where they must
            }
            for (int i = 0; i < twig.size(); i++) {
                double r = twig.halfWidth(i);
                assertFalse(line.intersects(twig.x(i) - r, twig.y(i) - r, 2 * r, 2 * r),
                        "a twig crosses the line between the divorced parents");
            }
        }
    }

    /** Half the width of the thickest bough at the point, 0 if no bough is there. */
    private static double boughAt(TreeLayout bare, double x, double y) {
        double best = 0;
        for (Limb bough : bare.limbs()) {
            for (int k = 0; k < bough.size(); k++) {
                if (Math.hypot(bough.x(k) - x, bough.y(k) - y) <= bough.halfWidth(k) + 1) {
                    best = Math.max(best, bough.halfWidth(k));
                }
            }
        }
        return best;
    }

    @Test
    void thickBoughsGrowBigBranchesWithCrownsOfTheirOwn() {
        TreeLayout bare = layout(0);
        TreeLayout layout = layout(0.7);
        List<Limb> big = stems(bare, layout).stream()
                .filter(stem -> boughAt(bare, stem.x(0), stem.y(0)) >= Shoots.THICK).toList();
        assertFalse(big.isEmpty(), "big branches grow");
        for (Limb stem : big) {
            // part of the wood, like the boughs: no seam where it joins
            assertFalse(stem.inFront(), "part of the wood");
            List<Limb> crown = crown(layout, stem);
            assertFalse(crown.isEmpty(), "a crown of its own");
            int fork = Crowns.end(stem);
            for (Limb twig : crown) {
                assertEquals(stem.halfWidth(fork), twig.halfWidth(0), 1e-9, "the fork shows no step");
            }
            // the crown goes on straight from the stem
            double end = direction(stem, fork - 1, fork);
            double mean = 0;
            for (Limb twig : crown) {
                mean += angle(direction(twig, 0, Crowns.END), end);
            }
            mean /= crown.size();
            // (a stem kept off its bough may point further from the light than its twigs may turn)
            assertTrue(Math.abs(mean) < Math.toRadians(25),
                    "the crown goes on straight: " + Math.toDegrees(mean) + "°");
        }
    }

    @Test
    void stemsAreThinnerThanTheirBoughs() {
        TreeLayout bare = layout(0);
        for (Limb stem : stems(bare, layout(0.7))) {
            double bough = boughAt(bare, stem.x(0), stem.y(0));
            double width = 2 * stem.halfWidth(Crowns.end(stem));
            assertTrue(width <= 0.55 * bough + 1e-9, "a stem " + width + " wide on a bough " + 2 * bough + " wide");
            assertTrue(width <= 8, "never very thick: " + width);
        }
    }

    @Test
    void stemsLeaveTheirBoughAtASlantAndSwellThere() {
        TreeLayout bare = layout(0);
        List<Limb> stems = stems(bare, layout(0.7));
        assertFalse(stems.isEmpty());
        for (Limb stem : stems) {
            // in the direction the bough grows (boughs run from their base outwards)
            // (where boughs meet, the stem's own is one of them)
            double leaves = direction(stem, 0, 1);
            double slant = boughDirections(bare, stem.x(0), stem.y(0)).stream()
                    .mapToDouble(bough -> Math.abs(angle(leaves, bough))).min().orElse(Math.PI);
            // (measured along its first piece, which bends a little away from where it starts)
            assertTrue(slant <= Shoots.DEPART + Math.toRadians(6), "leaves at " + Math.toDegrees(slant) + "° to its bough");
            // the collar: much thicker where it leaves the bough than at its end (more than its taper alone)
            assertTrue(stem.halfWidth(0) > 1.6 * stem.halfWidth(Crowns.end(stem)), "swells at its base");
        }
    }
    @Test
    void smallShootsBendUpAndGoOnStraightIntoTheirCrown() {
        TreeLayout bare = pedigree(0);
        TreeLayout layout = pedigree(0.7);
        List<Limb> small = stems(bare, layout).stream()
                .filter(stem -> boughAt(bare, stem.x(0), stem.y(0)) < Shoots.THICK).toList();
        assertFalse(small.isEmpty(), "small shoots grow");
        for (Limb stem : small) {
            int fork = Crowns.end(stem);
            double end = direction(stem, fork - 1, fork);
            double up = -Math.PI / 2;                       // the light is above in an ancestor chart
            assertTrue(Math.abs(angle(end, up)) <= Math.toRadians(75), "ends pointing up");
            // its first twigs fork evenly around its end
            List<Limb> children = crown(layout, stem);
            assertFalse(children.isEmpty(), "a crown");
            double mean = 0;
            for (Limb c : children) {
                mean += angle(direction(c, 0, Crowns.END), end);
            }
            mean /= children.size();
            // (a stem kept off its bough may point further from the light than its twigs may turn)
            assertTrue(Math.abs(mean) < Math.toRadians(25),
                    "the crown goes on straight: " + Math.toDegrees(mean) + "°");
        }
    }

    /** The directions of the boughs at the point (from their base outwards). */
    private static List<Double> boughDirections(TreeLayout bare, double x, double y) {
        List<Double> directions = new java.util.ArrayList<>();
        for (Limb bough : bare.limbs()) {
            for (int k = 1; k < bough.size() - 1; k++) {
                if (Math.hypot(bough.x(k) - x, bough.y(k) - y) <= bough.halfWidth(k) + 1) {
                    directions.add(direction(bough, k - 1, k + 1));
                }
            }
        }
        return directions;
    }

    private static double direction(Limb limb, int from, int to) {
        return Math.atan2(limb.y(to) - limb.y(from), limb.x(to) - limb.x(from));
    }

    /** The angle from {@code from} to {@code to}, between -pi and pi. */
    private static double angle(double to, double from) {
        double a = to - from;
        return Math.atan2(Math.sin(a), Math.cos(a));
    }

    @Test
    void smallShootsOnlyOnThinBoughs() {
        TreeLayout bare = pedigree(0);
        TreeLayout layout = pedigree(0.7);
        for (Limb stem : stems(bare, layout)) {
            // a small shoot branches two or three levels deep, a big branch three levels with a thicker stem
            double at = boughAt(bare, stem.x(0), stem.y(0));
            if (at < Shoots.THICK) {
                assertTrue(2 * stem.halfWidth(Crowns.end(stem)) <= 3.2 + 1e-9, "a thin shoot on a thin bough");
            }
        }
    }

    @Test
    void theFoliageChangesOnlyTheLeavesOfShootsAndBranches() {
        Limb bough = new Limb(new double[] {0, 0, 0}, new double[] {0, -60, -120}, new double[] {7, 7, 7}, 1);
        Crowns.Base base = new Crowns.Base(2, -60, -Math.PI / 2 + Shoots.DEPART, -Math.PI / 2, bough);
        List<Limb> firstWood = null;
        int[] leafCount = new int[2];
        for (int big = 0; big <= 1; big++) {
            for (double foliage : new double[] {0, 0.35, 0.7, 1}) {
                List<Limb> wood = new java.util.ArrayList<>();
                List<Leaf> leaves = new java.util.ArrayList<>();
                if (big == 1) {
                    Crowns.bigBranch(base, 7, -60, -0.4, 150, 5, -Math.PI / 2, foliage, 42, wood, wood, leaves);
                } else {
                    Crowns.shoot(base, 7, -60, -0.4, 100, true, 3, -Math.PI / 2, foliage, 42, wood, leaves);
                }
                if (foliage == 0) {
                    firstWood = wood;
                    leafCount[0] = leaves.size();
                    continue;
                }
                assertEquals(firstWood.size(), wood.size(), "as many twigs");
                for (int t = 0; t < wood.size(); t++) {
                    for (int k = 0; k < wood.get(t).size(); k++) {
                        assertEquals(firstWood.get(t).x(k), wood.get(t).x(k), 1e-9, "the same twigs");
                        assertEquals(firstWood.get(t).y(k), wood.get(t).y(k), 1e-9, "the same twigs");
                    }
                }
                leafCount[1] = leaves.size();
            }
            assertTrue(leafCount[1] > leafCount[0], "more leaves");
        }
    }

    @Test
    void theShootsStayInTheirPlacesWhenTheFoliageChanges() {
        // the crowns at the boxes change with the foliage, and with them the size of the chart; the places of
        // the shoots must not move with them. With more foliage a shoot may no longer fit even at its smallest
        // (its leaves grow); then its neighbours may take its place, nothing else changes
        for (ChartShape shape : ChartShape.values()) {
            java.util.Set<String> before = null;
            for (double foliage : new double[] {0.3, 0.35, 0.4, 0.45, 0.5, 0.55, 0.6}) {
                java.util.Set<String> at = shootBases(shape, foliage);
                if (before == null) {
                    assertFalse(at.isEmpty());
                } else {
                    java.util.Set<String> moved = new java.util.TreeSet<>(at);
                    moved.removeAll(before);
                    java.util.Set<String> lost = new java.util.TreeSet<>(before);
                    lost.removeAll(at);
                    // (where a shoot no longer fits, its neighbours may take its place, and they keep their
                    // distance from the next ones: a short chain at most)
                    assertTrue(moved.size() <= 2 && lost.size() <= 3,
                            shape + ": the shoots stay at foliage " + foliage + ": new " + moved + ", gone " + lost);
                }
                before = at;
            }
        }
    }

    /** Where the stems of the shoots and branches start in a pedigree of five generations. */
    private static java.util.Set<String> shootBases(ChartShape shape, double foliage) {
        java.util.function.DoubleFunction<TreeLayout> grown = shoots -> new GenerationLayout(
                GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK).withShape(shape)
                        .withGrowth(new Growth(0.5, 0.4, 0.5, foliage, shoots)))
                .layout(new TreeBuilder().build(TestData.fullPedigree(5).person("I1").orElseThrow(),
                        TreeMode.ANCESTORS, 5), TreeMode.ANCESTORS);
        TreeLayout bare = grown.apply(0);
        java.util.Set<String> at = new java.util.TreeSet<>();
        for (Limb stem : stems(bare, grown.apply(0.7))) {
            at.add(Math.round(stem.x(0)) + "," + Math.round(stem.y(0)));
        }
        return at;
    }

    @Test
    void theNumberAndTheLengthOfTheShootsAreSetApart() {
        // the number: more shoots
        int few = shootsOf(0.2, 0.5).stems().size();
        int many = shootsOf(1.0, 0.5).stems().size();
        assertTrue(many > few * 1.5, few + " and " + many + " shoots");
        // the length: more wood in the shoots, from about as many places (those that meet something stop there,
        // the others reach further)
        Grown shorter = shootsOf(0.5, 0.0);
        Grown longer = shootsOf(0.5, 1.0);
        assertTrue(longer.wood() > 1.3 * shorter.wood(), "wood " + shorter.wood() + " and " + longer.wood());
        assertTrue(Math.abs(longer.stems().size() - shorter.stems().size()) <= shorter.stems().size() / 2,
                shorter.stems().size() + " and " + longer.stems().size() + " shoots");
        // and they are not all as long as the setting allows
        java.util.DoubleSummaryStatistics reach = shootsOf(0.5, 0.5).stems().stream()
                .mapToDouble(stem -> Math.hypot(stem.x(Crowns.end(stem)) - stem.x(0),
                        stem.y(Crowns.end(stem)) - stem.y(0))).summaryStatistics();
        assertTrue(reach.getMax() > 1.4 * reach.getMin(), "shoots of different length: " + reach);
    }

    /**
     * The shoots grown at the given settings in a full pedigree of five generations (with room between its rows
     * for long shoots): their stems, and the length of all their wood.
     */
    private record Grown(List<Limb> stems, double wood) {
    }

    private static Grown shootsOf(double shoots, double length) {
        java.util.function.DoubleFunction<TreeLayout> grown = amount -> new GenerationLayout(
                GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                        .withGrowth(new Growth(0.5, 0.4, 0.5, 0, amount, length)))
                .layout(new TreeBuilder().build(TestData.fullPedigree(5).person("I1").orElseThrow(), TreeMode.ANCESTORS, 5),
                        TreeMode.ANCESTORS);
        TreeLayout bare = grown.apply(0);
        TreeLayout layout = grown.apply(shoots);
        double wood = 0;
        for (Limb limb : added(bare, layout)) {
            for (int i = 1; i <= Crowns.end(limb); i++) {
                wood += Math.hypot(limb.x(i) - limb.x(i - 1), limb.y(i) - limb.y(i - 1));
            }
        }
        return new Grown(stems(bare, layout), wood);
    }

    @Test
    void theShootsKeepTheirDirectionWhenTheirLengthChanges() {
        TreeLayout bare = pedigreeWithShoots(0, 0.5);
        java.util.Map<String, Limb> shorter = byBase(stems(bare, pedigreeWithShoots(0.7, 0)));
        java.util.Map<String, Limb> longer = byBase(stems(bare, pedigreeWithShoots(0.7, 1)));
        int compared = 0;
        for (java.util.Map.Entry<String, Limb> e : shorter.entrySet()) {
            Limb other = longer.get(e.getKey());
            if (other == null) {
                continue;
            }
            compared++;
            Limb stem = e.getValue();
            assertEquals(direction(stem, 0, 1), direction(other, 0, 1), Math.toRadians(1), "leaves the same way");
            double chord = Math.atan2(stem.y(Crowns.end(stem)) - stem.y(0), stem.x(Crowns.end(stem)) - stem.x(0));
            double otherChord = Math.atan2(other.y(Crowns.end(other)) - other.y(0),
                    other.x(Crowns.end(other)) - other.x(0));
            assertTrue(Math.abs(angle(chord, otherChord)) < Math.toRadians(4),
                    "grows the same way: " + Math.toDegrees(chord) + "° and " + Math.toDegrees(otherChord) + "°");
        }
        assertTrue(compared > 10, compared + " shoots compared");
    }

    @Test
    void noShootPassesUnderTheBoughItGrowsFrom() {
        TreeLayout bare = pedigreeWithShoots(0, 0.5);
        for (double length : new double[] {0, 0.5, 1}) {
            TreeLayout layout = pedigreeWithShoots(0.7, length);
            for (Limb stem : stems(bare, layout)) {
                Limb bough = bare.limbs().stream().filter(l -> !l.inFront() && l.outline().contains(stem.x(0),
                        stem.y(0))).findFirst().orElse(null);
                if (bough == null) {
                    continue;
                }
                java.awt.Shape wood = bough.outline();
                boolean left = false;
                for (int i = 0; i <= Crowns.end(stem); i++) {
                    boolean in = wood.contains(stem.x(i), stem.y(i));
                    assertFalse(in && left, "the stem comes back into its bough");
                    left |= !in;
                }
                for (Limb twig : crown(layout, stem)) {
                    for (int i = 0; i <= Crowns.end(twig); i++) {
                        assertFalse(wood.contains(twig.x(i), twig.y(i)), "a twig passes under the bough");
                    }
                }
            }
        }
    }

    /** A full pedigree of five generations with shoots of the given number and length. */
    private static TreeLayout pedigreeWithShoots(double shoots, double length) {
        return new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                .withGrowth(new Growth(0.5, 0.4, 0.5, 0, shoots, length)))
                .layout(new TreeBuilder().build(TestData.fullPedigree(5).person("I1").orElseThrow(),
                        TreeMode.ANCESTORS, 5), TreeMode.ANCESTORS);
    }

    /** The stems by where they start. */
    private static java.util.Map<String, Limb> byBase(List<Limb> stems) {
        java.util.Map<String, Limb> by = new java.util.HashMap<>();
        for (Limb stem : stems) {
            by.put(Math.round(stem.x(0)) + "," + Math.round(stem.y(0)), stem);
        }
        return by;
    }

    @Test
    void aShootThatGrowsAtOneLengthGrowsAtEveryLongerOneAndStopsAtWhatIsInItsWay() {
        // (a shoot may get a little shorter when a neighbour placed before it now grows longer and is in its way:
        // twigs do not cross; that is rare)
        TreeLayout bare = pedigreeWithShoots(0, 0.5);
        java.util.Map<String, Double> before = null;
        int shorter = 0;
        int compared = 0;
        for (double length = 0; length <= 1 + 1e-9; length += 0.125) {
            java.util.Map<String, Double> reach = new java.util.HashMap<>();
            for (java.util.Map.Entry<String, Limb> e : byBase(stems(bare, pedigreeWithShoots(0.7, length)))
                    .entrySet()) {
                Limb stem = e.getValue();
                reach.put(e.getKey(), Math.hypot(stem.x(Crowns.end(stem)) - stem.x(0),
                        stem.y(Crowns.end(stem)) - stem.y(0)));
            }
            if (before != null) {
                for (java.util.Map.Entry<String, Double> e : before.entrySet()) {
                    Double now = reach.get(e.getKey());
                    assertTrue(now != null, "the shoot at " + e.getKey() + " is gone at length " + length);
                    compared++;
                    if (now < e.getValue() - 1) {
                        shorter++;
                    }
                }
            }
            before = reach;
        }
        assertTrue(shorter <= compared / 50, shorter + " of " + compared + " shoots got shorter");
    }

    @Test
    void leavesWhereTheirTwigsPassBehindABoughAreBehindItToo() {
        int behind = 0;
        for (ChartShape shape : ChartShape.values()) {
            java.util.function.DoubleFunction<TreeLayout> grown = shoots -> new GenerationLayout(
                    GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK).withShape(shape)
                            .withGrowth(new Growth(0.5, 0.4, 0.5, 0.6, shoots, 1)))
                    .layout(new TreeBuilder().build(TestData.fullPedigree(5).person("I1").orElseThrow(),
                            TreeMode.ANCESTORS, 5), TreeMode.ANCESTORS);
            TreeLayout bare = grown.apply(0);
            TreeLayout layout = grown.apply(1);
            List<Limb> boughs = bare.limbs().stream().filter(l -> !l.inFront()).toList();
            for (Leaf leaf : layout.leaves().subList(bare.leaves().size(), layout.leaves().size())) {
                double x = leaf.midrib().getX1();
                double y = leaf.midrib().getY1();
                boolean onBough = boughs.stream().anyMatch(l -> l.outline().contains(x, y));
                if (onBough) {
                    assertTrue(leaf.behind(), "a leaf whose twig is hidden by a bough is hidden with it");
                    behind++;
                }
            }
            assertTrue(bare.leaves().stream().noneMatch(Leaf::behind), "the crowns at the boxes are in front");
        }
        assertTrue(behind > 0, "some twigs pass behind a bough");
    }

    @Test
    void shootsDoNotMakeTheChartBigger() {
        assertEquals(layout(0).bounds(), layout(1).bounds());
    }

    @Test
    void shootsAreAlwaysTheSame() {
        List<Leaf> a = layout(0.7).leaves();
        List<Leaf> b = layout(0.7).leaves();
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.get(i).shape().getBounds2D(), b.get(i).shape().getBounds2D());
        }
    }

    @Test
    void shootsStartAtTheWood() {
        TreeLayout bare = layout(0);
        TreeLayout grown = layout(0.7);
        List<Limb> twigs = grown.limbs().subList(bare.limbs().size(), grown.limbs().size());
        assertFalse(twigs.isEmpty());
        Area wood = new Area();
        for (Limb limb : bare.limbs()) {
            wood.add(new Area(limb.outline()));
        }
        // every twig starts on the wood or on a twig grown before it: no shoot floats free
        for (Limb twig : twigs) {
            assertTrue(wood.contains(twig.x(0), twig.y(0)), "twig starts at " + twig.x(0) + "," + twig.y(0));
            wood.add(new Area(twig.outline()));
        }
    }
}
