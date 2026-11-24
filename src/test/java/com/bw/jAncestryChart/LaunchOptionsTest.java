package com.bw.jAncestryChart;

import com.bw.jAncestryChart.layout.ChartShape;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.TreeMode;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaunchOptionsTest {

    @Test
    void defaults() {
        LaunchOptions o = LaunchOptions.parse(new String[0]);
        assertNull(o.file());
        assertEquals(TreeMode.ANCESTORS, o.mode());
        assertEquals(8, o.generations());
        assertTrue(o.portraits());
        assertEquals(1, o.spacing());
        assertTrue(o.marriages());
        assertEquals(4, o.compactFrom());
        assertEquals(LineStyle.STRAIGHT, o.lineStyle());
        assertEquals(12, o.coupleGap());
        assertFalse(o.help());
    }

    @Test
    void parsesEverything() {
        LaunchOptions o = LaunchOptions.parse(new String[] {"family.ged", "--root", "Anna Becker", "--mode", "desc",
            "--generations", "4", "--export", "out.png", "--scale", "1.5", "--no-portraits", "--spacing", "1.5",
            "--no-marriages", "--compact-from", "3", "--bent-lines", "--couple-gap", "20"});
        assertEquals(Path.of("family.ged"), o.file());
        assertEquals("Anna Becker", o.root());
        assertEquals(TreeMode.DESCENDANTS, o.mode());
        assertEquals(4, o.generations());
        assertEquals(Path.of("out.png"), o.export());
        assertEquals(1.5, o.scale());
        assertFalse(o.portraits());
        assertEquals(1.5, o.spacing());
        assertFalse(o.marriages());
        assertEquals(3, o.compactFrom());
        assertEquals(LineStyle.BENT, o.lineStyle());
        assertEquals(20, o.coupleGap());
    }

    @Test
    void parsesLanguage() {
        assertNull(LaunchOptions.parse(new String[0]).language(), "the system's language");
        assertEquals(java.util.Locale.GERMAN, LaunchOptions.parse(new String[] {"--lang", "de"}).language());
        assertEquals(java.util.Locale.ENGLISH, LaunchOptions.parse(new String[] {"--lang", "EN"}).language());
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--lang", "xx"}));
    }

    @Test
    void parsesTheNumberAndTheLengthOfTheShootsApart() {
        LaunchOptions o = LaunchOptions.parse(new String[] {"--shoots", "0.8", "--shoot-length", "0.2"});
        assertEquals(0.8, o.shoots(), 1e-9);
        assertEquals(0.2, o.shootLength(), 1e-9);
        assertEquals(com.bw.jAncestryChart.layout.Growth.DEFAULT_SHOOT_LENGTH,
                LaunchOptions.parse(new String[0]).shootLength(), 1e-9);
        assertThrows(IllegalArgumentException.class,
                () -> LaunchOptions.parse(new String[] {"--shoot-length", "2"}));
    }

    @Test
    void parsesTheWidthAndTheLengthOfTheRoots() {
        LaunchOptions o = LaunchOptions.parse(new String[] {"--root-width", "0.9", "--root-length", "0"});
        assertEquals(0.9, o.rootWidth(), 1e-9);
        assertEquals(0, o.rootLength(), 1e-9);
        LaunchOptions defaults = LaunchOptions.parse(new String[0]);
        assertEquals(com.bw.jAncestryChart.layout.Growth.DEFAULT_ROOT_WIDTH, defaults.rootWidth(), 1e-9);
        assertEquals(com.bw.jAncestryChart.layout.Growth.DEFAULT_ROOT_LENGTH, defaults.rootLength(), 1e-9);
        assertThrows(IllegalArgumentException.class,
                () -> LaunchOptions.parse(new String[] {"--root-length", "-1"}));
    }

    @Test
    void parsesSealStyle() {
        assertEquals(com.bw.jAncestryChart.layout.SealStyle.TWO_LINES,
                LaunchOptions.parse(new String[0]).seal(), "the date below the rings by default");
        assertEquals(com.bw.jAncestryChart.layout.SealStyle.ONE_LINE,
                LaunchOptions.parse(new String[] {"--seal", "one-line"}).seal());
        assertEquals(com.bw.jAncestryChart.layout.SealStyle.TWO_LINES,
                LaunchOptions.parse(new String[] {"--seal", "two"}).seal());
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--seal", "x"}));
    }

    @Test
    void parsesNameEmphasis() {
        assertEquals(com.bw.jAncestryChart.render.NameEmphasis.SURNAME,
                LaunchOptions.parse(new String[0]).emphasis(), "the surnames by default");
        assertEquals(com.bw.jAncestryChart.render.NameEmphasis.GIVEN,
                LaunchOptions.parse(new String[] {"--emphasis", "given"}).emphasis());
        assertEquals(com.bw.jAncestryChart.render.NameEmphasis.SURNAME,
                LaunchOptions.parse(new String[] {"--emphasis", "Surname"}).emphasis());
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--emphasis", "x"}));
    }

    @Test
    void parsesLineStyles() {
        assertEquals(LineStyle.STRAIGHT, LaunchOptions.parse(new String[] {"--lines", "straight"}).lineStyle());
        assertEquals(LineStyle.BENT, LaunchOptions.parse(new String[] {"--lines", "bent"}).lineStyle());
        assertEquals(LineStyle.CURVED, LaunchOptions.parse(new String[] {"--lines", "Curved"}).lineStyle());
        assertEquals(LineStyle.CURVED, LaunchOptions.parse(new String[] {"--curved-lines"}).lineStyle());
        assertEquals(LineStyle.TRUNK, LaunchOptions.parse(new String[] {"--lines", "trunk"}).lineStyle());
        assertThrows(IllegalArgumentException.class,
                () -> LaunchOptions.parse(new String[] {"--lines", "organic"}), "the organic style is gone");
    }

    @Test
    void branchFillCanBeSwitchedOff() {
        assertTrue(LaunchOptions.parse(new String[0]).fillBranches());
        assertFalse(LaunchOptions.parse(new String[] {"--no-fill"}).fillBranches());
    }

    @Test
    void transparentBackground() {
        assertFalse(LaunchOptions.parse(new String[0]).transparent());
        assertTrue(LaunchOptions.parse(new String[] {"--transparent"}).transparent());
    }

    @Test
    void boxesCanBeSwitchedOff() {
        assertTrue(LaunchOptions.parse(new String[0]).boxes());
        assertFalse(LaunchOptions.parse(new String[] {"--no-boxes"}).boxes());
    }

    @Test
    void parsesGrowthAndSurface() {
        LaunchOptions defaults = LaunchOptions.parse(new String[0]);
        assertEquals(com.bw.jAncestryChart.layout.Growth.DEFAULT_SWAY, defaults.sway());
        assertEquals(com.bw.jAncestryChart.render.TreeRenderer.Options.DEFAULT_SHADING, defaults.shading());
        LaunchOptions o = LaunchOptions.parse(new String[] {"--sway", "0.1", "--irregularity", "0.2", "--collar",
            "0.3", "--shading", "0.4", "--bark", "0.5"});
        assertEquals(0.1, o.sway());
        assertEquals(0.2, o.irregularity());
        assertEquals(0.3, o.collar());
        assertEquals(0.4, o.shading());
        assertEquals(0.5, o.bark());
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--sway", "2"}));
    }

    @Test
    void parsesLayout() {
        assertEquals(ChartShape.STANDARD, LaunchOptions.parse(new String[0]).shape());
        assertEquals(ChartShape.FAN, LaunchOptions.parse(new String[] {"--layout", "fan"}).shape());
        assertEquals(ChartShape.STANDARD, LaunchOptions.parse(new String[] {"--layout", "standard"}).shape());
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--layout", "round"}));
    }

    @Test
    void parsesLineWidth() {
        assertEquals(1.5, LaunchOptions.parse(new String[0]).lineWidth());
        assertEquals(3, LaunchOptions.parse(new String[] {"--line-width", "3"}).lineWidth());
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--line-width", "20"}));
    }

    @Test
    void parsesMarriageLine() {
        assertEquals(1.6, LaunchOptions.parse(new String[0]).marriageLine());
        assertEquals(4, LaunchOptions.parse(new String[] {"--marriage-line", "4"}).marriageLine());
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--marriage-line", "0"}));
    }

    @Test
    void parsesThickness() {
        assertEquals(1, LaunchOptions.parse(new String[0]).thickness());
        assertEquals(2.5, LaunchOptions.parse(new String[] {"--thickness", "2.5"}).thickness());
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--thickness", "9"}));
    }

    @Test
    void rejectsBadInput() {
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--bogus"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--root"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--organic", "0.5"}),
                "the tree options are gone");
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--generations", "x"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"a.ged", "b.ged"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--export", "x.png"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--mode", "sideways"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--spacing", "0.1"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--lines", "wavy"}));
    }
}
