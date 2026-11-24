package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.model.FamilyTree;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Continuity of the wooden tree and the merged tree shape of all line styles. */
class WoodenTreeTest {

    private static TreeLayout layout(LineStyle style, TreeMode mode) {
        FamilyTree tree = mode == TreeMode.ANCESTORS ? TestData.fullPedigree(4)
                // a glued couple (F2), a divorced one standing apart (F3) and a single parent (F4)
                : TestData.families("F1: I1 + I2 > I3 I4 I5", "F2: I3 + I6 > I7 I8", "F3 div: I5 + I9 > I10",
                "F4: I4 + - > I11");
        BranchNode nodes = new TreeBuilder().build(tree.person("I1").orElseThrow(), mode, 4);
        return new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(style))
                .layout(nodes, mode);
    }

    @ParameterizedTest
    @EnumSource(TreeMode.class)
    void trunkTreeIsOnePiece(TreeMode mode) {
        assertEquals(1, pieces(layout(LineStyle.TRUNK, mode).treeShape()), "one connected silhouette");
    }

    @ParameterizedTest
    @EnumSource(TreeMode.class)
    void woodJoinsWithoutAStepOrAKink(TreeMode mode) {
        // wherever one piece of wood ends and the next starts, both are as wide and both are upright there
        TreeLayout layout = layout(LineStyle.TRUNK, mode);
        int joints = 0;
        for (Limb in : layout.limbs()) {
            int last = in.size() - 1;
            for (Limb out : layout.limbs()) {
                if (Math.hypot(out.x(0) - in.x(last), out.y(0) - in.y(last)) > 1e-6) {
                    continue;
                }
                assertEquals(in.halfWidth(last), out.halfWidth(0), 1e-6, "as wide at " + in.x(last) + "," + in.y(last));
                // between the last (first) two samples: the spine is upright only at the very point, so a steep
                // bough (to a seal at the edge of the box) still shows a little slope there; it must have turned
                // clearly upright compared with its steepest part
                assertEquals(0, slope(in, last - 1, last), Math.max(0.06, 0.15 * steepest(in)), "arrives upright");
                assertEquals(0, slope(out, 0, 1), Math.max(0.06, 0.15 * steepest(out)), "leaves upright");
                joints++;
            }
        }
        assertTrue(joints >= (mode == TreeMode.ANCESTORS ? 12 : 3), joints + " joints");
    }

    @ParameterizedTest
    @EnumSource(TreeMode.class)
    void woodPassesThroughEveryBoxItReaches(TreeMode mode) {
        // the wood that reaches a person goes on through the box, keeping the person's width; it ends at the
        // edge the next generation stands beyond (ancestors: the seal on the lower edge, at the fork inside
        // the box; descendants, growing upwards: the upper edge)
        TreeLayout layout = layout(LineStyle.TRUNK, mode);
        boolean up = mode == TreeMode.ANCESTORS;
        WoodenTree wood = new WoodenTree(1, Growth.defaults(), List.of());
        int checked = 0;
        for (BranchNode n : layout.nodes()) {
            if (n.isRoot() || n.isPartner() || n.outer().isEmpty()) {
                continue;
            }
            Limb through = layout.limbs().stream()
                    .filter(l -> up
                            ? l.y(l.size() - 1) > n.y() - n.height() / 2 && l.y(l.size() - 1) <= n.y() + n.height() / 2 + 1e-6
                            : l.y(l.size() - 1) >= n.y() - n.height() / 2 - 1e-6 && l.y(l.size() - 1) < n.y() + n.height() / 2)
                    .filter(l -> Math.abs(l.xAt(n.y() + (up ? -1 : 1) * n.height() / 4) - n.x()) < n.width() / 2)
                    .findFirst().orElseThrow(() -> new AssertionError("no wood through " + n));
            assertEquals(wood.limbWidth(n) / 2, through.halfWidth(through.size() - 1), 1e-6, "width of " + n);
            checked++;
        }
        assertTrue(checked >= 3);
    }

    @Test
    void ancestorsForkInsideTheBoxAndLeaveThroughItsTop() {
        TreeLayout layout = layout(LineStyle.TRUNK, TreeMode.ANCESTORS);
        int checked = 0;
        for (BranchNode n : layout.nodes()) {
            if (n.isRoot() || n.outer().isEmpty()) {
                continue;
            }
            double forkY = n.y() + n.height() / 2 - WoodenTree.FORK_HEIGHT * n.height();
            double top = n.y() - n.height() / 2;
            List<Limb> boughs = layout.limbs().stream()
                    .filter(l -> Math.abs(l.x(0) - n.x()) < 1e-6 && Math.abs(l.y(0) - forkY) < 1e-6).toList();
            assertEquals(n.outer().size(), boughs.size(), "a bough to each parent forks inside " + n);
            assertTrue(forkY > n.y() && forkY < n.y() + n.height() / 2, "below the middle of the box");
            for (Limb bough : boughs) {
                double crossing = bough.xAt(top);
                assertTrue(Math.abs(crossing - n.x()) < n.width() / 2,
                        "leaves " + n + " through the top edge, not the side: " + crossing);
            }
            checked++;
        }
        assertTrue(checked >= 6);
    }

    @Test
    void trunkFlaresOnlyAtTheFootOfTheTree() {
        // without roots the trunk flares where it leaves the root person's box
        Growth noRoots = new Growth(0.5, 0.4, 0.5, 0.6, 0.5, 0.5, 0.5, 0);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                .withGrowth(noRoots)).layout(new TreeBuilder().build(TestData.fullPedigree(4).person("I1")
                .orElseThrow(), TreeMode.ANCESTORS, 4), TreeMode.ANCESTORS);
        BranchNode root = layout.root();
        double foot = widthAt(layout.treeShape(), root.x(), root.y() - root.height() / 2 + WoodenTree.TUCK - 0.3);
        double limb = new WoodenTree(1, Growth.defaults(), List.of()).limbWidth(root);
        assertTrue(foot > 1.3 * limb, "the foot flares: " + foot + " vs " + limb);
        // with roots the foot is below the box: there the roots come out side by side, wider than the trunk,
        // and the trunk above the box does not flare
        TreeLayout rooted = layout(LineStyle.TRUNK, TreeMode.ANCESTORS);
        BranchNode r = rooted.root();
        double above = widthAt(rooted.treeShape(), r.x(), r.y() - r.height() / 2 + WoodenTree.TUCK - 0.3);
        assertTrue(above < 1.1 * limb, "no flare above the box: " + above + " vs " + limb);
        double below = widthAt(rooted.treeShape(), r.x(), r.y() + r.height() / 2 + 2);
        assertTrue(below > 1.1 * limb, "the roots' foot below the box: " + below + " vs " + limb);
    }

    @ParameterizedTest
    @EnumSource(value = LineStyle.class, names = {"STRAIGHT", "BENT", "CURVED"})
    void lineStylesAreMergedIntoOneShapeToo(LineStyle style) {
        for (TreeMode mode : TreeMode.values()) {
            TreeLayout layout = layout(style, mode);
            Path2D tree = layout.treeShape();
            assertTrue(tree.getBounds2D().getHeight() > 0);
            for (BranchNode child : layout.nodes()) {
                // ancestors: a line enters every child that has parents shown; descendants: every child shown
                boolean entered = mode == TreeMode.ANCESTORS ? !child.outer().isEmpty()
                        : !child.isRoot() && !child.isPartner();
                if (!entered) {
                    continue;
                }
                // ancestors: the line enters the child from above; descendants (growing upwards): from below
                double y = mode == TreeMode.ANCESTORS ? child.y() - child.height() / 2 - 0.5
                        : child.y() + child.height() / 2 + 0.5;
                assertTrue(tree.contains(child.x(), y), "the line to " + child + " is part of the shape");
                assertEquals(GenerationLayout.LINE_WIDTH, widthAt(tree, child.x(), y), 0.2, "a thin line");
            }
        }
    }

    @Test
    void widthFollowsThePipeModel() {
        double father = WoodenTree.width(9, 1000);
        double mother = WoodenTree.width(16, 1000);
        double trunk = WoodenTree.width(25, 1000);
        assertEquals(trunk * trunk, father * father + mother * mother, 1e-9, "squared widths add up");
        assertEquals(WoodenTree.TWIG * WoodenTree.BASE_THICKNESS, WoodenTree.width(1, 1000), 1e-9);
        assertEquals(20, WoodenTree.width(10_000, 20), 1e-9, "capped by the box");
        assertEquals(WoodenTree.MIN_WIDTH, WoodenTree.width(1, 0.5), 1e-9, "never thinner than a twig");
    }

    @Test
    void thicknessScalesAllWidthsAndRaisesTheCap() {
        assertEquals(2 * WoodenTree.width(9, 1000), WoodenTree.width(9, 1000, 2), 1e-9);
        assertEquals(0.5 * WoodenTree.width(9, 1000), WoodenTree.width(9, 1000, 0.5), 1e-9);
        double tiny = 0.25 / WoodenTree.BASE_THICKNESS;                      // a quarter of the old twig
        assertEquals(WoodenTree.TWIG * 0.25, WoodenTree.width(1, 1000, tiny), 1e-9,
                "thin settings allow twigs thinner than the normal minimum");
        assertEquals(WoodenTree.MIN_WIDTH * 0.25, WoodenTree.width(1, 0.1, tiny), 1e-9,
                "the minimum shrinks with the thickness");
        double unscaled = 1 / WoodenTree.BASE_THICKNESS;
        assertEquals(WoodenTree.MAX_SHARE, WoodenTree.maxShare(unscaled), 1e-9);
        assertEquals(2 * WoodenTree.MAX_SHARE, WoodenTree.maxShare(2 * unscaled), 1e-9);
        assertEquals(WoodenTree.MAX_SHARE_LIMIT, WoodenTree.maxShare(1), 1e-9, "never wider than the box");
    }

    @Test
    void thickerSettingMakesAThickerTrunk() {
        GenerationLayout.Settings settings = GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK);
        BranchNode thin = new TreeBuilder().build(TestData.fullPedigree(4).person("I1").orElseThrow(),
                TreeMode.ANCESTORS, 4);
        BranchNode thick = new TreeBuilder().build(TestData.fullPedigree(4).person("I1").orElseThrow(),
                TreeMode.ANCESTORS, 4);
        TreeLayout normal = new GenerationLayout(settings).layout(thin, TreeMode.ANCESTORS);
        TreeLayout doubled = new GenerationLayout(settings.withThickness(2)).layout(thick, TreeMode.ANCESTORS);
        double normalWidth = trunkWidth(normal);
        double doubledWidth = trunkWidth(doubled);
        assertTrue(doubledWidth > 1.7 * normalWidth, normalWidth + " -> " + doubledWidth);
    }

    /** Width of the trunk 10 px above the root's box (above the flare, still upright). */
    private static double trunkWidth(TreeLayout layout) {
        BranchNode root = layout.root();
        return widthAt(layout.treeShape(), root.x(), root.y() - root.height() / 2 - 10);
    }

    /** Number of closed outlines of the shape that have an extent (merging may leave degenerate debris). */
    static int pieces(Shape shape) {
        int count = 0;
        Path2D.Double current = null;
        double[] c = new double[6];
        for (java.awt.geom.PathIterator it = new Area(shape).getPathIterator(null); !it.isDone(); it.next()) {
            switch (it.currentSegment(c)) {
                case java.awt.geom.PathIterator.SEG_MOVETO -> {
                    current = new Path2D.Double();
                    current.moveTo(c[0], c[1]);
                }
                case java.awt.geom.PathIterator.SEG_LINETO -> current.lineTo(c[0], c[1]);
                case java.awt.geom.PathIterator.SEG_QUADTO -> current.quadTo(c[0], c[1], c[2], c[3]);
                case java.awt.geom.PathIterator.SEG_CUBICTO -> current.curveTo(c[0], c[1], c[2], c[3], c[4], c[5]);
                default -> {
                    java.awt.geom.Rectangle2D b = current.getBounds2D();
                    if (b.getWidth() > 1e-6 && b.getHeight() > 1e-6) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /** The largest slope (dx/dy) along the limb. */
    private static double steepest(Limb limb) {
        double most = 0;
        for (int i = 1; i < limb.size(); i++) {
            most = Math.max(most, Math.abs(slope(limb, i - 1, i)));
        }
        return most;
    }

    /** dx/dy of the spine between two of its points (0 = upright). */
    private static double slope(Limb limb, int a, int b) {
        return (limb.x(b) - limb.x(a)) / (limb.y(b) - limb.y(a));
    }

    @ParameterizedTest
    @EnumSource(value = LineStyle.class, names = {"STRAIGHT", "BENT", "CURVED"})
    void lineWidthCanBeChosen(LineStyle style) {
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(style)
                .withLineWidth(4)).layout(new TreeBuilder().build(TestData.fullPedigree(3).person("I1").orElseThrow(),
                TreeMode.ANCESTORS, 3), TreeMode.ANCESTORS);
        BranchNode root = layout.root();
        double y = root.y() - root.height() / 2 - 0.5;            // the line enters the root from above
        assertEquals(4, widthAt(layout.treeShape(), root.x(), y), 0.2);
    }

    @Test
    void holesAreFilled() {
        Area ring = new Area(new Ellipse2D.Double(0, 0, 100, 100));
        ring.subtract(new Area(new Ellipse2D.Double(40, 40, 20, 20)));
        assertTrue(!ring.contains(50, 50));
        Path2D filled = GenerationLayout.withoutHoles(ring);
        assertTrue(filled.contains(50, 50), "the hole is gone");
        assertTrue(!filled.contains(1, 1), "nothing added outside");
    }

    /** Horizontal width of the shape on the line {@code y}, measured around {@code x}. */
    private static double widthAt(Shape shape, double x, double y) {
        if (!shape.contains(x, y)) {
            return 0;
        }
        double left = x;
        while (shape.contains(left - 0.02, y)) {
            left -= 0.02;
        }
        double right = x;
        while (shape.contains(right + 0.02, y)) {
            right += 0.02;
        }
        return right - left;
    }
}
