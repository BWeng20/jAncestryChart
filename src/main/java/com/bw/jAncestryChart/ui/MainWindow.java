package com.bw.jAncestryChart.ui;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jtools.svg.SVGConverter;
import com.bw.jtools.ui.ShapeIcon;
import com.bw.jtools.ui.ShapeMultiResolutionImage;

import com.bw.jAncestryChart.LaunchOptions;
import com.bw.jAncestryChart.Log;
import com.bw.jAncestryChart.layout.BoxSpacing;
import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.ChartShape;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.Growth;
import com.bw.jAncestryChart.layout.LabelGeometry;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.TreeBuilder;
import com.bw.jAncestryChart.layout.TreeLayout;
import com.bw.jAncestryChart.layout.TreeMode;
import com.bw.jAncestryChart.model.FamilyTree;
import com.bw.jAncestryChart.model.MediaReference;
import com.bw.jAncestryChart.model.Person;
import com.bw.jAncestryChart.model.Relatives;
import com.bw.jAncestryChart.project.Project;
import com.bw.jAncestryChart.project.ProjectFile;
import com.bw.jAncestryChart.project.Source;
import com.bw.jAncestryChart.render.PortraitCache;
import com.bw.jAncestryChart.render.TreeExporter;
import com.bw.jAncestryChart.render.TreeRenderer;

import javax.swing.*;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Taskbar;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The application window. One tool bar says <i>what</i> is shown (whose chart, which relatives, how many
 * generations, which line style) and holds zoom and export; the settings panel beside the chart says
 * <i>how</i> it looks. Before a file is open, a start page offers to open one.
 */
