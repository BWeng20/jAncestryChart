package com.bw.jAncestryChart.layout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The convex hull of a set of points (the leaves of the tree), and how deep a point lies in it: the twigs filling
 * the crown grow into it, with longer steps deep inside ({@link Canopy}).
 */
final class Hull {

    private final double[] xs;
    private final double[] ys;
    private final double deep;

    private Hull(double[] xs, double[] ys, double deep) {
        this.xs = xs;
        this.ys = ys;
        this.deep = deep;
    }

    /**
     * The convex hull of the points ({x, y} each); a point {@code deep} from its rim and further in counts as its
     * core ({@link #depth}).
     */
    static Hull of(List<double[]> points, double deep) {
        List<double[]> sorted = new ArrayList<>(points);
        // Andrew's monotone chain: the lower and the upper chain, counter-clockwise
        sorted.sort(Comparator.<double[]>comparingDouble(p -> p[0]).thenComparingDouble(p -> p[1]));
        int n = sorted.size();
        double[][] hull = new double[2 * n + 1][];
        int k = 0;
        for (int i = 0; i < n; i++) {
            while (k >= 2 && cross(hull[k - 2], hull[k - 1], sorted.get(i)) <= 0) {
                k--;
            }
            hull[k++] = sorted.get(i);
        }
        for (int i = n - 2, lower = k + 1; i >= 0; i--) {
            while (k >= lower && cross(hull[k - 2], hull[k - 1], sorted.get(i)) <= 0) {
                k--;
            }
            hull[k++] = sorted.get(i);
        }
        int m = Math.max(0, k - 1);                      // the last point is the first again
        double[] xs = new double[m];
        double[] ys = new double[m];
        for (int i = 0; i < m; i++) {
            xs[i] = hull[i][0];
            ys[i] = hull[i][1];
        }
        return new Hull(xs, ys, deep);
    }

    private static double cross(double[] o, double[] a, double[] b) {
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    }

    /**
     * How far the point lies inside the hull: its distance to the rim, negative outside (there only the distance to
     * the nearest edge's line, which is close enough near the hull).
     */
    double inside(double x, double y) {
        int m = xs.length;
        if (m < 3) {
            return -Double.MAX_VALUE;
        }
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < m; i++) {
            int j = (i + 1) % m;
            double ex = xs[j] - xs[i];
            double ey = ys[j] - ys[i];
            double len = Math.hypot(ex, ey);
            if (len < 1e-12) {
                continue;
            }
            // inside lies to the left of every edge of a counter-clockwise hull
            nearest = Math.min(nearest, (ex * (y - ys[i]) - ey * (x - xs[i])) / len);
        }
        return nearest;
    }

    /** How deep the point lies in the hull: 0 at its rim (and outside), 1 at {@code deep} from it and further in. */
    double depth(double x, double y) {
        if (xs.length < 3) {
            return 0;
        }
        return Math.max(0, Math.min(1, inside(x, y) / deep));
    }

    /** The bounds of the hull: min x, min y, max x, max y. */
    double[] bounds() {
        double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int i = 0; i < xs.length; i++) {
            b[0] = Math.min(b[0], xs[i]);
            b[1] = Math.min(b[1], ys[i]);
            b[2] = Math.max(b[2], xs[i]);
            b[3] = Math.max(b[3], ys[i]);
        }
        return b;
    }
}
