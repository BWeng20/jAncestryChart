package com.bw.jAncestryChart.ui;

import com.bw.jAncestryChart.LaunchOptions;
import com.bw.jAncestryChart.Log;

import java.awt.Rectangle;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * What the window remembers between runs (in the user's Java preferences): the chart settings, the window's
 * place and size, whether the settings panel is shown, and the files opened last. The command line still
 * wins over the remembered settings; an export from the command line does not use them at all.
 */
public final class SavedSettings {

    private static final int MAX_RECENT = 8;
    private static final String SETTINGS = "settings";
    private static final String RECENT = "recent";
    private static final String WINDOW = "window";

    private SavedSettings() {
    }

    private static Preferences node(String name) {
        return Preferences.userNodeForPackage(SavedSettings.class).node(name);
    }

    /** The remembered chart settings; what was never saved (or cannot be read) comes from the defaults. */
    public static LaunchOptions load() {
        return load(LaunchOptions.DEFAULTS);
    }

    static LaunchOptions load(LaunchOptions base) {
        try {
            Preferences p = node(SETTINGS);
            return base.withSettings(name -> p.get(name, null),
                    (name, text) -> Log.error("Ignoring saved setting %s=%s", name, text));
        } catch (SecurityException | IllegalStateException e) {
            Log.error("Could not read the saved settings: %s", e.getMessage());
            return base;
        }
    }

    /** Remembers the chart settings of {@code options} (not the file, root person or export target). */
    static void save(LaunchOptions options) {
        try {
            Preferences p = node(SETTINGS);
            Map<String, String> settings = options.settings();
            for (RecordComponent c : LaunchOptions.class.getRecordComponents()) {
                if (!LaunchOptions.NOT_SETTINGS.contains(c.getName()) && !settings.containsKey(c.getName())) {
                    p.remove(c.getName());
                }
            }
            settings.forEach(p::put);
            p.flush();
        } catch (BackingStoreException | IllegalStateException e) {
            Log.error("Could not save the settings: %s", e.getMessage());
        }
    }

    /** The files opened last, the newest first; files that are gone are left out. */
    static List<Path> recentFiles() {
        Preferences p = node(RECENT);
        List<Path> files = new ArrayList<>();
        for (int i = 0; i < MAX_RECENT; i++) {
            String name = p.get(Integer.toString(i), null);
            if (name != null) {
                try {
                    Path file = Path.of(name);
                    if (Files.isRegularFile(file)) {
                        files.add(file);
                    }
                } catch (IllegalArgumentException e) {
                    // not a path on this system
                }
            }
        }
        return files;
    }

    /** Puts {@code file} at the top of the recent files. */
    static void addRecentFile(Path file) {
        Path absolute = file.toAbsolutePath().normalize();
        List<Path> files = new ArrayList<>(recentFiles());
        files.removeIf(f -> f.toAbsolutePath().normalize().equals(absolute));
        files.add(0, absolute);
        Preferences p = node(RECENT);
        for (int i = 0; i < MAX_RECENT; i++) {
            if (i < files.size()) {
                p.put(Integer.toString(i), files.get(i).toString());
            } else {
                p.remove(Integer.toString(i));
            }
        }
        flush(p);
    }

    /** The window's last place and size, or {@code null} if never saved. */
    static Rectangle windowBounds() {
        Preferences p = node(WINDOW);
        int w = p.getInt("width", 0);
        int h = p.getInt("height", 0);
        return w <= 0 || h <= 0 ? null : new Rectangle(p.getInt("x", 0), p.getInt("y", 0), w, h);
    }

    static boolean windowMaximized() {
        return node(WINDOW).getBoolean("maximized", false);
    }

    static boolean settingsPanelShown() {
        return node(WINDOW).getBoolean("settingsPanel", true);
    }

    static void saveWindow(Rectangle bounds, boolean maximized, boolean settingsPanel) {
        Preferences p = node(WINDOW);
        p.putInt("x", bounds.x);
        p.putInt("y", bounds.y);
        p.putInt("width", bounds.width);
        p.putInt("height", bounds.height);
        p.putBoolean("maximized", maximized);
        p.putBoolean("settingsPanel", settingsPanel);
        flush(p);
    }

    private static void flush(Preferences p) {
        try {
            p.flush();
        } catch (BackingStoreException e) {
            Log.error("Could not save the settings: %s", e.getMessage());
        }
    }
}
