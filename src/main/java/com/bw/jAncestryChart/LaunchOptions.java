package com.bw.jAncestryChart;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.layout.ChartShape;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.Growth;
import com.bw.jAncestryChart.layout.LabelGeometry;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.TreeMode;
import com.bw.jAncestryChart.layout.SealStyle;
import com.bw.jAncestryChart.render.FontStyle;
import com.bw.jAncestryChart.render.NameEmphasis;
import com.bw.jAncestryChart.render.TextFont;
import com.bw.jAncestryChart.render.TreeRenderer;

import java.lang.reflect.RecordComponent;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Command-line options. */
public record LaunchOptions(Path file, String root, TreeMode mode, int generations, int opposite, Path export,
                            double scale,
                            int width, int height,
                            boolean portraits, double spacing, boolean marriages, int compactFrom,
                            LineStyle lineStyle, ChartShape shape, double coupleGap, boolean fillBranches,
                            double thickness, double lineWidth, double marriageLine, boolean boxes, double sway, double irregularity,
                            double collar, double foliage, double shoots, double shootLength, double rootWidth,
                            double rootLength, double density, boolean fillCrowns, boolean uniformLight,
                            double lightFrom, double crownWidth, double wind, double shading,
                            double bark,
                            boolean transparent, boolean layers, NameEmphasis emphasis, double givenSize, FontStyle givenStyle,
                            double surnameSize, FontStyle surnameStyle, double datesSize, FontStyle datesStyle,
                            SealStyle seal, double portraitInset, double cornerRadius, Locale language,
                            boolean help) {

    /** The command-line help in the user's language. */
    public static String usage() {
        return I18n.text("usage");
    }

    /** The options when nothing is given on the command line. */
    public static final LaunchOptions DEFAULTS = new LaunchOptions(null, null, TreeMode.ANCESTORS, 8, 0, null, 2, 0, 0,
            true, 1, true, 4, LineStyle.STRAIGHT, ChartShape.STANDARD, 12, true, 1,
            GenerationLayout.Settings.DEFAULT_LINE_WIDTH, TreeRenderer.Options.DEFAULT_MARRIAGE_LINE, true,
            Growth.DEFAULT_SWAY, Growth.DEFAULT_IRREGULARITY, Growth.DEFAULT_COLLAR, Growth.DEFAULT_FOLIAGE,
            Growth.DEFAULT_SHOOTS, Growth.DEFAULT_SHOOT_LENGTH, Growth.DEFAULT_ROOT_WIDTH, Growth.DEFAULT_ROOT_LENGTH,
            Growth.DEFAULT_DENSITY, true, true, Growth.DEFAULT_LIGHT_FROM, Growth.DEFAULT_CROWN_WIDTH,
            Growth.DEFAULT_WIND, TreeRenderer.Options.DEFAULT_SHADING, TreeRenderer.Options.DEFAULT_BARK, false, false, NameEmphasis.SURNAME,
            TextFont.GIVEN.size(), TextFont.GIVEN.style(), TextFont.SURNAME.size(), TextFont.SURNAME.style(),
            TextFont.DATES.size(), TextFont.DATES.style(), SealStyle.TWO_LINES, LabelGeometry.PORTRAIT_INSET,
            TreeRenderer.Options.DEFAULT_CORNER_RADIUS, null, false);

    /**
     * Options that only make sense for one run: never kept as settings (in the preferences or in a project).
     */
    public static final Set<String> NOT_SETTINGS = Set.of("file", "root", "export", "scale", "width", "height",
            "language", "help");

    /**
     * The settings as text, by name (all options but {@link #NOT_SETTINGS}; enums by their constant's name). The
     * names are those of the record's components and are kept in files (the preferences, projects): a setting
     * renamed must still be read by its old name, and a setting added must by default draw charts as they were
     * drawn before it existed.
     */
    public Map<String, String> settings() {
        Map<String, String> text = new LinkedHashMap<>();
        try {
            for (RecordComponent c : LaunchOptions.class.getRecordComponents()) {
                Object value = c.getAccessor().invoke(this);
                if (!NOT_SETTINGS.contains(c.getName()) && value != null) {
                    text.put(c.getName(), value instanceof Enum<?> e ? e.name() : value.toString());
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return text;
    }

    /**
     * These options with the settings {@code text} gives by name ({@link #settings()}); a setting it does not know
     * (missing, or written by another version) or cannot read keeps the value of these options. {@code ignored} is
     * told the name and text of each setting that cannot be read.
     */
    public LaunchOptions withSettings(Function<String, String> text, BiConsumer<String, String> ignored) {
        try {
            RecordComponent[] components = LaunchOptions.class.getRecordComponents();
            Object[] values = new Object[components.length];
            Class<?>[] types = new Class<?>[components.length];
            for (int i = 0; i < components.length; i++) {
                RecordComponent c = components[i];
                types[i] = c.getType();
                values[i] = c.getAccessor().invoke(this);
                String value = NOT_SETTINGS.contains(c.getName()) ? null : text.apply(c.getName());
                if (value != null) {
                    try {
                        values[i] = settingValue(value.trim(), c.getType());
                    } catch (IllegalArgumentException e) {
                        ignored.accept(c.getName(), value);
                    }
                }
            }
            return LaunchOptions.class.getDeclaredConstructor(types).newInstance(values);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object settingValue(String text, Class<?> type) {
        if (type == double.class) {
            double d = Double.parseDouble(text);
            if (!Double.isFinite(d)) {
                throw new IllegalArgumentException(text);
            }
            return d;
        } else if (type == int.class) {
            return Integer.parseInt(text);
        } else if (type == boolean.class) {
            if (!text.equalsIgnoreCase("true") && !text.equalsIgnoreCase("false")) {
                throw new IllegalArgumentException(text);
            }
            return Boolean.parseBoolean(text);
        } else if (type.isEnum()) {
            return Enum.valueOf((Class<? extends Enum>) type, text);
        }
        throw new IllegalArgumentException(type.getName());
    }

    /** Size and style of the given names in the boxes. */
    public TextFont givenFont() {
        return new TextFont(givenSize, givenStyle);
    }

    /** Size and style of the surname in the boxes. */
    public TextFont surnameFont() {
        return new TextFont(surnameSize, surnameStyle);
    }

    /** Size and style of the dates of birth and death in the boxes. */
    public TextFont datesFont() {
        return new TextFont(datesSize, datesStyle);
    }

    public static LaunchOptions parse(String[] args) {
        return parse(args, DEFAULTS);
    }

    /**
     * Reads the command line; what it does not set is taken from {@code base} (e.g. the settings the window
     * had last time). The file, root person, export target and help are only taken from the command line.
     */
    public static LaunchOptions parse(String[] args, LaunchOptions base) {
        Path file = null;
        String root = null;
        TreeMode mode = base.mode();
        int generations = base.generations();
        int opposite = base.opposite();
        Path export = null;
        double scale = base.scale();
        int width = base.width();
        int height = base.height();
        boolean portraits = base.portraits();
        double spacing = base.spacing();
        boolean marriages = base.marriages();
        int compactFrom = base.compactFrom();
        LineStyle lineStyle = base.lineStyle();
        ChartShape shape = base.shape();
        double coupleGap = base.coupleGap();
        boolean fillBranches = base.fillBranches();
        double thickness = base.thickness();
        double lineWidth = base.lineWidth();
        double marriageLine = base.marriageLine();
        boolean boxes = base.boxes();
        double sway = base.sway();
        double irregularity = base.irregularity();
        double collar = base.collar();
        double foliage = base.foliage();
        double shoots = base.shoots();
        double shootLength = base.shootLength();
        double rootWidth = base.rootWidth();
        double rootLength = base.rootLength();
        double density = base.density();
        boolean fillCrowns = base.fillCrowns();
        boolean uniformLight = base.uniformLight();
        double lightFrom = base.lightFrom();
        double crownWidth = base.crownWidth();
        double wind = base.wind();
        double shading = base.shading();
        double bark = base.bark();
        boolean transparent = base.transparent();
        boolean layers = base.layers();
        NameEmphasis emphasis = base.emphasis();
        double givenSize = base.givenSize();
        FontStyle givenStyle = base.givenStyle();
        double surnameSize = base.surnameSize();
        FontStyle surnameStyle = base.surnameStyle();
        double datesSize = base.datesSize();
        FontStyle datesStyle = base.datesStyle();
        SealStyle seal = base.seal();
        double portraitInset = base.portraitInset();
        double cornerRadius = base.cornerRadius();
        Locale language = base.language();
        boolean help = false;

        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "-h", "--help" -> help = true;
                case "--root" -> root = value(args, ++i, a);
                case "--mode" -> mode = TreeMode.parse(value(args, ++i, a));
                case "--generations" -> generations = (int) number(value(args, ++i, a), a, 1, 100);
                case "--opposite" -> opposite = (int) number(value(args, ++i, a), a, 0, 100);
                case "--export" -> export = Path.of(value(args, ++i, a));
                case "--scale" -> scale = number(value(args, ++i, a), a, 0.1, 16);
                case "--width" -> width = (int) number(value(args, ++i, a), a, 1, 20_000);
                case "--height" -> height = (int) number(value(args, ++i, a), a, 1, 20_000);
                case "--no-portraits" -> portraits = false;
                case "--no-marriages" -> marriages = false;
                case "--lines" -> lineStyle = LineStyle.parse(value(args, ++i, a));
                case "--layout" -> shape = ChartShape.parse(value(args, ++i, a));
                case "--no-fill" -> fillBranches = false;
                case "--line-width" -> lineWidth = number(value(args, ++i, a), a, 0.5, 8);
                case "--marriage-line" -> marriageLine = number(value(args, ++i, a), a, 0.5, 8);
                case "--no-boxes" -> boxes = false;
                case "--transparent" -> transparent = true;
                case "--layers" -> layers = true;
                case "--emphasis" -> emphasis = NameEmphasis.parse(value(args, ++i, a));
                case "--given-size" -> givenSize = number(value(args, ++i, a), a, TextFont.MIN_SIZE, TextFont.MAX_SIZE);
                case "--given-style" -> givenStyle = FontStyle.parse(value(args, ++i, a));
                case "--surname-size" -> surnameSize = number(value(args, ++i, a), a, TextFont.MIN_SIZE,
                        TextFont.MAX_SIZE);
                case "--surname-style" -> surnameStyle = FontStyle.parse(value(args, ++i, a));
                case "--dates-size" -> datesSize = number(value(args, ++i, a), a, TextFont.MIN_SIZE, TextFont.MAX_SIZE);
                case "--dates-style" -> datesStyle = FontStyle.parse(value(args, ++i, a));
                case "--seal" -> seal = SealStyle.parse(value(args, ++i, a));
                case "--portrait-inset" -> portraitInset = number(value(args, ++i, a), a,
                        LabelGeometry.MIN_PORTRAIT_INSET, LabelGeometry.MAX_PORTRAIT_INSET);
                case "--corner-radius" -> cornerRadius = number(value(args, ++i, a), a, 0,
                        TreeRenderer.Options.MAX_CORNER_RADIUS);
                case "--lang" -> language = I18n.parseLanguage(value(args, ++i, a));
                case "--sway" -> sway = number(value(args, ++i, a), a, 0, 1);
                case "--irregularity" -> irregularity = number(value(args, ++i, a), a, 0, 1);
                case "--collar" -> collar = number(value(args, ++i, a), a, 0, 1);
                case "--foliage" -> foliage = number(value(args, ++i, a), a, 0, 1);
                case "--shoots" -> shoots = number(value(args, ++i, a), a, 0, 1);
                case "--shoot-length" -> shootLength = number(value(args, ++i, a), a, 0, 1);
                case "--root-width" -> rootWidth = number(value(args, ++i, a), a, 0, 1);
                case "--root-length" -> rootLength = number(value(args, ++i, a), a, 0, 1);
                case "--density" -> density = number(value(args, ++i, a), a, 0, 1);
                case "--no-crown-fill" -> fillCrowns = false;
                case "--light" -> {
                    lightFrom = number(value(args, ++i, a), a, 0, 1);
                    uniformLight = true;
                }
                case "--no-uniform-light" -> uniformLight = false;
                case "--crown-width" -> crownWidth = number(value(args, ++i, a), a, 0, 1);
                case "--wind" -> wind = number(value(args, ++i, a), a, 0, 1);
                case "--shading" -> shading = number(value(args, ++i, a), a, 0, 1);
                case "--bark" -> bark = number(value(args, ++i, a), a, 0, 1);
                case "--thickness" -> thickness = number(value(args, ++i, a), a, 0.25, 4);
                case "--bent-lines" -> lineStyle = LineStyle.BENT;
                case "--curved-lines" -> lineStyle = LineStyle.CURVED;
                case "--couple-gap" -> coupleGap = number(value(args, ++i, a), a, 0, 100);
                case "--spacing" -> spacing = number(value(args, ++i, a), a, 0.5, 3);
                case "--compact-from" -> compactFrom = (int) number(value(args, ++i, a), a, 1, 100);
                default -> {
                    if (a.startsWith("-")) {
                        throw new IllegalArgumentException(tr("cli.unknownOption", a));
                    }
                    if (file != null) {
                        throw new IllegalArgumentException(tr("cli.oneFile"));
                    }
                    file = Path.of(a);
                }
            }
        }
        if (export != null && file == null) {
            throw new IllegalArgumentException(tr("cli.exportNeedsFile"));
        }
        return new LaunchOptions(file, root, mode, generations, opposite, export, scale, width, height, portraits, spacing, marriages,
                compactFrom, lineStyle, shape, coupleGap, fillBranches, thickness, lineWidth, marriageLine, boxes, sway,
                irregularity, collar, foliage, shoots, shootLength, rootWidth, rootLength, density, fillCrowns, uniformLight, lightFrom, crownWidth, wind, shading, bark,
                transparent, layers, emphasis, givenSize, givenStyle, surnameSize, surnameStyle, datesSize, datesStyle, seal,
                portraitInset, cornerRadius, language, help);
    }

    private static String value(String[] args, int index, String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException(tr("cli.needsValue", option));
        }
        return args[index];
    }

    private static double number(String text, String option, double min, double max) {
        double v;
        try {
            v = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(tr("cli.notANumber", option, text));
        }
        if (v < min || v > max) {
            throw new IllegalArgumentException(tr("cli.outOfRange", option, fmt(min), fmt(max)));
        }
        return v;
    }

    private static String fmt(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
    }
}
