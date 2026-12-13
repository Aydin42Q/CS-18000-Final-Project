import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.util.List;

import org.junit.jupiter.api.Test;

class PointDefenseTest {

    private static Weapon weaponAtRank(int rank) {
        Weapon weapon = WeaponType.POINT_DEFENSE.create();
        while (weapon.getRank() < rank) assertTrue(weapon.upgradeRank());
        return weapon;
    }

    @Test
    void targetsBehindTheShipAcrossTheSeamAndWaitsForALiveTarget() {
        Weapon weapon = weaponAtRank(1);
        Player ship = new Player(1500, 2970);
        Scout behind = new Scout(1500, 30, 1.0);
        Scout distant = new Scout(1500, 2780, 1.0);
        Scout dead = new Scout(1500, 2980, 1.0);
        dead.despawn();

        assertTrue(weapon.update(0, true, ship, List.of(dead, distant)).isEmpty());
        assertTrue(weapon.update(0, false, ship, List.of(behind)).isEmpty());
        List<Projectile> pulses = weapon.update(0, true, ship, List.of(dead, distant, behind));
        assertEquals(1, pulses.size());
        assertTrue(pulses.getFirst().collides(behind));
        assertFalse(pulses.getFirst().collides(dead));
        assertFalse(pulses.getFirst().collides(distant));

        assertTrue(weapon.update(0.2, true, ship, List.of(behind)).isEmpty());
        assertEquals(1, weapon.update(0.21, true, ship, List.of(behind)).size());
    }

    @Test
    void rankThreeAndEightLockDistinctNearestEnemies() {
        Player ship = new Player(1500, 1500);
        Scout nearest = new Scout(1470, 1500, 1.0);
        Scout next = new Scout(1500, 1435, 1.0);
        Scout third = new Scout(1590, 1500, 1.0);
        Scout farthest = new Scout(1500, 1620, 1.0);
        List<Scout> candidates = List.of(farthest, next, third, nearest);

        assertTargets(weaponAtRank(1).update(0, true, ship, candidates), nearest);
        assertTargets(weaponAtRank(3).update(0, true, ship, candidates), nearest, next);
        assertTargets(weaponAtRank(8).update(0, true, ship, candidates), nearest, next, third);
    }

    @Test
    void rankFiveRewardsTargetsAtOrInsideHalfRange() {
        Player ship = new Player(1500, 1500);
        Weapon weapon = weaponAtRank(5);
        double range = weapon.getTargetingRange();
        Scout close = new Scout(ship.getX() + range / 2, ship.getY(), 1.0);
        Scout far = new Scout(ship.getX() - range, ship.getY(), 1.0);

        Weapon earlier = weaponAtRank(4);
        Projectile standard = earlier.update(0, true, ship, List.of(close)).getFirst();
        assertEquals(earlier.getDamage(), standard.getDamage());

        List<Projectile> pulses = weapon.update(0, true, ship, List.of(far, close));
        assertTargets(pulses, close, far);
        assertEquals(Math.round(weapon.getDamage() * 1.5), pulseHitting(pulses, close).getDamage());
        assertEquals(weapon.getDamage(), pulseHitting(pulses, far).getDamage());
    }

    @Test
    void pulseDealsDamageOnItsFirstFrameAndRemainsVisibleBriefly() {
        Weapon weapon = weaponAtRank(1);
        Player ship = new Player(1500, 1500);
        Scout target = new Scout(1500, 1410, 1.0);
        Projectile pulse = weapon.update(0, true, ship, List.of(target)).getFirst();

        pulse.update(1.0 / 60);
        assertTrue(pulse.collides(target));
        pulse.markStruck(target);
        assertTrue(pulse.hasStruck(target));

        pulse.update(1.0 / 60);
        assertFalse(pulse.collides(target));
        assertTrue(pulse.isAlive());
        pulse.update(0.15);
        assertFalse(pulse.isAlive());
    }

    @Test
    void interceptsTheIncomingShotAcrossASeamBeforeZappingAnEnemy() {
        PointDefense weapon = new PointDefense();
        Player ship = new Player(1500, 20);
        Scout enemy = new Scout(1540, 20);
        Projectile incoming = hostileShot(1500, 2940);
        Projectile receding = hostileShot(1500, 65);
        Projectile passing = hostileShot(1585, 2930);
        weapon.trackHostileProjectiles(List.of(receding, incoming, passing));

        assertTrue(weapon.update(0, false, ship, List.of(enemy)).isEmpty());
        assertTrue(incoming.isAlive());
        Projectile interception = weapon.update(0, true, ship, List.of(enemy)).getFirst();
        assertFalse(incoming.isAlive());
        assertTrue(receding.isAlive());
        assertTrue(passing.isAlive());
        assertFalse(interception.collides(enemy));

        assertTrue(weapon.update(0.20, true, ship, List.of(enemy)).isEmpty());
        assertTrue(weapon.update(0.21, true, ship, List.of(enemy)).getFirst().collides(enemy));
    }

    private static Projectile hostileShot(double x, double y) {
        return new Projectile(x, y, 0, 420, 1.0, 10, "Test shot", false, 4, Color.ORANGE);
    }

    private static void assertTargets(List<Projectile> pulses, Scout... targets) {
        assertEquals(targets.length, pulses.size());
        for (Scout target : targets) {
            assertEquals(1, pulses.stream().filter(pulse -> pulse.collides(target)).count());
        }
    }

    private static Projectile pulseHitting(List<Projectile> pulses, Scout target) {
        return pulses.stream().filter(pulse -> pulse.collides(target)).findFirst().orElseThrow();
    }
}
