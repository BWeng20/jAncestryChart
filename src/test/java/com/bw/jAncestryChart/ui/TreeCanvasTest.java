package com.bw.jAncestryChart.ui;

import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.TreeBuilder;
import com.bw.jAncestryChart.layout.TreeLayout;
import com.bw.jAncestryChart.layout.TreeMode;
import com.bw.jAncestryChart.model.FamilyTree;
import com.bw.jAncestryChart.render.PortraitCache;
import com.bw.jAncestryChart.render.TreeRenderer;
import org.junit.jupiter.api.Test;

import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class TreeCanvasTest {

    private static final FamilyTree TREE = TestData.fullPedigree(4);

    private static TreeLayout layout(String rootId, GenerationLayout.Settings settings) {
        BranchNode root = new TreeBuilder().build(TREE.person(rootId).orElseThrow(), TreeMode.ANCESTORS, 4);
        return new GenerationLayout(settings).layout(root, TreeMode.ANCESTORS);
    }

    private static TreeCanvas canvas() {
        TreeCanvas canvas = new TreeCanvas(new TreeRenderer(new PortraitCache()));
        canvas.setSize(800, 600);
        return canvas;
    }

    private static Point2D onScreen(TreeCanvas canvas, TreeLayout layout) {
        return canvas.viewTransform().transform(layout.root().center(), null);
    }

    @Test
    void changedSettingsKeepTheUsersZoomAndTheRootInPlace() {
        GenerationLayout.Settings trunk = GenerationLayout.Settings.defaults().withLineStyle(LineStyle.TRUNK);
        TreeLayout before = layout("I1", trunk);
        TreeLayout after = layout("I1", trunk.withThickness(3).withSpacing(2));
        TreeCanvas canvas = canvas();
        canvas.showLayout(before);
        canvas.zoomCentered(3);
        double scale = canvas.viewTransform().getScaleX();
        Point2D rootBefore = onScreen(canvas, before);

        canvas.showLayout(after, true);

        assertEquals(scale, canvas.viewTransform().getScaleX(), 1e-9, "the zoom stays");
        Point2D rootAfter = onScreen(canvas, after);
        assertEquals(rootBefore.getX(), rootAfter.getX(), 1e-6, "the root person stays in place");
        assertEquals(rootBefore.getY(), rootAfter.getY(), 1e-6);
    }

    @Test
    void anUntouchedViewIsFittedAgain() {
        GenerationLayout.Settings settings = GenerationLayout.Settings.defaults();
        TreeCanvas canvas = canvas();
        canvas.showLayout(layout("I1", settings));
        AffineTransform fittedBefore = canvas.viewTransform();
        TreeLayout wider = layout("I1", settings.withSpacing(3));
        canvas.showLayout(wider, true);
        AffineTransform fittedAfter = canvas.viewTransform();
        assertNotEquals(fittedBefore.getScaleX(), fittedAfter.getScaleX(), "the wider chart is fitted again");
        canvas.fit();
        assertEquals(canvas.viewTransform(), fittedAfter, "it is exactly the fitted view");
    }

    @Test
    void aNewChartIsFitted() {
        GenerationLayout.Settings settings = GenerationLayout.Settings.defaults();
        TreeCanvas canvas = canvas();
        canvas.showLayout(layout("I1", settings));
        canvas.zoomCentered(3);
        canvas.showLayout(layout("I1", settings), false);
        AffineTransform shown = canvas.viewTransform();
        canvas.fit();
        assertEquals(canvas.viewTransform(), shown, "fitted, the zoom is gone");

        canvas.zoomCentered(3);
        canvas.showLayout(layout("I2", settings), true);         // another root person
        shown = canvas.viewTransform();
        canvas.fit();
        assertEquals(canvas.viewTransform(), shown, "another root person: fitted even when keeping was asked");
    }
}
