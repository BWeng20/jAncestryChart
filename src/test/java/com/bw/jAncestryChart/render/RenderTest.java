package com.bw.jAncestryChart.render;

import com.bw.jAncestryChart.model.MediaReference;
import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.LabelGeometry;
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
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void shrinksPortraits() {
        BufferedImage big = new BufferedImage(1000, 600, BufferedImage.TYPE_INT_RGB);
        BufferedImage small = PortraitCache.shrink(big, 192);
        assertEquals(192, small.getWidth());
        assertEquals(115, small.getHeight());
    }

    @Test
    void unreadableImagesBecomeNull(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("broken.png");
        Files.writeString(file, "not an image");
        PortraitCache cache = new PortraitCache();
        assertEquals(null, cache.get(new MediaReference(file, null)));
        assertEquals(null, cache.get(null));
        Path ok = dir.resolve("ok.png");
        ImageIO.write(new BufferedImage(50, 80, BufferedImage.TYPE_INT_RGB), "png", ok.toFile());
        assertEquals(80, cache.get(new MediaReference(ok, null)).getHeight());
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
        // (only the pixels wholly covered by a border count: leaves behind it change the others)
        assertTrue(pixels(withBoxes, 0x4F7396) > 50, "the men's boxes have blue borders");
        assertEquals(0, pixels(treeOnly, 0x4F7396), "no boxes");
        assertTrue(woodPixels(treeOnly) > woodPixels(withBoxes), "the wood behind the boxes shows");
    }

    @Test
    void theTreeAndTheBoxesCanBeExportedApart(@TempDir Path dir) throws IOException {
        BranchNode root = new TreeBuilder().build(TestData.fullPedigree(3).person("I1").orElseThrow(),
                TreeMode.ANCESTORS, 3);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults()
                .withLineStyle(LineStyle.TRUNK)).layout(root, TreeMode.ANCESTORS);
        TreeRenderer.Options options = new TreeRenderer.Options(true, true, true, 0, 0);
        Path target = dir.resolve("chart.png");
        BufferedImage returned = TreeExporter.writeLayers(layout, new PortraitCache(), 1, options, target);
        assertEquals(dir.resolve("chart-tree.png"), TreeExporter.treeFile(target));
        assertEquals(dir.resolve("chart-boxes.png"), TreeExporter.boxesFile(target));
        assertTrue(Files.notExists(target), "only the two layers");
        BufferedImage tree = ImageIO.read(TreeExporter.treeFile(target).toFile());
        BufferedImage boxes = ImageIO.read(TreeExporter.boxesFile(target).toFile());
        BufferedImage whole = new TreeRenderer(new PortraitCache()).renderImage(layout, 1, options);
        assertEquals(whole.getWidth(), tree.getWidth(), "equally large");
        assertEquals(whole.getHeight(), tree.getHeight());
        assertEquals(whole.getWidth(), boxes.getWidth());
        assertEquals(whole.getHeight(), boxes.getHeight());
        assertEquals(tree.getWidth(), returned.getWidth());

        assertEquals(0, pixels(tree, 0x4F7396), "no boxes in the tree");
        assertTrue(woodPixels(tree) > woodPixels(whole), "the wood behind the boxes is there");
        assertTrue(pixels(boxes, 0x4F7396) > 50, "the men's boxes have blue borders");
        assertEquals(0, woodPixels(boxes), "no wood with the boxes");
        assertTrue(boxes.getColorModel().hasAlpha());
        assertEquals(0, boxes.getRGB(0, 0) >>> 24, "the boxes lie on nothing");

        // laid one over the other, they give the whole chart
        BufferedImage laid = new BufferedImage(tree.getWidth(), tree.getHeight(), BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = laid.createGraphics();
        g.drawImage(tree, 0, 0, null);
        g.drawImage(boxes, 0, 0, null);
        g.dispose();
        int differing = 0;
        for (int y = 0; y < laid.getHeight(); y++) {
            for (int x = 0; x < laid.getWidth(); x++) {
                int a = laid.getRGB(x, y);
                int b = whole.getRGB(x, y);
                int d = Math.max(Math.abs(((a >> 16) & 0xff) - ((b >> 16) & 0xff)),
                        Math.max(Math.abs(((a >> 8) & 0xff) - ((b >> 8) & 0xff)), Math.abs((a & 0xff) - (b & 0xff))));
                if (d > 8) {
                    differing++;
                }
            }
        }
        assertTrue(differing < laid.getWidth() * laid.getHeight() / 1000, differing + " pixels differ");
    }

    @Test
    void theBoxesBelowAreAsWideAsTheirText() {
        // I1 with parents I2 and I3; below: children I7 (with I9) and I8, grandchild I10
        FamilyTree tree = TestData.families("F1: I2 + I3 > I1", "F2: I1 + I6 > I7 I8", "F3: I7 + I9 > I10");
        com.bw.jAncestryChart.model.Person root = tree.person("I1").orElseThrow();
        TreeBuilder builder = new TreeBuilder();
        TreeRenderer.Options options = TreeRenderer.Options.defaults();
        java.util.function.Function<com.bw.jAncestryChart.model.Person, LabelGeometry.TextWidth> measure =
                TreeRenderer.textWidth(options);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK))
                .withTextWidth(measure)
                .layout(builder.build(root, TreeMode.ANCESTORS, 1), TreeMode.ANCESTORS,
                        builder.buildOpposite(root, TreeMode.ANCESTORS, 2));
        java.util.Map<String, BranchNode> byId = new java.util.HashMap<>();
        layout.nodes().forEach(n -> byId.put(n.person().id(), n));
        for (String id : java.util.List.of("I7", "I8", "I9", "I10")) {
            BranchNode n = byId.get(id);
            assertTrue(n.width() < LabelGeometry.WIDTH, id + ": short text, narrower box");
            LabelGeometry.TextWidth text = measure.apply(n.person());
            assertTrue(n.width() >= Math.max(text.names(), text.dates()) + LabelGeometry.TEXT_ROOM, id + ": the text fits");
        }
        // the dates of I7 and I9 (no portraits: centred) end before the seal between them on their lower edge
        com.bw.jAncestryChart.layout.Couple seal = layout.couples().stream()
                .filter(c -> c.glued() && c.first().person().id().matches("I7|I9")).findFirst().orElseThrow();
        BranchNode left = seal.first();
        BranchNode right = seal.second();
        assertTrue(left.x() + measure.apply(left.person()).dates() / 2 <= seal.x() - seal.sealWidth() / 2,
                "the dates of the left one end before the seal");
        assertTrue(right.x() - measure.apply(right.person()).dates() / 2 >= seal.x() + seal.sealWidth() / 2,
                "the dates of the right one start after it");
        // each box on its own: a longer text makes only its own box wider
        TreeLayout longer = new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK))
                .withTextWidth(p -> new LabelGeometry.TextWidth(p.id().equals("I8") ? 100 : 30, 30))
                .layout(builder.build(root, TreeMode.ANCESTORS, 1), TreeMode.ANCESTORS,
                        builder.buildOpposite(root, TreeMode.ANCESTORS, 2));
        java.util.Map<String, Double> widths = new java.util.HashMap<>();
        longer.nodes().forEach(n -> widths.put(n.person().id(), n.width()));
        assertEquals(LabelGeometry.TEXT_ROOM + 106, widths.get("I8"), 1e-9);
        assertTrue(widths.get("I7") < widths.get("I8") - 40, "I7 keeps its own width: " + widths.get("I7"));
        assertEquals(widths.get("I7"), widths.get("I9"), 1e-9, "the same text width, the same box");
        assertEquals(LabelGeometry.WIDTH, byId.get("I2").width(), 1e-9,
                "the chart's own boxes as they were");
        for (String a : java.util.List.of("I7", "I8", "I9")) {
            for (String b : java.util.List.of("I7", "I8", "I9")) {
                BranchNode m = byId.get(a);
                BranchNode n = byId.get(b);
                assertTrue(m == n || Math.abs(m.x() - n.x()) >= (m.width() + n.width()) / 2 - 1e-6,
                        a + " and " + b + " do not overlap");
            }
        }
        // larger fonts: wider boxes
        TreeRenderer.Options large = options.withFonts(new TextFont(16, FontStyle.NORMAL),
                new TextFont(22, FontStyle.BOLD), TextFont.DATES);
        assertTrue(TreeRenderer.textWidth(large).apply(root).names() > measure.apply(root).names());
    }

    @Test
    void theCornersOfTheBoxesAreAsRoundAsSet() {
        TreeLayout layout = sampleLayout();
        TreeRenderer renderer = new TreeRenderer(new PortraitCache());
        TreeRenderer.Options options = TreeRenderer.Options.defaults();
        assertEquals(TreeRenderer.Options.DEFAULT_CORNER_RADIUS, options.cornerRadius());
        BranchNode box = layout.nodes().stream().filter(n -> !n.isRoot() && !n.isNarrow()).findFirst().orElseThrow();
        // a pixel just inside the top left corner: background with round corners, the box with square ones
        Dimension size = TreeRenderer.imageSize(layout, 1);
        int x = (int) Math.ceil(box.x() - box.width() / 2 - layout.bounds().getX()) + 1;
        int y = (int) Math.ceil(box.y() - box.height() / 2 - layout.bounds().getY()) + 1;
        assertTrue(x >= 0 && y >= 0 && x < size.width && y < size.height);
        int background = renderer.renderImage(layout, 1, options, TreeRenderer.Layer.TREE).getRGB(x, y);
        assertEquals(background, renderer.renderImage(layout, 1, options).getRGB(x, y), "rounded off");
        assertTrue(background != renderer.renderImage(layout, 1, options.withCornerRadius(0)).getRGB(x, y),
                "a square corner");
    }

    @Test
    void aBoxCanHaveDistancesOfItsOwn() {
        FamilyTree tree = TestData.families("F1: I2 + I3 > I1");
        com.bw.jAncestryChart.model.Person root = tree.person("I1").orElseThrow();
        BranchNode nodes = new TreeBuilder().build(root, TreeMode.ANCESTORS, 2);
        TreeLayout usual = new GenerationLayout(GenerationLayout.Settings.defaults()).layout(nodes, TreeMode.ANCESTORS);
        com.bw.jAncestryChart.layout.BoxSpacing own = new com.bw.jAncestryChart.layout.BoxSpacing(10, 9, 40);
        TreeLayout wider = new GenerationLayout(GenerationLayout.Settings.defaults())
                .withBoxSpacings(p -> p.id().equals("I2") ? own : null)
                .layout(new TreeBuilder().build(root, TreeMode.ANCESTORS, 2), TreeMode.ANCESTORS);
        java.util.function.BiFunction<TreeLayout, String, BranchNode> node = (l, id) -> l.nodes().stream()
                .filter(n -> n.person().id().equals(id)).findFirst().orElseThrow();
        // no portrait: usually 10 on either side; 30 more on the right makes the box 30 wider
        assertEquals(node.apply(usual, "I2").width() + 30, node.apply(wider, "I2").width(), 1e-9);
        assertEquals(own, node.apply(wider, "I2").spacing());
        assertEquals(node.apply(usual, "I3").width(), node.apply(wider, "I3").width(), 1e-9, "the others as they were");
        new TreeRenderer(new PortraitCache()).renderImage(wider, 1, TreeRenderer.Options.defaults());
    }

    @Test
    void inTheLineStylesTheLinesGoWithTheBoxes() {
        TreeLayout layout = sampleLayout();
        TreeRenderer renderer = new TreeRenderer(new PortraitCache());
        TreeRenderer.Options options = TreeRenderer.Options.defaults();
        BufferedImage tree = renderer.renderImage(layout, 1, options, TreeRenderer.Layer.TREE);
        int background = tree.getRGB(0, 0);
        for (int y = 0; y < tree.getHeight(); y += 2) {
            for (int x = 0; x < tree.getWidth(); x += 2) {
                assertEquals(background, tree.getRGB(x, y), "nothing but the background at " + x + "," + y);
            }
        }
    }

    @Test
    void eitherTheSurnamesOrTheGivenNamesAreShownLarge() {
        for (int compactFrom : new int[] {1, 4}) {          // narrow and wide boxes
            BranchNode root = new TreeBuilder().build(TestData.fullPedigree(2).person("I1").orElseThrow(),
                    TreeMode.ANCESTORS, 2);
            TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults()
                    .withCompactFrom(compactFrom)).layout(root, TreeMode.ANCESTORS);
            TreeRenderer renderer = new TreeRenderer(new PortraitCache());
            TreeRenderer.Options surname = new TreeRenderer.Options(true, true, true, 0, 0);
            BufferedImage a = renderer.renderImage(layout, 1, surname);
            BufferedImage b = renderer.renderImage(layout, 1, surname.withNameEmphasis(NameEmphasis.GIVEN));
            assertEquals(NameEmphasis.SURNAME, surname.emphasis(), "the surnames by default");
            int differing = 0;
            for (int y = 0; y < a.getHeight(); y++) {
                for (int x = 0; x < a.getWidth(); x++) {
                    differing += a.getRGB(x, y) != b.getRGB(x, y) ? 1 : 0;
                }
            }
            assertTrue(differing > 200, "the names are drawn differently (compact from " + compactFrom + ")");
        }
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

    @Test
    void inAFanTheMarriageLineJoinsPartnersStandingApart() {
        // the father's line ends with his parents, the mother's goes on: on the rings partners stand apart
        java.util.List<String> families = new java.util.ArrayList<>(java.util.List.of("F1: I2 + I3 > I1",
                "F2: I4 + I5 > I2"));
        for (int i = 3; i < 32; i++) {
            // with full marriage dates: wide seals, which need much room between partners
            families.add("F" + i + " m=12_MAR_" + (1900 - 25 * Integer.numberOfTrailingZeros(Integer.highestOneBit(i)))
                    + ": I" + 2 * i + " + I" + (2 * i + 1) + " > I" + i);
        }
        BranchNode root = new TreeBuilder().build(TestData.families(families.toArray(String[]::new))
                .person("I1").orElseThrow(), TreeMode.ANCESTORS, 5);
        // one-line seals: wide with a full date
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK)
                .withShape(com.bw.jAncestryChart.layout.ChartShape.FAN)
                .withSeal(com.bw.jAncestryChart.layout.SealStyle.ONE_LINE)).layout(root, TreeMode.ANCESTORS);
        double scale = 2;
        BufferedImage image = new TreeRenderer(new PortraitCache()).renderImage(layout, scale,
                new TreeRenderer.Options(true, true, true, 0, 0));
        java.awt.geom.Rectangle2D bounds = layout.bounds();
        int checked = 0;
        for (com.bw.jAncestryChart.layout.Couple c : layout.couples()) {
            if (c.line() == null || !c.glued()) {
                continue;
            }
            // partners too close for the seal between them, yet apart on their ring: at a point of the line
            // clear of the seal and the boxes the line shows
            for (java.awt.geom.Point2D p : alongLine(c.line())) {
                java.awt.geom.Rectangle2D around = new java.awt.geom.Rectangle2D.Double(p.getX() - 3, p.getY() - 3,
                        6, 6);
                if (c.sealShape().intersects(around) || c.first().outline().intersects(around)
                        || c.second().outline().intersects(around)) {
                    continue;
                }
                int x = (int) Math.round((p.getX() - bounds.getX()) * scale);
                int y = (int) Math.round((p.getY() - bounds.getY()) * scale);
                assertTrue(near(image, x, y, 0xB7862C), "the line between " + c.first() + " and " + c.second());
                checked++;
                break;
            }
        }
        assertTrue(checked > 0, "partners standing a little apart on a ring");
    }

    /** Points along a line, a pixel apart. */
    private static java.util.List<java.awt.geom.Point2D> alongLine(java.awt.Shape line) {
        java.util.List<java.awt.geom.Point2D> points = new java.util.ArrayList<>();
        double[] p = new double[6];
        double lastX = Double.NaN;
        double lastY = Double.NaN;
        for (java.awt.geom.PathIterator it = line.getPathIterator(null, 0.5); !it.isDone(); it.next()) {
            if (it.currentSegment(p) == java.awt.geom.PathIterator.SEG_LINETO) {
                int parts = Math.max(1, (int) Math.ceil(Math.hypot(p[0] - lastX, p[1] - lastY)));
                for (int j = 1; j <= parts; j++) {
                    double t = (double) j / parts;
                    points.add(new java.awt.geom.Point2D.Double(lastX + t * (p[0] - lastX), lastY + t * (p[1] - lastY)));
                }
            }
            lastX = p[0];
            lastY = p[1];
        }
        return points;
    }

    /** {@code true} if a pixel close to (x, y) has about this colour. */
    private static boolean near(BufferedImage image, int x, int y, int rgb) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                int c = image.getRGB(x + dx, y + dy);
                if (Math.abs((c >> 16 & 0xFF) - (rgb >> 16 & 0xFF)) < 25
                        && Math.abs((c >> 8 & 0xFF) - (rgb >> 8 & 0xFF)) < 25
                        && Math.abs((c & 0xFF) - (rgb & 0xFF)) < 25) {
                    return true;
                }
            }
        }
        return false;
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
