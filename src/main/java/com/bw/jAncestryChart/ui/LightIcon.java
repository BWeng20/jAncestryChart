package com.bw.jAncestryChart.ui;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

/**
 * A small picture of where the light comes from, for beside the slider "Light from": a little tree and a sun on
 * a half circle around it, at the left for 0, above for 50 and at the right for 100. The tree's crown is lit on the
 * sun's side. Grey while the slider is off.
 */
final class LightIcon implements Icon {

    static final int WIDTH = 32;
    static final int HEIGHT = 20;
    /** The tree's foot. */
    private static final double CX = WIDTH / 2.0;
    private static final double CY = HEIGHT - 2;
    /** How far the sun keeps from the tree's foot. */
    private static final double ORBIT = 11.5;
    private static final double SUN = 2.8;

    private final IntSupplier value;
    private final BooleanSupplier enabled;

    /** {@code value}: the slider's value, 0 to 100; {@code enabled}: whether the slider is on. */
    LightIcon(IntSupplier value, BooleanSupplier enabled) {
        this.value = value;
        this.enabled = enabled;
    }

    /** Where the light comes from for the value given (radians, screen coordinates: −π the left, −π/2 above). */
    static double angle(int value) {
        return -Math.PI + Math.max(0, Math.min(100, value)) / 100.0 * Math.PI;
    }

    @Override
    public void paintIcon(Component c, Graphics graphics, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean on = enabled.getAsBoolean();
            double a = angle(value.getAsInt());
            double lx = Math.cos(a);
            double ly = Math.sin(a);
            // the ground and the tree
            g.setStroke(new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(on ? new Color(0x8A7A5C) : Color.GRAY);
            g.draw(new Line2D.Double(CX - 6, CY + 0.5, CX + 6, CY + 0.5));
            g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(on ? new Color(0x6B4A2B) : Color.GRAY);
            g.draw(new Line2D.Double(CX, CY, CX, CY - 2.5));
            double crown = 3;
            double crownY = CY - 2.5 - crown + 0.5;
            g.setColor(on ? new Color(0x4F6A4A) : Color.GRAY);
            g.fill(new Ellipse2D.Double(CX - crown, crownY - crown, 2 * crown, 2 * crown));
            if (on) {
                // the lit side of the crown
                double r = crown * 0.55;
                double hx = CX + lx * crown * 0.45;
                double hy = crownY + ly * crown * 0.45;
                g.setColor(new Color(0x9AAE70));
                g.fill(new Ellipse2D.Double(hx - r, hy - r, 2 * r, 2 * r));
            }
            // the sun
            double sx = CX + lx * ORBIT;
            double sy = CY + ly * ORBIT;
            Color rays = on ? new Color(0xE8A317) : Color.GRAY;
            g.setColor(rays);
            g.setStroke(new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int k = 0; k < 8; k++) {
                double ra = k * Math.PI / 4;
                g.draw(new Line2D.Double(sx + Math.cos(ra) * (SUN + 1), sy + Math.sin(ra) * (SUN + 1),
                        sx + Math.cos(ra) * (SUN + 2.4), sy + Math.sin(ra) * (SUN + 2.4)));
            }
            g.setColor(on ? new Color(0xF5B82E) : Color.LIGHT_GRAY);
            g.fill(new Ellipse2D.Double(sx - SUN, sy - SUN, 2 * SUN, 2 * SUN));
        } finally {
            g.dispose();
        }
    }

    @Override
    public int getIconWidth() {
        return WIDTH;
    }

    @Override
    public int getIconHeight() {
        return HEIGHT;
    }
}
