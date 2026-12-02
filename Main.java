import javax.swing.*;

/**
 * Application entry point. Launches the game window with the base game
 * environment: starfield world, momentum-based player ship, and pulse cannon.
 */
public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("CS-18000 Final Project");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

            GamePanel gamePanel = new GamePanel();
            frame.add(gamePanel);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setResizable(false);
            frame.setVisible(true);

            gamePanel.requestFocusInWindow();
            gamePanel.startGame();
        });
    }
}
