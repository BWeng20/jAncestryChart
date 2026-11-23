package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.model.FamilyTree;
import org.junit.jupiter.api.Test;

import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrownsTest {

    private static TreeLayout layout(FamilyTree tree, TreeMode mode, int generations, Growth growth) {
        BranchNode nodes = new TreeBuilder().build(tree.person("I1").orElseThrow(), mode, generations);
        return new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                .withGrowth(growth)).layout(nodes, mode);
    }

    private static TreeLayout ancestors(Growth growth) {
        return layout(TestData.fullPedigree(4), TreeMode.ANCESTORS, 4, growth);
    }

    @Test
    void everyOutermostPersonGetsACrownAboveTheBox() {
        TreeLayout layout = ancestors(Growth.defaults());
        int crowns = 0;
        for (BranchNode n : layout.nodes()) {
            if (!n.outer().isEmpty()) {
                continue;
            }
            double top = n.y() - n.height() / 2 - n.overhang();
            long above = layout.leaves().stream().filter(l -> {
                Rectangle2D b = l.shape().getBounds2D();
                return b.getMaxY() < top + 1 && Math.abs(b.getCenterX() - n.x()) < Crowns.HEIGHT;
            }).count();
            assertTrue(above >= 8, n + " has " + above + " leaves above");
            crowns++;
        }
        assertEquals(16, crowns, "the outermost generation of a full pedigree of 4 generations");
    }

    @Test
    void crownsGrowAboveInADescendantChart() {
        FamilyTree tree = TestData.families("F1: I1 + I2 > I3 I4", "F2: I3 + I5 > I6");
        TreeLayout layout = layout(tree, TreeMode.DESCENDANTS, 3, Growth.defaults());
        for (BranchNode n : layout.nodes()) {
            if (n.isPartner() || !n.outer().isEmpty() || n.isRoot()) {
                continue;
            }
            double top = n.y() - n.height() / 2;
            assertTrue(layout.leaves().stream().anyMatch(l -> l.shape().getBounds2D().getMaxY() < top + 1
                            && Math.abs(l.shape().getBounds2D().getCenterX() - n.x()) < Crowns.HEIGHT),
                    "leaves grow above " + n);
        }
    }

    @Test
    void leavesNeverCoverABox() {
        // a pedigree with gaps: some people in the middle of the chart end the tree, below the next row
        FamilyTree tree = TestData.families("F1: I2 + I3 > I1", "F2: I4 + I5 > I2", "F4: I8 + I9 > I4",
                "F8: I16 + I17 > I8", "F5: I10 + I11 > I5");
        for (Growth growth : List.of(Growth.defaults(), new Growth(1, 1, 1, 1))) {
            TreeLayout layout = layout(tree, TreeMode.ANCESTORS, 5, growth);
            assertFalse(layout.leaves().isEmpty());
            for (BranchNode n : layout.nodes()) {
                // the rim at the border may be covered (by shoots), the box itself not
                Area box = new Area(ShootsTest.inside(n));
                for (Leaf leaf : layout.leaves()) {
                    Area overlap = new Area(leaf.shape());
                    overlap.intersect(box);
                    assertTrue(overlap.isEmpty(), "a leaf covers " + n);
                }
            }
        }
    }

    @Test
    void withoutFoliageTheWoodEndsInsideTheBoxes() {
        TreeLayout layout = ancestors(new Growth(0.5, 0.4, 0.5, 0, 0));
        assertTrue(layout.leaves().isEmpty());
        for (Limb limb : layout.limbs()) {
            double topOfChart = layout.nodes().stream().mapToDouble(n -> n.y() - n.height() / 2).min().orElseThrow();
            for (int i = 0; i < limb.size(); i++) {
                assertTrue(limb.y(i) >= topOfChart, "no wood above the outermost boxes");
            }
        }
    }

    /** The stem of every crown: the twig that starts where the wood ends inside an outermost box. */
    private static java.util.Map<BranchNode, Limb> stems(TreeLayout layout) {
        java.util.Map<BranchNode, Limb> stems = new java.util.LinkedHashMap<>();
        for (BranchNode n : layout.nodes()) {
            if (!n.outer().isEmpty()) {
                continue;
            }
            double forkY = n.y() + n.height() / 2 - WoodenTree.FORK_HEIGHT * n.height();
            layout.limbs().stream().filter(l -> Math.abs(l.x(0) - n.x()) < 1e-9 && Math.abs(l.y(0) - forkY) < 1e-9)
                    .findFirst().ifPresent(stem -> stems.put(n, stem));
        }
        return stems;
    }

    @Test
    void stemsBranchDeepInsideTheBox() {
        java.util.Map<BranchNode, Limb> stems = stems(ancestors(Growth.defaults()));
        assertEquals(16, stems.size());
        for (Map.Entry<BranchNode, Limb> e : stems.entrySet()) {
            BranchNode n = e.getKey();
            double top = n.y() - n.height() / 2;
            double forkY = e.getValue().y(0);
            double branchY = e.getValue().y(Crowns.END);
            assertTrue(branchY > top + 0.3 * (forkY - top), "deep inside " + n);
        }
        assertTrue(stems.values().stream().mapToDouble(l -> l.y(0) - l.y(Crowns.END)).distinct().count() > 4,
                "the stems differ in length");
    }

    @Test
    void theFirstTwigsLeaveTheBoxThroughItsTopEdge() {
        TreeLayout layout = ancestors(Growth.defaults());
        for (Map.Entry<BranchNode, Limb> e : stems(layout).entrySet()) {
            BranchNode n = e.getKey();
            Limb stem = e.getValue();
            double top = n.y() - n.height() / 2;
            for (Limb twig : layout.limbs()) {
                if (twig == stem || Math.hypot(twig.x(0) - stem.x(Crowns.END), twig.y(0) - stem.y(Crowns.END)) > 1e-9) {
                    continue;
                }
                for (int k = 1; k < twig.size(); k++) {
                    if (twig.y(k - 1) >= top && twig.y(k) < top) {
                        assertTrue(Math.abs(twig.x(k) - n.x()) < n.width() / 2, "through the top edge of " + n);
                    }
                }
            }
        }
    }

    @Test
    void neighbouringCrownsKeepClearOfEachOther() {
        // three crowns close together, as above the touching boxes of couples
        List<Crowns.Request> requests = List.of(
                new Crowns.Request(0, 40, 0, -1, 6, 200, 33, 0, 0, 1),
                new Crowns.Request(70, 40, 0, -1, 6, 200, 33, 0, 0, 2),
                new Crowns.Request(140, 40, 0, -1, 6, 200, 33, 0, 0, 3));
        List<Limb> twigs = new java.util.ArrayList<>();
        Crowns.growAll(requests, 1, List.of(), twigs, new java.util.ArrayList<>());
        // the crowns are grown one after the other; each has as many twigs as when grown alone (fitting
        // moves them, but does not add or remove any)
        double[] min = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
        double[] max = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        int next = 0;
        for (int crown = 0; crown < 3; crown++) {
            List<Limb> alone = new java.util.ArrayList<>();
            Crowns.growAll(List.of(requests.get(crown)), 1, List.of(), alone, new java.util.ArrayList<>());
            for (Limb twig : twigs.subList(next, next + alone.size())) {
                for (int k = 0; k < twig.size(); k++) {
                    if (twig.y(k) < 0) {
                        min[crown] = Math.min(min[crown], twig.x(k));
                        max[crown] = Math.max(max[crown], twig.x(k));
                    }
                }
            }
            next += alone.size();
        }
        assertEquals(twigs.size(), next);
        // the space between two crowns is shared in proportion to their sizes: they do not overlap
        assertTrue(max[0] <= min[1] + 1e-6, max[0] + " / " + min[1]);
        assertTrue(max[1] <= min[2] + 1e-6, max[1] + " / " + min[2]);
        assertTrue(max[1] - min[1] > 30, "the middle crown still spreads");
    }

    @Test
    void theFirstTwigsFanOutWithDifferentLengths() {
        TreeLayout layout = ancestors(Growth.defaults());
        for (Limb stem : stems(layout).values()) {
            List<Limb> first = layout.limbs().stream().filter(l -> l != stem
                    && Math.hypot(l.x(0) - stem.x(Crowns.END), l.y(0) - stem.y(Crowns.END)) < 1e-9).toList();
            assertTrue(first.size() >= 2, "the stem branches");
            // they fan out: their ends lie far apart (crowns that share their room with a neighbour included)
            double spread = first.stream().mapToDouble(l -> l.x(Crowns.END)).max().orElseThrow()
                    - first.stream().mapToDouble(l -> l.x(Crowns.END)).min().orElseThrow();
            assertTrue(spread >= 20, "the first twigs fan out: " + spread);
            assertTrue(first.stream().mapToDouble(l -> Math.hypot(l.x(Crowns.END) - l.x(0), l.y(Crowns.END) - l.y(0)))
                    .distinct().count() == first.size(), "with different lengths");
        }
    }

    @Test
    void twigsStartWhereTheirTwigEndsAndEndRounded() {
        TreeLayout layout = ancestors(Growth.defaults());
        java.util.Set<Limb> stems = new java.util.HashSet<>(stems(layout).values());
        double topOfChart = layout.nodes().stream().mapToDouble(n -> n.y() - n.height() / 2).min().orElseThrow();
        List<Limb> twigs = layout.limbs().stream().filter(l -> l.y(l.size() - 1) < topOfChart).toList();
        for (Limb twig : twigs) {
            assertEquals(0, twig.halfWidth(twig.size() - 1), 1e-9, "a rounded end");
            if (stems.contains(twig)) {
                continue;
            }
            // nothing of the parent reaches beyond the fork: the twig starts exactly at its parent's end
            assertTrue(layout.limbs().stream().anyMatch(p -> p != twig && p.size() > Crowns.END
                            && Math.hypot(p.x(Crowns.END) - twig.x(0), p.y(Crowns.END) - twig.y(0)) < 1e-9),
                    "starts where another twig ends");
        }
    }

    @Test
    void whereThereIsRoomBesideTheBoxTwigsGrowOutOfItsSides() {
        // a box from x -33 to 33, its top at 0; room beside it on the right only
        Crowns.Request alone = new Crowns.Request(0, 40, 0, -1, 6, 200, 33, 0, 60, 7);
        List<Limb> twigs = new java.util.ArrayList<>();
        List<Leaf> leaves = new java.util.ArrayList<>();
        Crowns.growAll(List.of(alone), 1, List.of(), twigs, leaves);
        boolean right = twigs.stream().anyMatch(t -> {
            for (int k = 0; k < t.size(); k++) {
                if (t.x(k) > 33 && t.y(k) > 0) {
                    return true;                       // beside the box, below its top: out of its side
                }
            }
            return false;
        });
        assertTrue(right, "a twig comes out of the right side");
        assertTrue(twigs.stream().allMatch(t -> {
            for (int k = 0; k < t.size(); k++) {
                if (t.x(k) < -33 && t.y(k) > 0) {
                    return false;
                }
            }
            return true;
        }), "none out of the left side: there is no room");
    }

    @Test
    void crownTwigsArePaintedInFrontOfTheOtherWood() {
        TreeLayout layout = ancestors(Growth.defaults());
        java.util.Set<Limb> stems = new java.util.HashSet<>(stems(layout).values());
        assertFalse(stems.isEmpty());
        assertTrue(stems.stream().allMatch(Limb::inFront), "the crowns are in front");
        assertTrue(layout.limbs().stream().filter(l -> !l.inFront()).count() > 0, "the boughs behind them");
    }

    @Test
    void crownsDifferInHeight() {
        TreeLayout layout = ancestors(Growth.defaults());
        double topOfChart = layout.nodes().stream().mapToDouble(n -> n.y() - n.height() / 2).min().orElseThrow();
        java.util.Set<Long> heights = new java.util.HashSet<>();
        for (Limb stem : stems(layout).values()) {
            double highest = layout.limbs().stream().filter(l -> Math.abs(l.x(0) - stem.x(Crowns.END)) < 120)
                    .mapToDouble(l -> l.y(l.size() - 1)).min().orElseThrow();
            heights.add(Math.round((topOfChart - highest) / 4));
        }
        assertTrue(heights.size() >= 4, "not an even line: " + heights);
    }

    @Test
    void crownsAreAlwaysTheSame() {
        TreeLayout a = ancestors(Growth.defaults());
        TreeLayout b = ancestors(Growth.defaults());
        assertEquals(a.leaves().size(), b.leaves().size());
        for (int i = 0; i < a.leaves().size(); i++) {
            assertEquals(a.leaves().get(i).shape().getBounds2D(), b.leaves().get(i).shape().getBounds2D());
            assertEquals(a.leaves().get(i).tone(), b.leaves().get(i).tone());
        }
    }

    @Test
    void twigsGrowOutwardsAndGetThinner() {
        TreeLayout layout = ancestors(Growth.defaults());
        double topOfChart = layout.nodes().stream().mapToDouble(n -> n.y() - n.height() / 2).min().orElseThrow();
        List<Limb> twigs = layout.limbs().stream().filter(l -> l.y(l.size() - 1) < topOfChart).toList();
        assertFalse(twigs.isEmpty());
        double stem = twigs.stream().mapToDouble(Limb::maxHalfWidth).max().orElseThrow();
        for (Limb twig : twigs) {
            int last = twig.size() - 1;
            double dx = twig.x(last) - twig.x(0);
            double dy = twig.y(last) - twig.y(0);
            assertTrue(dy < 0, "grows upwards");
            assertTrue(Math.toDegrees(Math.atan2(Math.abs(dx), -dy)) <= Crowns.MAX_ANGLE + 6, "not flat");
            assertTrue(twig.halfWidth(last) <= twig.halfWidth(0) + 1e-9, "gets thinner");
            assertTrue(twig.maxHalfWidth() <= stem + 1e-9);
        }
    }
}
