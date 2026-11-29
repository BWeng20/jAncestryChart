package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.model.Family;

import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The wood of the {@link LineStyle#TRUNK trunk} line style, built so that the tree is continuous; the
 * shape of each bough comes from {@link TrunkShapes}.
 *
 * <p><b>Thickness (pipe model).</b> Following Leonardo da Vinci's rule, the cross-section of a branch
 * equals the sum of the cross-sections of the branches it splits into. A branch is as thick as
 * {@value #TWIG} &middot; {@value #BASE_THICKNESS} &middot; &radic;<i>n</i>, where <i>n</i> is the number of
 * people reached through it, so at every fork the squared widths of the boughs add up to the squared width
 * of the trunk. All widths are multiplied by the chosen thickness (1 = the base thickness). They are capped
 * at a share of the box a branch is attached to (a larger share for thicker settings), so a huge pedigree
 * does not swallow its boxes.
 *
 * <p><b>One limb per person.</b> The wood that reaches a person's box goes on into the box, in one smooth
 * curve: in an ancestor chart to the fork a little below the middle of the box, where the boughs to the
 * person's parents start (hidden by the box, they leave it already slanting); in a descendant chart at the seal of the person's first
 * marriage with children shown (or the bottom of the box for a single parent). It keeps the person's width
 * through the box, so the tree only gets thinner at forks and along the boughs, never inside a box. In a fan
 * ({@link #WoodenTree(double, Growth, List, boolean)}) an ancestor's bough tapers on inside the box, down to the
 * fork: the boxes stand turned there, and a bough often runs along a box's inner edge before it enters; thin
 * already at the box, a side bough would be thin along all that way. Further
 * marriages of a person in a descendant chart are reached by a bough of their own that branches off where
 * the wood enters the box; seals on a bracket over another partner (above the row) are not reached.
 *
 * <p><b>Flare</b> only at the foot of the whole tree: where the wood leaves the root person.
 *
 * <p><b>Crowns.</b> With {@link Growth#foliage() foliage}, the wood to the outermost people goes on into
 * their box like everywhere else, and from there a crown of twigs and leaves ({@link Crowns}) grows out
 * beyond the box, as far as the free space there allows.
 */
final class WoodenTree {

    /** Width of a branch that carries a single person, before {@link #BASE_THICKNESS}. */
    static final double TWIG = 2.2;
    /** What a thickness of 1 (100%) means: all widths and the cap below are scaled by this. */
    static final double BASE_THICKNESS = 2.8;
    /** Thinnest branch drawn. */
    static final double MIN_WIDTH = 1.6;
    /** A branch is at most this share of the width of the box it is attached to (before scaling). */
    static final double MAX_SHARE = 0.4;
    /** The share never grows beyond this, however thick the branches are made. */
    static final double MAX_SHARE_LIMIT = 0.9;
    /** Wood starts and ends this far inside the boxes, so joints are hidden behind the box. */
    static final double TUCK = 4;
    /**
     * Ancestors: where the wood forks to a person's parents, as a share of the box's height above its lower
     * edge. Forking inside the box (not at its top) gives the boughs the upper part of the box as room to
     * swing out, so they leave the box already slanting instead of turning at a right angle above it.
     */
    static final double FORK_HEIGHT = 0.4;

    private final double thickness;
    private final double share;
    private final Growth growth;
    /** In a fan: an ancestor's bough tapers on inside the box, down to the fork (see the class comment). */
    private final boolean taperInBox;
    /**
     * The other way, hanging below another chart: every bough runs on into its box, also where nobody is
     * beyond it (there are no crowns), to the fork inside it. All boughs of a person leave one fork inside
     * their box (in a descendant chart also those of further marriages), together, as one stem, and each is
     * one smooth curve from there ({@link TrunkShapes#swung}): the boughs swing through the boxes.
     */
    private final boolean hanging;
    /** The crowns to grow once all wood is known (they share the space between them). */
    private final List<Crowns.Request> crowns = new ArrayList<>();
    /** The box every crown grows out of. */
    private final List<BranchNode> crownBoxes = new ArrayList<>();
    /** Every bough (the wood between the boxes): shoots may grow from them. */
    private final List<Limb> boughs = new ArrayList<>();
    /** The limb that runs through a person's box. */
    private final Map<BranchNode, Limb> through = new IdentityHashMap<>();
    /** The box every bough leads to (a further marriage's bough: the box it leaves). */
    private final Map<Limb, BranchNode> owners = new IdentityHashMap<>();

    /** All boxes of the chart: crowns keep clear of them. */
    private final List<BranchNode> boxes;

    /**
     * @param boxes all boxes of the chart (the crowns keep clear of them)
     */
    WoodenTree(double thickness, Growth growth, List<BranchNode> boxes) {
        this(thickness, growth, boxes, false);
    }

    /**
     * @param boxes all boxes of the chart (the crowns keep clear of them)
     * @param fan   the chart is bent into a fan: an ancestor's bough tapers on inside the box
     */
    WoodenTree(double thickness, Growth growth, List<BranchNode> boxes, boolean fan) {
        this(thickness, growth, boxes, fan, false);
    }

    /**
     * @param boxes   all boxes of the chart (the crowns keep clear of them)
     * @param fan     the chart is bent into a fan: an ancestor's bough tapers on inside the box
     * @param hanging the chart hangs below another one, without crowns (see {@link #hanging})
     */
    WoodenTree(double thickness, Growth growth, List<BranchNode> boxes, boolean fan, boolean hanging) {
        this.boxes = boxes;
        this.thickness = thickness;
        this.share = maxShare(thickness);
        this.growth = growth;
        this.taperInBox = fan;
        this.hanging = hanging;
    }

    /** Width of a branch carrying {@code weight} people (pipe model) at thickness 1, capped at {@code maxWidth}. */
    static double width(double weight, double maxWidth) {
        return width(weight, maxWidth, 1);
    }

    /**
     * Width of a branch carrying {@code weight} people (pipe model), multiplied by {@code thickness} and
     * capped at {@code maxWidth}; thin settings also allow thinner twigs.
     */
    static double width(double weight, double maxWidth, double thickness) {
        double scale = thickness * BASE_THICKNESS;
        double min = MIN_WIDTH * Math.min(1, scale);
        return Math.max(min, Math.min(TWIG * scale * Math.sqrt(Math.max(1, weight)), maxWidth));
    }

    /** The largest share of a box's width a branch may take at the given thickness. */
    static double maxShare(double thickness) {
        return Math.min(MAX_SHARE_LIMIT, MAX_SHARE * Math.max(1, thickness * BASE_THICKNESS));
    }

    /**
     * Grows the crowns of all outermost people, now that all of them are known: every crown keeps clear of
     * its neighbours ({@link Crowns#growAll}).
     */
    void growCrowns(List<Limb> limbs, List<Leaf> leaves) {
        growCrowns(limbs, leaves, null, null);
    }

    /**
     * As above; {@code twigBoxes} and {@code leafBoxes} (if not {@code null}) receive the box every twig and
     * leaf of a crown grows out of.
     */
    void growCrowns(List<Limb> limbs, List<Leaf> leaves, Map<Limb, BranchNode> twigBoxes,
                    Map<Leaf, BranchNode> leafBoxes) {
        growCrowns(limbs, leaves, twigBoxes, leafBoxes, null);
    }

    /** As above; the crowns reach sideways no further than {@code envelope} (if not {@code null}). */
    void growCrowns(List<Limb> limbs, List<Leaf> leaves, Map<Limb, BranchNode> twigBoxes,
                    Map<Leaf, BranchNode> leafBoxes, Envelope envelope) {
        List<Limb> twigs = new ArrayList<>();
        List<Leaf> crownLeaves = new ArrayList<>();
        List<Integer> twigOwners = new ArrayList<>();
        List<Integer> leafOwners = new ArrayList<>();
        Crowns.growAll(crowns, growth.foliage(), growth.crownSpread(), envelope, twigs, crownLeaves, twigOwners,
                leafOwners);
        limbs.addAll(twigs);
        leaves.addAll(crownLeaves);
        for (int i = 0; twigBoxes != null && i < twigs.size(); i++) {
            twigBoxes.put(twigs.get(i), crownBoxes.get(twigOwners.get(i)));
        }
        for (int i = 0; leafBoxes != null && i < crownLeaves.size(); i++) {
            leafBoxes.put(crownLeaves.get(i), crownBoxes.get(leafOwners.get(i)));
        }
    }

    /** Every bough built so far (not the twigs of crowns). */
    List<Limb> boughs() {
        return boughs;
    }

    /** The box a bough leads to (for a further marriage's bough: the box it leaves); {@code null} if unknown. */
    BranchNode owner(Limb bough) {
        return owners.get(bough);
    }

    /** The width of the wood through the person's box. */
    double limbWidth(BranchNode n) {
        return width(n.size(), n.width * share, thickness);
    }

    /**
     * Ancestors: the trunk rises from the child's box and parts into a bough to each parent; each bough goes
     * on through its parent's box to the top, where the parent's own boughs start.
     *
     * @param links  receives the merged outline of the boughs
     * @param limbs  receives every bough (and the twigs of crowns)
     * @param leaves receives the leaves of crowns
     */
    void ancestors(BranchNode child, List<Path2D> links, List<Limb> limbs, List<Leaf> leaves) {
        double base = limbWidth(child);
        // the root person's trunk rises from the top of the box (the foot of the tree); everybody else's wood
        // forks inside the box
        // (hanging below another chart, the root's wood forks inside its box too and every bough is one curve)
        boolean foot = child.isRoot() && !hanging;
        double by = foot ? child.y - child.height / 2 + TUCK : fork(child);
        double top = foot ? Double.NaN : child.y - child.height / 2;
        double widest = 0;
        for (BranchNode p : child.outer) {
            widest = Math.max(widest, limbWidth(p));
        }
        Area fork = new Area();
        for (BranchNode p : child.outer) {
            double tip = Math.min(base, limbWidth(p));
            boolean crown = p.outer.isEmpty() && growth.foliage() > 0;
            boolean goesOn = !p.outer.isEmpty() || crown || hanging;
            double bottom = p.y + p.height / 2;
            TrunkShapes.Bough bough = new TrunkShapes.Bough(child.x, by, base, foot, top,
                    child.width / 2 - tip / 2 - 6, p.x, goesOn ? bottom : bottom - TUCK, tip, goesOn, p.x,
                    goesOn ? fork(p) : Double.NaN, Math.min(lean(p, tip), 0.6 * FORK_HEIGHT * p.height),
                    tip / widest, seed(p), taperInBox, hanging);
            Limb limb = TrunkShapes.limb(bough, growth);
            limbs.add(limb);
            boughs.add(limb);
            through.put(p, limb);
            owners.put(limb, p);
            fork.add(new Area(limb.outline()));
            if (crown) {
                crowns.add(new Crowns.Request(p.x, fork(p), p.y - p.height / 2, -1, tip, room(p, -1), p.width / 2,
                        beside(p, -1, -1), beside(p, 1, -1), seed(p)));
                crownBoxes.add(p);
            }
        }
        links.add(new Path2D.Double(fork));
    }

    /**
     * Descendants: per family a trunk leaves the couple's seal (or the single parent) and parts into a bough
     * to each child; each bough goes on through the child's box to where the child's own wood leaves it.
     *
     * @param links      receives the merged outline of the boughs of each family
     * @param limbs      receives every bough (and the twigs of crowns)
     * @param connectors receives the boughs from a limb to seals it does not end at
     * @param leaves     receives the leaves of crowns
     */
    void descendants(BranchNode n, Map<BranchNode, Couple> byPartner, List<Path2D> links, List<Limb> limbs,
                     List<Shape> connectors, List<Leaf> leaves) {
        Map<Family, List<BranchNode>> families = families(n);
        Couple main = mainCouple(n, families, byPartner);
        Limb own = through.get(n);
        for (Map.Entry<Family, List<BranchNode>> e : families.entrySet()) {
            Couple couple = GenerationLayout.coupleWith(n, e.getKey(), byPartner);
            double sx = couple != null ? couple.x() : n.x;
            double sy = couple != null ? couple.y() : n.y + n.height / 2 - TUCK;
            // hanging: the wood of all the person's families forks at one place inside the box and leaves it
            // as one stem through its lower edge
            if (hanging) {
                double[] f = forkInside(n, main);
                sx = f[0];
                sy = f[1];
            }
            int people = 0;
            double widest = 0;
            for (BranchNode c : e.getValue()) {
                people += c.size();
                widest = Math.max(widest, limbWidth(c));
            }
            // the family the wood through the box ends at goes on with the arriving width; further ones
            // carry only their own children (pipe model)
            double width = own != null && couple == main ? 2 * own.halfWidth(own.size() - 1)
                    : Math.min(limbWidth(n), width(people, n.width * share, thickness));
            Area fork = new Area();
            for (BranchNode c : e.getValue()) {
                double tip = Math.min(width, limbWidth(c));
                double top = c.y - c.height / 2;
                boolean crown = c.outer.isEmpty() && growth.foliage() > 0;
                boolean goesOn = !c.outer.isEmpty() || crown || hanging;
                double exitX = c.x;
                double exitY = crown ? c.y - c.height / 2 + FORK_HEIGHT * c.height : c.y + c.height / 2 - TUCK;
                if (hanging) {
                    // on to where the child's own wood forks, or (nobody beyond) as far into the box
                    double[] f = forkInside(c, c.outer.isEmpty() ? null : mainCouple(c, families(c), byPartner));
                    exitX = f[0];
                    exitY = f[1];
                } else if (!c.outer.isEmpty()) {
                    Couple childCouple = mainCouple(c, families(c), byPartner);
                    if (childCouple != null) {
                        exitX = childCouple.x();
                        exitY = childCouple.y();
                    }
                }
                TrunkShapes.Bough bough = new TrunkShapes.Bough(sx, sy, width, n.isRoot() && !hanging, Double.NaN,
                        0, c.x, goesOn ? top : top + TUCK, tip, goesOn, exitX, exitY, lean(c, tip), tip / widest,
                        seed(c), false, hanging);
                Limb limb = TrunkShapes.limb(bough, growth);
                limbs.add(limb);
                boughs.add(limb);
                through.put(c, limb);
                owners.put(limb, c);
                fork.add(new Area(limb.outline()));
                if (crown) {
                    crowns.add(new Crowns.Request(c.x, exitY, c.y + c.height / 2, 1, tip, room(c, 1), c.width / 2,
                            beside(c, -1, 1), beside(c, 1, 1), seed(c)));
                    crownBoxes.add(c);
                }
            }
            links.add(new Path2D.Double(fork));
            if (!hanging && own != null && couple != main && (couple == null || couple.bracket() == null)) {
                // a further marriage: a bough of its own, branching off where the wood enters the box
                double entry = n.y - n.height / 2 + TUCK;
                TrunkShapes.Bough branch = new TrunkShapes.Bough(own.xAt(entry), entry, width, false, Double.NaN,
                        0, sx, sy, width, false, sx, sy, 0, 1, seed(n) * 17 + e.getKey().id().hashCode());
                Limb limb = TrunkShapes.limb(branch, growth);
                limbs.add(limb);
                boughs.add(limb);
                owners.put(limb, n);
                connectors.add(limb.outline());
            }
        }
    }

    /**
     * The room a crown has beyond its box: as much as it wants. It grows on behind the boxes of the next row,
     * which are painted over it.
     */
    private double room(BranchNode n, double dir) {
        return Crowns.wanted(growth.foliage()) + Crowns.MARGIN + 20;
    }

    /**
     * The free space beside a box ({@code side} -1: left, 1: right), next to its outer half (the upper half
     * for {@code dir} -1, where the crown grows up, the lower half for 1): up to the nearest other box there,
     * half of it (a crown on the other side may use the other half).
     */
    private double beside(BranchNode n, double side, double dir) {
        Rectangle2D own = n.collisionBounds();
        double from = dir < 0 ? own.getMinY() - Crowns.wanted(growth.foliage()) : n.y;
        double to = dir < 0 ? n.y : own.getMaxY() + Crowns.wanted(growth.foliage());
        double edge = side < 0 ? own.getMinX() : own.getMaxX();
        double best = Crowns.wanted(growth.foliage());
        for (BranchNode other : boxes) {
            if (other == n) {
                continue;
            }
            Rectangle2D b = other.collisionBounds();
            if (b.getMaxY() <= from || b.getMinY() >= to) {
                continue;
            }
            double gap = side < 0 ? edge - b.getMaxX() : b.getMinX() - edge;
            if (gap >= 0) {
                best = Math.min(best, gap / 2);
            }
        }
        return best;
    }

    /** The person's children by family. */
    private static Map<Family, List<BranchNode>> families(BranchNode n) {
        Map<Family, List<BranchNode>> families = new LinkedHashMap<>();
        for (BranchNode c : n.outer) {
            families.computeIfAbsent(c.parentFamily, f -> new ArrayList<>()).add(c);
        }
        return families;
    }

    /**
     * The couple the wood through a person's box ends at in a descendant chart: the first one with children
     * whose seal can be reached (not on a bracket above the row); {@code null} if the wood ends at the
     * bottom of the box (the first such family has a single parent, or there is none).
     */
    private static Couple mainCouple(BranchNode n, Map<Family, List<BranchNode>> families,
                                     Map<BranchNode, Couple> byPartner) {
        for (Family f : families.keySet()) {
            Couple c = GenerationLayout.coupleWith(n, f, byPartner);
            if (c == null) {
                return null;
            }
            if (c.bracket() == null) {
                return c;
            }
        }
        return null;
    }

    /**
     * Descendants hanging below another chart: where the wood forks inside the person's box to the children
     * of the family with {@code couple} ({@code null}: a single parent), a little below the box's upper edge
     * (as far as an ancestor's fork is from the lower edge), half-way from the box's centre towards the seal.
     */
    private double[] forkInside(BranchNode n, Couple couple) {
        double room = lean(n, limbWidth(n));
        double x = couple == null ? n.x : n.x + Math.max(-room, Math.min(room, 0.5 * (couple.x() - n.x)));
        return new double[] {x, n.y - n.height / 2 + FORK_HEIGHT * n.height};
    }

    /** Ancestors: the height where the wood forks inside the person's box. */
    private static double fork(BranchNode n) {
        return n.y + n.height / 2 - FORK_HEIGHT * n.height;
    }

    /** How far from the box's centre the wood may enter it, staying well inside the box. */
    private static double lean(BranchNode box, double width) {
        return Math.max(0, box.width / 2 - width / 2 - 6);
    }

    /** The seed of a person's irregularities: always the same for the same person. */
    private static long seed(BranchNode n) {
        return n.person().id().hashCode() * 0x9E3779B97F4A7C15L + n.generation();
    }
}
