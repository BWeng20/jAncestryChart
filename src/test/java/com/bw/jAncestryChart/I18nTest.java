package com.bw.jAncestryChart;

import com.bw.jAncestryChart.gedcom.GedcomDate;
import com.bw.jAncestryChart.layout.LineStyle;
import com.bw.jAncestryChart.layout.TreeMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.bw.jAncestryChart.I18n.tr;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class I18nTest {

    /** A single quote that is not doubled: MessageFormat would swallow it. */
    private static final Pattern LONE_QUOTE = Pattern.compile("(?<!')'(?!')");

    @AfterEach
    void backToEnglish() {
        I18n.setLocale(Locale.ENGLISH);
    }

    @Test
    void everyLanguageHasEveryText() throws IOException {
        Set<String> base = keys(load(""));
        for (Locale l : I18n.SUPPORTED.subList(1, I18n.SUPPORTED.size())) {
            Set<String> translated = keys(load("_" + l.getLanguage()));
            Set<String> missing = new TreeSet<>(base);
            missing.removeAll(translated);
            Set<String> extra = new TreeSet<>(translated);
            extra.removeAll(base);
            assertTrue(missing.isEmpty(), l + " lacks " + missing);
            assertTrue(extra.isEmpty(), l + " has unknown keys " + extra);
        }
    }

    @Test
    void everyTextIsAValidPattern() throws IOException {
        for (Locale l : I18n.SUPPORTED) {
            Properties p = load(l == I18n.SUPPORTED.get(0) ? "" : "_" + l.getLanguage());
            for (String key : p.stringPropertyNames()) {
                String text = p.getProperty(key);
                assertFalse(LONE_QUOTE.matcher(text).find(), l + " " + key + ": write a single quote as ''");
                new MessageFormat(text, l);                    // throws if the pattern is broken
            }
        }
    }

    @Test
    void everyKeyInTheCodeExists() throws IOException {
        Set<String> base = keys(load(""));
        Pattern call = Pattern.compile("\\btr\\(\"([^\"]+)\"");
        Set<String> missing = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher m = call.matcher(Files.readString(file));
                while (m.find()) {
                    String key = m.group(1);
                    // keys completed at run time ("mode." + name()) are checked below
                    if (!key.endsWith(".") && !base.contains(key)) {
                        missing.add(key + " (" + file.getFileName() + ")");
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "missing texts: " + missing);
        for (TreeMode m : TreeMode.values()) {
            assertTrue(base.contains("mode." + m.name()) && base.contains("title." + m.name()), m.name());
        }
        for (LineStyle s : LineStyle.values()) {
            assertTrue(base.contains("lineStyle." + s.name()), s.name());
        }
        for (com.bw.jAncestryChart.layout.ChartShape s : com.bw.jAncestryChart.layout.ChartShape.values()) {
            assertTrue(base.contains("shape." + s.name()), s.name());
        }
        for (com.bw.jAncestryChart.layout.SealStyle s : com.bw.jAncestryChart.layout.SealStyle.values()) {
            assertTrue(base.contains("sealStyle." + s.name()), s.name());
        }
        for (com.bw.jAncestryChart.render.NameEmphasis e : com.bw.jAncestryChart.render.NameEmphasis.values()) {
            assertTrue(base.contains("emphasis." + e.name()), e.name());
        }
        for (GedcomDate.Qualifier q : GedcomDate.Qualifier.values()) {
            assertTrue(q == GedcomDate.Qualifier.EXACT || q == GedcomDate.Qualifier.UNPARSED
                    || base.contains("date." + q.name()), q.name());
        }
    }

    @Test
    void speaksGerman() {
        I18n.setLocale(Locale.GERMAN);
        assertEquals(Locale.GERMAN, I18n.locale());
        assertEquals("Vorfahren", TreeMode.ANCESTORS.toString());
        assertEquals("um 3. März 1700 (julianisch)", GedcomDate.parse("ABT JULIAN 3 MAR 1700").toDisplayString());
        assertEquals("zwischen 1820 und 1830", GedcomDate.parse("BET 1820 AND 1830").toDisplayString());
        assertEquals("44 v. Chr.", GedcomDate.parse("44 BCE").yearLabel());
        assertEquals("2 Warnungen", tr("status.warnings", 2));
        assertEquals("1 Person, 1.234 Familien", tr("status.counts", 1, 1234));
        assertTrue(LaunchOptions.usage().startsWith("Aufruf:"));
    }

    @Test
    void englishIsTheFallback() {
        I18n.setLocale(Locale.FRENCH);
        assertEquals(Locale.ENGLISH, I18n.locale());
        assertEquals("Ancestors", TreeMode.ANCESTORS.toString());
        assertEquals("1 warning", tr("status.warnings", 1));
        assertTrue(LaunchOptions.usage().startsWith("Usage:"));
        assertNotEquals(LaunchOptions.usage(), "usage");
    }

    @Test
    void englishOnAGermanSystem() {
        Locale system = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            I18n.setLocale(Locale.ENGLISH);
            assertEquals("Ancestors of X", tr("title.ANCESTORS", "X"),
                    "no fallback to the system language");
        } finally {
            Locale.setDefault(system);
        }
    }

    @Test
    void parsesLanguages() {
        assertEquals(Locale.GERMAN, I18n.parseLanguage("de"));
        assertEquals(Locale.GERMAN, I18n.parseLanguage("de_AT"));
        assertEquals(Locale.ENGLISH, I18n.parseLanguage("en-GB"));
        assertThrows(IllegalArgumentException.class, () -> I18n.parseLanguage("fr"));
    }

    private static Properties load(String suffix) throws IOException {
        Properties p = new Properties();
        try (InputStream in = I18nTest.class.getResourceAsStream("/i18n/messages" + suffix + ".properties")) {
            assertTrue(in != null, "messages" + suffix + ".properties");
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    private static Set<String> keys(Properties p) {
        return new TreeSet<>(p.stringPropertyNames());
    }
}
