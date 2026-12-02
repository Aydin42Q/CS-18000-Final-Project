import java.util.List;

/**
 * Abstract superclass for all weapons (Pulse Cannon and any future weapon).
 * It owns the shared timing/cooldown model and damage value so that every
 * weapon fires on an independent cooldown and emits {@link Projectile}s from an
 * {@link Entity} shooter. Subclasses implement the specific firing pattern in
 * {@link #update(double, boolean, Entity)}.
 */
public abstract class Weapon {

    protected final String name;
    protected final double cooldown;   // seconds between shots
    protected final int damage;        // damage each projectile deals

    protected double cooldownTimer = 0;

    /**
     * @param name     display name of the weapon
     * @param cooldown seconds between shots
     * @param damage   damage per shot
     */
    protected Weapon(String name, double cooldown, int damage) {
        this.name = name;
        this.cooldown = cooldown;
        this.damage = damage;
    }

    /**
     * Ticks the cooldown and, when firing is requested and the weapon is ready,
     * spawns new projectiles from the given shooter.
     *
     * @param dt      time step in seconds
     * @param firing  whether the owner is currently pulling the trigger
     * @param shooter the entity firing this weapon
     * @return the newly spawned projectiles (usually empty or a single burst)
     */
    public abstract List<Projectile> update(double dt, boolean firing, Entity shooter);

    /** Advances the cooldown regardless of firing state. */
    protected void tickCooldown(double dt) {
        cooldownTimer -= dt;
        if (cooldownTimer < 0) cooldownTimer = 0;
    }

    /** True when the weapon has finished cooling down and can fire again. */
    protected boolean isReady() {
        return cooldownTimer <= 0;
    }

    /** Clears the cooldown (e.g. when a run restarts). */
    public void reset() {
        cooldownTimer = 0;
    }

    public String getName() { return name; }
    public double getCooldown() { return cooldown; }
    public int getDamage() { return damage; }
}
