package com.bw.jAncestryChart.render;

import com.bw.jAncestryChart.layout.Bend;
import com.bw.jAncestryChart.layout.Fonts;
import com.bw.jAncestryChart.layout.SealStyle;
import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.Couple;
import com.bw.jAncestryChart.layout.LabelGeometry;
import com.bw.jAncestryChart.layout.Leaf;
import com.bw.jAncestryChart.layout.Limb;
import com.bw.jAncestryChart.layout.TreeLayout;
import com.bw.jAncestryChart.model.Family;
import com.bw.jAncestryChart.model.Person;
import com.bw.jAncestryChart.model.Sex;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Paints a {@link TreeLayout} with Java2D: lines to the children, couples with their marriage seals,
 * and the person boxes. Used both by the on-screen canvas and for image export.
 */
public final class TreeRenderer {

    /**
     * @param portraits    draw portraits on the boxes
     * @param fillBranches trunk lines: fill the branches with wood
     *                     (otherwise only their outlines are drawn)
     * @param boxes        draw the boxes of the people with everything that belongs to them (marriage seals,
     *                     partner connectors, buds); without them only the tree itself is drawn
     * @param shading      trunk lines with filling: how strongly the wood is shaded round (0 to 1)
     * @param bark         trunk lines with filling: how strongly lines of bark show on the wood (0 to 1)
     * @param marriageLine width in pixels of the lines between partners standing apart (and of the bracket
     *                     to a partner further out), from {@value #MIN_MARRIAGE_LINE} to {@value #MAX_MARRIAGE_LINE}
     * @param transparent  rendered images get no background
     * @param emphasis     which part of the names is shown large and bold
     */
    public record Options(boolean portraits, boolean fillBranches, boolean boxes, double shading, double bark,
                          double marriageLine, boolean transparent, NameEmphasis emphasis) {

        public static final double DEFAULT_SHADING = 0.6;
        public static final double DEFAULT_BARK = 0.35;
        public static final double DEFAULT_MARRIAGE_LINE = 1.6;
        public static final double MIN_MARRIAGE_LINE = 0.5;
        public static final double MAX_MARRIAGE_LINE = 8;

        public Options {
            shading = Double.isNaN(shading) ? DEFAULT_SHADING : Math.max(0, Math.min(1, shading));
            bark = Double.isNaN(bark) ? DEFAULT_BARK : Math.max(0, Math.min(1, bark));
            marriageLine = Double.isNaN(marriageLine) ? DEFAULT_MARRIAGE_LINE
                    : Math.max(MIN_MARRIAGE_LINE, Math.min(MAX_MARRIAGE_LINE, marriageLine));
            emphasis = emphasis == null ? NameEmphasis.SURNAME : emphasis;
        }

        /** With the surnames emphasised. */
        public Options(boolean portraits, boolean fillBranches, boolean boxes, double shading, double bark,
                       double marriageLine, boolean transparent) {
            this(portraits, fillBranches, boxes, shading, bark, marriageLine, transparent, NameEmphasis.SURNAME);
        }

        /** On the usual background. */
        public Options(boolean portraits, boolean fillBranches, boolean boxes, double shading, double bark,
                       double marriageLine) {
            this(portraits, fillBranches, boxes, shading, bark, marriageLine, false);
        }

        /** With the marriage lines as wide as usual, on the usual background. */
        public Options(boolean portraits, boolean fillBranches, boolean boxes, double shading, double bark) {
            this(portraits, fillBranches, boxes, shading, bark, DEFAULT_MARRIAGE_LINE);
        }

        public static Options defaults() {
            return new Options(true, true, true, DEFAULT_SHADING, DEFAULT_BARK, DEFAULT_MARRIAGE_LINE);
        }

        public Options withSurface(double shadingValue, double barkValue) {
            return new Options(portraits, fillBranches, boxes, shadingValue, barkValue, marriageLine, transparent,
                    emphasis);
        }

        public Options withMarriageLine(double value) {
            return new Options(portraits, fillBranches, boxes, shading, bark, value, transparent, emphasis);
        }

        /**
         * Rendered images without a background (transparent, for placing the chart on paper or a picture of
         * one's own); the window always shows the background.
         */
        public Options withTransparentBackground(boolean value) {
            return new Options(portraits, fillBranches, boxes, shading, bark, marriageLine, value, emphasis);
        }

        public Options withNameEmphasis(NameEmphasis value) {
            return new Options(portraits, fillBranches, boxes, shading, bark, marriageLine, transparent, value);
        }
    }

