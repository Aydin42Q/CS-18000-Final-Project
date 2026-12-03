import java.awt.*;
import java.awt.geom.Path2D;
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
    private final List<Enemy> enemies = new ArrayList<>();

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

        // TESTING FEATURE: press P to spawn a Scout within the world.
        if (input.consumeSpawnScout()) {
            spawnScout();
        }

        List<Projectile> spawned = pulseCannon.update(dt, input.isAutoFire(), player, enemies);
        projectiles.addAll(spawned);

        // Update enemies (point them at the player, including velocity for lead
        // pursuit, then advance).
        for (Enemy e : enemies) {
            e.setTarget(player.getX(), player.getY(), player.getVx(), player.getVy());
            e.update(dt);
        }

        // Update projectiles, remove dead ones
        for (int i = projectiles.size() - 1; i >= 0; i--) {
            projectiles.get(i).update(dt);
            if (!projectiles.get(i).isAlive()) {
                projectiles.remove(i);
            }
        }

        handleProjectileEnemyCollisions();
        handleEnemyEnemyCollisions();
        handlePlayerEnemyCollisions();

        // Remove dead enemies
        for (int i = enemies.size() - 1; i >= 0; i--) {
            if (!enemies.get(i).isAlive()) {
                enemies.remove(i);
            }
        }
    }

    /** Margin (px) beyond the camera diagonal used when placing spawns off-screen. */
    private static final int SPAWN_MARGIN = 80;

    /** Bounciness for player/enemy impacts (higher = snappier knock-back). */
    private static final double PLAYER_ENEMY_RESTITUTION = 0.8;

    /** Bounciness for enemy/enemy impacts (lower so swarms stay cohesive). */
    private static final double ENEMY_ENEMY_RESTITUTION = 0.5;

    /**
     * Spawns a Scout at base difficulty (scale = 1.0) just outside the camera's
     * view, as required by SPEC §4 (enemies spawn outside the view). The same
     * off-screen placement is used for the testing spawn.
     */
    private void spawnScout() {
        double[] sp = World.spawnJustOffscreen(player.getX(), player.getY(),
                VIEW_WIDTH, VIEW_HEIGHT, SPAWN_MARGIN);
        enemies.add(new Scout(sp[0], sp[1], 1.0));
    }

    /** Projectiles damage enemies they hit, and are consumed on impact. */
    private void handleProjectileEnemyCollisions() {
        for (Projectile p : projectiles) {
            if (!p.isAlive()) continue;
            for (Enemy e : enemies) {
                if (!e.isAlive()) continue;
                if (p.collides(e)) {
                    e.takeDamage(p.getDamage());
                    p.despawn();
                    break;
                }
            }
        }
    }

    /**
     * Player/enemy contact: per the SPEC collision matrix, only the player takes
     * damage, and the pair bounce apart based on their momenta. The player's
     * invulnerability window limits damage to one hit per second, but the
     * physical bounce still applies on every overlap so the ship never tunnels.
     */
    private void handlePlayerEnemyCollisions() {
        for (Enemy e : enemies) {
            if (!e.isAlive()) continue;
            if (player.collides(e)) {
                player.takeDamage(e.getContactDamage());
                // Momentum-based separation: deflect both along the line of centres.
                player.bounceOff(e, PLAYER_ENEMY_RESTITUTION);
            }
        }
    }

    /**
     * Enemy/enemy contact: per the SPEC collision matrix, enemies bounce off one
     * another based on momentum but never damage each other. A moderately
     * inelastic restitution keeps swarms from jittering apart violently.
     */
    private void handleEnemyEnemyCollisions() {
        for (int i = 0; i < enemies.size(); i++) {
            Enemy a = enemies.get(i);
            if (!a.isAlive()) continue;
            for (int j = i + 1; j < enemies.size(); j++) {
                Enemy b = enemies.get(j);
                if (!b.isAlive()) continue;
                if (a.collides(b)) {
                    a.bounceOff(b, ENEMY_ENEMY_RESTITUTION);
                }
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

        // Enemies (behind the player so the ship stays on top)
        for (Enemy e : enemies) {
            e.draw(g2, vw, vh, cameraX, cameraY);
        }

        // Projectiles
        for (Projectile p : projectiles) {
            p.draw(g2, vw, vh, cameraX, cameraY);
        }

        // Faint targeting-range cone when the Pulse Cannon is not locked on.
        drawTargetingMarker(g2, vw, vh, cameraX, cameraY);

        // Player (camera is centered on it, so it draws at screen center)
        player.draw(g2, vw, vh, cameraX, cameraY);

        // HUD
        drawHud(g2, vw);
    }

    /**
     * Draws a faint forward targeting cone for the Pulse Cannon at the ship's
     * screen position when the weapon is NOT currently locked on, hinting at its
     * lock range/angle. The cone origin is the ship centre, axis = ship heading,
     * width = weapon cone, length = weapon targeting range (both upgrade-aware).
     */
    private void drawTargetingMarker(Graphics2D g2, int vw, int vh, int cameraX, int cameraY) {
        // The marker only shows when not locked on (locked = aim is already acquired).
        if (pulseCannon.isLockedOn()) return;

        double range = pulseCannon.getTargetingRange();
        double halfCone = pulseCannon.getTargetingHalfCone();
        double heading = player.getAngle();

        // Ship centre on screen (camera is centred on the player, but keep it
        // general via the same world-to-screen conversion the player uses).
        double cx = player.getX() - cameraX;
        double cy = player.getY() - cameraY;

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        Path2D cone = new Path2D.Double();
        cone.moveTo(cx, cy);
        // Sweep the arc edge across the cone, from -halfCone to +halfCone about heading.
        final int steps = 16;
        for (int i = 0; i <= steps; i++) {
            double phi = -halfCone + (2.0 * halfCone) * (i / (double) steps);
            double sx = cx + Math.sin(heading + phi) * range;
            double sy = cy - Math.cos(heading + phi) * range;
            cone.lineTo(sx, sy);
        }
        cone.closePath();

        g2.setColor(new Color(0, 255, 200, 16));   // faint cyan fill
        g2.fill(cone);
        g2.setColor(new Color(0, 255, 200, 60));   // faint cyan outline
        g2.setStroke(new BasicStroke(1f));
        g2.draw(cone);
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
        String[] hints = { "W/S thrust   A/D turn", "SPACE toggle auto-fire", "[P] spawn scout (test)   enemies: " + enemies.size() };
        int y = 24;
        for (String h : hints) {
            int w = g2.getFontMetrics().stringWidth(h);
            g2.drawString(h, vw - w - 16, y);
            y += 18;
        }
    }
}
