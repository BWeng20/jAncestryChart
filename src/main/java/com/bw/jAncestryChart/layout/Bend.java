package com.bw.jAncestryChart.layout;

import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;

/**
 * Bends the frame of a box around a centre below it, as a box on a ring of a fan chart is bent: the box's
 * horizontal centre line becomes an arc of radius {@code 1 / curvature} (keeping its length), and every line
 * across it points to the centre. Coordinates are relative to the box's centre, y pointing down (outwards is up);
 * the centre of the bending lies at {@code (0, 1 / curvature)}. A curvature of 0 changes nothing.
 */
public final class Bend {

    /** Longest straight piece of a bent shape (in the units of the shape). */
    private static final double STEP = 3;
    /** How closely curves are followed before they are bent. */
    private static final double FLATNESS = 0.05;

    private Bend() {
    }

    /** Where the point {@code (x, y)} of the straight frame lies in the bent one. */
    public static Point2D.Double point(double x, double y, double curvature) {
        if (curvature == 0) {
            return new Point2D.Double(x, y);
        }
        double r = 1 / curvature;
        double angle = x * curvature;
        double d = r - y;
        return new Point2D.Double(d * Math.sin(angle), r - d * Math.cos(angle));
    }

    /** How far the bent frame is turned at {@code x} (radians, clockwise): lines across it point to the centre. */
    public static double angle(double x, double curvature) {
        return x * curvature;
    }

    /** The point of the straight frame that {@link #point} maps to {@code (x, y)}. */
    public static Point2D.Double unbend(double x, double y, double curvature) {
        if (curvature == 0) {
            return new Point2D.Double(x, y);
        }
        double r = 1 / curvature;
        double d = Math.hypot(x, r - y);
        return new Point2D.Double(Math.atan2(x, r - y) * r, r - d);
    }

    /** The shape bent: straight pieces become arcs (sampled every few units). */
    public static Shape shape(Shape s, double curvature) {
        if (curvature == 0) {
            return s;
        }
        Path2D.Double out = new Path2D.Double(s instanceof Path2D p ? p.getWindingRule() : Path2D.WIND_NON_ZERO);
        double[] c = new double[6];
        double lastX = 0;
        double lastY = 0;
        double startX = 0;
        double startY = 0;
        for (PathIterator it = s.getPathIterator(null, FLATNESS); !it.isDone(); it.next()) {
            switch (it.currentSegment(c)) {
                case PathIterator.SEG_MOVETO -> {
                    Point2D.Double p = point(c[0], c[1], curvature);
                    out.moveTo(p.x, p.y);
                    lastX = startX = c[0];
                    lastY = startY = c[1];
                }
                case PathIterator.SEG_LINETO -> {
                    lineTo(out, lastX, lastY, c[0], c[1], curvature);
                    lastX = c[0];
                    lastY = c[1];
                }
                case PathIterator.SEG_CLOSE -> {
                    lineTo(out, lastX, lastY, startX, startY, curvature);
                    out.closePath();
                    lastX = startX;
                    lastY = startY;
                }
                default -> throw new IllegalStateException();     // a flattened path has no curves
            }
        }
        return out;
    }

    private static void lineTo(Path2D out, double x0, double y0, double x1, double y1, double curvature) {
        int parts = Math.max(1, (int) Math.ceil(Math.hypot(x1 - x0, y1 - y0) / STEP));
        for (int j = 1; j <= parts; j++) {
            double t = (double) j / parts;
            Point2D.Double p = point(x0 + t * (x1 - x0), y0 + t * (y1 - y0), curvature);
            out.lineTo(p.x, p.y);
        }
    }
}
