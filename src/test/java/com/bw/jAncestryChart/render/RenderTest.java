package com.bw.jAncestryChart.render;

import com.bw.jAncestryChart.model.MediaReference;
import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.TreeBuilder;
import com.bw.jAncestryChart.layout.TreeLayout;
import com.bw.jAncestryChart.layout.TreeMode;
import com.bw.jAncestryChart.model.Family;
import com.bw.jAncestryChart.model.FamilyTree;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RenderTest {

    @Test
    void rendersAndExportsPng(@TempDir Path dir) throws IOException {
        FamilyTree tree = TestData.sampleTree();
        for (TreeMode mode : TreeMode.values()) {
            String rootId = mode == TreeMode.ANCESTORS ? "I5" : "I2";
            BranchNode root = new TreeBuilder().build(tree.person(rootId).orElseThrow(), mode, 8);
            TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults().withCompactFrom(2))
                    .layout(root, mode);
            Path out = dir.resolve(mode + ".png");
            BufferedImage image = TreeExporter.writePng(layout, new PortraitCache(), 0.5,
                    TreeRenderer.Options.defaults(), out);

            assertTrue(Files.size(out) > 1000);
            assertEquals((int) Math.ceil(layout.bounds().getWidth() * 0.5), image.getWidth());
            Set<Integer> colours = new HashSet<>();
            for (int y = 0; y < image.getHeight(); y += 3) {
                for (int x = 0; x < image.getWidth(); x += 3) {
                    colours.add(image.getRGB(x, y));
                }
            }
            assertTrue(colours.size() > 50, "the picture should contain more than a background");
        }
    }

    @Test
    void anExportHasExactlyTheWidthAskedFor() {
        TreeLayout layout = sampleLayout();
        for (int width : new int[] {400, 999, 2000, 3001}) {
            double scale = TreeExporter.scaleFor(layout, width, 0, 1);
            assertEquals(width, TreeRenderer.imageSize(layout, scale).width, "width " + width);
            assertEquals(width, new TreeRenderer(new PortraitCache())
                    .renderImage(layout, scale, TreeRenderer.Options.defaults()).getWidth(), "width " + width);
        }
    }

    @Test
    void transparentExportsHaveNoBackground() {
        TreeRenderer renderer = new TreeRenderer(new PortraitCache());
        for (LineStyle style : LineStyle.values()) {
            BranchNode root = new TreeBuilder().build(TestData.sampleTree().person("I5").orElseThrow(),
                    TreeMode.ANCESTORS, 8);
            TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(style))
                    .layout(root, TreeMode.ANCESTORS);
            for (boolean fill : new boolean[] {true, false}) {
                TreeRenderer.Options options = new TreeRenderer.Options(true, fill, true, 0.6, 0.35)
                        .withTransparentBackground(true);
                BufferedImage image = renderer.renderImage(layout, 1, options);
                assertTrue(image.getColorModel().hasAlpha(), style + ": an image with transparency");
                assertEquals(0, image.getRGB(0, 0) >>> 24, style + ": the corner is transparent");
                int clear = 0;
                int opaque = 0;
                for (int y = 0; y < image.getHeight(); y += 2) {
                    for (int x = 0; x < image.getWidth(); x += 2) {
                        int alpha = image.getRGB(x, y) >>> 24;
                        clear += alpha == 0 ? 1 : 0;
                        opaque += alpha == 255 ? 1 : 0;
                    }
                }
                assertTrue(clear > opaque, style + (fill ? "" : ", unfilled") + ": mostly background, now clear");
                assertTrue(opaque > 100, style + ": the chart itself is drawn");
            }
        }
        BufferedImage normal = new TreeRenderer(new PortraitCache()).renderImage(sampleLayout(), 1,
                TreeRenderer.Options.defaults());
        assertEquals(255, normal.getRGB(0, 0) >>> 24, "without the option the background is painted");
    }

    @Test
    void tooLargeExportsAreReducedToTheLimit() {
        TreeLayout layout = sampleLayout();
        double max = TreeRenderer.maxScale(layout);
        Dimension largest = TreeRenderer.imageSize(layout, max);
        assertTrue(largest.width <= TreeRenderer.MAX_SIDE && largest.height <= TreeRenderer.MAX_SIDE);
        assertTrue((double) largest.width * largest.height <= TreeRenderer.MAX_PIXELS * 1.001);
        assertTrue(TreeRenderer.imageSize(layout, max * 1.01).width > largest.width, "the limit is reached");
    }

    private static TreeLayout sampleLayout() {
        BranchNode root = new TreeBuilder().build(TestData.sampleTree().person("I5").orElseThrow(),
                TreeMode.ANCESTORS, 8);
        return new GenerationLayout(GenerationLayout.Settings.defaults()).layout(root, TreeMode.ANCESTORS);
    }

    @Test
    void marriageTexts() {
        FamilyTree tree = TestData.sampleTree();
        Family married = family(tree, "F1");
        Family divorced = family(tree, "F2");
        assertEquals("12 Jun 1932", TreeRenderer.marriageNote(married, true));
        assertEquals("1932", TreeRenderer.marriageNote(married, false));
        assertEquals("div.", TreeRenderer.marriageNote(divorced, true));
        assertEquals("", TreeRenderer.marriageNote(family(tree, "F3"), true));
        assertEquals("", TreeRenderer.marriageNote(null, true));
    }

    private static Family family(FamilyTree tree, String id) {
        return tree.families().stream().filter(f -> f.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void cropsAndShrinksPortraits() {
        BufferedImage big = new BufferedImage(1000, 600, BufferedImage.TYPE_INT_RGB);
        BufferedImage cropped = PortraitCache.crop(big, new Rectangle(100, 50, 300, -1));
        assertEquals(300, cropped.getWidth());
        assertEquals(550, cropped.getHeight());
        assertSame(big, PortraitCache.crop(big, null));
        BufferedImage small = PortraitCache.shrink(big, 192);
        assertEquals(192, small.getWidth());
        assertEquals(115, small.getHeight());
    }

    @Test
    void unreadableImagesBecomeNull(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("broken.png");
        Files.writeString(file, "not an image");
        PortraitCache cache = new PortraitCache();
        assertEquals(null, cache.get(new MediaReference(file, null, null)));
        assertEquals(null, cache.get(null));
        Path ok = dir.resolve("ok.png");
        ImageIO.write(new BufferedImage(50, 80, BufferedImage.TYPE_INT_RGB), "png", ok.toFile());
        assertEquals(80, cache.get(new MediaReference(ok, null, null)).getHeight());
    }

    @Test
    void trunkBranchesAreFilledOnlyIfWanted() {
        BranchNode root = new TreeBuilder().build(TestData.fullPedigree(4).person("I1").orElseThrow(),
                TreeMode.ANCESTORS, 4);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults()
                .withLineStyle(com.bw.jAncestryChart.layout.LineStyle.TRUNK)).layout(root, TreeMode.ANCESTORS);
        TreeRenderer renderer = new TreeRenderer(new PortraitCache());
        int filled = woodPixels(renderer.renderImage(layout, 1, new TreeRenderer.Options(true, true, true, 0, 0)));
        int outlined = woodPixels(renderer.renderImage(layout, 1, new TreeRenderer.Options(true, false, true, 0, 0)));
        assertTrue(filled > 1000, "the filled trunk and boughs show wood");
        assertTrue(outlined < filled / 4, "only outlines: hardly any wood");
    }

    @Test
    void withoutBoxesOnlyTheTreeIsDrawn() {
        BranchNode root = new TreeBuilder().build(TestData.fullPedigree(3).person("I1").orElseThrow(),
                TreeMode.ANCESTORS, 3);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults()
                .withLineStyle(com.bw.jAncestryChart.layout.LineStyle.TRUNK)).layout(root, TreeMode.ANCESTORS);
        TreeRenderer renderer = new TreeRenderer(new PortraitCache());
        BufferedImage withBoxes = renderer.renderImage(layout, 1, new TreeRenderer.Options(true, true, true, 0, 0));
        BufferedImage treeOnly = renderer.renderImage(layout, 1, new TreeRenderer.Options(true, true, false, 0, 0));
        assertTrue(pixels(withBoxes, 0x4F7396) > 100, "the men's boxes have blue borders");
        assertEquals(0, pixels(treeOnly, 0x4F7396), "no boxes");
        assertTrue(woodPixels(treeOnly) > woodPixels(withBoxes), "the wood behind the boxes shows");
    }

    @Test
    void shadingAndBarkChangeTheWood() {
        BranchNode root = new TreeBuilder().build(TestData.fullPedigree(3).person("I1").orElseThrow(),
                TreeMode.ANCESTORS, 3);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults()
                .withLineStyle(com.bw.jAncestryChart.layout.LineStyle.TRUNK)).layout(root, TreeMode.ANCESTORS);
        TreeRenderer renderer = new TreeRenderer(new PortraitCache());
        BufferedImage plain = renderer.renderImage(layout, 1, new TreeRenderer.Options(true, true, false, 0, 0));
        BufferedImage shaded = renderer.renderImage(layout, 1, new TreeRenderer.Options(true, true, false, 1, 0));
        BufferedImage bark = renderer.renderImage(layout, 1, new TreeRenderer.Options(true, true, false, 0, 1));
        int plainWood = woodPixels(plain);
        assertTrue(woodPixels(shaded) < plainWood / 2, "shading turns most of the plain wood lighter or darker");
        assertTrue(woodPixels(bark) < plainWood, "bark lines cover some wood");
        assertTrue(woodPixels(bark) > plainWood / 2, "but only lines");
    }

    @Test
    void marriageLinesCanBeMadeWider() {
        // divorced partners stand apart, joined by a gold line
        BranchNode root = new TreeBuilder().build(TestData.families("F1 div: I1 + I2 > I3").person("I1")
                .orElseThrow(), TreeMode.DESCENDANTS, 2);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults()).layout(root, TreeMode.DESCENDANTS);
        TreeRenderer renderer = new TreeRenderer(new PortraitCache());
        TreeRenderer.Options thin = TreeRenderer.Options.defaults().withMarriageLine(1);
        int narrow = pixels(renderer.renderImage(layout, 1, thin), 0xB7862C);
        int wide = pixels(renderer.renderImage(layout, 1, thin.withMarriageLine(6)), 0xB7862C);
        // the seal and the root's box are gold too; the line's visible part (beside the seal) gets 5 px wider
        com.bw.jAncestryChart.layout.Couple couple = layout.couples().get(0);
        double gap = couple.second().x() - couple.second().width() / 2 - couple.first().x() - couple.first().width() / 2;
        double visible = gap - couple.sealWidth();
        assertTrue(visible > 10, "the partners stand apart");
        assertTrue(wide - narrow >= 0.8 * 5 * visible, narrow + " -> " + wide + " for " + visible + " px of line");
        assertEquals(TreeRenderer.Options.MAX_MARRIAGE_LINE, thin.withMarriageLine(99).marriageLine());
        assertEquals(TreeRenderer.Options.DEFAULT_MARRIAGE_LINE, TreeRenderer.Options.defaults().marriageLine());
    }

    /** Pixels of exactly this colour. */
    private static int pixels(BufferedImage image, int rgb) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) & 0xFFFFFF) == rgb) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Pixels close to the wood colour of the branches. */
    private static int woodPixels(BufferedImage image) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                int r = rgb >> 16 & 0xFF;
                int g = rgb >> 8 & 0xFF;
                int b = rgb & 0xFF;
                if (Math.abs(r - 0x8C) < 8 && Math.abs(g - 0x6B) < 8 && Math.abs(b - 0x4A) < 8) {
                    count++;
                }
            }
        }
        return count;
    }
}
