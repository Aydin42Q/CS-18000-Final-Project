import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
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
            frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);

            GamePanel gamePanel = new GamePanel(loadProgression());
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent event) {
                    gamePanel.quit();
                }
            });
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
            JOptionPane.showMessageDialog(null,
                    "Saved progress could not be loaded. Coins and upgrades earned now will last for this session.",
                    TITLE, JOptionPane.WARNING_MESSAGE);
            return new ProgressionManager(null);
        }
    }
}
