package com.bw.jAncestryChart.project;

import com.bw.jAncestryChart.LaunchOptions;
import com.bw.jAncestryChart.layout.BoxSpacing;
import com.bw.jAncestryChart.layout.ChartShape;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.TreeMode;
import com.bw.jAncestryChart.model.FamilyTree;
import com.bw.jAncestryChart.model.MediaReference;
import com.bw.jAncestryChart.model.Person;
import com.bw.jAncestryChart.render.NameEmphasis;
import com.bw.jAncestryChart.render.PortraitCache;
import com.bw.jAncestryChart.render.PortraitLook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A project keeps everything, and projects of older versions stay readable. */
class ProjectFileTest {

    private static final String GEDCOM = String.join("\n",
            "0 HEAD", "1 GEDC", "2 VERS 7.0",
            "0 @I1@ INDI", "1 NAME Karl /Muster/", "1 SEX M",
            "0 @I2@ INDI", "1 NAME Anna /Beispiel/", "1 SEX F",
            "0 @I3@ INDI", "1 NAME Paul /Muster/", "1 SEX M", "1 OBJE @M1@",
            "0 @I4@ INDI", "1 NAME Erna /Muster/", "1 SEX F", "1 OBJE", "2 FILE pictures/erna.jpg",
            "0 @F1@ FAM", "1 HUSB @I1@", "1 WIFE @I2@", "1 CHIL @I3@", "1 CHIL @I4@",
            "0 @M1@ OBJE", "1 FILE paul.png", "2 FORM image/png", "1 FILE paul-letter.pdf",
            "0 TRLR", "");

    /** A folder with the GEDCOM file and its pictures; returns the GEDCOM file. */
    private static Path family(Path dir) throws IOException {
        Path gedcom = dir.resolve("muster.ged");
        Files.writeString(gedcom, GEDCOM, StandardCharsets.UTF_8);
        ImageIO.write(picture(40, 50, Color.ORANGE), "png", dir.resolve("paul.png").toFile());
        Files.createDirectories(dir.resolve("pictures"));
        ImageIO.write(picture(30, 30, Color.BLUE), "jpg", dir.resolve("pictures/erna.jpg").toFile());
        return gedcom;
    }

    private static BufferedImage picture(int w, int h, Color color) {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return image;
    }

    private static LaunchOptions settings(Map<String, String> values) {
        return LaunchOptions.DEFAULTS.withSettings(values::get, (n, t) -> {
            throw new AssertionError(n);
        });
    }

    @Test
    void thePicturesTheGedcomDataNamesAreFound(@TempDir Path dir) throws IOException {
        Source source = Source.read(family(dir));
        assertEquals("muster.ged", source.name());
        assertEquals(List.of("pictures/erna.jpg", "paul.png"), List.copyOf(source.media().keySet()),
                "only pictures, in the order of the file");
        assertEquals(dir.resolve("paul.png"), source.media().get("paul.png"));
        FamilyTree tree = source.tree();
        assertEquals(dir.resolve("paul.png"), tree.person("I3").orElseThrow().portrait().file());
    }

    @Test
    void everythingIsKept(@TempDir Path dir) throws IOException {
        Path gedcomFile = family(dir);
        Source source = Source.read(gedcomFile);
        LaunchOptions settings = settings(Map.of("mode", "DESCENDANTS", "generations", "5", "lineStyle", "TRUNK",
                "shape", "FAN", "givenSize", "13.5", "emphasis", "GIVEN", "wind", "0.4", "portraits", "false"));
        Rectangle2D part = new Rectangle2D.Double(0.125, 0.1, 0.75, 0.75);
        Path paul = source.media().get("paul.png");
        Project project = new Project(source, List.of("I4"), "I1", settings,
                List.of(new Project.Picture(paul, part)), new Project.View(0.75, 120.5, -40.25));
        Path file = dir.resolve("muster.jacp");
        ProjectFile.write(project, file);
        // the originals change or go: the project keeps its own copies
        Files.delete(dir.resolve("paul.png"));
        Files.writeString(gedcomFile, "0 HEAD\n0 TRLR\n");

        Project read = ProjectFile.read(file);
        assertEquals("muster.ged", read.source().name());
        assertNull(read.source().file());
        assertArrayEquals(GEDCOM.getBytes(StandardCharsets.UTF_8), read.source().gedcom(), "byte for byte");
        assertEquals(source.media().keySet(), read.source().media().keySet());
        Path copy = read.source().media().get("paul.png");
        assertNotEquals(paul, copy);
        assertEquals(40, ImageIO.read(copy.toFile()).getWidth());
        assertEquals(List.of("I4"), read.deleted());
        assertEquals("I1", read.root());
        assertEquals(settings.settings(), read.settings().settings());
        assertEquals(TreeMode.DESCENDANTS, read.settings().mode());
        assertEquals(new Project.View(0.75, 120.5, -40.25), read.view());
        assertEquals(List.of(new Project.Picture(copy, part)), read.pictures());

        FamilyTree tree = read.tree();
        assertTrue(tree.person("I4").isEmpty(), "removed again");
        assertEquals(3, tree.persons().size());
        MediaReference ref = tree.person("I3").orElseThrow().portrait();
        assertEquals(copy, ref.file());
        PortraitCache cache = new PortraitCache();
        read.choosePictures(tree, cache);
        assertTrue(cache.isChosen(ref));
        assertEquals(part, cache.part(ref));
    }

