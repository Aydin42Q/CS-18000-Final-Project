import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class BeamAndDronesTest {
    @Test
    void beamStaysActiveBetweenDamageTicksAndHitsAcrossTheWrapSeam() {
        PhotonBeam weapon = new PhotonBeam();
        Player ship = new Player(1500, 10);
        Scout target = new Scout(1500, 2910, 1);

        Projectile beam = weapon.update(0, true, ship, List.of()).getFirst();
        assertTrue(beam.collides(target));
        assertTrue(beam.isPiercing());
        assertTrue(beam.piercesAsteroids());
        beam.markStruck(target);

        assertTrue(weapon.update(0.05, true, ship, List.of()).isEmpty());
        assertTrue(beam.isAlive());
        assertFalse(beam.collides(target));

        weapon.setDamageMultiplier(2);
        weapon.update(0.20, true, ship, List.of());
        assertTrue(beam.collides(target));
        assertFalse(beam.hasStruck(target));
        assertEquals(WeaponType.PHOTON_BEAM.damageAt(1) * 2, beam.getDamage());

        weapon.update(0, false, ship, List.of());
        assertFalse(beam.isAlive());
    }

    @Test
    void beamFollowsShipHeadingInsteadOfLockingOntoNearbyTargets() {
        PhotonBeam weapon = new PhotonBeam();
        Player ship = new Player(1500, 1500);
        Scout offset = new Scout(1540, 1245, 1);
        Scout ahead = new Scout(1500, 1245, 1);

        Projectile beam = weapon.update(0, true, ship, List.of(offset)).getFirst();
        assertEquals(0.0, weapon.getTargetingHalfCone());
        assertFalse(weapon.isLockedOn());
        assertTrue(beam.collides(ahead));
        assertFalse(beam.collides(offset));

        ship.angle = Math.atan2(offset.getX() - ship.getX(), ship.getY() - offset.getY());
        weapon.update(0.21, true, ship, List.of(ahead));
        assertFalse(beam.collides(ahead));
        assertTrue(beam.collides(offset));
    }

    @Test
    void beamMilestonesStrengthenTheForwardBeam() {
        PhotonBeam weapon = new PhotonBeam();
        Player ship = new Player(1500, 1500);
        Scout nearLane = new Scout(1518, 1245, 1);
        Scout rear = new Scout(1500, 1740, 1);
        Scout side = new Scout(1720, 1500, 1);

        Projectile beam = weapon.update(0, true, ship, List.of()).getFirst();
        assertFalse(beam.collides(nearLane));

        upgradeTo(weapon, 3);
        weapon.update(0.21, true, ship, List.of());
        assertTrue(beam.collides(nearLane));

        for (int rank : new int[]{5, 8}) {
            upgradeTo(weapon, rank);
            weapon.reset();
            beam = weapon.update(0, true, ship, List.of(side, rear)).getFirst();
            int initialDamage = beam.getDamage();
            weapon.update(0.75, true, ship, List.of(side, rear));
            assertTrue(beam.isAlive(), "Rank 5 should extend the burst");
            assertTrue(beam.getDamage() > initialDamage, "Damage should build during the burst");
            assertTrue(beam.collides(nearLane));
            assertFalse(beam.collides(rear));
            assertFalse(beam.collides(side));
        }
    }

    @Test
    void beamExpiresAndCoolsDownBeforeFiringAnotherBurst() {
        PhotonBeam weapon = new PhotonBeam();
        Player ship = new Player(1500, 1500);
        Scout target = new Scout(1500, 1200, 1);
        Projectile first = weapon.update(0, true, ship, List.of()).getFirst();

        assertTrue(weapon.update(0.60, true, ship, List.of()).isEmpty());
        assertTrue(first.isAlive());
        assertTrue(weapon.update(0.12, true, ship, List.of()).isEmpty());
        assertFalse(first.isAlive());

        assertTrue(weapon.update(0.62, true, ship, List.of()).isEmpty());
        Projectile second = weapon.update(0.10, true, ship, List.of()).getFirst();
        assertNotSame(first, second);
        assertTrue(second.collides(target));
    }

    @Test
    void togglingAutoFireCannotRestartABurstUntilAfterCooldown() {
        PhotonBeam weapon = new PhotonBeam();
        Player ship = new Player(1500, 1500);
        Projectile first = weapon.update(0, true, ship, List.of()).getFirst();

        assertTrue(weapon.update(0.08, false, ship, List.of()).isEmpty());
        assertFalse(first.isAlive());
        assertTrue(weapon.update(0.60, true, ship, List.of()).isEmpty());
        assertEquals(1, weapon.update(0.12, true, ship, List.of()).size());
    }

    @Test
    void rankAndRapidFireShortenTheCooldownBetweenBursts() {
        PhotonBeam weapon = new PhotonBeam();
        Player ship = new Player(1500, 1500);
        upgradeTo(weapon, 8);
        weapon.setFireRateMultiplier(0.5);
        Projectile first = weapon.update(0, true, ship, List.of()).getFirst();

        assertTrue(weapon.update(1.06, true, ship, List.of()).isEmpty());
        assertFalse(first.isAlive());
        assertTrue(weapon.update(0.19, true, ship, List.of()).isEmpty());
        assertEquals(1, weapon.update(0.09, true, ship, List.of()).size());
    }

    @Test
    void droneOrbitsAcrossTheSeamAndHasASeparateCooldownForEachTarget() {
        OrbitalDrones weapon = new OrbitalDrones();
        Player ship = new Player(1500, 10);
        Projectile drone = weapon.update(0, true, ship, List.of()).getFirst();
        assertEquals(1500, drone.getX(), 1e-6);
        assertEquals(World.WORLD_HEIGHT + ship.getY() - weapon.getTargetingRange(), drone.getY(), 1e-6);

        Scout target = new Scout(drone.getX(), drone.getY(), 1);
        assertTrue(drone.collides(target));
        drone.markStruck(target);
        assertFalse(drone.hasStruck(new Scout(drone.getX(), drone.getY(), 1)));

        weapon.update(0.10, false, ship, List.of());
        target.setPosition(drone.getX(), drone.getY());
        assertTrue(drone.hasStruck(target));
        assertFalse(drone.collides(target));

        weapon.update(0.11, true, ship, List.of());
        target.setPosition(drone.getX(), drone.getY());
        assertFalse(drone.hasStruck(target));
        assertTrue(drone.collides(target));
        weapon.reset();
        assertFalse(drone.isAlive());
    }

    @Test
    void droneMilestonesAddDronesInTwoOrbits() {
        OrbitalDrones weapon = new OrbitalDrones();
        Player ship = new Player(1500, 1500);
        Projectile inner = weapon.update(0, true, ship, List.of()).getFirst();

        upgradeTo(weapon, 3);
        assertEquals(1, weapon.update(0, true, ship, List.of()).size());

        upgradeTo(weapon, 5);
        Projectile outer = weapon.update(0, true, ship, List.of()).getFirst();
        assertTrue(radiusFrom(ship, outer) > radiusFrom(ship, inner));
        assertTrue(inner.piercesAsteroids());

        upgradeTo(weapon, 8);
        assertEquals(2, weapon.update(0, true, ship, List.of()).size());
        assertTrue(weapon.update(0, true, ship, List.of()).isEmpty());
    }

    private static void upgradeTo(Weapon weapon, int rank) {
        while (weapon.getRank() < rank) assertTrue(weapon.upgradeRank());
    }

    private static double radiusFrom(Entity center, Entity drone) {
        return World.wrappedDistance(center.getX(), center.getY(), drone.getX(), drone.getY());
    }
}
