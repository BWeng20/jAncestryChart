package com.bw.jAncestryChart.render;

import com.bw.jAncestryChart.layout.TreeLayout;

import javax.imageio.ImageIO;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes a rendered chart to a PNG file. */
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
        BufferedImage image = new TreeRenderer(portraits)
                .renderImage(layout, scale, options);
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
