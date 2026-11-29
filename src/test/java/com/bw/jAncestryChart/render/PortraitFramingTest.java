package com.bw.jAncestryChart.render;

import com.bw.jAncestryChart.layout.LabelGeometry;
import com.bw.jAncestryChart.model.MediaReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each portrait is measured: cut to the oval around its face, so that all faces look alike. */
class PortraitFramingTest {

    private static final double OVAL = LabelGeometry.PORTRAIT_WIDTH / LabelGeometry.PORTRAIT_HEIGHT;

    /** A picture of {@code w} &times; {@code h} with a simple face whose head is {@code head} wide at x, y. */
    private static BufferedImage drawnFace(int w, int h, double x, double y, double head) {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xc8d0d8));
        g.fillRect(0, 0, w, h);
        double fh = head * 1.3;
        g.setColor(new Color(0x405060));
        g.fill(new Ellipse2D.Double(x - head * 0.6, y + fh * 1.15, head * 2.2, fh));
        g.setColor(new Color(0x5a4030));
        g.fill(new Ellipse2D.Double(x - head * 0.08, y - fh * 0.08, head * 1.16, fh * 0.7));
        g.setColor(new Color(0xd8b090));
        g.fill(new Ellipse2D.Double(x, y + fh * 0.12, head, fh * 0.88));
        g.setColor(new Color(0x6a5040));
        g.fill(new Rectangle2D.Double(x + head * 0.18, y + fh * 0.36, head * 0.22, fh * 0.04));
        g.fill(new Rectangle2D.Double(x + head * 0.60, y + fh * 0.36, head * 0.22, fh * 0.04));
        g.setColor(new Color(0x302820));
        g.fill(new Ellipse2D.Double(x + head * 0.22, y + fh * 0.43, head * 0.16, fh * 0.07));
        g.fill(new Ellipse2D.Double(x + head * 0.62, y + fh * 0.43, head * 0.16, fh * 0.07));
        g.setColor(new Color(0xb08870));
        g.fill(new Ellipse2D.Double(x + head * 0.42, y + fh * 0.62, head * 0.16, fh * 0.06));
        g.setColor(new Color(0x904040));
        g.fill(new Ellipse2D.Double(x + head * 0.32, y + fh * 0.76, head * 0.36, fh * 0.06));
        g.dispose();
        float[] blur = new float[25];
        Arrays.fill(blur, 1 / 25f);
        return new ConvolveOp(new Kernel(5, 5, blur), ConvolveOp.EDGE_NO_OP, null).filter(image, null);
    }

    @Test
    void theFaceIsFoundWhereverItIs() {
        double[][] heads = {{90, 120, 120}, {260, 60, 70}, {40, 90, 190}};
        for (double[] head : heads) {
            BufferedImage image = drawnFace(420, 400, head[0], head[1], head[2]);
            Rectangle2D face = FaceFinder.find(image).orElseThrow(() -> new AssertionError(Arrays.toString(head)));
            double cx = head[0] + head[2] / 2;
            double cy = head[1] + head[2] * 1.3 * 0.55;
            assertEquals(cx, face.getCenterX(), head[2] * 0.15, "across " + face);
            assertEquals(cy, face.getCenterY(), head[2] * 0.25, "down " + face);
            assertEquals(head[2], face.getWidth(), head[2] * 0.4, "size " + face);
        }
    }

    @Test
    void noFaceWhereThereIsNone() {
        BufferedImage image = new BufferedImage(300, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(0x204060), 300, 400, new Color(0xe0d0b0)));
        g.fillRect(0, 0, 300, 400);
        g.setColor(new Color(0x806040));
        g.fill(new Ellipse2D.Double(40, 60, 120, 90));
        g.fillRect(180, 200, 80, 150);
        g.dispose();
        assertTrue(FaceFinder.find(image).isEmpty());
        assertNull(PortraitCache.facePart(image), "a picture without a face is shown whole");
    }

    @Test
    void theFaceTakesHalfTheOvalAtTheSameHeight() {
        Rectangle part = PortraitCache.frame(1000, 1000, new Rectangle2D.Double(400, 300, 100, 100),
                PortraitCache.FACE_SHARE, PortraitCache.FACE_LEVEL);
        assertEquals(100 / PortraitCache.FACE_SHARE, part.width, 1);
        assertEquals(OVAL, part.width / (double) part.height, 0.01, "as tall as the oval");
        assertEquals(450, part.getCenterX(), 1, "the face in the middle");
        assertEquals(PortraitCache.FACE_LEVEL, (350 - part.y) / (double) part.height, 0.01);
    }

    @Test
    void aPictureCutCloseShowsItsFaceLargerButStaysInside() {
        // the face nearly fills the picture: the part is as large as the picture allows
        Rectangle close = PortraitCache.frame(300, 320, new Rectangle2D.Double(30, 60, 240, 240), 0.5, 0.47);
        assertEquals(320, close.height);
        assertEquals(OVAL, close.width / (double) close.height, 0.01);
        assertTrue(close.x >= 0 && close.y == 0 && close.x + close.width <= 300, close.toString());
        // a face at the edge: the part is moved into the picture
        Rectangle edge = PortraitCache.frame(1000, 1000, new Rectangle2D.Double(0, 950, 40, 40), 0.5, 0.47);
        assertEquals(0, edge.x);
        assertEquals(1000, edge.y + edge.height);
    }

    @Test
    void portraitsAreCutAroundTheirFace(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("face.png");
        ImageIO.write(drawnFace(600, 400, 300, 80, 110), "png", file.toFile());
        PortraitCache cache = new PortraitCache();
        BufferedImage framed = cache.get(new MediaReference(file, null));
        assertEquals(OVAL, framed.getWidth() / (double) framed.getHeight(), 0.02, "cut to the oval");
    }

    @Test
    void theWholePictureIsWhatTheOvalShowsOfIt() {
        Rectangle2D tall = PortraitCache.wholePart(100, 200);
        double ph = 0.5 / OVAL;
        assertEquals(0, tall.getX(), 1e-9);
        assertEquals(1, tall.getWidth(), 1e-9);
        assertEquals(ph, tall.getHeight(), 1e-9);
        assertEquals((1 - ph) * TreeRenderer.PORTRAIT_TOP, tall.getY(), 1e-9, "near the top");
        Rectangle2D wide = PortraitCache.wholePart(300, 100);
        assertEquals(OVAL / 3, wide.getWidth(), 1e-9);
        assertEquals(0.5, wide.getCenterX(), 1e-9, "in the middle across");
        assertEquals(1, wide.getHeight(), 1e-9);
    }

    @Test
    void aPartIsCutAlsoBeyondThePicture() {
        BufferedImage picture = new BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 400, 200);
        g.dispose();
        BufferedImage half = PortraitCache.cut(picture, new Rectangle2D.Double(0.25, 0.25, 0.5, 0.5), 1000);
        assertEquals(200, half.getWidth());
        assertEquals(100, half.getHeight());
        // the right half of this part is beyond the picture: transparent there
        BufferedImage beyond = PortraitCache.cut(picture, new Rectangle2D.Double(0.5, 0, 1, 1), 1000);
        assertEquals(400, beyond.getWidth());
        assertEquals(0xff, beyond.getRGB(100, 100) >>> 24);
        assertEquals(0, beyond.getRGB(300, 100) >>> 24);
        assertEquals(192, PortraitCache.cut(picture, new Rectangle2D.Double(0, 0, 1, 1), 192).getWidth(),
                "no larger than wanted");
    }

    @Test
    void aPartChosenByHandIsShownUntilTheFileIsOpenedAgain(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("face.png");
        ImageIO.write(drawnFace(600, 400, 300, 80, 110), "png", file.toFile());
        MediaReference ref = new MediaReference(file, null);
        PortraitCache cache = new PortraitCache();
        BufferedImage automatic = cache.get(ref);
        Rectangle2D auto = cache.automaticPart(ref);
        assertEquals(auto, cache.part(ref));
        assertFalse(cache.isChosen(ref));

        BufferedImage picture = PortraitCache.picture(ref);
        assertEquals(600, picture.getWidth());
        // the left half of the picture, as tall as the oval
        double h = 1;
        double w = h * OVAL * 400 / 600;
        Rectangle2D left = new Rectangle2D.Double(0, 0, w, h);
        cache.choose(ref, picture, left, PortraitLook.PLAIN);
        assertTrue(cache.isChosen(ref));
        assertEquals(left, cache.part(ref));
        assertEquals(auto, cache.automaticPart(ref), "the automatic part stays known");
        BufferedImage chosen = cache.get(ref);
        assertTrue(chosen != automatic);
        assertEquals(OVAL, chosen.getWidth() / (double) chosen.getHeight(), 0.02);
        assertEquals(192, chosen.getHeight());

        // choosing the automatic part again is no choice by hand
        cache.choose(ref, picture, auto, PortraitLook.PLAIN);
        assertFalse(cache.isChosen(ref));
        cache.choose(ref, picture, left, PortraitLook.PLAIN);
        // another file (or the same again) is opened
        cache.clear();
        assertFalse(cache.isChosen(ref));
        assertEquals(auto, cache.part(ref));
    }

    @Test
    void aPictureCanBeMirroredAndToned(@TempDir Path dir) throws IOException {
        // red on the left, blue on the right
        BufferedImage picture = new BufferedImage(300, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 150, 400);
        g.setColor(Color.BLUE);
        g.fillRect(150, 0, 150, 400);
        g.dispose();
        Path file = dir.resolve("halves.png");
        ImageIO.write(picture, "png", file.toFile());
        MediaReference ref = new MediaReference(file, null);
        PortraitCache cache = new PortraitCache();
        Rectangle2D whole = cache.automaticPart(ref);
        assertEquals(PortraitLook.PLAIN, cache.look(ref));

        PortraitLook mirrored = PortraitLook.PLAIN.withMirrored(true);
        cache.choose(ref, picture, PortraitLook.mirror(whole), mirrored);
        assertFalse(cache.isChosen(ref), "the automatic part of the mirrored picture");
        assertEquals(mirrored, cache.look(ref));
        BufferedImage shown = cache.get(ref);
        assertEquals(Color.BLUE.getRGB(), shown.getRGB(2, shown.getHeight() / 2), "blue on the left now");
        assertEquals(Color.RED.getRGB(), shown.getRGB(shown.getWidth() - 3, shown.getHeight() / 2));
        // a part of the mirrored picture: its left quarter is the blue right quarter of the picture
        Rectangle2D quarter = new Rectangle2D.Double(0, 0, 0.25, 0.25);
        cache.choose(ref, picture, quarter, mirrored);
        assertEquals(quarter, cache.part(ref));
        BufferedImage cut = cache.get(ref);
        assertEquals(Color.BLUE.getRGB(), cut.getRGB(cut.getWidth() / 2, cut.getHeight() / 2));

        cache.choose(ref, picture, null, PortraitLook.PLAIN.withTone(PortraitLook.Tone.BLACK_AND_WHITE, 0));
        BufferedImage grey = cache.get(ref);
        int p = grey.getRGB(2, grey.getHeight() / 2);
        assertEquals((p >> 16) & 0xff, p & 0xff, "red becomes grey");
        assertEquals((p >> 8) & 0xff, p & 0xff);
        assertEquals(1, cache.chosenLooks().size());
        cache.choose(ref, picture, null, PortraitLook.PLAIN);
        assertTrue(cache.chosenLooks().isEmpty(), "plain again: nothing chosen");
    }
}
