package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.model.Family;
import com.bw.jAncestryChart.model.Person;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Places the people of a {@link BranchNode} tree in generation rows: every generation is one row, and
 * partners stand side by side in the same row with their marriage between them. Ancestors and
 * descendants both grow upwards from the root: a descendant chart is laid out growing downwards and then
 * turned upside down (the boxes' contents stay upright, and seals stay at the lower edge of couples).
 *
 * <ol>
 *   <li>Each person forms a <em>row group</em> with their partner boxes: the first partner to the right,
 *       the second to the left, and so on. Partners stand close together, with the marriage seal in the
 *       middle at their lower edge: {@link Settings#coupleGap()} apart for wide boxes, touching for the
 *       narrow upright boxes used from {@link Settings#compactFrom()} on. Divorced partners keep a gap
 *       wide enough for the seal. A third or later partner cannot stand next to the person: they stand
 *       outside the partner on that side, and a bracket leads from the person over that partner's head
 *       to them, with the seal on it above the gap between the two partners.</li>
 *   <li>Bottom-up, the subtrees of a person's parents (or children) are packed side by side as tightly
 *       as their outlines allow, row by row (as in Reingold&ndash;Tilford tree drawing). Packing is done
 *       from the left and from the right and the two results are averaged, so the drawing of a mirrored
 *       tree is the mirrored drawing and small families are spread evenly between large ones.</li>
 *   <li>In an ancestor chart with {@link LineStyle#STRAIGHT} lines the parents stand right above their
 *       child, so every line is straight. Married parents stand close if their own ancestors leave room
 *       for it; otherwise (and if divorced) they stand apart, joined by a connector with the seal on it, and
 *       the child may sit anywhere along that connector, as close as possible to the middle of the
 *       child's own ancestors. With the other line styles married parents always stand close and centred
 *       between the spots right above their own parents; the lines bend to reach them. In a descendant
 *       chart the children of each couple are centred under that couple's seal (above it, once the chart
 *       is turned upright).</li>
 *   <li>Rows are stacked with a fixed gap; lines lead from each couple (or single parent) to the
 *       children.</li>
 * </ol>
 */
public final class GenerationLayout {

    /**
     * The outline of the tree's crown ({@link Envelope}) reaches this far beyond the boxes at the sides and beyond
     * the first and last row, as shares of the height a crown wants.
     */
    private static final double ENVELOPE_SIDES = 0.3;
    private static final double ENVELOPE_ENDS = 1.0;

    /**
     * @param portraits   reserve room for portraits on the boxes
     * @param marriages   show marriage seals between partners
     * @param spacing     distance between neighbours and between rows: 1 = normal, from
     *                    {@value #MIN_SPACING} to {@value #MAX_SPACING}
     * @param compactFrom   first generation drawn with narrow upright boxes
     * @param lineStyle     how parents and children are connected; {@link LineStyle#STRAIGHT}: ancestors
     *                      stand right above their child, moving apart where their own parents need the
     *                      room; otherwise married parents always stand close and the lines bend (or curve)
     * @param coupleGap     gap between the wide boxes of a married couple, from 0 (touching) to
     *                      {@value #MAX_COUPLE_GAP}; narrow boxes always touch
     * @param thickness     trunk lines: factor for the width of the branches, from
     *                      {@value #MIN_THICKNESS} to {@value #MAX_THICKNESS} (1 = normal)
     * @param lineWidth     the other line styles: width of the lines in pixels, from {@value #MIN_LINE_WIDTH}
     *                      to {@value #MAX_LINE_WIDTH}
     * @param growth        trunk lines: how naturally the wood grows (sway, irregular thickness, collars)
     * @param shape         trunk lines: generations in straight rows or in half-rings around the root (the
     *                      other line styles always use rows)
     * @param seal          how the marriage seals show the date
     * @param portraitInset distance of the portrait from the left edge of a wide box, from
     *                      {@value LabelGeometry#MIN_PORTRAIT_INSET} to {@value LabelGeometry#MAX_PORTRAIT_INSET}
     *                      (the box grows or shrinks with it)
     */
    public record Settings(boolean portraits, boolean marriages, double spacing, int compactFrom,
                           LineStyle lineStyle, double coupleGap, double thickness, double lineWidth,
                           Growth growth, ChartShape shape, SealStyle seal, double portraitInset) {

        public static final double MIN_SPACING = 0.5;
        public static final double MAX_SPACING = 3;
        public static final int DEFAULT_COMPACT_FROM = 4;
        public static final double DEFAULT_COUPLE_GAP = 12;
        public static final double MAX_COUPLE_GAP = 100;
        public static final double MIN_THICKNESS = 0.25;
        public static final double MAX_THICKNESS = 4;
        public static final double DEFAULT_LINE_WIDTH = 1.5;
        public static final double MIN_LINE_WIDTH = 0.5;
        public static final double MAX_LINE_WIDTH = 8;

        public Settings {
            spacing = Double.isNaN(spacing) ? 1 : Math.max(MIN_SPACING, Math.min(MAX_SPACING, spacing));
            compactFrom = Math.max(1, compactFrom);
            lineStyle = lineStyle == null ? LineStyle.STRAIGHT : lineStyle;
            coupleGap = Double.isNaN(coupleGap) ? DEFAULT_COUPLE_GAP : Math.max(0, Math.min(MAX_COUPLE_GAP, coupleGap));
            thickness = Double.isNaN(thickness) ? 1 : Math.max(MIN_THICKNESS, Math.min(MAX_THICKNESS, thickness));
            lineWidth = Double.isNaN(lineWidth) ? DEFAULT_LINE_WIDTH
                    : Math.max(MIN_LINE_WIDTH, Math.min(MAX_LINE_WIDTH, lineWidth));
            growth = growth == null ? Growth.defaults() : growth;
            shape = shape == null ? ChartShape.STANDARD : shape;
            seal = seal == null ? SealStyle.TWO_LINES : seal;
            portraitInset = Double.isNaN(portraitInset) ? LabelGeometry.PORTRAIT_INSET
                    : Math.max(LabelGeometry.MIN_PORTRAIT_INSET, Math.min(LabelGeometry.MAX_PORTRAIT_INSET, portraitInset));
        }

        /** With the portrait as far from the left edge of its box as usual. */
        public Settings(boolean portraits, boolean marriages, double spacing, int compactFrom,
                        LineStyle lineStyle, double coupleGap, double thickness, double lineWidth, Growth growth,
                        ChartShape shape, SealStyle seal) {
            this(portraits, marriages, spacing, compactFrom, lineStyle, coupleGap, thickness, lineWidth, growth, shape,
                    seal, Double.NaN);
        }

        /** In straight rows. */
        public Settings(boolean portraits, boolean marriages, double spacing, int compactFrom,
                        LineStyle lineStyle, double coupleGap, double thickness, double lineWidth, Growth growth) {
            this(portraits, marriages, spacing, compactFrom, lineStyle, coupleGap, thickness, lineWidth, growth,
                    ChartShape.STANDARD, null);
        }

        /** {@code true} if the chart is laid out as a fan (only the trunk style can be). */
        public boolean fan() {
            return shape == ChartShape.FAN && lineStyle.filled();
        }

        public static Settings defaults() {
            return new Settings(true, true, 1, DEFAULT_COMPACT_FROM, LineStyle.STRAIGHT, DEFAULT_COUPLE_GAP, 1,
                    DEFAULT_LINE_WIDTH, Growth.defaults());
        }

        public Settings withPortraits(boolean value) {
            return new Settings(value, marriages, spacing, compactFrom, lineStyle, coupleGap, thickness, lineWidth, growth, shape, seal, portraitInset);
        }

        public Settings withMarriages(boolean value) {
            return new Settings(portraits, value, spacing, compactFrom, lineStyle, coupleGap, thickness, lineWidth, growth, shape, seal, portraitInset);
        }

        public Settings withSpacing(double value) {
            return new Settings(portraits, marriages, value, compactFrom, lineStyle, coupleGap, thickness, lineWidth, growth, shape, seal, portraitInset);
        }

        public Settings withCompactFrom(int value) {
            return new Settings(portraits, marriages, spacing, value, lineStyle, coupleGap, thickness, lineWidth, growth, shape, seal, portraitInset);
        }

        public Settings withLineStyle(LineStyle value) {
            return new Settings(portraits, marriages, spacing, compactFrom, value, coupleGap, thickness, lineWidth, growth, shape, seal, portraitInset);
        }

        public Settings withCoupleGap(double value) {
            return new Settings(portraits, marriages, spacing, compactFrom, lineStyle, value, thickness, lineWidth, growth, shape, seal, portraitInset);
        }

        public Settings withThickness(double value) {
            return new Settings(portraits, marriages, spacing, compactFrom, lineStyle, coupleGap, value, lineWidth, growth, shape, seal, portraitInset);
        }

        public Settings withLineWidth(double value) {
            return new Settings(portraits, marriages, spacing, compactFrom, lineStyle, coupleGap, thickness, value, growth, shape, seal, portraitInset);
        }

        public Settings withGrowth(Growth value) {
            return new Settings(portraits, marriages, spacing, compactFrom, lineStyle, coupleGap, thickness, lineWidth, value, shape, seal, portraitInset);
        }

        public Settings withShape(ChartShape value) {
            return new Settings(portraits, marriages, spacing, compactFrom, lineStyle, coupleGap, thickness, lineWidth, growth, value, seal, portraitInset);
        }

        public Settings withSeal(SealStyle value) {
            return new Settings(portraits, marriages, spacing, compactFrom, lineStyle, coupleGap, thickness, lineWidth, growth, shape, value, portraitInset);
        }

        public Settings withPortraitInset(double value) {
            return new Settings(portraits, marriages, spacing, compactFrom, lineStyle, coupleGap, thickness, lineWidth, growth, shape, seal, value);
        }
    }

    /**
     * The roots below the root person's box ({@link Roots}), where the trunk stands: at the start of the bough
     * that leaves the root's row nearest to the root.
     *
     * @param dir 1: below the box on the screen, -1: above it (a chart that is turned upright afterwards)
     */
    private void growRoots(BranchNode root, List<BranchNode> nodes, List<Limb> boughs, double dir,
                           List<Limb> limbs) {
        Growth growth = settings.growth();
        if (growth.rootLength() <= 0 || boughs.isEmpty()) {
            return;
        }
        Limb foot = null;
        double nearest = Double.MAX_VALUE;
        for (Limb b : boughs) {
            double d = Math.hypot(b.x(0) - root.x, b.y(0) - root.y);
            if (d < nearest) {
                nearest = d;
                foot = b;
            }
        }
        double x = foot.x(0);
        // the roots come out below every box of the root's row the trunk passes behind
        double edge = dir > 0 ? root.y + root.height / 2 : root.y - root.height / 2;
        List<Rectangle2D> boxes = new ArrayList<>();
        for (BranchNode n : nodes) {
            Rectangle2D b = n.outline().getBounds2D();
            if (n.generation() == 0 && b.getMinX() < x && x < b.getMaxX()) {
                // the roots start behind this box
                edge = dir > 0 ? Math.max(edge, b.getMaxY()) : Math.min(edge, b.getMinY());
            } else {
                boxes.add(b);
            }
        }
        // they start where the trunk starts (so the wood is one piece), as thick as it is there
        Roots.grow(x, edge, foot.y(0), dir, 2 * foot.halfWidth(0), root.width, growth.rootWidth(),
                growth.rootLength(), boxes, root.person().id().hashCode(), limbs);
    }

    /** Free space between neighbouring boxes in a row (at spacing 1). */
    static final double GAP = 24;
    /** Free space between two rows (at spacing 1); the lines to the children run here. */
    static final double ROW_GAP = 64;
    /** Least gap between two partners who stand apart, when no seal is shown. */
    static final double COUPLE_GAP = 40;
    /** Visible connector on each side of a seal. */
    static final double CONNECTOR = 14;
    /** Vertical distance between the horizontal lines of different families of one person. */
    private static final double BUS_STEP = 8;
    /**
     * Height of the first bracket to a partner further out, above the top of the row (with one-line seals;
     * taller seals raise it by the difference, so they stay clear of the row).
     */
    static final double BRACKET_RISE = 18;
    /** Vertical distance between nested brackets (with one-line seals, like {@link #BRACKET_RISE}). */
    static final double BRACKET_STEP = 24;
    /** Distance of a bracket's foot from the side of the person's box. */
    private static final double BRACKET_INSET = 16;

    private final Settings settings;
    /** While a fan is laid out: where its boxes stand (decides which partners stand close). */
    private Fan fan;
    private TreeMode mode;
    /** The chart hangs down from the root's row (the other way, below another chart; see {@link #layout(BranchNode, TreeMode, BranchNode)}). */
    private boolean hanging;
    /** Roots grow below the root person's box (not where the other way hangs there). */
    private boolean roots = true;
    /** People whose first partner stands to their left (not to their right); see {@link #innerSides}. */
    private final Set<BranchNode> partnersLeft = Collections.newSetFromMap(new IdentityHashMap<>());
    /** How wide the text of a person's box is (the widest of its lines); sizes the boxes hanging below. */
    private Function<Person, LabelGeometry.TextWidth> textWidth = LabelGeometry::textWidth;
    /** The distances chosen by hand for a person's box, or {@code null} for the usual ones. */
    private Function<Person, BoxSpacing> spacings = p -> null;

    public GenerationLayout(Settings settings) {
        this.settings = Objects.requireNonNull(settings);
    }

    /**
     * Measures the text of the boxes with {@code measure} (its names and its dates, in the fonts the renderer draws
     * with) instead of the usual fonts. Only the boxes hanging below the chart depend on it
     * ({@link #layout(BranchNode, TreeMode, BranchNode)}).
     */
    public GenerationLayout withTextWidth(Function<Person, LabelGeometry.TextWidth> measure) {
        textWidth = Objects.requireNonNull(measure);
        return this;
    }

    /**
     * Gives the boxes of the people {@code own} knows the distances chosen for them by hand ({@link BoxSpacing}; it
     * answers {@code null} for the others, which keep the usual ones).
     */
    public GenerationLayout withBoxSpacings(Function<Person, BoxSpacing> own) {
        spacings = Objects.requireNonNull(own);
        return this;
    }

    /**
     * The chart, with the other way hanging below the root person's box instead of the roots: in an ancestor
     * chart the root's descendants, in a descendant chart their ancestors. The other way is laid out in rows
     * (also below a fan), its wood hangs down like roots: no crowns, leaves or shoots.
     *
     * @param opposite the tree of the other way, from the same person ({@link TreeBuilder} with the other mode);
     *                 {@code null} or nobody beyond the person: the chart alone, with its roots
     */
    public TreeLayout layout(BranchNode root, TreeMode mode, BranchNode opposite) {
        if (opposite == null || opposite.outer.isEmpty()) {
            return layout(root, mode);
        }
        TreeLayout chart;
        roots = false;
        try {
            chart = layout(root, mode);
        } finally {
            roots = true;
        }
        Growth g = settings.growth();
        Growth bare = new Growth(g.sway(), g.irregularity(), g.collar(), 0, 0, g.shootLength(), g.rootWidth(), 0,
                g.density(), false, g.uniformLight(), g.lightFrom(), g.crownWidth(), 0);
        GenerationLayout other = new GenerationLayout(settings.withShape(ChartShape.STANDARD).withGrowth(bare));
        other.hanging = true;
        other.textWidth = textWidth;
        other.spacings = spacings;
        TreeLayout below = other.layout(opposite,
                mode == TreeMode.ANCESTORS ? TreeMode.DESCENDANTS : TreeMode.ANCESTORS);
        return join(chart, below);
    }

    /**
     * The chart with the other way below it: moved so that its root person's box is the chart's (that box is
     * only shown once), without leaves. Both show the root person's partners beside them; they are taken from
     * the descendants, whose wood leaves from the seals between them.
     */
    private TreeLayout join(TreeLayout chart, TreeLayout below) {
        BranchNode root = chart.root();
        BranchNode twin = below.root();
        double dx = root.x - twin.x;
        double dy = root.y - twin.y;
        AffineTransform move = AffineTransform.getTranslateInstance(dx, dy);
        // the root's partners shown twice: those of the ancestors are left out
        Set<BranchNode> left = Collections.newSetFromMap(new IdentityHashMap<>());
        left.add(twin);
        left.addAll(chart.mode() == TreeMode.ANCESTORS ? root.partners : twin.partners);
        List<BranchNode> nodes = new ArrayList<>();
        for (BranchNode n : chart.nodes()) {
            if (!left.contains(n)) {
                nodes.add(n);
            }
        }
        for (BranchNode n : below.nodes()) {
            if (!left.contains(n)) {
                n.x += dx;
                n.y += dy;
                nodes.add(n);
            }
        }
        List<Couple> couples = new ArrayList<>();
        for (Couple c : chart.couples()) {
            if (!left.contains(c.first()) && !left.contains(c.second())) {
                couples.add(c);
            }
        }
        for (Couple c : below.couples()) {
            if (left.contains(c.first()) && c.first() != twin || left.contains(c.second()) && c.second() != twin) {
                continue;
            }
            couples.add(new Couple(c.family(), c.first() == twin ? root : c.first(),
                    c.second() == twin ? root : c.second(), c.x() + dx, c.y() + dy, c.sealWidth(), c.glued(),
                    c.bracket() == null ? null : new Path2D.Double(c.bracket(), move), c.angle(),
                    c.line() == null ? null : new Path2D.Double(c.line(), move), c.bend(), c.sealStyle()));
        }
        List<Path2D> links = new ArrayList<>(chart.links());
        below.links().forEach(l -> links.add(new Path2D.Double(l, move)));
        List<Limb> limbs = new ArrayList<>(chart.limbs());
        below.limbs().forEach(l -> limbs.add(l.transformed(move)));
        Rectangle2D bounds = chart.bounds().getBounds2D();
        bounds.add(move.createTransformedShape(below.bounds()).getBounds2D());
        Supplier<Path2D> treeShape = settings.lineStyle().filled()
                ? () -> silhouette(limbs.stream().map(l -> (Shape) l.outline()).toList(), true, 0)
                : () -> silhouette(new ArrayList<>(links), false, settings.lineWidth());
        return new TreeLayout(root, chart.mode(), nodes, couples, links, bounds, chart.maxGeneration(),
                chart.showsMarriages(), chart.lineStyle(), treeShape, limbs, chart.leaves(), chart.light())
                .withGenerationsBelow(below.maxGeneration());
    }

    public TreeLayout layout(BranchNode root, TreeMode mode) {
        LabelGeometry.assignSizes(root, settings.portraits(), settings.compactFrom(),
                settings.marriages() ? settings.seal().tallest() : 0, settings.portraitInset(), spacings);
        partnersLeft.clear();
        if (hanging && mode == TreeMode.DESCENDANTS) {
            innerSides(root);
        }
        if (hanging) {
            fitWidths(root, mode);
        }
        arrange(root, mode);
        Map<BranchNode, Double> sealX = new IdentityHashMap<>();
        place(root, 0, sealX);

        List<List<BranchNode>> rows = rows(root);
        Rows r = stackRows(rows, mode);
        List<BranchNode> nodes = new ArrayList<>();
        rows.forEach(nodes::addAll);
        this.mode = mode;
        fan = null;
        if (settings.fan() && rows.size() > 1) {
            // a fan: every generation on a half-ring around the root. First the boxes are given their places on
            // the rings; the wood is then grown between them in the rows and bent into the fan with them.
            Fan f = new Fan(rows, r.y(), r.above(), r.below(), mode == TreeMode.ANCESTORS,
                    ROW_GAP * settings.spacing(), gap(), this::fanGap, footX(root, mode, sealX));
            if (f.bends()) {
                Map<BranchNode, Double> before = new IdentityHashMap<>();
                nodes.forEach(n -> before.put(n, n.x));
                f.moveBoxes();
                f.restack(rows, r.y());
                // a seal between partners keeps its share of the gap between them
                sealX.replaceAll((p, x) -> {
                    BranchNode n = p.inner();
                    double from = before.get(n);
                    double to = before.get(p);
                    double t = Math.abs(to - from) < 1e-9 ? 0.5 : (x - from) / (to - from);
                    return n.x + t * (p.x - n.x);
                });
                fan = f;
            }
        }

        List<Couple> couples = new ArrayList<>();
        Map<BranchNode, Couple> byPartner = new IdentityHashMap<>();    // partner box -> couple
        Map<BranchNode, Couple> byChild = new IdentityHashMap<>();      // ancestors: child -> parents
        for (BranchNode n : nodes) {
            for (int i = 0; i < n.partners.size(); i++) {
                BranchNode p = n.partners.get(i);
                boolean left = p.x < n.x;
                int level = level(i);
                Couple c = level == 0
                        ? couple(p.partnerFamily(), left ? p : n, left ? n : p, sealX.get(p))
                        : bracketCouple(n, p, level, sealX.get(p), r);
                couples.add(c);
                byPartner.put(p, c);
            }
            if (mode == TreeMode.ANCESTORS && n.parentFamily != null) {
                // the seal sits in the middle between close parents, otherwise right above the child,
                // but always on the connector between them: with bent or curved lines the child may have
                // moved away (towards its own partner) from under its parents
                BranchNode a = n.outer.get(0);
                BranchNode b = n.outer.get(1);
                double from = a.x + a.width / 2;
                double to = b.x - b.width / 2;
                double x;
                if (close(n.parentFamily, a, b)) {
                    x = (from + to) / 2;
                } else {
                    double margin = CONNECTOR + sealWidth(n.parentFamily, a) / 2;
                    x = from + margin <= to - margin ? Math.max(from + margin, Math.min(to - margin, n.x))
                            : (from + to) / 2;
                }
                Couple c = couple(n.parentFamily, a, b, x);
                couples.add(c);
                byChild.put(n, c);
            }
        }

        List<Path2D> links = new ArrayList<>();
        List<Limb> limbs = new ArrayList<>();
        List<Shape> connectors = new ArrayList<>();
        List<Leaf> leaves = new ArrayList<>();
        WoodenTree wood = new WoodenTree(settings.thickness(), settings.growth(), nodes, fan != null, hanging);
        for (BranchNode n : nodes) {
            if (n.outer.isEmpty()) {
                continue;
            }
            double mid = r.between(n.generation());
            if (settings.lineStyle().filled()) {
                if (mode == TreeMode.ANCESTORS) {
                    wood.ancestors(n, links, limbs, leaves);
                } else {
                    wood.descendants(n, byPartner, links, limbs, connectors, leaves);
                }
            } else if (mode == TreeMode.ANCESTORS) {
                links.add(ancestorLink(n, byChild.get(n), mid, settings.lineStyle().curved()));
            } else {
                links.addAll(descendantLinks(n, byPartner, mid, settings.lineStyle().curved(), !hanging));
            }
        }

        // the twigs and the foliage grow in stages (exchangeable: TreeSpecies), each at its point of the layout
        Growth growth = settings.growth();
        boolean filled = settings.lineStyle().filled();
        TreeSpecies species = TreeSpecies.standard(growth);
        Branches branches = new Branches(limbs, leaves);
        double wanted = Crowns.wanted(growth.foliage());
        if (filled) {
            // the crowns, in the rows; the crown of the whole tree keeps within a rounded outline around the boxes
            double rowLight = Crowns.light(mode == TreeMode.ANCESTORS ? -1 : 1);
            branches.grow(species.crowns(), Branches.Kind.CROWN, new GrowContext(growth, nodes, couples,
                    (x, y) -> rowLight, Envelope.around(nodes, ENVELOPE_SIDES * wanted, ENVELOPE_ENDS * wanted), null,
                    List.of(), wood));
        }
        Fan fan = this.fan;
        this.fan = null;
        Map<Limb, Limb> bent = null;
        if (fan != null) {
            // the rows, their wood and their crowns are bent into half-rings around the root
            bent = bend(fan, mode == TreeMode.ANCESTORS ? -1 : 1, nodes, couples, links, limbs, leaves,
                    branches.twigBoxes(), branches.leafBoxes());
        }
        Supplier<Path2D> treeShape;
        if (filled && roots && !hanging) {
            // the roots below the root person's box (the wood is in its place now, also in a fan; a descendant
            // chart in rows still hangs downwards and is turned upright below)
            List<Limb> trunk = fan != null ? wood.boughs().stream().map(bent::get).toList() : wood.boughs();
            growRoots(root, nodes, trunk, fan == null && mode == TreeMode.DESCENDANTS ? -1 : 1, limbs);
        }
        // the boughs as they stand now (bent in a fan), with the box each leads to and how far it is from the crowns
        List<Bough> boughs = new ArrayList<>();
        Map<BranchNode, Integer> ranks = new IdentityHashMap<>();
        for (Limb b : wood.boughs()) {
            BranchNode box = wood.owner(b);
            boughs.add(new Bough(fan != null ? bent.get(b) : b, box,
                    box == null ? Integer.MAX_VALUE : rank(box, ranks)));
        }
        if (filled) {
            // shoots decorate the free space inside the chart (they do not make it bigger)
            Rectangle2D b = bounds(nodes, couples, limbs, leaves);
            Rectangle2D area = new Rectangle2D.Double(b.getX() - 24, b.getY() - 24, b.getWidth() + 48,
                    b.getHeight() + 48);
            // in a fan the light comes from outside, all around
            double dirLight = Crowns.light(mode == TreeMode.ANCESTORS ? -1 : 1);
            branches.grow(species.shoots(), Branches.Kind.SHOOT, new GrowContext(growth, nodes, couples,
                    fan != null ? fan::light : (x, y) -> dirLight, null, area, boughs, wood));
        }
        if (fan == null && (mode == TreeMode.DESCENDANTS) != hanging) {
            // descendants are laid out growing downwards; turned upside down they grow up from the root
            // like a tree (the contents of the boxes stay upright). Hanging below another chart, it is the
            // other way round: ancestors are turned to hang down, descendants already do
            mirror(nodes, couples, links, limbs, leaves);
            boughs.replaceAll(Bough::mirrored);
        }
        if (filled) {
            // twigs grow from the boughs into the gaps of the crown; only now, with everything in its place (turning
            // a descendant chart upright moves the seals of partners standing close to their boxes' edge)
            double up = Crowns.light(-1);
            branches.grow(species.filling(), Branches.Kind.FILLING, new GrowContext(growth, nodes, couples,
                    fan != null ? fan::light : (x, y) -> up,
                    Envelope.around(nodes, ENVELOPE_SIDES * wanted, ENVELOPE_ENDS * wanted), null, boughs, wood));
            // the foliage grows from the leaves on the twigs, which only gave the crowns and shoots their shape;
            // it is lit on the screen (after the mirroring): from one side for the whole chart, or every crown from
            // above (in a fan from outside)
            double uniform = growth.lightAngle();
            Shoots.Light light = growth.uniformLight() ? (x, y) -> uniform
                    : fan != null ? fan::light : (x, y) -> -Math.PI / 2;
            List<Leaf> foliage = species.foliage().grow(new GrowContext(growth, nodes, couples, light, null, null,
                    boughs, wood), branches);
            leaves.clear();
            leaves.addAll(foliage);
        }
        Rectangle2D bounds = bounds(nodes, couples, limbs, leaves);
        if (settings.lineStyle().filled()) {
            // the wood is painted limb by limb; merging it is slow and only done if someone asks for it
            treeShape = () -> silhouette(limbs.stream().map(l -> (Shape) l.outline()).toList(), true, 0);
        } else {
            Path2D lines = silhouette(new ArrayList<>(links), false, settings.lineWidth());
            bounds.add(lines.getBounds2D());
            treeShape = () -> lines;
        }
        double pad = 30;
        bounds.setRect(bounds.getX() - pad, bounds.getY() - pad, bounds.getWidth() + 2 * pad,
                bounds.getHeight() + 2 * pad);
        return new TreeLayout(root, mode, nodes, couples, links, bounds, rows.size() - 1, settings.marriages(),
                settings.lineStyle(), treeShape, limbs, leaves,
                settings.growth().uniformLight() ? settings.growth().lightAngle() : Math.PI);
    }

    /**
     * How far a box is from the crowns, counted in boughs: 0 for one with a crown (nobody further out), 1 for one
     * whose nearest person further out has a crown, and so on.
     */
    private static int rank(BranchNode box, Map<BranchNode, Integer> ranks) {
        Integer known = ranks.get(box);
        if (known != null) {
            return known;
        }
        int rank = 0;
        if (!box.outer.isEmpty()) {
            rank = Integer.MAX_VALUE;
            for (BranchNode o : box.outer) {
                rank = Math.min(rank, rank(o, ranks) + 1);
            }
        }
        ranks.put(box, rank);
        return rank;
    }

    /** The area taken by the boxes, seals, brackets, wood and leaves. */
    private static Rectangle2D bounds(List<BranchNode> nodes, List<Couple> couples, List<Limb> limbs,
                                      List<Leaf> leaves) {
        Rectangle2D bounds = nodes.get(0).collisionBounds();
        for (BranchNode n : nodes) {
            bounds.add(n.collisionBounds());
        }
        for (Couple c : couples) {
            if (c.hasSeal()) {
                bounds.add(c.sealBounds());
            }
            if (c.bracket() != null) {
                bounds.add(c.bracket().getBounds2D());
            }
            if (c.line() != null) {
                bounds.add(c.line().getBounds2D());
            }
        }
        for (Limb limb : limbs) {
            bounds.add(limb.outline().getBounds2D());
        }
        for (Leaf leaf : leaves) {
            bounds.add(leaf.shape().getBounds2D());
        }
        return bounds;
    }

    /**
     * Turns a chart upside down (y to -y), in place. The boxes keep their shape (their contents stay upright,
     * portraits on top), and the seal of partners standing close stays at their lower edge: the line to their
     * children rises from it behind the boxes (see {@link #descendantLinks}).
     */
    private static void mirror(List<BranchNode> nodes, List<Couple> couples, List<Path2D> links, List<Limb> limbs,
                               List<Leaf> leaves) {
        for (BranchNode n : nodes) {
            n.y = 0.0 - n.y;                    // not -0.0 for the root's row
        }
        AffineTransform flip = AffineTransform.getScaleInstance(1, -1);
        couples.replaceAll(c -> new Couple(c.family(), c.first(), c.second(), c.x(),
                c.glued() ? lowerEdge(c) : -c.y(), c.sealWidth(), c.glued(),
                c.bracket() == null ? null : new Path2D.Double(c.bracket(), flip), c.sealStyle()));
        links.replaceAll(l -> new Path2D.Double(l, flip));
        limbs.replaceAll(Limb::mirrored);
        leaves.replaceAll(Leaf::mirrored);
    }

    /**
     * Bends the chart into a fan, in place ({@link Fan}): boxes, seals, lines, wood and leaves. The seal of
     * partners standing close stays at their inner edge (towards the root), as in a chart of rows. Crowns are not
     * bent: each moves and turns with its box as a whole.
     *
     * @param outward -1: the rows grow upwards (ancestors), 1: downwards (descendants)
     * @return every limb and the limb it was bent into
     */
    private static Map<Limb, Limb> bend(Fan fan, double outward, List<BranchNode> nodes, List<Couple> couples,
                                        List<Path2D> links, List<Limb> limbs, List<Leaf> leaves,
                                        Map<Limb, BranchNode> crownTwigs, Map<Leaf, BranchNode> crownLeaves) {
        // where each crown's box stands in the rows and how it will stand in the fan (a descendant chart grows
        // downwards in the rows: there the crowns are mirrored)
        Map<BranchNode, AffineTransform> crownMoves = new IdentityHashMap<>();
        for (BranchNode n : crownTwigs.values()) {
            crownMoves.computeIfAbsent(n, b -> {
                double[] p = fan.map(b.x, b.y);
                AffineTransform t = AffineTransform.getTranslateInstance(p[0], p[1]);
                t.rotate(fan.boxAngle(b));
                t.scale(1, -outward);
                t.translate(-b.x, -b.y);
                return t;
            });
        }
        couples.replaceAll(c -> {
            double sealY = c.glued()
                    ? c.first().y - outward * Math.min(c.first().height, c.second().height) / 2 : c.y();
            double[] p = fan.map(c.x(), sealY);
            Path2D line = c.bracket() == null && !c.glued()
                    ? fan.mapLine(c.first().x + c.first().width / 2, c.second().x - c.second().width / 2, c.y())
                    : null;
            // on a ring the seal is bent along it, as the boxes are
            double bend = c.first().generation() == 0 ? 0 : 1 / fan.distanceOf(new Point2D.Double(p[0], p[1]));
            return new Couple(c.family(), c.first(), c.second(), p[0], p[1], c.sealWidth(), c.glued(),
                    c.bracket() == null ? null : fan.map(c.bracket()), fan.angleAt(c.x(), sealY), line, bend,
                    c.sealStyle());
        });
        links.replaceAll(fan::map);
        Map<Limb, Limb> bent = new IdentityHashMap<>();
        limbs.replaceAll(limb -> bent.computeIfAbsent(limb, l -> crownTwigs.containsKey(l)
                ? l.transformed(crownMoves.get(crownTwigs.get(l))) : fan.map(l)));
        leaves.replaceAll(l -> {
            BranchNode box = crownLeaves.get(l);
            return l.transformed(box != null && crownMoves.containsKey(box) ? crownMoves.get(box)
                    : fan.frame(l.midrib().getX1(), l.midrib().getY1()));
        });
        for (BranchNode n : nodes) {
            fan.place(n);
        }
        // partners on a ring: the seal and the line between them from the boxes as they now stand
        couples.replaceAll(c -> c.bracket() != null || c.first().generation() == 0 ? c : onRing(fan, outward, c));
        return bent;
    }

    /**
     * Where a fan grows from: the root, or in a descendant chart the seal between the root and the partner whose
     * children come first, where the trunk to them leaves (not on a bracket).
     */
    private static double footX(BranchNode root, TreeMode mode, Map<BranchNode, Double> sealX) {
        if (mode == TreeMode.DESCENDANTS && !root.outer.isEmpty()) {
            Family first = root.outer.get(0).parentFamily;
            for (int i = 0; i < root.partners.size() && level(i) == 0; i++) {
                BranchNode p = root.partners.get(i);
                if (p.partnerFamily() == first && sealX.containsKey(p)) {
                    return sealX.get(p);
                }
            }
        }
        return root.x;
    }

    /**
     * Partners standing on a ring of a fan, placed by their boxes as they stand there (turned and, if wide,
     * bent): a seal between partners standing close sits between their inner corners; partners standing apart
     * are joined by a line along the ring from the side of one box to the side of the other, with the seal in
     * the middle (in a descendant chart where the wood to the children leaves it, but still on the line).
     *
     * @param c the couple with its seal already mapped into the fan
     */
    private static Couple onRing(Fan fan, double outward, Couple c) {
        BranchNode a = c.first();
        BranchNode b = c.second();
        Point2D.Double from = a.toChart(a.width / 2, c.glued() ? a.height / 2 : 0);
        Point2D.Double to = b.toChart(-b.width / 2, c.glued() ? b.height / 2 : 0);
        double t = 0.5;
        double span = fan.angleOf(to) - fan.angleOf(from);
        if (outward > 0 && Math.abs(span) > 1e-9) {
            double margin = c.glued() ? 0 : (c.sealWidth() / 2 + CONNECTOR) / fan.distanceOf(from) / Math.abs(span);
            double m = Math.min(0.5, margin);
            t = (fan.angleOf(new Point2D.Double(c.x(), c.y())) - fan.angleOf(from)) / span;
            t = Math.max(m, Math.min(1 - m, t));
        }
        Point2D.Double seal = fan.between(from, to, t);
        return new Couple(c.family(), a, b, seal.x, seal.y, c.sealWidth(), c.glued(), null, fan.angleOf(seal),
                fan.arc(from, to), 1 / fan.distanceOf(seal), c.sealStyle());
    }

    /**
     * The least gap between two neighbouring boxes of a ring in a fan: as close as married partners may stand,
     * room for the seal between divorced ones, otherwise the usual gap.
     */
    private double fanGap(BranchNode a, BranchNode b, double flatGap) {
        Family family = null;
        if (b.isPartner() && b.inner() == a) {
            family = b.partnerFamily();
        } else if (a.isPartner() && a.inner() == b) {
            family = a.partnerFamily();
        } else if (mode == TreeMode.ANCESTORS && !a.isPartner() && !b.isPartner() && a.inner() != null
                && a.inner() == b.inner() && a.inner().parentFamily != null) {
            family = a.inner().parentFamily;          // the two parents of a child
        }
        if (family != null) {
            return mayBeClose(family) ? closeGap(a) : spread(family, a);
        }
        return gap();
    }

    /** Where the seal of partners standing close sits: in the middle of their lower edge (of the lower box). */
    private static double lowerEdge(Couple c) {
        return c.first().y + Math.min(c.first().height, c.second().height) / 2;
    }

    // ------------------------------------------------------------------ couples

    private double gap() {
        return GAP * settings.spacing();
    }

    /** Partners may stand close together, unless they are divorced. */
    private static boolean mayBeClose(Family family) {
        return family != null && !family.isDivorced();
    }

    /** Gap between partners standing close: the configured couple gap for wide boxes, none for narrow ones. */
    private double closeGap(BranchNode box) {
        return box.isNarrow() ? 0 : settings.coupleGap();
    }

    /** Room between two partners in a row group: {@link #closeGap} if they may be close, otherwise {@link #spread}. */
    private double coupleGap(Family family, BranchNode box) {
        return mayBeClose(family) ? closeGap(box) : spread(family, box);
    }

    /**
     * Least room between two partners who do not touch: the seal plus a bit of connector on either
     * side. {@code box} is one of the two partners.
     */
    private double spread(Family family, BranchNode box) {
        return settings.marriages() ? sealWidth(family, box) + 2 * CONNECTOR : COUPLE_GAP;
    }

    /** The seal shows the full date on wide boxes and only the year on narrow ones. */
    private double sealWidth(Family family, BranchNode box) {
        return settings.marriages()
                ? settings.seal().width(Couple.note(family, !box.isNarrow()), family != null && family.isDivorced())
                : 0;
    }

    /** The partners stand {@link #closeGap} apart (not pushed apart by their ancestors). */
    private boolean close(Family family, BranchNode first, BranchNode second) {
        if (fan != null && first.generation() > 0) {
            // in a fan: as they stand on the ring; too close for the seal between them, it sits at their inner edge
            return mayBeClose(family) && fan.gap(first, second) < spread(family, first) - 1e-6;
        }
        return mayBeClose(family)
                && second.x - second.width / 2 - (first.x + first.width / 2) <= closeGap(first) + 1e-6;
    }

    private Couple couple(Family family, BranchNode first, BranchNode second, double x) {
        boolean glued = close(family, first, second);
        if (glued && shiftsSeal(family, first, second)) {
            // off the right box: up to its left edge if it has a portrait there, otherwise wholly on the left box
            double end = touchesRight(second) ? second.x - second.width / 2 : first.x + first.width / 2;
            x = end - sealWidth(family, first) / 2;
        }
        // close partners: in the middle at the lower edge (of the lower box, if the root is one of them)
        double y = glued ? first.y + Math.min(first.height, second.height) / 2 : first.y;
        return new Couple(family, first, second, x, y, sealWidth(family, first), glued, null, settings.seal());
    }

    private double bracketRise() {
        return BRACKET_RISE + settings.seal().tallest() - SealStyle.HEIGHT;
    }

    private double bracketStep() {
        return BRACKET_STEP + settings.seal().tallest() - SealStyle.HEIGHT;
    }

    /**
     * How far out the partner with this index stands: 0 right next to the person (the first partner to
     * the right, the second to the left), 1 one partner further out, and so on.
     */
    private static int level(int partnerIndex) {
        return partnerIndex / 2;
    }

    /**
     * A partner standing further out: a bracket leads from the top of the person's box up over the
     * partners in between and down to the partner; the seal sits on it above the gap next to the partner,
     * where the line to their children goes down.
     */
    private Couple bracketCouple(BranchNode n, BranchNode p, int level, double sealX, Rows r) {
        boolean left = p.x < n.x;
        int g = n.generation();
        double y = r.y()[g] - r.top()[g] - bracketRise() - (level - 1) * bracketStep();
        double inset = BRACKET_INSET + (level - 1) * BRACKET_STEP / 3;
        if (left && !n.isNarrow() && LabelGeometry.hasPortraitSlot(n, settings.portraits())) {
            inset += (n.leftMargin + LabelGeometry.PORTRAIT_WIDTH) * LabelGeometry.scale(n);
        }
        double from = left ? n.x - n.width / 2 + inset : n.x + n.width / 2 - inset;
        Path2D.Double bracket = new Path2D.Double();
        bracket.moveTo(from, n.y - n.height / 2);
        bracket.lineTo(from, y);
        bracket.lineTo(p.x, y);
        bracket.lineTo(p.x, p.y - p.height / 2);
        return new Couple(p.partnerFamily(), left ? p : n, left ? n : p, sealX, y, sealWidth(p.partnerFamily(), n),
                false, bracket, settings.seal());
    }

    // ------------------------------------------------------------------ horizontal placement

    /**
     * A person's box with their partners' boxes, left to right; positions relative to the group's left edge.
     * {@code anchor} is the centre of the person's own box.
     */
    private record Group(List<BranchNode> boxes, double[] lefts, double[] sealX, double width, double anchor) {

        /** Centre of the seal between the person and the partner of {@code family}, or of the person's box. */
        double sealOf(BranchNode n, Family family) {
            Object partner = family == null ? null : family.partnerOf(n.person());
            for (int i = 0; i < boxes.size(); i++) {
                if (partner != null && boxes.get(i).isPartner() && boxes.get(i).person() == partner) {
                    return sealX[i];
                }
            }
            return anchor;
        }
    }

    /**
     * {@code true} if the person's partner with this index stands to their right: the first partner to the
     * right, the second to the left, and so on; the other way round for the people in {@link #partnersLeft}.
     */
    private boolean partnerOnRight(BranchNode n, int partnerIndex) {
        return (partnerIndex % 2 == 0) != partnersLeft.contains(n);
    }

    /**
     * Descendants hanging below another chart: the blood relatives stand on the inner side of their partners,
     * towards the trunk. The root person's children are taken in the order they stand in (by the seal of their
     * family, see {@link #childBlocks}); those in the left half, with all their descendants, get their partners on
     * their left, those in the right half on their right. A child in the middle keeps the usual order.
     */
    private void innerSides(BranchNode root) {
        Map<Family, List<BranchNode>> families = new LinkedHashMap<>();
        for (BranchNode c : root.outer) {
            families.computeIfAbsent(c.parentFamily, f -> new ArrayList<>()).add(c);
        }
        List<Map.Entry<Family, List<BranchNode>>> order = new ArrayList<>(families.entrySet());
        order.sort(Comparator.comparingInt(e -> {
            int p = partnerIndex(root, e.getKey());
            return p < 0 ? 0 : (partnerOnRight(root, p) ? 1 : -1) * (level(p) + 1);
        }));
        List<BranchNode> children = new ArrayList<>();
        order.forEach(e -> children.addAll(e.getValue()));
        for (int i = 0; i < children.size() / 2; i++) {
            markPartnersLeft(children.get(i));
        }
    }

    /** The person and all their descendants get their first partner on their left. */
    private void markPartnersLeft(BranchNode n) {
        partnersLeft.add(n);
        n.outer.forEach(this::markPartnersLeft);
    }

    private Group group(BranchNode n) {
        List<BranchNode> right = new ArrayList<>();
        List<BranchNode> left = new ArrayList<>();
        for (int i = 0; i < n.partners.size(); i++) {
            (partnerOnRight(n, i) ? right : left).add(n.partners.get(i));
        }
        double[] extra = new double[n.partners.size() + 1];     // by box index, filled below
        List<BranchNode> boxes = new ArrayList<>(left.reversed());
        int self = boxes.size();
        boxes.add(n);
        boxes.addAll(right);
        if (n.extraGap != null) {
            for (int i = 0; i < boxes.size(); i++) {
                int index = n.partners.indexOf(boxes.get(i));
                extra[i] = index < 0 ? 0 : n.extraGap[index];
            }
        }

        double[] lefts = new double[boxes.size()];
        double[] seals = new double[boxes.size()];
        double cursor = 0;
        for (int i = 0; i < boxes.size(); i++) {
            if (i > 0) {
                // the gap belongs to the partner on the outer side of it; partners further out are
                // reached by a bracket and only keep the normal distance from their neighbour
                int partner = i <= self ? i - 1 : i;
                boolean further = Math.abs(partner - self) > 1;
                double g = (further ? gap() : coupleGap(boxes.get(partner).partnerFamily(), boxes.get(partner)))
                        + extra[partner];
                seals[partner] = cursor + g / 2;
                cursor += g;
            }
            lefts[i] = cursor;
            cursor += boxes.get(i).width;
        }
        return new Group(boxes, lefts, seals, cursor, lefts[self] + n.width / 2);
    }

    /** Left and right edge of a subtree per row, relative to the subtree's anchor. */
    private static final class Contour {
        final List<double[]> rows = new ArrayList<>();

        int size() {
            return rows.size();
        }

        double left(int row) {
            return rows.get(row)[0];
        }

        double right(int row) {
            return rows.get(row)[1];
        }

        /** Middle between the leftmost and the rightmost point of all rows. */
        double middle() {
            double l = Double.POSITIVE_INFINITY;
            double r = Double.NEGATIVE_INFINITY;
            for (double[] e : rows) {
                l = Math.min(l, e[0]);
                r = Math.max(r, e[1]);
            }
            return (l + r) / 2;
        }

        void include(int row, double l, double r) {
            if (row == rows.size()) {
                rows.add(new double[] {l, r});
            } else {
                double[] e = rows.get(row);
                e[0] = Math.min(e[0], l);
                e[1] = Math.max(e[1], r);
            }
        }

        void include(Contour other, double shift, int rowOffset) {
            for (int i = 0; i < other.size(); i++) {
                include(i + rowOffset, other.left(i) + shift, other.right(i) + shift);
            }
        }
    }

    /**
     * Bottom-up pass: packs the subtrees and stores each one's position relative to its inner node.
     * Returns the outline of the subtree relative to the centre of {@code n}'s box.
     */
    private Contour arrange(BranchNode n, TreeMode mode) {
        Contour outer = null;
        if (!n.outer.isEmpty()) {
            outer = mode == TreeMode.ANCESTORS ? arrangeParents(n) : arrangeChildren(n);
        }
        Group g = group(n);         // after arranging the children, which may move partners apart
        Contour result = new Contour();
        result.include(0, -g.anchor(), g.width() - g.anchor());
        if (outer != null) {
            result.include(outer, 0, 1);
        }
        return result;
    }

    /**
     * Father and mother side by side, right above their child. Married parents touch if their own
     * ancestors leave room for it, and the child stands under the seam. Otherwise they stand at least
     * {@link #spread} apart and the child stands under their marriage, which may sit anywhere along the
     * connector between them; the spot closest to the middle of the child's ancestors is taken.
     */
    private Contour arrangeParents(BranchNode n) {
        Family family = n.parentFamily;
        if (family == null) {
            Packed p = pack(n.outer, gap(), TreeMode.ANCESTORS);
            return p.apply(n.outer, -p.pos()[0]);                // a single parent: right above
        }
        if (!settings.lineStyle().parentsAboveChild() && mayBeClose(family)) {
            return arrangeGluedParents(n);
        }
        BranchNode father = n.outer.get(0);
        double spread = spread(family, father);
        double close = mayBeClose(family) ? closeGap(father) : spread;
        Packed p = pack(n.outer, close, TreeMode.ANCESTORS);
        double room = rowGap(p);
        if (room > close + 1e-6 && room < spread) {
            // held apart by their ancestors, but not far enough for the seal: make room for it
            p = pack(n.outer, spread, TreeMode.ANCESTORS);
        }
        double from = p.pos()[0] + p.subs()[0].right(0);           // right edge of the father
        double to = p.pos()[1] + p.subs()[1].left(0);              // left edge of the mother
        double center;
        if (to - from <= close + 1e-6) {
            center = (from + to) / 2;                              // close: under the middle
        } else {
            double margin = CONNECTOR + sealWidth(family, father) / 2;
            center = from + margin <= to - margin
                    ? Math.max(from + margin, Math.min(to - margin, p.run().middle()))
                    : (from + to) / 2;
        }
        return p.apply(n.outer, -center);
    }

    /**
     * Married parents without straight lines: they stand close, so they cannot both stand right under
     * their own parents. Their ancestors are packed as usual (row by row from the grandparents on), and
     * the couple stands centred between the two spots where father and mother would ideally stand; the
     * lines from the grandparents bend to reach them. The child stands under the middle of the couple.
     */
    private Contour arrangeGluedParents(BranchNode n) {
        BranchNode father = n.outer.get(0);
        BranchNode mother = n.outer.get(1);
        Contour f = arrange(father, TreeMode.ANCESTORS);
        Contour m = arrange(mother, TreeMode.ANCESTORS);
        double close = closeGap(father);
        double touching = father.width / 2 + close + mother.width / 2;
        double need = Double.NEGATIVE_INFINITY;
        for (int row = 1; row < Math.min(f.size(), m.size()); row++) {
            need = Math.max(need, f.right(row) + gap() - m.left(row));
        }
        double idealMother = need == Double.NEGATIVE_INFINITY ? touching : need;   // father ideally at 0
        double seam = (father.width / 2 + idealMother - mother.width / 2) / 2;
        double fatherX = seam - close / 2 - father.width / 2;
        double motherX = seam + close / 2 + mother.width / 2;
        // the grandparents stay where the packing put them, relative to the moved parents
        for (BranchNode c : father.outer) {
            c.offset -= fatherX;
        }
        for (BranchNode c : mother.outer) {
            c.offset -= motherX - idealMother;
        }
        father.offset = fatherX - seam;
        mother.offset = motherX - seam;
        Contour run = new Contour();
        run.include(0, -close / 2 - father.width, close / 2 + mother.width);
        for (int row = 1; row < f.size(); row++) {
            run.include(row, f.left(row) - seam, f.right(row) - seam);
        }
        for (int row = 1; row < m.size(); row++) {
            run.include(row, m.left(row) + idealMother - seam, m.right(row) + idealMother - seam);
        }
        return run;
    }

    /** Free space between the first two boxes of a packed run. */
    private static double rowGap(Packed p) {
        return p.pos()[1] + p.subs()[1].left(0) - (p.pos()[0] + p.subs()[0].right(0));
    }

    /**
     * The children family by family, each family centred under the seal of its couple (or under the
     * person if the other parent is unknown). Families that would collide are pushed apart: once to the
     * right and once to the left, and the two results are averaged.
     */
    private Contour arrangeChildren(BranchNode n) {
        Map<Family, List<BranchNode>> families = new LinkedHashMap<>();
        for (BranchNode c : n.outer) {
            families.computeIfAbsent(c.parentFamily, f -> new ArrayList<>()).add(c);
        }
        Map<Family, Packed> packed = new LinkedHashMap<>();
        for (Map.Entry<Family, List<BranchNode>> e : families.entrySet()) {
            packed.put(e.getKey(), pack(e.getValue(), gap(), TreeMode.DESCENDANTS));
        }
        n.extraGap = new double[n.partners.size()];
        List<Block> blocks = childBlocks(n, families, packed);
        for (int round = 0; round < 2 * families.size() && makeRoomForChildren(n, blocks); round++) {
            blocks = childBlocks(n, families, packed);
        }
        int k = blocks.size();

        double[] right = new double[k];
        Contour all = new Contour();
        for (int i = 0; i < k; i++) {
            Contour run = blocks.get(i).packed().run();
            double shift = blocks.get(i).target();
            for (int row = 0; row < Math.min(all.size(), run.size()); row++) {
                shift = Math.max(shift, all.right(row) + gap() - run.left(row));
            }
            right[i] = shift;
            all.include(run, shift, 0);
        }
        double[] left = new double[k];
        all = new Contour();
        for (int i = k - 1; i >= 0; i--) {
            Contour run = blocks.get(i).packed().run();
            double shift = blocks.get(i).target();
            for (int row = 0; row < Math.min(all.size(), run.size()); row++) {
                shift = Math.min(shift, all.left(row) - gap() - run.right(row));
            }
            left[i] = shift;
            all.include(run, shift, 0);
        }

        Contour result = new Contour();
        List<BranchNode> order = new ArrayList<>();
        for (int i = 0; i < k; i++) {
            Block b = blocks.get(i);
            result.include(b.packed().apply(b.children(), (left[i] + right[i]) / 2), 0, 0);
            order.addAll(b.children());
        }
        n.outer.clear();
        n.outer.addAll(order);      // left to right
        return result;
    }

    /** The children of one family, packed, and where they would stand right under their couple's seal. */
    private record Block(Family family, List<BranchNode> children, double target, Packed packed) {
    }

    private List<Block> childBlocks(BranchNode n, Map<Family, List<BranchNode>> families, Map<Family, Packed> packed) {
        Group g = group(n);
        List<Block> blocks = new ArrayList<>();
        for (Map.Entry<Family, List<BranchNode>> e : families.entrySet()) {
            Packed p = packed.get(e.getKey());
            blocks.add(new Block(e.getKey(), e.getValue(), g.sealOf(n, e.getKey()) - g.anchor() - p.center(), p));
        }
        blocks.sort(Comparator.comparingDouble(Block::target));
        return blocks;
    }

    /**
     * If the children of two neighbouring families cannot both stand right under their seals, moves the
     * outer of the two partners further out (if that does not part a close couple), so that the lines
     * stay straight. Returns {@code true} if something was moved.
     */
    private boolean makeRoomForChildren(BranchNode n, List<Block> blocks) {
        for (int i = 0; i + 1 < blocks.size(); i++) {
            Block a = blocks.get(i);
            Block b = blocks.get(i + 1);
            Contour ra = a.packed().run();
            Contour rb = b.packed().run();
            double need = Double.NEGATIVE_INFINITY;
            for (int row = 0; row < Math.min(ra.size(), rb.size()); row++) {
                need = Math.max(need, ra.right(row) + gap() - rb.left(row));
            }
            double missing = need - (b.target() - a.target());
            if (missing <= 1e-6) {
                continue;
            }
            // b's partner on the right, or a's partner on the left, can move outwards
            int pb = partnerIndex(n, b.family());
            int pa = partnerIndex(n, a.family());
            int move = pb >= 0 && partnerOnRight(n, pb) && movable(n, pb) ? pb
                    : pa >= 0 && !partnerOnRight(n, pa) && movable(n, pa) ? pa : -1;
            if (move >= 0) {
                n.extraGap[move] += 2 * missing;       // the seal sits in the middle of the gap
                return true;
            }
        }
        return false;
    }

    private static int partnerIndex(BranchNode n, Family family) {
        for (int i = 0; i < n.partners.size(); i++) {
            if (n.partners.get(i).partnerFamily() == family) {
                return i;
            }
        }
        return -1;
    }

    /** The gap before this partner may grow: they are reached by a bracket, or divorced. */
    private static boolean movable(BranchNode n, int partnerIndex) {
        return level(partnerIndex) > 0 || !mayBeClose(n.partners.get(partnerIndex).partnerFamily());
    }

    /** Subtrees packed side by side as tightly as their outlines allow. */
    private record Packed(Contour[] subs, double[] pos, Contour run) {

        /** Middle between the first and the last subtree. */
        double center() {
            return (pos[0] + pos[pos.length - 1]) / 2;
        }

        /** Moves the packed run by {@code shift}, records each subtree's offset and returns the outline. */
        Contour apply(List<BranchNode> nodes, double shift) {
            for (int i = 0; i < nodes.size(); i++) {
                nodes.get(i).offset = pos[i] + shift;
            }
            Contour moved = new Contour();
            moved.include(run, shift, 0);
            return moved;
        }
    }

    /**
     * Packs the subtrees of {@code nodes} side by side: once from the left (each as far left as the
     * ones before allow) and once from the right, and averages the two. Both packings keep every pair
     * of subtrees far enough apart and have the same total width, so their average does too.
     *
     * @param firstGap space between the first two boxes in their own row (a couple needs room for the seal)
     */
    private Packed pack(List<BranchNode> nodes, double firstGap, TreeMode mode) {
        int k = nodes.size();
        Contour[] subs = new Contour[k];
        for (int i = 0; i < k; i++) {
            subs[i] = arrange(nodes.get(i), mode);
        }
        // need[i][j]: smallest distance from subtree i to subtree j (i left of j)
        double[][] need = new double[k][k];
        for (int i = 0; i < k; i++) {
            for (int j = i + 1; j < k; j++) {
                double d = Double.NEGATIVE_INFINITY;
                for (int row = 0; row < Math.min(subs[i].size(), subs[j].size()); row++) {
                    double space = row == 0 && i == 0 && j == 1 ? firstGap : gap();
                    d = Math.max(d, subs[i].right(row) + space - subs[j].left(row));
                }
                need[i][j] = d;
            }
        }
        double[] fromLeft = new double[k];
        for (int j = 1; j < k; j++) {
            fromLeft[j] = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < j; i++) {
                fromLeft[j] = Math.max(fromLeft[j], fromLeft[i] + need[i][j]);
            }
        }
        double[] fromRight = new double[k];
        for (int i = k - 2; i >= 0; i--) {
            fromRight[i] = Double.POSITIVE_INFINITY;
            for (int j = i + 1; j < k; j++) {
                fromRight[i] = Math.min(fromRight[i], fromRight[j] - need[i][j]);
            }
        }
        double[] pos = new double[k];
        Contour run = new Contour();
        for (int i = 0; i < k; i++) {
            pos[i] = (fromLeft[i] + fromRight[i] - fromRight[0]) / 2;
            run.include(subs[i], pos[i], 0);
        }
        return new Packed(subs, pos, run);
    }

    /** Top-down pass: absolute x positions; {@code x} is the centre of {@code n}'s box. */
    private void place(BranchNode n, double x, Map<BranchNode, Double> sealX) {
        Group g = group(n);
        double left = x - g.anchor();
        for (int i = 0; i < g.boxes().size(); i++) {
            BranchNode b = g.boxes().get(i);
            b.x = left + g.lefts()[i] + b.width / 2;
            if (b.isPartner()) {
                sealX.put(b, left + g.sealX()[i]);
            }
        }
        for (BranchNode c : n.outer) {
            place(c, x + c.offset, sealX);
        }
    }

    // ------------------------------------------------------------------ rows

    /**
     * Below the chart: every wide box (but those of the root person's row, which is the chart's own) as wide as its
     * own text needs, instead of the fixed width: short names and dates leave no box half empty. Where a partner
     * stands right beside it, the seal between them may sit on the lower edge: the dates are kept clear of it (a
     * seal with a date is moved onto the left box, see {@link #shiftsSeal}).
     */
    private void fitWidths(BranchNode root, TreeMode mode) {
        // how far a seal reaches into a box from its left and from its right
        Map<BranchNode, double[]> seals = new IdentityHashMap<>();
        List<List<BranchNode>> rows = rows(root);
        for (List<BranchNode> row : rows) {
            for (BranchNode n : row) {
                if (n.isPartner()) {
                    continue;
                }
                // the partners right beside the person (those further out have their seal on a bracket above)
                for (int i = 0; i < Math.min(2, n.partners.size()); i++) {
                    BranchNode p = n.partners.get(i);
                    boolean right = partnerOnRight(n, i);
                    seal(seals, right ? n : p, right ? p : n, p.partnerFamily());
                }
                if (mode == TreeMode.ANCESTORS && n.parentFamily != null && n.outer.size() == 2) {
                    seal(seals, n.outer.get(0), n.outer.get(1), n.parentFamily);
                }
            }
        }
        for (List<BranchNode> row : rows.subList(1, rows.size())) {
            for (BranchNode n : row) {
                if (!n.narrow) {
                    double[] reach = seals.getOrDefault(n, new double[2]);
                    n.width = LabelGeometry.fittedWidth(n, settings.portraits(), textWidth.apply(n.person()),
                            reach[0], reach[1]);
                }
            }
        }
    }

    /** Notes how far the seal between {@code left} and {@code right} (if they stand close) reaches into them. */
    private void seal(Map<BranchNode, double[]> seals, BranchNode left, BranchNode right, Family family) {
        double width = sealWidth(family, left);
        boolean shifted = shiftsSeal(family, left, right);
        double[] l = seals.computeIfAbsent(left, b -> new double[2]);
        // shifted up to the right box, the seal reaches over the gap between the two boxes into the left one
        double shiftedReach = touchesRight(right) ? Math.max(0, width - closeGap(left)) : width;
        l[1] = Math.max(l[1], shifted ? shiftedReach : width / 2);
        if (!shifted) {
            double[] r = seals.computeIfAbsent(right, b -> new double[2]);
            r[0] = Math.max(r[0], width / 2);
        }
    }

    /**
     * Below the chart, a seal with a date between two partners standing close is moved off the right one's box, not
     * in the middle between them: there it would hide part of the portrait on the right box. If the right box has a
     * portrait, the seal's right end is at that box's left edge (the seal reaches over the gap between them, see
     * {@link #touchesRight}); otherwise it sits wholly on the left box, its right end at that box's right edge. A
     * seal with only the rings stays in the middle, and so do those of the root person, whose row is the chart's own.
     */
    private boolean shiftsSeal(Family family, BranchNode left, BranchNode right) {
        return hanging && family != null && family.marriage() != null && family.marriage().date() != null
                && !left.isRoot() && !right.isRoot();
    }

    /** Whether a seal moved off {@code right} goes up to its left edge: it has a portrait there. */
    private boolean touchesRight(BranchNode right) {
        return !right.narrow && LabelGeometry.hasPortraitSlot(right, settings.portraits());
    }

    private static List<List<BranchNode>> rows(BranchNode root) {
        List<List<BranchNode>> rows = new ArrayList<>();
        List<BranchNode> current = List.of(root);
        while (!current.isEmpty()) {
            List<BranchNode> row = new ArrayList<>();
            List<BranchNode> next = new ArrayList<>();
            for (BranchNode n : current) {
                row.add(n);
                row.addAll(n.partners);
                next.addAll(n.outer);
            }
            rows.add(row);
            current = next;
        }
        return rows;
    }

    /** Vertical position of every row, and where the lines between two rows run.
     * @param top   distance from a row's centre to the top of its highest box (portraits included)
     * @param above the same, including the brackets to partners further out
     */
    private record Rows(double[] y, double[] top, double[] above, double[] below, boolean upwards) {
        /** Middle of the free space between row {@code g} and the next row further out. */
        double between(int g) {
            return upwards
                    ? ((y[g] - above[g]) + (y[g + 1] + below[g + 1])) / 2
                    : ((y[g] + below[g]) + (y[g + 1] - above[g + 1])) / 2;
        }
    }

    private Rows stackRows(List<List<BranchNode>> rows, TreeMode mode) {
        int count = rows.size();
        double[] above = new double[count];
        double[] below = new double[count];
        for (int g = 0; g < count; g++) {
            for (BranchNode n : rows.get(g)) {
                above[g] = Math.max(above[g], n.height / 2 + n.overhang);
                below[g] = Math.max(below[g], n.height / 2 + n.underhang);
            }
        }
        double[] top = above.clone();
        for (int g = 0; g < count; g++) {
            int levels = 0;
            for (BranchNode n : rows.get(g)) {
                levels = Math.max(levels, n.partners.isEmpty() ? 0 : level(n.partners.size() - 1));
            }
            if (levels > 0) {
                above[g] += bracketRise() + (levels - 1) * bracketStep() + settings.seal().tallest() / 2 + 2;
            }
        }
        boolean upwards = mode == TreeMode.ANCESTORS;
        double rowGap = ROW_GAP * settings.spacing();
        double[] y = new double[count];
        for (int g = 1; g < count; g++) {
            y[g] = upwards ? y[g - 1] - (above[g - 1] + rowGap + below[g])
                    : y[g - 1] + (below[g - 1] + rowGap + above[g]);
        }
        for (int g = 0; g < count; g++) {
            for (BranchNode n : rows.get(g)) {
                n.y = y[g];
            }
        }
        return new Rows(y, top, above, below, upwards);
    }

    // ------------------------------------------------------------------ lines

    /** From the parents' marriage (or the single parent) down to the child. */
    private static Path2D ancestorLink(BranchNode child, Couple parents, double mid, boolean curved) {
        double sx;
        double sy;
        if (parents != null) {
            sx = parents.x();
            sy = parents.y();
        } else {
            BranchNode parent = child.outer.get(0);
            sx = parent.x;
            sy = parent.y + parent.height / 2;
        }
        Path2D.Double p = new Path2D.Double();
        if (curved) {
            p.moveTo(sx, sy);
            branch(p, sx, sy, child.x, child.y - child.height / 2);
            return p;
        }
        p.moveTo(sx, sy);
        p.lineTo(sx, mid);
        p.lineTo(child.x, mid);
        p.lineTo(child.x, child.y - child.height / 2);
        return p;
    }

    /**
     * Continues the path (which is at {@code (x1, y1)}) with a smooth S-shaped branch to {@code (x2, y2)}.
     * Both ends are vertical, like a bough leaving the trunk and a twig reaching its leaf; the bend sits
     * nearer the start, so that branches leaving the same point share a trunk before they part.
     */
    private static void branch(Path2D.Double p, double x1, double y1, double x2, double y2) {
        double dy = y2 - y1;
        p.curveTo(x1, y1 + dy * 0.55, x2, y2 - dy * 0.35, x2, y2);
    }

    /**
     * One line per family: from the couple (or the single parent) down to a horizontal bar, and from
     * there down to each child of that family.
     *
     * @param turned the chart is turned upside down afterwards (not when it hangs below another chart)
     */
    private static List<Path2D> descendantLinks(BranchNode n, Map<BranchNode, Couple> byPartner, double mid,
                                                 boolean curved, boolean turned) {
        Map<Family, List<BranchNode>> families = new LinkedHashMap<>();
        for (BranchNode c : n.outer) {
            families.computeIfAbsent(c.parentFamily, f -> new ArrayList<>()).add(c);
        }
        List<Path2D> links = new ArrayList<>();
        int j = 0;
        for (Map.Entry<Family, List<BranchNode>> e : families.entrySet()) {
            Couple couple = coupleWith(n, e.getKey(), byPartner);
            double sx = couple != null ? couple.x() : n.x;
            double sy = couple != null ? couple.y() : n.y + n.height / 2;
            // the chart is turned upside down later (see mirror), but the seal of partners standing close
            // stays at their lower edge: the line starts there and runs behind (or between) the boxes. Hanging
            // below another chart, it is not turned: the seal is at the lower edge already, towards the children
            double seal = turned && couple != null && couple.glued() ? 2 * n.y - sy : sy;
            if (curved) {
                Path2D.Double p = new Path2D.Double();
                for (BranchNode c : e.getValue()) {
                    p.moveTo(sx, seal);
                    p.lineTo(sx, sy);
                    branch(p, sx, sy, c.x, c.y - c.height / 2);
                }
                links.add(p);
                j++;
                continue;
            }
            double bus = mid + (j++ - (families.size() - 1) / 2.0) * BUS_STEP;
            double from = sx;
            double to = sx;
            for (BranchNode c : e.getValue()) {
                from = Math.min(from, c.x);
                to = Math.max(to, c.x);
            }
            Path2D.Double p = new Path2D.Double();
            p.moveTo(sx, seal);
            p.lineTo(sx, bus);
            p.moveTo(from, bus);
            p.lineTo(to, bus);
            for (BranchNode c : e.getValue()) {
                p.moveTo(c.x, bus);
                p.lineTo(c.x, c.y - c.height / 2);
            }
            links.add(p);
        }
        return links;
    }

    /** Default width of the stroked lines of the line styles (straight, bent, curved). */
    static final float LINE_WIDTH = (float) Settings.DEFAULT_LINE_WIDTH;

    /**
     * The whole tree as one shape: all the wood (filled styles) or the stroked lines (line styles), merged.
     */
    private static Path2D silhouette(List<? extends Shape> pieces, boolean filled, double lineWidth) {
        List<Shape> all = new ArrayList<>();
        if (filled) {
            all.addAll(pieces);
        } else {
            BasicStroke stroke = new BasicStroke((float) lineWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
            for (Shape piece : pieces) {
                all.add(stroke.createStrokedShape(piece));
            }
        }
        // neighbours first: merging pieces that overlap keeps the intermediate areas small
        all.sort(Comparator.comparingDouble((Shape piece) -> piece.getBounds2D().getCenterX()));
        return withoutHoles(merge(all, 0, all.size()));
    }

    /** Outlines smaller than this (in either direction) are debris of merging, not wood. */
    static final double DEBRIS = 0.25;

    /**
     * The area with all holes filled. A tree encloses nothing, but boughs that run side by side for a while
     * leave thin slivers between their edges when merged; those would show as stray lines or gaps.
     *
     * <p>An area's outlines do not cross, and its holes run the other way round than its outer outlines.
     * So every outline turning like the largest one (certainly an outer one) is kept and the others, the
     * holes, are dropped; no further merging is needed. Degenerate outlines without extent, which merging
     * can leave behind, are dropped as well. The outlines are returned as they are (not as an area again,
     * which could leave new debris).
     */
    static Path2D withoutHoles(Area area) {
        List<Path2D> outlines = new ArrayList<>();
        List<Double> signedAreas = new ArrayList<>();
        Path2D.Double current = null;
        double signed = 0;
        double startX = 0;
        double startY = 0;
        double lastX = 0;
        double lastY = 0;
        double[] c = new double[6];
        for (PathIterator it = area.getPathIterator(null); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            int end = switch (type) {
                case PathIterator.SEG_QUADTO -> 2;
                case PathIterator.SEG_CUBICTO -> 4;
                default -> 0;
            };
            switch (type) {
                case PathIterator.SEG_MOVETO -> {
                    current = new Path2D.Double(Path2D.WIND_NON_ZERO);
                    current.moveTo(c[0], c[1]);
                    signed = 0;
                    startX = c[0];
                    startY = c[1];
                }
                case PathIterator.SEG_LINETO -> current.lineTo(c[0], c[1]);
                case PathIterator.SEG_QUADTO -> current.quadTo(c[0], c[1], c[2], c[3]);
                case PathIterator.SEG_CUBICTO -> current.curveTo(c[0], c[1], c[2], c[3], c[4], c[5]);
                case PathIterator.SEG_CLOSE -> {
                    current.closePath();
                    signed += lastX * startY - startX * lastY;
                    Rectangle2D b = current.getBounds2D();
                    // specks far below a pixel are debris of merging (the thinnest twig is wider than DEBRIS)
                    if (b.getWidth() > DEBRIS && b.getHeight() > DEBRIS) {
                        outlines.add(current);
                        signedAreas.add(signed / 2);
                    }
                    continue;
                }
                default -> throw new IllegalStateException();
            }
            if (type != PathIterator.SEG_MOVETO) {
                signed += lastX * c[end + 1] - c[end] * lastY;     // shoelace formula over the end points
            }
            lastX = c[end];
            lastY = c[end + 1];
        }
        int largest = 0;
        for (int i = 1; i < signedAreas.size(); i++) {
            if (Math.abs(signedAreas.get(i)) > Math.abs(signedAreas.get(largest))) {
                largest = i;
            }
        }
        Path2D.Double outer = new Path2D.Double(Path2D.WIND_NON_ZERO);
        for (int i = 0; i < outlines.size(); i++) {
            if (Math.signum(signedAreas.get(i)) == Math.signum(signedAreas.get(largest))) {
                outer.append(outlines.get(i), false);
            }
        }
        return outer;
    }

    /**
     * Union of {@code pieces[from, to)}, merged in halves: adding many shapes one by one to a growing area
     * gets slow, merging pairs of similar size stays fast.
     */
    static Area merge(List<Shape> pieces, int from, int to) {
        if (to - from == 0) {
            return new Area();
        }
        if (to - from == 1) {
            return new Area(pieces.get(from));
        }
        int middle = (from + to) >>> 1;
        Area area = merge(pieces, from, middle);
        area.add(merge(pieces, middle, to));
        return area;
    }

    static Couple coupleWith(BranchNode n, Family family, Map<BranchNode, Couple> byPartner) {
        if (family == null) {
            return null;
        }
        for (BranchNode p : n.partners) {
            if (p.person() == family.partnerOf(n.person())) {
                return byPartner.get(p);
            }
        }
        return null;
    }
}
