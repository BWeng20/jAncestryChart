package com.bw.jAncestryChart;

import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.Growth;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.TreeMode;
import com.bw.jAncestryChart.render.TreeRenderer;

import java.nio.file.Path;

/** Command-line options. */
public record LaunchOptions(Path file, String root, TreeMode mode, int generations, Path export, double scale,
                            int width, int height,
                            boolean portraits, double spacing, boolean marriages, int compactFrom,
                            LineStyle lineStyle, double coupleGap, boolean fillBranches,
                            double thickness, double lineWidth, double marriageLine, boolean boxes, double sway, double irregularity,
                            double collar, double foliage, double shoots, double shading, double bark,
                            boolean transparent, boolean help) {

    public static final String USAGE = """
            Usage: java -jar jAncestryChart.jar.jar [options] [file.ged]

              file.ged              GEDCOM 7 file to open
              --root <id|name>      person the chart is about, e.g. I5 or "Brigitte Klapper"
                                    (default: the person with the most known ancestors)
              --mode <mode>         ancestors (default) or descendants
              --generations <n>     how many generations to show (default 8)
              --spacing <0.5..3>    distance between generations and neighbours (default 1)
              --compact-from <n>    narrow upright boxes from generation n on
                                    (default 4)
              --no-portraits        do not draw portraits
              --no-marriages        do not paint marriage seals
              --couple-gap <px>     gap between the wide boxes of a married couple, 0..100
                                    (default 12; narrow boxes always touch)
              --lines <style>       how parents and children are connected:
                                      straight  parents right above their child (default)
                                      bent      married parents always touch, right-angled
                                                lines bend to reach them
                                      curved    like bent, with smooth tree-like branches
                                      trunk     like bent, with wooden boughs that grow along
                                                their own curves, share their trunk and get
                                                thinner towards the outer generations
              --line-width <px>     straight, bent and curved lines: their width, 0.5..8
                                    (default 1.5)
              --marriage-line <px>  width of the lines between partners standing apart,
                                    0.5..8 (default 1.6)
              --no-fill             trunk lines: draw only the outlines of the branches
              --no-boxes            draw only the tree, without the boxes of the people
              --sway <0..1>         trunk lines: irregular sideways wave of the branches (0.5)
              --irregularity <0..1> trunk lines: irregular thickness of the branches (0.4)
              --collar <0..1>       trunk lines: swelling where thin boughs leave (0.5)
              --foliage <0..1>      trunk lines: twigs and leaves where the tree ends (0.6)
              --shoots <0..1>       trunk lines: shoots with leaves in free space (0.5)
              --shading <0..1>      trunk lines: how round the wood is shaded (0.6)
              --bark <0..1>         trunk lines: how strongly bark shows (0.35)
              --thickness <0.25..4> trunk lines: factor for the width of the
                                    branches (default 1)
              --bent-lines          same as --lines bent
              --curved-lines        same as --lines curved
              --export <file.png>   render the chart into a PNG file and exit (no window)
              --scale <factor>      resolution factor for --export (default 2)
              --width <px>          width of the exported PNG (overrides --scale)
              --height <px>         height of the exported PNG (overrides --scale; with --width
                                    the chart is fitted into that box, keeping its proportions)
              --transparent         export the PNG with a transparent background
              -h, --help            show this help
            """;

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
        double shading = TreeRenderer.Options.DEFAULT_SHADING;
        double bark = TreeRenderer.Options.DEFAULT_BARK;
        boolean transparent = false;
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
                case "--no-fill" -> fillBranches = false;
                case "--line-width" -> lineWidth = number(value(args, ++i, a), a, 0.5, 8);
                case "--marriage-line" -> marriageLine = number(value(args, ++i, a), a, 0.5, 8);
                case "--no-boxes" -> boxes = false;
                case "--transparent" -> transparent = true;
                case "--sway" -> sway = number(value(args, ++i, a), a, 0, 1);
                case "--irregularity" -> irregularity = number(value(args, ++i, a), a, 0, 1);
                case "--collar" -> collar = number(value(args, ++i, a), a, 0, 1);
                case "--foliage" -> foliage = number(value(args, ++i, a), a, 0, 1);
                case "--shoots" -> shoots = number(value(args, ++i, a), a, 0, 1);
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
                        throw new IllegalArgumentException("Unknown option: " + a);
                    }
                    if (file != null) {
                        throw new IllegalArgumentException("Only one GEDCOM file can be given");
                    }
                    file = Path.of(a);
                }
            }
        }
        if (export != null && file == null) {
            throw new IllegalArgumentException("--export needs a GEDCOM file");
        }
        return new LaunchOptions(file, root, mode, generations, export, scale, width, height, portraits, spacing, marriages,
                compactFrom, lineStyle, coupleGap, fillBranches, thickness, lineWidth, marriageLine, boxes, sway,
                irregularity, collar, foliage, shoots, shading, bark, transparent, help);
    }

    private static String value(String[] args, int index, String option) {
        if (index >= args.length) {
            throw new IllegalArgumentException(option + " needs a value");
        }
        return args[index];
    }

    private static double number(String text, String option, double min, double max) {
        double v;
        try {
            v = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(option + " expects a number, not '" + text + "'");
        }
        if (v < min || v > max) {
            throw new IllegalArgumentException(option + " must be between " + fmt(min) + " and " + fmt(max));
        }
        return v;
    }

    private static String fmt(double d) {
        return d == Math.rint(d) && Math.abs(d) < 1e15 ? String.valueOf((long) d) : String.valueOf(d);
    }
}
