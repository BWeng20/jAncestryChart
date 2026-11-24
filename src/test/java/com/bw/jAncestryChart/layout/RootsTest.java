package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.TestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.awt.geom.Rectangle2D;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The roots below the root person's box. */
class RootsTest {

    private static TreeLayout layout(TreeMode mode, ChartShape shape, double rootWidth, double rootLength) {
        var tree = mode == TreeMode.ANCESTORS ? TestData.fullPedigree(4)
                : TestData.families("F1: I1 + I2 > I3 I4 I5", "F2: I3 + I6 > I7 I8");
        BranchNode nodes = new TreeBuilder().build(tree.person("I1").orElseThrow(), mode, 4);
        return new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                .withShape(shape).withGrowth(new Growth(0.5, 0.4, 0.5, 0.6, 0, 0.5, rootWidth, rootLength)))
                .layout(nodes, mode);
    }

    /** The wood below the root person's box (that is the roots: everything else grows above it). */
    private static Rectangle2D roots(TreeLayout layout) {
        BranchNode root = layout.root();
        double bottom = root.y() + root.height() / 2 + 1;
        Rectangle2D below = null;
        for (Limb limb : layout.limbs()) {
            for (int i = 0; i < limb.size(); i++) {
                if (limb.y(i) > bottom) {
                    Rectangle2D p = new Rectangle2D.Double(limb.x(i), limb.y(i), 0, 0);
                    if (below == null) {
                        below = p;
                    } else {
                        below.add(p);
                    }
                }
            }
        }
        return below;
    }

    @ParameterizedTest
    @EnumSource(TreeMode.class)
    void rootsGrowBelowTheRootPersonsBox(TreeMode mode) {
        for (ChartShape shape : ChartShape.values()) {
            TreeLayout layout = layout(mode, shape, 0.5, 0.5);
            BranchNode root = layout.root();
            Rectangle2D roots = roots(layout);
            assertTrue(roots != null, mode + " " + shape + ": roots below the box (also when turned upright)");
            assertTrue(roots.getMaxY() > root.y() + root.height() / 2 + Roots.MIN_DEPTH, "they reach down");
            assertTrue(layout.bounds().contains(roots), "the chart makes room for them");
            assertEquals(null, roots(layout(mode, shape, 0.5, 0)), "no roots at length 0");
        }
    }

    @Test
    void widthAndLengthAreSetApart() {
        Rectangle2D narrow = roots(layout(TreeMode.ANCESTORS, ChartShape.STANDARD, 0, 0.5));
        Rectangle2D wide = roots(layout(TreeMode.ANCESTORS, ChartShape.STANDARD, 1, 0.5));
        Rectangle2D shallow = roots(layout(TreeMode.ANCESTORS, ChartShape.STANDARD, 0.5, 0.1));
        Rectangle2D deep = roots(layout(TreeMode.ANCESTORS, ChartShape.STANDARD, 0.5, 1));
        assertTrue(wide.getWidth() > 2 * narrow.getWidth(), "wider: " + narrow.getWidth() + " " + wide.getWidth());
        assertTrue(deep.getHeight() > 2 * shallow.getHeight(), "deeper: " + shallow.getHeight() + " " + deep.getHeight());
        assertEquals(narrow.getHeight(), wide.getHeight(), 0.25 * narrow.getHeight(), "as deep, however wide");
    }

    @Test
    void rootsKeepClearOfOtherBoxes() {
        for (ChartShape shape : ChartShape.values()) {
            TreeLayout layout = layout(TreeMode.ANCESTORS, shape, 1, 1);
            BranchNode root = layout.root();
            double bottom = root.y() + root.height() / 2 + 1;
            List<BranchNode> others = layout.nodes().stream().filter(n -> n.generation() > 0).toList();
            for (Limb limb : layout.limbs()) {
                for (int i = 0; i < limb.size(); i++) {
                    if (limb.y(i) <= bottom) {
                        continue;
                    }
                    double r = limb.halfWidth(i);
                    for (BranchNode n : others) {
                        assertTrue(!n.outline().intersects(limb.x(i) - r, limb.y(i) - r, 2 * r, 2 * r),
                                "a root runs into " + n);
                    }
                }
            }
        }
    }
}
