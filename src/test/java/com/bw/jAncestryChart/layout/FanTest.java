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
        for (TreeLayout layout : List.of(pedigree(), descendants(), uneven())) {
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
                    local.intersect(new Area(Bend.shape(new Rectangle2D.Double(-n.width() / 2 + in,
                            -n.height() / 2 + in, n.width() - 2 * in, n.height() - 2 * in), n.bend())));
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
            // a point near a corner of the turned (and bent) box, inside it
            Point2D corner = n.toChart(n.width() / 2 - 3, n.height() / 2 - 3);
            assertEquals(n, layout.nodeAt(corner.getX(), corner.getY()));
        }
    }

    @Test
    void theWideBoxesOnTheRingsAreBentAroundTheCentreOfTheFan() {
        for (TreeLayout layout : List.of(pedigree(), descendants())) {
            Point2D centre = null;
            for (BranchNode n : layout.nodes()) {
                boolean wide = n.generation() > 0 && !n.isNarrow();
                assertEquals(wide, n.bend() > 0, n.toString());
                if (wide) {
                    Point2D c = n.toChart(0, 1 / n.bend());        // the centre of its bending
                    if (centre == null) {
                        centre = c;
                    }
                    assertEquals(0, centre.distance(c), 1e-6, n + " is bent around the centre of the fan");
                }
            }
            assertTrue(centre != null, "there are wide boxes on the rings");
        }
    }

    @Test
    void aLineBetweenPartnersOnARingReachesBothBoxesAndCarriesTheSeal() {
        int lines = 0;
        for (TreeLayout layout : List.of(pedigree(), descendants())) {
            for (Couple c : layout.couples()) {
                if (c.line() == null || c.glued() || c.first().generation() == 0) {
                    continue;
                }
                lines++;
                List<Point2D> points = points(c.line());
                assertOnTheSide(c.first(), points.get(0));
                assertOnTheSide(c.second(), points.get(points.size() - 1));
                if (c.hasSeal()) {
                    assertTrue(distance(points, new Point2D.Double(c.x(), c.y())) < 1, "the seal is on the line");
                }
            }
        }
        assertTrue(lines > 0, "there are partners standing apart");
    }

    @Test
    void theSealOfPartnersStandingCloseSitsBetweenTheirInnerCorners() {
        int close = 0;
        for (TreeLayout layout : List.of(pedigree(), descendants())) {
            for (Couple c : layout.couples()) {
                if (!c.glued() || c.bracket() != null || c.first().generation() == 0) {
                    continue;
                }
                close++;
                BranchNode a = c.first();
                BranchNode b = c.second();
                Point2D seal = new Point2D.Double(c.x(), c.y());
                Point2D left = a.toChart(a.width() / 2, a.height() / 2);
                Point2D right = b.toChart(-b.width() / 2, b.height() / 2);
                assertEquals(seal.distance(left), seal.distance(right), 1, "between " + a + " and " + b);
                assertTrue(seal.distance(left) <= left.distance(right) / 2 + 1, "between " + a + " and " + b);
            }
        }
        assertTrue(close > 0, "there are partners standing close");
    }

    @Test
    void aDescendantFanGrowsFromTheSealOfTheRootCouple() {
        TreeLayout layout = descendants();
        Couple roots = layout.couples().stream().filter(c -> c.first().generation() == 0).findFirst().orElseThrow();
        for (BranchNode n : layout.nodes()) {
            if (n.bend() > 0) {
                assertEquals(roots.x(), n.toChart(0, 1 / n.bend()).getX(), 1e-6, n + ": the centre of the fan");
            }
        }
    }

    @Test
    void partnersOnARingStandAsCloseAsInTheirRow() {
        TreeLayout layout = descendants();
        int partners = 0;
        for (Couple c : layout.couples()) {
            if (!c.glued() || c.first().generation() == 0) {
                continue;
            }
            partners++;
            // the two wide boxes, bent along the ring, keep the couple gap at their inner edges
            Point2D left = c.first().toChart(c.first().width() / 2, c.first().height() / 2);
            Point2D right = c.second().toChart(-c.second().width() / 2, c.second().height() / 2);
            assertEquals(GenerationLayout.Settings.defaults().coupleGap(), left.distance(right), 1,
                    c.first() + " and " + c.second());
        }
        assertTrue(partners > 0, "there are partners on the rings");
    }

    /** The point lies on the outline of the box: just inside it a little towards its centre, outside away. */
    private static void assertOnTheSide(BranchNode n, Point2D p) {
        double dx = n.x() - p.getX();
        double dy = n.y() - p.getY();
        double d = Math.hypot(dx, dy);
        assertTrue(n.contains(p.getX() + dx / d, p.getY() + dy / d), "the line reaches " + n);
        assertFalse(n.contains(p.getX() - 1.5 * dx / d, p.getY() - 1.5 * dy / d), "the line starts at " + n);
    }

    private static List<Point2D> points(java.awt.Shape line) {
        List<Point2D> points = new java.util.ArrayList<>();
        double[] c = new double[6];
        for (java.awt.geom.PathIterator it = line.getPathIterator(null, 0.1); !it.isDone(); it.next()) {
            if (it.currentSegment(c) != java.awt.geom.PathIterator.SEG_CLOSE) {
                points.add(new Point2D.Double(c[0], c[1]));
            }
        }
        return points;
    }

    private static double distance(List<Point2D> polyline, Point2D p) {
        double best = Double.POSITIVE_INFINITY;
        for (int i = 1; i < polyline.size(); i++) {
            best = Math.min(best, new java.awt.geom.Line2D.Double(polyline.get(i - 1), polyline.get(i)).ptSegDist(p));
        }
        return best;
    }

    /** The father's line ends with his parents (4, 5); the mother's goes on for two more generations. */
    private static TreeLayout uneven() {
        FamilyTree tree = TestData.families("F1: I2 + I3 > I1", "F2: I4 + I5 > I2", "F3: I6 + I7 > I3",
                "F6: I12 + I13 > I6", "F7: I14 + I15 > I7", "F12: I24 + I25 > I12", "F13: I26 + I27 > I13",
                "F14: I28 + I29 > I14", "F15: I30 + I31 > I15");
        return fan(tree, "I1", TreeMode.ANCESTORS, 4);
    }

    private static BranchNode node(TreeLayout layout, String id) {
        return layout.nodes().stream().filter(n -> n.person().id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void whereBoxesMeetTheLighterOnesGiveWay() {
        double[] wanted = {0, 0.1};
        double[] least = {0, 0.3};
        // a box carrying the tree further stays, a box it ends at moves aside
        double[] ends = Fan.closest(wanted, least, new double[] {1e-3, 1});
        assertEquals(0.1, ends[1], 1e-3);
        assertEquals(-0.2, ends[0], 1e-3);
        // alike, they meet halfway
        double[] alike = Fan.closest(wanted, least, new double[] {1, 1});
        assertEquals(-0.1, alike[0], 1e-12);
        assertEquals(0.2, alike[1], 1e-12);
        // with room enough, everybody stands where wanted
        double[] free = Fan.closest(new double[] {0, 0.5}, least, new double[] {1e-3, 1});
        assertEquals(0, free[0], 1e-12);
        assertEquals(0.5, free[1], 1e-12);
    }

    @Test
    void theBoxesATreeEndsAtStayNearThePersonTheyGrowOutOf() {
        TreeLayout layout = uneven();
        BranchNode father = node(layout, "I2");
        for (String id : List.of("I4", "I5")) {
            BranchNode end = node(layout, id);
            assertTrue(end.isLeaf());
            assertTrue(Math.abs(end.angle() - father.angle()) <= Fan.MAX_END_SHIFT + 1e-9, end.toString());
        }
        // they give way to the mother's parents, who carry the tree further, and stand on their father's side
        assertTrue(node(layout, "I5").angle() < node(layout, "I6").angle());
        assertTrue(node(layout, "I4").angle() < 0 && node(layout, "I5").angle() < 0);
    }

    @Test
    void theWoodRisesFromTheRootToItsFirstRingWithoutRunningAlongTheFoot() {
        // the root's row is wide (the root and a partner), the parents stand close above, far apart on their ring
        List<String> families = new java.util.ArrayList<>(List.of("F1: I2 + I3 > I1", "F99: I1 + I99"));
        for (int i = 2; i < 16; i++) {
            families.add("F" + i + ": I" + 2 * i + " + I" + (2 * i + 1) + " > I" + i);
        }
        // the wood itself, without the shoots (they may grow sideways into the free space at the foot) and the
        // roots (below the root's box)
        BranchNode nodes = new TreeBuilder().build(TestData.families(families.toArray(String[]::new)).person("I1")
                .orElseThrow(), TreeMode.ANCESTORS, 4);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                .withShape(ChartShape.FAN).withGrowth(new Growth(0.5, 0.4, 0.5, 0.6, 0, 0.5, 0.5, 0)))
                .layout(nodes, TreeMode.ANCESTORS);
        BranchNode root = layout.root();
        double centerX = root.x();
        double centerY = root.y() - root.height() / 2 - root.overhang();
        List<BranchNode> parents = root.outer();
        double ring = Point2D.distance(parents.get(0).x(), parents.get(0).y(), centerX, centerY);
        double inner = ring - parents.get(0).height() / 2;
        double widest = parents.stream().mapToDouble(n -> Math.abs(n.angle())).max().orElseThrow();
        for (Limb limb : layout.limbs()) {
            for (int i = 0; i < limb.size(); i++) {
                double d = Point2D.distance(limb.x(i), limb.y(i), centerX, centerY);
                if (d > 0.3 * inner && d < inner) {
                    // below the first ring the wood keeps within the parents' angles, it does not reach out along
                    // the root's row first
                    double angle = Math.atan2(limb.x(i) - centerX, centerY - limb.y(i));
                    assertTrue(Math.abs(angle) <= widest + Math.toRadians(10),
                            "wood at " + Math.round(Math.toDegrees(angle)) + " degrees, the parents at "
                                    + Math.round(Math.toDegrees(widest)));
                }
            }
        }
    }

    @Test
    void theSealsOnTheRingsAreBentLikeTheBoxes() {
        TreeLayout layout = pedigree();
        BranchNode root = layout.root();
        double centerY = root.y() - root.height() / 2 - root.overhang();
        int seals = 0;
        for (Couple c : layout.couples()) {
            if (c.first().generation() == 0) {
                assertEquals(0, c.bend(), "the root's row stays straight");
                continue;
            }
            seals++;
            assertEquals(1 / Point2D.distance(c.x(), c.y(), root.x(), centerY), c.bend(), 1e-9, c.first().toString());
            // the middle of its outer edge lies furthest out, its ends bend towards the centre
            java.awt.Shape shape = c.sealShape();
            Point2D outer = new Point2D.Double(c.x() + Math.sin(c.angle()) * (c.sealHeight() / 2 - 1),
                    c.y() - Math.cos(c.angle()) * (c.sealHeight() / 2 - 1));
            assertTrue(shape.contains(outer), "the seal reaches out in its middle");
        }
        assertTrue(seals > 0);
    }

    @Test
    void aSealIsAsWideAsItsText() {
        Fonts fonts = Fonts.get();
        for (SealStyle style : SealStyle.values()) {
            assertEquals(SealStyle.RINGS, style.width(""), "only the rings");
            assertEquals(SealStyle.HEIGHT, style.height(""), "only the rings");
            double year = style.width("1897");
            double date = style.width("28. Nov. 1897");
            assertTrue(date > year, style.name());
            java.awt.Font font = style == SealStyle.ONE_LINE ? fonts.seal : fonts.sealSmall;
            assertEquals(fonts.width(font, "28. Nov. 1897") - fonts.width(font, "1897"), date - year, 1e-9,
                    "the room besides the text is the same");
        }
        String date = "28. Nov. 1897";
        assertTrue(SealStyle.TWO_LINES.width(date) < SealStyle.ONE_LINE.width(date) - 20,
                "the date below the rings: much narrower");
        assertTrue(SealStyle.TWO_LINES.height(date) > SealStyle.ONE_LINE.height(date), "but taller");
        assertEquals(SealStyle.ONE_LINE.width(date) + SealStyle.DIVORCE_EXTRA, SealStyle.ONE_LINE.width(date, true),
                1e-9, "the rings of a divorce stand apart");
        assertEquals(SealStyle.RINGS + SealStyle.DIVORCE_EXTRA, SealStyle.TWO_LINES.width("x", true), 1e-9,
                "above a short text the parted rings set the width");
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
