import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * The Pulse Cannon weapon: forward projectiles fired on an independent cooldown.
 * Extends {@link Weapon} for the shared cooldown/damage/lock-on/rank model. Inherits
 * shooter velocity and fires along the shooter heading, <em>unless</em> an enemy is
 * inside its lock cone — in which case it locks on and fires toward that enemy.
 *
 * <p>Rank behaviour (SPEC §7 / §10), driven entirely by the static
 * {@link WeaponType#PULSE_CANNON} table:
 * <ul>
 *   <li>Ranks 1–2: single bolt; damage/range climb.</li>
 *   <li><b>Rank 3 — MULTI-SHOT:</b> a 3-way spread volley ({@code projectiles=3}).</li>
 *   <li>Ranks 4 / 6 / 7: numerical bumps (a 4-shot fan at rank 6).</li>
 *   <li><b>Rank 5 — PIERCING:</b> bolts pass through enemies (see {@link #isPiercing()}).</li>
 *   <li><b>Rank 8 — SPREAD BURST:</b> a six-shot fan.</li>
 * </ul>
 *
 * <p>At rank 1 it fires one 10-damage bolt per ready tick on a 0.25&nbsp;s cadence.
 * Its broad forward fan covers the space just ahead of the ship as the cannon ranks up.
 */
public class PulseCannon extends Weapon {

    private static final double COOLDOWN = 0.25;   // rank-1 seconds between shots
    private static final double TARGETING_RANGE = 480.0; // px (base; rank widens it)
    private static final double CONE_DEGREES = 40.0;     // lock cone width
    private static final Color PIERCING_COLOR = new Color(160, 255, 215);

    public PulseCannon() {
        this(WeaponType.PULSE_CANNON);
    }

    /** Built by {@link WeaponType#create()} for a specific weapon definition. */
    public PulseCannon(WeaponType type) {
        super(type, COOLDOWN, TARGETING_RANGE, CONE_DEGREES);
    }

    /**
     * Refreshes the lock-on state and, if firing is enabled and ready, emits this
     * rank's volley — aimed at the locked enemy when present, otherwise straight
     * ahead, fanned across the rank's spread. Returns the newly spawned projectiles.
     */
    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        // Re-evaluate lock-on every tick so the marker/aim track the nearest enemy.
        acquireTarget(shooter, targets);
        if (!canFire(dt, firing)) return List.of();

        List<Projectile> spawned = new ArrayList<>(getProjectilesPerShot());
        emitVolley(shooter, spawned);
        return spawned;
    }

    @Override
    public boolean isPiercing() { return rank >= 5; }

    /**
     * Spawns this weapon's current volley (one to six bolts) from the shooter's nose.
     * A single shot fires along the locked/heading direction; a multi-shot volley
     * fans the bolts symmetrically about it across {@link #getSpreadDegrees()}.
     */
    private void emitVolley(Entity shooter, List<Projectile> out) {
        double[] base = getLockedDirection(shooter);
        int count = getProjectilesPerShot();
        boolean pierce = isPiercing();
        int damage = getDamage();
        double lifetime = getTargetingRange() / Projectile.BASE_SPEED + 0.06;
        Color color = pierce ? PIERCING_COLOR : type.color;

        for (int i = 0; i < count; i++) {
            double[] dir = getVolleyDirection(base, i);
            out.add(new Projectile(
                    shooter.getNoseX(), shooter.getNoseY(),
                    dir[0], dir[1],
                    shooter.getVx(), shooter.getVy(),
                    lifetime, damage, getName(), pierce, Projectile.BASE_SPEED,
                    Projectile.RADIUS, color));
        }
    }
}
