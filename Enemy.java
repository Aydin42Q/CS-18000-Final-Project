import java.util.List;

/**
 * Abstract superclass for hostile ships. Extends {@link Entity} for shared spatial/combat state and adds
 * the pieces every enemy needs: difficulty multipliers, a pursuit
 * steering helper that respects world wrapping, and contact-damage values.
 *
 * <p>Enemies sample their difficulty at spawn. Uniform multipliers of 1.0
 * give the base stats supplied by a concrete subclass.
 */
public abstract class Enemy extends Entity {

    protected final EnemyDifficulty difficulty;

    /** Maximum travel speed in px/s (already scaled). */
    protected double maxSpeed;

    /** Damage dealt to the player on contact/ram, per hit (already scaled). */
    protected int contactDamage;

    /** Starting (scaled) hit points, retained so XP and the HUD can read max health. */
    protected final int maxHealthValue;

    /**
     * Perceived target position and velocity (typically the player). The
     * GamePanel updates these each tick so pursuit/aiming respects world
     * wrapping and can lead a moving target.
     */
    protected double targetX;
    protected double targetY;
    protected double targetVx;
    protected double targetVy;

    /** Creates an enemy with the same multiplier for all base stats. */
    protected Enemy(double x, double y, double radius, int baseHealth,
                    double scale, double maxSpeed, int contactDamage) {
        this(x, y, radius, baseHealth, EnemyDifficulty.uniform(scale), maxSpeed, contactDamage);
    }

    /**
     * @param x,y           spawn position in world coordinates
     * @param radius        unscaled collision radius (px); scaled internally
     * @param baseHealth    unscaled starting health
     * @param difficulty    multipliers for the enemy's base stats
     * @param maxSpeed      unscaled top speed (px/s)
     * @param contactDamage unscaled contact damage
     */
    protected Enemy(double x, double y, double radius, int baseHealth,
                    EnemyDifficulty difficulty, double maxSpeed, int contactDamage) {
        super(x, y, radius * difficulty.size(), Math.max(1, (int) Math.round(baseHealth * difficulty.health())));
        this.difficulty = difficulty;
        this.maxSpeed = maxSpeed * difficulty.speed();
        this.contactDamage = scaledDamage(contactDamage);
        this.maxHealthValue = getHealth();
        // Mass grows with the (already-scaled) radius so larger/tougher enemies
        // are heavier and deflect less on impact.
        setMass((this.radius / 11.0) * (this.radius / 11.0));
    }

    protected final int scaledDamage(int baseDamage) {
        return Math.max(1, (int) Math.round(baseDamage * difficulty.damage()));
    }

    /**
     * Steers this enemy's heading to face a target point using the shortest
     * wrapped path, turning at most {@code turnRate * dt} radians toward it.
     */
    protected void faceToward(double tx, double ty, double turnRate, double dt) {
        double desired = Math.atan2(World.wrappedDx(x, tx), -World.wrappedDy(y, ty));
        double delta = desired - angle;
        // Normalise the angular difference into [-PI, PI].
        delta = (delta + Math.PI) % (2 * Math.PI);
        if (delta < 0) delta += 2 * Math.PI;
        delta -= Math.PI;

        double maxTurn = turnRate * dt;
        if (delta > maxTurn) delta = maxTurn;
        else if (delta < -maxTurn) delta = -maxTurn;
        angle += delta;
    }

    /** Returns the wrapped unit vector pointing from this enemy toward the target. */
    protected double[] directionTo(double tx, double ty) {
        double dx = World.wrappedDx(x, tx);
        double dy = World.wrappedDy(y, ty);
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) return new double[]{0, 0};
        return new double[]{dx / len, dy / len};
    }

    /** Sets the current pursuit/aim target in world coordinates. */
    public void setTarget(double tx, double ty) {
        this.targetX = tx;
        this.targetY = ty;
    }

    /**
     * Sets the pursuit/aim target's position and velocity, allowing subclasses
     * (e.g. the Scout) to lead a moving target.
     */
    public void setTarget(double tx, double ty, double tvx, double tvy) {
        this.targetX = tx;
        this.targetY = ty;
        this.targetVx = tvx;
        this.targetVy = tvy;
    }

    /**
     * Predicts where the target will be in {@code leadTime} seconds (its current
     * position plus velocity × time, wrapped back into the world) so faster
     * attackers can intercept a moving target instead of trailing it.
     */
    protected double[] predictedTarget(double leadTime) {
        return predictedTarget(leadTime, 0.0, 0.0);
    }

    /**
     * Same as {@link #predictedTarget(double)} but estimates the target's
     * velocity as {@code (targetVx + biasVx, targetVy + biasVy)}. Passing a
     * per-enemy random bias makes each attacker "see" the player's motion
     * slightly differently, so a swarm fans out along varied approach paths
     * instead of every member converging identically. The bias's effect
     * scales with the (distance-capped) lead time, so it automatically
     * vanishes at contact and cannot cause a miss.
     */
    protected double[] predictedTarget(double leadTime, double biasVx, double biasVy) {
        double gap = World.wrappedDistance(x, y, targetX, targetY);
        // Cap the lead time by the time it would take to reach the target, so a
        // distant, fast target doesn't produce an extreme extrapolation.
        double t = Math.min(leadTime, gap / Math.max(1.0, maxSpeed));
        return new double[]{
            World.wrapX(targetX + (targetVx + biasVx) * t),
            World.wrapY(targetY + (targetVy + biasVy) * t)
        };
    }

    /** Health multiplier for this enemy's starting stats. */
    public double getScale() { return difficulty.health(); }
    public int getContactDamage() { return contactDamage; }
    public double getMaxSpeed() { return maxSpeed; }

    /** Transfers any shots released during the latest update into the hostile projectile list. */
    void addProjectiles(List<Projectile> enemyProjectiles) { }

    /** Starting (scaled) maximum hit points. */
    public int getMaxHealthValue() { return maxHealthValue; }

    /**
     * Experience granted when this enemy is destroyed (SPEC §9 "Experience crystals" /
     * §10 "XP source: Destroyed enemies"). Derived from the enemy's (difficulty-scaled)
     * max health so tougher enemies and later-phase, scaled spawns drop proportionally
     * more XP — one lever that needs no per-subclass tuning. Subclasses may override
     * for bespoke values.
     */
    public int getXpDrop() {
        return Math.max(1, (int) Math.round(maxHealthValue / 5.0));
    }
}
