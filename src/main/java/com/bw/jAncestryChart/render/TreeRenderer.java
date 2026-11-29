package com.bw.jAncestryChart.render;

import com.bw.jAncestryChart.layout.Bend;
import com.bw.jAncestryChart.layout.Fonts;
import com.bw.jAncestryChart.layout.SealStyle;
import com.bw.jAncestryChart.layout.BoxSpacing;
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
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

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
     * @param given        size and style of the given names (with the given names emphasised: of the surname)
     * @param surname      size and style of the surname (with the given names emphasised: of the given names)
     * @param dates        size and style of the dates of birth and death
     * @param cornerRadius radius in pixels of the rounded corners of the person boxes, from 0 (square) to
     *                     {@value #MAX_CORNER_RADIUS} (as round as a box allows)
     */
    public record Options(boolean portraits, boolean fillBranches, boolean boxes, double shading, double bark,
                          double marriageLine, boolean transparent, NameEmphasis emphasis, TextFont given,
                          TextFont surname, TextFont dates, double cornerRadius) {

        public static final double DEFAULT_SHADING = 0.6;
        public static final double DEFAULT_BARK = 0.35;
        public static final double DEFAULT_MARRIAGE_LINE = 1.6;
        public static final double MIN_MARRIAGE_LINE = 0.5;
        public static final double MAX_MARRIAGE_LINE = 8;
        public static final double DEFAULT_CORNER_RADIUS = 11;
        public static final double MAX_CORNER_RADIUS = 30;

        public Options {
            shading = Double.isNaN(shading) ? DEFAULT_SHADING : Math.max(0, Math.min(1, shading));
            bark = Double.isNaN(bark) ? DEFAULT_BARK : Math.max(0, Math.min(1, bark));
            marriageLine = Double.isNaN(marriageLine) ? DEFAULT_MARRIAGE_LINE
                    : Math.max(MIN_MARRIAGE_LINE, Math.min(MAX_MARRIAGE_LINE, marriageLine));
            emphasis = emphasis == null ? NameEmphasis.SURNAME : emphasis;
            given = given == null ? TextFont.GIVEN : given;
            surname = surname == null ? TextFont.SURNAME : surname;
            dates = dates == null ? TextFont.DATES : dates;
            cornerRadius = Double.isNaN(cornerRadius) ? DEFAULT_CORNER_RADIUS
                    : Math.max(0, Math.min(MAX_CORNER_RADIUS, cornerRadius));
        }

        /** With the corners of the boxes as round as usual. */
        public Options(boolean portraits, boolean fillBranches, boolean boxes, double shading, double bark,
                       double marriageLine, boolean transparent, NameEmphasis emphasis, TextFont given,
                       TextFont surname, TextFont dates) {
            this(portraits, fillBranches, boxes, shading, bark, marriageLine, transparent, emphasis, given, surname,
                    dates, Double.NaN);
        }

        /** With the usual fonts. */
        public Options(boolean portraits, boolean fillBranches, boolean boxes, double shading, double bark,
                       double marriageLine, boolean transparent, NameEmphasis emphasis) {
            this(portraits, fillBranches, boxes, shading, bark, marriageLine, transparent, emphasis, null, null, null);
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
                    emphasis, given, surname, dates, cornerRadius);
        }

        public Options withMarriageLine(double value) {
            return new Options(portraits, fillBranches, boxes, shading, bark, value, transparent, emphasis, given,
                    surname, dates, cornerRadius);
        }

        /**
         * Rendered images without a background (transparent, for placing the chart on paper or a picture of
         * one's own); the window always shows the background.
         */
        public Options withTransparentBackground(boolean value) {
            return new Options(portraits, fillBranches, boxes, shading, bark, marriageLine, value, emphasis, given,
                    surname, dates, cornerRadius);
        }

        public Options withNameEmphasis(NameEmphasis value) {
            return new Options(portraits, fillBranches, boxes, shading, bark, marriageLine, transparent, value, given,
                    surname, dates, cornerRadius);
        }

        /** With the corners of the person boxes this round (radius in pixels). */
        public Options withCornerRadius(double value) {
            return new Options(portraits, fillBranches, boxes, shading, bark, marriageLine, transparent, emphasis, given,
                    surname, dates, value);
        }

        /** With the given names, the surname and the dates in these sizes and styles. */
        public Options withFonts(TextFont givenFont, TextFont surnameFont, TextFont datesFont) {
            return new Options(portraits, fillBranches, boxes, shading, bark, marriageLine, transparent, emphasis,
                    givenFont, surnameFont, datesFont, cornerRadius);
        }
    }

    /**
     * A picture taller than the oval is shown from near its top: this share of what does not fit is left out above.
     */
    static final double PORTRAIT_TOP = 0.3;

    /**
     * The lines of text in a box: how high the glyphs of a line reach above its baseline and below it, how far the
     * descenders of a line and the ascenders of the next take, the gap between, and how far the lines stand below the
     * middle of the box (all as shares of the font size, but the gap and the shift in units). The lines keep this
     * far from the box's edges; else they are all made smaller.
     */
    private static final double ASCENT = 0.75;
    private static final double DESCENT = 0.25;
    private static final double LINE_BELOW = 0.35;
    private static final double LINE_ABOVE = 0.8;
    private static final double LINE_GAP = 2;
    private static final double LINE_SHIFT = 2;
    private static final double TEXT_MARGIN = 4;
    /** The large name in a narrow box, as a share of its size in a wide box. */
    private static final float NARROW_LARGE = 14f / 15;
    /** How small a long large name may be made, as a share of its size (wide and narrow boxes). */
    private static final float SHRINK_WIDE = 0.8f;
    private static final float SHRINK_NARROW = 0.75f;

    private static final Color BACKGROUND = new Color(0xF7F3EA);
    private static final Color LINK = new Color(0x8A7A66);
    private static final Color WOOD = new Color(0x8C6B4A);
    private static final Color BARK = new Color(0x5E4630);
    private static final Color WOOD_LIGHT = new Color(0xC9A57A);
    private static final Color WOOD_DARK = new Color(0x4A3423);
    private static final Color LEAF_LIGHT = new Color(0x93B85A);
    private static final Color LEAF_DARK = new Color(0x4C7A2E);
    private static final Color LEAF_EDGE = new Color(0x3B5E24);
    /**
     * The foliage, from its darkest tone to its lightest: muted greens, the shaded layer darker and cooler, the lit
     * one lighter and warmer (a little yellow), so that the tree frames the chart without competing with it. The
     * darkest, coolest one is for leaves inside the tree, in its own shadow.
     */
    private static final Color[] FOLIAGE = {new Color(0x3F584D), new Color(0x4F6A4A), new Color(0x657F56),
            new Color(0x7D9762), new Color(0x9AAE70), new Color(0xB8C383)};
    /** How opaque a leaf of the foliage is (0 to 255): the wood shows through a little. */
    private static final int FOLIAGE_ALPHA = 232;
    /** The foliage's edges, darker than its leaves by this share. */
    private static final double FOLIAGE_EDGE = 0.22;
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

    /**
     * What of the chart is drawn: all of it, or one of two layers that, laid one over the other, give the whole
     * chart (e.g. to print the tree and the boxes separately, or to edit them apart).
     */
    public enum Layer {
        /** The whole chart. */
        ALL,
        /** Only the tree: the wood with its roots, the leaves and the shoots (of the trunk style; nothing else). */
        TREE,
        /** Everything but the tree: the boxes, the marriage seals and all lines (between partners and, in the line
         * styles, between the generations). */
        BOXES
    }

    /** Paints the chart in world coordinates (the caller sets up the transform). */
    public void paint(Graphics2D g, TreeLayout layout, Options options, BranchNode highlighted) {
        paint(g, layout, options, highlighted, Layer.ALL);
    }

    /** Paints {@code layer} of the chart in world coordinates (the caller sets up the transform). */
    public void paint(Graphics2D g, TreeLayout layout, Options options, BranchNode highlighted, Layer layer) {
        if (layout.lineStyle().filled()) {
            if (layer != Layer.BOXES) {
                paintBranches(g, layout, options);
            }
        } else if (layer != Layer.TREE) {
            g.setColor(LINK);                  // the lines are already outlined: one shape for the whole tree
            g.fill(layout.treeShape());
        }
        if (!options.boxes() || layer == Layer.TREE) {
            return;                            // only the tree
        }
        for (Couple c : layout.couples()) {
            paintCoupleConnector(g, c, (float) options.marriageLine(), options.cornerRadius());
        }
        for (BranchNode n : layout.nodes()) {
            paintLabel(g, n, n == highlighted, options);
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
        List<Limb> farBack = new ArrayList<>();
        List<Limb> back = new ArrayList<>();
        List<Limb> front = new ArrayList<>();
        for (Limb limb : layout.limbs()) {
            (limb.behind() ? farBack : limb.inFront() ? front : back).add(limb);
        }
        // first what lies behind the wood: the shoots growing behind their bough (their shaded foliage, their
        // wood and the leaves on their twigs) and the leaves whose twigs pass behind other wood (the wood hides
        // them, as it hides their twigs); then the shaded foliage of the rest, the lit foliage of the shoots behind
        // their bough, the wood, the twigs of the crowns in front of it (where a crown reaches over a bough, its
        // twigs show like its leaves), the leaves on the twigs, the shaded leaves over the wood and the lit
        // foliage over all of it
        List<Leaf> shadeBehind = new ArrayList<>();
        List<Leaf> litBehind = new ArrayList<>();
        List<Leaf> shade = new ArrayList<>();
        List<Leaf> over = new ArrayList<>();
        List<Leaf> lit = new ArrayList<>();
        List<Leaf> behind = new ArrayList<>();
        List<Leaf> inFront = new ArrayList<>();
        for (Leaf leaf : layout.leaves()) {
            switch (leaf.layer()) {
                case SHADE -> (leaf.behind() ? shadeBehind : shade).add(leaf);
                case OVER -> (leaf.behind() ? shadeBehind : over).add(leaf);
                case LIGHT -> (leaf.behind() ? litBehind : lit).add(leaf);
                default -> (leaf.behind() ? behind : inFront).add(leaf);
            }
        }
        double lx = Math.cos(layout.light());
        double ly = Math.sin(layout.light());
        paintFoliage(g, shadeBehind, fill);
        paintWood(g, farBack, options, lx, ly);
        paintLeaves(g, behind, fill);
        paintFoliage(g, shade, fill);
        // the lit foliage of the shoots behind their bough: over the shade of the rest (or it would look dark and
        // flat there), but under the bough
        paintFoliage(g, litBehind, fill);
        paintWood(g, back, options, lx, ly);
        paintWood(g, front, options, lx, ly);
        paintLeaves(g, inFront, fill);
        // some of the shade over the wood: the twigs show only here and there
        paintFoliage(g, over, fill);
        paintFoliage(g, lit, fill);
    }

    /** Outlines, filling, shading and bark of a group of limbs, which together show as one shape. */
    private static void paintWood(Graphics2D g, List<Limb> limbs, Options options, double lx, double ly) {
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
                paintShading(g, limbs, options.shading(), scale, lx, ly);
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
     * A layer of the foliage: plain leaves in a few muted tones, a little transparent, with an edge a little darker
     * than each leaf (or, without filling, only outlined). Unlike the leaves on the twigs they are painted at every
     * scale: together they make the crown.
     */
    private static void paintFoliage(Graphics2D g, List<Leaf> leaves, boolean fill) {
        if (leaves.isEmpty()) {
            return;
        }
        double scale = Math.sqrt(Math.abs(g.getTransform().getDeterminant()));
        boolean edges = !fill || LEAF_MIN_LENGTH * scale >= 3;
        g.setStroke(new BasicStroke(fill ? 0.35f : 0.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Color[] tones = new Color[FOLIAGE.length];
        Color[] rims = new Color[FOLIAGE.length];
        for (int k = 0; k < tones.length; k++) {
            Color c = FOLIAGE[k];
            tones[k] = new Color(c.getRed(), c.getGreen(), c.getBlue(), FOLIAGE_ALPHA);
            rims[k] = new Color((int) (c.getRed() * (1 - FOLIAGE_EDGE)), (int) (c.getGreen() * (1 - FOLIAGE_EDGE)),
                    (int) (c.getBlue() * (1 - FOLIAGE_EDGE)), FOLIAGE_ALPHA);
        }
        for (Leaf leaf : leaves) {
            // tone 0 is the lightest
            int k = (int) Math.round((1 - leaf.tone()) * (tones.length - 1));
            if (fill) {
                g.setColor(tones[k]);
                g.fill(leaf.shape());
            }
            if (edges) {
                g.setColor(fill ? rims[k] : LEAF_EDGE);
                g.draw(leaf.shape());
            }
        }
    }

    /**
     * Shades the wood round, lit from the direction {@code (lx, ly)} (towards the light, screen coordinates): a
     * limb the light falls across in strips from light (the edge facing it) to dark. Light falling along a limb
     * lights it in its middle and leaves both edges darker, and a slanting limb lies in between, so the shading
     * changes smoothly where one limb goes on from another at a different slant. (Light from the left lights an
     * upright limb on its left and falls along a lying one.) Thin limbs are painted first, so where a bough leaves a thicker one it seems to grow from
     * behind it; limbs thinner than about a pixel are left out.
     */
    private static void paintShading(Graphics2D g, List<Limb> limbs, double amount, double scale, double lx,
                                     double ly) {
        List<Limb> thinFirst = new ArrayList<>(limbs);
        thinFirst.sort(java.util.Comparator.comparingDouble(Limb::maxHalfWidth));
        Color[][] colours = new Color[2 * SHADING_STEPS + 1][];
        for (Limb limb : thinFirst) {
            if (limb.maxHalfWidth() * scale < 1.2) {
                continue;
            }
            int step = (int) Math.round(Math.max(-1, Math.min(1, limb.across(lx, ly))) * SHADING_STEPS);
            if (colours[step + SHADING_STEPS] == null) {
                colours[step + SHADING_STEPS] = shades((double) step / SHADING_STEPS, amount);
            }
            Path2D[] bands = limb.bands(SHADING_BANDS);
            for (int k = 0; k < SHADING_BANDS; k++) {
                g.setColor(colours[step + SHADING_STEPS][k]);
                g.fill(bands[k]);
            }
        }
    }

    /** The colours of the strips across a limb the light falls on as {@code across} says (see {@link Limb#across}). */
    private static Color[] shades(double across, double amount) {
        Color[] colours = new Color[SHADING_BANDS];
        double share = Math.abs(across);
        for (int k = 0; k < SHADING_BANDS; k++) {
            double centre = -1 + (2.0 * k + 1) / SHADING_BANDS;          // -1 left edge, 1 right edge
            double sideways = Math.signum(across) * Math.sin(centre * Math.PI / 2);  // lit on the edge facing it
            double along = 1.1 * Math.cos(centre * Math.PI / 2) - 0.6;    // light along it: lit in the middle
            double light = share * sideways + (1 - share) * along;        // 1 lit, -1 in shadow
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
        return renderImage(layout, scale, options, Layer.ALL);
    }

    /**
     * Renders {@code layer} of the chart into an image as {@link #renderImage(TreeLayout, double, Options)} does: the
     * layers of a chart are equally large and lie exactly one over the other. The boxes are always rendered on a
     * transparent background (they are laid over the tree); the tree as {@code options} say.
     */
    public BufferedImage renderImage(TreeLayout layout, double scale, Options options, Layer layer) {
        if (layer == Layer.BOXES) {
            options = options.withTransparentBackground(true);
        }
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
            paint(g, layout, options, null, layer);
        } finally {
            g.dispose();
        }
        return image;
    }

    // ------------------------------------------------------------------ boxes

    private void paintLabel(Graphics2D g, BranchNode node, boolean highlighted, Options options) {
        boolean showPortraits = options.portraits();
        NameEmphasis emphasis = options.emphasis();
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
            double arc = 2 * options.cornerRadius();             // in the box's own units: the root's is drawn larger
            // a wide box on a ring of a fan chart is bent along it (in the box's own, scaled units)
            double bend = node.bend() * scale;
            Shape box = Bend.shape(new RoundRectangle2D.Double(-w / 2, top, w, h, arc, arc), bend);
            Color accent = colorFor(person.sex());
            boolean root = node.isRoot();

            g2.setColor(SHADOW);
            g2.fill(Bend.shape(new RoundRectangle2D.Double(-w / 2 + 1.5, top + 3, w, h, arc, arc), bend));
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
                paintNarrowContent(g2, person, w, top, slot, frame, node.angle() < 0, options);
                if (node.isTruncated()) {
                    paintBud(g2, top - (slot ? LabelGeometry.PORTRAIT_OUT : 0));
                }
                return;
            }
            // the distances inside the box (the usual ones or those chosen for it): without a portrait the text is
            // centred between the margins
            BoxSpacing spacing = node.spacing();
            double textX = (spacing.left() - spacing.right()) / 2;
            double textMax = w - spacing.left() - spacing.right();
            boolean centered = true;
            if (slot) {
                // an upright oval, a little taller than the box, sticking out above and below it
                double px = -w / 2 + spacing.left();
                double py = top - LabelGeometry.PORTRAIT_OUT;
                paintPortrait(g2, person, new Ellipse2D.Double(px, py, LabelGeometry.PORTRAIT_WIDTH,
                        LabelGeometry.PORTRAIT_HEIGHT), frame, bend);
                textX = px + LabelGeometry.PORTRAIT_WIDTH + spacing.gap();
                textMax = w / 2 - spacing.right() - textX;
                centered = false;
            }
            // the given names, the surname and the dates in the fonts set (with the given names emphasised the two
            // names swap theirs: the given names large, made smaller where they are long), as far apart as their
            // sizes ask, together in the middle of the box (all smaller if they would not fit)
            boolean givenLarge = emphasis == NameEmphasis.GIVEN && !person.givenNames().isBlank();
            Font givenFont = options.given().of(fonts.given);
            Font surnameFont = options.surname().of(fonts.surname);
            Font namesFont = givenLarge ? surnameFont : givenFont;
            Font familyFont = givenLarge ? givenFont : surnameFont;
            Font datesFont = options.dates().of(fonts.years);
            double[] lines = lines(top, h, namesFont, familyFont, datesFont);
            double fit = lines[3];
            namesFont = scaled(namesFont, fit);
            familyFont = scaled(familyFont, fit);
            datesFont = scaled(datesFont, fit);
            String given = person.givenNames();
            if (givenLarge) {
                text(g2, given, shrunk(g2, namesFont, given, textMax, SHRINK_WIDE * namesFont.getSize2D()), INK,
                        textX, lines[0], textMax, centered, bend);
                text(g2, person.surname(), familyFont, MUTED, textX, lines[1], textMax, centered, bend);
            } else {
                text(g2, given, namesFont, MUTED, textX, lines[0], textMax, centered, bend);
                text(g2, person.surname().isEmpty() && given.isEmpty() ? person.fullName() : person.surname(),
                        familyFont, INK, textX, lines[1], textMax, centered, bend);
            }
            text(g2, person.lifeSpan(), datesFont, MUTED, textX, lines[2], textMax, centered, bend);

            if (node.isTruncated()) {
                double out = slot ? LabelGeometry.PORTRAIT_OUT : 0;
                paintBud(g2, top - out);
            }
        } finally {
            g2.dispose();
        }
    }

    /**
     * How wide the text of a person's wide box is when drawn with {@code options}: its names (the wider of the given
     * names and the surname) and its dates, in the fonts and sizes set, as {@link #paintLabel} draws them in a box of
     * the usual height. The layout fits the boxes hanging below a chart to it
     * ({@link com.bw.jAncestryChart.layout.GenerationLayout#withTextWidth}).
     */
    public static Function<Person, LabelGeometry.TextWidth> textWidth(Options options) {
        Fonts fonts = Fonts.get();
        return person -> {
            boolean givenLarge = options.emphasis() == NameEmphasis.GIVEN && !person.givenNames().isBlank();
            Font givenFont = options.given().of(fonts.given);
            Font surnameFont = options.surname().of(fonts.surname);
            Font namesFont = givenLarge ? surnameFont : givenFont;
            Font familyFont = givenLarge ? givenFont : surnameFont;
            Font datesFont = options.dates().of(fonts.years);
            double h = LabelGeometry.HEIGHT;
            double fit = lines(-h / 2, h, namesFont, familyFont, datesFont)[3];
            String given = person.givenNames();
            String family = !givenLarge && person.surname().isEmpty() && given.isEmpty() ? person.fullName()
                    : person.surname();
            return new LabelGeometry.TextWidth(Math.max(fonts.width(scaled(namesFont, fit), given),
                    fonts.width(scaled(familyFont, fit), family)), fonts.width(scaled(datesFont, fit), person.lifeSpan()));
        };
    }

    /**
     * Content of a narrow upright box: the portrait on top (sticking out above), then the given names in
     * up to two lines, the surname (shrunk to fit) and the years, all centred. With the given names emphasised,
     * they are the large ones (each line shrunk to fit) and the surname is small.
     *
     * @param downwards the text reads from top to bottom (otherwise from bottom to top)
     */
    private void paintNarrowContent(Graphics2D g, Person person, double w, double top, boolean slot, Color frame,
                                    boolean downwards, Options options) {
        double textTop = top;
        if (slot) {
            paintPortrait(g, person, new Ellipse2D.Double(-LabelGeometry.PORTRAIT_WIDTH / 2,
                    top - LabelGeometry.PORTRAIT_OUT, LabelGeometry.PORTRAIT_WIDTH, LabelGeometry.PORTRAIT_HEIGHT),
                    frame);
            textTop = top + LabelGeometry.NARROW_PORTRAIT;
        }
        // the text is rotated by 90 degrees (reads bottom to top); each line becomes a column
        double max = LabelGeometry.NARROW_TEXT - 14;
        boolean givenLarge = options.emphasis() == NameEmphasis.GIVEN && !person.givenNames().isBlank();
        Font givenFont = options.given().of(fonts.given);
        // the large name a little smaller than in a wide box: the narrow box has less room
        Font large = options.surname().of(fonts.surname);
        large = large.deriveFont(large.getSize2D() * NARROW_LARGE);
        Font namesFont = givenLarge ? large : givenFont;
        Font familyFont = givenLarge ? givenFont : large;
        Font datesFont = options.dates().of(fonts.years);
        List<String> given = wrap(g, person.givenNames(), namesFont, max, 2);
        String surname = person.surname().isEmpty() && person.givenNames().isEmpty()
                ? person.fullName() : person.surname();
        // the columns: the lines of the given names, the surname, the dates; as far apart as their sizes ask, across
        // the box (all smaller if they would not fit)
        Font[] columns = new Font[given.size() + 2];
        for (int i = 0; i < given.size(); i++) {
            columns[i] = namesFont;
        }
        columns[given.size()] = familyFont;
        columns[given.size() + 1] = datesFont;
        double[] at = lines(-LabelGeometry.NARROW_WIDTH / 2, LabelGeometry.NARROW_WIDTH, columns);
        double fit = at[columns.length];
        namesFont = scaled(namesFont, fit);
        familyFont = scaled(familyFont, fit);
        datesFont = scaled(datesFont, fit);
        // the first line is the leftmost column when reading upwards, the rightmost when reading downwards
        double way = downwards ? -1 : 1;
        double middle = textTop + LabelGeometry.NARROW_TEXT / 2;
        for (int i = 0; i < given.size(); i++) {
            String line = given.get(i);
            if (givenLarge) {
                rotatedText(g, line, shrunk(g, namesFont, line, max, SHRINK_NARROW * namesFont.getSize2D()), INK,
                        way * at[i], middle, max, downwards);
            } else {
                rotatedText(g, line, namesFont, MUTED, way * at[i], middle, max, downwards);
            }
        }
        double x = way * at[given.size()];
        if (givenLarge) {
            rotatedText(g, surname, familyFont, MUTED, x, middle, max, downwards);
        } else {
            rotatedText(g, surname, shrunk(g, familyFont, surname, max, SHRINK_NARROW * familyFont.getSize2D()), INK,
                    x, middle, max, downwards);
        }
        rotatedText(g, person.lifeSpan(), datesFont, MUTED, way * at[given.size() + 1], middle, max, downwards);
    }

    /**
     * Where lines of text in these fonts stand, one below the other, together in the middle of the room from
     * {@code from} on, {@code room} high (a little below the middle, as the eye expects; across a narrow box the
     * lines are columns): their baselines, and last the factor all sizes are scaled by so that the lines fit in
     * (1 if they do).
     */
    static double[] lines(double from, double room, Font... fonts) {
        int n = fonts.length;
        double block = ASCENT * fonts[0].getSize2D() + DESCENT * fonts[n - 1].getSize2D();
        for (int i = 1; i < n; i++) {
            block += step(fonts[i - 1], fonts[i]);
        }
        double fit = Math.min(1, (room - 2 * TEXT_MARGIN) / block);
        double slack = room - block * fit;
        double[] at = new double[n + 1];
        double y = from + slack / 2 + Math.min(LINE_SHIFT, slack / 4) + ASCENT * fonts[0].getSize2D() * fit;
        at[0] = y;
        for (int i = 1; i < n; i++) {
            y += step(fonts[i - 1], fonts[i]) * fit;
            at[i] = y;
        }
        at[n] = fit;
        return at;
    }

    /** From the baseline of a line in {@code above} to that of the next line, in {@code below}. */
    private static double step(Font above, Font below) {
        return LINE_BELOW * above.getSize2D() + LINE_ABOVE * below.getSize2D() + LINE_GAP;
    }

    private static Font scaled(Font font, double factor) {
        return factor == 1 ? font : font.deriveFont((float) (font.getSize2D() * factor));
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
                    oval.getY() + (dh - image.getHeight() * s) * PORTRAIT_TOP);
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
     * The line joining two partners, from the edge of one box to the edge of the other, or the bracket over a partner
     * to one further out; {@code width} in pixels. The line runs on into both boxes as far as their corners are
     * rounded ({@code cornerRadius}): the boxes, drawn over it, end it at their outline, also where it meets them at
     * a rounded corner (touching boxes show it only in the notch between their corners).
     */
    private static void paintCoupleConnector(Graphics2D g, Couple c, float width, double cornerRadius) {
        g.setColor(c.hasSeal() ? GOLD : LINK);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (c.bracket() != null) {
            g.draw(c.bracket());
            return;
        }
        double into = cornerRadius + 1;
        double intoFirst = c.first().isNarrow() ? into : into * LabelGeometry.scale(c.first());
        double intoSecond = c.second().isNarrow() ? into : into * LabelGeometry.scale(c.second());
        if (c.line() != null) {
            // in a fan chart it follows the ring; partners too close for the seal between them may still stand
            // apart there (their seal at their inner corners): the line joins them as it does in the rows
            g.draw(extended(c.line(), intoFirst, intoSecond));
            return;
        }
        double from = c.first().x() + c.first().width() / 2;
        double to = c.second().x() - c.second().width() / 2;
        g.draw(new Line2D.Double(from - intoFirst, c.y(), to + intoSecond, c.y()));
    }

    /** {@code line} running on straight beyond its start by {@code atStart} and beyond its end by {@code atEnd}. */
    static Path2D extended(Shape line, double atStart, double atEnd) {
        List<Point2D.Double> points = new ArrayList<>();
        double[] c = new double[6];
        for (PathIterator it = line.getPathIterator(null, 0.25); !it.isDone(); it.next()) {
            if (it.currentSegment(c) != PathIterator.SEG_CLOSE) {
                Point2D.Double p = new Point2D.Double(c[0], c[1]);
                if (points.isEmpty() || points.get(points.size() - 1).distance(p) > 1e-9) {
                    points.add(p);
                }
            }
        }
        Path2D.Double path = new Path2D.Double();
        if (points.size() < 2) {
            return path;
        }
        Point2D.Double a = points.get(0);
        Point2D.Double b = points.get(1);
        double d = a.distance(b);
        path.moveTo(a.x + (a.x - b.x) / d * atStart, a.y + (a.y - b.y) / d * atStart);
        for (Point2D.Double p : points) {
            path.lineTo(p.x, p.y);
        }
        Point2D.Double y = points.get(points.size() - 1);
        Point2D.Double z = points.get(points.size() - 2);
        d = y.distance(z);
        path.lineTo(y.x + (y.x - z.x) / d * atEnd, y.y + (y.y - z.y) / d * atEnd);
        return path;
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
