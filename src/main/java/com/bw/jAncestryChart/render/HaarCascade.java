package com.bw.jAncestryChart.render;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * A boosted cascade of Haar features in the XML format of OpenCV ({@code opencv-cascade-classifier}, stage type
 * {@code BOOST}, feature type {@code HAAR}, without tilted features), e.g. its frontal face cascades. It tells whether
 * a window of {@link #width()} &times; {@link #height()} pixels of a grey image shows what it was trained on; the
 * search over places and sizes is {@link FaceFinder}'s.
 */
final class HaarCascade {

    /** A window whose brightness hardly varies (standard deviation up to this, of 255) shows nothing. */
    private static final double FLAT = 10;

    private final int width;
    private final int height;
    private final Stage[] stages;
    private final Feature[] features;

    private HaarCascade(int width, int height, Stage[] stages, Feature[] features) {
        this.width = width;
        this.height = height;
        this.stages = stages;
        this.features = features;
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    /** Reads a cascade (the stream is closed). */
    static HaarCascade read(InputStream in) throws IOException {
        try (in) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setExpandEntityReferences(false);
            Document doc = factory.newDocumentBuilder().parse(in);
            Element cascade = child(doc.getDocumentElement(), "cascade");
            if (!"BOOST".equals(text(cascade, "stageType")) || !"HAAR".equals(text(cascade, "featureType"))) {
                throw new IOException("not a boosted Haar cascade");
            }
            List<Feature> features = new ArrayList<>();
            for (Element f : items(child(cascade, "features"))) {
                if (child(f, "tilted") != null && Integer.parseInt(text(f, "tilted")) != 0) {
                    throw new IOException("tilted features are not supported");
                }
                List<double[]> rects = new ArrayList<>();
                for (Element r : items(child(f, "rects"))) {
                    rects.add(numbers(r.getTextContent()));
                }
                features.add(new Feature(rects));
            }
            List<Stage> stages = new ArrayList<>();
            for (Element s : items(child(cascade, "stages"))) {
                List<Tree> trees = new ArrayList<>();
                for (Element w : items(child(s, "weakClassifiers"))) {
                    trees.add(new Tree(numbers(text(w, "internalNodes")), numbers(text(w, "leafValues"))));
                }
                stages.add(new Stage(Double.parseDouble(text(s, "stageThreshold").trim()), trees.toArray(Tree[]::new)));
            }
            return new HaarCascade(Integer.parseInt(text(cascade, "width").trim()),
                    Integer.parseInt(text(cascade, "height").trim()), stages.toArray(Stage[]::new),
                    features.toArray(Feature[]::new));
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("cannot read the cascade: " + e.getMessage(), e);
        }
    }

    /**
     * Whether the window at {@code x}, {@code y} passes all stages; {@code sum} and {@code squares} are the integral
     * image and the integral of the squares, {@code stride} entries a row (one more than the image is wide).
     */
    boolean detects(int[] sum, double[] squares, int stride, int x, int y) {
        // the window's brightness is evened out by its standard deviation (without its outermost pixels)
        int nx = x + 1;
        int ny = y + 1;
        int nw = width - 2;
        int nh = height - 2;
        double area = nw * (double) nh;
        double s = box(sum, stride, nx, ny, nw, nh);
        double q = box(squares, stride, nx, ny, nw, nh);
        double spread = area * q - s * s;
        if (spread <= 0) {
            return false;
        }
        double norm = 1 / Math.sqrt(spread);
        if (area * norm >= 1 / FLAT) {
            return false;
        }
        for (Stage stage : stages) {
            double total = 0;
            for (Tree tree : stage.trees) {
                total += tree.value(features, sum, stride, x, y, norm);
            }
            if (total < stage.threshold) {
                return false;
            }
        }
        return true;
    }

    private static double box(int[] sum, int stride, int x, int y, int w, int h) {
        int a = y * stride + x;
        int b = (y + h) * stride + x;
        return sum[b + w] - sum[b] - sum[a + w] + sum[a];
    }

    private static double box(double[] sum, int stride, int x, int y, int w, int h) {
        int a = y * stride + x;
        int b = (y + h) * stride + x;
        return sum[b + w] - sum[b] - sum[a + w] + sum[a];
    }

    private record Stage(double threshold, Tree[] trees) {
    }

    /** A weighted sum of rectangles (x, y, width, height, weight) of the window. */
    private static final class Feature {
        private final int[] rects;
        private final double[] weights;

        Feature(List<double[]> rects) {
            this.rects = new int[rects.size() * 4];
            this.weights = new double[rects.size()];
            for (int i = 0; i < rects.size(); i++) {
                double[] r = rects.get(i);
                for (int k = 0; k < 4; k++) {
                    this.rects[i * 4 + k] = (int) r[k];
                }
                weights[i] = r[4];
            }
        }

        double value(int[] sum, int stride, int x, int y) {
            double v = 0;
            for (int i = 0; i < weights.length; i++) {
                v += weights[i] * box(sum, stride, x + rects[i * 4], y + rects[i * 4 + 1], rects[i * 4 + 2],
                        rects[i * 4 + 3]);
            }
            return v;
        }
    }

    /**
     * A small decision tree: nodes of (left, right, feature, threshold); a child above 0 is another node, one at or
     * below 0 the leaf {@code -child}.
     */
    private record Tree(double[] nodes, double[] leaves) {
        double value(Feature[] features, int[] sum, int stride, int x, int y, double norm) {
            int node = 0;
            while (true) {
                int at = node * 4;
                double v = features[(int) nodes[at + 2]].value(sum, stride, x, y) * norm;
                int next = (int) (v < nodes[at + 3] ? nodes[at] : nodes[at + 1]);
                if (next <= 0) {
                    return leaves[-next];
                }
                node = next;
            }
        }
    }

    // ---------------------------------------------------------------- XML

    private static Element child(Element parent, String name) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && e.getTagName().equals(name)) {
                return e;
            }
        }
        return null;
    }

    private static String text(Element parent, String name) {
        Element e = child(parent, name);
        if (e == null) {
            throw new IllegalArgumentException("no " + name);
        }
        return e.getTextContent();
    }

    private static List<Element> items(Element parent) {
        List<Element> items = new ArrayList<>();
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e) {
                items.add(e);
            }
        }
        return items;
    }

    private static double[] numbers(String text) {
        String[] parts = text.trim().split("\\s+");
        double[] values = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            values[i] = Double.parseDouble(parts[i]);
        }
        return values;
    }
}
