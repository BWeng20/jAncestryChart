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

    /** The twigs of small shoots (behind, thin) grown in {@code layout} on top of {@code bare}. */
    private static List<Limb> smallShoots(TreeLayout bare, TreeLayout layout) {
        return layout.limbs().subList(bare.limbs().size(), layout.limbs().size()).stream()
                .filter(l -> !l.inFront() && l.halfWidth(0) <= 1.6 + 1e-9).toList();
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
    void thickBoughsGrowBigBranchesWithCrownsInFront() {
        TreeLayout layout = layout(0.7);
        // the stems of big branches: in front, joined to the bough they grow from
        List<Limb> big = layout.limbs().stream().filter(l -> l.inFront() && l.hidden() > 0).toList();
        assertFalse(big.isEmpty(), "big branches grow");
        TreeLayout bare = layout(0);
        for (Limb stem : big) {
            assertTrue(boughAt(bare, stem.x(0), stem.y(0)) >= Shoots.THICK, "grows from a thick bough");
            // its part inside the bough is not painted, and its edges begin where it leaves the bough
            assertTrue(stem.inside() != null, "knows its part inside the bough");
            java.awt.geom.PathIterator it = stem.stroke().getPathIterator(null);
            double[] c = new double[6];
            it.currentSegment(c);
            assertTrue(Math.hypot(c[0] - stem.x(0), c[1] - stem.y(0)) > stem.halfWidth(0),
                    "the edge does not start inside the bough");
            // its crown starts where the stem ends and is painted in front of the wood
            List<Limb> crown = layout.limbs().stream().filter(l -> l != stem
                    && Math.hypot(l.x(0) - stem.x(Crowns.END), l.y(0) - stem.y(Crowns.END)) < 1e-9).toList();
            assertFalse(crown.isEmpty(), "a crown of its own");
            assertTrue(crown.stream().allMatch(Limb::inFront), "in front of the wood");
            // the stem bends up, and the crown goes on straight from it
            double end = direction(stem, Crowns.END - 1, Crowns.END);
            assertTrue(Math.abs(angle(end, -Math.PI / 2)) <= Math.abs(angle(direction(stem, 0, 1), -Math.PI / 2))
                    + 1e-9, "bends towards the light");
            double mean = 0;
            for (Limb twig : crown) {
                mean += angle(direction(twig, 0, Crowns.END), end);
            }
            mean /= crown.size();
            assertTrue(Math.abs(mean) < Math.toRadians(20),
                    "the crown goes on straight: " + Math.toDegrees(mean) + "°");
        }
    }

    @Test
    void smallShootsBendUpAndGoOnStraightIntoTheirCrown() {
        List<Limb> small = smallShoots(pedigree(0), pedigree(0.7));
        assertFalse(small.isEmpty(), "small shoots grow");
        int stems = 0;
        for (Limb stem : small) {
            // the stems: twigs not growing from the end of another twig
            boolean grown = small.stream().anyMatch(o -> o != stem
                    && Math.hypot(o.x(Crowns.END) - stem.x(0), o.y(Crowns.END) - stem.y(0)) < 1e-9);
            if (grown) {
                continue;
            }
            stems++;
            double start = direction(stem, 0, 1);
            double end = direction(stem, Crowns.END - 1, Crowns.END);
            double up = -Math.PI / 2;                       // the light is above in an ancestor chart
            assertTrue(Math.abs(angle(end, up)) < Math.abs(angle(start, up)) + 1e-9, "bends towards the light");
            assertTrue(Math.abs(angle(end, up)) <= Math.toRadians(60), "ends pointing up");
            // its first twigs fork evenly around its end
            List<Limb> children = small.stream().filter(o -> Math.hypot(o.x(0) - stem.x(Crowns.END),
                    o.y(0) - stem.y(Crowns.END)) < 1e-9).toList();
            assertFalse(children.isEmpty(), "a crown");
            double mean = 0;
            for (Limb c : children) {
                mean += angle(direction(c, 0, Crowns.END), end);
            }
            mean /= children.size();
            assertTrue(Math.abs(mean) < Math.toRadians(20),
                    "the crown goes on straight: " + Math.toDegrees(mean) + "°");
        }
        assertTrue(stems > 0, "stems found");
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
        List<Limb> small = smallShoots(bare, pedigree(0.7));
        assertFalse(small.isEmpty(), "small shoots grow");
        for (Limb twig : small) {
            double at = boughAt(bare, twig.x(0), twig.y(0));
            assertTrue(at < Shoots.THICK + 1, "a small shoot on a thin bough (or on its own stem): " + at);
        }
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
