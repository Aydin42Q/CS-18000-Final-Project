import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §7 (weapons: independent cooldowns, forward firing, lock-on targeting,
 * per-shot damage) and §14 ("Weapon acquisition and rank restrictions" — the
 * behavioural half testable today). Exercises {@link PulseCannon}'s firing model
 * headlessly: it needs only an {@link Entity} shooter and candidate targets.
 */
class WeaponTest {

    private static Player stationaryShooter(double angle) {
        Player p = new Player(1500, 1500);
        p.angle = angle; // protected Entity field, same default package
        return p;
    }

    @Test
    @DisplayName("Pulse Cannon is a named, 10-damage weapon")
    void weaponIdentity() {
        PulseCannon c = new PulseCannon();
        assertEquals("Pulse Cannon", c.getName());
        assertEquals(10, c.getDamage());
        assertTrue(c.getCooldown() > 0);
    }

    @Test
    @DisplayName("Firing while ready spawns exactly one projectile; it carries the weapon's damage")
    void firesOneProjectile() {
        PulseCannon c = new PulseCannon();
        Player shooter = stationaryShooter(0);
        List<Projectile> shots = c.update(0.01, true, shooter, new ArrayList<Entity>());
        assertEquals(1, shots.size());
        assertEquals(10, shots.get(0).getDamage());
    }

    @Test
    @DisplayName("With auto-fire off, no projectiles are spawned")
    void doesNotFireWhenTriggerOff() {
        PulseCannon c = new PulseCannon();
        Player shooter = stationaryShooter(0);
        List<Projectile> shots = c.update(0.01, false, shooter, new ArrayList<Entity>());
        assertTrue(shots.isEmpty());
    }

    @Test
    @DisplayName("Independent cooldown: cannot fire again until the cooldown elapses, then can")
    void cooldownPacesFireRate() {
        PulseCannon c = new PulseCannon();
        Player shooter = stationaryShooter(0);
        double dt = 0.05;

        int fired = c.update(dt, true, shooter, new ArrayList<Entity>()).size();
        assertEquals(1, fired, "first shot immediate");

        // Well inside the 0.25s cooldown: silent.
        int mid = 0;
        for (int i = 0; i < 3; i++) { // 0.15s more
            mid += c.update(dt, true, shooter, new ArrayList<Entity>()).size();
        }
        assertEquals(0, mid, "must not fire while cooling down");

        // Past the cooldown (another 0.15s => 0.30s total): fires once more.
        int later = 0;
        for (int i = 0; i < 3; i++) {
            later += c.update(dt, true, shooter, new ArrayList<Entity>()).size();
        }
        assertEquals(1, later, "should fire again once the cooldown has elapsed");
    }

    @Test
    @DisplayName("Lock-on: an enemy inside the forward cone is acquired and aimed at")
    void locksOntoTargetInCone() {
        PulseCannon c = new PulseCannon();
        // Ship tilted 12 deg right of up; the cone is +/-20 deg, target straight up.
        Player shooter = stationaryShooter(Math.toRadians(12));
        Scout ahead = new Scout(1500, 1200, 1.0); // 300px "north", inside 650 range
        List<Entity> targets = new ArrayList<>();
        targets.add(ahead);

        assertFalse(c.isLockedOn());
        List<Projectile> shots = c.update(0.01, true, shooter, targets);
        assertTrue(c.isLockedOn(), "enemy inside cone/range should be locked");
        assertEquals(1, shots.size());

        // The shot flies toward the target (straight up, vx ~ 0), NOT along the
        // 12-degree heading (which would give vx ~ 0.2 * BASE_SPEED).
        Projectile p = shots.get(0);
        assertTrue(Math.abs(p.getVx()) < 1.0,
                "locked shot should aim at the target, vx was " + p.getVx());
        assertTrue(p.getVy() < 0);
    }

    @Test
    @DisplayName("No lock-on outside the cone; shots then follow the ship heading")
    void noLockOutsideCone() {
        PulseCannon c = new PulseCannon();
        Player shooter = stationaryShooter(0); // facing up
        Scout toTheSide = new Scout(1800, 1500, 1.0); // 90 deg off the heading
        List<Entity> targets = new ArrayList<>();
        targets.add(toTheSide);

        c.update(0.01, false, shooter, targets);
        assertFalse(c.isLockedOn(), "target outside the cone must not be acquired");

        List<Projectile> shots = c.update(0.30, true, shooter, targets);
        assertEquals(1, shots.size());
        // Un-locked fire follows heading (0 rad = up): vy < 0, vx ~ 0.
        Projectile p = shots.get(0);
        assertTrue(p.getVy() < 0);
        assertEquals(0, p.getVx(), 1e-6);
    }

    @Test
    @DisplayName("Dead enemies are never acquired as targets")
    void ignoresDeadTargets() {
        PulseCannon c = new PulseCannon();
        Player shooter = stationaryShooter(0);
        Scout corpse = new Scout(1500, 1200, 1.0);
        corpse.takeDamage(corpse.getHealth()); // kill it
        List<Entity> targets = new ArrayList<>();
        targets.add(corpse);

        c.update(0.01, true, shooter, targets);
        assertFalse(c.isLockedOn());
    }

    @Test
    @DisplayName("reset() clears the cooldown so a restarted run can fire immediately")
    void resetClearsCooldown() {
        PulseCannon c = new PulseCannon();
        Player shooter = stationaryShooter(0);
        assertEquals(1, c.update(0.01, true, shooter, new ArrayList<Entity>()).size());
        assertEquals(0, c.update(0.01, true, shooter, new ArrayList<Entity>()).size()); // cooling
        c.reset();
        assertEquals(1, c.update(0.01, true, shooter, new ArrayList<Entity>()).size());
    }
}