    @Test
    void theLooksOfPicturesAreKept(@TempDir Path dir) throws IOException {
        Source source = Source.read(family(dir));
        Path paul = source.media().get("paul.png");
        Rectangle2D part = new Rectangle2D.Double(0.125, 0.1, 0.75, 0.75);
        PortraitLook sepia = new PortraitLook(true, PortraitLook.Tone.SEPIA, 0.35);
        Path file = dir.resolve("looks.jacp");
        ProjectFile.write(new Project(source, List.of(), null, LaunchOptions.DEFAULTS,
                List.of(new Project.Picture(paul, part, sepia)), null), file);
        Project read = ProjectFile.read(file);
        Path copy = read.source().media().get("paul.png");
        assertEquals(List.of(new Project.Picture(copy, part, sepia)), read.pictures());

        // a look without a part chosen: the automatic part
        PortraitLook grey = PortraitLook.PLAIN.withTone(PortraitLook.Tone.BLACK_AND_WHITE, PortraitLook.SEPIA);
        ProjectFile.write(new Project(source, List.of(), null, LaunchOptions.DEFAULTS,
                List.of(new Project.Picture(paul, null, grey)), null), file);
        read = ProjectFile.read(file);
        copy = read.source().media().get("paul.png");
        assertEquals(List.of(new Project.Picture(copy, null, grey)), read.pictures());
        MediaReference ref = read.tree().person("I3").orElseThrow().portrait();
        PortraitCache cache = new PortraitCache();
        read.choosePictures(read.tree(), cache);
        assertEquals(grey, cache.look(ref));
        assertEquals(List.of(new Project.Picture(copy, null, grey)), Project.pictures(cache));
    }

    @Test
    void theDistancesOfSingleBoxesAreKept(@TempDir Path dir) throws IOException {
        Source source = Source.read(family(dir));
        Map<String, BoxSpacing> spacings = Map.of("I3", new BoxSpacing(0, 12, 30), "I1", new BoxSpacing(20, 9, 9));
        Path file = dir.resolve("spacing.jacp");
        ProjectFile.write(new Project(source, List.of(), null, LaunchOptions.DEFAULTS, List.of(), null, spacings), file);
        assertEquals(spacings, ProjectFile.read(file).spacings());
        // none chosen: none kept
        ProjectFile.write(new Project(source, List.of(), null, LaunchOptions.DEFAULTS, List.of(), null), file);
        assertTrue(ProjectFile.read(file).spacings().isEmpty());
    }

    @Test
    void savingAgainKeepsItAll(@TempDir Path dir) throws IOException {
        Source source = Source.read(family(dir));
        Path first = dir.resolve("first.jacp");
        ProjectFile.write(new Project(source, List.of(), null, LaunchOptions.DEFAULTS, List.of(), null), first);
        Project read = ProjectFile.read(first);
        Path second = dir.resolve("second.jacp");
        ProjectFile.write(read, second);
        Project again = ProjectFile.read(second);
        assertArrayEquals(source.gedcom(), again.source().gedcom());
        assertEquals(source.media().keySet(), again.source().media().keySet());
        assertNull(again.root());
        assertNull(again.view());
        assertEquals(LaunchOptions.DEFAULTS.settings(), again.settings().settings());
        // and once more over the same file
        ProjectFile.write(again, second);
        assertEquals(4, ProjectFile.read(second).tree().persons().size());
    }

