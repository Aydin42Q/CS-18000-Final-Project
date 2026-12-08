import java.util.List;

/**
 * Abstract superclass for all weapons (Pulse Cannon and any future weapon).
 * It owns the shared timing/cooldown model, damage value, and a generic
 * lock-on targeting model so that every weapon fires on an independent cooldown
 * and emits {@link Projectile}s from an {@link Entity} shooter.
 *
 * <p>Targeting: each weapon defines a targeting {@code range} and a forward
 * {@code coneDegrees} window. On every tick the weapon scans the candidate
 * targets (enemies) and, when one sits inside that cone and within range, it
 * "locks on" and the subclass fires toward the locked target instead of
 * straight ahead. {@code range} and {@code coneDegrees} are deliberately not
 * final so upgrades can widen/extend them. Concrete subclasses call
 * {@link #acquireTarget(Entity, List)} from their {@link #update} and consult
 * {@link #isLockedOn()} / {@link #getLockedDirection(Entity)} to choose a
 * firing direction.
 */
public abstract class Weapon {

    protected final String name;
    protected final double cooldown;   // seconds between shots
    protected final int damage;        // damage each projectile deals

    protected double cooldownTimer = 0;

    /**
     * Multiplier applied to {@link #cooldown} when re-arming after a shot
     * ({@code < 1} = faster firing). The {@link GamePanel} drives this each tick
     * from the shooter's active rapid-fire power-ups (see
     * {@link Player#getFireRateMultiplier()}); defaults to 1.0 (no change).
     */
    protected double fireRateMultiplier = 1.0;

    // --- Targeting / lock-on (mutable so upgrades can modify them) ---
    protected double targetingRange;       // px: how far the lock cone extends
    protected double coneDegrees;          // full angular width of the lock cone
    protected boolean lockedOn = false;    // true when a target currently sits in the cone
    protected double lockedX;              // world position of the locked target
    protected double lockedY;

    /**
     * @param name            display name of the weapon
     * @param cooldown        seconds between shots
     * @param damage          damage per shot
     * @param targetingRange  lock cone range in px (upgradeable)
     * @param coneDegrees     full width of the lock cone in degrees (upgradeable)
     */
    protected Weapon(String name, double cooldown, int damage,
                     double targetingRange, double coneDegrees) {
        this.name = name;
        this.cooldown = cooldown;
        this.damage = damage;
        this.targetingRange = targetingRange;
        this.coneDegrees = coneDegrees;
    }

    /**
     * Ticks the cooldown and, when firing is requested and the weapon is ready,
     * spawns new projectiles from the given shooter. Implementations should first
     * run {@link #acquireTarget(Entity, List)} to refresh the lock state.
     *
     * @param dt      time step in seconds
     * @param firing  whether the owner is currently pulling the trigger
     * @param shooter the entity firing this weapon
     * @param targets candidate entities to lock onto (typically the live enemies)
     * @return the newly spawned projectiles (usually empty or a single burst)
     */
    public abstract List<Projectile> update(double dt, boolean firing, Entity shooter,
                                             List<? extends Entity> targets);

    /**
     * Scans {@code targets} and selects the nearest one that lies within
     * {@code targetingRange} and inside the forward lock cone
     * ({@code coneDegrees} wide, centred on the shooter's heading). Updates
     * {@link #isLockedOn()} and stores the chosen target position for the
     * subclass to aim at. Safe across world-wrap seams.
     *
     * @return true if a target was acquired this tick
     */
    protected boolean acquireTarget(Entity shooter, List<? extends Entity> targets) {
        lockedOn = false;
        if (targets == null || targets.isEmpty()) return false;

        double halfCone = Math.toRadians(coneDegrees) / 2.0;
        double bestDist = Double.MAX_VALUE;
        Entity best = null;

        for (Entity t : targets) {
            if (t == null || !t.isAlive()) continue;
            double dx = World.wrappedDx(shooter.getX(), t.getX());
            double dy = World.wrappedDy(shooter.getY(), t.getY());
            double dist = Math.hypot(dx, dy);
            if (dist > targetingRange) continue;

            // Angle to target in the same convention as Entity.angle (0 = up, +CW).
            double toTarget = Math.atan2(dx, -dy);
            double delta = normalizeAngle(toTarget - shooter.getAngle());
            if (Math.abs(delta) > halfCone) continue;

            // Prefer the closest target inside the cone.
            if (dist < bestDist) {
                bestDist = dist;
                best = t;
            }
        }

        if (best != null) {
            lockedOn = true;
            lockedX = best.getX();
            lockedY = best.getY();
        }
        return lockedOn;
    }

    /**
     * Unit firing direction for the shooter: toward the locked target when
     * {@link #isLockedOn()} is true, otherwise straight along the shooter heading.
     * Returned as {dirX, dirY} for use by {@link Projectile}.
     */
    protected double[] getLockedDirection(Entity shooter) {
        if (lockedOn) {
            double dx = World.wrappedDx(shooter.getX(), lockedX);
            double dy = World.wrappedDy(shooter.getY(), lockedY);
            double len = Math.hypot(dx, dy);
            if (len > 1e-6) return new double[]{dx / len, dy / len};
        }
        return new double[]{Math.sin(shooter.getAngle()), -Math.cos(shooter.getAngle())};
    }

    /** Wraps an angle difference (radians) into [-PI, PI]. */
    private static double normalizeAngle(double a) {
        a = (a + Math.PI) % (2 * Math.PI);
        if (a < 0) a += 2 * Math.PI;
        return a - Math.PI;
    }

    /** Advances the cooldown regardless of firing state. */
    protected void tickCooldown(double dt) {
        cooldownTimer -= dt;
        if (cooldownTimer < 0) cooldownTimer = 0;
    }

    /**
     * The cooldown actually applied after a shot: the base cadence scaled by the
     * current fire-rate multiplier. Subclasses set {@code cooldownTimer} from this
     * instead of the raw {@link #cooldown} so power-ups take effect.
     */
    protected double effectiveCooldown() {
        return cooldown * fireRateMultiplier;
    }

    /**
     * Sets the fire-rate multiplier for this weapon's cooldown (clamped to a sane
     * {@code > 0} range so a stacking effect can never make a weapon fire instantly
     * or freeze). Called by the {@link GamePanel} from the player's power-up state.
     */
    public void setFireRateMultiplier(double mult) {
        if (!Double.isFinite(mult)) mult = 1.0;
        this.fireRateMultiplier = Math.max(0.05, Math.min(5.0, mult));
    }

    /** True when the weapon has finished cooling down and can fire again. */
    protected boolean isReady() {
        return cooldownTimer <= 0;
    }

    /** Clears the cooldown, lock state and any fire-rate effect (run restart). */
    public void reset() {
        cooldownTimer = 0;
        lockedOn = false;
        fireRateMultiplier = 1.0;
    }

    public String getName() { return name; }
    public double getCooldown() { return cooldown; }
    public int getDamage() { return damage; }

    /** True when an enemy currently sits inside this weapon's lock cone. */
    public boolean isLockedOn() { return lockedOn; }
    /** Current lock cone range in px (may be widened by upgrades). */
    public double getTargetingRange() { return targetingRange; }
    /** Half-angle of the lock cone in radians, for drawing the range marker. */
    public double getTargetingHalfCone() { return Math.toRadians(coneDegrees) / 2.0; }
}
