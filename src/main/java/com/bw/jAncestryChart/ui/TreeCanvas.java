package com.bw.jAncestryChart.ui;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.TreeLayout;
import com.bw.jAncestryChart.model.Family;
import com.bw.jAncestryChart.model.LifeEvent;
import com.bw.jAncestryChart.model.Person;
import com.bw.jAncestryChart.render.TreeRenderer;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import javax.swing.ToolTipManager;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The drawing surface: shows a {@link TreeLayout}, lets the user pan (drag), zoom (wheel, +/-),
 * fit (double-click, 0), pick a person (click) and open a person's menu (right click).
 */
public final class TreeCanvas extends JComponent {

    private static final long serialVersionUID = 1L;
    private static final double MIN_SCALE = 0.02;
    private static final double MAX_SCALE = 10;

    private final transient TreeRenderer renderer;
    private final AffineTransform view = new AffineTransform();
    private transient TreeLayout layout;
    private transient BranchNode hover;
    private transient Consumer<Person> personClicked = p -> { };
    private transient Function<Person, JPopupMenu> personMenu = p -> null;
    private transient TreeRenderer.Options options = TreeRenderer.Options.defaults();
    private transient Runnable viewChanged = () -> { };
    private boolean userMoved;
    private Point dragStart;
    private AffineTransform dragView;
    private boolean dragged;

