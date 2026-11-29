package com.bw.jAncestryChart.ui;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.render.TreeRenderer;

import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/** What the window shows before a file is open: a button to open one, the hint to drop one, the recent files. */
final class StartPanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final Color TEXT = new Color(0x5A4E40);
    private static final Color HINT = new Color(0x75695A);
    private static final Color LINK = new Color(0x6B4F2A);

    private final transient TreeRenderer renderer;
    private final transient Action openAction;
    private final transient Consumer<Path> openRecent;
    private final JPanel content = new JPanel();
    private JButton open;

    StartPanel(TreeRenderer renderer, Action openAction, Consumer<Path> openRecent) {
        super(new GridBagLayout());
        this.renderer = renderer;
        this.openAction = openAction;
        this.openRecent = openRecent;
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        add(content);
        update();
    }

    /** Fills the panel again, e.g. after the recent files changed. */
    void update() {
        content.removeAll();
        JLabel title = label(tr("app.title"), new Font(Font.SERIF, Font.ITALIC, 34), TEXT);
        content.add(title);
        content.add(Box.createVerticalStrut(18));
        open = new JButton(openAction);
        open.setIcon(null);
        open.setAlignmentX(Component.CENTER_ALIGNMENT);
        open.setFont(open.getFont().deriveFont(open.getFont().getSize2D() + 2f));
        content.add(open);
        content.add(Box.createVerticalStrut(10));
        content.add(label(tr("start.drop"), new Font(Font.SERIF, Font.ITALIC, 16), HINT));
        List<Path> recent = SavedSettings.recentFiles();
        if (!recent.isEmpty()) {
            content.add(Box.createVerticalStrut(28));
            JLabel heading = label(tr("start.recent"), new Font(Font.SERIF, Font.BOLD, 16), TEXT);
            content.add(heading);
            content.add(Box.createVerticalStrut(6));
            for (Path file : recent) {
                content.add(link(file));
            }
        }
        revalidate();
        repaint();
    }

    /** Puts the keyboard focus on the button that opens a file. */
    void focusOpen() {
        open.requestFocusInWindow();
    }

    private static JLabel label(String text, Font font, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(font);
        label.setForeground(color);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);
        return label;
    }

    /** A recent file as a link: its name, with the folder in the tooltip. */
    private JComponent link(Path file) {
        JButton b = new JButton(file.getFileName().toString());
        b.setToolTipText(file.toString());
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setFocusPainted(false);
        b.setForeground(LINK);
        b.setFont(new Font(Font.SERIF, Font.PLAIN, 16));
        b.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setAlignmentX(Component.CENTER_ALIGNMENT);
        b.addActionListener(e -> openRecent.accept(file));
        return b;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            TreeRenderer.applyQualityHints(g2);
            renderer.paintBackground(g2, getWidth(), getHeight());
        } finally {
            g2.dispose();
        }
    }
}
