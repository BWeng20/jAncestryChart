package com.bw.jAncestryChart;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.gedcom.GedcomException;
import com.bw.jAncestryChart.gedcom.GedcomReader;
import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.Growth;
import com.bw.jAncestryChart.layout.TreeBuilder;
import com.bw.jAncestryChart.layout.TreeLayout;
import com.bw.jAncestryChart.model.FamilyTree;
import com.bw.jAncestryChart.model.GedcomModelBuilder;
import com.bw.jAncestryChart.model.Person;
import com.bw.jAncestryChart.render.PortraitCache;
import com.bw.jAncestryChart.render.TreeExporter;
import com.bw.jAncestryChart.render.TreeRenderer;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;

/** {@code --export}: renders a chart to PNG without opening a window. */
final class CommandLineExport {

    private CommandLineExport() {
    }

    static int run(LaunchOptions options) {
        try {
            FamilyTree tree = new GedcomModelBuilder().build(new GedcomReader().read(options.file()));
            List<String> warnings = tree.warnings();
            warnings.stream().limit(20).forEach(w -> System.err.println(tr("cli.warning", w)));
            if (warnings.size() > 20) {
                System.err.println(tr("cli.moreWarnings", warnings.size() - 20));
            }
            Person root = options.root() == null ? tree.suggestRoot() : tree.findPerson(options.root()).orElse(null);
            if (root == null) {
                System.err.println(tr("cli.error", options.root() == null
                        ? tr("error.noPeople")
                        : tr("cli.noMatch", options.root())));
                return 1;
            }
            BranchNode nodes = new TreeBuilder().build(root, options.mode(), options.generations());
            GenerationLayout.Settings settings = new GenerationLayout.Settings(options.portraits(),
                    options.marriages(), options.spacing(), options.compactFrom(), options.lineStyle(),
                    options.coupleGap(), options.thickness(), options.lineWidth(),
                    new Growth(options.sway(), options.irregularity(), options.collar(), options.foliage(),
                options.shoots(), options.shootLength(),
                options.rootWidth(), options.rootLength()), options.shape(), options.seal());
            TreeLayout layout = new GenerationLayout(settings).layout(nodes, options.mode());
            double scale = TreeExporter.scaleFor(layout, options.width(), options.height(), options.scale());
            if (scale > TreeRenderer.maxScale(layout)) {
                Dimension wanted = TreeRenderer.imageSize(layout, scale);
                Dimension possible = TreeRenderer.imageSize(layout, TreeRenderer.maxScale(layout));
                System.err.println(tr("cli.warning", tr("cli.tooLarge", wanted.width, wanted.height,
                        possible.width, possible.height, Math.round(TreeRenderer.MAX_PIXELS / 1e6),
                        Math.round(TreeRenderer.MAX_SIDE))));
            }
            BufferedImage image = TreeExporter.writePng(layout, new PortraitCache(), scale,
                    new TreeRenderer.Options(options.portraits(), options.fillBranches(), options.boxes(),
                            options.shading(), options.bark(), options.marriageLine(), options.transparent(),
                            options.emphasis()),
                    options.export());
            System.out.println(tr("cli.wrote", options.export(), image.getWidth(), image.getHeight(), layout.title(),
                    layout.personCount(), layout.maxGeneration() + 1));
            return 0;
        } catch (IOException | GedcomException e) {
            System.err.println(tr("cli.error", e.getMessage()));
            return 1;
        }
    }
}
