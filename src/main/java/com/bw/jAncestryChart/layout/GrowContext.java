package com.bw.jAncestryChart.layout;

import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * What a growing stage ({@link BranchGrower}, {@link FoliageGrower}) may know about the chart. The stages are
 * called at different points of the layout (see {@link TreeSpecies}); a field a stage does not use may be
 * {@code null}.
 *
 * @param growth   the settings of the growth
 * @param boxes    all boxes of the chart
 * @param couples  their seals and the lines between partners standing apart
 * @param light    where the light comes from at a point (radians, screen coordinates)
 * @param envelope the outline the crown of the whole tree keeps within
 * @param area     the chart's area (shoots stay inside it)
 * @param boughs   the boughs of the family tree as they stand now
 * @param wood     the wood of the family tree being built (the crowns are grown from its requests)
 */
record GrowContext(Growth growth, List<BranchNode> boxes, List<Couple> couples, Shoots.Light light,
                   Envelope envelope, Rectangle2D area, List<Bough> boughs, WoodenTree wood) {
}
