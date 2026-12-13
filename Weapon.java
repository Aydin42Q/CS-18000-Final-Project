import java.util.List;

/**
 * Abstract superclass for all weapons.
 * It owns the shared timing/cooldown model, the rank-driven stat model, and a
 * generic lock-on targeting model so that every weapon fires on an independent
 * cooldown and emits {@link Projectile}s from an {@link Entity} shooter.
 *
 * <p><b>Ranks (SPEC §7 / §10):</b> a weapon improves by increasing its {@code rank}
 * toward {@link WeaponType#MAX_RANK}. All rank statistics are read from the weapon's
 * static {@link WeaponType} table, so upgrades are deterministic and consistent
 * (unlike randomized stat offers). Milestone ranks (3/5/8) additionally change the
 * firing model. Each concrete subclass implements its weapon's milestones.
 *
 * <p><b>Global scaling:</b> run stat upgrades such as {@code GLOBAL_DAMAGE} are pushed
 * in via {@link #setDamageMultiplier(double)} each tick, layered on top of the rank
 * damage. Rapid-fire power-ups keep using {@link #setFireRateMultiplier(double)}.
 *
 * <p>Targeting: each weapon defines a targeting {@code range} and a forward
 * {@code coneDegrees} window. On every tick the weapon scans the candidate targets
 * (enemies) and, when one sits inside that cone and within range, it "locks on" and
 * the subclass fires toward the locked target. Forward-facing weapons call
 * {@link #acquireTarget(Entity, List)} from their {@link #update}.
 */
public abstract class Weapon {

    /** The static definition (name, colour, per-rank stat tables) backing this weapon. */
    protected final WeaponType type;
    /** Current improvement level, 1..{@link WeaponType#MAX_RANK}. */
    protected int rank = 1;

    // --- Base (rank-1) tuning supplied by the subclass ---
    protected final double baseCooldown;       // seconds between shots at rank 1
    protected final double baseTargetingRange; // px lock range at rank 1
    protected final double coneDegrees;        // full angular width of the lock cone

    protected double cooldownTimer = 0;

    /**
     * Multiplier applied by active rapid-fire power-ups ({@code < 1} = faster).
     * Driven each tick by the {@link GamePanel} from {@link Player#getFireRateMultiplier()}.
     */
    protected double fireRateMultiplier = 1.0;

    /**
     * Multiplier applied to per-shot damage by the global-damage run stat
     * ({@code > 1} = stronger). Driven each tick from the {@link Player}.
     */
    protected double damageMultiplier = 1.0;

    private Entity lockedTarget;

    /**
     * @param type              the weapon's static catalogue entry
     * @param baseCooldown      rank-1 seconds between shots
     * @param baseTargetingRange rank-1 lock cone range in px
     * @param coneDegrees       full width of the lock cone in degrees
     */
    protected Weapon(WeaponType type, double baseCooldown,
                     double baseTargetingRange, double coneDegrees) {
        this.type = type;
        this.baseCooldown = baseCooldown;
        this.baseTargetingRange = baseTargetingRange;
        this.coneDegrees = coneDegrees;
    }

    /**
     * Ticks the cooldown and, when firing is requested and the weapon is ready,
     * produces new projectiles or effects for the given shooter.
     *
     * @return the newly spawned projectiles (a burst may be several)
     */
    public abstract List<Projectile> update(double dt, boolean firing, Entity shooter,
                                             List<? extends Entity> targets);

    /**
     * Scans targets within range and the lock cone. Higher priority wins,
     * with distance breaking ties. Safe across world-wrap seams.
     */
    protected boolean acquireTarget(Entity shooter, List<? extends Entity> targets) {
        lockedTarget = null;
        if (targets == null || targets.isEmpty()) return false;

        double range = getTargetingRange();
        double halfCone = Math.toRadians(coneDegrees) / 2.0;
        double bestDist = Double.MAX_VALUE;
        int bestPriority = Integer.MIN_VALUE;

        for (Entity t : targets) {
            if (t == null || !t.isAlive()) continue;
            double dx = World.wrappedDx(shooter.getX(), t.getX());
            double dy = World.wrappedDy(shooter.getY(), t.getY());
            double dist = Math.hypot(dx, dy);
            if (dist > range) continue;

            // Angle to target in the same convention as Entity.angle (0 = up, +CW).
            double toTarget = Math.atan2(dx, -dy);
            double delta = normalizeAngle(toTarget - shooter.getAngle());
            if (Math.abs(delta) > halfCone) continue;

            int priority = targetPriority(t);
            boolean preferred = priority > bestPriority || (priority == bestPriority && dist < bestDist);
            if (preferred && canLockOn(shooter, t)) {
                bestPriority = priority;
                bestDist = dist;
                lockedTarget = t;
            }
        }

        return isLockedOn();
    }

    /** Weapons can prioritize particular targets before comparing distance. */
    protected int targetPriority(Entity target) { return 0; }

    /** Allows weapons with a travel limit to reject targets their shots cannot reach. */
    protected boolean canLockOn(Entity shooter, Entity target) { return true; }

