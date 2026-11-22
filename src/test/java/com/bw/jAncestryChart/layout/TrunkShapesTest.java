package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.model.FamilyTree;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrunkShapesTest {

    /** A bough rising from (0, 0) to a box at {@code tx}, through the box to the box's top. */
    private static TrunkShapes.Bough through(double tx, double dominance, long seed) {
        return new TrunkShapes.Bough(0, 0, 20, false, Double.NaN, 0, tx, -100, 12, true, tx, -160, 60, dominance,
                seed);
    }

    @Test
    void halfWidthTapersAndFlaresAtTheBase() {
        assertEquals(20 / 2.0 + 20 * TrunkShapes.FLARE, TrunkShapes.halfWidth(0, 20, 4, true), 1e-9, "flared foot");
        assertEquals(20 / 2.0, TrunkShapes.halfWidth(0, 20, 4, false), 1e-9, "no flare above the foot");
        assertEquals(4 / 2.0, TrunkShapes.halfWidth(1, 20, 4, true), 1e-9, "tip");
        assertEquals(0.5 * (20 * Math.pow(0.5, TrunkShapes.TAPER_POWER) + 4 * 0.5),
                TrunkShapes.halfWidth(0.5, 20, 4, true), 1e-9, "power taper");
        double previous = Double.MAX_VALUE;
        for (int i = 0; i <= 100; i++) {
            double w = TrunkShapes.halfWidth(i / 100.0, 20, 4, true);
            assertTrue(w <= previous + 1e-9, "never gets wider towards the tip");
            previous = w;
        }
    }

    @Test
    void splinePassesThroughItsControlPointsWithoutOvershooting() {
        double[] s = {0, 0.3, 0.62, 0.88, 1};
        double[] v = {0, 0, 50, 100, 100};
        List<double[]> spline = TrunkShapes.monotoneCubic(s, v, 10, false);
        assertEquals(4 * 10 + 1, spline.size());
        for (int k = 0; k < s.length; k++) {
            assertEquals(s[k], spline.get(k * 10)[0], 1e-9);
            assertEquals(v[k], spline.get(k * 10)[1], 1e-9, "control point " + k);
        }
        for (int i = 1; i < spline.size(); i++) {
            assertTrue(spline.get(i)[1] >= spline.get(i - 1)[1] - 1e-9, "monotone at " + i);
        }
        for (int i = 0; i <= 10; i++) {
            assertEquals(0, spline.get(i)[1], 1e-9, "flat where neighbouring values are equal");
            assertEquals(100, spline.get(30 + i)[1], 1e-9);
        }
    }

    @Test
    void flatEndsStartAndEndUpright() {
        List<double[]> spline = TrunkShapes.monotoneCubic(new double[] {0, 0.5, 1}, new double[] {0, 50, 60}, 20, true);
        double first = (spline.get(1)[1] - spline.get(0)[1]) / (spline.get(1)[0] - spline.get(0)[0]);
        int n = spline.size();
        double last = (spline.get(n - 1)[1] - spline.get(n - 2)[1]) / (spline.get(n - 1)[0] - spline.get(n - 2)[0]);
        // compared with the slopes of the segments (100 and 20): the curve flattens out at both ends
        assertTrue(Math.abs(first) < 0.15 * 100, "starts nearly flat: " + first);
        assertTrue(Math.abs(last) < 0.15 * 20, "ends nearly flat: " + last);
    }

    @Test
    void boughJoinsExactlyAtBothEnds() {
        for (Growth growth : List.of(Growth.none(), Growth.defaults(), new Growth(1, 1, 1))) {
            Limb limb = TrunkShapes.limb(through(150, 0.6, 42), growth);
            int n = limb.size();
            assertEquals(0, limb.x(0), 1e-9, "starts at the base");
            assertEquals(0, limb.y(0), 1e-9);
            assertEquals(10, limb.halfWidth(0), 1e-9, "with the base width");
            assertEquals(150, limb.x(n - 1), 1e-9, "ends where the box's own wood starts");
            assertEquals(-160, limb.y(n - 1), 1e-9);
            assertEquals(6, limb.halfWidth(n - 1), 1e-9, "with the box's width");
            assertEquals(0, (limb.x(1) - limb.x(0)) / (limb.y(1) - limb.y(0)), 0.02, "leaves upright");
            assertEquals(0, (limb.x(n - 1) - limb.x(n - 2)) / (limb.y(n - 1) - limb.y(n - 2)), 0.02, "ends upright");
        }
    }

    @Test
    void woodLeansIntoTheBoxAndStraightensInside() {
        Limb limb = TrunkShapes.limb(through(150, 1, 1), Growth.none());
        double entry = limb.xAt(-100);
        assertTrue(entry < 150 - 5, "enters leaning in from the side it comes from: " + entry);
        assertTrue(entry > 150 - 60, "but well inside the box");
        double inside = limb.xAt(-130);
        assertTrue(inside > entry && inside < 150, "straightens up inside the box");
    }

    @Test
    void thinnerBoughsLeaveTheTrunkEarlier() {
        Limb dominant = TrunkShapes.limb(through(150, 1, 1), Growth.none());
        Limb thin = TrunkShapes.limb(through(150, 0.3, 1), Growth.none());
        assertTrue(departure(thin) < departure(dominant),
                "thin leaves at height " + departure(thin) + ", dominant at " + departure(dominant));
        assertTrue(thin.xAt(-50) > dominant.xAt(-50), "and swings out sooner");
    }

    @Test
    void thinnerBoughsLeaveTheForkAtAWiderAngleButStartUpright() {
        Limb dominant = TrunkShapes.limb(through(150, 1, 1), Growth.none());
        Limb thin = TrunkShapes.limb(through(150, 0.3, 1), Growth.none());
        // a little above the fork (beyond the bend of about one bough width)
        double y = -25;
        assertTrue(Math.abs(slopeAt(thin, y)) > 1.5 * Math.abs(slopeAt(dominant, y)),
                "thin " + slopeAt(thin, y) + " vs dominant " + slopeAt(dominant, y));
        assertEquals(0, (thin.x(1) - thin.x(0)) / (thin.y(1) - thin.y(0)), 0.05, "but starts upright");
    }

    @Test
    void farReachingBoughsSag() {
        // reaching 500 sideways over 100 upwards: most of the way is made low (near the base)
        Limb far = TrunkShapes.limb(new TrunkShapes.Bough(0, 0, 20, false, Double.NaN, 0, 500, -100, 12, false, 500, -100, 0, 1, 1),
                Growth.none());
        Limb near = TrunkShapes.limb(new TrunkShapes.Bough(0, 0, 20, false, Double.NaN, 0, 60, -100, 12, false, 60, -100, 0, 1, 1),
                Growth.none());
        assertTrue(heightAtHalfWay(far, 500) < heightAtHalfWay(near, 60) - 5,
                "the far bough is half way across lower: " + heightAtHalfWay(far, 500) + " vs "
                        + heightAtHalfWay(near, 60));
    }

    @Test
    void growthIsTheSameForTheSamePersonAndDiffersBetweenPeople() {
        Limb a = TrunkShapes.limb(through(150, 0.7, 7), Growth.defaults());
        Limb b = TrunkShapes.limb(through(150, 0.7, 7), Growth.defaults());
        Limb other = TrunkShapes.limb(through(150, 0.7, 8), Growth.defaults());
        Limb plain = TrunkShapes.limb(through(150, 0.7, 7), Growth.none());
        boolean differs = false;
        boolean grown = false;
        for (int i = 0; i < a.size(); i++) {
            assertEquals(a.x(i), b.x(i), 0);
            assertEquals(a.halfWidth(i), b.halfWidth(i), 0);
            differs |= Math.abs(a.x(i) - other.x(i)) > 0.5;
            grown |= Math.abs(a.x(i) - plain.x(i)) > 0.5 || Math.abs(a.halfWidth(i) - plain.halfWidth(i)) > 0.1;
        }
        assertTrue(differs, "another person sways differently");
        assertTrue(grown, "growth changes the wood");
    }

    @Test
    void theSharedTrunkStaysStraightWhateverTheGrowth() {
        Limb plain = TrunkShapes.limb(through(150, 0.5, 3), Growth.none());
        Limb grown = TrunkShapes.limb(through(150, 0.5, 3), new Growth(1, 1, 0));
        for (int i = 0; i < plain.size() && plain.x(i) == 0; i++) {
            assertEquals(0, grown.x(i), 1e-9, "no sway along the shared trunk");
            assertEquals(plain.halfWidth(i), grown.halfWidth(i), 1e-9, "no irregular width along it");
        }
    }

    @Test
    void thinBoughsGetACollar() {
        Limb plain = TrunkShapes.limb(through(150, 0.3, 3), Growth.none());
        Limb collar = TrunkShapes.limb(through(150, 0.3, 3), new Growth(0, 0, 1));
        double most = 0;
        for (int i = 0; i < plain.size(); i++) {
            most = Math.max(most, collar.halfWidth(i) / plain.halfWidth(i));
        }
        assertTrue(most > 1.15, "swells where it leaves the trunk: " + most);
        Limb dominant = TrunkShapes.limb(through(150, 1, 3), new Growth(0, 0, 1));
        Limb dominantPlain = TrunkShapes.limb(through(150, 1, 3), Growth.none());
        for (int i = 0; i < dominant.size(); i++) {
            assertEquals(dominantPlain.halfWidth(i), dominant.halfWidth(i), 1e-9, "the trunk's own bough has none");
        }
    }

    @ParameterizedTest
    @EnumSource(TreeMode.class)
    void trunkWoodReachesEveryChildAndParent(TreeMode mode) {
        FamilyTree tree = mode == TreeMode.ANCESTORS ? TestData.fullPedigree(4)
                : TestData.families("F1: I1 + I2 > I3 I4 I5", "F2: I3 + I6 > I7 I8", "F3: I5 + I9 > I10");
        BranchNode nodes = new TreeBuilder().build(tree.person("I1").orElseThrow(), mode, 4);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults()
                .withLineStyle(LineStyle.TRUNK)).layout(nodes, mode);
        assertTrue(layout.lineStyle().filled());
        assertFalse(layout.limbs().isEmpty());
        Area wood = new Area(layout.treeShape());
        for (BranchNode n : layout.nodes()) {
            if (n.isRoot() || n.isPartner()) {
                continue;
            }
            Rectangle2D box = n.bounds();
            Area inBox = new Area(box);
            inBox.intersect(wood);
            assertFalse(inBox.isEmpty(), "wood reaches " + n);
        }
    }

    @Test
    void parsesTrunk() {
        assertEquals(LineStyle.TRUNK, LineStyle.parse("trunk"));
        assertTrue(LineStyle.TRUNK.filled());
        assertFalse(LineStyle.TRUNK.parentsAboveChild(), "married parents touch");
        assertNotEquals(LineStyle.TRUNK, LineStyle.parse("curved"));
    }

    /** dx/dy of the spine around the height {@code y}. */
    private static double slopeAt(Limb limb, double y) {
        return (limb.xAt(y - 1) - limb.xAt(y + 1)) / -2;
    }

    /** How high above the base the spine leaves the base's x. */
    private static double departure(Limb limb) {
        int i = 0;
        while (i < limb.size() && Math.abs(limb.x(i) - limb.x(0)) < 0.5) {
            i++;
        }
        return Math.abs(limb.y(i) - limb.y(0));
    }

    /** How high (above the base, positive) the spine is when it has made half of its way sideways. */
    private static double heightAtHalfWay(Limb limb, double reach) {
        for (int i = 0; i < limb.size(); i++) {
            if (Math.abs(limb.x(i)) >= reach / 2) {
                return -limb.y(i);
            }
        }
        return Double.NaN;
    }

    @Test
    void inATallBoxTheBoughLeavesThroughTheEdgeAtAModerateAngle() {
        // the fork lies 80 px below the top edge of a narrow box; the parent is far to the side, just above
        double room = 20;
        for (double tx : new double[] {-300, 300}) {
            Limb limb = TrunkShapes.limb(new TrunkShapes.Bough(0, 0, 20, false, -80, room, tx, -150, 12, true, tx,
                    -210, 20, 0.6, 3), Growth.none());
            for (int k = 1; k < limb.size(); k++) {
                if (limb.y(k) <= -80 && limb.y(k - 1) > -80) {
                    assertTrue(Math.abs(limb.x(k)) <= room + 1, "crosses the edge within the room: " + limb.x(k));
                }
                if (limb.y(k) > -77 && limb.y(k) < -60) {
                    // below the edge the bough runs at a moderate angle: it does not stick out of the side
                    double slope = (limb.x(k) - limb.x(k - 1)) / (limb.y(k - 1) - limb.y(k));
                    assertTrue(Math.abs(slope) <= Math.tan(TrunkShapes.MAX_EXIT) + 0.1,
                            "leaves the box at a moderate angle: " + slope);
                }
            }
            // and nowhere a corner: the direction changes only a little from one piece of the spine to the next
            double before = Double.NaN;
            for (int k = 1; k < limb.size(); k++) {
                double dx = limb.x(k) - limb.x(k - 1);
                double dy = limb.y(k) - limb.y(k - 1);
                if (Math.hypot(dx, dy) < 0.5) {
                    continue;
                }
                double direction = Math.atan2(dy, dx);
                if (!Double.isNaN(before)) {
                    double turn = Math.abs(Math.toDegrees(Math.atan2(Math.sin(direction - before),
                            Math.cos(direction - before))));
                    assertTrue(turn < 15, "no corner at y " + limb.y(k) + ": " + turn + "°");
                }
                before = direction;
            }
        }
    }
}
