package com.bw.jAncestryChart.render;

import com.bw.jAncestryChart.TestData;
import com.bw.jAncestryChart.layout.BranchNode;
import com.bw.jAncestryChart.layout.GenerationLayout;
import com.bw.jAncestryChart.layout.TreeBuilder;
import com.bw.jAncestryChart.layout.TreeLayout;
import com.bw.jAncestryChart.layout.TreeMode;
import org.junit.jupiter.api.Test;

import java.awt.Font;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The size and style of the given names, the surname and the dates in the boxes. */
class BoxFontsTest {

    private static int differing(BufferedImage a, BufferedImage b) {
        int n = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                n += a.getRGB(x, y) != b.getRGB(x, y) ? 1 : 0;
            }
        }
        return n;
    }

    @Test
    void theUsualFontsAreThoseOfBefore() {
        TreeRenderer.Options o = TreeRenderer.Options.defaults();
        assertEquals(TextFont.GIVEN, o.given());
        assertEquals(TextFont.SURNAME, o.surname());
        assertEquals(TextFont.DATES, o.dates());
        assertEquals(new TextFont(11, FontStyle.NORMAL), TextFont.GIVEN);
        assertEquals(new TextFont(15, FontStyle.BOLD), TextFont.SURNAME);
        assertEquals(new TextFont(10.5, FontStyle.NORMAL), TextFont.DATES);
        assertEquals(o, o.withFonts(TextFont.GIVEN, TextFont.SURNAME, TextFont.DATES));
        // the other settings keep the fonts
        TextFont large = new TextFont(20, FontStyle.ITALIC);
        TreeRenderer.Options set = o.withFonts(large, large, large);
        assertEquals(large, set.withMarriageLine(3).withSurface(0.2, 0.2).withTransparentBackground(true)
                .withNameEmphasis(NameEmphasis.GIVEN).surname());
    }

    @Test
    void sizeAndStyleChangeTheBoxes() {
        BranchNode root = new TreeBuilder().build(TestData.fullPedigree(2).person("I1").orElseThrow(),
                TreeMode.ANCESTORS, 2);
        TreeLayout layout = new GenerationLayout(GenerationLayout.Settings.defaults()).layout(root, TreeMode.ANCESTORS);
        TreeRenderer renderer = new TreeRenderer(new PortraitCache());
        TreeRenderer.Options usual = TreeRenderer.Options.defaults();
        BufferedImage before = renderer.renderImage(layout, 1, usual);
        for (TreeRenderer.Options other : new TreeRenderer.Options[] {
                usual.withFonts(TextFont.GIVEN, new TextFont(18, FontStyle.BOLD), TextFont.DATES),
                usual.withFonts(TextFont.GIVEN, new TextFont(15, FontStyle.ITALIC), TextFont.DATES),
                usual.withFonts(new TextFont(11, FontStyle.BOLD), TextFont.SURNAME, TextFont.DATES),
                usual.withFonts(TextFont.GIVEN, TextFont.SURNAME, new TextFont(13, FontStyle.NORMAL))}) {
            assertTrue(differing(before, renderer.renderImage(layout, 1, other)) > 100, other.toString());
        }
    }

    @Test
    void theLinesStandWhereTheyStoodAndTextTooLargeForItsBoxIsMadeSmaller() {
        double h = 58;
        double top = -h / 2;
        Font given = TextFont.GIVEN.of(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        Font surname = TextFont.SURNAME.of(new Font(Font.SERIF, Font.PLAIN, 12));
        Font dates = TextFont.DATES.of(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        double[] usual = TreeRenderer.lines(top, h, given, surname, dates);
        assertEquals(1, usual[3], 1e-9, "the usual fonts fit");
        // the baselines stood at 18, 35 and 50 below the top of the box
        assertEquals(18, usual[0] - top, 1.5);
        assertEquals(35, usual[1] - top, 1.5);
        assertEquals(50, usual[2] - top, 1.5);

        Font huge = new Font(Font.SERIF, Font.BOLD, 30);
        double[] large = TreeRenderer.lines(top, h, huge, huge, huge);
        double fit = large[3];
        assertTrue(fit < 1, "made smaller");
        assertTrue(large[0] - 0.75 * 30 * fit >= top, "the first line within the box");
        assertTrue(large[2] + 0.25 * 30 * fit <= top + h, "the last line within the box");
        assertTrue(large[0] < large[1] && large[1] < large[2], "in their order");
    }
}
