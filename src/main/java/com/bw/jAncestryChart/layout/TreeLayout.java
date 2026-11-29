package com.bw.jAncestryChart.layout;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.model.Person;

import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.function.Supplier;

/** The complete geometry of one chart, ready to be painted. */
public final class TreeLayout {

    private final BranchNode root;
    private final TreeMode mode;
    private final List<BranchNode> nodes;
    private final List<Couple> couples;
    private final List<Path2D> links;
    private final Rectangle2D bounds;
    private final int maxGeneration;
    private final boolean marriages;
    private final LineStyle lineStyle;
    private final Supplier<Path2D> treeShapeSource;
    private Path2D treeShape;
    private final List<Limb> limbs;
    private final List<Leaf> leaves;
    private final double light;
    /** Generations of the other way hanging below the root person (see {@link #generationCount()}). */
    private int generationsBelow;

    TreeLayout(BranchNode root, TreeMode mode, List<BranchNode> nodes, List<Couple> couples, List<Path2D> links,
               Rectangle2D bounds, int maxGeneration, boolean marriages, LineStyle lineStyle,
               Supplier<Path2D> treeShape, List<Limb> limbs, List<Leaf> leaves) {
        this(root, mode, nodes, couples, links, bounds, maxGeneration, marriages, lineStyle, treeShape, limbs, leaves,
                Math.PI);
    }

    /** As above; {@code light}: where the light on the wood comes from (see {@link #light()}). */
    TreeLayout(BranchNode root, TreeMode mode, List<BranchNode> nodes, List<Couple> couples, List<Path2D> links,
               Rectangle2D bounds, int maxGeneration, boolean marriages, LineStyle lineStyle,
               Supplier<Path2D> treeShape, List<Limb> limbs, List<Leaf> leaves, double light) {
        this.light = light;
        this.root = root;
        this.mode = mode;
        this.nodes = List.copyOf(nodes);
        this.couples = List.copyOf(couples);
        this.links = List.copyOf(links);
        this.bounds = bounds;
        this.maxGeneration = maxGeneration;
        this.marriages = marriages;
        this.lineStyle = lineStyle;
        this.treeShapeSource = treeShape;
        this.limbs = List.copyOf(limbs);
        this.leaves = List.copyOf(leaves);
    }

    /**
     * Where the light on the wood comes from (radians, screen coordinates: {@code pi} the left, {@code -pi/2}
     * above): the uniform light of the foliage, or the left.
     */
    public double light() {
        return light;
    }

    /** {@code true} if marriage seals are to be painted. */
    public boolean showsMarriages() {
        return marriages;
    }

    public BranchNode root() {
        return root;
    }

    public TreeMode mode() {
        return mode;
    }

    /** All boxes including partner boxes, generation by generation (root first). */
    public List<BranchNode> nodes() {
        return nodes;
    }

    /** Every couple shown side by side. */
    public List<Couple> couples() {
        return couples;
    }

    /**
     * The whole tree as one shape, to be filled: for the {@link LineStyle#filled() filled} styles all the
     * wood merged (computed when first asked for; the renderer paints the {@link #limbs()} instead), for the
     * line styles the outlines of the stroked lines.
     */
    public synchronized Path2D treeShape() {
        if (treeShape == null) {
            treeShape = treeShapeSource.get();     // merging all the wood takes a while: only when asked for
        }
        return treeShape;
    }

    /**
     * The pieces of wood of the {@link LineStyle#TRUNK trunk} style, each with its spine and widths (empty
     * for the line styles); thick ones first.
     */
    public List<Limb> limbs() {
        return limbs;
    }

    /** The leaves of the crowns where the tree ends (trunk style; empty otherwise). */
    public List<Leaf> leaves() {
        return leaves;
    }

    /** How the links are drawn. */
    public LineStyle lineStyle() {
        return lineStyle;
    }

    /**
     * Lines from parents (or a couple) to their children; with a {@link LineStyle#filled() filled} style these are closed
     * branch outlines to be filled.
     */
    public List<Path2D> links() {
        return links;
    }

    /** Area covered by everything that is drawn. */
    public Rectangle2D bounds() {
        return bounds;
    }

    /** Highest generation present (0 if only the root is shown). */
    public int maxGeneration() {
        return maxGeneration;
    }

    /** How many generations are shown: the root's, those beyond it and those of the other way below it. */
    public int generationCount() {
        return maxGeneration + 1 + generationsBelow;
    }

    /** This layout, with {@code count} generations of the other way below the root person. */
    TreeLayout withGenerationsBelow(int count) {
        generationsBelow = count;
        return this;
    }

    /** Number of different people shown. */
    public int personCount() {
        return (int) nodes.stream().map(BranchNode::person).distinct().count();
    }

    public String title() {
        return titleFor(mode, root.person());
    }

    static String titleFor(TreeMode mode, Person person) {
        return tr("title." + mode.name(), person.fullName());
    }

    /** The node whose box (or portrait) contains the point, or {@code null}. */
    public BranchNode nodeAt(double x, double y) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            BranchNode n = nodes.get(i);
            if (n.contains(x, y)) {
                return n;
            }
        }
        return null;
    }
}
