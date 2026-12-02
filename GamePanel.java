import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * The main game canvas: runs the fixed-timestep-ish game loop, updates the
 * player, weapons and projectiles, and renders the neon-vector world with the
 * camera centered on the player. No enemies or asteroids in this base build.
 */
public class GamePanel extends JPanel implements Runnable {

    public static final int VIEW_WIDTH = 1000;
    public static final int VIEW_HEIGHT = 700;

    private static final int TARGET_FPS = 60;

    private Thread gameThread;
    private volatile boolean running = false;

    private final World world;
    private final Player player;
    private final InputHandler input;
    private final PulseCannon pulseCannon;
    private final List<Projectile> projectiles = new ArrayList<>();

    public GamePanel() {
        setPreferredSize(new Dimension(VIEW_WIDTH, VIEW_HEIGHT));
        setBackground(new Color(5, 5, 20));
        setFocusable(true);

        world = new World();
        player = new Player(World.WORLD_WIDTH / 2.0, World.WORLD_HEIGHT / 2.0);
        input = new InputHandler();
        pulseCannon = new PulseCannon();

        addKeyListener(input);
    }

    public void startGame() {
        if (gameThread == null) {
            running = true;
            gameThread = new Thread(this);
            gameThread.start();
        }
    }

    public void stopGame() {
        running = false;
    }

    @Override
    public void run() {
        long lastTime = System.nanoTime();
        double frameTime = 1.0 / TARGET_FPS;

        while (running) {
            long now = System.nanoTime();
            double dt = (now - lastTime) / 1_000_000_000.0;
            lastTime = now;

            // Clamp dt to avoid huge steps after a stall
            if (dt > 0.1) dt = frameTime;

            update(dt);
            render();

            // Simple frame pacing
            try {
                Thread.sleep(1);
            } catch (InterruptedException ignored) { }
        }
    }

    private void update(double dt) {
        player.update(dt, input.isUp(), input.isDown(), input.isLeft(), input.isRight());

        List<Projectile> spawned = pulseCannon.update(dt, input.isAutoFire(), player);
        projectiles.addAll(spawned);

        // Update projectiles, remove dead ones
        for (int i = projectiles.size() - 1; i >= 0; i--) {
            projectiles.get(i).update(dt);
            if (!projectiles.get(i).isAlive()) {
                projectiles.remove(i);
            }
        }
    }

    private void render() {
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        draw(g2);
    }

    private void draw(Graphics2D g2) {
        int vw = getWidth();
        int vh = getHeight();

        // Camera centered on player
        int cameraX = (int) (player.getX() - vw / 2.0);
        int cameraY = (int) (player.getY() - vh / 2.0);
        // Normalize camera into world range
        cameraX = (int) World.wrapX(cameraX);
        cameraY = (int) World.wrapY(cameraY);

        // Background starfield
        world.draw(g2, cameraX, cameraY, vw, vh);

        // Projectiles
        for (Projectile p : projectiles) {
            p.draw(g2, vw, vh, cameraX, cameraY);
        }

        // Player (camera is centered on it, so it draws at screen center)
        player.draw(g2, vw, vh, cameraX, cameraY);

        // HUD
        drawHud(g2, vw);
    }

    private void drawHud(Graphics2D g2, int vw) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Health
        g2.setFont(new Font("Consolas", Font.BOLD, 16));
        g2.setColor(new Color(0, 255, 120));
        g2.drawString("HP " + player.getHealth() + " / " + Player.MAX_HEALTH, 16, 28);

        // Auto-fire indicator
        g2.setColor(input.isAutoFire() ? new Color(0, 220, 255) : new Color(120, 120, 120));
        g2.drawString("AUTO-FIRE: " + (input.isAutoFire() ? "ON" : "OFF") + "  [Space]", 16, 50);

        // Controls hint (top-right)
        g2.setColor(new Color(180, 180, 200));
        g2.setFont(new Font("Consolas", Font.PLAIN, 13));
        String[] hints = { "W/S thrust   A/D turn", "SPACE toggle auto-fire" };
        int y = 24;
        for (String h : hints) {
            int w = g2.getFontMetrics().stringWidth(h);
            g2.drawString(h, vw - w - 16, y);
            y += 18;
        }
    }
}
