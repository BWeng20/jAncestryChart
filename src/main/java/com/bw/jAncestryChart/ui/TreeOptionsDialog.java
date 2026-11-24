package com.bw.jAncestryChart.ui;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.I18n;
import com.bw.jAncestryChart.layout.ChartShape;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.Growth;
import com.bw.jAncestryChart.layout.LineStyle;

import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Point;
import java.util.function.IntFunction;

/**
 * A tool window for how parents and children are connected: the line style, the width of simple lines and
 * of the lines between partners, and for the trunk style its filling and thickness, the shape of the wood (sway, irregular thickness, branch collars) and its surface
 * (shading and bark). It stays open beside the main window while the chart is changed. Changes that move
 * the wood lay the chart out again; filling, shading and bark only repaint it.
 */
final class TreeOptionsDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final JComboBox<LineStyle> lineStyle = new JComboBox<>(LineStyle.values());
    private final JComboBox<ChartShape> shapeBox = new JComboBox<>(ChartShape.values());
    private final JLabel shapeLabel = new JLabel(tr("options.layout"));
    private final JSlider lineWidth = slider(percent(GenerationLayout.Settings.MIN_LINE_WIDTH / 10),
            percent(GenerationLayout.Settings.MAX_LINE_WIDTH / 10));
    private final JLabel lineWidthLabel = new JLabel(tr("options.lineWidth"));
    private JLabel lineWidthText;
    private final JSlider marriageLine = slider(5, 80);
    private final JCheckBox fill = new JCheckBox(tr("options.fill"));
    private final JSlider thickness = slider(percent(GenerationLayout.Settings.MIN_THICKNESS),
            percent(GenerationLayout.Settings.MAX_THICKNESS));
    private final JSlider sway = slider(0, 100);
    private final JSlider irregularity = slider(0, 100);
    private final JSlider collar = slider(0, 100);
    private final JSlider foliage = slider(0, 100);
    private final JSlider shoots = slider(0, 100);
    private final JSlider shootLength = slider(0, 100);
    private final JSlider rootWidth = slider(0, 100);
    private final JSlider rootLength = slider(0, 100);
    private final JSlider shading = slider(0, 100);
    private final JSlider bark = slider(0, 100);
    /** Everything that only applies to the trunk style. */
    private final JPanel shape = group(tr("options.group.shape"));
    private final JPanel surface = group(tr("options.group.surface"));
    private final JLabel thicknessLabel = new JLabel(tr("options.thickness"));
    private JLabel thicknessPercent;
    /** All captions are as wide as the widest one (in any language), so the controls of all groups line up. */
    private final int captionWidth = captionWidth("options.style", "options.layout", "options.lineWidth",
            "options.marriageLine", "options.thickness", "options.sway", "options.irregularity", "options.collar",
            "options.foliage", "options.shoots", "options.shootLength", "options.rootWidth", "options.rootLength",
            "options.shading", "options.bark");

    /**
     * @param onLayout called when the line style or the shape of the wood changed (sliders: when let go)
     * @param onPaint  called while the marriage line, filling, shading or bark change
     */
    TreeOptionsDialog(Frame owner, LineStyle style, ChartShape shapeValue, double lineWidthValue,
                      double marriageLineValue,
                      boolean fillValue, double thicknessValue,
                      Growth growth,
                      double shadingValue, double barkValue, Runnable onLayout, Runnable onPaint) {
        super(owner, tr("options.title"), false);
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        lineStyle.setSelectedItem(style);
        shapeBox.setSelectedItem(shapeValue);
        lineWidth.setValue((int) Math.round(lineWidthValue * 10));
        marriageLine.setValue((int) Math.round(marriageLineValue * 10));
        fill.setSelected(fillValue);
        thickness.setValue(percent(thicknessValue));
        sway.setValue(percent(growth.sway()));
        irregularity.setValue(percent(growth.irregularity()));
        collar.setValue(percent(growth.collar()));
        foliage.setValue(percent(growth.foliage()));
        shoots.setValue(percent(growth.shoots()));
        shootLength.setValue(percent(growth.shootLength()));
        rootWidth.setValue(percent(growth.rootWidth()));
        rootLength.setValue(percent(growth.rootLength()));
        shading.setValue(percent(shadingValue));
        bark.setValue(percent(barkValue));

        JPanel lines = group(tr("options.group.lines"));
        lineStyle.setToolTipText(tr("options.style.tip"));
        row(lines, 0, caption(tr("options.style")), lineStyle, null);
        row(lines, 1, sized(shapeLabel), shapeBox, tr("options.layout.tip"));
        lineWidthText = row(lines, 2, sized(lineWidthLabel), lineWidth, tr("options.lineWidth.tip"),
                TreeOptionsDialog::pixels);
        row(lines, 3, caption(tr("options.marriageLine")), marriageLine, tr("options.marriageLine.tip"),
                TreeOptionsDialog::pixels);
        fill.setToolTipText(tr("options.fill.tip"));
        row(lines, 4, null, fill, null);
        thicknessPercent = row(lines, 5, sized(thicknessLabel), thickness, tr("options.thickness.tip"));
        row(shape, 0, caption(tr("options.sway")), sway, tr("options.sway.tip"));
        row(shape, 1, caption(tr("options.irregularity")), irregularity, tr("options.irregularity.tip"));
        row(shape, 2, caption(tr("options.collar")), collar, tr("options.collar.tip"));
        row(shape, 3, caption(tr("options.foliage")), foliage, tr("options.foliage.tip"));
        row(shape, 4, caption(tr("options.shoots")), shoots, tr("options.shoots.tip"));
        row(shape, 5, caption(tr("options.shootLength")), shootLength, tr("options.shootLength.tip"));
        row(shape, 6, caption(tr("options.rootWidth")), rootWidth, tr("options.rootWidth.tip"));
        row(shape, 7, caption(tr("options.rootLength")), rootLength, tr("options.rootLength.tip"));
        row(surface, 0, caption(tr("options.shading")), shading, tr("options.shading.tip"));
        row(surface, 1, caption(tr("options.bark")), bark, tr("options.bark.tip"));

        lineStyle.addActionListener(e -> {
            updateEnabled();
            onLayout.run();
        });
        shapeBox.addActionListener(e -> onLayout.run());
        for (JSlider s : new JSlider[] {lineWidth, thickness, sway, irregularity, collar, foliage, shoots,
                shootLength, rootWidth, rootLength}) {
            s.addChangeListener(e -> {
                if (!s.getValueIsAdjusting()) {
                    onLayout.run();
                }
            });
        }
        fill.addActionListener(e -> onPaint.run());
        marriageLine.addChangeListener(e -> onPaint.run());
        shading.addChangeListener(e -> onPaint.run());
        bark.addChangeListener(e -> onPaint.run());

        JPanel groups = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(0, 0, 6, 0);
        groups.add(lines, c);
        groups.add(shape, c);
        groups.add(surface, c);
        JLabel hint = new JLabel(tr("options.hint"));
        hint.setEnabled(false);
        JPanel content = new JPanel(new BorderLayout(0, 4));
        content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        content.add(groups, BorderLayout.CENTER);
        content.add(hint, BorderLayout.SOUTH);
        setContentPane(content);
        updateEnabled();
        pack();
        setMinimumSize(getSize());
    }

    /** Shows the window beside the main window (the first time) or brings it to the front. */
    void showBeside(Frame owner) {
        if (!isVisible()) {
            Point p = owner.getLocationOnScreen();
            setLocation(p.x + owner.getWidth() - getWidth() - 24, p.y + 120);
        }
        setVisible(true);
        toFront();
    }

    LineStyle lineStyle() {
        return (LineStyle) lineStyle.getSelectedItem();
    }

    /** Trunk style: in rows or as a fan. */
    ChartShape shape() {
        return (ChartShape) shapeBox.getSelectedItem();
    }

    /** Width of the lines between partners standing apart, in pixels. */
    double marriageLine() {
        return marriageLine.getValue() / 10.0;
    }

    /** Width of the straight, bent and curved lines in pixels. */
    double lineWidth() {
        return lineWidth.getValue() / 10.0;
    }

    boolean fill() {
        return fill.isSelected();
    }

    double thickness() {
        return thickness.getValue() / 100.0;
    }

    Growth growth() {
        return new Growth(sway.getValue() / 100.0, irregularity.getValue() / 100.0, collar.getValue() / 100.0,
                foliage.getValue() / 100.0, shoots.getValue() / 100.0, shootLength.getValue() / 100.0,
                rootWidth.getValue() / 100.0, rootLength.getValue() / 100.0);
    }

    double shading() {
        return shading.getValue() / 100.0;
    }

    double bark() {
        return bark.getValue() / 100.0;
    }

    /** The trunk style's options are only enabled while it is chosen. */
    private void updateEnabled() {
        boolean wood = lineStyle().filled();
        lineWidth.setEnabled(!wood);
        lineWidthLabel.setEnabled(!wood);
        lineWidthText.setEnabled(!wood);
        fill.setEnabled(wood);
        shapeBox.setEnabled(wood);
        shapeLabel.setEnabled(wood);
        thickness.setEnabled(wood);
        thicknessLabel.setEnabled(wood);
        thicknessPercent.setEnabled(wood);
        setEnabledDeep(shape, wood);
        setEnabledDeep(surface, wood);
    }

    private static void setEnabledDeep(Container container, boolean enabled) {
        container.setEnabled(enabled);
        for (Component c : container.getComponents()) {
            if (c instanceof Container inner) {
                setEnabledDeep(inner, enabled);
            } else {
                c.setEnabled(enabled);
            }
        }
    }

    private static JSlider slider(int min, int max) {
        JSlider s = new JSlider(min, max, Math.max(min, Math.min(max, 100)));
        s.setPreferredSize(new Dimension(180, s.getPreferredSize().height));
        return s;
    }

    private static JPanel group(String title) {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(title),
                BorderFactory.createEmptyBorder(2, 6, 4, 6)));
        return panel;
    }

    private static int captionWidth(String... keys) {
        JLabel probe = new JLabel();
        FontMetrics fm = probe.getFontMetrics(probe.getFont());
        int widest = 0;
        for (String key : keys) {
            widest = Math.max(widest, fm.stringWidth(tr(key)));
        }
        return widest + 4;
    }

    private JLabel caption(String text) {
        return sized(new JLabel(text));
    }

    private JLabel sized(JLabel label) {
        label.setPreferredSize(new Dimension(captionWidth, label.getPreferredSize().height));
        return label;
    }

    /**
     * A row: caption (or nothing), the control and, for a slider, its value in percent (returned; otherwise
     * {@code null}).
     */
    private JLabel row(JPanel panel, int y, JLabel label, JComponent control, String tooltip) {
        return row(panel, y, label, control, tooltip, value -> tr("unit.percent", value));
    }

    /** Like {@link #row(JPanel, int, JLabel, JComponent, String)}, with the slider's value shown by {@code format}. */
    private JLabel row(JPanel panel, int y, JLabel label, JComponent control, String tooltip,
                       IntFunction<String> format) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = y;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(2, 0, 2, 8);
        if (label != null) {
            label.setToolTipText(tooltip != null ? tooltip : control.getToolTipText());
            panel.add(label, c);
        } else {
            panel.add(caption(""), c);
        }
        if (tooltip != null) {
            control.setToolTipText(tooltip);
        }
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        if (control instanceof JSlider slider) {
            panel.add(control, c);
            JLabel value = new JLabel();
            Runnable update = () -> value.setText(format.apply(slider.getValue()));
            update.run();
            slider.addChangeListener(e -> update.run());
            value.setPreferredSize(new Dimension(value.getFontMetrics(value.getFont()).stringWidth(pixels(80)) + 6,
                    value.getPreferredSize().height));
            c.fill = GridBagConstraints.NONE;
            c.weightx = 0;
            c.insets = new Insets(2, 0, 2, 0);
            panel.add(value, c);
            return value;
        }
        c.gridwidth = 2;
        panel.add(control, c);
        return null;
    }

    /** A slider value in tenths of a pixel as text, e.g. {@code 1.5 px} (German: {@code 1,5 px}). */
    private static String pixels(int tenths) {
        return tr("unit.px", String.format(I18n.locale(), "%.1f", tenths / 10.0));
    }

    private static int percent(double value) {
        return (int) Math.round(value * 100);
    }
}
