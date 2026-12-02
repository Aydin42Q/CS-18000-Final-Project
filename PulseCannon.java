import java.util.ArrayList;
import java.util.List;

/**
 * The Pulse Cannon weapon: standard forward projectiles fired on an independent
 * cooldown. Extends {@link Weapon} for the shared cooldown/damage model. Inherits
 * shooter velocity and fires along the shooter heading.
 */
public class PulseCannon extends Weapon {

    private static final double COOLDOWN = 0.25;   // seconds between shots
    private static final double LIFETIME = 1.4;    // seconds projectile lives
    private static final int DAMAGE = 10;          // damage per pulse

    public PulseCannon() {
        super("Pulse Cannon", COOLDOWN, DAMAGE);
    }

    /**
     * Advances the cooldown and, if firing is enabled and ready, emits a projectile.
     * Returns newly spawned projectiles (usually 0 or 1).
     */
    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter) {
        List<Projectile> spawned = new ArrayList<>();
        tickCooldown(dt);

        if (firing && isReady()) {
            double dirX = Math.sin(shooter.getAngle());
            double dirY = -Math.cos(shooter.getAngle());

            Projectile p = new Projectile(
                    shooter.getNoseX(), shooter.getNoseY(),
                    dirX, dirY,
                    shooter.getVx(), shooter.getVy(),
                    LIFETIME);
            spawned.add(p);
            cooldownTimer = COOLDOWN;
        }
        return spawned;
    }
}
