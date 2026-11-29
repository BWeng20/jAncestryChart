package com.bw.jAncestryChart.layout;

/**
 * A leaf on a twig and the box it belongs to: the foliage grows around these ({@link FoliageGrower}).
 *
 * @param leaf the leaf on the twig
 * @param box  the box of its crown, or the box the bough of its shoot leads to; {@code null} if unknown
 */
record Anchor(Leaf leaf, BranchNode box) {
}
