package com.bw.jAncestryChart.layout;

import java.util.List;

/**
 * The last stage: the leaves to paint, grown from the twigs and the leaves on them ({@link TreeSpecies}). They
 * replace the leaves on the twigs.
 */
@FunctionalInterface
interface FoliageGrower {

    /** The leaves to paint. */
    List<Leaf> grow(GrowContext context, Branches branches);
}
