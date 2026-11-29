package com.bw.jAncestryChart.render;

import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Finds the face in a portrait (the search of Viola and Jones with a cascade of OpenCV): every place and size of a
 * window is tried on a smaller grey copy of the picture, the windows taken for a face are grouped, and the face is the
 * largest group seen often enough.
 */
final class FaceFinder {

    /** The picture is searched at this size (its longer side; smaller pictures as they are). */
    static final int SEARCH_SIZE = 320;
    /** Each size of window is this much larger than the one before. */
    private static final double SCALE_STEP = 1.1;
    /** Smallest face looked for, a share of the shorter side of the picture. */
    private static final double SMALLEST = 0.12;
    /** A face must be seen in more than this many windows (as OpenCV's {@code minNeighbors}). */
    private static final int NEIGHBOURS = 3;
    /** Windows this close (share of their size) are the same face (as OpenCV's {@code groupRectangles}). */
    private static final double SAME = 0.2;

    private static final String FRONTAL = "/faces/haarcascade_frontalface_alt2.xml";

    private static volatile HaarCascade frontal;
    private static volatile boolean unavailable;

    private FaceFinder() {
    }

    /** The face in {@code image} (in its pixels), if there is one. */
    static Optional<Rectangle2D> find(BufferedImage image) {
        HaarCascade cascade = frontal();
        return cascade == null ? Optional.empty() : find(image, cascade);
    }

    /** The face {@code cascade} finds in {@code image}. */
    static Optional<Rectangle2D> find(BufferedImage image, HaarCascade cascade) {
        int w = image.getWidth();
        int h = image.getHeight();
        double shrink = Math.min(1, SEARCH_SIZE / (double) Math.max(w, h));
        BufferedImage small = shrink < 1 ? PortraitCache.shrink(image, SEARCH_SIZE) : image;
        Grey grey = Grey.of(small);
        List<double[]> hits = new ArrayList<>();
        double from = Math.max(1, SMALLEST * Math.min(grey.width, grey.height) / Math.min(cascade.width(),
                cascade.height()));
        for (double factor = from; ; factor *= SCALE_STEP) {
            int sw = (int) Math.round(grey.width / factor);
            int sh = (int) Math.round(grey.height / factor);
            if (sw < cascade.width() || sh < cascade.height()) {
                break;
            }
            Grey level = grey.scaled(sw, sh);
            int[] sum = level.sums();
            double[] squares = level.squareSums();
            int stride = sw + 1;
            int step = factor > 2 ? 1 : 2;
            double fx = grey.width / (double) sw;
            double fy = grey.height / (double) sh;
            for (int y = 0; y + cascade.height() <= sh; y += step) {
                for (int x = 0; x + cascade.width() <= sw; x += step) {
                    if (cascade.detects(sum, squares, stride, x, y)) {
                        hits.add(new double[]{x * fx, y * fy, cascade.width() * fx, cascade.height() * fy});
                    }
                }
            }
        }
        double bx = w / (double) small.getWidth();
        double by = h / (double) small.getHeight();
        return largest(group(hits)).map(r -> new Rectangle2D.Double(r[0] * bx, r[1] * by, r[2] * bx, r[3] * by));
    }

