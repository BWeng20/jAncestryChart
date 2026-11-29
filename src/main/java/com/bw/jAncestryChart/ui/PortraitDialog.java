package com.bw.jAncestryChart.ui;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.render.PortraitLook;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JSlider;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Optional;

/**
 * Asks which part of a picture its portrait oval shows: the picture is moved and scaled under the oval
 * ({@link PortraitEditor}), with a slider for the size and a button back to the automatic part. Below, the picture
 * can be mirrored and shown in black and white or in sepia (with a slider for how strong).
 */
final class PortraitDialog {

    /** Steps of the size slider. */
    static final int STEPS = 1000;
    /** Steps of the sepia slider. */
    static final int SEPIA_STEPS = 100;

    /** What was chosen: the part (of the picture as the look shows it) and the look. */
    record Choice(Rectangle2D part, PortraitLook look) {
    }

    private PortraitDialog() {
    }

    /**
     * The part chosen (in fractions of the picture as the look shows it) and the look, or nothing if the dialog was
     * cancelled.
     *
     * @param name      whose picture it is
     * @param picture   the picture (not mirrored)
     * @param part      the part shown now (of the picture as {@code look} shows it)
     * @param automatic the part shown without a choice by hand (likewise)
     * @param look      how the picture is shown now
     */
    static Optional<Choice> show(Component parent, String name, BufferedImage picture, Rectangle2D part,
                                 Rectangle2D automatic, PortraitLook look) {
        PortraitEditor editor = new PortraitEditor(picture, part, automatic, look);
        int answer = JOptionPane.showConfirmDialog(parent, panel(editor), tr("portrait.title", name),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        return answer == JOptionPane.OK_OPTION ? Optional.of(new Choice(editor.part(), editor.look()))
                : Optional.empty();
    }

    /** The editor with a hint, the size slider, the button back to the automatic part and the look. */
    static JPanel panel(PortraitEditor editor) {
        JSlider size = new JSlider(0, STEPS, value(editor));
        size.setName("size");
        boolean[] syncing = {false};
        size.addChangeListener(e -> {
            if (!syncing[0]) {
                syncing[0] = true;
                editor.setScale(size.getValue() / (double) STEPS);
                syncing[0] = false;
            }
        });
        editor.addPropertyChangeListener("part", e -> {
            if (!syncing[0]) {
                syncing[0] = true;
                size.setValue(value(editor));
                syncing[0] = false;
            }
        });
        JButton automatic = new JButton(tr("portrait.automatic"));
        automatic.setName("automatic");
        automatic.setToolTipText(tr("portrait.automatic.tip"));
        automatic.addActionListener(e -> editor.reset());

        JPanel controls = new JPanel(new BorderLayout(8, 0));
        controls.add(new JLabel(tr("portrait.size")), BorderLayout.WEST);
        controls.add(size, BorderLayout.CENTER);
        controls.add(automatic, BorderLayout.EAST);
        JPanel south = new JPanel(new BorderLayout(0, 6));
        south.add(new JLabel(tr("portrait.hint")), BorderLayout.NORTH);
        south.add(controls, BorderLayout.CENTER);
        south.add(lookControls(editor), BorderLayout.SOUTH);
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.add(editor, BorderLayout.CENTER);
        panel.add(south, BorderLayout.SOUTH);
        return panel;
    }

    /** Mirroring, the colours and how strong the sepia is. */
    private static JPanel lookControls(PortraitEditor editor) {
        PortraitLook look = editor.look();
        JCheckBox mirrored = new JCheckBox(tr("portrait.mirrored"), look.mirrored());
        mirrored.setName("mirrored");
        mirrored.setToolTipText(tr("portrait.mirrored.tip"));
        JRadioButton color = tone("color", look, PortraitLook.Tone.COLOR);
        JRadioButton blackAndWhite = tone("blackAndWhite", look, PortraitLook.Tone.BLACK_AND_WHITE);
        JRadioButton sepia = tone("sepia", look, PortraitLook.Tone.SEPIA);
        ButtonGroup tones = new ButtonGroup();
        tones.add(color);
        tones.add(blackAndWhite);
        tones.add(sepia);
        JSlider strength = new JSlider(0, SEPIA_STEPS, (int) Math.round(look.sepia() * SEPIA_STEPS));
        strength.setName("sepiaStrength");
        strength.setToolTipText(tr("portrait.sepia.strength.tip"));
        strength.setEnabled(look.tone() == PortraitLook.Tone.SEPIA);

        Runnable apply = () -> {
            PortraitLook.Tone tone = sepia.isSelected() ? PortraitLook.Tone.SEPIA
                    : blackAndWhite.isSelected() ? PortraitLook.Tone.BLACK_AND_WHITE : PortraitLook.Tone.COLOR;
            strength.setEnabled(tone == PortraitLook.Tone.SEPIA);
            PortraitLook next = editor.look().withMirrored(mirrored.isSelected())
                    .withTone(tone, strength.getValue() / (double) SEPIA_STEPS);
            if (!next.equals(editor.look())) {
                editor.setLook(next);
            }
        };
        mirrored.addActionListener(e -> apply.run());
        color.addActionListener(e -> apply.run());
        blackAndWhite.addActionListener(e -> apply.run());
        sepia.addActionListener(e -> apply.run());
        strength.addChangeListener(e -> apply.run());

        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        panel.add(mirrored);
        panel.add(color);
        panel.add(blackAndWhite);
        panel.add(sepia);
        panel.add(new JLabel(tr("portrait.sepia.strength")));
        panel.add(strength);
        return panel;
    }

    private static JRadioButton tone(String name, PortraitLook look, PortraitLook.Tone tone) {
        JRadioButton button = new JRadioButton(tr("portrait.tone." + name), look.tone() == tone);
        button.setName(name);
        return button;
    }

    private static int value(PortraitEditor editor) {
        return (int) Math.round(editor.scale() * STEPS);
    }
}