    private static final Color BACKGROUND = new Color(0xF7F3EA);
    private static final Color LINK = new Color(0x8A7A66);
    private static final Color WOOD = new Color(0x8C6B4A);
    private static final Color BARK = new Color(0x5E4630);
    private static final Color WOOD_LIGHT = new Color(0xC9A57A);
    private static final Color WOOD_DARK = new Color(0x4A3423);
    private static final Color LEAF_LIGHT = new Color(0x93B85A);
    private static final Color LEAF_DARK = new Color(0x4C7A2E);
    private static final Color LEAF_EDGE = new Color(0x3B5E24);
    /** The shortest leaf (chart units); leaves are left out when even the longest would be tiny. */
    private static final double LEAF_MIN_LENGTH = 6;
    /** Strips across a limb for its shading. */
    private static final int SHADING_BANDS = 7;
    /** Steps between lying and upright limbs for their shading. */
    private static final int SHADING_STEPS = 16;
    /** Bark only on limbs at least this wide (half-width, in chart units). */
    private static final double BARK_MIN_HALF = 3;
    private static final Color LABEL_TOP = new Color(0xFFFDF7);
    private static final Color LABEL_BOTTOM = new Color(0xF4ECD8);
    private static final Color ROOT_TOP = new Color(0xFFF6DC);
    private static final Color ROOT_BOTTOM = new Color(0xF0DDAA);
    private static final Color MALE = new Color(0x4F7396);
    private static final Color FEMALE = new Color(0xA65A70);
    private static final Color OTHER = new Color(0x8A8478);
    private static final Color GOLD = new Color(0xB7862C);
    private static final Color GOLD_DARK = new Color(0x8C6418);
    private static final Color SEAL_TOP = new Color(0xFFF7DE);
    private static final Color SEAL_BOTTOM = new Color(0xF0DA9C);
    /** How round the corners of a two-line seal are (a one-line seal has round ends). */
    private static final double TWO_LINE_SEAL_ARC = 22;
    private static final Color INK = new Color(0x2F2A22);
    private static final Color MUTED = new Color(0x75695A);
    private static final Color BUD = new Color(0x66963F);
    private static final Color SHADOW = new Color(40, 30, 10, 45);

    private final PortraitCache portraits;
    private final Fonts fonts = Fonts.get();

    public TreeRenderer(PortraitCache portraits) {
        this.portraits = portraits;
    }

