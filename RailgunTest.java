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
    void rankOneFiresImmediatelyThenWaitsTwoAndAHalfSeconds() {
        Railgun railgun = new Railgun();
        Player shooter = new Player(1500, 1500);

        assertEquals(1, railgun.update(0.0, true, shooter, List.of()).size());
        assertTrue(railgun.update(2.25, true, shooter, List.of()).isEmpty());
        assertEquals(1, railgun.update(0.25, true, shooter, List.of()).size());
        assertEquals(1, railgun.update(2.5, true, shooter, List.of()).size());
    }

    @Test
    void railPrioritizesTheReachableEnemyWithTheMostHealthRemaining() {
        Railgun railgun = new Railgun();
        Player shooter = new Player(1500, 1500);
        Dreadnought wounded = new Dreadnought(1500, 1390);
        wounded.takeDamage(wounded.getHealth() - 10);
        Scout healthy = new Scout(1700, 1500);
        Dreadnought outOfRange = new Dreadnought(2500, 1500);

        Projectile bolt = railgun.update(0, true, shooter, List.of(wounded, healthy, outOfRange)).getFirst();
        assertSame(healthy, railgun.getLockedTarget());
        assertTrue(bolt.getVx() > 0);
    }

    @Test
    void railUsesDistanceToBreakAHealthTie() {
        Railgun railgun = new Railgun();
        Player shooter = new Player(1500, 1500);
        Scout farther = new Scout(1500, 1900);
        Scout nearer = new Scout(1650, 1500);

        railgun.update(0, true, shooter, List.of(farther, nearer));
        assertSame(nearer, railgun.getLockedTarget());
    }

    @Test
    void railLeadsATargetBehindTheShipAcrossTheWrapSeam() {
        Railgun railgun = new Railgun();
        Player shooter = new Player(35, 1450);
        shooter.vx = -60;
        shooter.vy = -130;
        Scout target = new Scout(2990, 1690);
        target.vx = 190;
        target.vy = 80;

        Projectile bolt = railgun.update(0, true, shooter, List.of(target)).getFirst();
        assertTrue(railgun.isLockedOn());
        assertTrue(bolt.getVy() > 0, "The bolt should fly behind the ship");

        double dt = 1.0 / 120.0;
        for (int i = 0; i < 110; i++) {
            target.setPosition(target.getX() + target.getVx() * dt, target.getY() + target.getVy() * dt);
            bolt.update(dt);
            if (bolt.collides(target)) {
                assertTrue(target.getX() < 100, "The target should cross the seam before impact");
                return;
            }
        }
        fail("The rail shot should intercept the moving target");
    }

    @Test
    void railSkipsAHigherHealthTargetThatWouldOutlastTheBolt() {
        Railgun railgun = new Railgun();
        Player shooter = new Player(1500, 1500);
        shooter.vy = -320;
        Dreadnought escaping = new Dreadnought(1500, 2080);
        escaping.vy = 520;
        Scout reachable = new Scout(1500, 720);

        Projectile bolt = railgun.update(0, true, shooter, List.of(escaping, reachable)).getFirst();
        assertSame(reachable, railgun.getLockedTarget());
        assertTrue(bolt.getVy() < 0);
    }

    @Test
    void railFiresAlongTheNoseWhenEnemiesAreDeadOrOutOfRange() {
        Railgun railgun = new Railgun();
        Player shooter = new Player(1500, 1500);
        Scout dead = new Scout(1560, 1510);
        dead.takeDamage(dead.getHealth());
        Scout far = new Scout(1500, 2690);

        Projectile bolt = railgun.update(0, true, shooter, List.of(dead, far)).getFirst();
        assertFalse(railgun.isLockedOn());
        assertEquals(0.0, bolt.getVx(), 1e-9);
        assertTrue(bolt.getVy() < 0);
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