    @Test
    void aProjectOfFormat1IsStillRead() throws IOException, URISyntaxException {
        // written by the first version of the format; it must stay readable by every later version
        Path file = Path.of(getClass().getResource("/projects/format-1.jacp").toURI());
        Project project = ProjectFile.read(file);
        assertEquals("muster.ged", project.source().name());
        assertEquals("I3", project.root());
        assertEquals(List.of("I4"), project.deleted());
        LaunchOptions s = project.settings();
        assertEquals(TreeMode.ANCESTORS, s.mode());
        assertEquals(5, s.generations());
        assertEquals(LineStyle.TRUNK, s.lineStyle());
        assertEquals(ChartShape.FAN, s.shape());
        assertEquals(13.5, s.givenSize());
        assertEquals(NameEmphasis.GIVEN, s.emphasis());
        assertEquals(0.4, s.wind());
        assertEquals(new Project.View(0.75, 120.5, -40.25), project.view());

        FamilyTree tree = project.tree();
        assertEquals(List.of("I1", "I2", "I3", "I5"), tree.persons().stream().map(Person::id).toList());
        MediaReference paul = tree.person("I3").orElseThrow().portrait();
        assertEquals(50, PortraitCache.picture(paul).getHeight());
        assertEquals(1, project.pictures().size());
        assertEquals(new Rectangle2D.Double(0.125, 0.1, 0.75, 0.75), project.pictures().get(0).part());
        assertTrue(project.pictures().get(0).file().equals(paul.file()));
    }

    /** A project written by hand: {@code manifest} as the manifest, with the GEDCOM data. */
    private static Path handMade(Path dir, String manifest) throws IOException {
        Path file = dir.resolve("hand.jacp");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("project.properties"));
            zip.write(manifest.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("family.ged"));
            zip.write(GEDCOM.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return file;
    }

    @Test
    void whatAnotherVersionWroteDifferentlyIsLeftOut(@TempDir Path dir) throws IOException {
        // a later format that older programs can still read, with things they do not know, and wrong values
        Project project = ProjectFile.read(handMade(dir, String.join("\n",
                "format=7", "requires=1", "something.new=42", "setting.futureSetting=yes",
                "setting.generations=lots", "setting.lineStyle=SPIRAL", "setting.spacing=1.5",
                "picture.0.entry=media/gone.png", "picture.0.part=0,0,1,1", "view.scale=x", "deleted=I2, ,I9")));
        assertEquals(LaunchOptions.DEFAULTS.generations(), project.settings().generations());
        assertEquals(LaunchOptions.DEFAULTS.lineStyle(), project.settings().lineStyle());
        assertEquals(1.5, project.settings().spacing());
        assertTrue(project.pictures().isEmpty());
        assertNull(project.view());
        assertNull(project.root());
        assertEquals(List.of("I2", "I9"), project.deleted());
        assertEquals(3, project.tree().persons().size(), "someone not there is not removed");
        // the pictures are not in this project: the files on disk are not used
        assertNull(project.tree().person("I3").orElseThrow().portrait());
    }

    @Test
    void aProjectThatNeedsANewerVersionIsRefused(@TempDir Path dir) throws IOException {
        Path file = handMade(dir, "format=2\nrequires=2\n");
        IOException e = assertThrows(IOException.class, () -> ProjectFile.read(file));
        assertTrue(e.getMessage().contains("newer"), e.getMessage());
    }

    @Test
    void otherFilesAreNoProjects(@TempDir Path dir) throws IOException {
        Path gedcom = family(dir);
        assertFalse(ProjectFile.isProject(gedcom));
        Path renamed = Files.copy(gedcom, dir.resolve("muster.jacp"));
        assertTrue(ProjectFile.isProject(renamed), "by its name");
        IOException e = assertThrows(IOException.class, () -> ProjectFile.read(renamed));
        assertTrue(e.getMessage().contains("not a jAncestryChart project"), e.getMessage());
        Path zip = dir.resolve("other.zip");
        try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("readme.txt"));
            z.closeEntry();
        }
        assertTrue(ProjectFile.isProject(zip), "by its content");
        assertThrows(IOException.class, () -> ProjectFile.read(zip));
    }
}
