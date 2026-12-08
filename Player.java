import java.awt.*;
import java.util.EnumMap;
import java.util.Map;

/**
 * The player's ship. Extends {@link Entity} for shared spatial/combat state and
 * adds momentum-based physics: thrust adds velocity, turning rotates heading,
 * and velocity is dampened slightly so the ship drifts. Rendered as a neon
 * triangle with an engine glow when thrusting.
 *
 * <p>Also owns temporary {@link PowerUpType} effects dropped by asteroids
 * (SPEC §9): each active power-up is a countdown timer, ticked every frame. The
 * rapid-fire effect is surfaced to weapons via {@link #getFireRateMultiplier()},
 * and the invulnerability effect widens {@link #isInvulnerable()}.
 */
public class Player extends Entity {

    // --- Stats (base values per SPEC: 100 HP) ---
    public static final int MAX_HEALTH = 100;

    /** Current maximum hit points (base {@link #MAX_HEALTH}, raised by permanent upgrades). */
    private int maxHealth = MAX_HEALTH;

    // --- Physics tuning ---
    private static final double THRUST = 280.0;        // acceleration px/s^2
    private static final double TURN_SPEED = 3.6;      // radians/s
    private static final double FRICTION = 0.40;       // velocity damping per second
    public static final double MAX_SPEED = 320.0;      // velocity clamp px/s

    // --- Combat tuning ---
    public static final double INVULN_TIME = 1.0;      // seconds of invulnerability after a hit

    // --- Appearance ---
    private static final int SHIP_LENGTH = 26;
    private static final int SHIP_WIDTH = 18;
    private static final Color SHIP_COLOR = new Color(0, 255, 200); // neon cyan-green

    private boolean thrusting = false;
    private double invulnTimer = 0; // >0 while immune to damage (post-hit grace)

    /** Free-running clock (seconds) driving the invulnerability shimmer animation. */
    private double renderClock = 0;

    /** Remaining seconds for each active temporary power-up (SPEC §9). */
    private final Map<PowerUpType, Double> powerTimers = new EnumMap<>(PowerUpType.class);

    public Player(double x, double y) {
        super(x, y, SHIP_WIDTH / 2.0, MAX_HEALTH);
        this.angle = 0;
        this.noseOffset = SHIP_LENGTH * 0.6;
        // Heavier than a base Scout so contact bounces the enemy more than the
        // player, while still allowing the ship to be deflected on hard rams.
        setMass(2.0);
    }

    /**
     * Update physics given input state.
     */
    public void update(double dt, boolean forward, boolean backward, boolean left, boolean right) {
        this.thrusting = forward;
        renderClock += dt;

        // Tick down invulnerability window
        if (invulnTimer > 0) {
            invulnTimer -= dt;
            if (invulnTimer < 0) invulnTimer = 0;
        }

        // Tick down active temporary power-ups, expiring any that run out.
        if (!powerTimers.isEmpty()) {
            for (Map.Entry<PowerUpType, Double> e : powerTimers.entrySet()) {
                e.setValue(e.getValue() - dt);
            }
            powerTimers.entrySet().removeIf(e -> e.getValue() <= 0);
        }

        // Turning
        if (left)  angle -= TURN_SPEED * dt;
        if (right) angle += TURN_SPEED * dt;

        // Direction vector (0 rad points up: -Y)
        double dirX = Math.sin(angle);
        double dirY = -Math.cos(angle);

        // Thrust
        if (forward) {
            vx += dirX * THRUST * dt;
            vy += dirY * THRUST * dt;
        }
        if (backward) {
            vx -= dirX * THRUST * 0.6 * dt;
            vy -= dirY * THRUST * 0.6 * dt;
        }

        // Friction / damping (frame-rate independent)
        double damping = Math.pow(1.0 - FRICTION, dt);
        vx *= damping;
        vy *= damping;

        // Clamp speed
        double speed = Math.hypot(vx, vy);
        if (speed > MAX_SPEED) {
            vx = vx / speed * MAX_SPEED;
            vy = vy / speed * MAX_SPEED;
        }

        // Integrate position with world wrapping
        applyMovement(dt);
    }

    /**
     * No-op plain update to satisfy the {@link Entity} contract; the player is
     * driven through the input-aware overload above.
     */
    @Override
    public void update(double dt) {
        update(dt, false, false, false, false);
    }

    public double getVx() { return vx; }
    public double getVy() { return vy; }
    public double getAngle() { return angle; }
    public double getX() { return x; }
    public double getY() { return y; }
    public int getHealth() { return health; }
    public boolean isThrusting() { return thrusting; }