    protected Entity getLockedTarget() { return lockedTarget; }

    /**
     * Unit firing direction for the shooter: toward the locked target when
     * {@link #isLockedOn()}, otherwise straight along the shooter heading.
     */
    protected double[] getLockedDirection(Entity shooter) {
        if (lockedTarget != null) {
            double dx = World.wrappedDx(shooter.getX(), lockedTarget.getX());
            double dy = World.wrappedDy(shooter.getY(), lockedTarget.getY());
            double len = Math.hypot(dx, dy);
            if (len > 1e-6) return new double[]{dx / len, dy / len};
        }
        return new double[]{Math.sin(shooter.getAngle()), -Math.cos(shooter.getAngle())};
    }

    /** Rotates a unit direction {@code (dx,dy)} by {@code radians}. */
    protected static double[] rotateDir(double dx, double dy, double radians) {
        double c = Math.cos(radians), s = Math.sin(radians);
        return new double[]{dx * c - dy * s, dx * s + dy * c};
    }

    /** A direction in the current rank's symmetric volley, indexed from left to right. */
    protected double[] getVolleyDirection(double[] center, int index) {
        int count = getProjectilesPerShot();
        if (count == 1) return center;
        double offset = index / (double) (count - 1) - 0.5;
        return rotateDir(center[0], center[1], offset * Math.toRadians(getSpreadDegrees()));
    }

    /** Wraps an angle difference (radians) into [-PI, PI]. */
    protected static double normalizeAngle(double a) {
        a = (a + Math.PI) % (2 * Math.PI);
        if (a < 0) a += 2 * Math.PI;
        return a - Math.PI;
    }

    /** Advances the cooldown regardless of firing state. */
    protected void tickCooldown(double dt) {
        cooldownTimer -= dt;
        if (cooldownTimer < 0) cooldownTimer = 0;
    }

    /** Advances the cooldown and commits it when an enabled weapon is ready to fire. */
    protected boolean canFire(double dt, boolean firing) {
        tickCooldown(dt);
        if (!firing || !isReady()) return false;
        cooldownTimer = effectiveCooldown();
        return true;
    }

    /**
     * The cooldown actually applied after a shot: the rank cadence scaled by the
     * current fire-rate power-up multiplier.
     */
    protected double effectiveCooldown() {
        return baseCooldown * type.cooldownMultAt(rank) * fireRateMultiplier;
    }

    /** Sets the fire-rate multiplier for this weapon's cooldown (clamped to a sane range). */
    public void setFireRateMultiplier(double mult) {
        if (!Double.isFinite(mult)) mult = 1.0;
        this.fireRateMultiplier = Math.max(0.05, Math.min(5.0, mult));
    }

    /** Sets the global damage multiplier applied to each shot (from the {@code GLOBAL_DAMAGE} stat). */
    public void setDamageMultiplier(double mult) {
        if (!Double.isFinite(mult) || mult <= 0) mult = 1.0;
        this.damageMultiplier = mult;
    }

    /** True when the weapon has finished cooling down and can fire again. */
    protected boolean isReady() {
        return cooldownTimer <= 0;
    }

    /**
     * Raises this weapon one rank toward {@link WeaponType#MAX_RANK}.
     * @return {@code true} if the rank actually increased (false when already maxed)
     */
    public boolean upgradeRank() {
        if (rank >= WeaponType.MAX_RANK) return false;
        rank++;
        return true;
    }

    /** Clears the cooldown, lock state and transient multipliers (run restart). */
    public void reset() {
        cooldownTimer = 0;
        lockedTarget = null;
        fireRateMultiplier = 1.0;
        damageMultiplier = 1.0;
    }

    // --- Read-only stat views (rank + global multipliers composed) ---

    /** The per-shot damage at the current rank, scaled by the global damage stat. */
    public int getDamage() {
        return Math.max(1, (int) Math.round(type.damageAt(rank) * damageMultiplier));
    }

    /** Rank-indexed projectile count for the next volley (the multi-shot milestones raise this). */
    public int getProjectilesPerShot() {
        return type.projectilesAt(rank);
    }

    /** Total angular spread (degrees) across a volley; 0 for a single shot. */
    public double getSpreadDegrees() {
        return type.spreadDegreesAt(rank);
    }

    /** Whether this weapon's shots pass through enemies. */
    public boolean isPiercing() { return false; }

    public WeaponType getType() { return type; }
    public int getRank() { return rank; }
    public boolean isMaxRank() { return rank >= WeaponType.MAX_RANK; }
    public String getName() { return type.displayName; }
    public double getCooldown() { return baseCooldown; }

    /** True when an enemy currently sits inside this weapon's lock cone. */
    public boolean isLockedOn() { return lockedTarget != null; }
    /** Current lock cone range in px (base widened by the rank's range bonus). */
    public double getTargetingRange() { return baseTargetingRange + type.rangeBonusAt(rank); }
    /** Half-angle of the lock cone in radians, for drawing the range marker. */
    public double getTargetingHalfCone() { return Math.toRadians(coneDegrees) / 2.0; }
}
