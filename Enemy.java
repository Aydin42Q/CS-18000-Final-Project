
/**
 * Abstract superclass for all hostile entities (Scout, Gunship, Interceptor,
 * Dreadnought). Extends {@link Entity} for shared spatial/combat state and adds
 * the pieces every enemy needs: a difficulty {@code scale} multiplier, a pursuit
 * steering helper that respects world wrapping, and contact-damage values.
 *
 * <p>Per the SPEC, all enemies scale with the run's phase/difficulty. The
 * {@code scale} factor multiplies the base stats supplied by a concrete
 * subclass, so a {@code scale} of 1.0 is the canonical "first encounter" enemy.
 */
public abstract class Enemy extends Entity {

    /** Difficulty multiplier applied to base stats (health, speed, size, damage). */
    protected final double scale;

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

    /**
     * @param x,y           spawn position in world coordinates
     * @param radius        unscaled collision radius (px); scaled internally
     * @param baseHealth    unscaled starting health
     * @param scale         difficulty multiplier (1.0 = base)
     * @param maxSpeed      unscaled top speed (px/s)
     * @param contactDamage unscaled contact damage
     */
    protected Enemy(double x, double y, double radius, int baseHealth,
                    double scale, double maxSpeed, int contactDamage) {
        super(x, y, radius * scale, Math.max(1, (int) Math.round(baseHealth * scale)));
        this.scale = scale;
        this.maxSpeed = maxSpeed * scale;
        this.contactDamage = Math.max(1, (int) Math.round(contactDamage * scale));
        this.maxHealthValue = getHealth();
        // Mass grows with the (already-scaled) radius so larger/tougher enemies
        // are heavier and deflect less on impact.
        setMass((radius / 11.0) * (radius / 11.0));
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

    public double getScale() { return scale; }
    public int getContactDamage() { return contactDamage; }
    public double getMaxSpeed() { return maxSpeed; }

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
