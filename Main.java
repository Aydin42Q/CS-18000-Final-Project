import java.io.UncheckedIOException;
import java.nio.file.Path;
import javax.swing.*;

/**
 * Application entry point. Opens the game window on the main menu.
 */
public class Main {

    static final String TITLE = "Space Survivors";

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame(TITLE);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

            GamePanel gamePanel = new GamePanel(loadProgression());
            frame.add(gamePanel);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setResizable(false);
            frame.setVisible(true);

            gamePanel.showMainMenu();
            gamePanel.startGame();
        });
    }

    private static ProgressionManager loadProgression() {
        Path saveFile = Path.of(System.getProperty("user.home"), ".space-survivors", "progression.sav");
        try {
            return new ProgressionManager(saveFile);
        } catch (UncheckedIOException ex) {
            System.err.println(ex);
            return new ProgressionManager(null);
        }
    }
}
