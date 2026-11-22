package com.bw.jAncestryChart.ui;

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
    private final JSlider lineWidth = slider(percent(GenerationLayout.Settings.MIN_LINE_WIDTH / 10),
            percent(GenerationLayout.Settings.MAX_LINE_WIDTH / 10));
    private final JLabel lineWidthLabel = new JLabel("Line width");
    private JLabel lineWidthText;
    private final JSlider marriageLine = slider(5, 80);
    private final JCheckBox fill = new JCheckBox("Fill the wood");
    private final JSlider thickness = slider(percent(GenerationLayout.Settings.MIN_THICKNESS),
            percent(GenerationLayout.Settings.MAX_THICKNESS));
    private final JSlider sway = slider(0, 100);
    private final JSlider irregularity = slider(0, 100);
    private final JSlider collar = slider(0, 100);
    private final JSlider foliage = slider(0, 100);
    private final JSlider shoots = slider(0, 100);
    private final JSlider shading = slider(0, 100);
    private final JSlider bark = slider(0, 100);
    /** Everything that only applies to the trunk style. */
    private final JPanel shape = group("Wood shape");
    private final JPanel surface = group("Surface");
    private final JLabel thicknessLabel = new JLabel("Thickness");
    private JLabel thicknessPercent;
    /** All captions are as wide as the widest one, so the controls of all groups line up. */
    private final int captionWidth = new JLabel().getFontMetrics(new JLabel().getFont())
            .stringWidth("Irregular thickness") + 4;

    /**
     * @param onLayout called when the line style or the shape of the wood changed (sliders: when let go)
     * @param onPaint  called while the marriage line, filling, shading or bark change
     */
    TreeOptionsDialog(Frame owner, LineStyle style, double lineWidthValue, double marriageLineValue,
                      boolean fillValue, double thicknessValue,
                      Growth growth,
                      double shadingValue, double barkValue, Runnable onLayout, Runnable onPaint) {
        super(owner, "Tree options", false);
        setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
        lineStyle.setSelectedItem(style);
        lineWidth.setValue((int) Math.round(lineWidthValue * 10));
        marriageLine.setValue((int) Math.round(marriageLineValue * 10));
        fill.setSelected(fillValue);
        thickness.setValue(percent(thicknessValue));
        sway.setValue(percent(growth.sway()));
        irregularity.setValue(percent(growth.irregularity()));
        collar.setValue(percent(growth.collar()));
        foliage.setValue(percent(growth.foliage()));
        shoots.setValue(percent(growth.shoots()));
        shading.setValue(percent(shadingValue));
        bark.setValue(percent(barkValue));

        JPanel lines = group("Lines");
        lineStyle.setToolTipText("<html><b>Straight:</b> parents stand right above their child and move apart where<br>"
                + "their own parents need the room.<br>"
                + "<b>Bent:</b> married couples always touch and right-angled lines bend to reach them.<br>"
                + "<b>Curved:</b> like Bent, with smooth, tree-like branches.<br>"
                + "<b>Trunk:</b> like Bent, but the connections are wood that grows like a tree and gets<br>"
                + "thinner towards the outer generations.</html>");
        row(lines, 0, caption("Style"), lineStyle, null);
        lineWidthText = row(lines, 1, sized(lineWidthLabel), lineWidth,
                "Straight, bent and curved lines: how wide they are", TreeOptionsDialog::pixels);
        row(lines, 2, caption("Marriage line"), marriageLine,
                "How wide the lines between partners standing apart are (all styles)", TreeOptionsDialog::pixels);
        fill.setToolTipText("Fill the wood (otherwise only its outline is drawn)");
        row(lines, 3, null, fill, null);
        String thicknessTip = "How thick the wood is (100% = normal)";
        thicknessPercent = row(lines, 4, sized(thicknessLabel), thickness, thicknessTip);
        row(shape, 0, caption("Sway"), sway, "A gentle, irregular sideways wave along the branches");
        row(shape, 1, caption("Irregular thickness"), irregularity,
                "Small changes of the thickness along the branches");
        row(shape, 2, caption("Branch collar"), collar, "The swelling where a thinner bough leaves the trunk");
        row(shape, 3, caption("Twigs & leaves"), foliage,
                "Crowns of twigs and leaves where the tree ends (0: the wood ends inside the boxes)");
        row(shape, 4, caption("Shoots"), shoots,
                "Small shoots with leaves growing from the wood into free space (0: none)");
        row(surface, 0, caption("Shading"), shading, "Shades the wood round, lit from the left");
        row(surface, 1, caption("Bark"), bark, "Lines of bark along the thicker branches");

        lineStyle.addActionListener(e -> {
            updateEnabled();
            onLayout.run();
        });
        for (JSlider s : new JSlider[] {lineWidth, thickness, sway, irregularity, collar, foliage, shoots}) {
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
        JLabel hint = new JLabel("<html>The line width applies to Straight, Bent and Curved, the marriage line<br>"
                + "to all styles; filling, thickness, wood shape and surface to Trunk.</html>");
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
                foliage.getValue() / 100.0, shoots.getValue() / 100.0);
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
        return row(panel, y, label, control, tooltip, value -> value + "%");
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
            value.setPreferredSize(new Dimension(value.getFontMetrics(value.getFont()).stringWidth("8.0 px") + 6,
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

    /** A slider value in tenths of a pixel as text, e.g. {@code 1.5 px}. */
    private static String pixels(int tenths) {
        return tenths / 10 + "." + tenths % 10 + " px";
    }

    private static int percent(double value) {
        return (int) Math.round(value * 100);
    }
}
