package com.bw.jAncestryChart;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.gedcom.GedcomException;
import com.bw.jAncestryChart.gedcom.GedcomReader;
import com.bw.jAncestryChart.layout.BoxSpacing;
import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.Growth;
import com.bw.jAncestryChart.layout.TreeBuilder;
import com.bw.jAncestryChart.layout.TreeLayout;
import com.bw.jAncestryChart.model.FamilyTree;
import com.bw.jAncestryChart.model.GedcomModelBuilder;
import com.bw.jAncestryChart.model.Person;
import com.bw.jAncestryChart.project.Project;
import com.bw.jAncestryChart.project.ProjectFile;
import com.bw.jAncestryChart.render.PortraitCache;
import com.bw.jAncestryChart.render.TreeExporter;
import com.bw.jAncestryChart.render.TreeRenderer;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * {@code --export}: renders a chart to PNG (with {@code --layers}: to two, the tree and the boxes) without opening a
 * window. A project is drawn as it was saved (its people,
 * pictures, settings and person); options given on the command line win over its settings.
 */
final class CommandLineExport {

    private CommandLineExport() {
    }

    /** @param args the command line {@code options} were read from (read again over a project's settings) */
    static int run(LaunchOptions options, String[] args) {
        try {
            FamilyTree tree;
            PortraitCache portraits = new PortraitCache();
            String projectRoot = null;
            Map<String, BoxSpacing> spacings = Map.of();
            if (ProjectFile.isProject(options.file())) {
                Project project = ProjectFile.read(options.file());
                options = LaunchOptions.parse(args, project.settings());
                tree = project.tree();
                project.choosePictures(tree, portraits);
                projectRoot = project.root();
                spacings = project.spacings();
            } else {
                tree = new GedcomModelBuilder().build(new GedcomReader().read(options.file()));
            }
            List<String> warnings = tree.warnings();
            warnings.stream().limit(20).forEach(w -> System.err.println(tr("cli.warning", w)));
            if (warnings.size() > 20) {
                System.err.println(tr("cli.moreWarnings", warnings.size() - 20));
            }
            Person root = options.root() != null ? tree.findPerson(options.root()).orElse(null)
                    : projectRoot != null ? tree.person(projectRoot).orElseGet(tree::suggestRoot) : tree.suggestRoot();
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
                options.rootWidth(), options.rootLength(), options.density(), options.fillCrowns(), options.uniformLight(), options.lightFrom(),
                options.crownWidth(), options.wind()),
                options.shape(), options.seal(), options.portraitInset());
            BranchNode opposite = new TreeBuilder().buildOpposite(root, options.mode(), options.opposite());
            TreeRenderer.Options renderOptions = new TreeRenderer.Options(options.portraits(),
                    options.fillBranches(), options.boxes(), options.shading(), options.bark(), options.marriageLine(),
                    options.transparent(), options.emphasis())
                    .withFonts(options.givenFont(), options.surnameFont(), options.datesFont())
                    .withCornerRadius(options.cornerRadius());
            Map<String, BoxSpacing> own = spacings;
            TreeLayout layout = new GenerationLayout(settings).withTextWidth(TreeRenderer.textWidth(renderOptions))
                    .withBoxSpacings(p -> own.get(p.id())).layout(nodes, options.mode(), opposite);
            double scale = TreeExporter.scaleFor(layout, options.width(), options.height(), options.scale());
            if (scale > TreeRenderer.maxScale(layout)) {
                Dimension wanted = TreeRenderer.imageSize(layout, scale);
                Dimension possible = TreeRenderer.imageSize(layout, TreeRenderer.maxScale(layout));
                System.err.println(tr("cli.warning", tr("cli.tooLarge", wanted.width, wanted.height,
                        possible.width, possible.height, Math.round(TreeRenderer.MAX_PIXELS / 1e6),
                        Math.round(TreeRenderer.MAX_SIDE))));
            }
            // --layers: the tree and the boxes in two files beside the one given
            BufferedImage image = options.layers()
                    ? TreeExporter.writeLayers(layout, portraits, scale, renderOptions, options.export())
                    : TreeExporter.writePng(layout, portraits, scale, renderOptions, options.export());
            String written = options.layers() ? TreeExporter.treeFile(options.export()) + ", "
                    + TreeExporter.boxesFile(options.export()) : options.export().toString();
            System.out.println(tr("cli.wrote", written, image.getWidth(), image.getHeight(), layout.title(),
                    layout.personCount(), layout.generationCount()));
            return 0;
        } catch (IOException | GedcomException e) {
            System.err.println(tr("cli.error", e.getMessage()));
            return 1;
        }
    }
}