public final class MainWindow extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final double EXPORT_SCALE = 2.0;
    private static final String START_CARD = "start";
    private static final String CHART_CARD = "chart";

    private final transient PortraitCache portraits = new PortraitCache();
    private final transient TreeRenderer renderer = new TreeRenderer(portraits);
    private final TreeCanvas canvas = new TreeCanvas(renderer);
    private final SettingsPanel settings = new SettingsPanel(this::rebuild, this::repaintChart, this::resetSettings);
    /** The fonts and the emphasis the chart was laid out with ({@link #textLook()}). */
    private transient List<Object> textLook;
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private final StartPanel startPanel;

    private final JButton personButton = new JButton(tr("main.choosePerson"));
    private final SpinnerNumberModel generationsModel = new SpinnerNumberModel(8, 1, 100, 1);
    /** How many generations the other way hang below the person instead of the roots (0: none). */
    private final SpinnerNumberModel oppositeModel = new SpinnerNumberModel(0, 0, 100, 1);
    /** The line style chosen with the tool bar's buttons. */
    private transient LineStyle lineStyle = LineStyle.STRAIGHT;
    /** For the trunk style: in rows or as a fan; also chosen with the tool bar's buttons. */
    private transient ChartShape shape = ChartShape.STANDARD;
    private final JButton zoomButton = new JButton();
    private final JLabel status = new JLabel(" ");
    private final JButton warningsButton = new JButton();

    private final transient Map<TreeMode, Action> modeActions = new EnumMap<>(TreeMode.class);
    private final transient Map<LineChoice, Action> lineStyleActions = new EnumMap<>(LineChoice.class);
    private final transient Action openAction;
    private final transient Action exportAction;
    private final transient Action saveProjectAction;
    private final transient Action saveProjectAsAction;
    private final transient Action findAction;
    private final transient Action backAction;
    private final transient Action forwardAction;
    private final transient Action fitAction;
    private final transient Action zoomInAction;
    private final transient Action zoomOutAction;
    private final transient Action actualSizeAction;
    private final transient Action moreGenerationsAction;
    private final transient Action fewerGenerationsAction;
    private final transient Action panelAction;
    private final transient Action warningsAction;
    /** Actions that need a chart. */
    private final transient List<Action> chartActions;

    private transient FamilyTree tree;
    private transient Person root;
    private transient TreeMode mode;
    private transient Path currentFile;
    /** Where the people come from (the GEDCOM data and its pictures), kept for saving a project. */
    private transient Source source;
    /** The people removed from the charts, by id, in that order (kept in a project). */
    private final transient List<String> deleted = new ArrayList<>();
    /** The distances chosen by hand for single boxes, by the id of their person (kept in a project). */
    private final transient Map<String, BoxSpacing> spacings = new HashMap<>();
    /** The project the chart was read from or last saved to, or {@code null}. */
    private transient Path projectFile;
    /** The view of a project read: shown when its chart has been laid out. */
    private transient Project.View pendingView;
    /** The last choice in the export dialog: a PNG without background. */
    private boolean exportTransparent;
    /** The last choice in the export dialog: two files, the tree and the boxes. */
    private boolean exportLayers;
    /** While controls are set from the settings, their listeners keep quiet. */
    private boolean loading;
    /** A chart is being laid out in the background ({@link #startLayout}). */
    private boolean layingOut;
    /** Settings changed while a chart was being laid out: it is laid out again afterwards. */
    private boolean layoutAgain;
    /** The next layout shows another chart (file, person or mode): it is fitted to the window. */
    private boolean layoutNewChart;

    /**
     * The tool bar's line buttons: the four line styles, with the trunk once in rows and once as a fan
     * (the fan only exists for the trunk).
     */
    private enum LineChoice {
        STRAIGHT(LineStyle.STRAIGHT, ChartShape.STANDARD),
        BENT(LineStyle.BENT, ChartShape.STANDARD),
        CURVED(LineStyle.CURVED, ChartShape.STANDARD),
        TRUNK(LineStyle.TRUNK, ChartShape.STANDARD),
        TRUNK_FAN(LineStyle.TRUNK, ChartShape.FAN);

        final LineStyle style;
        final ChartShape shape;

        LineChoice(LineStyle style, ChartShape shape) {
            this.style = style;
            this.shape = shape;
        }

        /** Whether this button shows {@code s} drawn as {@code sh} (the shape only counts for the trunk). */
        boolean matches(LineStyle s, ChartShape sh) {
            return style == s && (!s.filled() || shape == sh);
        }
    }

    /** What a chart is about: whose relatives, and which ones. */
    private record Chart(Person root, TreeMode mode) {
    }

    private final transient ChartHistory<Chart> history = new ChartHistory<>();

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

        int menuKey = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        openAction = action(tr("main.open"), "open", key(KeyEvent.VK_O, menuKey), e -> chooseFile());
        exportAction = action(tr("main.export"), "export", key(KeyEvent.VK_E, menuKey), e -> exportPng());
        saveProjectAction = action(tr("main.saveProject"), null, key(KeyEvent.VK_S, menuKey),
                e -> saveProject(false));
        saveProjectAsAction = action(tr("main.saveProjectAs"), null,
                key(KeyEvent.VK_S, menuKey | InputEvent.SHIFT_DOWN_MASK), e -> saveProject(true));
        findAction = action(tr("main.find"), "search", key(KeyEvent.VK_F, menuKey), e -> findPerson());
        backAction = action(tr("main.back"), "back", key(KeyEvent.VK_LEFT, InputEvent.ALT_DOWN_MASK), e -> goBack());
        forwardAction = action(tr("main.forward"), "forward", key(KeyEvent.VK_RIGHT, InputEvent.ALT_DOWN_MASK),
                e -> goForward());
        fitAction = action(tr("main.fit"), "fit", key(KeyEvent.VK_0, menuKey), e -> canvas.fit());
        zoomInAction = action(tr("main.zoomIn"), "zoomin", key(KeyEvent.VK_PLUS, menuKey),
                e -> canvas.zoomCentered(1.25));
        zoomOutAction = action(tr("main.zoomOut"), "zoomout", key(KeyEvent.VK_MINUS, menuKey),
                e -> canvas.zoomCentered(0.8));
        actualSizeAction = action(tr("main.actualSize"), null, null, e -> canvas.zoomTo(1));
        moreGenerationsAction = action(tr("main.moreGenerations"), null, key(KeyEvent.VK_UP, menuKey),
                e -> stepGenerations(generationsModel.getNextValue()));
        fewerGenerationsAction = action(tr("main.fewerGenerations"), null, key(KeyEvent.VK_DOWN, menuKey),
                e -> stepGenerations(generationsModel.getPreviousValue()));
        panelAction = action(tr("main.settingsPanel"), "settings", key(KeyEvent.VK_F9, 0),
                e -> setPanelShown(e.getSource() instanceof AbstractButton b && b.isSelected()));
        warningsAction = action(tr("main.warnings"), null, null, e -> showWarnings());
        for (TreeMode m : TreeMode.values()) {
            Action a = action(m.toString(), null, key(KeyEvent.VK_1 + m.ordinal(), menuKey), e -> setMode(m));
            a.putValue(Action.SELECTED_KEY, Boolean.FALSE);
            a.putValue(Action.SHORT_DESCRIPTION, tr("main.mode.tip." + m.name()) + shortcut(a));
            modeActions.put(m, a);
        }
        for (LineChoice c : LineChoice.values()) {
            Action a = action(c.style.toString(), "line-" + c.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'),
                    null, e -> setLineStyle(c.style, c.shape));
            a.putValue(Action.SELECTED_KEY, Boolean.FALSE);
            a.putValue(Action.SHORT_DESCRIPTION, tr("lineStyle.tip." + c.name()));
            lineStyleActions.put(c, a);
        }
        chartActions = List.of(exportAction, saveProjectAction, saveProjectAsAction, findAction, fitAction,
                zoomInAction, zoomOutAction, actualSizeAction, moreGenerationsAction, fewerGenerationsAction);
        chartActions.forEach(a -> a.setEnabled(false));
        modeActions.values().forEach(a -> a.setEnabled(false));
        warningsAction.setEnabled(false);
        // the panel switches (tool bar, menu) are selected before the action runs
        panelAction.putValue(Action.SELECTED_KEY, SavedSettings.settingsPanelShown());

        startPanel = new StartPanel(renderer, openAction, f -> open(f, null));
        setJMenuBar(menuBar());
        add(toolbar(), BorderLayout.NORTH);
        center.add(startPanel, START_CARD);
        center.add(canvas, CHART_CARD);
        add(center, BorderLayout.CENTER);
        add(settings, BorderLayout.EAST);
        add(statusBar(), BorderLayout.SOUTH);
        settings.setVisible(SettingsPanel.isOn(panelAction));
        bindKeys(findAction, backAction, forwardAction, moreGenerationsAction, fewerGenerationsAction);
        modeActions.values().forEach(this::bindKeys);
        bindExtraZoomKeys();

        // the settings: from the command line or the last run
        loading = true;
        try {
            mode = options.mode();
            generationsModel.setValue(options.generations());
            oppositeModel.setValue(options.opposite());
            applyAppearance(options);
        } finally {
            loading = false;
        }
        updateModeActions();

        personButton.setToolTipText(tr("main.person.tip"));
        personButton.setEnabled(false);
        personButton.addActionListener(e -> showPersonMenu());
        generationsModel.addChangeListener(e -> {
            if (!loading) {
                rebuild();
            }
        });
        oppositeModel.addChangeListener(e -> {
            if (!loading) {
                rebuild();
            }
        });
        canvas.setPersonClickHandler(this::setRoot);
        canvas.setPersonMenu(person -> RelativesMenu.create(person, root, this::setRoot,
                tree != null && tree.persons().size() > 1 ? this::deletePerson : null,
                settings.portraits() && portraits.get(person.portrait()) != null ? this::adjustPortrait : null,
                this::editSpacing));
        canvas.setViewListener(this::updateZoom);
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
        startPanel.setTransferHandler(drop);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                saveSettings();
            }

            @Override
            public void windowOpened(WindowEvent e) {
                // the keys (+, -, arrows, Enter on the start page) work at once, not in the generations field
                if (tree == null) {
                    startPanel.focusOpen();
                } else {
                    canvas.requestFocusInWindow();
                }
            }
        });
        placeWindow();
        updateNavigation();
        updateZoom();
        cards.show(center, START_CARD);
        if (options.file() != null) {
            open(options.file(), options.root());
        } else {
            status.setText(tr("status.start"));
        }
        Log.info("Main window is up.");
    }

    // ------------------------------------------------------------------ building the UI

    private JMenuBar menuBar() {
        JMenu file = menu("menu.file");
        file.add(openAction);
        JMenu recent = new JMenu(tr("menu.recent"));
        recent.addMenuListener(new MenuListener() {
            @Override
            public void menuSelected(MenuEvent e) {
                fillRecentMenu(recent);
            }

            @Override
            public void menuDeselected(MenuEvent e) {
                // nothing to do
            }

            @Override
            public void menuCanceled(MenuEvent e) {
                // nothing to do
            }
        });
        file.add(recent);
        file.addSeparator();
        file.add(saveProjectAction);
        file.add(saveProjectAsAction);
        file.addSeparator();
        file.add(exportAction);
        file.addSeparator();
        file.add(warningsAction);
        file.addSeparator();
        file.add(action(tr("menu.exit"), null, null,
                e -> dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING))));

        JMenu view = menu("menu.view");
        view.add(zoomInAction);
        view.add(zoomOutAction);
        view.add(actualSizeAction);
        view.add(fitAction);
        view.addSeparator();
        view.add(new JCheckBoxMenuItem(panelAction));
        view.addSeparator();
        view.add(new JCheckBoxMenuItem(settings.boxes));
        view.add(new JCheckBoxMenuItem(settings.portraits));
        view.add(new JCheckBoxMenuItem(settings.marriages));

        JMenu help = menu("menu.help");
        help.add(action(tr("menu.controls"), null, key(KeyEvent.VK_F1, 0), e -> showControls()));
        help.addSeparator();
        help.add(action(tr("menu.about"), null, null, e -> showAbout()));

        JMenuBar bar = new JMenuBar();
        bar.add(file);
        bar.add(view);
        bar.add(help);
        return bar;
    }

    private static JMenu menu(String key) {
        JMenu menu = new JMenu(tr(key));
        menu.setMnemonic(mnemonic(tr(key + ".mnemonic")));
        return menu;
    }

    private JToolBar toolbar() {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        bar.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
        iconButton(bar, backAction);
        iconButton(bar, forwardAction);
        bar.addSeparator();
        personButton.setFont(personButton.getFont().deriveFont(java.awt.Font.BOLD));
        personButton.setFocusable(false);
        bar.add(personButton);
        iconButton(bar, findAction);
        bar.addSeparator();
        for (Action a : modeActions.values()) {
            JToggleButton b = new JToggleButton(a);
            b.setFocusable(false);
            bar.add(b);
        }
        bar.addSeparator();
        JLabel generationsLabel = new JLabel(tr("main.generations") + " ");
        generationsLabel.setToolTipText(tr("main.generations.tip"));
        bar.add(generationsLabel);
        JSpinner spinner = new JSpinner(generationsModel);
        spinner.setToolTipText(tr("main.generations.tip"));
        spinner.setMaximumSize(new Dimension(64, 30));
        bar.add(spinner);
        JLabel oppositeLabel = new JLabel(" " + tr("main.opposite") + " ");
        oppositeLabel.setToolTipText(tr("main.opposite.tip"));
        bar.add(oppositeLabel);
        JSpinner oppositeSpinner = new JSpinner(oppositeModel);
        oppositeSpinner.setToolTipText(tr("main.opposite.tip"));
        oppositeSpinner.setMaximumSize(new Dimension(64, 30));
        bar.add(oppositeSpinner);
        bar.addSeparator();
        bar.add(new JLabel(tr("main.lineStyle") + " "));
        for (Action a : lineStyleActions.values()) {
            JToggleButton b = new JToggleButton(a);
            b.setHideActionText(true);
            b.setFocusable(false);
            bar.add(b);
        }
        bar.add(Box.createHorizontalGlue());
        iconButton(bar, zoomOutAction);
        zoomButton.setFocusable(false);
        zoomButton.setToolTipText(tr("main.actualSize.tip"));
        zoomButton.addActionListener(e -> canvas.zoomTo(1));
        zoomButton.setText(tr("unit.percent", 1000));
        Dimension d = zoomButton.getPreferredSize();
        zoomButton.setPreferredSize(d);
        zoomButton.setMaximumSize(d);
        bar.add(zoomButton);
        iconButton(bar, zoomInAction);
        iconButton(bar, fitAction);
        bar.addSeparator();
        iconButton(bar, exportAction);
        JToggleButton panel = new JToggleButton(panelAction);
        panel.setHideActionText(true);
        panel.setFocusable(false);
        bar.add(panel);
        return bar;
    }

    private static void iconButton(JToolBar bar, Action action) {
        JButton b = bar.add(action);
        b.setHideActionText(action.getValue(Action.SMALL_ICON) != null);
        b.setFocusable(false);
    }

    private JPanel statusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 6));
        bar.add(status, BorderLayout.CENTER);
        warningsButton.setBorderPainted(false);
        warningsButton.setContentAreaFilled(false);
        warningsButton.setFocusPainted(false);
        warningsButton.setForeground(new Color(0x9A5B00));
        warningsButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        warningsButton.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 4));
        warningsButton.setToolTipText(tr("main.warnings.tip"));
        warningsButton.addActionListener(e -> showWarnings());
        warningsButton.setVisible(false);
        bar.add(warningsButton, BorderLayout.EAST);
        return bar;
    }

    /**
     * The shortcuts of actions that are not in a menu (only in the tool bar, or nowhere): they work
     * anywhere in the window.
     */
    private void bindKeys(Action... actions) {
        InputMap in = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        for (Action a : actions) {
            if (a.getValue(Action.ACCELERATOR_KEY) instanceof KeyStroke k) {
                String name = "action-" + a.getValue(Action.NAME);
                in.put(k, name);
                getRootPane().getActionMap().put(name, a);
            }
        }
    }

    /** Ctrl and the other keys that mean plus or minus zoom too (=, and the number pad). */
    private void bindExtraZoomKeys() {
        int menuKey = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        InputMap in = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        in.put(key(KeyEvent.VK_EQUALS, menuKey), "zoomIn");
        in.put(key(KeyEvent.VK_ADD, menuKey), "zoomIn");
        in.put(key(KeyEvent.VK_SUBTRACT, menuKey), "zoomOut");
        getRootPane().getActionMap().put("zoomIn", zoomInAction);
        getRootPane().getActionMap().put("zoomOut", zoomOutAction);
    }

    /** The window where it was last time (if that is still on a screen), otherwise centred. */
    private void placeWindow() {
        Rectangle saved = SavedSettings.windowBounds();
        Rectangle screens = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        for (var device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            screens = screens.union(device.getDefaultConfiguration().getBounds());
        }
        if (saved != null && screens.intersects(saved) && saved.width >= 400 && saved.height >= 300) {
            setBounds(saved);
        } else {
            setSize(1280, 860);
            setLocationRelativeTo(null);
        }
        if (SavedSettings.windowMaximized()) {
            setExtendedState(getExtendedState() | Frame.MAXIMIZED_BOTH);
        }
    }

    private static String percentFor(double scale) {
        return tr("unit.percent", (int) Math.round(scale * 100));
    }

    /** The key of a menu's mnemonic letter, e.g. {@code F} for <i>File</i> or {@code D} for <i>Datei</i>. */
    private static int mnemonic(String letter) {
        return letter.isEmpty() ? 0 : KeyEvent.getExtendedKeyCodeForChar(letter.charAt(0));
    }

    private static KeyStroke key(int code, int modifiers) {
        return KeyStroke.getKeyStroke(code, modifiers);
    }

    /** {@code " (Ctrl+O)"} for an action with a shortcut, otherwise nothing. */
    private static String shortcut(Action a) {
        if (a.getValue(Action.ACCELERATOR_KEY) instanceof KeyStroke k) {
            String mods = InputEvent.getModifiersExText(k.getModifiers());
            return " (" + (mods.isEmpty() ? "" : mods + "+") + KeyEvent.getKeyText(k.getKeyCode()) + ")";
        }
        return "";
    }

    /**
     * An action with an optional icon and shortcut; its tooltip is its name (without the dots that announce
     * a dialog) with the shortcut.
     */
    private static Action action(String name, String icon, KeyStroke accelerator, Consumer<ActionEvent> handler) {
        Action a = new AbstractAction(name) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                handler.accept(e);
            }
        };
        if (icon != null) {
            a.putValue(Action.SMALL_ICON, getIcon(icon));
        }
        if (accelerator != null) {
            a.putValue(Action.ACCELERATOR_KEY, accelerator);
        }
        a.putValue(Action.SHORT_DESCRIPTION, name.replace("…", "") + shortcut(a));
        return a;
    }

    // ------------------------------------------------------------------ settings

    /** Sets everything about how the chart looks (not whose chart it is) from {@code o}. */
    private void applyAppearance(LaunchOptions o) {
        settings.apply(o);
        lineStyle = o.lineStyle();
        shape = o.shape();
        updateLineStyle();
        exportTransparent = o.transparent();
        exportLayers = o.layers();
    }

    /** Back to the defaults; whose chart is shown and how many generations stay. */
    private void resetSettings() {
        if (JOptionPane.showConfirmDialog(this, tr("settings.reset.confirm"), tr("settings.reset"),
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        loading = true;
        try {
            applyAppearance(LaunchOptions.DEFAULTS);
        } finally {
            loading = false;
        }
        rebuild();
    }

    /** The settings as they are now, to be remembered for the next run. */
    private LaunchOptions currentSettings() {
        Growth g = settings.growth();
        LaunchOptions d = LaunchOptions.DEFAULTS;
        return new LaunchOptions(null, null, mode, generationsModel.getNumber().intValue(),
                oppositeModel.getNumber().intValue(), null, d.scale(),
                d.width(), d.height(), settings.portraits(), settings.spacing(), settings.marriages(),
                settings.compactFrom(), lineStyle(), shape, settings.coupleGap(), settings.fill(),
                settings.thickness(), settings.lineWidth(), settings.marriageLine(), settings.boxes(), g.sway(),
                g.irregularity(), g.collar(), g.foliage(), g.shoots(), g.shootLength(), g.rootWidth(),
                g.rootLength(), g.density(), g.fillCrowns(), g.uniformLight(), g.lightFrom(), g.crownWidth(), g.wind(), settings.shading(), settings.bark(), exportTransparent, exportLayers, settings.emphasis(),
                settings.givenFont().size(), settings.givenFont().style(), settings.surnameFont().size(),
                settings.surnameFont().style(), settings.datesFont().size(), settings.datesFont().style(),
                settings.seal(), settings.portraitInset(), settings.cornerRadius(), null, false);
    }

    private void saveSettings() {
        SavedSettings.save(currentSettings());
        boolean maximized = (getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
        Rectangle bounds = maximized && SavedSettings.windowBounds() != null ? SavedSettings.windowBounds()
                : getBounds();
        SavedSettings.saveWindow(bounds, maximized, settings.isVisible());
    }

    private void setPanelShown(boolean shown) {
        settings.setVisible(shown);
        panelAction.putValue(Action.SELECTED_KEY, shown);
        revalidate();
        repaint();
    }

    private LineStyle lineStyle() {
        return lineStyle;
    }

    /** Chosen with the tool bar's buttons; lays the chart out again. */
    private void setLineStyle(LineStyle style, ChartShape newShape) {
        boolean changed = style != lineStyle || newShape != shape;
        lineStyle = style;
        shape = newShape;
        updateLineStyle();
        if (changed) {
            rebuild();
        }
    }

    /** Selects the button of the line style (clicking the selected one again must not unselect it). */
    private void updateLineStyle() {
        settings.setLineStyle(lineStyle);
        lineStyleActions.forEach((c, a) -> a.putValue(Action.SELECTED_KEY, c.matches(lineStyle, shape)));
    }

    // ------------------------------------------------------------------ behaviour

    private void chooseFile() {
        JFileChooser chooser = new JFileChooser(currentFile == null ? null : currentFile.toAbsolutePath().getParent().toFile());
        chooser.setDialogTitle(tr("open.title"));
        chooser.setFileFilter(new FileNameExtensionFilter(tr("open.filter"), "ged", ProjectFile.EXTENSION));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            open(chooser.getSelectedFile().toPath(), null);
        }
    }

    private void fillRecentMenu(JMenu menu) {
        menu.removeAll();
        List<Path> files = SavedSettings.recentFiles();
        for (int i = 0; i < files.size(); i++) {
            Path f = files.get(i);
            JMenuItem item = new JMenuItem((i + 1) + "  " + f.getFileName());
            if (i < 9) {
                item.setMnemonic(KeyEvent.VK_1 + i);
            }
            item.setToolTipText(f.toString());
            item.addActionListener(e -> open(f, null));
            menu.add(item);
        }
        if (files.isEmpty()) {
            JMenuItem none = new JMenuItem(tr("menu.recent.none"));
            none.setEnabled(false);
            menu.add(none);
        }
    }

    /** What a file read gives: the people, where they come from and, for a project, the rest of it. */
    private record Loaded(Source source, FamilyTree tree, Project project) {
    }

    /**
     * Reads a GEDCOM file or a project in the background, then shows the tree of {@code rootQuery} (or, for a
     * project, the person it was about, else a sensible default). A project brings its settings and view with it.
     */
    public void open(Path file, String rootQuery) {
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        status.setText(tr("status.reading", file.getFileName()));
        boolean isProject = ProjectFile.isProject(file);
        new SwingWorker<Loaded, Void>() {
            @Override
            protected Loaded doInBackground() throws Exception {
                Project project = isProject ? ProjectFile.read(file) : null;
                Source read = project != null ? project.source() : Source.read(file);
                FamilyTree loaded = project != null ? project.tree() : read.tree();
                portraits.clear();
                if (project != null) {
                    project.choosePictures(loaded, portraits);
                }
                portraits.preload(loaded.persons());
                return new Loaded(read, loaded, project);
            }

            @Override
            protected void done() {
                setCursor(Cursor.getDefaultCursor());
                try {
                    Loaded result = get();
                    FamilyTree loaded = result.tree();
                    Project project = result.project();
                    Person start = rootQuery == null ? null : loaded.findPerson(rootQuery).orElse(null);
                    if (start == null && project != null && project.root() != null) {
                        start = loaded.person(project.root()).orElse(null);
                    }
                    if (start == null) {
                        start = loaded.suggestRoot();
                    }
                    if (start == null) {
                        status.setText(" ");
                        showError(tr("error.noPeople"));
                        return;
                    }
                    tree = loaded;
                    root = start;
                    history.clear();
                    currentFile = file;
                    source = result.source();
                    deleted.clear();
                    spacings.clear();
                    projectFile = project != null ? file : null;
                    pendingView = null;
                    if (project != null) {
                        deleted.addAll(project.deleted());
                        spacings.putAll(project.spacings());
                        applyProject(project);
                    }
                    SavedSettings.addRecentFile(file);
                    startPanel.update();
                    setTitle(tr("app.titleWithFile", file.getFileName()));
                    chartActions.forEach(a -> a.setEnabled(true));
                    modeActions.values().forEach(a -> a.setEnabled(true));
                    personButton.setEnabled(true);
                    warningsAction.setEnabled(!loaded.warnings().isEmpty());
                    cards.show(center, CHART_CARD);
                    rebuild(true);
                    canvas.requestFocusInWindow();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    status.setText(tr("status.readFailed", file.getFileName()));
                    showError(tr("error.read", file.getFileName(), e.getCause().getMessage()));
                }
            }
        }.execute();
    }

    /** Sets the settings, mode and generations of a project read; its view is shown once it is laid out. */
    private void applyProject(Project project) {
        LaunchOptions o = project.settings();
        loading = true;
        try {
            mode = o.mode();
            generationsModel.setValue(o.generations());
            oppositeModel.setValue(o.opposite());
            applyAppearance(o);
        } finally {
            loading = false;
        }
        updateModeActions();
        pendingView = project.view();
    }

    /**
     * Saves everything as a project: the people (the GEDCOM data as read, with its pictures), the people removed,
     * whose chart it is, all settings, the parts of pictures chosen by hand and the view. Saves to the project last
     * read or saved, unless {@code ask} or there is none yet.
     */
    private void saveProject(boolean ask) {
        if (tree == null || source == null || root == null) {
            return;
        }
        Path target = ask || projectFile == null ? chooseProjectFile() : projectFile;
        if (target == null) {
            return;
        }
        double[] v = canvas.movedView();
        Project project = new Project(source, deleted, root.id(), currentSettings(), Project.pictures(portraits),
                v == null ? null : new Project.View(v[0], v[1], v[2]), spacings);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        status.setText(tr("status.savingProject", target.getFileName()));
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws IOException {
                ProjectFile.write(project, target);
                return null;
            }

            @Override
            protected void done() {
                setCursor(Cursor.getDefaultCursor());
                try {
                    get();
                    projectFile = target;
                    currentFile = target;
                    SavedSettings.addRecentFile(target);
                    startPanel.update();
                    setTitle(tr("app.titleWithFile", target.getFileName()));
                    status.setText(tr("status.projectSaved", target));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    status.setText(tr("status.projectFailed"));
                    showError(tr("error.saveProject", e.getCause().getMessage()));
                }
            }
        }.execute();
    }

    /** Asks where to save the project ({@code null} if cancelled). */
    private Path chooseProjectFile() {
        Path near = projectFile != null ? projectFile : currentFile;
        File folder = near == null ? null : near.toAbsolutePath().getParent().toFile();
        JFileChooser chooser = new JFileChooser(folder);
        chooser.setDialogTitle(tr("project.saveTitle"));
        chooser.setFileFilter(new FileNameExtensionFilter(tr("project.filter"), ProjectFile.EXTENSION));
        String name = projectFile != null ? projectFile.getFileName().toString()
                : source.name().replaceFirst("\\.[^.]*$", "") + "." + ProjectFile.EXTENSION;
        chooser.setSelectedFile(new File(folder, name));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        Path target = chooser.getSelectedFile().toPath();
        if (!target.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith("." + ProjectFile.EXTENSION)) {
            target = target.resolveSibling(target.getFileName() + "." + ProjectFile.EXTENSION);
        }
        if (Files.exists(target) && !target.equals(projectFile)
                && JOptionPane.showConfirmDialog(this, tr("project.replace", target.getFileName()),
                tr("project.saveTitle"), JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return null;
        }
        return target;
    }

    /** Shows the chart of {@code person}; the chart shown so far can be gone back to. */
    private void setRoot(Person person) {
        if (person != null && person != root) {
            if (root != null && tree != null) {
                history.leave(new Chart(root, mode));
            }
            root = person;
            rebuild(true);
        }
    }

    /**
     * Removes a person from the charts, after asking (only in this window: the file stays as it is, and opening it
     * again brings the person back). If the chart is about this person, it is about a close relative next.
     */
    private void deletePerson(Person person) {
        if (tree == null || tree.persons().size() <= 1) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this, tr("delete.confirm", person.fullName()),
                tr("delete.title"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        boolean wasRoot = person.id().equals(root.id());
        Person next = root;
        if (wasRoot) {
            Relatives relatives = Relatives.of(person);
            next = java.util.stream.Stream.of(relatives.children(), relatives.partners(), relatives.parents(),
                    relatives.siblings()).flatMap(List::stream).findFirst().orElse(null);
        }
        FamilyTree smaller = tree.without(person);
        deleted.add(person.id());
        Person nextRoot = next == null ? null : smaller.person(next.id()).orElse(null);
        tree = smaller;
        root = nextRoot != null ? nextRoot : smaller.suggestRoot();
        history.replaceAll(c -> c.root().id().equals(person.id()) ? null
                : smaller.person(c.root().id()).map(p -> new Chart(p, c.mode())).orElse(null));
        status.setText(tr("delete.done", person.fullName()));
        rebuild(wasRoot);
    }

    /**
     * Lets the picture of {@code person} be moved and scaled in its oval, mirrored and shown in black and white or
     * sepia (only until the file is opened again, unless a project keeps it: the picture file stays as it is).
     */
    private void adjustPortrait(Person person) {
        MediaReference ref = person.portrait();
        if (ref == null) {
            return;
        }
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<BufferedImage, Void>() {
            @Override
            protected BufferedImage doInBackground() {
                return PortraitCache.picture(ref);
            }

            @Override
            protected void done() {
                setCursor(Cursor.getDefaultCursor());
                BufferedImage picture;
                try {
                    picture = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException e) {
                    picture = null;
                }
                Rectangle2D part = picture == null ? null : portraits.part(ref);
                if (part == null) {
                    showError(tr("portrait.unreadable", ref.file().getFileName()));
                    return;
                }
                BufferedImage chosenFrom = picture;
                PortraitDialog.show(MainWindow.this, person.fullName(), picture, part, portraits.automaticPart(ref),
                                portraits.look(ref))
                        .ifPresent(chosen -> {
                            portraits.choose(ref, chosenFrom, chosen.part(), chosen.look());
                            canvas.repaint();
                            status.setText(tr("portrait.done", person.fullName()));
                        });
            }
        }.execute();
    }

    /**
     * Lets the distances inside the box of {@code person} be chosen (kept in a project); a box without distances of its
     * own takes the usual ones.
     */
    private void editSpacing(Person person) {
        TreeLayout layout = canvas.treeLayout();
        BranchNode node = layout == null ? null : layout.nodes().stream()
                .filter(n -> n.person().id().equals(person.id())).findFirst().orElse(null);
        boolean portrait = settings.portraits() && person.portrait() != null;
        BoxSpacing usual = BoxSpacing.usual(portrait, settings.portraitInset());
        BoxSpacing current = spacings.getOrDefault(person.id(), node != null ? node.spacing() : usual);
        BoxSpacingDialog.show(this, person.fullName(), current, usual, portrait).ifPresent(chosen -> {
            if (chosen.equals(usual)) {
                spacings.remove(person.id());
            } else {
                spacings.put(person.id(), chosen);
            }
            status.setText(tr("spacing.done", person.fullName()));
            rebuild();
        });
    }

    /** Shows the ancestors or the descendants; the chart shown so far can be gone back to. */
    private void setMode(TreeMode newMode) {
        if (newMode != mode) {
            if (root != null && tree != null) {
                history.leave(new Chart(root, mode));
            }
            mode = newMode;
            rebuild(true);
        }
        updateModeActions();
    }

    private void updateModeActions() {
        modeActions.forEach((m, a) -> a.putValue(Action.SELECTED_KEY, m == mode));
    }

    private void stepGenerations(Object value) {
        if (value != null) {
            generationsModel.setValue(value);
        }
    }

    private void goBack() {
        if (root != null) {
            history.back(new Chart(root, mode)).ifPresent(this::show);
        }
    }

    private void goForward() {
        if (root != null) {
            history.forward(new Chart(root, mode)).ifPresent(this::show);
        }
    }

    /** Shows a chart from the history. */
    private void show(Chart chart) {
        root = chart.root();
        mode = chart.mode();
        updateModeActions();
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

    /** The person button's menu: the relatives of the person shown, and the search. */
    private void showPersonMenu() {
        if (tree == null || root == null) {
            return;
        }
        JPopupMenu menu = RelativesMenu.create(root, root, this::setRoot);
        menu.addSeparator();
        menu.add(findAction);
        menu.show(personButton, 0, personButton.getHeight());
    }

    private void updateZoom() {
        boolean shown = canvas.treeLayout() != null;
        zoomButton.setText(shown ? percentFor(canvas.scale()) : " ");
        zoomButton.setEnabled(shown);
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
        layoutNewChart |= newChart;
        if (layingOut) {
            layoutAgain = true;              // laid out again with the newest settings when this one is done
            return;
        }
        startLayout();
    }

    /**
     * Lays the chart out in the background (a large tree with much foliage takes a while), with the settings as
     * they are now; the window stays usable meanwhile. Only one layout runs at a time: settings changed meanwhile
     * are laid out next, at once with all changes made in between.
     */
    private void startLayout() {
        boolean newChart = layoutNewChart;
        layoutNewChart = false;
        layoutAgain = false;
        layingOut = true;
        int generations = generationsModel.getNumber().intValue();
        int opposite = oppositeModel.getNumber().intValue();
        GenerationLayout.Settings layoutSettings = new GenerationLayout.Settings(settings.portraits(),
                settings.marriages(), settings.spacing(), settings.compactFrom(), lineStyle(), settings.coupleGap(),
                settings.thickness(), settings.lineWidth(), settings.growth(), shape, settings.seal(),
                settings.portraitInset());
        // the boxes hanging below are as wide as their text in the fonts set
        Function<Person, LabelGeometry.TextWidth> textWidth = TreeRenderer.textWidth(renderOptions());
        Map<String, BoxSpacing> own = Map.copyOf(spacings);
        textLook = textLook();
        Person person = root;
        TreeMode chartMode = mode;
        canvas.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<TreeLayout, Void>() {
            @Override
            protected TreeLayout doInBackground() {
                BranchNode nodes = new TreeBuilder().build(person, chartMode, generations);
                BranchNode other = new TreeBuilder().buildOpposite(person, chartMode, opposite);
                return new GenerationLayout(layoutSettings).withTextWidth(textWidth)
                        .withBoxSpacings(p -> own.get(p.id())).layout(nodes, chartMode, other);
            }

            @Override
            protected void done() {
                layingOut = false;
                canvas.setCursor(Cursor.getDefaultCursor());
                try {
                    // a layout for another chart than the one asked for meanwhile is not shown; one with older
                    // settings is (while a slider is moved, the chart follows it)
                    if (!(layoutAgain && layoutNewChart)) {
                        showLaidOut(get(), person, newChart);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Log.exception(e);
                    showError(String.valueOf(e.getCause()));
                }
                if (layoutAgain) {
                    startLayout();
                }
            }
        }.execute();
    }

    /** Shows a chart that has been laid out. */
    private void showLaidOut(TreeLayout layout, Person person, boolean newChart) {
        canvas.setRenderOptions(renderOptions());
        canvas.showLayout(layout, !newChart);
        if (pendingView != null) {
            canvas.showView(pendingView.scale(), pendingView.x(), pendingView.y());
            pendingView = null;
        }
        personButton.setText(person.fullName() + "  ▾");
        updateStatus(layout);
        updateZoom();
    }

    private void updateStatus(TreeLayout layout) {
        StringBuilder sb = new StringBuilder();
        sb.append(currentFile.getFileName());
        if (!tree.gedcomVersion().isEmpty()) {
            sb.append(" · GEDCOM ").append(tree.gedcomVersion());
        }
        sb.append(" · ").append(tr("status.counts", tree.persons().size(), tree.families().size()))
                .append(" · ").append(tr("status.showing", layout.personCount(), layout.generationCount()));
        status.setText(sb.toString());
        int warnings = tree.warnings().size();
        warningsButton.setText("⚠ " + tr("status.warnings", warnings));
        warningsButton.setVisible(warnings > 0);
    }

    /** The warnings found while reading the file, in a list that can be read and copied. */
    private void showWarnings() {
        if (tree == null || tree.warnings().isEmpty()) {
            return;
        }
        JTextArea text = new JTextArea(String.join("\n", tree.warnings()));
        text.setEditable(false);
        text.setCaretPosition(0);
        JScrollPane scroll = new JScrollPane(text);
        scroll.setPreferredSize(new Dimension(640, 320));
        JOptionPane.showMessageDialog(this, scroll, tr("warnings.title", currentFile.getFileName(),
                tree.warnings().size()), JOptionPane.WARNING_MESSAGE);
    }

    private void showControls() {
        JOptionPane.showMessageDialog(this, new JLabel(tr("help.controls")), tr("menu.controls").replace("…", ""),
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void showAbout() {
        JOptionPane.showMessageDialog(this, new JLabel(tr("help.about", System.getProperty("java.version"))),
                tr("menu.about").replace("…", ""), JOptionPane.INFORMATION_MESSAGE);
    }

    private void exportPng() {
        TreeLayout layout = canvas.treeLayout();
        if (layout == null) {
            return;
        }
        double chartWidth = layout.bounds().getWidth();
        Dimension largest = TreeRenderer.imageSize(layout, TreeRenderer.maxScale(layout));
        int preferred = TreeRenderer.imageSize(layout, EXPORT_SCALE).width;
        SpinnerNumberModel widthModel = new SpinnerNumberModel(Math.min(largest.width, preferred), 1,
                largest.width, 100);
        JCheckBox transparent = new JCheckBox(tr("size.transparent"), exportTransparent);
        transparent.setToolTipText(tr("size.transparent.tip"));
        JCheckBox layers = new JCheckBox(tr("size.layers"), exportLayers);
        layers.setToolTipText(tr("size.layers.tip"));

        JFileChooser chooser = new JFileChooser(currentFile.toAbsolutePath().getParent().toFile());
        chooser.setDialogTitle(tr("export.title"));
        chooser.setFileFilter(new FileNameExtensionFilter(tr("export.filter"), "png"));
        chooser.setSelectedFile(new File(layout.title().replaceAll("[\\\\/:*?\"<>|]", "_") + ".png"));
        chooser.setAccessory(sizePanel(layout, chartWidth, largest, widthModel, transparent, layers));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path target = chooser.getSelectedFile().toPath();
        if (!target.getFileName().toString().toLowerCase().endsWith(".png")) {
            target = target.resolveSibling(target.getFileName() + ".png");
        }
        boolean twoFiles = layers.isSelected();
        // in two layers: the tree and the boxes, each in a file of its own beside the one chosen
        List<Path> files = twoFiles ? List.of(TreeExporter.treeFile(target), TreeExporter.boxesFile(target))
                : List.of(target);
        List<String> existing = files.stream().filter(Files::exists).map(p -> p.getFileName().toString()).toList();
        if (!existing.isEmpty() && JOptionPane.showConfirmDialog(this,
                tr("export.replace", String.join(", ", existing)), tr("export.replace.title"),
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        exportTransparent = transparent.isSelected();
        exportLayers = twoFiles;
        String written = files.stream().map(Path::toString).collect(Collectors.joining(", "));
        double scale = TreeExporter.scaleFor(layout, widthModel.getNumber().intValue(), 0, EXPORT_SCALE);
        Path out = target;
        TreeRenderer.Options renderOptions = renderOptions().withTransparentBackground(exportTransparent);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        status.setText(tr("status.exporting", files.stream().map(p -> p.getFileName().toString())
                .collect(Collectors.joining(", "))));
        new SwingWorker<BufferedImage, Void>() {
            @Override
            protected BufferedImage doInBackground() throws IOException {
                return twoFiles ? TreeExporter.writeLayers(layout, portraits, scale, renderOptions, out)
                        : TreeExporter.writePng(layout, portraits, scale, renderOptions, out);
            }

            @Override
            protected void done() {
                setCursor(Cursor.getDefaultCursor());
                try {
                    BufferedImage image = get();
                    status.setText(tr("status.saved", written, image.getWidth(), image.getHeight()));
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
     * The size of the PNG beside the file chooser: its width (the height follows from the proportions), at
     * most as wide as an image the renderer can produce ({@link TreeRenderer#maxScale}), and whether its
     * background is transparent, and whether the tree and the boxes go to two files.
     */
    private static JComponent sizePanel(TreeLayout layout, double chartWidth, Dimension largest,
                                        SpinnerNumberModel widthModel, JCheckBox transparent, JCheckBox layers) {
        JLabel heightLabel = new JLabel();
        Runnable update = () -> heightLabel.setText(tr("unit.px", TreeRenderer.imageSize(layout,
                widthModel.getNumber().doubleValue() / chartWidth).height));
        update.run();
        widthModel.addChangeListener(e -> update.run());
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0),
                BorderFactory.createTitledBorder(tr("size.title"))));
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(3, 6, 3, 6);
        c.gridy = 0;
        panel.add(new JLabel(tr("size.width")), c);
        JSpinner width = new JSpinner(widthModel);
        width.setPreferredSize(new Dimension(90, width.getPreferredSize().height));
        panel.add(width, c);
        c.gridy = 1;
        panel.add(new JLabel(tr("size.height")), c);
        panel.add(heightLabel, c);
        c.gridy = 2;
        panel.add(new JLabel(tr("size.largest")), c);
        panel.add(new JLabel(tr("size.dimensions", largest.width, largest.height)), c);
        c.gridy = 3;
        c.gridwidth = 2;
        panel.add(transparent, c);
        c.gridy = 4;
        panel.add(layers, c);
        c.gridy = 5;
        c.weighty = 1;
        panel.add(Box.createGlue(), c);
        return panel;
    }

    /**
     * Draws the chart with the settings changed. The fonts and the emphasis also size the boxes hanging below the
     * chart: if they changed while such boxes are shown, the chart is laid out again.
     */
    private void repaintChart() {
        canvas.setRenderOptions(renderOptions());
        if (oppositeModel != null && oppositeModel.getNumber().intValue() > 0 && !textLook().equals(textLook)) {
            rebuild();
        }
    }

    /** What of the settings decides how wide the text of a box is. */
    private List<Object> textLook() {
        return List.of(settings.emphasis(), settings.givenFont(), settings.surnameFont(), settings.datesFont());
    }

    private TreeRenderer.Options renderOptions() {
        return new TreeRenderer.Options(settings.portraits(), settings.fill(), settings.boxes(), settings.shading(),
                settings.bark(), settings.marriageLine(), false, settings.emphasis())
                .withFonts(settings.givenFont(), settings.surnameFont(), settings.datesFont())
                .withCornerRadius(settings.cornerRadius());
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, tr("app.title"), JOptionPane.ERROR_MESSAGE);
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
