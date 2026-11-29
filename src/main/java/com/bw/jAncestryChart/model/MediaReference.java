package com.bw.jAncestryChart.model;

import java.nio.file.Path;

/**
 * An image file linked to a person. A GEDCOM 7 {@code CROP} of the link is not kept: programs write wrong ones
 * (e.g. with width and height swapped, or for another size of the picture), so the part shown is found from the
 * face instead.
 *
 * @param file  the resolved file on disk
 * @param title optional title
 */
public record MediaReference(Path file, String title) {
}