    public static void applyQualityHints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
    }

    /** Plain background, painted in screen coordinates before the chart. */
    public void paintBackground(Graphics2D g, double width, double height) {
        g.setColor(BACKGROUND);
        g.fill(new Rectangle2D.Double(0, 0, width, height));
    }

    /** Paints the chart in world coordinates (the caller sets up the transform). */
    public void paint(Graphics2D g, TreeLayout layout, Options options, BranchNode highlighted) {
        if (layout.lineStyle().filled()) {
            paintBranches(g, layout, options);
        } else {
            g.setColor(LINK);                  // the lines are already outlined: one shape for the whole tree
            g.fill(layout.treeShape());
        }
        if (!options.boxes()) {
            return;                            // only the tree
        }
        for (Couple c : layout.couples()) {
            paintCoupleConnector(g, c, (float) options.marriageLine());
        }
        for (BranchNode n : layout.nodes()) {
            paintLabel(g, n, n == highlighted, options.portraits(), options.emphasis());
        }
        for (Couple c : layout.couples()) {
            if (c.hasSeal()) {
                paintMarriageSeal(g, c);
            }
        }
    }

    /**
     * Trunk line style: the whole tree as one wooden silhouette, filled with wood and edged with bark, or
     * (without filling) only outlined, a little stronger so that it still reads as wood.
     *
     * <p>The silhouette is not merged (that is slow for a large tree): first every limb's outline is drawn
     * in bark, then every limb is filled with wood (or, without filling, with the background). The fills
     * cover the edges inside the tree, so only the tree's outer edge stays visible, exactly as if the
     * merged shape had been edged.
     */
    private void paintBranches(Graphics2D g, TreeLayout layout, Options options) {
        boolean fill = options.fillBranches();
        List<Limb> back = new ArrayList<>();
        List<Limb> front = new ArrayList<>();
        for (Limb limb : layout.limbs()) {
            (limb.inFront() ? front : back).add(limb);
        }
        // the leaves whose twigs pass behind other wood first (the wood hides them, as it hides their twigs),
        // then the wood, then the twigs of the crowns in front of it (where a crown reaches over a bough, its
        // twigs show like its leaves), then the other leaves
        List<Leaf> behind = new ArrayList<>();
        List<Leaf> inFront = new ArrayList<>();
        for (Leaf leaf : layout.leaves()) {
            (leaf.behind() ? behind : inFront).add(leaf);
        }
        paintLeaves(g, behind, fill);
        paintWood(g, back, options);
        paintWood(g, front, options);
        paintLeaves(g, inFront, fill);
    }

    /** Outlines, filling, shading and bark of a group of limbs, which together show as one shape. */
    private static void paintWood(Graphics2D g, List<Limb> limbs, Options options) {
        boolean fill = options.fillBranches();
        g.setStroke(new BasicStroke(fill ? 1.4f : 2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(BARK);
        for (Limb limb : limbs) {
            g.draw(limb.stroke());
        }
        // filling covers the edges inside the tree; unfilled wood is filled with the background (on a
        // transparent image: cleared to nothing), so that only the outer edge stays
        java.awt.Composite composite = g.getComposite();
        if (!fill && options.transparent()) {
            g.setComposite(AlphaComposite.Clear);
        }
        g.setColor(fill ? WOOD : BACKGROUND);
        for (Limb limb : limbs) {
            g.fill(limb.outline());
        }
        g.setComposite(composite);
        if (fill) {
            double scale = Math.sqrt(Math.abs(g.getTransform().getDeterminant()));
            if (options.shading() > 0) {
                paintShading(g, limbs, options.shading(), scale);
            }
            if (options.bark() > 0) {
                paintBark(g, limbs, options.bark(), scale);
            }
        }
    }

    /**
     * The leaves of the crowns: filled in shades of green with a darker edge and a lighter midrib (or,
     * without filling, only outlined). Leaves smaller than about a pixel are left out.
     */
    private static void paintLeaves(Graphics2D g, List<Leaf> leaves, boolean fill) {
        if (leaves.isEmpty()) {
            return;
        }
        double scale = Math.sqrt(Math.abs(g.getTransform().getDeterminant()));
        if (LEAF_MIN_LENGTH * scale < 1.5) {
            return;
        }
        BasicStroke edge = new BasicStroke(fill ? 0.5f : 0.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        BasicStroke rib = new BasicStroke(0.45f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        for (Leaf leaf : leaves) {
            if (fill) {
                g.setColor(mix(LEAF_LIGHT, LEAF_DARK, leaf.tone()));
                g.fill(leaf.shape());
                g.setStroke(rib);
                g.setColor(mix(LEAF_LIGHT, LEAF_DARK, leaf.tone() * 0.4));
                g.draw(leaf.midrib());
            }
            g.setStroke(edge);
            g.setColor(LEAF_EDGE);
            g.draw(leaf.shape());
        }
    }

    /**
     * Shades the wood round, lit from the left: every upright limb in strips from light (left) to dark (right).
     * Light from the left falls along a lying limb: it is lit in its middle and darker at both edges, and a
     * slanting limb lies in between, so the shading changes smoothly where one limb goes on from another at a
     * different slant. Thin limbs are painted first, so where a bough leaves a thicker one it seems to grow from
     * behind it; limbs thinner than about a pixel are left out.
     */
    private static void paintShading(Graphics2D g, List<Limb> limbs, double amount, double scale) {
        List<Limb> thinFirst = new ArrayList<>(limbs);
        thinFirst.sort(java.util.Comparator.comparingDouble(Limb::maxHalfWidth));
        Color[][] colours = new Color[SHADING_STEPS + 1][];
        for (Limb limb : thinFirst) {
            if (limb.maxHalfWidth() * scale < 1.2) {
                continue;
            }
            int step = (int) Math.round(limb.upright() * SHADING_STEPS);
            if (colours[step] == null) {
                colours[step] = shades((double) step / SHADING_STEPS, amount);
            }
            Path2D[] bands = limb.bands(SHADING_BANDS);
            for (int k = 0; k < SHADING_BANDS; k++) {
                g.setColor(colours[step][k]);
                g.fill(bands[k]);
            }
        }
    }

    /** The colours of the strips across a limb that stands {@code upright} (see {@link Limb#upright()}). */
    private static Color[] shades(double upright, double amount) {
        Color[] colours = new Color[SHADING_BANDS];
        for (int k = 0; k < SHADING_BANDS; k++) {
            double centre = -1 + (2.0 * k + 1) / SHADING_BANDS;          // -1 left edge, 1 right edge
            double sideways = -Math.sin(centre * Math.PI / 2);             // upright: lit left, in shadow right
            double along = 1.1 * Math.cos(centre * Math.PI / 2) - 0.6;    // lying: lit in the middle
            double light = upright * sideways + (1 - upright) * along;    // 1 lit, -1 in shadow
            colours[k] = light >= 0 ? mix(WOOD, WOOD_LIGHT, light * amount)
                    : mix(WOOD, WOOD_DARK, -light * amount);
        }
        return colours;
    }

    /** Thin dashed lines of bark along the thicker limbs. */
    private static void paintBark(Graphics2D g, List<Limb> limbs, double amount, double scale) {
        if (BARK_MIN_HALF * scale < 2) {
            return;                                    // too small to be seen
        }
        g.setColor(new Color(BARK.getRed(), BARK.getGreen(), BARK.getBlue(), (int) Math.round(170 * amount)));
        for (Limb limb : limbs) {
            if (limb.maxHalfWidth() < BARK_MIN_HALF) {
                continue;
            }
            java.util.Random random = new java.util.Random(limb.seed());
            for (Path2D line : limb.barkLines(BARK_MIN_HALF)) {
                float[] dash = {(float) (6 + random.nextDouble() * 10), (float) (2 + random.nextDouble() * 4),
                        (float) (3 + random.nextDouble() * 6), (float) (2 + random.nextDouble() * 3)};
                g.setStroke(new BasicStroke(0.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10, dash,
                        (float) (random.nextDouble() * 20)));
                g.draw(line);
            }
        }
    }

    /** {@code a} moved towards {@code b} by {@code t} (0 to 1). */
    private static Color mix(Color a, Color b, double t) {
        double u = Math.max(0, Math.min(1, t));
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * u),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * u),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * u));
    }

    /** Largest image rendered, in pixels (about 200 MB of memory). */
    public static final double MAX_PIXELS = 50_000_000;
    /** Largest width or height of a rendered image, in pixels. */
    public static final double MAX_SIDE = 20_000;

    /** The largest scale at which the chart still fits into {@link #MAX_PIXELS} and {@link #MAX_SIDE}. */
    public static double maxScale(TreeLayout layout) {
        Rectangle2D b = layout.bounds();
        return Math.min(Math.sqrt(MAX_PIXELS / (b.getWidth() * b.getHeight())),
                MAX_SIDE / Math.max(b.getWidth(), b.getHeight()));
    }

    /** Size in pixels of the chart rendered at {@code scale} (not limited by {@link #maxScale}). */
    public static Dimension imageSize(TreeLayout layout, double scale) {
        Rectangle2D b = layout.bounds();
        // a hair below the next pixel counts as this pixel: width 2000 / chart width * chart width is not 2001
        return new Dimension(Math.max(1, (int) Math.ceil(b.getWidth() * scale - 1e-6)),
                Math.max(1, (int) Math.ceil(b.getHeight() * scale - 1e-6)));
    }

    /**
     * Renders the whole chart into an image, reducing the scale to {@link #maxScale} if the image would
     * become too large.
     */
    public BufferedImage renderImage(TreeLayout layout, double scale, Options options) {
        Rectangle2D b = layout.bounds();
        double s = Math.min(scale, maxScale(layout));
        Dimension size = imageSize(layout, s);
        int w = size.width;
        int h = size.height;
        BufferedImage image = new BufferedImage(w, h,
                options.transparent() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            applyQualityHints(g);
            if (!options.transparent()) {
                paintBackground(g, w, h);
            }
            g.scale(s, s);
            g.translate(-b.getX(), -b.getY());
            paint(g, layout, options, null);
        } finally {
            g.dispose();
        }
        return image;
    }

    // ------------------------------------------------------------------ boxes

    private void paintLabel(Graphics2D g, BranchNode node, boolean highlighted, boolean showPortraits,
                            NameEmphasis emphasis) {
        Person person = node.person();
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            double scale = LabelGeometry.scale(node);
            g2.translate(node.x(), node.y());
            g2.rotate(node.angle());               // in a fan chart the box faces outwards
            g2.scale(scale, scale);
            double w = node.width() / scale;
            double h = node.height() / scale;
            double top = -h / 2;
            // a wide box on a ring of a fan chart is bent along it (in the box's own, scaled units)
            double bend = node.bend() * scale;
            Shape box = Bend.shape(new RoundRectangle2D.Double(-w / 2, top, w, h, 22, 22), bend);
            Color accent = colorFor(person.sex());
            boolean root = node.isRoot();

            g2.setColor(SHADOW);
            g2.fill(Bend.shape(new RoundRectangle2D.Double(-w / 2 + 1.5, top + 3, w, h, 22, 22), bend));
            g2.setPaint(new GradientPaint(0, (float) top, root ? ROOT_TOP : LABEL_TOP, 0, (float) (top + h),
                    root ? ROOT_BOTTOM : LABEL_BOTTOM));
            g2.fill(box);
            if (highlighted) {
                g2.setColor(alpha(GOLD, 90));
                g2.setStroke(new BasicStroke(6f));
                g2.draw(box);
            }
            g2.setColor(root ? GOLD : accent);
            g2.setStroke(new BasicStroke(root || highlighted ? 2.4f : 1.4f));
            g2.draw(box);

            boolean slot = LabelGeometry.hasPortraitSlot(node, showPortraits);
            Color frame = root ? GOLD : accent;
            if (node.isNarrow()) {
                // on the left half of a fan the text would stand on its head: there it reads downwards
                paintNarrowContent(g2, person, w, top, slot, frame, node.angle() < 0, emphasis);
                if (node.isTruncated()) {
                    paintBud(g2, top - (slot ? LabelGeometry.PORTRAIT_OUT : 0));
                }
                return;
            }
            double textX = 0;
            double textMax = w - 20;
            boolean centered = true;
            if (slot) {
                // an upright oval, a little taller than the box, sticking out above and below it
                double px = -w / 2 + LabelGeometry.PORTRAIT_INSET;
                double py = top - LabelGeometry.PORTRAIT_OUT;
                paintPortrait(g2, person, new Ellipse2D.Double(px, py, LabelGeometry.PORTRAIT_WIDTH,
                        LabelGeometry.PORTRAIT_HEIGHT), frame, bend);
                textX = px + LabelGeometry.PORTRAIT_WIDTH + 9;
                textMax = w / 2 - 9 - textX;
                centered = false;
            }
            if (emphasis == NameEmphasis.GIVEN && !person.givenNames().isBlank()) {
                // the given names large on top (made smaller where they are long), the surname small below
                String given = person.givenNames();
                text(g2, given, shrunk(g2, fonts.surname, given, textMax, 12f), INK, textX, top + 23, textMax,
                        centered, bend);
                text(g2, person.surname(), fonts.given, MUTED, textX, top + 37, textMax, centered, bend);
            } else {
                text(g2, person.givenNames(), fonts.given, MUTED, textX, top + 18, textMax, centered, bend);
                text(g2, person.surname().isEmpty() && person.givenNames().isEmpty() ? person.fullName()
                        : person.surname(), fonts.surname, INK, textX, top + 35, textMax, centered, bend);
            }
            text(g2, person.lifeSpan(), fonts.years, MUTED, textX, top + 50, textMax, centered, bend);

            if (node.isTruncated()) {
                double out = slot ? LabelGeometry.PORTRAIT_OUT : 0;
                paintBud(g2, top - out);
            }
        } finally {
            g2.dispose();
        }
    }

    /**
     * Content of a narrow upright box: the portrait on top (sticking out above), then the given names in
     * up to two lines, the surname (shrunk to fit) and the years, all centred. With the given names emphasised,
     * they are the large ones (each line shrunk to fit) and the surname is small.
     *
     * @param downwards the text reads from top to bottom (otherwise from bottom to top)
     */
    private void paintNarrowContent(Graphics2D g, Person person, double w, double top, boolean slot, Color frame,
                                    boolean downwards, NameEmphasis emphasis) {
        double textTop = top;
        if (slot) {
            paintPortrait(g, person, new Ellipse2D.Double(-LabelGeometry.PORTRAIT_WIDTH / 2,
                    top - LabelGeometry.PORTRAIT_OUT, LabelGeometry.PORTRAIT_WIDTH, LabelGeometry.PORTRAIT_HEIGHT),
                    frame);
            textTop = top + LabelGeometry.NARROW_PORTRAIT;
        }
        // the text is rotated by 90 degrees (reads bottom to top); each line becomes a column
        double max = LabelGeometry.NARROW_TEXT - 14;
        boolean givenLarge = emphasis == NameEmphasis.GIVEN && !person.givenNames().isBlank();
        Font large = fonts.surname.deriveFont(14f);
        List<String> given = wrap(g, person.givenNames(), givenLarge ? large : fonts.given, max, 2);
        String surname = person.surname().isEmpty() && person.givenNames().isEmpty()
                ? person.fullName() : person.surname();
        double step = 16;
        int columns = given.size() + 2;
        // the first line is the leftmost column when reading upwards, the rightmost when reading downwards;
        // + half a text height: the baseline lies beside the glyphs
        double way = downwards ? -1 : 1;
        double x = way * (-step * (columns - 1) / 2 + 4.5);
        double middle = textTop + LabelGeometry.NARROW_TEXT / 2;
        for (String line : given) {
            if (givenLarge) {
                rotatedText(g, line, shrunk(g, large, line, max, 10.5f), INK, x, middle, max, downwards);
            } else {
                rotatedText(g, line, fonts.given, MUTED, x, middle, max, downwards);
            }
            x += way * step;
        }
        if (givenLarge) {
            rotatedText(g, surname, fonts.given, MUTED, x, middle, max, downwards);
        } else {
            rotatedText(g, surname, shrunk(g, large, surname, max, 10.5f), INK, x, middle, max, downwards);
        }
        x += way * step;
        rotatedText(g, person.lifeSpan(), fonts.years, MUTED, x, middle, max, downwards);
    }

    /**
     * Text turned by 90 degrees (reading upwards, or downwards if asked for), centred on the point
     * {@code (x, middleY)}.
     */
    private void rotatedText(Graphics2D g, String s, Font font, Color color, double x, double middleY,
                             double maxWidth, boolean downwards) {
        AffineTransform saved = g.getTransform();
        g.translate(x, middleY);
        g.rotate(downwards ? Math.PI / 2 : -Math.PI / 2);
        text(g, s, font, color, 0, 0, maxWidth, true);
        g.setTransform(saved);
    }

    /** Words distributed over at most {@code lines} lines; the last line takes whatever is left. */
    private List<String> wrap(Graphics2D g, String s, Font font, double max, int lines) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isBlank()) {
            return out;
        }
        Font f = fonts.forText(font, s);
        StringBuilder line = new StringBuilder();
        for (String word : s.trim().split("\\s+")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (line.isEmpty() || out.size() == lines - 1
                    || f.getStringBounds(candidate, g.getFontRenderContext()).getWidth() <= max) {
                line = new StringBuilder(candidate);
            } else {
                out.add(line.toString());
                line = new StringBuilder(word);
            }
        }
        out.add(line.toString());
        return out;
    }

    /** {@code font}, made smaller (down to {@code minSize}) until {@code s} fits into {@code max}. */
    private Font shrunk(Graphics2D g, Font font, String s, double max, float minSize) {
        Font f = fonts.forText(font, s == null ? "" : s);
        while (s != null && f.getSize2D() > minSize
                && f.getStringBounds(s, g.getFontRenderContext()).getWidth() > max) {
            f = f.deriveFont(f.getSize2D() - 0.5f);
        }
        return f;
    }

    /**
     * The portrait of a box bent by {@code bend} ({@link Bend}): the oval itself is not bent, it stands where its
     * centre is moved to, turned as the box is there.
     */
    private void paintPortrait(Graphics2D g, Person person, Ellipse2D oval, Color accent, double bend) {
        if (bend == 0) {
            paintPortrait(g, person, oval, accent);
            return;
        }
        AffineTransform saved = g.getTransform();
        Point2D.Double p = Bend.point(oval.getCenterX(), oval.getCenterY(), bend);
        g.translate(p.x, p.y);
        g.rotate(Bend.angle(oval.getCenterX(), bend));
        g.translate(-oval.getCenterX(), -oval.getCenterY());
        paintPortrait(g, person, oval, accent);
        g.setTransform(saved);
    }

    /** The portrait in an oval cameo frame (cut to fill the oval, biased towards the face at the top). */
    private void paintPortrait(Graphics2D g, Person person, Ellipse2D oval, Color accent) {
        double frame = 2.5;
        Ellipse2D outer = new Ellipse2D.Double(oval.getX() - frame, oval.getY() - frame,
                oval.getWidth() + 2 * frame, oval.getHeight() + 2 * frame);
        g.setColor(SHADOW);
        g.fill(new Ellipse2D.Double(outer.getX() + 1.5, outer.getY() + 3, outer.getWidth(), outer.getHeight()));
        g.setPaint(new GradientPaint(0, (float) outer.getY(), LABEL_TOP, 0, (float) outer.getMaxY(), LABEL_BOTTOM));
        g.fill(outer);
        g.setColor(alpha(accent, 110));
        g.setStroke(new BasicStroke(0.9f));
        g.draw(outer);

        BufferedImage image = portraits == null ? null : portraits.get(person.portrait());
        if (image != null) {
            Shape clip = g.getClip();
            g.clip(oval);
            double dw = oval.getWidth();
            double dh = oval.getHeight();
            double s = Math.max(dw / image.getWidth(), dh / image.getHeight());
            AffineTransform at = new AffineTransform();
            at.translate(oval.getX() + (dw - image.getWidth() * s) / 2,
                    oval.getY() + (dh - image.getHeight() * s) * 0.3);
            at.scale(s, s);
            g.drawImage(image, at, null);
            g.setClip(clip);
        } else {
            g.setColor(alpha(accent, 40));
            g.fill(oval);
            String initials = initials(person);
            Font f = fonts.forText(fonts.initials, initials);
            g.setFont(f);
            Rectangle2D r = f.getStringBounds(initials, g.getFontRenderContext());
            g.setColor(accent);
            g.drawString(initials, (float) (oval.getCenterX() - r.getWidth() / 2),
                    (float) (oval.getCenterY() + r.getHeight() * 0.32));
        }
        g.setColor(accent);
        g.setStroke(new BasicStroke(1.4f));
        g.draw(oval);
    }

    /** A little green bud with a plus: more relatives exist beyond the generation limit. */
    private static void paintBud(Graphics2D g, double bottom) {
        Ellipse2D bud = new Ellipse2D.Double(-6.5, bottom - 13, 13, 13);
        g.setColor(BUD);
        g.fill(bud);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(-3, bottom - 6.5, 3, bottom - 6.5));
        g.draw(new Line2D.Double(0, bottom - 9.5, 0, bottom - 3.5));
    }

    // ------------------------------------------------------------------ couples

    /**
     * The line joining two partners, from the edge of one box to the edge of the other (none if they touch),
     * or the bracket over a partner to one further out; {@code width} in pixels.
     */
    private static void paintCoupleConnector(Graphics2D g, Couple c, float width) {
        if (c.bracket() != null) {
            g.setColor(c.hasSeal() ? GOLD : LINK);
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(c.bracket());
            return;
        }
        if (c.line() != null) {
            // in a fan chart it follows the ring; partners too close for the seal between them may still stand
            // apart there (their seal at their inner corners): the line joins them as it does in the rows
            g.setColor(c.hasSeal() ? GOLD : LINK);
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(c.line());
            return;
        }
        double from = c.first().x() + c.first().width() / 2;
        double to = c.second().x() - c.second().width() / 2;
        if (to - from < 0.5) {
            return;
        }
        g.setColor(c.hasSeal() ? GOLD : LINK);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(from, c.y(), to, c.y()));
    }

    /** The marriage as a small gold seal on the connector between the partners (or on the seam of glued ones). */
    private void paintMarriageSeal(Graphics2D g, Couple couple) {
        Family family = couple.family();
        String label = couple.label();
        boolean twoLines = couple.sealStyle() == SealStyle.TWO_LINES && !label.isEmpty();
        double h = couple.sealHeight();
        boolean divorced = family.isDivorced();
        double w = couple.sealStyle().width(label, divorced);
        double extra = divorced ? SealStyle.DIVORCE_EXTRA : 0;    // the rings stand apart
        double bend = couple.bend();
        AffineTransform saved = g.getTransform();
        // in the seal's own frame (its centre at 0, 0); in a fan chart it turns with its ring and is bent along it
        g.translate(couple.x(), couple.y());
        g.rotate(couple.angle());
        double y = -h / 2;
        double arc = Math.min(h, TWO_LINE_SEAL_ARC);
        Shape pill = Bend.shape(new RoundRectangle2D.Double(-w / 2, y, w, h, arc, arc), bend);
        g.setColor(new Color(40, 30, 10, 50));
        g.fill(Bend.shape(new RoundRectangle2D.Double(-w / 2 + 1, y + 1.5, w, h, arc, arc), bend));
        g.setPaint(new GradientPaint(0, (float) y, SEAL_TOP, 0, (float) (y + h), SEAL_BOTTOM));
        g.fill(pill);
        g.setColor(GOLD);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(pill);
        // one line: the rings at the left, the text beside them; two lines: the rings above the text
        double ringsX = label.isEmpty() || twoLines ? 0 : -w / 2 + 13 + extra / 2;
        double ringsY = twoLines ? y + 7.5 : 0;
        AffineTransform frame = g.getTransform();
        Point2D.Double rings = Bend.point(ringsX, ringsY, bend);
        g.translate(rings.x, rings.y);
        g.rotate(Bend.angle(ringsX, bend));
        paintRings(g, 0, 0, 4.2, divorced, GOLD_DARK);
        g.setTransform(frame);
        if (twoLines) {
            text(g, label, fonts.sealSmall, INK, 0, y + h - 4.5, Double.POSITIVE_INFINITY, true, bend);
        } else {
            text(g, label, fonts.seal, INK, -w / 2 + SealStyle.BEFORE_TEXT + extra, 3.6, Double.POSITIVE_INFINITY,
                    false, bend);
        }
        g.setTransform(saved);
    }

    /**
     * Two interlocking wedding rings; for a divorce they stand apart with an upright bar between them ("O | O"),
     * {@link SealStyle#DIVORCE_EXTRA} wider.
     */
    private static void paintRings(Graphics2D g, double cx, double cy, double r, boolean divorced, Color color) {
        double offset = r * 0.62 + (divorced ? SealStyle.DIVORCE_EXTRA / 2 : 0);
        g.setColor(color);
        g.setStroke(new BasicStroke((float) (r * 0.34)));
        g.draw(new Ellipse2D.Double(cx - offset - r, cy - r, 2 * r, 2 * r));
        g.draw(new Ellipse2D.Double(cx + offset - r, cy - r, 2 * r, 2 * r));
        if (divorced) {
            g.setStroke(new BasicStroke((float) (r * 0.3), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(cx, cy - r * 1.15, cx, cy + r * 1.15));
        }
    }

    /** See {@link Couple#note(Family, boolean)}. */
    static String marriageNote(Family family, boolean full) {
        return Couple.note(family, full);
    }

    // ------------------------------------------------------------------ helpers

    private void text(Graphics2D g, String s, Font font, Color color, double x, double baseline, double maxWidth,
                      boolean centered) {
        text(g, s, font, color, x, baseline, maxWidth, centered, 0);
    }

    /**
     * A line of text, cut short with an ellipsis if it is too wide. In a box bent by {@code bend} ({@link Bend})
     * the line follows the bend: every letter stands upright on the bent baseline, turned as the box is there.
     */
    private void text(Graphics2D g, String s, Font font, Color color, double x, double baseline, double maxWidth,
                      boolean centered, double bend) {
        if (s == null || s.isBlank()) {
            return;
        }
        Font f = fonts.forText(font, s);
        String t = s;
        double width = f.getStringBounds(t, g.getFontRenderContext()).getWidth();
        if (width > maxWidth) {
            while (t.length() > 1 && width > maxWidth) {
                t = t.substring(0, t.length() - 1);
                width = f.getStringBounds(t.stripTrailing() + "…", g.getFontRenderContext()).getWidth();
            }
            t = t.stripTrailing() + "…";
        }
        g.setFont(f);
        g.setColor(color);
        double start = centered ? x - width / 2 : x;
        if (bend == 0) {
            g.drawString(t, (float) start, (float) baseline);
            return;
        }
        GlyphVector glyphs = f.createGlyphVector(g.getFontRenderContext(), t);
        for (int i = 0; i < glyphs.getNumGlyphs(); i++) {
            double middle = glyphs.getGlyphLogicalBounds(i).getBounds2D().getCenterX();
            Point2D.Double p = Bend.point(start + middle, baseline, bend);
            AffineTransform at = AffineTransform.getTranslateInstance(p.x, p.y);
            at.rotate(Bend.angle(start + middle, bend));
            at.translate(-middle, 0);
            g.fill(at.createTransformedShape(glyphs.getGlyphOutline(i)));
        }
    }

    private static String initials(Person p) {
        StringBuilder sb = new StringBuilder();
        if (!p.givenNames().isEmpty()) {
            sb.appendCodePoint(p.givenNames().codePointAt(0));
        }
        if (!p.surname().isEmpty() && Character.isLetter(p.surname().codePointAt(0))) {
            sb.appendCodePoint(p.surname().codePointAt(0));
        }
        return sb.isEmpty() ? "?" : sb.toString().toUpperCase();
    }

    private static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
    }

    static Color colorFor(Sex sex) {
        return switch (sex) {
            case MALE -> MALE;
            case FEMALE -> FEMALE;
            default -> OTHER;
        };
    }
}
