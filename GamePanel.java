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
    private final List<Asteroid> asteroids = new ArrayList<>();
    private final List<Pickup> pickups = new ArrayList<>();

    /**
     * Meta-progression that coins are banked into as they are collected (SPEC §12
     * "Saving: As currency is collected"). In-memory for now (null save path);
     * wiring the on-disk file and the shop menu is a separate progression task.
     */
    private final ProgressionManager progression = new ProgressionManager(null);

    /**
     * Guards the mutable game model (projectiles, enemies, asteroids, pickups and
     * player state) shared between the {@link #run() game thread}, which mutates it
     * in {@link #update(double)}, and the Swing AWT Event Dispatch Thread, which
     * reads it in {@link #draw(Graphics2D)}. Rendering is scheduled via
     * {@link #repaint()} onto the EDT and runs concurrently with the game loop, so
     * without this lock the EDT's {@code for}-loops hit a
     * {@link java.util.ConcurrentModificationException} whenever the game thread
     * adds/removes entities (spawning projectiles, destroying asteroids) mid-iteration.
     */
    private final Object modelLock = new Object();

    public GamePanel() {
        setPreferredSize(new Dimension(VIEW_WIDTH, VIEW_HEIGHT));
        setBackground(new Color(5, 5, 20));
        setFocusable(true);

        world = new World();
        player = new Player(World.WORLD_WIDTH / 2.0, World.WORLD_HEIGHT / 2.0);
        input = new InputHandler();
        pulseCannon = new PulseCannon();

        addKeyListener(input);

        // Scatter a sparse initial asteroid field so the world opens populated.
        seedInitialAsteroids();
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

            synchronized (modelLock) {
                update(dt);
            }
            render();

            // Simple frame pacing
            try {
                Thread.sleep(1);
            } catch (InterruptedException ignored) { }
        }
    }

    private void update(double dt) {
        runTime += dt;
        player.update(dt, input.isUp(), input.isDown(), input.isLeft(), input.isRight());

        // Drive the weapon cadence from the player's active rapid-fire power-up.
        pulseCannon.setFireRateMultiplier(player.getFireRateMultiplier());

        // TESTING FEATURE: press P to spawn a Scout within the world.
        if (input.consumeSpawnScout()) {
            spawnScout();
        }

        // Keep a sparse population of asteroids adrift in the world.
        maybeSpawnAsteroid(dt);

        List<Projectile> spawned = pulseCannon.update(dt, input.isAutoFire(), player, enemies);
        projectiles.addAll(spawned);

        // Update enemies (point them at the player, including velocity for lead
        // pursuit, then advance).
        for (Enemy e : enemies) {
            e.setTarget(player.getX(), player.getY(), player.getVx(), player.getVy());
            e.update(dt);
        }

        // Update asteroids (straight-line physics drift + cosmetic spin).
        for (Asteroid a : asteroids) {
            a.update(dt);
        }

        // Update projectiles, remove dead ones
        for (int i = projectiles.size() - 1; i >= 0; i--) {
            projectiles.get(i).update(dt);
            if (!projectiles.get(i).isAlive()) {
                projectiles.remove(i);
            }
        }

        // Collisions, ordered so projectiles are consumed before entity sweeps.
        handleProjectileEnemyCollisions();
        handleProjectileAsteroidCollisions();
        handleEnemyEnemyCollisions();
        handleAsteroidAsteroidCollisions();
        handlePlayerEnemyCollisions();
        handlePlayerAsteroidCollisions();
        handleEnemyAsteroidCollisions();

        // Update pickups (drift/expire + magnetic pull) and collect touching ones.
        updateAndCollectPickups(dt);

        // Remove dead enemies
        for (int i = enemies.size() - 1; i >= 0; i--) {
            if (!enemies.get(i).isAlive()) {
                enemies.remove(i);
            }
        }

        // Remove destroyed asteroids, rolling a loot drop for each as it dies.
        for (int i = asteroids.size() - 1; i >= 0; i--) {
            Asteroid a = asteroids.get(i);
            if (!a.isAlive()) {
                Pickup drop = a.rollDrop(a.getScale());
                if (drop != null) pickups.add(drop);
                asteroids.remove(i);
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

    // --- Asteroid field population + collisions (SPEC §9 / §6) ---

    /** Hard cap on simultaneously-alive asteroids — keeps the field uncrowded. */
    private static final int MAX_ASTEROIDS = 9;
    /** Average seconds between background asteroid spawns while under the cap. */
    private static final double ASTEROID_SPAWN_INTERVAL = 3.5;
    /** Bounciness for asteroid impacts (rocky, moderately springy). */
    private static final double ASTEROID_RESTITUTION = 0.7;
    /** Radius (px) within which pickups are magnetically drawn to the player (§10). */
    private static final double MAGNET_RADIUS = 150.0;
    /** Speed (px/s) a magnetised pickup homes toward the player. */
    private static final double MAGNET_PULL_SPEED = 280.0;

    /** Accumulated run time (s); drives the lightweight difficulty scale. */
    private double runTime = 0.0;
    /** Countdown to the next background asteroid spawn. */
    private double asteroidSpawnTimer = ASTEROID_SPAWN_INTERVAL;

    /** RNG for asteroid spawning/population (independent of game-logic tests). */
    private final java.util.Random fieldRng = new java.util.Random();

    /**
     * Lightweight difficulty curve standing in for the SPEC §11 phases until the
     * full phase system lands: starts at 1.0 and climbs ~1.0 per minute (cap 3.0),
     * feeding asteroid size/health and the loot denomination tiers.
     */
    private double currentDifficultyScale() {
        return Math.min(3.0, 1.0 + runTime / 60.0);
    }

    /** Seeds a small, spread-out asteroid field at startup so the world is populated. */
    private void seedInitialAsteroids() {
        for (int i = 0; i < 5; i++) {
            double sx = fieldRng.nextDouble() * World.WORLD_WIDTH;
            double sy = fieldRng.nextDouble() * World.WORLD_HEIGHT;
            asteroids.add(new Asteroid(sx, sy, 1.0));
        }
    }

    /**
     * Spawns asteroids off-screen on a jittered timer while under the population cap,
     * keeping density low and never dropping one on top of the player.
     */
    private void maybeSpawnAsteroid(double dt) {
        if (asteroids.size() >= MAX_ASTEROIDS) return;
        asteroidSpawnTimer -= dt;
        if (asteroidSpawnTimer <= 0) {
            spawnAsteroid();
            // Randomise the next gap so spawns feel organic, not metronomic.
            asteroidSpawnTimer = ASTEROID_SPAWN_INTERVAL * (0.6 + fieldRng.nextDouble() * 0.8);
        }
    }

    /** Spawns a single asteroid just outside the camera view at the current scale. */
    private void spawnAsteroid() {
        double[] sp = World.spawnJustOffscreen(player.getX(), player.getY(),
                VIEW_WIDTH, VIEW_HEIGHT, SPAWN_MARGIN);
        asteroids.add(new Asteroid(sp[0], sp[1], currentDifficultyScale()));
    }

    /** Player projectiles damage asteroids and are consumed on impact (SPEC §6). */
    private void handleProjectileAsteroidCollisions() {
        for (Projectile p : projectiles) {
            if (!p.isAlive()) continue;
            for (Asteroid a : asteroids) {
                if (!a.isAlive()) continue;
                if (p.collides(a)) {
                    a.takeDamage(p.getDamage());
                    p.despawn();
                    break;
                }
            }
        }
    }

    /** Asteroid/asteroid contact bounces them apart without damage (SPEC §6). */
    private void handleAsteroidAsteroidCollisions() {
        for (int i = 0; i < asteroids.size(); i++) {
            Asteroid a = asteroids.get(i);
            if (!a.isAlive()) continue;
            for (int j = i + 1; j < asteroids.size(); j++) {
                Asteroid b = asteroids.get(j);
                if (!b.isAlive()) continue;
                if (a.collides(b)) {
                    a.bounceOff(b, ASTEROID_RESTITUTION);
                }
            }
        }
    }

    /**
     * Player/asteroid contact: BOTH the ship and the rock take velocity-scaled
     * damage and the pair bounce apart (SPEC §6 "Both take damage"). The ship's
     * own invulnerability window limits its damage to one hit per second, but the
     * asteroid is worn down on every overlap and the physical bounce always
     * applies so the ship never tunnels through rock.
     */
    private void handlePlayerAsteroidCollisions() {
        for (Asteroid a : asteroids) {
            if (!a.isAlive()) continue;
            if (player.collides(a)) {
                double closing = relativeClosingSpeed(player, a);
                player.takeDamage(a.damageForRelativeSpeed(closing));
                a.takeDamage(Math.max(1, (int) Math.round(closing / 40.0)));
                player.bounceOff(a, ASTEROID_RESTITUTION);
            }
        }
    }

    /**
     * Enemy/asteroid contact: both take velocity-scaled damage and bounce (SPEC §6).
     * Enemies damaged to zero are removed by the caller's dead-enemy sweep.
     */
    private void handleEnemyAsteroidCollisions() {
        for (Enemy e : enemies) {
            if (!e.isAlive()) continue;
            for (Asteroid a : asteroids) {
                if (!a.isAlive()) continue;
                if (e.collides(a)) {
                    double closing = relativeClosingSpeed(e, a);
                    e.takeDamage(a.damageForRelativeSpeed(closing));
                    a.takeDamage(Math.max(1, (int) Math.round(closing / 40.0)));
                    e.bounceOff(a, ASTEROID_RESTITUTION);
                }
            }
        }
    }

    /**
     * Updates pickups (drift/expire + magnetic pull within {@link #MAGNET_RADIUS})
     * and collects the ones touching the player, applying their effect (SPEC §9).
     * Collected or expired pickups are removed.
     */
    private void updateAndCollectPickups(double dt) {
        for (int i = pickups.size() - 1; i >= 0; i--) {
            Pickup pk = pickups.get(i);
            double gap = World.wrappedDistance(pk.getX(), pk.getY(),
                    player.getX(), player.getY());
            if (gap < MAGNET_RADIUS) {
                pk.pullToward(player.getX(), player.getY(), MAGNET_PULL_SPEED);
            }
            pk.update(dt);

            if (!pk.isAlive()) {
                pickups.remove(i);
                continue;
            }
            if (pk.collides(player)) {
                collectPickup(pk);
                pickups.remove(i);
            }
        }
    }

    /** Applies a pickup's effect on collection: bank money, heal, or grant a power-up. */
    private void collectPickup(Pickup pk) {
        switch (pk.getKind()) {
            case COIN:
                progression.addMoney(pk.getAmount());
                break;
            case HEALTH:
                player.heal(pk.getAmount());
                break;
            case POWERUP:
                player.applyPowerUp(pk.getPower());
                break;
            default:
                break;
        }
    }

    /** Relative closing speed (px/s) between two entities, for impact damage. */
    private static double relativeClosingSpeed(Entity a, Entity b) {
        return Math.hypot(a.getVx() - b.getVx(), a.getVy() - b.getVy());
    }

    /** Builds HUD chips listing each active temporary power-up with time remaining. */
    private String[] activePowerUpHud() {
        java.util.List<String> chips = new java.util.ArrayList<>();
        for (PowerUpType t : PowerUpType.values()) {
            double left = player.getPowerUpRemaining(t);
            if (left > 0) chips.add(t.displayName + " " + String.format("%.1fs", left));
        }
        return chips.toArray(new String[0]);
    }

    private void render() {
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        // Snapshot-consistent read of the model: never iterate concurrently with
        // the game thread's update() (see modelLock).
        synchronized (modelLock) {
            draw(g2);
        }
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

        // Asteroids (world hazards) render beneath enemies and the ship.
        for (Asteroid a : asteroids) {
            a.draw(g2, vw, vh, cameraX, cameraY);
        }

        // Enemies (behind the player so the ship stays on top)
        for (Enemy e : enemies) {
            e.draw(g2, vw, vh, cameraX, cameraY);
        }

        // Projectiles
        for (Projectile p : projectiles) {
            p.draw(g2, vw, vh, cameraX, cameraY);
        }

        // Pickups (drawn bright so drops read as rewards) with a blink-out when fading.
        for (Pickup pk : pickups) {
            boolean blink = pk.isFading() && ((int) (runTime * 8.0)) % 2 == 0;
            if (!blink) pk.draw(g2, vw, vh, cameraX, cameraY);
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

        // Health (current / max, where max includes permanent upgrades)
        g2.setFont(new Font("Consolas", Font.BOLD, 16));
        g2.setColor(new Color(0, 255, 120));
        g2.drawString("HP " + player.getHealth() + " / " + player.getMaxHealth(), 16, 28);

        // Banked coins (SPEC §12 currency, saved as collected)
        g2.setColor(new Color(255, 205, 60));
        g2.drawString("COINS " + progression.getMoney(), 16, 50);

        // Auto-fire indicator
        g2.setColor(input.isAutoFire() ? new Color(0, 220, 255) : new Color(120, 120, 120));
        g2.drawString("AUTO-FIRE: " + (input.isAutoFire() ? "ON" : "OFF") + "  [Space]", 16, 72);

        // Run timer + current difficulty scale (lightweight stand-in for phases).
        g2.setColor(new Color(180, 180, 200));
        int secs = (int) runTime;
        g2.drawString(String.format("TIME %d:%02d   x%.2f", secs / 60, secs % 60,
                currentDifficultyScale()), 16, 94);

        // Active temporary power-ups: one coloured chip each with time remaining.
        int chipY = 116;
        for (PowerUpType t : PowerUpType.values()) {
            double left = player.getPowerUpRemaining(t);
            if (left > 0) {
                g2.setColor(t.color);
                g2.drawString(String.format("%s %.1fs", t.displayName, left), 16, chipY);
                chipY += 20;
            }
        }

        // Controls hint (top-right)
        g2.setColor(new Color(180, 180, 200));
        g2.setFont(new Font("Consolas", Font.PLAIN, 13));
        String[] hints = { "W/S thrust   A/D turn", "SPACE toggle auto-fire",
                "[P] spawn scout (test)   enemies: " + enemies.size()
                        + "   asteroids: " + asteroids.size() };
        int y = 24;
        for (String h : hints) {
            int w = g2.getFontMetrics().stringWidth(h);
            g2.drawString(h, vw - w - 16, y);
            y += 18;
        }
    }
}
