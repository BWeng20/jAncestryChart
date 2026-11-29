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
        assertEquals(0, o.opposite(), "nobody the other way: the roots");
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
    void parsesTheLight() {
        LaunchOptions defaults = LaunchOptions.parse(new String[0]);
        assertTrue(defaults.uniformLight());
        assertEquals(com.bw.jAncestryChart.layout.Growth.DEFAULT_LIGHT_FROM, defaults.lightFrom(), 1e-9);
        assertEquals(0.7, LaunchOptions.parse(new String[] {"--light", "0.7"}).lightFrom(), 1e-9);
        assertFalse(LaunchOptions.parse(new String[] {"--no-uniform-light"}).uniformLight());
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--light", "1.5"}));
    }

    @Test
    void parsesTheCrownWidth() {
        assertEquals(com.bw.jAncestryChart.layout.Growth.DEFAULT_CROWN_WIDTH,
                LaunchOptions.parse(new String[0]).crownWidth(), 1e-9);
        assertEquals(0.9, LaunchOptions.parse(new String[] {"--crown-width", "0.9"}).crownWidth(), 1e-9);
        assertEquals(0, LaunchOptions.parse(new String[0]).wind(), 1e-9, "no wind by default");
        assertEquals(0.7, LaunchOptions.parse(new String[] {"--wind", "0.7"}).wind(), 1e-9);
        assertThrows(IllegalArgumentException.class,
                () -> LaunchOptions.parse(new String[] {"--crown-width", "-0.1"}));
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
    void parsesTheFontsOfTheBoxes() {
        LaunchOptions defaults = LaunchOptions.parse(new String[0]);
        assertEquals(com.bw.jAncestryChart.render.TextFont.GIVEN, defaults.givenFont());
        assertEquals(com.bw.jAncestryChart.render.TextFont.SURNAME, defaults.surnameFont());
        assertEquals(com.bw.jAncestryChart.render.TextFont.DATES, defaults.datesFont());
        LaunchOptions o = LaunchOptions.parse(new String[] {"--surname-size", "18", "--surname-style", "bold-italic",
                "--given-style", "italic", "--dates-size", "9", "--dates-style", "BOLD"});
        assertEquals(new com.bw.jAncestryChart.render.TextFont(18,
                com.bw.jAncestryChart.render.FontStyle.BOLD_ITALIC), o.surnameFont());
        assertEquals(com.bw.jAncestryChart.render.FontStyle.ITALIC, o.givenFont().style());
        assertEquals(11, o.givenFont().size(), 1e-9);
        assertEquals(new com.bw.jAncestryChart.render.TextFont(9, com.bw.jAncestryChart.render.FontStyle.BOLD),
                o.datesFont());
        assertEquals(com.bw.jAncestryChart.render.FontStyle.NORMAL,
                LaunchOptions.parse(new String[] {"--given-style", "plain"}).givenFont().style());
        assertThrows(IllegalArgumentException.class,
                () -> LaunchOptions.parse(new String[] {"--given-style", "fat"}));
        assertThrows(IllegalArgumentException.class,
                () -> LaunchOptions.parse(new String[] {"--dates-size", "40"}));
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
    void theCornerRadiusCanBeSet() {
        assertEquals(11, LaunchOptions.parse(new String[0]).cornerRadius());
        assertEquals(0, LaunchOptions.parse(new String[] {"--corner-radius", "0"}).cornerRadius());
        assertEquals("4.0", LaunchOptions.parse(new String[] {"--corner-radius", "4"}).settings().get("cornerRadius"));
        assertThrows(IllegalArgumentException.class,
                () -> LaunchOptions.parse(new String[] {"--corner-radius", "31"}));
    }

    @Test
    void thePortraitInsetCanBeSet() {
        assertEquals(8, LaunchOptions.parse(new String[0]).portraitInset());
        assertEquals(20, LaunchOptions.parse(new String[] {"--portrait-inset", "20"}).portraitInset());
        assertEquals("20.0", LaunchOptions.parse(new String[] {"--portrait-inset", "20"}).settings().get("portraitInset"));
        assertThrows(IllegalArgumentException.class,
                () -> LaunchOptions.parse(new String[] {"--portrait-inset", "50"}));
    }

    @Test
    void theTreeAndTheBoxesInTwoFiles() {
        assertFalse(LaunchOptions.parse(new String[0]).layers());
        assertTrue(LaunchOptions.parse(new String[] {"--layers"}).layers());
        assertEquals("true", LaunchOptions.parse(new String[] {"--layers"}).settings().get("layers"),
                "kept as a setting, like the transparent background");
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
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--opposite", "-1"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"a.ged", "b.ged"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--export", "x.png"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--mode", "sideways"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--spacing", "0.1"}));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse(new String[] {"--lines", "wavy"}));
    }

    @Test
    void settingsAreKeptByName() {
        LaunchOptions o = LaunchOptions.parse(new String[]{"x.ged", "--root", "I5", "--generations", "6",
                "--opposite", "2", "--lines", "trunk", "--given-size", "12.5", "--wind", "0.3", "--export", "x.png"});
        assertEquals(2, o.opposite());
        java.util.Map<String, String> text = o.settings();
        assertEquals("6", text.get("generations"));
        assertEquals("2", text.get("opposite"), "kept with the project");
        assertEquals("TRUNK", text.get("lineStyle"));
        assertEquals("12.5", text.get("givenSize"));
        assertFalse(text.containsKey("file"), "not a setting");
        assertFalse(text.containsKey("root"));
        assertFalse(text.containsKey("export"));
        LaunchOptions back = LaunchOptions.DEFAULTS.withSettings(text::get, (n, t) -> {
            throw new AssertionError(n);
        });
        assertEquals(text, back.settings());
        assertEquals(null, back.file(), "only settings are taken");
    }

    @Test
    void settingsThatCannotBeReadKeepTheirValue() {
        java.util.List<String> ignored = new java.util.ArrayList<>();
        LaunchOptions o = LaunchOptions.DEFAULTS.withSettings(java.util.Map.of("generations", "many",
                "lineStyle", "SPIRAL", "fillBranches", "maybe", "spacing", "NaN", "thickness", "2")::get,
                (n, t) -> ignored.add(n));
        assertEquals(LaunchOptions.DEFAULTS.generations(), o.generations());
        assertEquals(LaunchOptions.DEFAULTS.lineStyle(), o.lineStyle());
        assertEquals(LaunchOptions.DEFAULTS.fillBranches(), o.fillBranches());
        assertEquals(LaunchOptions.DEFAULTS.spacing(), o.spacing());
        assertEquals(2, o.thickness());
        assertEquals(java.util.Set.of("generations", "lineStyle", "fillBranches", "spacing"),
                java.util.Set.copyOf(ignored));
    }
}
