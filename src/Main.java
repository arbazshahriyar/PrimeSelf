import exception.InvalidDataException;
import java.awt.Color;
import java.awt.Font;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import service.PrimeSelfService;
import service.StorageManager;
import ui.PrimeSelfFrame;

/**
 * Application entry point for {@code PrimeSelf}.
 *
 * <p>Initializes persistence and domain services, applies consistent Swing UI styling,
 * handles startup exceptions cleanly, and launches {@link PrimeSelfFrame} on the
 * Event Dispatch Thread.</p>
 */
public final class Main {

    private static final String APP_TITLE = "PrimeSelf";

    private Main() {
        // Utility entry point
    }

    public static void main(String[] args) {
        Locale.setDefault(Locale.ROOT);
        configureSwingDefaults();

        Path customDataDir = parseDataDirArg(args);
        boolean resetActiveWeek = hasFlag(args, "--reset-week");
        boolean printHealth = hasFlag(args, "--health");

        SwingUtilities.invokeLater(() -> {
            try {
                StorageManager storageManager = customDataDir != null
                        ? new StorageManager(customDataDir)
                        : new StorageManager();
                storageManager.ensureStorageReady();

                PrimeSelfService service = new PrimeSelfService(storageManager);
                if (resetActiveWeek) {
                    service.resetActiveWeekProgress();
                }
                if (printHealth) {
                    System.out.println(service.inspectStorageHealth().formatReport());
                }

                PrimeSelfFrame frame = new PrimeSelfFrame(service);
                frame.setVisible(true);
            } catch (InvalidDataException ex) {
                showStartupError(
                        "PrimeSelf could not load or initialize its data files:\n\n"
                                + ex.toUserMessage()
                                + "\n\nCheck folder permissions or remove a corrupted state file if needed."
                );
            } catch (Exception ex) {
                showStartupError(
                        "Unexpected startup error in " + APP_TITLE + ":\n\n"
                                + (ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName())
                );
            }
        });
    }

    private static void configureSwingDefaults() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
            // Fall back to default platform LookAndFeel
        }

        Color darkBg = new Color(27, 33, 43);
        Color textMain = new Color(235, 240, 248);
        Color accentGold = new Color(218, 165, 32);

        UIManager.put("OptionPane.background", darkBg);
        UIManager.put("Panel.background", darkBg);
        UIManager.put("OptionPane.messageForeground", textMain);
        UIManager.put("OptionPane.messageFont", new Font("SansSerif", Font.PLAIN, 13));
        UIManager.put("OptionPane.buttonFont", new Font("SansSerif", Font.BOLD, 12));
        UIManager.put("Button.focus", accentGold);
    }

    private static Path parseDataDirArg(String[] args) {
        if (args == null) {
            return null;
        }
        for (String arg : args) {
            if (arg == null) continue;
            if (arg.startsWith("--data-dir=")) {
                String rawPath = arg.substring("--data-dir=".length()).trim();
                if (!rawPath.isEmpty()) {
                    return Paths.get(rawPath);
                }
            }
        }
        return null;
    }

    private static boolean hasFlag(String[] args, String flag) {
        if (args == null || flag == null) {
            return false;
        }
        for (String arg : args) {
            if (flag.equalsIgnoreCase(arg != null ? arg.trim() : "")) {
                return true;
            }
        }
        return false;
    }

    private static void showStartupError(String message) {
        System.err.println(message);
        JOptionPane.showMessageDialog(
                null,
                message,
                APP_TITLE + " - Startup Error",
                JOptionPane.ERROR_MESSAGE
        );
    }
}