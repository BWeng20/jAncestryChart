package com.bw.jAncestryChart.render;

import com.bw.jAncestryChart.layout.TreeLayout;

import javax.imageio.ImageIO;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Writes a rendered chart to a PNG file, or to two: the tree and the boxes. */
public final class TreeExporter {

    private TreeExporter() {
    }

    /**
     * The scale that makes the chart {@code width} and/or {@code height} pixels large (0 = unset; if both
     * are given the chart is fitted into that box, keeping its proportions). With neither, {@code fallback}.
     */
    public static double scaleFor(TreeLayout layout, int width, int height, double fallback) {
        Rectangle2D b = layout.bounds();
        double s = Double.MAX_VALUE;
        if (width > 0) {
            s = Math.min(s, width / b.getWidth());
        }
        if (height > 0) {
            s = Math.min(s, height / b.getHeight());
        }
        return s == Double.MAX_VALUE ? fallback : s;
    }

    /** Renders {@code layout} at the given scale and writes it to {@code target}; returns the image. */
    public static BufferedImage writePng(TreeLayout layout, PortraitCache portraits, double scale,
                                         TreeRenderer.Options options,
                                         Path target) throws IOException {
        return write(new TreeRenderer(portraits).renderImage(layout, scale, options), target);
    }

    /**
     * Renders {@code layout} in two layers and writes them next to {@code target}: the tree (wood, roots, leaves) to
     * {@link #treeFile} and the boxes, marriage seals and lines on a transparent background to {@link #boxesFile}.
     * Both images are equally large, so laid one over the other they give the whole chart. Returns the tree's image.
     */
    public static BufferedImage writeLayers(TreeLayout layout, PortraitCache portraits, double scale,
                                            TreeRenderer.Options options, Path target) throws IOException {
        TreeRenderer renderer = new TreeRenderer(portraits);
        BufferedImage tree = write(renderer.renderImage(layout, scale, options, TreeRenderer.Layer.TREE),
                treeFile(target));
        write(renderer.renderImage(layout, scale, options, TreeRenderer.Layer.BOXES), boxesFile(target));
        return tree;
    }

    /** The file of the tree layer for the export to {@code target}: {@code name-tree.png} beside it. */
    public static Path treeFile(Path target) {
        return layerFile(target, "tree");
    }

    /** The file of the boxes layer for the export to {@code target}: {@code name-boxes.png} beside it. */
    public static Path boxesFile(Path target) {
        return layerFile(target, "boxes");
    }

    private static Path layerFile(Path target, String layer) {
        String name = target.getFileName().toString();
        String base = name.toLowerCase(Locale.ROOT).endsWith(".png") ? name.substring(0, name.length() - 4) : name;
        return target.resolveSibling(base + "-" + layer + ".png");
    }

    private static BufferedImage write(BufferedImage image, Path target) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        if (!ImageIO.write(image, "png", target.toFile())) {
            throw new IOException("No PNG writer available");
        }
        return image;
    }
}
