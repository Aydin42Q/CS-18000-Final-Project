import java.awt.*;
import java.util.EnumMap;
import java.util.List;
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

    /**
     * Maximum HP before any run-stat MAX_HEALTH bonuses (base + permanent shop upgrades).
     * {@link #reset()} restores {@code maxHealth} to this so run bonuses never persist,
     * while permanent upgrades (applied via {@link #setMaxHealth}) are retained.
     */
    private int permanentMax = MAX_HEALTH;
    private double permanentSpeedBonus;
    private double permanentThrustMultiplier = 1.0;
    private double permanentTurnMultiplier = 1.0;
    private double permanentMagnetBonus;
    private double permanentDamageBonus;
    private double permanentFireRateBonus;
    private double permanentRapidFireSeconds;
    private double permanentInvulnerabilitySeconds;

    // --- Physics tuning ---
    private static final double THRUST = 280.0;        // acceleration px/s^2
    private static final double TURN_SPEED = 3.6;      // radians/s
    private static final double FRICTION = 0.40;       // velocity damping per second
    public static final double MAX_SPEED = 320.0;      // velocity clamp px/s
    private static final double MAGNET_RADIUS = 150.0; // pickup attraction radius in px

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

    // --- Run-stat bonuses (SPEC §10 "Stat stacking"), accumulated by level-up choices ---
    // These reset every run (via reset()).
    private int maxHealthBonus = 0;   // extra max HP from MAX_HEALTH stat picks
    private double moveSpeedBonus = 0;   // extra top speed (px/s) from MOVE_SPEED picks
    private double magnetBonus = 0;      // extra pickup magnet radius (px) from MAGNET picks
    private double globalDamageBonus = 0; // percent (+) weapon-damage bonus from GLOBAL_DAMAGE picks
    private double fireRateBonus = 0;     // percent (+) faster firing from FIRE_RATE picks
    private double turnRateBonus = 0;
    private double postHitImmunityBonus = 0;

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
        double turn = (getBaseTurnRate() + turnRateBonus) * dt;
        if (left)  angle -= turn;
        if (right) angle += turn;

        // Direction vector (0 rad points up: -Y)
        double dirX = Math.sin(angle);
        double dirY = -Math.cos(angle);

        double thrust = getThrust();
        if (forward) {
            vx += dirX * thrust * dt;
            vy += dirY * thrust * dt;
        }
        if (backward) {
            vx -= dirX * thrust * 0.6 * dt;
            vy -= dirY * thrust * 0.6 * dt;
        }

        // Friction / damping (frame-rate independent)
        double damping = Math.pow(1.0 - FRICTION, dt);
        vx *= damping;
        vy *= damping;

        // Clamp speed to the upgraded top speed.
        double cap = getEffectiveMaxSpeed();
        double speed = Math.hypot(vx, vy);
        if (speed > cap) {
            vx = vx / speed * cap;
            vy = vy / speed * cap;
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
     * starts a grace window based on {@link #INVULN_TIME} plus bonuses. Per SPEC, contact/ram damage
     * hits the player but is ignored while the grace timer is active.
     */
    @Override
    public void takeDamage(int amount) {
        if (isInvulnerable()) return;
        super.takeDamage(amount);
        if (alive) {
            invulnTimer = getBasePostHitImmunityDuration() + postHitImmunityBonus;
        }
    }

    /**
     * Activates a temporary power-up (SPEC §9), refreshing its countdown with the
     * base duration and any purchased bonus for that power-up.
     */
    public void applyPowerUp(PowerUpType type) {
        if (type == null) return;
        double duration = type == PowerUpType.RAPID_FIRE ? getRapidFireDuration() : type.duration;
        powerTimers.put(type, duration);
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
     * Weapon cooldown multiplier from power-ups and fire-rate bonuses.
     * Lower values increase shot frequency.
     */
    public double getFireRateMultiplier() {
        double mult = 1.0;
        for (Map.Entry<PowerUpType, Double> e : powerTimers.entrySet()) {
            if (e.getValue() > 0) {
                mult *= e.getKey().fireRateMultiplier;
            }
        }
        // Permanent and run bonuses increase shot frequency, so divide cooldown by their combined factor.
        return mult / (1.0 + (permanentFireRateBonus + fireRateBonus) / 100.0);
    }

    // --- Run-stat bonuses (SPEC §10) ---------------------------------------------
    //
    // The GamePanel routes a level-up STAT choice through applyStat(StatType, double).
    // Each stat is additive so stacking is well-defined; getters expose the aggregates
    // that the rest of the game consumes.

    /**
     * Applies a run-stat bonus of {@code type} worth {@code value} (already escalated
     * by the {@link UpgradeGenerator}). MAX_HEALTH also heals the ship by the same
     * amount so the increase is felt immediately, mirroring setMaxHealth.
     */
    public void applyStat(StatType type, double value) {
        if (type == null || !Double.isFinite(value) || value <= 0) return;
        switch (type) {
            case MAX_HEALTH -> addMaxHealthBonus((int) Math.round(value));
            case MOVE_SPEED -> moveSpeedBonus += value;
            case MAGNET -> magnetBonus += value;
            case GLOBAL_DAMAGE -> globalDamageBonus += value;
            case FIRE_RATE -> fireRateBonus += value;
            case TURN_RATE -> turnRateBonus += value;
            case POST_HIT_IMMUNITY -> postHitImmunityBonus += value;
        }
    }

    /** Adds flat extra max HP from a MAX_HEALTH stat pick and heals the ship by that much. */
    public void addMaxHealthBonus(int amount) {
        if (amount <= 0) return;
        this.maxHealthBonus += amount;
        // Additive on the CURRENT max so any permanent health upgrade (setMaxHealth)
        // already applied this run is preserved rather than clobbered.
        this.maxHealth += amount;
        this.health = Math.min(this.maxHealth, this.health + amount);
    }

    /** Base top speed plus permanent and run bonuses. */
    public double getEffectiveMaxSpeed() { return MAX_SPEED + permanentSpeedBonus + moveSpeedBonus; }

    /** Global weapon-damage multiplier from permanent and run bonuses. */
    public double getGlobalDamageMultiplier() {
        return 1.0 + (permanentDamageBonus + globalDamageBonus) / 100.0;
    }

    /** Extra pickup magnet radius from permanent and run bonuses. */
    public double getMagnetBonus() { return permanentMagnetBonus + magnetBonus; }

    /** Pickup attraction radius, including permanent and run bonuses. */
    public double getEffectiveMagnetRadius() { return MAGNET_RADIUS + getMagnetBonus(); }

    public double getMoveSpeedBonus() { return moveSpeedBonus; }
    public double getGlobalDamageBonus() { return globalDamageBonus; }
    public double getFireRateBonus() { return fireRateBonus; }
    public int getMaxHealthBonus() { return maxHealthBonus; }

    /** A ship stat's value at run start and the bonus earned during this run. */
    public record ShipStat(String name, double base, double runBonus, String unit) { }

    /** Permanent shop upgrades are included in base values. Timed power-ups are tracked separately. */
    public List<ShipStat> getShipStats() {
        return List.of(
                new ShipStat(StatType.MAX_HEALTH.displayName, permanentMax, maxHealth - permanentMax, "HP"),
                new ShipStat(StatType.MOVE_SPEED.displayName, MAX_SPEED + permanentSpeedBonus, moveSpeedBonus, "px/s"),
                new ShipStat("Weapon Damage Bonus", permanentDamageBonus, globalDamageBonus, "%"),
                new ShipStat("Fire Rate Bonus", permanentFireRateBonus, fireRateBonus, "%"),
                new ShipStat(StatType.MAGNET.displayName, MAGNET_RADIUS + permanentMagnetBonus, magnetBonus, "px"),
                new ShipStat("Thrust", getThrust(), 0, "px/s²"),
                new ShipStat(StatType.TURN_RATE.displayName, getBaseTurnRate(), turnRateBonus, "rad/s"),
                new ShipStat(StatType.POST_HIT_IMMUNITY.displayName, getBasePostHitImmunityDuration(),
                        postHitImmunityBonus, "s"),
                new ShipStat("Rapid Fire Duration", getRapidFireDuration(), 0, "s")
        );
    }

    private double getThrust() { return THRUST * permanentThrustMultiplier; }
    private double getBaseTurnRate() { return TURN_SPEED * permanentTurnMultiplier; }
    private double getBasePostHitImmunityDuration() { return INVULN_TIME + permanentInvulnerabilitySeconds; }
    private double getRapidFireDuration() { return PowerUpType.RAPID_FIRE.duration + permanentRapidFireSeconds; }

    void setPermanentFlightBonuses(double speed, double accelerationPercent, double turnRatePercent) {
        permanentSpeedBonus = speed;
        permanentThrustMultiplier = 1.0 + accelerationPercent / 100.0;
        permanentTurnMultiplier = 1.0 + turnRatePercent / 100.0;
    }

    void setPermanentWeaponBonuses(double damagePercent, double fireRatePercent, double rapidFireSeconds) {
        permanentDamageBonus = damagePercent;
        permanentFireRateBonus = fireRatePercent;
        permanentRapidFireSeconds = rapidFireSeconds;
    }

    void setPermanentSurvivalBonuses(int upgradedMaxHealth, double magnetRadius, double invulnerabilitySeconds) {
        setMaxHealth(upgradedMaxHealth);
        permanentMagnetBonus = magnetRadius;
        permanentInvulnerabilitySeconds = invulnerabilitySeconds;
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
        // Record the permanent ceiling so run-stat MAX_HEALTH bonuses can be stripped
        // on reset() without losing the shop upgrade (called before run bonuses, at
        // run start).
        this.permanentMax = capped;
        if (delta > 0) {
            this.health = Math.min(this.maxHealth, this.health + delta);
        } else {
            this.health = Math.min(this.health, this.maxHealth);
        }
    }

    /**
     * Resets the player to defaults (for restarting a run). Health refills to the
     * permanent maximum (base + permanent shop upgrades), NOT including run-stat
     * bonuses, which are cleared here since run upgrades do not persist (SPEC §10).
     */
    public void reset(double x, double y) {
        this.x = x;
        this.y = y;
        this.vx = 0;
        this.vy = 0;
        this.angle = 0;
        // Strip run-stat bonuses; restore max to the permanent ceiling.
        this.maxHealthBonus = 0;
        this.moveSpeedBonus = 0;
        this.magnetBonus = 0;
        this.globalDamageBonus = 0;
        this.fireRateBonus = 0;
        this.turnRateBonus = 0;
        this.postHitImmunityBonus = 0;
        this.maxHealth = permanentMax;
        this.health = maxHealth;
        this.alive = true;
        this.thrusting = false;
        this.invulnTimer = 0;
        this.powerTimers.clear();
    }
}