    /**
     * Draws the ship. The camera is centered on the player, but the world wraps,
     * so the naive {@code world - camera} offset can jump by a full world width at
     * a seam and fling the ship off-screen. We therefore render across the wrap
     * seams (the same 3×3 offset pass used by enemies and projectiles), so the
     * ship stays visible and straddles the screen edge correctly when it crosses
     * a world border.
     */
    @Override
    public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                int screenX = (int) (x - cameraX + ox * World.WORLD_WIDTH);
                int screenY = (int) (y - cameraY + oy * World.WORLD_HEIGHT);
                // Cull copies that fall entirely outside the viewport.
                int bound = SHIP_LENGTH;
                if (screenX >= -bound && screenX < viewWidth + bound
                        && screenY >= -bound && screenY < viewHeight + bound) {
                    drawShip(g2, screenX, screenY);
                }
            }
        }
    }

    /**
     * Renders the ship body (and engine glow) centred on the given screen point,
     * rotated by the current heading.
     */
    private void drawShip(Graphics2D g2, int screenX, int screenY) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(screenX, screenY);
        g.rotate(angle);

        // Engine glow when thrusting
        if (thrusting) {
            g.setColor(new Color(255, 140, 0, 200));
            int[] exX = { -SHIP_WIDTH / 3, SHIP_WIDTH / 3, 0 };
            int[] exY = { SHIP_LENGTH / 2, SHIP_LENGTH / 2, SHIP_LENGTH / 2 + 12 };
            g.fillPolygon(exX, exY, 3);
        }

        // Ship body (neon triangle)
        int[] xs = { 0, -SHIP_WIDTH / 2, SHIP_WIDTH / 2 };
        int[] ys = { -SHIP_LENGTH / 2, SHIP_LENGTH / 2, SHIP_LENGTH / 2 };
        Polygon ship = new Polygon(xs, ys, 3);

        g.setColor(SHIP_COLOR);
        g.setStroke(new BasicStroke(2f));
        g.draw(ship);

        // Invulnerability shimmer: a pulsing ring while immune to damage (the
        // post-hit grace window or an active INVULNERABILITY power-up).
        if (isInvulnerable()) {
            double pulse = 0.5 + 0.5 * Math.sin(renderClock * 18.0);
            int ringR = (int) (SHIP_LENGTH * 0.7 + pulse * 3);
            g.setColor(new Color(0, 255, 200, 60 + (int) (120 * pulse)));
            g.setStroke(new BasicStroke(2f));
            g.drawOval(-ringR, -ringR, ringR * 2, ringR * 2);
        }

        g.dispose();
    }

    /**
     * Applies damage only when not currently invulnerable; a successful hit
     * starts the {@link #INVULN_TIME} grace window. Per SPEC, contact/ram damage
     * hits the player but is ignored while the grace timer is active.
     */
    @Override
    public void takeDamage(int amount) {
        if (isInvulnerable()) return;
        super.takeDamage(amount);
        if (alive) {
            invulnTimer = INVULN_TIME;
        }
    }

    /**
     * Activates a temporary power-up (SPEC §9), resetting its countdown to the
     * type's base duration. Re-applying an already-active effect simply refreshes
     * (does not stack) its timer, which is the intended behaviour for pickups.
     */
    public void applyPowerUp(PowerUpType type) {
        if (type == null) return;
        powerTimers.put(type, type.duration);
    }

    /** True while {@code type} is currently active on the player. */
    public boolean hasPowerUp(PowerUpType type) {
        Double t = powerTimers.get(type);
        return t != null && t > 0;
    }

    /**
     * Seconds remaining on an active power-up, or {@code 0} when it is not active.
     * Used by the HUD to show a countdown chip per {@link PowerUpType}.
     */
    public double getPowerUpRemaining(PowerUpType type) {
        Double t = powerTimers.get(type);
        return t == null ? 0.0 : Math.max(0.0, t);
    }

    /**
     * Combined weapon fire-rate multiplier from all active rapid-fire style
     * power-ups (SPEC §9). Lower than 1 speeds up firing; returns 1 when none are
     * active. Multipliers of any cadence-altering power-ups are compounded so a
     * future stacking power-up works without touching this method.
     */
    public double getFireRateMultiplier() {
        double mult = 1.0;
        for (Map.Entry<PowerUpType, Double> e : powerTimers.entrySet()) {
            if (e.getValue() > 0) {
                mult *= e.getKey().fireRateMultiplier;
            }
        }
        return mult;
    }

    /**
     * Restores hit points from a health pickup (SPEC §9 / §14), clamped to the
     * player's current maximum. A dead ship cannot be healed back to life by a
     * pickup (revival is not a SPEC feature), so this is a no-op when the player
     * is no longer {@code alive}.
     *
     * @param amount hit points to restore (non-positive amounts are ignored)
     * @return the number of hit points actually restored
     */
    public int heal(int amount) {
        if (!alive || amount <= 0) return 0;
        int before = health;
        health = Math.min(maxHealth, health + amount);
        return health - before;
    }

    /**
     * True while immune to damage — either inside the post-hit grace window or
     * under an active {@link PowerUpType#INVULNERABILITY} power-up.
     */
    public boolean isInvulnerable() {
        return invulnTimer > 0 || hasPowerUp(PowerUpType.INVULNERABILITY);
    }

    public int getMaxHealth() { return maxHealth; }

    /**
     * Sets the maximum hit points (used to apply permanent health upgrades to a
     * newly started run per SPEC §12). The current health is raised by the same
     * amount so the bonus is felt immediately at the start of a run.
     */
    public void setMaxHealth(int newMax) {
        int capped = Math.max(1, newMax);
        int delta = capped - this.maxHealth;
        this.maxHealth = capped;
        if (delta > 0) {
            this.health = Math.min(this.maxHealth, this.health + delta);
        } else {
            this.health = Math.min(this.health, this.maxHealth);
        }
    }

    /**
     * Resets the player to defaults (for restarting a run). Health refills to the
     * current {@link #maxHealth} so permanent health upgrades carry into the new
     * run, while velocity/heading/invulnerability are cleared.
     */
    public void reset(double x, double y) {
        this.x = x;
        this.y = y;
        this.vx = 0;
        this.vy = 0;
        this.angle = 0;
        this.health = maxHealth;
        this.alive = true;
        this.thrusting = false;
        this.invulnTimer = 0;
        this.powerTimers.clear();
    }
}
