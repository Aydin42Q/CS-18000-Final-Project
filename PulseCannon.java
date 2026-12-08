import java.util.ArrayList;
import java.util.List;

/**
 * The Pulse Cannon weapon: standard projectiles fired on an independent cooldown.
 * Extends {@link Weapon} for the shared cooldown/damage/lock-on model. Inherits
 * shooter velocity and fires along the shooter heading, <em>unless</em> an enemy is
 * inside its lock cone — in which case it locks on and fires toward that enemy.
 *
 * <p>Per the design brief, the Pulse Cannon locks onto enemies within a 20-degree
 * cone extending {@link #TARGETING_RANGE} px ahead of the ship. That range is a
 * weapon field ({@code targetingRange}) intended to be widened by upgrades.
 */
public class PulseCannon extends Weapon {

    private static final double COOLDOWN = 0.25;   // seconds between shots
    private static final double LIFETIME = 1.4;    // seconds projectile lives
    private static final int DAMAGE = 10;          // damage per pulse

    private static final double TARGETING_RANGE = 650.0; // px (upgradeable base)
    private static final double CONE_DEGREES = 40.0;     // 20-degree lock cone

    public PulseCannon() {
        super("Pulse Cannon", COOLDOWN, DAMAGE, TARGETING_RANGE, CONE_DEGREES);
    }

    /**
     * Refreshes the lock-on state and, if firing is enabled and ready, emits a
     * projectile — aimed at the locked enemy when present, otherwise straight ahead.
     * Returns newly spawned projectiles (usually 0 or 1).
     */
    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        List<Projectile> spawned = new ArrayList<>();

        // Re-evaluate lock-on every tick so the marker/aim track the nearest enemy.
        acquireTarget(shooter, targets);

        tickCooldown(dt);

        if (firing && isReady()) {
            double[] dir = getLockedDirection(shooter);

            Projectile p = new Projectile(
                    shooter.getNoseX(), shooter.getNoseY(),
                    dir[0], dir[1],
                    shooter.getVx(), shooter.getVy(),
                    LIFETIME, getDamage());
            spawned.add(p);
            cooldownTimer = effectiveCooldown(); // respects the rapid-fire power-up
        }
        return spawned;
    }
}
