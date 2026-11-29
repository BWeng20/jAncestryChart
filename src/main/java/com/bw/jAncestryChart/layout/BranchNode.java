package com.bw.jAncestryChart.layout;

import com.bw.jAncestryChart.model.Family;
import com.bw.jAncestryChart.model.Person;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A person placed in the chart. The person the chart is about is the root; {@link #outer()} are the nodes
 * one generation further out (parents in an ancestor chart, children in a descendant chart).
 * {@link #partners()} are drawn as boxes of their own in the same row.
 * Coordinates are world units with y pointing down; the root sits at {@code (0, 0)}.
 */
public final class BranchNode {

    private final Person person;
    private final int generation;
    private final BranchNode inner;
    private final Family partnerFamily;
    final List<BranchNode> outer = new ArrayList<>();
    final List<BranchNode> partners = new ArrayList<>();
    boolean truncated;
    Family parentFamily;
    int size = 1;

    double x;
    double y;
    double width;
    double height;
    double overhang;
    double underhang;
    /** How far the box is turned around its centre (radians, clockwise on the screen; 0: upright). */
    double angle;
    /**
     * How strongly the box is bent around the centre of a fan chart: 1 / the distance of its centre from there
     * (0: straight). Only the wide boxes on the rings of a fan are bent ({@link Bend}).
     */
    double bend;
    boolean narrow;
    /**
     * Distances inside a wide box (in the box's own, unscaled units; {@link BoxSpacing}): of the portrait (or the
     * room of the text) from the left edge, between the portrait and the text, of the text from the right edge.
     */
    double leftMargin = LabelGeometry.PORTRAIT_INSET;
    double textGap = LabelGeometry.TEXT_GAP;
    double rightMargin = LabelGeometry.TEXT_GAP;
    /** Layout scratch: position of this subtree's anchor relative to the anchor of {@link #inner}. */
    double offset;
    /** Layout scratch: extra room before each partner box (index as in {@link #partners}), or null. */
    double[] extraGap;

    BranchNode(Person person, int generation, BranchNode inner) {
        this(person, generation, inner, null);
    }

    /** A partner box: {@code inner} is the person it is married to, {@code family} their family. */
    BranchNode(Person person, int generation, BranchNode inner, Family family) {
        this.person = person;
        this.generation = generation;
        this.inner = inner;
        this.partnerFamily = family;
    }

    public Person person() {
        return person;
    }

    /** 0 for the root person (and their partners), 1 for parents (or children), ... */
    public int generation() {
        return generation;
    }

    /**
     * The node this one grows out of, or {@code null} for the root. For a partner box, the person it is
     * married to.
     */
    public BranchNode inner() {
        return inner;
    }

    public List<BranchNode> outer() {
        return Collections.unmodifiableList(outer);
    }

    /** Partner boxes shown next to this person (the root's, and everybody's in a descendant chart). */
    public List<BranchNode> partners() {
        return Collections.unmodifiableList(partners);
    }

    /** {@code true} for a partner box (a person shown only as somebody's partner). */
    public boolean isPartner() {
        return partnerFamily != null;
    }

    /** For a partner box: the family of this partner and {@link #inner()}; {@code null} otherwise. */
    public Family partnerFamily() {
        return partnerFamily;
    }

    /**
     * The family this person is a child of, if it is shown: in an ancestor chart when both parents are
     * shown, in a descendant chart the family the person was born into.
     */
    public Family parentFamily() {
        return parentFamily;
    }

    /** How far the portrait sticks out above the box (0 if there is none). */
    public double overhang() {
        return overhang;
    }

    /** How far the portrait sticks out below the box (0 if there is none). */
    public double underhang() {
        return underhang;
    }

    /**
     * The box plus the portrait sticking out of it; used to keep boxes apart. For a turned box (fan chart) the
     * rectangle around the turned box.
     */
    public Rectangle2D collisionBounds() {
        Rectangle2D upright = new Rectangle2D.Double(x - width / 2, y - height / 2 - overhang, width,
                height + overhang + underhang);
        return angle == 0 && bend == 0 ? upright : outline().getBounds2D();
    }

    /** How strongly the box is bent (1 / radius; 0: straight), see {@link Bend}. */
    public double bend() {
        return bend;
    }

    /**
     * How far the box is turned around its centre (radians, clockwise on the screen): 0 for an upright box; in
     * a fan chart the box faces outwards from the root.
     */
    public double angle() {
        return angle;
    }

    /** From coordinates relative to the upright box's centre to the chart's coordinates. */
    public AffineTransform toChart() {
        AffineTransform t = AffineTransform.getTranslateInstance(x, y);
        t.rotate(angle);
        return t;
    }

    /** A point given relative to the upright, straight box's centre, in the chart (bent and turned as the box). */
    public Point2D.Double toChart(double lx, double ly) {
        Point2D.Double p = Bend.point(lx, ly, bend);
        toChart().transform(p, p);
        return p;
    }

    /** A shape given relative to the upright, straight box's centre, in the chart (bent and turned as the box). */
    public Shape toChart(Shape local) {
        return toChart().createTransformedShape(Bend.shape(local, bend));
    }

    /** The box plus the portrait sticking out of it, turned (and bent) as the box is. */
    public Shape outline() {
        Rectangle2D upright = new Rectangle2D.Double(x - width / 2, y - height / 2 - overhang, width,
                height + overhang + underhang);
        if (bend != 0) {
            return toChart(new Rectangle2D.Double(-width / 2, -height / 2 - overhang, width,
                    height + overhang + underhang));
        }
        return angle == 0 ? upright : turned(upright);
    }

    /** {@code true} if the point lies on the box or its portrait; for hit tests. */
    public boolean contains(double px, double py) {
        if (angle == 0 && bend == 0) {
            return collisionBounds().contains(px, py);
        }
        double dx = px - x;
        double dy = py - y;
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        Point2D.Double local = Bend.unbend(dx * cos + dy * sin, -dx * sin + dy * cos, bend);    // turned back
        double lx = local.x;
        double ly = local.y;
        return Math.abs(lx) <= width / 2 && ly >= -height / 2 - overhang && ly <= height / 2 + underhang;
    }

    /** An upright shape around the box, turned as the box is. */
    private Shape turned(Shape upright) {
        return AffineTransform.getRotateInstance(angle, x, y).createTransformedShape(upright);
    }

    /** {@code true} for the narrow upright box of a compact (outer) generation. */
    public boolean isNarrow() {
        return narrow;
    }

    /** {@code true} if the person has further relatives that were cut off by the generation limit. */
    public boolean isTruncated() {
        return truncated;
    }

    public boolean isRoot() {
        return inner == null;
    }

    public boolean isLeaf() {
        return outer.isEmpty();
    }

    /** Number of nodes in this subtree including itself (partner boxes not counted). */
    public int size() {
        return size;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double width() {
        return width;
    }

    public double height() {
        return height;
    }

    /** Distance of the portrait from the left edge of a wide box (unscaled: the root's box is drawn larger). */
    public double portraitInset() {
        return leftMargin;
    }

    /** The distances inside the wide box ({@link BoxSpacing}; unscaled). */
    public BoxSpacing spacing() {
        return new BoxSpacing(leftMargin, textGap, rightMargin);
    }

    public Point2D.Double center() {
        return new Point2D.Double(x, y);
    }

    public Rectangle2D bounds() {
        return new Rectangle2D.Double(x - width / 2, y - height / 2, width, height);
    }

    @Override
    public String toString() {
        return person.fullName() + " (gen " + generation + (isPartner() ? ", partner" : "") + ")";
    }
}
