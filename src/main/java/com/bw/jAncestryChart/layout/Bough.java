package com.bw.jAncestryChart.layout;

/**
 * A bough of the family tree (the wood between two boxes), as the growing stages see it.
 *
 * @param limb its wood
 * @param box  the box it leads to (for a further marriage's bough: the box it leaves); {@code null} if unknown
 * @param rank how far it is from the crowns: 0 if it leads to a box with a crown, 1 one box further in, and so on
 */
record Bough(Limb limb, BranchNode box, int rank) {

    /** A bough without its box. */
    Bough(Limb limb, int rank) {
        this(limb, null, rank);
    }

    /** This bough upside down (y to -y). */
    Bough mirrored() {
        return new Bough(limb.mirrored(), box, rank);
    }
}
