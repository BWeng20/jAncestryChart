package com.bw.jAncestryChart.ui;

import com.bw.jAncestryChart.layout.LabelGeometry;
import com.bw.jAncestryChart.render.PortraitCache;
import com.bw.jAncestryChart.render.PortraitLook;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

/**
 * A picture under the portrait's oval, shown large: dragging moves the picture, the mouse wheel makes it larger or
 * smaller around the oval's middle. What the oval shows is {@link #part()}, in fractions of the picture's width and
 * height (as {@link PortraitCache} takes it); it may reach beyond the picture, but its middle stays on the picture.
 * Each change is announced as the property {@code "part"}.
 *
 * <p>The picture is shown in its look ({@link PortraitLook}: mirrored, black and white or sepia); parts are those of
 * the picture as the look shows it, so mirroring it mirrors the part too.
 */
final class PortraitEditor extends JComponent {

    private static final long serialVersionUID = 1L;

    /** The oval, four times as large as in the chart. */
    static final double OVAL_WIDTH = 4 * LabelGeometry.PORTRAIT_WIDTH;
    static final double OVAL_HEIGHT = 4 * LabelGeometry.PORTRAIT_HEIGHT;
    private static final int MARGIN_X = 90;
    private static final int MARGIN_Y = 36;
    /** One step of the mouse wheel makes the picture this much larger or smaller. */
    static final double WHEEL_STEP = 1.1;
    /** The part may be this small or large, compared to one that just holds the whole picture. */
    private static final double SMALLEST = 0.08;
    private static final double LARGEST = 1.5;
    /** The picture is shown at most this large (its longer side). */
    private static final int SHOWN = 1200;

    private static final Color BACKDROP = new Color(0x3c3a36);
    private static final Color OVAL_GROUND = new Color(0xf7f1e3);
    private static final Color OUTSIDE = new Color(0, 0, 0, 150);
    private static final Color RIM = new Color(0xb08d4a);

    /** The picture as large as it is shown, not mirrored nor toned. */
    private final transient BufferedImage plain;
    /** {@link #plain}, mirrored if the look says so. */
    private transient BufferedImage oriented;
    /** {@link #oriented} in the look's colours. */
    private transient BufferedImage shown;
    private transient Rectangle2D automatic;
    private transient PortraitLook look;
    /** Height of the part in fractions of the picture's height: smallest and largest. */
    private final double least;
    private final double most;
    private transient Rectangle2D part;
    private transient Point last;

    /**
     * @param picture   the picture
     * @param part      the part shown now
     * @param automatic the part shown without a choice by hand ({@link #reset()})
     */
    PortraitEditor(BufferedImage picture, Rectangle2D part, Rectangle2D automatic) {
        this(picture, part, automatic, PortraitLook.PLAIN);
    }

    /**
     * @param picture   the picture (not mirrored)
     * @param part      the part shown now (of the picture as {@code look} shows it)
     * @param automatic the part shown without a choice by hand ({@link #reset()}; of the picture as {@code look}
     *                  shows it)
     * @param look      how the picture is shown now
     */
    PortraitEditor(BufferedImage picture, Rectangle2D part, Rectangle2D automatic, PortraitLook look) {
        this.plain = PortraitCache.shrink(picture, SHOWN);
        this.look = look;
        this.oriented = look.mirrored() ? PortraitLook.mirror(plain) : plain;
        this.shown = look.toned(oriented);
        this.automatic = copy(automatic);
        this.part = copy(part);
        // the height of a part that just holds the whole picture
        double whole = Math.max(1, ratio() / oval());
        this.least = Math.min(SMALLEST * whole, Math.min(part.getHeight(), automatic.getHeight()));
        this.most = Math.max(LARGEST * whole, Math.max(part.getHeight(), automatic.getHeight()));
        setPreferredSize(new Dimension((int) OVAL_WIDTH + 2 * MARGIN_X, (int) OVAL_HEIGHT + 2 * MARGIN_Y));
        setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                last = e.getPoint();
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (last != null) {
                    shift(e.getX() - last.x, e.getY() - last.y);
                }
                last = e.getPoint();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                last = null;
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                zoom(Math.pow(WHEEL_STEP, e.getPreciseWheelRotation()));
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
    }