    /** The windows grouped as OpenCV does: neighbours averaged, groups seen too seldom left out (x, y, w, h, count). */
    static List<double[]> group(List<double[]> hits) {
        int n = hits.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (same(hits.get(i), hits.get(j))) {
                    parent[root(parent, i)] = root(parent, j);
                }
            }
        }
        List<double[]> groups = new ArrayList<>();
        double[][] totals = new double[n][];
        for (int i = 0; i < n; i++) {
            int r = root(parent, i);
            if (totals[r] == null) {
                totals[r] = new double[5];
            }
            double[] hit = hits.get(i);
            for (int k = 0; k < 4; k++) {
                totals[r][k] += hit[k];
            }
            totals[r][4]++;
        }
        for (double[] t : totals) {
            if (t != null && t[4] > NEIGHBOURS) {
                groups.add(new double[]{t[0] / t[4], t[1] / t[4], t[2] / t[4], t[3] / t[4], t[4]});
            }
        }
        return groups;
    }

    private static Optional<double[]> largest(List<double[]> groups) {
        double[] best = null;
        for (double[] g : groups) {
            if (best == null || g[2] > best[2]) {
                best = g;
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean same(double[] a, double[] b) {
        double delta = SAME * (Math.min(a[2], b[2]) + Math.min(a[3], b[3])) / 2;
        return Math.abs(a[0] - b[0]) <= delta && Math.abs(a[1] - b[1]) <= delta
                && Math.abs(a[0] + a[2] - b[0] - b[2]) <= delta && Math.abs(a[1] + a[3] - b[1] - b[3]) <= delta;
    }

    private static int root(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static HaarCascade frontal() {
        if (frontal == null && !unavailable) {
            synchronized (FaceFinder.class) {
                if (frontal == null && !unavailable) {
                    try (InputStream in = FaceFinder.class.getResourceAsStream(FRONTAL)) {
                        if (in == null) {
                            unavailable = true;
                        } else {
                            frontal = HaarCascade.read(in);
                        }
                    } catch (IOException e) {
                        unavailable = true;
                    }
                }
            }
        }
        return frontal;
    }

    /** A grey picture, transparent parts white. */
    private record Grey(int width, int height, int[] pixels) {

        static Grey of(BufferedImage image) {
            int w = image.getWidth();
            int h = image.getHeight();
            int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
            int[] grey = new int[w * h];
            for (int i = 0; i < argb.length; i++) {
                int c = argb[i];
                double a = (c >>> 24) / 255.0;
                double luma = 0.299 * (c >> 16 & 0xff) + 0.587 * (c >> 8 & 0xff) + 0.114 * (c & 0xff);
                grey[i] = (int) Math.round(a * luma + (1 - a) * 255);
            }
            return new Grey(w, h, grey);
        }

        /** This picture at {@code w} &times; {@code h}, each pixel the mean of those it covers. */
        Grey scaled(int w, int h) {
            if (w == width && h == height) {
                return this;
            }
            int[] sum = sums();
            int stride = width + 1;
            int[] out = new int[w * h];
            for (int y = 0; y < h; y++) {
                int y0 = (int) ((long) y * height / h);
                int y1 = Math.max(y0 + 1, (int) ((long) (y + 1) * height / h));
                for (int x = 0; x < w; x++) {
                    int x0 = (int) ((long) x * width / w);
                    int x1 = Math.max(x0 + 1, (int) ((long) (x + 1) * width / w));
                    long s = (long) sum[y1 * stride + x1] - sum[y1 * stride + x0] - sum[y0 * stride + x1]
                            + sum[y0 * stride + x0];
                    out[y * w + x] = (int) Math.round(s / (double) ((x1 - x0) * (y1 - y0)));
                }
            }
            return new Grey(w, h, out);
        }

        /** The integral image: entry (x, y) of a row one longer is the sum of all pixels above and left of it. */
        int[] sums() {
            int stride = width + 1;
            int[] sum = new int[stride * (height + 1)];
            for (int y = 0; y < height; y++) {
                int row = 0;
                for (int x = 0; x < width; x++) {
                    row += pixels[y * width + x];
                    sum[(y + 1) * stride + x + 1] = sum[y * stride + x + 1] + row;
                }
            }
            return sum;
        }

        double[] squareSums() {
            int stride = width + 1;
            double[] sum = new double[stride * (height + 1)];
            for (int y = 0; y < height; y++) {
                double row = 0;
                for (int x = 0; x < width; x++) {
                    int p = pixels[y * width + x];
                    row += p * (double) p;
                    sum[(y + 1) * stride + x + 1] = sum[y * stride + x + 1] + row;
                }
            }
            return sum;
        }
    }
}
