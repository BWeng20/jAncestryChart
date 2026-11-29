package com.bw.jAncestryChart.render;

import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.AffineTransformOp;
import java.awt.image.BufferedImage;

/**
 * How a portrait is shown besides its part: mirrored (left and right swapped) or not, and in its own colours, in
 * black and white or in sepia. Chosen by hand ("Adjust picture"), kept in a project.
 *
 * @param mirrored whether left and right are swapped; parts of a mirrored picture are given in fractions of the
 *                 mirrored picture (as shown)
 * @param tone     the colours
 * @param sepia    how strong the sepia is, from 0 (the picture's own colours) to 1 (all sepia); used for
 *                 {@link Tone#SEPIA} only
 */
public record PortraitLook(boolean mirrored, Tone tone, double sepia) {

    /** The colours a portrait is shown in. */
    public enum Tone {
        /** The picture's own colours. */
        COLOR,
        /** Black and white (shades of grey). */
        BLACK_AND_WHITE,
        /** The brown of old photographs, as strong as {@link PortraitLook#sepia()} says. */
        SEPIA
    }

    /** The sepia offered first. */
    public static final double SEPIA = 0.8;
    /** As the picture is. */
    public static final PortraitLook PLAIN = new PortraitLook(false, Tone.COLOR, SEPIA);

    public PortraitLook {
        tone = tone == null ? Tone.COLOR : tone;
        sepia = Double.isNaN(sepia) ? SEPIA : Math.max(0, Math.min(1, sepia));
    }

    /** Whether the picture is shown as it is. */
    public boolean plain() {
        return !mirrored && tone == Tone.COLOR;
    }

    /** This look, mirrored or not. */
    public PortraitLook withMirrored(boolean mirrored) {
        return new PortraitLook(mirrored, tone, sepia);
    }

    /** This look in other colours. */
    public PortraitLook withTone(Tone tone, double sepia) {
        return new PortraitLook(mirrored, tone, sepia);
    }

    /** {@code part} (in fractions of a picture) of the picture with left and right swapped. */
    public static Rectangle2D mirror(Rectangle2D part) {
        return new Rectangle2D.Double(1 - part.getX() - part.getWidth(), part.getY(), part.getWidth(),
                part.getHeight());
    }

    /** {@code image} with left and right swapped. */
    public static BufferedImage mirror(BufferedImage image) {
        AffineTransform flip = AffineTransform.getScaleInstance(-1, 1);
        flip.translate(-image.getWidth(), 0);
        BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        return new AffineTransformOp(flip, AffineTransformOp.TYPE_NEAREST_NEIGHBOR).filter(image, out);
    }

    /** {@code image} in this look's colours (a new image; {@code image} itself for {@link Tone#COLOR}). */
    public BufferedImage toned(BufferedImage image) {
        if (tone == Tone.COLOR) {
            return image;
        }
        int w = image.getWidth();
        int h = image.getHeight();
        int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
        double k = tone == Tone.SEPIA ? sepia : 0;
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            int a = p >>> 24;
            int r = (p >> 16) & 0xff;
            int g = (p >> 8) & 0xff;
            int b = p & 0xff;
            if (tone == Tone.BLACK_AND_WHITE) {
                int y = clamp(0.299 * r + 0.587 * g + 0.114 * b);
                pixels[i] = a << 24 | y << 16 | y << 8 | y;
            } else {
                // the usual sepia matrix, mixed with the picture's own colours
                double sr = 0.393 * r + 0.769 * g + 0.189 * b;
                double sg = 0.349 * r + 0.686 * g + 0.168 * b;
                double sb = 0.272 * r + 0.534 * g + 0.131 * b;
                pixels[i] = a << 24 | clamp(r + k * (sr - r)) << 16 | clamp(g + k * (sg - g)) << 8
                        | clamp(b + k * (sb - b));
            }
        }
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, pixels, 0, w);
        return out;
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }
}
