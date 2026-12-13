import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

class GuidedWeaponTest {

    @Test
    void missileAcquiresAndSteersAcrossTheWorldSeam() {
        Player shooter = new Player(8, 1500);
        MissileBattery battery = new MissileBattery();
        Projectile missile = battery.update(0.01, true, shooter, List.of()).getFirst();
        Scout enemy = new Scout(World.WORLD_WIDTH - 65, 1410);

        assertEquals(0, missile.getVx(), 1e-9);
        missile.update(0.1, List.of(enemy));

        assertTrue(missile.getVx() < 0, "the track across the left boundary is shorter");
        assertTrue(missile.getVy() < 0, "guidance turns the missile progressively");
    }

    @Test
    void missileKeepsItsLaunchLockUntilTheTargetDies() {
        Player shooter = new Player(1500, 1500);
        Scout ahead = new Scout(1500, 1280);
        Scout toTheSide = new Scout(1560, 1450);
        List<Enemy> targets = List.of(ahead, toTheSide);
        MissileBattery battery = new MissileBattery();
        Projectile missile = battery.update(0.01, true, shooter, targets).getFirst();

        missile.update(0.1, targets);
        assertEquals(0, missile.getVx(), 1e-9);

        ahead.takeDamage(ahead.getHealth());
        missile.update(0.1, targets);
        assertTrue(missile.getVx() > 0);
    }

    @Test
    void missileCanHitACloseTargetOffTheNose() {
        Player shooter = new Player(1500, 1500);
        Scout enemy = new Scout(1600, 1455);
        enemy.radius = 9;
        List<Enemy> targets = List.of(enemy);
        MissileBattery battery = new MissileBattery();
        while (!battery.isMaxRank()) battery.upgradeRank();
        double dt = 1.0 / 60;
        List<Projectile> salvo = battery.update(dt, true, shooter, targets);

        for (int frame = 0; frame < 120; frame++) {
            for (Projectile missile : salvo) {
                missile.update(dt, targets);
                if (missile.isAlive() && missile.collides(enemy)) return;
            }
        }

        fail("the salvo should be able to turn and hit the target in two seconds");
    }

    @Test
    void mineReleasesAftWithShipVelocityAndArmsAfterSettling() {
        Player shooter = new Player(1500, 1500);
        shooter.vx = 120;
        shooter.vy = -40;
        Projectile mine = new MineLayer().update(0.01, true, shooter, List.of()).getFirst();
        Scout enemy = new Scout(mine.getX(), mine.getY());

        assertTrue(mine.getY() > shooter.getY());
        assertEquals(shooter.getVx(), mine.getVx(), 1e-9);
        assertFalse(mine.collides(enemy), "the mine is still arming");

        mine.update(0.5);
        enemy.setPosition(mine.getX(), mine.getY());

        assertTrue(mine.collides(enemy));
        assertTrue(mine.getVx() < shooter.getVx());
    }

    @Test
    void rankThreeMineCanTriggerWithoutDirectContact() {
        Player shooter = new Player(1500, 1500);
        MineLayer layer = new MineLayer();
        Projectile contactFuse = layer.update(0.01, true, shooter, List.of()).getFirst();
        layer.upgradeRank();
        layer.upgradeRank();
        Projectile proximityFuse = layer.update(2.0, true, shooter, List.of()).getFirst();
        contactFuse.update(0.5);
        proximityFuse.update(0.5);
        Scout enemy = new Scout(proximityFuse.getX() + 25, proximityFuse.getY());

        assertFalse(contactFuse.collides(enemy));
        assertTrue(proximityFuse.collides(enemy));
    }
}
