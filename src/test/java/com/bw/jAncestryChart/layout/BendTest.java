package com.bw.jAncestryChart.layout;

import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BendTest {

    private static final double CURVATURE = 1 / 300.0;

    @Test
    void theCentreLineBecomesAnArcOfTheSameLength() {
        Point2D.Double end = Bend.point(100, 0, CURVATURE);
        assertEquals(300, end.distance(0, 300), 1e-9, "on the circle around the centre");
        assertEquals(100.0 / 300, Bend.angle(100, CURVATURE), 1e-12, "as far round as it was long");
        assertTrue(end.y > 0, "the ends bend towards the centre");
        assertEquals(new Point2D.Double(0, -20), Bend.point(0, -20, CURVATURE), "the middle stays");
    }

    @Test
    void unbendUndoesBend() {
        for (double x = -150; x <= 150; x += 37.5) {
            for (double y = -40; y <= 40; y += 20) {
                Point2D.Double p = Bend.point(x, y, CURVATURE);
                Point2D.Double back = Bend.unbend(p.x, p.y, CURVATURE);
                assertEquals(x, back.x, 1e-9);
                assertEquals(y, back.y, 1e-9);
            }
        }
    }

    @Test
    void noCurvatureChangesNothing() {
        Rectangle2D box = new Rectangle2D.Double(-50, -20, 100, 40);
        assertEquals(box, Bend.shape(box, 0));
        assertEquals(new Point2D.Double(7, 3), Bend.point(7, 3, 0));
    }

    @Test
    void aBentBoxKeepsItsCornersOnTheRings() {
        Rectangle2D box = new Rectangle2D.Double(-50, -20, 100, 40);
        Rectangle2D bent = Bend.shape(box, CURVATURE).getBounds2D();
        // the outer edge (y = -20) lies 320 from the centre, the inner one 280
        assertEquals(300 - 320, bent.getMinY(), 1e-9, "the middle of the outer edge is outermost");
        assertTrue(bent.getMaxY() > 20, "the inner corners sink towards the centre");
    }
}
