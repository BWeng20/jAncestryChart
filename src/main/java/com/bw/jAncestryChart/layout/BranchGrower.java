package com.bw.jAncestryChart.layout;

/**
 * A stage that grows twigs from the wood, with leaves on them: the crowns, the shoots, the twigs filling the crown
 * ({@link TreeSpecies}). Its twigs go into {@link Branches#wood()}, their leaves into {@link Branches#leaves()},
 * and every leaf is told the box it belongs to ({@link Branches#belongsTo}).
 */
@FunctionalInterface
interface BranchGrower {

    /** Grows its twigs and their leaves into {@code branches}. */
    void grow(GrowContext context, Branches branches);
}
