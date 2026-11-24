package com.bw.jAncestryChart;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.layout.ChartShape;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.Growth;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.TreeMode;
import com.bw.jAncestryChart.layout.SealStyle;
import com.bw.jAncestryChart.render.NameEmphasis;
import com.bw.jAncestryChart.render.TreeRenderer;

import java.nio.file.Path;
import java.util.Locale;

/** Command-line options. */
public record LaunchOptions(Path file, String root, TreeMode mode, int generations, Path export, double scale,
                            int width, int height,
                            boolean portraits, double spacing, boolean marriages, int compactFrom,
                            LineStyle lineStyle, ChartShape shape, double coupleGap, boolean fillBranches,
                            double thickness, double lineWidth, double marriageLine, boolean boxes, double sway, double irregularity,
                            double collar, double foliage, double shoots, double shootLength, double rootWidth,
                            double rootLength, double shading,
                            double bark,
                            boolean transparent, NameEmphasis emphasis, SealStyle seal, Locale language,
                            boolean help) {

    /** The command-line help in the user's language. */
    public static String usage() {
        return I18n.text("usage");
    }

    public static LaunchOptions parse(String[] args) {
        Path file = null;
        String root = null;
        TreeMode mode = TreeMode.ANCESTORS;
        int generations = 8;
        Path export = null;
        double scale = 2;
        int width = 0;
        int height = 0;
        boolean portraits = true;
        double spacing = 1;
        boolean marriages = true;
        int compactFrom = 4;
        LineStyle lineStyle = LineStyle.STRAIGHT;
        ChartShape shape = ChartShape.STANDARD;
        double coupleGap = 12;
        boolean fillBranches = true;
        double thickness = 1;
        double lineWidth = GenerationLayout.Settings.DEFAULT_LINE_WIDTH;
        double marriageLine = TreeRenderer.Options.DEFAULT_MARRIAGE_LINE;
        boolean boxes = true;
        double sway = Growth.DEFAULT_SWAY;
        double irregularity = Growth.DEFAULT_IRREGULARITY;
        double collar = Growth.DEFAULT_COLLAR;
        double foliage = Growth.DEFAULT_FOLIAGE;
        double shoots = Growth.DEFAULT_SHOOTS;
        double shootLength = Growth.DEFAULT_SHOOT_LENGTH;
        double rootWidth = Growth.DEFAULT_ROOT_WIDTH;
        double rootLength = Growth.DEFAULT_ROOT_LENGTH;
        double shading = TreeRenderer.Options.DEFAULT_SHADING;
        double bark = TreeRenderer.Options.DEFAULT_BARK;
        boolean transparent = false;
        NameEmphasis emphasis = NameEmphasis.SURNAME;
        SealStyle seal = SealStyle.TWO_LINES;
        Locale language = null;
        boolean help = false;

        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "-h", "--help" -> help = true;
                case "--root" -> root = value(args, ++i, a);
                case "--mode" -> mode = TreeMode.parse(value(args, ++i, a));
                case "--generations" -> generations = (int) number(value(args, ++i, a), a, 1, 100);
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
                case "--emphasis" -> emphasis = NameEmphasis.parse(value(args, ++i, a));
                case "--seal" -> seal = SealStyle.parse(value(args, ++i, a));
                case "--lang" -> language = I18n.parseLanguage(value(args, ++i, a));
                case "--sway" -> sway = number(value(args, ++i, a), a, 0, 1);
                case "--irregularity" -> irregularity = number(value(args, ++i, a), a, 0, 1);
                case "--collar" -> collar = number(value(args, ++i, a), a, 0, 1);
                case "--foliage" -> foliage = number(value(args, ++i, a), a, 0, 1);
                case "--shoots" -> shoots = number(value(args, ++i, a), a, 0, 1);
                case "--shoot-length" -> shootLength = number(value(args, ++i, a), a, 0, 1);
                case "--root-width" -> rootWidth = number(value(args, ++i, a), a, 0, 1);
                case "--root-length" -> rootLength = number(value(args, ++i, a), a, 0, 1);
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
        return new LaunchOptions(file, root, mode, generations, export, scale, width, height, portraits, spacing, marriages,
                compactFrom, lineStyle, shape, coupleGap, fillBranches, thickness, lineWidth, marriageLine, boxes, sway,
                irregularity, collar, foliage, shoots, shootLength, rootWidth, rootLength, shading, bark, transparent, emphasis, seal, language, help);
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