    public TreeCanvas(TreeRenderer renderer) {
        this.renderer = renderer;
        setOpaque(true);
        setFocusable(true);
        setPreferredSize(new Dimension(1100, 760));
        ToolTipManager.sharedInstance().registerComponent(this);

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                if (showPersonMenu(e)) {
                    return;
                }
                dragStart = e.getPoint();
                dragView = new AffineTransform(view);
                dragged = false;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (dragStart == null) {
                    return;
                }
                int dx = e.getX() - dragStart.x;
                int dy = e.getY() - dragStart.y;
                if (!dragged && Math.hypot(dx, dy) < 4) {
                    return;
                }
                dragged = true;
                setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                view.setTransform(dragView);
                view.preConcatenate(AffineTransform.getTranslateInstance(dx, dy));
                userMoved = true;
                repaint();
                viewChanged.run();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (!dragged && showPersonMenu(e)) {
                    dragStart = null;
                    return;
                }
                dragStart = null;
                updateHover(e.getPoint());
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (dragged || e.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                BranchNode node = nodeAt(e.getPoint());
                if (node != null && e.getClickCount() == 1) {
                    personClicked.accept(node.person());
                } else if (node == null && e.getClickCount() == 2) {
                    fit();
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                updateHover(e.getPoint());
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                zoom(Math.pow(1.15, -e.getPreciseWheelRotation()), e.getPoint());
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (!userMoved) {
                    fit();
                }
            }
        });
        bindKey("PLUS", "ADD", "EQUALS", () -> zoomCentered(1.25));
        bindKey("MINUS", "SUBTRACT", null, () -> zoomCentered(0.8));
        bindKey("0", "NUMPAD0", "HOME", this::fit);
        bindKey("LEFT", null, null, () -> pan(60, 0));
        bindKey("RIGHT", null, null, () -> pan(-60, 0));
        bindKey("UP", null, null, () -> pan(0, 60));
        bindKey("DOWN", null, null, () -> pan(0, -60));
    }

    /**
     * Supplies the menu for a person's box, shown on a right click (the platform's popup trigger); the
     * supplier may return {@code null} for no menu.
     */
    public void setPersonMenu(Function<Person, JPopupMenu> menu) {
        personMenu = menu == null ? p -> null : menu;
    }

    /** Shows the menu of the person under the mouse if the event asks for a popup menu. */
    private boolean showPersonMenu(MouseEvent e) {
        if (!e.isPopupTrigger()) {
            return false;
        }
        BranchNode node = nodeAt(e.getPoint());
        JPopupMenu menu = node == null ? null : personMenu.apply(node.person());
        if (menu == null) {
            return false;
        }
        menu.show(this, e.getX(), e.getY());
        return true;
    }

    /** Called whenever the chart is zoomed, moved or fitted, e.g. to show the zoom factor. */
    public void setViewListener(Runnable listener) {
        viewChanged = listener == null ? () -> { } : listener;
    }

    /** The zoom factor: 1 shows the chart at its natural size. */
    public double scale() {
        return view.getScaleX();
    }

    /** Zooms to {@code scale} around the middle of the window. */
    public void zoomTo(double scale) {
        zoomCentered(scale / view.getScaleX());
    }

    /** Called with the person whose plaque was clicked. */
    public void setPersonClickHandler(Consumer<Person> handler) {
        personClicked = handler == null ? p -> { } : handler;
    }

    /** How the chart is painted (portraits, filled branches); repaints. */
    public void setRenderOptions(TreeRenderer.Options options) {
        this.options = options;
        repaint();
    }

    public TreeLayout treeLayout() {
        return layout;
    }

    /** Shows a new chart, fitted to the window. */
    public void showLayout(TreeLayout newLayout) {
        showLayout(newLayout, false);
    }

    /**
     * Shows a chart. With {@code keepView} (the same chart, only drawn with other settings) a view the user
     * has zoomed or moved is kept: the scale stays and the root person's box stays where it is on the
     * screen, even if the settings moved everything else around it. Otherwise the chart is fitted to the
     * window.
     */
    public void showLayout(TreeLayout newLayout, boolean keepView) {
        TreeLayout old = layout;
        layout = newLayout;
        hover = null;
        if (keepView && userMoved && old != null
                && old.root().person().id().equals(newLayout.root().person().id())) {
            Point2D before = view.transform(old.root().center(), null);
            Point2D after = view.transform(newLayout.root().center(), null);
            view.preConcatenate(AffineTransform.getTranslateInstance(before.getX() - after.getX(),
                    before.getY() - after.getY()));
            repaint();
            viewChanged.run();
            return;
        }
        userMoved = false;
        fit();
        repaint();
    }

    /**
     * The view the user has zoomed or moved to: the zoom factor and the point of the chart in the middle of the
     * window; {@code null} while the chart is fitted to the window.
     */
    public double[] movedView() {
        if (!userMoved || getWidth() <= 0 || getHeight() <= 0) {
            return null;
        }
        try {
            Point2D middle = view.inverseTransform(new Point2D.Double(getWidth() / 2.0, getHeight() / 2.0), null);
            return new double[]{view.getScaleX(), middle.getX(), middle.getY()};
        } catch (NoninvertibleTransformException e) {
            return null;
        }
    }

    /** Shows the chart at {@code scale} with the point {@code x}, {@code y} in the middle of the window. */
    public void showView(double scale, double x, double y) {
        double s = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
        view.setToIdentity();
        view.translate(getWidth() / 2.0, getHeight() / 2.0);
        view.scale(s, s);
        view.translate(-x, -y);
        userMoved = true;
        repaint();
        viewChanged.run();
    }

    /** A copy of the current transform from chart to screen coordinates. */
    AffineTransform viewTransform() {
        return new AffineTransform(view);
    }

    public void fit() {
        if (layout == null || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        Rectangle2D b = layout.bounds();
        double scale = Math.min(getWidth() / b.getWidth(), getHeight() / b.getHeight()) * 0.97;
        view.setToIdentity();
        view.translate(getWidth() / 2.0, getHeight() / 2.0);
        view.scale(scale, scale);
        view.translate(-b.getCenterX(), -b.getCenterY());
        userMoved = false;
        repaint();
        viewChanged.run();
    }

    public void zoomCentered(double factor) {
        zoom(factor, new Point(getWidth() / 2, getHeight() / 2));
    }

    private void zoom(double factor, Point anchor) {
        double current = view.getScaleX();
        double target = Math.max(MIN_SCALE, Math.min(MAX_SCALE, current * factor));
        double f = target / current;
        AffineTransform z = new AffineTransform();
        z.translate(anchor.x, anchor.y);
        z.scale(f, f);
        z.translate(-anchor.x, -anchor.y);
        view.preConcatenate(z);
        userMoved = true;
        repaint();
        viewChanged.run();
    }

    private void pan(double dx, double dy) {
        view.preConcatenate(AffineTransform.getTranslateInstance(dx, dy));
        userMoved = true;
        repaint();
        viewChanged.run();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            TreeRenderer.applyQualityHints(g);
            renderer.paintBackground(g, getWidth(), getHeight());
            if (layout == null) {
                paintHint(g);
                return;
            }
            g.transform(view);
            renderer.paint(g, layout, options, hover);
        } finally {
            g.dispose();
        }
    }

    private void paintHint(Graphics2D g) {
        String text = tr("canvas.hint");
        g.setFont(new Font(Font.SERIF, Font.ITALIC, 22));
        g.setColor(new Color(0x75695A));
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, (getWidth() - fm.stringWidth(text)) / 2, getHeight() / 2);
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        BranchNode node = nodeAt(e.getPoint());
        return node == null ? null : describe(node, layout.showsMarriages());
    }

    private void updateHover(Point p) {
        BranchNode node = nodeAt(p);
        if (node != hover) {
            hover = node;
            repaint();
        }
        if (dragStart == null) {
            setCursor(Cursor.getPredefinedCursor(node != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        }
    }

    private BranchNode nodeAt(Point p) {
        if (layout == null) {
            return null;
        }
        try {
            Point2D world = view.inverseTransform(p, null);
            return layout.nodeAt(world.getX(), world.getY());
        } catch (NoninvertibleTransformException e) {
            return null;
        }
    }

    static String describe(BranchNode node, boolean marriages) {
        Person p = node.person();
        StringBuilder sb = new StringBuilder("<html><b>").append(escape(p.fullName())).append("</b>");
        appendEvent(sb, p.birth());
        appendEvent(sb, p.death());
        if (p.isDeceased() && (p.death() == null || p.death().describe().isEmpty())) {
            sb.append("<br>").append(tr("tip.deceased"));
        }
        if (!p.occupations().isEmpty()) {
            sb.append("<br>").append(tr("tip.occupation", escape(String.join(", ", p.occupations()))));
        }
        for (Family f : p.familiesAsSpouse()) {
            Person partner = f.partnerOf(p);
            if (partner == null) {
                continue;
            }
            sb.append("<br>∞ ").append(escape(partner.fullName()));
            String married = f.marriage() == null ? "" : f.marriage().describe();
            if (!married.isEmpty() || f.isDivorced()) {
                String text = !f.isDivorced() ? escape(married)
                        : married.isEmpty() ? tr("tip.divorced") : tr("tip.marriedDivorced", escape(married));
                sb.append(" (").append(text).append(')');
            }
        }
        Family parents = node.parentFamily();
        if (marriages && parents != null) {
            String married = parents.marriage() == null ? "" : parents.marriage().describe();
            sb.append("<br>").append(married.isEmpty() ? tr("tip.parentsMarriedUnknown")
                    : tr("tip.parentsMarried", escape(married)));
            if (parents.isDivorced()) {
                sb.append(tr("tip.laterDivorced"));
            }
        }
        sb.append("<br><i>").append(tr("tip.clickHint")).append("</i></html>");
        return sb.toString();
    }

    private static void appendEvent(StringBuilder sb, LifeEvent event) {
        if (event != null && !event.describe().isEmpty()) {
            sb.append("<br>").append(tr("tip.event", event.label(), escape(event.describe())));
        }
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void bindKey(String key, String alternative, String third, Runnable action) {
        String name = "action-" + key;
        for (String k : new String[] {key, alternative, third}) {
            if (k != null) {
                getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(k), name);
            }
        }
        getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }
}
