package com.bw.jAncestryChart.ui;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jtools.svg.SVGConverter;
import com.bw.jtools.ui.ShapeIcon;
import com.bw.jtools.ui.ShapeMultiResolutionImage;

import com.bw.jAncestryChart.LaunchOptions;
import com.bw.jAncestryChart.Log;
import com.bw.jAncestryChart.gedcom.GedcomReader;
import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.TreeBuilder;
import com.bw.jAncestryChart.layout.TreeLayout;
import com.bw.jAncestryChart.layout.Growth;
import com.bw.jAncestryChart.layout.TreeMode;
import com.bw.jAncestryChart.model.FamilyTree;
import com.bw.jAncestryChart.model.GedcomModelBuilder;
import com.bw.jAncestryChart.model.Person;
import com.bw.jAncestryChart.render.PortraitCache;
import com.bw.jAncestryChart.render.TreeExporter;
import com.bw.jAncestryChart.layout.SealStyle;
import com.bw.jAncestryChart.render.NameEmphasis;
import com.bw.jAncestryChart.render.TreeRenderer;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Taskbar;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** The application window: toolbars, chart canvas and status line. */
public final class MainWindow extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final double EXPORT_SCALE = 2.0;

    private final transient PortraitCache portraits = new PortraitCache();
    private final TreeCanvas canvas = new TreeCanvas(new TreeRenderer(portraits));
    private final JButton rootButton = new JButton(tr("main.choosePerson"));
    private final JComboBox<TreeMode> modeBox = new JComboBox<>(TreeMode.values());
    private final SpinnerNumberModel generationsModel = new SpinnerNumberModel(8, 1, 100, 1);
    private final SpinnerNumberModel compactModel = new SpinnerNumberModel(4, 1, 100, 1);
    private final SpinnerNumberModel coupleGapModel = new SpinnerNumberModel(12, 0, 100, 2);
    private final JSlider spacingSlider = new JSlider(percent(GenerationLayout.Settings.MIN_SPACING),
            percent(GenerationLayout.Settings.MAX_SPACING), 100);
    private final JCheckBox boxesBox = new JCheckBox(tr("main.boxes"), true);
    private final JCheckBox portraitsBox = new JCheckBox(tr("main.portraits"), true);
    private final JCheckBox marriagesBox = new JCheckBox(tr("main.marriages"), true);
    private final JComboBox<SealStyle> sealBox = new JComboBox<>(SealStyle.values());
    private final JComboBox<NameEmphasis> emphasisBox = new JComboBox<>(NameEmphasis.values());
    private final JLabel status = new JLabel(" ");
    private final TreeOptionsDialog treeOptions;
    private final transient Action exportAction;
    private final transient Action findAction;

    private transient FamilyTree tree;
    /** The last choice in the export dialog: a PNG without background (remembered while the window is open). */
    private boolean exportTransparent;
    private transient Person root;
    private transient Path currentFile;

    /** What a chart is about: whose relatives, and which ones. */
    private record Chart(Person root, TreeMode mode) {
    }

    private final transient ChartHistory<Chart> history = new ChartHistory<>();
    private final transient Action backAction;
    private final transient Action forwardAction;
    /** The mode of the chart shown (while the mode box changes, it already shows the new one). */
    private transient TreeMode shownMode;
    /** Going back or forward sets the mode box; that must not count as a step of its own. */
    private boolean restoring;

    private static final Map<String, Icon> icons = new HashMap<>();

    /**
     * Gets a svg icon by name. The svg file must exist in root folder of resources.
     *
     * @param name The name (filename without extension)
     * @return the icon, null if not found.
     */
    public static Icon getIcon(String name) {
        synchronized (icons) {
            Icon i = icons.get(name);
            if (i == null) {
                try (InputStream is = MainWindow.class.getResourceAsStream("/" + name + ".svg")) {
                    ShapeIcon si = new ShapeIcon(SVGConverter.convert(is));
                    icons.put(name, si);
                    i = si;
                } catch (Exception e) {
                    Log.error("Error in getting icon '%s': %s", name, e.getMessage());
                }
            }
            return i;
        }
    }


    /** Sets the SVG application icon for the frame and, where supported, the task bar / dock. */
    private void setAppIcon() {
        try (InputStream is = MainWindow.class.getResourceAsStream("/appicon.svg")) {
            ShapeMultiResolutionImage image = new ShapeMultiResolutionImage(SVGConverter.convert(is));
            setIconImage(image);
            if (Taskbar.isTaskbarSupported()) {
                Taskbar taskbar = Taskbar.getTaskbar();
                if (taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) {
                    taskbar.setIconImage(image.getResolutionVariant(256, 256));
                }
            }
        } catch (Exception e) {
            Log.error("Error in setting application icon: %s", e.getMessage());
        }
    }

    public MainWindow(LaunchOptions options) {
        super(tr("app.title"));
        Log.info("Starting main window...");
        setAppIcon();

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        treeOptions = new TreeOptionsDialog(this, options.lineStyle(), options.shape(), options.lineWidth(),
                options.marriageLine(),
                options.fillBranches(),
                options.thickness(),
                new Growth(options.sway(), options.irregularity(), options.collar(), options.foliage(),
                options.shoots(), options.shootLength(),
                options.rootWidth(), options.rootLength()),
                options.shading(), options.bark(), this::rebuild, () -> canvas.setRenderOptions(renderOptions()));
        modeBox.setSelectedItem(options.mode());
        generationsModel.setValue(options.generations());
        compactModel.setValue(options.compactFrom());
        coupleGapModel.setValue((int) Math.round(options.coupleGap()));
        spacingSlider.setValue(percent(options.spacing()));
        portraitsBox.setSelected(options.portraits());
        marriagesBox.setSelected(options.marriages());
        marriagesBox.setToolTipText(tr("main.marriages.tip"));
        boxesBox.setSelected(options.boxes());
        boxesBox.setToolTipText(tr("main.boxes.tip"));
        emphasisBox.setSelectedItem(options.emphasis());
        sealBox.setSelectedItem(options.seal());
        sealBox.setToolTipText(tr("main.seal.tip"));
        sealBox.setEnabled(options.marriages());

        Action openAction = action(tr("main.open"), KeyEvent.VK_O, e -> chooseFile());
        exportAction = action(tr("main.export"), KeyEvent.VK_E, e -> exportPng());
        findAction = action(tr("main.find"), KeyEvent.VK_F, e -> findPerson());
        backAction = action(tr("main.back"), 0, e -> goBack());
        backAction.putValue(Action.SMALL_ICON, getIcon("back"));
        backAction.putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, InputEvent.ALT_DOWN_MASK));
        forwardAction = action(tr("main.forward"), 0, e -> goForward());
        forwardAction.putValue(Action.SMALL_ICON, getIcon("forward"));
        forwardAction.putValue(Action.ACCELERATOR_KEY,
                KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, InputEvent.ALT_DOWN_MASK));
        updateNavigation();
        Action fitAction = action(tr("main.fit"), KeyEvent.VK_0, e -> canvas.fit());
        Action treeOptionsAction = action(tr("main.treeOptions"), KeyEvent.VK_T, e -> treeOptions.showBeside(this));
        treeOptionsAction.putValue(Action.SHORT_DESCRIPTION, tr("main.treeOptions.tip"));
        exportAction.setEnabled(false);
        findAction.setEnabled(false);

        setJMenuBar(menuBar(openAction, fitAction, treeOptionsAction));
        JPanel toolbars = new JPanel(new GridLayout(2, 1));
        toolbars.add(treeToolbar(openAction, fitAction));
        toolbars.add(appearanceToolbar(treeOptionsAction));
        add(toolbars, BorderLayout.NORTH);
        add(canvas, BorderLayout.CENTER);
        status.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        add(status, BorderLayout.SOUTH);

        rootButton.setToolTipText(tr("main.choosePerson.tip"));
        rootButton.addActionListener(e -> findPerson());
        modeBox.addActionListener(e -> {
            if (!restoring) {
                if (root != null && shownMode != null && shownMode != modeBox.getSelectedItem()) {
                    history.leave(new Chart(root, shownMode));
                }
                rebuild(true);
            }
        });
        generationsModel.addChangeListener(e -> rebuild());
        compactModel.addChangeListener(e -> rebuild());
        coupleGapModel.addChangeListener(e -> rebuild());
        spacingSlider.addChangeListener(e -> {
            if (!spacingSlider.getValueIsAdjusting()) {
                rebuild();
            }
        });
        portraitsBox.addActionListener(e -> rebuild());
        marriagesBox.addActionListener(e -> {
            sealBox.setEnabled(marriagesBox.isSelected());
            rebuild();
        });
        sealBox.addActionListener(e -> rebuild());
        boxesBox.addActionListener(e -> canvas.setRenderOptions(renderOptions()));
        emphasisBox.addActionListener(e -> canvas.setRenderOptions(renderOptions()));
        canvas.setPersonClickHandler(this::setRoot);
        canvas.setPersonMenu(person -> RelativesMenu.create(person, root, this::setRoot));
        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                // the side buttons of a mouse, as in a web browser
                if (e.getButton() == 4) {
                    goBack();
                } else if (e.getButton() == 5) {
                    goForward();
                }
            }
        });

        GedcomDropHandler drop = new GedcomDropHandler();
        setTransferHandler(drop);
        canvas.setTransferHandler(drop);

        setSize(1280, 860);
        setLocationRelativeTo(null);
        if (options.file() != null) {
            open(options.file(), options.root());
        } else {
            status.setText(tr("status.start"));
        }

        Log.info("Main window is up.");

    }

    // ------------------------------------------------------------------ building the UI

    private JMenuBar menuBar(Action openAction, Action fitAction, Action treeOptionsAction) {
        JMenu file = new JMenu(tr("menu.file"));
        file.setMnemonic(mnemonic(tr("menu.file.mnemonic")));
        file.add(openAction);
        file.add(exportAction);
        file.addSeparator();
        file.add(action(tr("menu.exit"), 0, e -> dispose()));
        JMenu view = new JMenu(tr("menu.view"));
        view.setMnemonic(mnemonic(tr("menu.view.mnemonic")));
        view.add(backAction);
        view.add(forwardAction);
        view.addSeparator();
        view.add(findAction);
        view.add(fitAction);
        view.addSeparator();
        view.add(treeOptionsAction);
        JMenuBar bar = new JMenuBar();
        bar.add(file);
        bar.add(view);
        return bar;
    }

    private JToolBar treeToolbar(Action openAction, Action fitAction) {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        bar.setBorder(BorderFactory.createEmptyBorder(3, 6, 1, 6));
        bar.add(openAction);
        bar.addSeparator();
        bar.add(backAction).setHideActionText(true);         // the icon alone; the tooltip tells where to
        bar.add(forwardAction).setHideActionText(true);
        bar.addSeparator();
        bar.add(new JLabel(tr("main.chartOf") + " "));
        bar.add(rootButton);
        bar.addSeparator();
        bar.add(new JLabel(tr("main.show") + " "));
        modeBox.setMaximumSize(modeBox.getPreferredSize());
        bar.add(modeBox);
        bar.addSeparator();
        bar.add(new JLabel(tr("main.generations") + " "));
        JSpinner spinner = new JSpinner(generationsModel);
        spinner.setMaximumSize(new Dimension(64, 30));
        bar.add(spinner);
        bar.add(Box.createHorizontalGlue());
        bar.add(fitAction);
        bar.add(exportAction);
        return bar;
    }

    private JToolBar appearanceToolbar(Action treeOptionsAction) {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        bar.setBorder(BorderFactory.createEmptyBorder(1, 6, 3, 6));
        addSlider(bar, tr("main.spacing"), spacingSlider, tr("main.spacing.tip"));
        bar.addSeparator();
        JLabel compactLabel = new JLabel(tr("main.compactFrom") + " ");
        JSpinner compactSpinner = new JSpinner(compactModel);
        compactSpinner.setMaximumSize(new Dimension(64, 30));
        String compactTip = tr("main.compactFrom.tip");
        compactLabel.setToolTipText(compactTip);
        compactSpinner.setToolTipText(compactTip);
        bar.add(compactLabel);
        bar.add(compactSpinner);
        bar.addSeparator();
        JLabel coupleGapLabel = new JLabel(tr("main.coupleGap") + " ");
        JSpinner coupleGapSpinner = new JSpinner(coupleGapModel);
        coupleGapSpinner.setMaximumSize(new Dimension(64, 30));
        String coupleGapTip = tr("main.coupleGap.tip");
        coupleGapLabel.setToolTipText(coupleGapTip);
        coupleGapSpinner.setToolTipText(coupleGapTip);
        bar.add(coupleGapLabel);
        bar.add(coupleGapSpinner);
        bar.addSeparator();
        bar.add(boxesBox);
        bar.add(portraitsBox);
        bar.add(marriagesBox);
        sealBox.setMaximumSize(sealBox.getPreferredSize());
        bar.add(sealBox);
        bar.addSeparator();
        JLabel emphasisLabel = new JLabel(tr("main.emphasis") + " ");
        String emphasisTip = tr("main.emphasis.tip");
        emphasisLabel.setToolTipText(emphasisTip);
        emphasisBox.setToolTipText(emphasisTip);
        emphasisBox.setMaximumSize(emphasisBox.getPreferredSize());
        bar.add(emphasisLabel);
        bar.add(emphasisBox);
        bar.addSeparator();
        bar.add(treeOptionsAction);
        bar.add(Box.createHorizontalGlue());
        return bar;
    }

    /** A slider with a caption that shows its current value in percent. */
    private static void addSlider(JToolBar bar, String caption, JSlider slider, String tooltip) {
        JLabel label = new JLabel();
        Runnable update = () -> label.setText(caption + " " + tr("unit.percent", slider.getValue()) + " ");
        update.run();
        label.setPreferredSize(new Dimension(label.getFontMetrics(label.getFont())
                .stringWidth(caption + " " + tr("unit.percent", 500) + " ") + 4, label.getPreferredSize().height));
        label.setMaximumSize(label.getPreferredSize());
        slider.addChangeListener(e -> update.run());
        slider.setToolTipText(tooltip);
        label.setToolTipText(tooltip);
        slider.setMaximumSize(new Dimension(130, 30));
        slider.setPreferredSize(new Dimension(130, 30));
        bar.add(label);
        bar.add(slider);
    }

    private static int percent(double factor) {
        return (int) Math.round(factor * 100);
    }

    /** The key of a menu's mnemonic letter, e.g. {@code F} for <i>File</i> or {@code D} for <i>Datei</i>. */
    private static int mnemonic(String letter) {
        return letter.isEmpty() ? 0 : KeyEvent.getExtendedKeyCodeForChar(letter.charAt(0));
    }

    private static Action action(String name, int key, Consumer<ActionEvent> handler) {
        Action a = new AbstractAction(name) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                handler.accept(e);
            }
        };
        if (key != 0) {
            a.putValue(Action.ACCELERATOR_KEY,
                    KeyStroke.getKeyStroke(key, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
        }
        return a;
    }

    // ------------------------------------------------------------------ behaviour

    private void chooseFile() {
        JFileChooser chooser = new JFileChooser(currentFile == null ? null : currentFile.toAbsolutePath().getParent().toFile());
        chooser.setDialogTitle(tr("open.title"));
        chooser.setFileFilter(new FileNameExtensionFilter(tr("open.filter"), "ged"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            open(chooser.getSelectedFile().toPath(), null);
        }
    }

    /** Reads a file in the background, then shows the tree of {@code rootQuery} (or a sensible default). */
    public void open(Path file, String rootQuery) {
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        status.setText(tr("status.reading", file.getFileName()));
        new SwingWorker<FamilyTree, Void>() {
            @Override
            protected FamilyTree doInBackground() throws Exception {
                FamilyTree loaded = new GedcomModelBuilder().build(new GedcomReader().read(file));
                portraits.clear();
                portraits.preload(loaded.persons());
                return loaded;
            }

            @Override
            protected void done() {
                setCursor(Cursor.getDefaultCursor());
                try {
                    FamilyTree loaded = get();
                    Person start = rootQuery == null ? null : loaded.findPerson(rootQuery).orElse(null);
                    if (start == null) {
                        start = loaded.suggestRoot();
                    }
                    if (start == null) {
                        showError(tr("error.noPeople"));
                        return;
                    }
                    tree = loaded;
                    root = start;
                    history.clear();
                    currentFile = file;
                    setTitle(tr("app.titleWithFile", file.getFileName()));
                    exportAction.setEnabled(true);
                    findAction.setEnabled(true);
                    rebuild(true);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    status.setText(tr("status.readFailed", file.getFileName()));
                    showError(tr("error.read", file.getFileName(), e.getCause().getMessage()));
                }
            }
        }.execute();
    }

    /** Shows the chart of {@code person}; the chart shown so far can be gone back to. */
    private void setRoot(Person person) {
        if (person != null && person != root) {
            if (root != null && shownMode != null) {
                history.leave(new Chart(root, shownMode));
            }
            root = person;
            rebuild(true);
        }
    }

    private void goBack() {
        if (root != null && shownMode != null) {
            history.back(new Chart(root, shownMode)).ifPresent(this::show);
        }
    }

    private void goForward() {
        if (root != null && shownMode != null) {
            history.forward(new Chart(root, shownMode)).ifPresent(this::show);
        }
    }

    /** Shows a chart from the history. */
    private void show(Chart chart) {
        root = chart.root();
        restoring = true;
        try {
            modeBox.setSelectedItem(chart.mode());
        } finally {
            restoring = false;
        }
        rebuild(true);
    }

    /** Enables Back and Forward, and tells in their tooltips which chart they lead to. */
    private void updateNavigation() {
        Chart previous = history.previous();
        Chart next = history.next();
        backAction.setEnabled(previous != null);
        forwardAction.setEnabled(next != null);
        backAction.putValue(Action.SHORT_DESCRIPTION,
                previous == null ? tr("main.back.tip") : tr("main.backTo.tip", describe(previous)));
        forwardAction.putValue(Action.SHORT_DESCRIPTION,
                next == null ? tr("main.forward.tip") : tr("main.forwardTo.tip", describe(next)));
    }

    private static String describe(Chart chart) {
        return tr("title." + chart.mode().name(), chart.root().fullName());
    }

    private void findPerson() {
        if (tree != null) {
            PersonSearchDialog.choose(this, tree, root).ifPresent(this::setRoot);
        }
    }

    /** Lays the chart out again after a setting changed; the user's zoom and position are kept. */
    private void rebuild() {
        rebuild(false);
    }

    /**
     * Lays the chart out again.
     *
     * @param newChart another file, root person or mode: the chart is fitted to the window; otherwise
     *                 only settings changed and a view the user has zoomed or moved is kept
     */
    private void rebuild(boolean newChart) {
        updateNavigation();
        if (tree == null || root == null) {
            return;
        }
        TreeMode mode = (TreeMode) modeBox.getSelectedItem();
        shownMode = mode;
        int generations = generationsModel.getNumber().intValue();
        GenerationLayout.Settings settings = new GenerationLayout.Settings(portraitsBox.isSelected(),
                marriagesBox.isSelected(), spacingSlider.getValue() / 100.0, compactModel.getNumber().intValue(),
                treeOptions.lineStyle(), coupleGapModel.getNumber().doubleValue(), treeOptions.thickness(),
                treeOptions.lineWidth(), treeOptions.growth(), treeOptions.shape(),
                (SealStyle) sealBox.getSelectedItem());
        BranchNode nodes = new TreeBuilder().build(root, mode, generations);
        TreeLayout layout = new GenerationLayout(settings).layout(nodes, mode);
        canvas.setRenderOptions(renderOptions());
        canvas.showLayout(layout, !newChart);
        rootButton.setText(root.fullName() + "  ▾");
        updateStatus(layout);
    }

    private void updateStatus(TreeLayout layout) {
        StringBuilder sb = new StringBuilder();
        sb.append(currentFile.getFileName());
        if (!tree.gedcomVersion().isEmpty()) {
            sb.append(" · GEDCOM ").append(tree.gedcomVersion());
        }
        sb.append(" · ").append(tr("status.counts", tree.persons().size(), tree.families().size()))
                .append(" · ").append(tr("status.showing", layout.personCount(), layout.maxGeneration() + 1));
        List<String> warnings = tree.warnings();
        if (!warnings.isEmpty()) {
            sb.append(" · ").append(tr("status.warnings", warnings.size()));
            StringBuilder tip = new StringBuilder("<html>");
            warnings.stream().limit(25).forEach(w -> tip.append(escape(w)).append("<br>"));
            if (warnings.size() > 25) {
                tip.append(escape(tr("status.moreWarnings", warnings.size() - 25)));
            }
            status.setToolTipText(tip.append("</html>").toString());
        } else {
            status.setToolTipText(null);
        }
        status.setText(sb.toString());
    }

    private void exportPng() {
        TreeLayout layout = canvas.treeLayout();
        if (layout == null) {
            return;
        }
        JFileChooser chooser = new JFileChooser(currentFile.toAbsolutePath().getParent().toFile());
        chooser.setDialogTitle(tr("export.title"));
        chooser.setFileFilter(new FileNameExtensionFilter(tr("export.filter"), "png"));
        chooser.setSelectedFile(new File(layout.title().replaceAll("[\\\\/:*?\"<>|]", "_") + ".png"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path target = chooser.getSelectedFile().toPath();
        if (!target.getFileName().toString().toLowerCase().endsWith(".png")) {
            target = target.resolveSibling(target.getFileName() + ".png");
        }
        if (Files.exists(target) && JOptionPane.showConfirmDialog(this, tr("export.replace", target.getFileName()),
                tr("export.replace.title"), JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        double scale = askExportScale(layout);
        if (scale <= 0) {
            return;
        }
        Path out = target;
        TreeRenderer.Options renderOptions = renderOptions().withTransparentBackground(exportTransparent);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        status.setText(tr("status.exporting", out.getFileName()));
        new SwingWorker<BufferedImage, Void>() {
            @Override
            protected BufferedImage doInBackground() throws IOException {
                return TreeExporter.writePng(layout, portraits, scale, renderOptions, out);
            }

            @Override
            protected void done() {
                setCursor(Cursor.getDefaultCursor());
                try {
                    BufferedImage image = get();
                    status.setText(tr("status.saved", out, image.getWidth(), image.getHeight()));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    status.setText(tr("status.exportFailed"));
                    showError(tr("error.export", e.getCause().getMessage()));
                }
            }
        }.execute();
    }

    /**
     * Asks for the width of the PNG (the height follows from the proportions), at most as wide as an image
     * the renderer can produce ({@link TreeRenderer#maxScale}), and whether its background is transparent
     * ({@link #exportTransparent}); 0 if cancelled.
     */
    private double askExportScale(TreeLayout layout) {
        double chartWidth = layout.bounds().getWidth();
        Dimension largest = TreeRenderer.imageSize(layout, TreeRenderer.maxScale(layout));
        int preferred = TreeRenderer.imageSize(layout, EXPORT_SCALE).width;
        SpinnerNumberModel widthModel = new SpinnerNumberModel(Math.min(largest.width, preferred), 1,
                largest.width, 100);
        JLabel heightLabel = new JLabel();
        Runnable update = () -> heightLabel.setText(tr("unit.px", TreeRenderer.imageSize(layout,
                widthModel.getNumber().doubleValue() / chartWidth).height));
        update.run();
        widthModel.addChangeListener(e -> update.run());
        JCheckBox transparent = new JCheckBox(tr("size.transparent"), exportTransparent);
        transparent.setToolTipText(tr("size.transparent.tip"));
        JPanel panel = new JPanel(new java.awt.GridLayout(4, 2, 8, 4));
        panel.add(new JLabel(tr("size.width")));
        panel.add(new JSpinner(widthModel));
        panel.add(new JLabel(tr("size.height")));
        panel.add(heightLabel);
        panel.add(new JLabel(tr("size.largest")));
        panel.add(new JLabel(tr("size.dimensions", largest.width, largest.height)));
        panel.add(transparent);
        if (JOptionPane.showConfirmDialog(this, panel, tr("size.title"), JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return 0;
        }
        exportTransparent = transparent.isSelected();
        return TreeExporter.scaleFor(layout, widthModel.getNumber().intValue(), 0, EXPORT_SCALE);
    }

    private TreeRenderer.Options renderOptions() {
        return new TreeRenderer.Options(portraitsBox.isSelected(), treeOptions.fill(), boxesBox.isSelected(),
                treeOptions.shading(), treeOptions.bark(), treeOptions.marriageLine(), false,
                (NameEmphasis) emphasisBox.getSelectedItem());
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, tr("app.title"), JOptionPane.ERROR_MESSAGE);
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Accepts a GEDCOM file dropped onto the window. */
    private final class GedcomDropHandler extends TransferHandler {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean canImport(TransferSupport support) {
            return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
        }

        @Override
        public boolean importData(TransferSupport support) {
            if (!canImport(support)) {
                return false;
            }
            try {
                List<?> files = (List<?>) support.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                if (files.isEmpty() || !(files.get(0) instanceof File f)) {
                    return false;
                }
                open(f.toPath(), null);
                return true;
            } catch (UnsupportedFlavorException | IOException e) {
                return false;
            }
        }
    }
}
