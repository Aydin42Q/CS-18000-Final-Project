import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

class RailgunTest {

    private static List<Projectile> fireAtRank(int rank, Player shooter) {
        Weapon weapon = WeaponType.RAILGUN.create();
        while (weapon.getRank() < rank) {
            assertTrue(weapon.upgradeRank());
        }
        return weapon.update(0.0, true, shooter, List.of());
    }

    @Test
    void railSweepsPastAHitAcrossTheWorldSeam() {
        Player shooter = new Player(1500, 35);
        Projectile bolt = fireAtRank(1, shooter).getFirst();
        double targetY = World.wrapY(bolt.getY() - 50);
        Scout inPath = new Scout(bolt.getX(), targetY, 1.0);
        Scout besidePath = new Scout(bolt.getX() + 40, targetY, 1.0);

        assertFalse(bolt.collides(inPath));
        bolt.update(0.08);
        assertTrue(World.wrappedDistance(bolt.getX(), bolt.getY(), inPath.getX(), inPath.getY())
                > bolt.getRadius() + inPath.getRadius());
        assertTrue(bolt.collides(inPath));
        assertFalse(bolt.collides(besidePath));
    }

    @Test
    void earlyRailOnlyHitsScoutsBeforeTheBlockingAsteroid() {
        Player shooter = new Player(1500, 1500);
        shooter.angle = Math.PI / 2;
        Projectile bolt = fireAtRank(1, shooter).getFirst();
        double x = bolt.getX();
        double y = bolt.getY();
        Scout before = new Scout(x - 3, y - 13, 1.0);
        Scout behind = new Scout(x + 20, y - 8, 1.0);
        Asteroid asteroid = new Asteroid(x + 7, y + 17, 1.0);
        asteroid.radius = 14;

        bolt.update(1.0 / 60);
        assertTrue(bolt.collides(behind));
        assertSame(asteroid, bolt.limitSweepAtAsteroid(List.of(asteroid)));
        assertTrue(bolt.collides(before));
        assertFalse(bolt.collides(behind));

        assertNull(bolt.limitSweepAtAsteroid(List.of()));
        assertTrue(bolt.collides(behind));

        Projectile upgraded = fireAtRank(3, shooter).getFirst();
        upgraded.update(1.0 / 60);
        assertNull(upgraded.limitSweepAtAsteroid(List.of(asteroid)));
        assertTrue(upgraded.collides(asteroid));
        assertTrue(upgraded.collides(behind));
    }

    @Test
    void railMilestonesPassAsteroidsAndIncreaseCoverage() {
        Player shooter = new Player(1500, 1500);
        Projectile early = fireAtRank(1, shooter).getFirst();
        assertTrue(early.isPiercing());
        assertFalse(early.piercesAsteroids());
        assertTrue(fireAtRank(3, shooter).getFirst().piercesAsteroids());

        List<Projectile> doubleBolts = fireAtRank(5, shooter);
        assertEquals(2, doubleBolts.size());
        List<Projectile> wideBolts = fireAtRank(8, shooter);
        assertEquals(2, wideBolts.size());
        assertTrue(wideBolts.getFirst().getRadius() > doubleBolts.getFirst().getRadius());
    }
}
