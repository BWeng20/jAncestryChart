package com.bw.jAncestryChart.project;

import com.bw.jAncestryChart.gedcom.GedcomDocument;
import com.bw.jAncestryChart.gedcom.GedcomReader;
import com.bw.jAncestryChart.model.FamilyTree;
import com.bw.jAncestryChart.model.GedcomModelBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Where the people of a chart come from: the GEDCOM data as it was read (kept unchanged, all of it, also what the
 * charts do not show), and the picture files its media entries name. The pictures are found once; the tree is built
 * with exactly these files, so a project shows its own copies even where the original files still exist.
 */
public final class Source {

    private final String name;
    private final Path file;
    private final byte[] gedcom;
    private final Map<String, Path> media;
    /** The data parsed when it was read, used once for the tree. */
    private GedcomDocument parsed;

    /**
     * @param name   the name of the GEDCOM file (e.g. for the window title)
     * @param file   the GEDCOM file read, or {@code null} (read from a project)
     * @param gedcom the GEDCOM data
     * @param media  each picture's {@code FILE} entry with the file it is found in
     */
    public Source(String name, Path file, byte[] gedcom, Map<String, Path> media) {
        this.name = name;
        this.file = file;
        this.gedcom = gedcom.clone();
        this.media = Collections.unmodifiableMap(new LinkedHashMap<>(media));
    }

    /** Reads a GEDCOM file and finds the pictures it names. */
    public static Source read(Path gedcomFile) throws IOException {
        byte[] data = Files.readAllBytes(gedcomFile);
        GedcomDocument doc = new GedcomReader().read(data, gedcomFile);
        Source source = new Source(gedcomFile.getFileName().toString(), gedcomFile, data,
                GedcomModelBuilder.images(doc));
        source.parsed = doc;
        return source;
    }

    public String name() {
        return name;
    }

    /** The GEDCOM file read, or {@code null} if the data came from a project. */
    public Path file() {
        return file;
    }

    public byte[] gedcom() {
        return gedcom.clone();
    }

    /** Each picture's {@code FILE} entry with the file it is found in. */
    public Map<String, Path> media() {
        return media;
    }

    /** The people and families (with the pictures found). */
    public synchronized FamilyTree tree() {
        GedcomDocument doc = parsed != null ? parsed : new GedcomReader().read(gedcom, file);
        parsed = null;
        return new GedcomModelBuilder().build(doc, value -> Optional.ofNullable(media.get(value)));
    }
}