    /** The part of the picture the oval shows. */
    Rectangle2D part() {
        return copy(part);
    }

    Rectangle2D automatic() {
        return copy(automatic);
    }

    /** How the picture is shown. */
    PortraitLook look() {
        return look;
    }

    /**
     * Shows the picture in {@code next}: mirroring it (or back) mirrors the part shown and the automatic part too, so
     * that the oval still shows the same of the picture.
     */
    void setLook(PortraitLook next) {
        PortraitLook old = look;
        look = next;
        if (next.mirrored() != old.mirrored()) {
            oriented = next.mirrored() ? PortraitLook.mirror(plain) : plain;
            automatic = PortraitLook.mirror(automatic);
            change(PortraitLook.mirror(part));
        }
        shown = next.toned(oriented);
        repaint();
        firePropertyChange("look", old, next);
    }

    /** Back to the part shown without a choice by hand. */
    void reset() {
        change(copy(automatic));
    }

    /** Moves the picture by {@code dx}, {@code dy} pixels of this view. */
    void shift(double dx, double dy) {
        double perWidth = OVAL_WIDTH / part.getWidth();
        double perHeight = OVAL_HEIGHT / part.getHeight();
        change(placed(part.getCenterX() - dx / perWidth, part.getCenterY() - dy / perHeight, part.getHeight()));
    }

    /** Makes the part {@code factor} times as large (the picture smaller), around the oval's middle. */
    void zoom(double factor) {
        double h = Math.max(least, Math.min(most, part.getHeight() * factor));
        change(placed(part.getCenterX(), part.getCenterY(), h));
    }

    /** How large the picture is shown, from 0 (smallest) to 1 (largest). */
    double scale() {
        return Math.log(most / part.getHeight()) / Math.log(most / least);
    }

    /** Shows the picture as large as {@code scale} says ({@link #scale()}), around the oval's middle. */
    void setScale(double scale) {
        double h = most * Math.pow(least / most, Math.max(0, Math.min(1, scale)));
        change(placed(part.getCenterX(), part.getCenterY(), h));
    }

    /** The part {@code h} high (in fractions of the picture) with its middle at x, y (kept on the picture). */
    private Rectangle2D placed(double x, double y, double h) {
        double w = h * oval() / ratio();
        double cx = Math.max(0, Math.min(1, x));
        double cy = Math.max(0, Math.min(1, y));
        return new Rectangle2D.Double(cx - w / 2, cy - h / 2, w, h);
    }

    private void change(Rectangle2D next) {
        Rectangle2D old = part;
        part = next;
        repaint();
        firePropertyChange("part", old, copy(next));
    }

    /** Width to height of the picture. */
    private double ratio() {
        return shown.getWidth() / (double) shown.getHeight();
    }

    private static double oval() {
        return LabelGeometry.PORTRAIT_WIDTH / LabelGeometry.PORTRAIT_HEIGHT;
    }

    private static Rectangle2D copy(Rectangle2D r) {
        return new Rectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight());
    }

    /** The oval in this view. */
    Ellipse2D oval(int width, int height) {
        return new Ellipse2D.Double((width - OVAL_WIDTH) / 2, (height - OVAL_HEIGHT) / 2, OVAL_WIDTH, OVAL_HEIGHT);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int w = getWidth();
            int h = getHeight();
            g.setColor(BACKDROP);
            g.fillRect(0, 0, w, h);
            Ellipse2D oval = oval(w, h);
            g.setColor(OVAL_GROUND);
            g.fill(oval);
            // the part fills the oval's box
            double sx = OVAL_WIDTH / (part.getWidth() * shown.getWidth());
            double sy = OVAL_HEIGHT / (part.getHeight() * shown.getHeight());
            AffineTransform at = AffineTransform.getTranslateInstance(
                    oval.getX() - part.getX() * shown.getWidth() * sx, oval.getY() - part.getY() * shown.getHeight() * sy);
            at.scale(sx, sy);
            g.drawImage(shown, at, null);
            Area outside = new Area(new Rectangle2D.Double(0, 0, w, h));
            outside.subtract(new Area(oval));
            g.setColor(OUTSIDE);
            g.fill(outside);
            g.setColor(RIM);
            g.setStroke(new BasicStroke(2f));
            g.draw(oval);
        } finally {
            g.dispose();
        }
    }
}
