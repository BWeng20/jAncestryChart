package com.bw.jAncestryChart.layout;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * What makes a tree of the {@link LineStyle#TRUNK trunk} style: the stages that grow its twigs and its foliage. The
 * boughs between the boxes are always the same (they come from the family tree); the stages are exchangeable.
 *
 * <p>For now the layout calls each stage at its own point (PLAN.md, "Austauschbare Erzeugung", step 3 will change
 * that): the crowns in the rows, before a fan is bent; the shoots when everything stands in its place, but before a
 * descendant chart is turned upright; the filling and the foliage at the very end.
 *
 * @param crowns  grows the crowns where the tree ends
 * @param shoots  grows shoots and big branches into the free space
 * @param filling grows twigs into the gaps of the crown
 * @param foliage grows the leaves to paint from the twigs
 */
record TreeSpecies(BranchGrower crowns, BranchGrower shoots, BranchGrower filling, FoliageGrower foliage) {

    /** The crowns of the outermost people ({@link Crowns}), within the outline of the tree's crown. */
    static final BranchGrower CROWNS = (context, branches) -> {
        Map<Leaf, BranchNode> boxes = new IdentityHashMap<>();
        context.wood().growCrowns(branches.wood(), branches.leaves(), branches.twigBoxes(), boxes,
                context.envelope());
        boxes.forEach(branches::belongsTo);
    };

    /** Shoots and big branches growing from the boughs into free space ({@link Shoots}). */
    static final BranchGrower SHOOTS = (context, branches) -> {
        Growth g = context.growth();
        Map<Leaf, Limb> leafBoughs = new IdentityHashMap<>();
        Shoots.grow(g.shoots(), g.shootLength(), g.foliage(), context.light(), context.area(), context.boxes(),
                context.couples(), limbs(context.boughs()), branches.wood(), branches.leaves(), leafBoughs);
        tell(context, branches, leafBoughs);
    };

    /** Twigs growing from the boughs into the gaps of the crown ({@link Canopy}). */
    static final BranchGrower FILLING = (context, branches) -> {
        Growth g = context.growth();
        Map<Leaf, Limb> leafBoughs = new IdentityHashMap<>();
        Canopy.grow(g.shoots(), g.shootLength(), g.foliage(), context.light(), limbs(context.boughs()),
                context.boxes(), context.couples(), context.envelope(), branches.wood(), branches.leaves(),
                leafBoughs);
        tell(context, branches, leafBoughs);
    };

    /**
     * The foliage of masses of leaves ({@link Foliage}): the leaves on twigs whose boxes share a father stem (the box
     * their wood comes from) form one group, filled as a whole.
     */
    static final FoliageGrower FOLIAGE = (context, branches) -> {
        Growth g = context.growth();
        Map<BranchNode, Integer> index = new IdentityHashMap<>();
        for (int i = 0; i < context.boxes().size(); i++) {
            index.put(context.boxes().get(i), i);
        }
        List<Anchor> anchors = branches.anchors();
        long[] stems = new long[anchors.size()];
        for (int i = 0; i < stems.length; i++) {
            BranchNode box = anchors.get(i).box();
            BranchNode stem = box == null ? null : box.inner() != null ? box.inner() : box;
            stems[i] = stem == null ? -1 : index.getOrDefault(stem, -1);
        }
        return Foliage.grow(branches.leaves(), stems, branches.twigs(), context.boughs(), context.boxes(),
                g.density(), g.wind(), g.foliage(), context.light(), context.couples());
    };

    /** Only the leaves on the twigs, as they grew (to compare). */
    static final FoliageGrower TWIG_LEAVES = (context, branches) -> new ArrayList<>(branches.leaves());

    /** The tree as it grows today: crowns, shoots, filling, and the foliage unless only the twigs' leaves are asked. */
    static TreeSpecies standard(Growth growth) {
        return new TreeSpecies(CROWNS, SHOOTS, FILLING, growth.fillCrowns() ? FOLIAGE : TWIG_LEAVES);
    }

    private static List<Limb> limbs(List<Bough> boughs) {
        List<Limb> limbs = new ArrayList<>(boughs.size());
        for (Bough b : boughs) {
            limbs.add(b.limb());
        }
        return limbs;
    }

    /** Tells the branches the box of every leaf grown from a bough: the box the bough leads to. */
    private static void tell(GrowContext context, Branches branches, Map<Leaf, Limb> leafBoughs) {
        Map<Limb, BranchNode> boxes = new IdentityHashMap<>();
        for (Bough b : context.boughs()) {
            boxes.put(b.limb(), b.box());
        }
        leafBoughs.forEach((leaf, bough) -> branches.belongsTo(leaf, boxes.get(bough)));
    }
}
