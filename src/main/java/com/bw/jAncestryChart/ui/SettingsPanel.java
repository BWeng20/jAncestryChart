package com.bw.jAncestryChart.ui;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.I18n;
import com.bw.jAncestryChart.LaunchOptions;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.Growth;
import com.bw.jAncestryChart.layout.LabelGeometry;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.SealStyle;
import com.bw.jAncestryChart.render.FontStyle;
import com.bw.jAncestryChart.render.NameEmphasis;
import com.bw.jAncestryChart.render.TextFont;
import com.bw.jAncestryChart.render.TreeRenderer;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.ScrollPaneConstants;
import javax.swing.SpinnerNumberModel;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * The settings beside the chart: what the boxes show, how the generations are arranged, the lines and, for
 * the trunk style, the shape and surface of the wood. The sections can be folded; controls that do not apply
 * to the chosen line style are hidden. Changes that move things lay the chart out again (sliders: when let
 * go); the others only repaint it.
 */
final class SettingsPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient Runnable onLayout;
    private final transient Runnable onPaint;
    /** While the controls are set from outside, their listeners keep quiet. */
    private boolean loading;

    // content
    final transient Action boxes;
    final transient Action portraits;
    final transient Action marriages;
    private final transient Map<SealStyle, JRadioButton> seal = new EnumMap<>(SealStyle.class);
    private final transient Map<NameEmphasis, JRadioButton> emphasis = new EnumMap<>(NameEmphasis.class);
    // text: size and style of the given names, the surname and the dates
    private final SpinnerNumberModel givenSize = fontSize(TextFont.GIVEN);
    private final JComboBox<FontStyle> givenStyle = new JComboBox<>(FontStyle.values());
    private final SpinnerNumberModel surnameSize = fontSize(TextFont.SURNAME);
    private final JComboBox<FontStyle> surnameStyle = new JComboBox<>(FontStyle.values());
    private final SpinnerNumberModel datesSize = fontSize(TextFont.DATES);
    private final JComboBox<FontStyle> datesStyle = new JComboBox<>(FontStyle.values());
    // arrangement
    private final JSlider spacing = slider(percent(GenerationLayout.Settings.MIN_SPACING),
            percent(GenerationLayout.Settings.MAX_SPACING));
    private final SpinnerNumberModel compactFrom = new SpinnerNumberModel(4, 1, 100, 1);
    private final SpinnerNumberModel coupleGap = new SpinnerNumberModel(12, 0, 100, 2);
    /** Distance of the portrait from the left edge of a wide box, in pixels. */
    private final SpinnerNumberModel portraitInset = new SpinnerNumberModel((int) LabelGeometry.PORTRAIT_INSET,
            (int) LabelGeometry.MIN_PORTRAIT_INSET, (int) LabelGeometry.MAX_PORTRAIT_INSET, 1);
    /** Radius of the rounded corners of the person boxes, in pixels. */
    private final SpinnerNumberModel cornerRadius = new SpinnerNumberModel(
            (int) TreeRenderer.Options.DEFAULT_CORNER_RADIUS, 0, (int) TreeRenderer.Options.MAX_CORNER_RADIUS, 1);
    // lines
    private final JSlider lineWidth = slider(percent(GenerationLayout.Settings.MIN_LINE_WIDTH / 10),
            percent(GenerationLayout.Settings.MAX_LINE_WIDTH / 10));
    private final JSlider marriageLine = slider(5, 80);
    private final JCheckBox fill = new JCheckBox(tr("options.fill"));
    private final JSlider thickness = slider(percent(GenerationLayout.Settings.MIN_THICKNESS),
            percent(GenerationLayout.Settings.MAX_THICKNESS));
    // wood
    private final JSlider sway = slider(0, 100);
    private final JSlider irregularity = slider(0, 100);
    private final JSlider collar = slider(0, 100);
    private final JSlider foliage = slider(0, 100);
    private final JSlider crownWidth = slider(0, 100);
    private final JSlider wind = slider(0, 100);
    private final JSlider density = slider(0, 100);
    private final JCheckBox fillCrowns = new JCheckBox(tr("options.fillCrowns"));
    private final JCheckBox uniformLight = new JCheckBox(tr("options.uniformLight"));
    private final JSlider lightFrom = slider(0, 100);
    private final JSlider shoots = slider(0, 100);
    private final JSlider shootLength = slider(0, 100);
    private final JSlider rootWidth = slider(0, 100);
    private final JSlider rootLength = slider(0, 100);
    private final JSlider shading = slider(0, 100);
    private final JSlider bark = slider(0, 100);

    /** Rows shown only for the simple line styles, or only for the trunk. */
    private final transient List<Row> simpleOnly = new ArrayList<>();
    private final transient List<Row> trunkOnly = new ArrayList<>();
    private final transient Row sealRow;
    private final Section wood;
    private final Section surface;

    /** All captions are as wide as the widest one (in any language), so the controls of all sections line up. */
    private final int captionWidth = captionWidth("main.spacing", "main.compactFrom", "main.coupleGap", "main.portraitInset", "main.cornerRadius",
            "main.emphasis", "options.givenFont", "options.surnameFont", "options.datesFont", "options.lineWidth", "options.marriageLine", "options.thickness",
            "options.sway", "options.irregularity", "options.collar", "options.foliage", "options.crownWidth", "options.density", "options.wind", "options.lightFrom", "options.shoots",
            "options.shootLength", "options.rootWidth", "options.rootLength", "options.shading", "options.bark");

    /**
     * @param onLayout called when a setting changed that moves things (sliders: when let go)
     * @param onPaint  called when a setting changed that only changes how things are painted
     * @param onReset  called by the button that sets everything back to the defaults
     */
    SettingsPanel(Runnable onLayout, Runnable onPaint, Runnable onReset) {
        super(new BorderLayout());
        this.onLayout = onLayout;
        this.onPaint = onPaint;

        boxes = toggle(tr("main.boxes"), tr("main.boxes.tip"), onPaint);
        portraits = toggle(tr("main.portraits"), null, onLayout);
        marriages = toggle(tr("main.marriages"), tr("main.marriages.tip"), () -> {
            updateSeals();
            onLayout.run();
        });

        // ------------------------------------------------ content
        Section content = new Section(tr("settings.content"), true);
        content.full(new JCheckBox(boxes));
        content.full(new JCheckBox(portraits));
        content.full(new JCheckBox(marriages));
        sealRow = content.row(null, radios(SealStyle.values(), seal, tr("main.seal.tip"), onLayout, 20), null);
        content.row(caption(tr("main.emphasis")),
                radios(NameEmphasis.values(), emphasis, tr("main.emphasis.tip"), onPaint, 0), tr("main.emphasis.tip"));
        content.heading(tr("settings.text"));
        content.row(caption(tr("options.givenFont")), fontControls(givenSize, givenStyle), tr("options.font.tip"));
        content.row(caption(tr("options.surnameFont")), fontControls(surnameSize, surnameStyle),
                tr("options.font.tip"));
        content.row(caption(tr("options.datesFont")), fontControls(datesSize, datesStyle), tr("options.font.tip"));
        content.row(caption(tr("main.cornerRadius")), spinner(cornerRadius, onPaint), tr("main.cornerRadius.tip"));

        // ------------------------------------------------ arrangement
        Section arrangement = new Section(tr("settings.arrangement"), true);
        arrangement.slider(tr("main.spacing"), spacing, tr("main.spacing.tip"), true, SettingsPanel::percentText);
        arrangement.row(caption(tr("main.compactFrom")), spinner(compactFrom), tr("main.compactFrom.tip"));
        arrangement.row(caption(tr("main.coupleGap")), spinner(coupleGap), tr("main.coupleGap.tip"));
        arrangement.row(caption(tr("main.portraitInset")), spinner(portraitInset), tr("main.portraitInset.tip"));

        // ------------------------------------------------ lines
        Section lines = new Section(tr("options.group.lines"), true);
        simpleOnly.add(lines.slider(tr("options.lineWidth"), lineWidth, tr("options.lineWidth.tip"), true,
                SettingsPanel::pixels));
        lines.slider(tr("options.marriageLine"), marriageLine, tr("options.marriageLine.tip"), false,
                SettingsPanel::pixels);
        trunkOnly.add(lines.slider(tr("options.thickness"), thickness, tr("options.thickness.tip"), true,
                SettingsPanel::percentText));
        fill.setToolTipText(tr("options.fill.tip"));
        fill.addActionListener(e -> changed(onPaint));
        trunkOnly.add(lines.row(null, fill, null));

        // ------------------------------------------------ wood
        wood = new Section(tr("options.group.shape"), false);
        wood.heading(tr("settings.growth"));
        wood.slider(tr("options.sway"), sway, tr("options.sway.tip"), true, SettingsPanel::percentText);
        wood.slider(tr("options.irregularity"), irregularity, tr("options.irregularity.tip"), true,
                SettingsPanel::percentText);
        wood.slider(tr("options.collar"), collar, tr("options.collar.tip"), true, SettingsPanel::percentText);
        wood.heading(tr("settings.crown"));
        wood.slider(tr("options.foliage"), foliage, tr("options.foliage.tip"), true, SettingsPanel::percentText);
        wood.slider(tr("options.crownWidth"), crownWidth, tr("options.crownWidth.tip"), true,
                SettingsPanel::percentText);
        wood.slider(tr("options.density"), density, tr("options.density.tip"), true, SettingsPanel::percentText);
        wood.slider(tr("options.wind"), wind, tr("options.wind.tip"), true, SettingsPanel::percentText);
        fillCrowns.setToolTipText(tr("options.fillCrowns.tip"));
        fillCrowns.addActionListener(e -> changed(onLayout));
        wood.row(null, fillCrowns, null);
        uniformLight.setToolTipText(tr("options.uniformLight.tip"));
        uniformLight.addActionListener(e -> {
            lightFrom.setEnabled(uniformLight.isSelected());
            changed(onLayout);
        });
        wood.row(null, uniformLight, null);
        wood.slider(tr("options.lightFrom"), lightFrom, tr("options.lightFrom.tip"), true,
                new LightIcon(lightFrom::getValue, lightFrom::isEnabled));
        wood.slider(tr("options.shoots"), shoots, tr("options.shoots.tip"), true, SettingsPanel::percentText);
        wood.slider(tr("options.shootLength"), shootLength, tr("options.shootLength.tip"), true,
                SettingsPanel::percentText);
        wood.heading(tr("settings.roots"));
        wood.slider(tr("options.rootWidth"), rootWidth, tr("options.rootWidth.tip"), true,
                SettingsPanel::percentText);
        wood.slider(tr("options.rootLength"), rootLength, tr("options.rootLength.tip"), true,
                SettingsPanel::percentText);

        surface = new Section(tr("options.group.surface"), false);
        surface.slider(tr("options.shading"), shading, tr("options.shading.tip"), false, SettingsPanel::percentText);
        surface.slider(tr("options.bark"), bark, tr("options.bark.tip"), false, SettingsPanel::percentText);

        JButton reset = new JButton(tr("settings.reset"));
        reset.setToolTipText(tr("settings.reset.tip"));
        reset.addActionListener(e -> onReset.run());
        JPanel resetRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        resetRow.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        resetRow.add(reset);

        JPanel sections = new JPanel();
        sections.setLayout(new BoxLayout(sections, BoxLayout.Y_AXIS));
        for (Section s : new Section[] {content, arrangement, lines, wood, surface}) {
            s.setAlignmentX(Component.LEFT_ALIGNMENT);
            sections.add(s);
        }
        resetRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        sections.add(resetRow);
        JPanel top = new JPanel(new BorderLayout());
        top.add(sections, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(top, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);
        Color line = UIManager.getColor("Separator.foreground");
        setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, line != null ? line : Color.GRAY));
        // room for the vertical scroll bar, so that the panel does not get wider when the sections unfold
        Dimension size = top.getPreferredSize();
        int bar = UIManager.getInt("ScrollBar.width");
        setPreferredSize(new Dimension(size.width + (bar > 0 ? bar : 17) + 2, size.height));
    }

    // ------------------------------------------------------------------ values

    /** Sets all controls from {@code o} without reporting changes. */
    void apply(LaunchOptions o) {
        loading = true;
        try {
            boxes.putValue(Action.SELECTED_KEY, o.boxes());
            portraits.putValue(Action.SELECTED_KEY, o.portraits());
            marriages.putValue(Action.SELECTED_KEY, o.marriages());
            updateSeals();
            seal.get(o.seal()).setSelected(true);
            emphasis.get(o.emphasis()).setSelected(true);
            givenSize.setValue(o.givenFont().size());
            givenStyle.setSelectedItem(o.givenFont().style());
            surnameSize.setValue(o.surnameFont().size());
            surnameStyle.setSelectedItem(o.surnameFont().style());
            datesSize.setValue(o.datesFont().size());
            datesStyle.setSelectedItem(o.datesFont().style());
            spacing.setValue(percent(o.spacing()));
            compactFrom.setValue(o.compactFrom());
            coupleGap.setValue((int) Math.round(o.coupleGap()));
            portraitInset.setValue((int) Math.round(o.portraitInset()));
            cornerRadius.setValue((int) Math.round(o.cornerRadius()));
            lineWidth.setValue((int) Math.round(o.lineWidth() * 10));
            marriageLine.setValue((int) Math.round(o.marriageLine() * 10));
            fill.setSelected(o.fillBranches());
            thickness.setValue(percent(o.thickness()));
            sway.setValue(percent(o.sway()));
            irregularity.setValue(percent(o.irregularity()));
            collar.setValue(percent(o.collar()));
            foliage.setValue(percent(o.foliage()));
            crownWidth.setValue(percent(o.crownWidth()));
            density.setValue(percent(o.density()));
            wind.setValue(percent(o.wind()));
            fillCrowns.setSelected(o.fillCrowns());
            uniformLight.setSelected(o.uniformLight());
            lightFrom.setValue(percent(o.lightFrom()));
            lightFrom.setEnabled(o.uniformLight());
            shoots.setValue(percent(o.shoots()));
            shootLength.setValue(percent(o.shootLength()));
            rootWidth.setValue(percent(o.rootWidth()));
            rootLength.setValue(percent(o.rootLength()));
            shading.setValue(percent(o.shading()));
            bark.setValue(percent(o.bark()));
        } finally {
            loading = false;
        }
    }

    /** The choice how seals show the date is only shown while there are seals. */
    private void updateSeals() {
        sealRow.setVisible(isOn(marriages));
        revalidate();
    }

    /** Shows the controls that apply to {@code style} and hides the others. */
    void setLineStyle(LineStyle style) {
        boolean wood = style.filled();
        simpleOnly.forEach(r -> r.setVisible(!wood));
        trunkOnly.forEach(r -> r.setVisible(wood));
        this.wood.setVisible(wood);
        surface.setVisible(wood);
        revalidate();
        repaint();
    }

    boolean boxes() {
        return isOn(boxes);
    }

    boolean portraits() {
        return isOn(portraits);
    }

    boolean marriages() {
        return isOn(marriages);
    }

    SealStyle seal() {
        return selected(seal, SealStyle.TWO_LINES);
    }

    NameEmphasis emphasis() {
        return selected(emphasis, NameEmphasis.SURNAME);
    }

    /** Size and style of the given names in the boxes. */
    TextFont givenFont() {
        return font(givenSize, givenStyle);
    }

    /** Size and style of the surname in the boxes. */
    TextFont surnameFont() {
        return font(surnameSize, surnameStyle);
    }

    /** Size and style of the dates of birth and death in the boxes. */
    TextFont datesFont() {
        return font(datesSize, datesStyle);
    }

    private static TextFont font(SpinnerNumberModel size, JComboBox<FontStyle> style) {
        return new TextFont(size.getNumber().doubleValue(), (FontStyle) style.getSelectedItem());
    }

    double spacing() {
        return spacing.getValue() / 100.0;
    }

    int compactFrom() {
        return compactFrom.getNumber().intValue();
    }

    double coupleGap() {
        return coupleGap.getNumber().doubleValue();
    }

    /** Distance of the portrait from the left edge of a wide box, in pixels. */
    double portraitInset() {
        return portraitInset.getNumber().doubleValue();
    }

    /** Radius of the rounded corners of the person boxes, in pixels. */
    double cornerRadius() {
        return cornerRadius.getNumber().doubleValue();
    }

    /** Width of the straight, bent and curved lines in pixels. */
    double lineWidth() {
        return lineWidth.getValue() / 10.0;
    }

    /** Width of the lines between partners standing apart, in pixels. */
    double marriageLine() {
        return marriageLine.getValue() / 10.0;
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
                rootWidth.getValue() / 100.0, rootLength.getValue() / 100.0, density.getValue() / 100.0,
                fillCrowns.isSelected(), uniformLight.isSelected(), lightFrom.getValue() / 100.0,
                crownWidth.getValue() / 100.0, wind.getValue() / 100.0);
    }

    double shading() {
        return shading.getValue() / 100.0;
    }

    double bark() {
        return bark.getValue() / 100.0;
    }

    // ------------------------------------------------------------------ building

    private void changed(Runnable listener) {
        if (!loading) {
            listener.run();
        }
    }

    static boolean isOn(Action a) {
        return Boolean.TRUE.equals(a.getValue(Action.SELECTED_KEY));
    }

    private static <E extends Enum<E>> E selected(Map<E, JRadioButton> buttons, E fallback) {
        return buttons.entrySet().stream().filter(e -> e.getValue().isSelected()).map(Map.Entry::getKey)
                .findFirst().orElse(fallback);
    }

    /** A switch shared by the check box here and the one in the View menu. */
    private Action toggle(String name, String tooltip, Runnable listener) {
        Action a = new AbstractAction(name) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                changed(listener);
            }
        };
        a.putValue(Action.SELECTED_KEY, Boolean.TRUE);
        a.putValue(Action.SHORT_DESCRIPTION, tooltip);
        return a;
    }

    /** Radio buttons in a row, one per value. */
    private <E extends Enum<E>> JComponent radios(E[] values, Map<E, JRadioButton> buttons, String tooltip,
                                                  Runnable listener, int indent) {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.setBorder(BorderFactory.createEmptyBorder(0, indent, 0, 0));
        ButtonGroup group = new ButtonGroup();
        for (E v : values) {
            JRadioButton b = new JRadioButton(v.toString());
            b.setToolTipText(tooltip);
            b.addActionListener(e -> changed(listener));
            group.add(b);
            buttons.put(v, b);
            panel.add(b);
            panel.add(Box.createHorizontalStrut(6));
        }
        return panel;
    }

    /** A model for a font size in points, in half points, set to {@code usual}. */
    private static SpinnerNumberModel fontSize(TextFont usual) {
        return new SpinnerNumberModel(usual.size(), TextFont.MIN_SIZE, TextFont.MAX_SIZE, 0.5);
    }

    /** A font's size (points) and style side by side; changes only repaint. */
    private JComponent fontControls(SpinnerNumberModel size, JComboBox<FontStyle> style) {
        JSpinner spinner = new JSpinner(size);
        spinner.setEditor(new JSpinner.NumberEditor(spinner, "0.#"));
        spinner.setToolTipText(tr("options.font.tip"));
        Dimension d = spinner.getPreferredSize();
        spinner.setPreferredSize(new Dimension(56, d.height));
        size.addChangeListener(e -> changed(onPaint));
        style.setToolTipText(tr("options.font.tip"));
        style.addActionListener(e -> changed(onPaint));
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.add(spinner);
        panel.add(Box.createHorizontalStrut(6));
        panel.add(style);
        return panel;
    }

    private JSpinner spinner(SpinnerNumberModel model) {
        return spinner(model, onLayout);
    }

    private JSpinner spinner(SpinnerNumberModel model, Runnable listener) {
        JSpinner spinner = new JSpinner(model);
        model.addChangeListener(e -> changed(listener));
        Dimension d = spinner.getPreferredSize();
        spinner.setPreferredSize(new Dimension(64, d.height));
        return spinner;
    }

    private static JSlider slider(int min, int max) {
        JSlider s = new JSlider(min, max, Math.max(min, Math.min(max, 100)));
        s.setPreferredSize(new Dimension(150, s.getPreferredSize().height));
        return s;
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
        JLabel label = new JLabel(text);
        label.setPreferredSize(new Dimension(captionWidth, label.getPreferredSize().height));
        return label;
    }

    /** A slider value in tenths of a pixel as text, e.g. {@code 1.5 px} (German: {@code 1,5 px}). */
    private static String pixels(int tenths) {
        return tr("unit.px", String.format(I18n.locale(), "%.1f", tenths / 10.0));
    }

    private static String percentText(int value) {
        return tr("unit.percent", value);
    }

    private static int percent(double value) {
        return (int) Math.round(value * 100);
    }

    /** The components of one line of a section, hidden and shown together. */
    private record Row(List<Component> parts) {
        void setVisible(boolean visible) {
            parts.forEach(c -> c.setVisible(visible));
        }
    }

    /** A titled part of the panel that can be folded by clicking its title. */
    private final class Section extends JPanel {
        private static final long serialVersionUID = 1L;

        private final JPanel body = new JPanel(new GridBagLayout());
        private int rows;

        Section(String title, boolean open) {
            super(new BorderLayout());
            JButton header = new JButton();
            header.setHorizontalAlignment(JButton.LEFT);
            header.setBorderPainted(false);
            header.setContentAreaFilled(false);
            header.setFocusPainted(false);
            header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            header.setFont(header.getFont().deriveFont(Font.BOLD));
            header.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 8));
            Runnable update = () -> header.setText((body.isVisible() ? "▾  " : "▸  ") + title);
            body.setVisible(open);
            update.run();
            header.addActionListener(e -> {
                body.setVisible(!body.isVisible());
                update.run();
                revalidate();
                repaint();
            });
            body.setBorder(BorderFactory.createEmptyBorder(0, 22, 4, 10));
            add(header, BorderLayout.NORTH);
            add(body, BorderLayout.CENTER);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }

        /** A small caption above a group of rows. */
        void heading(String text) {
            JLabel label = new JLabel(text);
            label.setFont(label.getFont().deriveFont(Font.ITALIC));
            label.setEnabled(false);
            GridBagConstraints c = constraints(0);
            c.gridwidth = 3;
            c.insets = new Insets(rows == 0 ? 0 : 6, 0, 0, 0);
            body.add(label, c);
            rows++;
        }

        /** A control over the whole width, e.g. a check box. */
        Row full(JComponent control) {
            return row(null, control, null);
        }

        /** A caption (or nothing) and a control. */
        Row row(JLabel label, JComponent control, String tooltip) {
            List<Component> parts = new ArrayList<>();
            if (tooltip != null) {
                control.setToolTipText(tooltip);
            }
            if (label != null) {
                label.setToolTipText(tooltip);
                body.add(label, constraints(0));
                parts.add(label);
            }
            GridBagConstraints c = constraints(label == null ? 0 : 1);
            c.gridwidth = label == null ? 3 : 2;
            body.add(control, c);
            parts.add(control);
            rows++;
            return new Row(parts);
        }

        /** A caption, a slider and its value. */
        Row slider(String caption, JSlider slider, String tooltip, boolean layout, IntFunction<String> format) {
            return slider(caption, slider, tooltip, layout, format, null);
        }

        /** A caption, a slider and a small picture of its value instead of a text. */
        Row slider(String caption, JSlider slider, String tooltip, boolean layout, Icon icon) {
            return slider(caption, slider, tooltip, layout, null, icon);
        }

        /** {@code format} or {@code icon} (the other one {@code null}) shows the value. */
        private Row slider(String caption, JSlider slider, String tooltip, boolean layout,
                           IntFunction<String> format, Icon icon) {
            JLabel label = caption(caption);
            label.setToolTipText(tooltip);
            slider.setToolTipText(tooltip);
            JLabel value = new JLabel();
            Runnable update = () -> value.setText(format == null ? null : format.apply(slider.getValue()));
            update.run();
            int width = value.getFontMetrics(value.getFont()).stringWidth(pixels(80)) + 6;
            if (icon != null) {
                value.setIcon(icon);
                value.setToolTipText(tooltip);
                width = Math.max(width, icon.getIconWidth());
                slider.addPropertyChangeListener("enabled", e -> value.repaint());
            }
            value.setPreferredSize(new Dimension(width, Math.max(value.getPreferredSize().height,
                    icon == null ? 0 : icon.getIconHeight())));
            slider.addChangeListener(e -> {
                value.repaint();
                update.run();
                if (!layout) {
                    changed(onPaint);
                } else if (!slider.getValueIsAdjusting()) {
                    changed(onLayout);
                }
            });
            body.add(label, constraints(0));
            GridBagConstraints c = constraints(1);
            c.fill = GridBagConstraints.HORIZONTAL;
            c.weightx = 1;
            body.add(slider, c);
            body.add(value, constraints(2));
            rows++;
            return new Row(List.of(label, slider, value));
        }

        private GridBagConstraints constraints(int x) {
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = x;
            c.gridy = rows;
            c.anchor = GridBagConstraints.WEST;
            c.insets = new Insets(1, 0, 1, x == 2 ? 0 : 6);
            return c;
        }
    }
}
