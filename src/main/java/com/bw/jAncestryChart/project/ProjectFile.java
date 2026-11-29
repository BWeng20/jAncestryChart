package com.bw.jAncestryChart.project;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.LaunchOptions;
import com.bw.jAncestryChart.Log;
import com.bw.jAncestryChart.layout.BoxSpacing;
import com.bw.jAncestryChart.render.PortraitLook;

import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.InputStreamReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * A project file ({@code .jacp}): a ZIP archive with
 * <ul>
 *   <li>{@code project.properties}: the format, whose chart it is, the people removed, the distances chosen for
 *       single boxes, the parts and looks of
 *       pictures chosen by hand, the view and all settings ({@code setting.<name>}, see
 *       {@link LaunchOptions#settings()});</li>
 *   <li>{@code family.ged}: the GEDCOM data, byte for byte as it was read;</li>
 *   <li>{@code media/…}: every picture the GEDCOM data names, as the files were.</li>
 * </ul>
 *
 * <p>Old projects stay readable. Everything is found by name, so what a later version adds is ignored by an earlier
 * one, and what an earlier version did not write gets its default (a setting added later draws charts as they were
 * drawn before it). {@code format} is the version of the format that wrote the file; {@code requires} the oldest
 * version that can read it all. A project is only refused if it requires a newer format than this program knows.
 * When the format changes in a way older programs would get wrong, raise {@link #FORMAT} and {@code requires}, and
 * bring older manifests up to date where they are read.
 */
public final class ProjectFile {

    /** The file name extension of projects. */
    public static final String EXTENSION = "jacp";
    /** The format this program writes (and the newest it reads). */
    public static final int FORMAT = 1;

    private static final String MANIFEST = "project.properties";
    private static final String GEDCOM = "family.ged";
    private static final String MEDIA = "media/";
    private static final String SETTING = "setting.";
    private static final Pattern MEDIA_KEY = Pattern.compile("media\\.(\\d+)\\.file");
    private static final Pattern PICTURE_KEY = Pattern.compile("picture\\.(\\d+)\\.entry");
    private static final Pattern BOX_KEY = Pattern.compile("box\\.(\\d+)\\.person");

    private ProjectFile() {
    }

    /** Whether {@code file} is a project (by its extension, or by being a ZIP archive). */
    public static boolean isProject(Path file) {
        if (file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith("." + EXTENSION)) {
            return true;
        }
        try (InputStream in = Files.newInputStream(file)) {
            return Arrays.equals(in.readNBytes(4), new byte[]{'P', 'K', 3, 4});
        } catch (IOException e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- writing

    /** Writes {@code project} to {@code target} (to a new file first, which then replaces the old one). */
    public static void write(Project project, Path target) throws IOException {
        Source source = project.source();
        Properties m = new Properties();
        m.setProperty("format", Integer.toString(FORMAT));
        m.setProperty("requires", "1");
        m.setProperty("application", "jAncestryChart");
        m.setProperty("gedcom.entry", GEDCOM);
        m.setProperty("gedcom.name", source.name());
        if (project.root() != null) {
            m.setProperty("root", project.root());
        }
        if (!project.deleted().isEmpty()) {
            m.setProperty("deleted", String.join(",", project.deleted()));
        }
        // the distances chosen for single boxes, sorted by person (the same project writes the same file)
        int k = 0;
        for (Map.Entry<String, BoxSpacing> e : new TreeMap<>(project.spacings()).entrySet()) {
            BoxSpacing s = e.getValue();
            m.setProperty("box." + k + ".person", e.getKey());
            m.setProperty("box." + k + ".spacing", s.left() + "," + s.gap() + "," + s.right());
            k++;
        }
        // one entry for each file, however many FILE entries name it; files gone meanwhile are left out
        Map<Path, String> entries = new LinkedHashMap<>();
        int i = 0;
        for (Map.Entry<String, Path> e : source.media().entrySet()) {
            Path file = e.getValue();
            if (!entries.containsKey(file)) {
                if (!Files.isRegularFile(file)) {
                    Log.error("Picture %s is gone, not kept in the project", file);
                    continue;
                }
                entries.put(file, MEDIA + entries.size() + "-" + safeName(file.getFileName().toString()));
            }
            m.setProperty("media." + i + ".file", e.getKey());
            m.setProperty("media." + i + ".entry", entries.get(file));
            i++;
        }
        int j = 0;
        for (Project.Picture picture : project.pictures()) {
            String entry = entries.get(picture.file());
            if (entry != null) {
                m.setProperty("picture." + j + ".entry", entry);
                Rectangle2D p = picture.part();
                if (p != null) {
                    m.setProperty("picture." + j + ".part",
                            p.getX() + "," + p.getY() + "," + p.getWidth() + "," + p.getHeight());
                }
                PortraitLook look = picture.look();
                if (look.mirrored()) {
                    m.setProperty("picture." + j + ".mirrored", "true");
                }
                if (look.tone() != PortraitLook.Tone.COLOR) {
                    m.setProperty("picture." + j + ".tone", look.tone().name());
                }
                if (look.tone() == PortraitLook.Tone.SEPIA) {
                    m.setProperty("picture." + j + ".sepia", Double.toString(look.sepia()));
                }
                j++;
            }
        }
        if (project.view() != null) {
            m.setProperty("view.scale", Double.toString(project.view().scale()));
            m.setProperty("view.x", Double.toString(project.view().x()));
            m.setProperty("view.y", Double.toString(project.view().y()));
        }
        project.settings().settings().forEach((name, value) -> m.setProperty(SETTING + name, value));

        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temp), StandardCharsets.UTF_8)) {
                zip.putNextEntry(new ZipEntry(MANIFEST));
                Writer w = new OutputStreamWriter(new NoClose(zip), StandardCharsets.UTF_8);
                m.store(w, "jAncestryChart project");
                w.flush();
                zip.closeEntry();
                zip.putNextEntry(new ZipEntry(GEDCOM));
                zip.write(source.gedcom());
                zip.closeEntry();
                for (Map.Entry<Path, String> e : entries.entrySet()) {
                    zip.putNextEntry(new ZipEntry(e.getValue()));
                    Files.copy(e.getKey(), zip);
                    zip.closeEntry();
                }
            }
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** A file name with only plain letters, digits and {@code . _ -}. */
    private static String safeName(String name) {
        String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.isEmpty() ? "picture" : safe;
    }

    // ---------------------------------------------------------------- reading

    /**
     * Reads a project. Its pictures are copied to a folder of their own (deleted when the program ends), so that the
     * project shows its pictures even where the original files are gone or have changed.
     */
    public static Project read(Path file) throws IOException {
        String fileName = file.getFileName().toString();
        try (ZipFile zip = new ZipFile(file.toFile(), StandardCharsets.UTF_8)) {
            ZipEntry manifest = zip.getEntry(MANIFEST);
            if (manifest == null) {
                throw new IOException(tr("project.notAProject", fileName));
            }
            Properties m = new Properties();
            try (Reader r = new InputStreamReader(zip.getInputStream(manifest), StandardCharsets.UTF_8)) {
                m.load(r);
            }
            int format = number(m, "format", 1);
            int requires = number(m, "requires", format);
            if (requires > FORMAT) {
                throw new IOException(tr("project.newer", fileName, format, FORMAT));
            }
            // (older formats would be brought up to date here; there is only format 1 so far)

            ZipEntry gedcomEntry = zip.getEntry(m.getProperty("gedcom.entry", GEDCOM));
            if (gedcomEntry == null) {
                throw new IOException(tr("project.noGedcom", fileName));
            }
            byte[] gedcom;
            try (InputStream in = zip.getInputStream(gedcomEntry)) {
                gedcom = in.readAllBytes();
            }

            Path folder = Files.createTempDirectory("jAncestryChart-");
            folder.toFile().deleteOnExit();
            Map<String, Path> extracted = new LinkedHashMap<>();
            Map<String, Path> media = new LinkedHashMap<>();
            for (int i : indices(m, MEDIA_KEY)) {
                String value = m.getProperty("media." + i + ".file");
                String entry = m.getProperty("media." + i + ".entry");
                Path copy = entry == null ? null : extract(zip, entry, folder, extracted);
                if (copy != null) {
                    media.put(value, copy);
                }
            }
            List<Project.Picture> pictures = new ArrayList<>();
            for (int j : indices(m, PICTURE_KEY)) {
                Path picture = extracted.get(m.getProperty("picture." + j + ".entry", ""));
                double[] numbers = numbers(m.getProperty("picture." + j + ".part"), 4);
                // a part chosen in a picture cut to the CROP of its link (older files) is no part of the whole one
                boolean cut = m.getProperty("picture." + j + ".crop") != null;
                Rectangle2D part = numbers != null && numbers[2] > 0 && numbers[3] > 0 && !cut
                        ? new Rectangle2D.Double(numbers[0], numbers[1], numbers[2], numbers[3]) : null;
                PortraitLook look = new PortraitLook(
                        Boolean.parseBoolean(m.getProperty("picture." + j + ".mirrored", "false").trim()),
                        tone(m.getProperty("picture." + j + ".tone")),
                        sepia(m.getProperty("picture." + j + ".sepia")));
                if (picture != null && (part != null || !look.plain())) {
                    pictures.add(new Project.Picture(picture, part, look));
                }
            }
            Project.View view = null;
            double[] v = numbers(m.getProperty("view.scale") + "," + m.getProperty("view.x") + ","
                    + m.getProperty("view.y"), 3);
            if (v != null && v[0] > 0) {
                view = new Project.View(v[0], v[1], v[2]);
            }
            LaunchOptions settings = LaunchOptions.DEFAULTS.withSettings(name -> m.getProperty(SETTING + name),
                    (name, text) -> Log.error("Project %s: ignoring setting %s=%s", fileName, name, text));
            List<String> deleted = new ArrayList<>();
            for (String id : m.getProperty("deleted", "").split(",")) {
                if (!id.isBlank()) {
                    deleted.add(id.trim());
                }
            }
            Map<String, BoxSpacing> spacings = new LinkedHashMap<>();
            for (int k : indices(m, BOX_KEY)) {
                String person = m.getProperty("box." + k + ".person", "").trim();
                double[] s = numbers(m.getProperty("box." + k + ".spacing"), 3);
                if (!person.isEmpty() && s != null) {
                    spacings.put(person, new BoxSpacing(s[0], s[1], s[2]));
                }
            }
            Source source = new Source(m.getProperty("gedcom.name", GEDCOM), null, gedcom, media);
            return new Project(source, deleted, m.getProperty("root"), settings, pictures, view, spacings);
        } catch (ZipException e) {
            throw new IOException(tr("project.notAProject", fileName), e);
        }
    }

    /** Copies an entry to the folder once (under a name of its own); {@code null} if there is no such entry. */
    private static Path extract(ZipFile zip, String entry, Path folder, Map<String, Path> extracted)
            throws IOException {
        if (extracted.containsKey(entry)) {
            return extracted.get(entry);
        }
        ZipEntry e = zip.getEntry(entry);
        if (e == null) {
            Log.error("Picture %s is missing in the project", entry);
            return null;
        }
        int dot = entry.lastIndexOf('.');
        String extension = dot < 0 ? "" : entry.substring(dot).replaceAll("[^A-Za-z0-9.]", "");
        Path copy = folder.resolve(extracted.size() + (extension.length() <= 6 ? extension : ""));
        try (InputStream in = zip.getInputStream(e)) {
            Files.copy(in, copy);
        }
        copy.toFile().deleteOnExit();
        extracted.put(entry, copy);
        return copy;
    }

    /** The numbers of the keys matching {@code key} (its group 1), in order. */
    private static TreeSet<Integer> indices(Properties m, Pattern key) {
        TreeSet<Integer> indices = new TreeSet<>();
        for (String name : m.stringPropertyNames()) {
            Matcher matcher = key.matcher(name);
            if (matcher.matches()) {
                try {
                    indices.add(Integer.parseInt(matcher.group(1)));
                } catch (NumberFormatException e) {
                    // not one of ours
                }
            }
        }
        return indices;
    }

    private static int number(Properties m, String key, int fallback) {
        try {
            return Integer.parseInt(m.getProperty(key, "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** The colours of a picture by name; its own colours if none or unknown. */
    private static PortraitLook.Tone tone(String text) {
        try {
            return text == null ? PortraitLook.Tone.COLOR : PortraitLook.Tone.valueOf(text.trim());
        } catch (IllegalArgumentException e) {
            Log.error("Ignoring picture tone %s", text);
            return PortraitLook.Tone.COLOR;
        }
    }

    /** How strong the sepia of a picture is; the usual one if not given. */
    private static double sepia(String text) {
        double[] value = numbers(text, 1);
        return value == null ? PortraitLook.SEPIA : value[0];
    }

    /** {@code count} finite numbers separated by commas, or {@code null}. */
    private static double[] numbers(String text, int count) {
        if (text == null) {
            return null;
        }
        String[] parts = text.split(",");
        if (parts.length != count) {
            return null;
        }
        double[] values = new double[count];
        try {
            for (int i = 0; i < count; i++) {
                values[i] = Double.parseDouble(parts[i].trim());
                if (!Double.isFinite(values[i])) {
                    return null;
                }
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return values;
    }

    /** Lets a writer be flushed into a ZIP entry without closing the archive. */
    private static final class NoClose extends OutputStream {
        private final OutputStream out;

        NoClose(OutputStream out) {
            this.out = out;
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
        }

        @Override
        public void flush() throws IOException {
            out.flush();
        }

        @Override
        public void close() {
            // the archive stays open
        }
    }
}
