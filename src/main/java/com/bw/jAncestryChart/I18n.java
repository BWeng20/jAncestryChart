package com.bw.jAncestryChart;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * The texts the user sees, in the user's language. They are kept in {@code i18n/messages*.properties}
 * (English in the base file, other languages in {@code messages_<lang>.properties}); longer texts such as the
 * command-line help in {@code i18n/<name>[_<lang>].txt}.
 * <p>
 * Every text is a {@link MessageFormat} pattern: <code>{0}</code>, <code>{1}</code>, ... are replaced by the
 * arguments, and a single quote must be written twice ({@code ''}) &ndash; also in texts without arguments.
 * <p>
 * The language is the system's unless {@link #setLocale} chooses another one (command line {@code --lang});
 * languages without a translation get English.
 */
public final class I18n {

    /** The languages there are translations for; the first one is the base (fallback) language. */
    public static final List<Locale> SUPPORTED = List.of(Locale.ENGLISH, Locale.GERMAN);

    static final String BUNDLE = "i18n.messages";

    /** Without the JDK's fallback to the system language: {@code --lang en} on a German system means English. */
    private static final ResourceBundle.Control CONTROL =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);

    private static volatile Locale locale = supported(Locale.getDefault());
    private static volatile ResourceBundle bundle = load(locale);

    private I18n() {
    }

    /** Switches the language (to English if there is no translation for {@code wanted}). */
    public static void setLocale(Locale wanted) {
        Locale l = supported(wanted);
        bundle = load(l);
        locale = l;
    }

    /** The language the texts are in. */
    public static Locale locale() {
        return locale;
    }

    /**
     * The supported language of a code such as {@code de} or {@code en-GB}.
     *
     * @throws IllegalArgumentException if there is no translation for it
     */
    public static Locale parseLanguage(String code) {
        String language = Locale.forLanguageTag(code.trim().replace('_', '-')).getLanguage();
        for (Locale l : SUPPORTED) {
            if (l.getLanguage().equals(language)) {
                return l;
            }
        }
        throw new IllegalArgumentException(tr("cli.unknownLanguage", code, String.join(", ",
                SUPPORTED.stream().map(Locale::getLanguage).toList())));
    }

    /** The text of {@code key} with the arguments filled in; the key itself if it is missing. */
    public static String tr(String key, Object... args) {
        String pattern;
        try {
            pattern = bundle.getString(key);
        } catch (MissingResourceException e) {
            Log.error("Missing text '%s' (%s)", key, locale);
            return key;
        }
        return new MessageFormat(pattern, locale).format(args);
    }

    /** A longer text from {@code i18n/<name>_<lang>.txt}, or from {@code i18n/<name>.txt} (English). */
    public static String text(String name) {
        String text = resource("/i18n/" + name + "_" + locale.getLanguage() + ".txt");
        if (text == null) {
            text = resource("/i18n/" + name + ".txt");
        }
        return text == null ? name : text;
    }

    private static String resource(String path) {
        try (InputStream in = I18n.class.getResourceAsStream(path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            return null;
        }
    }

    private static Locale supported(Locale wanted) {
        for (Locale l : SUPPORTED) {
            if (l.getLanguage().equals(wanted.getLanguage())) {
                return l;
            }
        }
        return SUPPORTED.get(0);
    }

    private static ResourceBundle load(Locale l) {
        return ResourceBundle.getBundle(BUNDLE, l, CONTROL);
    }
}
