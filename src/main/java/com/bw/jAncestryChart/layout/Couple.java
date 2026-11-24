package com.bw.jAncestryChart.layout;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.gedcom.GedcomDate;
import com.bw.jAncestryChart.model.Family;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

/**
 * Two partners standing side by side in the same row. Normally they stand close together (a small gap
 * between wide boxes, touching narrow ones) and the marriage seal (if marriages are shown) sits in the
 * middle at their lower edge. Divorced partners, and parents held apart by their own ancestors, stand
 * apart, joined by a connector with the seal on it. A partner further out (the third or later) is reached
 * by a bracket over the head of the partner in between (in a descendant chart, which grows upwards:
 * below the feet).
 *
 * @param family    the couple's family
 * @param first     the left partner
 * @param second    the right partner
 * @param x         where the seal sits and the line to the children starts
 * @param y         the same, vertically: the lower edge of close partners, or the row's centre
 * @param sealWidth space reserved for the seal; 0 if marriages are not shown
 * @param glued     the partners stand close together (seal at the lower edge)
 * @param bracket   the line from the person over the partners in between to a partner further out, with
 *                  the seal on it; {@code null} if the two stand next to each other
 * @param angle     how far the seal is turned (radians, clockwise on the screen; 0 except in a fan chart)
 * @param line      the line between partners standing apart if it is not straight (in a fan chart it follows
 *                  the ring), otherwise {@code null}
 * @param bend      how strongly the seal is bent around the centre of a fan chart, like the boxes on the rings
 *                  ({@link Bend}): 1 / its distance from there; 0: straight
 * @param sealStyle how the seal shows its text
 */
public record Couple(Family family, BranchNode first, BranchNode second, double x, double y, double sealWidth,
                     boolean glued, Path2D bracket, double angle, Path2D line, double bend, SealStyle sealStyle) {

    public Couple {
        sealStyle = sealStyle == null ? SealStyle.TWO_LINES : sealStyle;
    }

    /** Upright, in a row. */
    public Couple(Family family, BranchNode first, BranchNode second, double x, double y, double sealWidth,
                  boolean glued, Path2D bracket, SealStyle sealStyle) {
        this(family, first, second, x, y, sealWidth, glued, bracket, 0, null, 0, sealStyle);
    }

    public boolean hasSeal() {
        return sealWidth > 0;
    }

    /** The text on the seal: the full date if it is exact (only the year on narrow boxes); "div." if divorced. */
    public String label() {
        return note(family, !first.isNarrow());
    }

    /** Height of the seal. */
    public double sealHeight() {
        return sealStyle.height(label());
    }

    /** The rectangle around the seal (around the turned seal in a fan chart). */
    public Rectangle2D sealBounds() {
        return sealShape().getBounds2D();
    }

    /** The seal's area, turned (and bent) as the seal is. */
    public Shape sealShape() {
        return sealShape(0);
    }

    /** The seal's area with a margin all round, turned (and bent) as the seal is. */
    public Shape sealShape(double margin) {
        double h = sealHeight();
        if (angle == 0 && bend == 0) {
            return new Rectangle2D.Double(x - sealWidth / 2 - margin, y - h / 2 - margin, sealWidth + 2 * margin,
                    h + 2 * margin);
        }
        AffineTransform place = AffineTransform.getTranslateInstance(x, y);
        place.rotate(angle);
        return place.createTransformedShape(Bend.shape(new Rectangle2D.Double(-sealWidth / 2 - margin,
                -h / 2 - margin, sealWidth + 2 * margin, h + 2 * margin), bend));
    }

    /**
     * Short marriage text: the full date if it is exact and {@code full} is set, otherwise the year;
     * with a note for a divorce ("div."). Empty if nothing is known.
     */
    public static String note(Family family, boolean full) {
        if (family == null) {
            return "";
        }
        String date = "";
        if (family.marriage() != null && family.marriage().date() != null) {
            GedcomDate d = family.marriage().date();
            date = full && d.qualifier() == GedcomDate.Qualifier.EXACT ? d.toDisplayString() : d.yearLabel();
        }
        if (family.isDivorced()) {
            return date.isEmpty() ? tr("seal.divorced") : tr("seal.dateDivorced", date);
        }
        return date;
    }
}
