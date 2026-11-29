package com.bw.jAncestryChart.ui;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.layout.BoxSpacing;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Optional;

/**
 * Asks for the distances inside one person's box ({@link BoxSpacing}): of the portrait from the left edge, between
 * the portrait and the text, of the text from the right edge. A button goes back to the usual distances, which a box
 * without distances of its own takes.
 */
final class BoxSpacingDialog {

    private BoxSpacingDialog() {
    }

    /**
     * The distances chosen, or nothing if the dialog was cancelled.
     *
     * @param name     whose box it is
     * @param current  the distances the box has now
     * @param usual    the usual distances (those of a box without distances of its own)
     * @param portrait whether the box shows a portrait (without one, there is no gap beside it)
     */
    static Optional<BoxSpacing> show(Component parent, String name, BoxSpacing current, BoxSpacing usual,
                                     boolean portrait) {
        SpinnerNumberModel left = model(current.left());
        SpinnerNumberModel gap = model(current.gap());
        SpinnerNumberModel right = model(current.right());
        JPanel panel = panel(left, gap, right, usual, portrait);
        int answer = JOptionPane.showConfirmDialog(parent, panel, tr("spacing.title", name),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        return answer == JOptionPane.OK_OPTION ? Optional.of(chosen(left, gap, right)) : Optional.empty();
    }

    static SpinnerNumberModel model(double value) {
        return new SpinnerNumberModel(Math.round(value), (long) BoxSpacing.MIN, (long) BoxSpacing.MAX, 1L);
    }

    static BoxSpacing chosen(SpinnerNumberModel left, SpinnerNumberModel gap, SpinnerNumberModel right) {
        return new BoxSpacing(left.getNumber().doubleValue(), gap.getNumber().doubleValue(),
                right.getNumber().doubleValue());
    }

    /** The three distances and the button back to the usual ones. */
    static JPanel panel(SpinnerNumberModel left, SpinnerNumberModel gap, SpinnerNumberModel right, BoxSpacing usual,
                        boolean portrait) {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(3, 4, 3, 4);
        c.gridy = 0;
        c.gridwidth = 2;
        panel.add(new JLabel(tr("spacing.hint")), c);
        c.gridwidth = 1;
        row(panel, c, 1, tr(portrait ? "spacing.left" : "spacing.leftText"), left, "left", true);
        row(panel, c, 2, tr("spacing.gap"), gap, "gap", portrait);
        row(panel, c, 3, tr("spacing.right"), right, "right", true);
        JButton reset = new JButton(tr("spacing.usual"));
        reset.setName("usual");
        reset.setToolTipText(tr("spacing.usual.tip"));
        reset.addActionListener(e -> {
            left.setValue(Math.round(usual.left()));
            gap.setValue(Math.round(usual.gap()));
            right.setValue(Math.round(usual.right()));
        });
        c.gridy = 4;
        c.gridx = 0;
        c.gridwidth = 2;
        panel.add(reset, c);
        return panel;
    }

    private static void row(JPanel panel, GridBagConstraints c, int y, String label, SpinnerNumberModel model,
                            String name, boolean enabled) {
        c.gridy = y;
        c.gridx = 0;
        JLabel caption = new JLabel(label);
        caption.setEnabled(enabled);
        panel.add(caption, c);
        c.gridx = 1;
        JSpinner spinner = new JSpinner(model);
        spinner.setName(name);
        spinner.setEnabled(enabled);
        panel.add(spinner, c);
        c.gridx = 0;
    }
}
