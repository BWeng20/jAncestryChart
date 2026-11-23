package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.model.FamilyTree;
import org.junit.jupiter.api.Test;

import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FanTest {

    private static TreeLayout fan(FamilyTree tree, String root, TreeMode mode, int generations) {
        BranchNode nodes = new TreeBuilder().build(tree.person(root).orElseThrow(), mode, generations);
        return new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                .withShape(ChartShape.FAN)).layout(nodes, mode);
    }

    private static TreeLayout pedigree() {
        return fan(TestData.fullPedigree(5), "I1", TreeMode.ANCESTORS, 5);
    }

    private static TreeLayout descendants() {
        FamilyTree tree = TestData.families("F1: I1 + I2 > I3 I4 I5", "F2: I3 + I6 > I7 I8", "F3 div: I4 + I9 > I10",
                "F4: I11 + I5 > I12 I13 I14", "F5: I7 + I15 > I16");
        return fan(tree, "I1", TreeMode.DESCENDANTS, 4);
    }

    @Test
    void theRootsRowStaysUprightAndEveryOtherBoxFacesOutwards() {
        for (TreeLayout layout : List.of(pedigree(), descendants())) {
            BranchNode root = layout.root();
            for (BranchNode n : layout.nodes()) {
                if (n.generation() == 0) {
                    assertEquals(0, n.angle(), 1e-12, n.toString());
                    continue;
                }
                assertTrue(n.y() < root.y(), n + " grows upwards from the root");
                assertTrue(Math.abs(n.angle()) <= Fan.HALF_SPAN + 1e-9, n + " within the half circle");
                // a box right of the root leans to the right, one on the left to the left
                if (Math.abs(n.x() - root.x()) > 200) {
                    assertEquals(Math.signum(n.x() - root.x()), Math.signum(n.angle()), n.toString());
                }
            }
        }
    }

    @Test
    void theBoxesOfOneGenerationStandOnARing() {
        TreeLayout layout = pedigree();
        BranchNode root = layout.root();
        // the centre lies right above the root's row: every box of a generation is as far from it
        double centerY = root.y() - root.height() / 2 - root.overhang();
        for (int g = 1; g <= layout.maxGeneration(); g++) {
            int generation = g;
            double[] radii = layout.nodes().stream().filter(n -> n.generation() == generation)
                    .mapToDouble(n -> Point2D.distance(n.x(), n.y(), root.x(), centerY)).toArray();
            for (double r : radii) {
                assertEquals(radii[0], r, 0.5, "generation " + g);
            }
        }
    }

    @Test
    void theOuterGenerationsLieFurtherOut() {
        TreeLayout layout = pedigree();
        BranchNode root = layout.root();
        double last = 0;
        for (int g = 1; g <= layout.maxGeneration(); g++) {
            int generation = g;
            BranchNode n = layout.nodes().stream().filter(b -> b.generation() == generation).findFirst().orElseThrow();
            double r = Point2D.distance(n.x(), n.y(), root.x(), root.y());
            assertTrue(r > last, "generation " + g);
            last = r;
        }
    }

    @Test
    void noBoxesOverlap() {
        for (TreeLayout layout : List.of(pedigree(), descendants())) {
            List<BranchNode> nodes = layout.nodes();
            for (int i = 0; i < nodes.size(); i++) {
                for (int j = i + 1; j < nodes.size(); j++) {
                    Area a = new Area(nodes.get(i).outline());
                    a.intersect(new Area(nodes.get(j).outline()));
                    Rectangle2D b = a.getBounds2D();
                    assertTrue(a.isEmpty() || b.getWidth() < 0.5 || b.getHeight() < 0.5,
                            nodes.get(i) + " overlaps " + nodes.get(j));
                }
            }
        }
    }

    @Test
    void aFanIsWiderThanTallButNarrowerThanItsRows() {
        FamilyTree tree = TestData.fullPedigree(6);
        BranchNode rowsNodes = new TreeBuilder().build(tree.person("I1").orElseThrow(), TreeMode.ANCESTORS, 6);
        TreeLayout rows = new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK))
                .layout(rowsNodes, TreeMode.ANCESTORS);
        TreeLayout fan = fan(tree, "I1", TreeMode.ANCESTORS, 6);
        Rectangle2D f = fan.bounds();
        assertTrue(f.getWidth() < rows.bounds().getWidth(), "the outer generation is bent round");
        assertTrue(f.getHeight() > rows.bounds().getHeight(), "and so the chart is taller");
        assertTrue(f.getWidth() > f.getHeight(), "a half circle");
    }

    @Test
    void leavesNeverLieOnABox() throws NoninvertibleTransformException {
        for (TreeLayout layout : List.of(pedigree(), descendants())) {
            assertFalse(layout.leaves().isEmpty());
            for (Leaf leaf : layout.leaves()) {
                for (BranchNode n : layout.nodes()) {
                    AffineTransform back = n.toChart().createInverse();
                    Area local = new Area(back.createTransformedShape(leaf.shape()));
                    double in = Shoots.BOX_INSET;
                    local.intersect(new Area(new Rectangle2D.Double(-n.width() / 2 + in, -n.height() / 2 + in,
                            n.width() - 2 * in, n.height() - 2 * in)));
                    assertTrue(local.isEmpty(), "a leaf lies on " + n);
                }
            }
        }
    }

    @Test
    void theWoodReachesEveryBox() {
        TreeLayout layout = pedigree();
        Area wood = new Area();
        for (Limb limb : layout.limbs()) {
            if (!limb.inFront()) {
                wood.add(new Area(limb.outline()));
            }
        }
        for (BranchNode n : layout.nodes()) {
            Area inBox = new Area(n.outline());
            inBox.intersect(wood);
            assertFalse(inBox.isEmpty(), "wood reaches " + n);
        }
    }

    @Test
    void aHitTestFindsATurnedBox() {
        TreeLayout layout = pedigree();
        for (BranchNode n : layout.nodes()) {
            // a point near a corner of the turned box, inside it
            Point2D corner = n.toChart().transform(new Point2D.Double(n.width() / 2 - 3, n.height() / 2 - 3), null);
            assertEquals(n, layout.nodeAt(corner.getX(), corner.getY()));
        }
    }

    @Test
    void onlyTheTrunkStyleBendsIntoAFan() {
        BranchNode nodes = new TreeBuilder().build(TestData.fullPedigree(3).person("I1").orElseThrow(),
                TreeMode.ANCESTORS, 3);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.BENT)
                .withShape(ChartShape.FAN)).layout(nodes, TreeMode.ANCESTORS);
        assertTrue(layout.nodes().stream().allMatch(n -> n.angle() == 0), "rows, as before");
    }

    @Test
    void aChartOfTheRootAloneStaysAsItIs() {
        TreeLayout layout = fan(TestData.fullPedigree(2), "I1", TreeMode.ANCESTORS, 0);
        assertEquals(1, layout.nodes().size());
        assertEquals(0, layout.root().angle());
    }
}
