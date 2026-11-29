package com.bw.jAncestryChart;

import static com.bw.jAncestryChart.I18n.tr;

import com.bw.jAncestryChart.ui.MainWindow;
import com.bw.jAncestryChart.ui.SavedSettings;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.util.Locale;

/** Entry point: opens the window, or renders a PNG when {@code --export} is given. */
public final class App {

    private App() {
    }

    public static void main(String[] args) {
        chooseLanguage(args);
        LaunchOptions options;
        try {
            options = LaunchOptions.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println(tr("cli.error", e.getMessage()));
            System.err.println();
            System.err.print(LaunchOptions.usage());
            System.exit(2);
            return;
        }
        if (options.help()) {
            System.out.print(LaunchOptions.usage());
            return;
        }
        if (options.export() != null) {
            System.setProperty("java.awt.headless", "true");
            System.exit(CommandLineExport.run(options, args));
        }
        // the window starts with the settings it had last time; the command line still wins over them
        LaunchOptions windowOptions = LaunchOptions.parse(args, SavedSettings.load());
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException ignored) {
                // keep the default look and feel
            }
            new MainWindow(windowOptions).setVisible(true);
        });
    }

    /**
     * {@code --lang} is applied before the other options are read, so that their error messages are in that
     * language too. The default locale is changed as well, so that Swing's own texts (OK, Cancel, the file
     * chooser) match. An unknown language is reported by {@link LaunchOptions#parse}.
     */
    private static void chooseLanguage(String[] args) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals("--lang")) {
                try {
                    Locale language = I18n.parseLanguage(args[i + 1]);
                    Locale.setDefault(language);
                    I18n.setLocale(language);
                } catch (IllegalArgumentException ignored) {
                    // reported when the options are parsed
                }
            }
        }
    }
}
