package com.bw.jAncestryChart.layout;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The wood and the leaves on the twigs while a tree grows, stage by stage ({@link TreeSpecies}).
 *
 * <p>The lists are the layout's own: bending a chart into a fan and turning a descendant chart upright replace
 * their elements in place (keeping the order). So which twigs a stage grew, and which box each leaf belongs to, is
 * kept by position, not by the objects; this goes away once all stages work in the final coordinates (PLAN.md,
 * "Austauschbare Erzeugung", step 3).
 */
final class Branches {

    /** What a stage grows. */
    enum Kind {
        /** The crowns where the tree ends. */
        CROWN,
        /** The shoots and big branches growing into free space. */
        SHOOT,
        /** The twigs filling the crown. */
        FILLING
    }

    /** The limbs a stage grew: their positions in the wood. */
    private record Grown(Kind kind, int from, int to) {
    }

    private final List<Limb> wood;
    private final List<Leaf> leaves;
    private final List<Grown> grown = new ArrayList<>();
    /** The box of every leaf, by position ({@code null} if unknown). */
    private final List<BranchNode> leafBoxes = new ArrayList<>();
    /** The boxes the leaves of the stage growing now belong to (until it is done). */
    private final Map<Leaf, BranchNode> told = new IdentityHashMap<>();
    /** The box every twig of a crown grows out of (to bend a crown with its box into a fan). */
    private final Map<Limb, BranchNode> twigBoxes = new IdentityHashMap<>();

    /**
     * @param wood   all wood so far (the boughs); receives the twigs
     * @param leaves all leaves on twigs so far; receives those of the twigs
     */
    Branches(List<Limb> wood, List<Leaf> leaves) {
        this.wood = wood;
        this.leaves = leaves;
        for (int i = 0; i < leaves.size(); i++) {
            leafBoxes.add(null);
        }
    }

    /** All wood: the boughs, the roots and the twigs grown so far. A stage adds its twigs. */
    List<Limb> wood() {
        return wood;
    }

    /** The leaves on the twigs grown so far. A stage adds those of its twigs. */
    List<Leaf> leaves() {
        return leaves;
    }

    /** Tells which box a leaf just grown belongs to. */
    void belongsTo(Leaf leaf, BranchNode box) {
        told.put(leaf, box);
    }

    /** The box every twig of a crown grows out of; a crown stage fills it in. */
    Map<Limb, BranchNode> twigBoxes() {
        return twigBoxes;
    }

    /** Lets a stage grow, and remembers what it grew. */
    void grow(BranchGrower grower, Kind kind, GrowContext context) {
        int from = wood.size();
        int leavesFrom = leaves.size();
        grower.grow(context, this);
        grown.add(new Grown(kind, from, wood.size()));
        for (int i = leavesFrom; i < leaves.size(); i++) {
            leafBoxes.add(told.get(leaves.get(i)));
        }
        told.clear();
    }

    /** The twigs grown by all stages (crowns, shoots, filling), in the order they grew. */
    List<Limb> twigs() {
        List<Limb> twigs = new ArrayList<>();
        for (Grown g : grown) {
            twigs.addAll(wood.subList(g.from(), g.to()));
        }
        return twigs;
    }

    /** The leaves on the twigs, each with the box it belongs to. */
    List<Anchor> anchors() {
        List<Anchor> anchors = new ArrayList<>(leaves.size());
        for (int i = 0; i < leaves.size(); i++) {
            anchors.add(new Anchor(leaves.get(i), i < leafBoxes.size() ? leafBoxes.get(i) : null));
        }
        return anchors;
    }

    /** The box of every leaf on a twig, by the leaf itself (for bending a crown with its box into a fan). */
    Map<Leaf, BranchNode> leafBoxes() {
        Map<Leaf, BranchNode> boxes = new IdentityHashMap<>();
        for (Anchor a : anchors()) {
            if (a.box() != null) {
                boxes.put(a.leaf(), a.box());
            }
        }
        return boxes;
    }
}
