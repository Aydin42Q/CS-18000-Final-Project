import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §7 (weapons: projectile velocity inherits ship velocity, minimum speed
 * protection) and §14 ("Projectile velocity"). Verifies {@link Projectile}
 * construction math and its lifetime-based despawn. No window required.
 */
class ProjectileTest {

    private static double speed(double vx, double vy) {
        return Math.hypot(vx, vy);
    }

    @Test
    @DisplayName("A stationary shooter yields a projectile at the base muzzle speed")
    void baseSpeedWhenShipStill() {
        Projectile p = new Projectile(100, 100, 0, -1, 0, 0, 1.0, 10);
        assertEquals(Projectile.BASE_SPEED, speed(p.getVx(), p.getVy()), 1e-6);
        // Direction (0,-1) = straight up: vy should be negative, vx ~ 0.
        assertEquals(0, p.getVx(), 1e-6);
        assertTrue(p.getVy() < 0);
    }

    @Test
    @DisplayName("Projectile inherits the shooter's velocity (added to muzzle velocity)")
    void inheritsShipVelocity() {
        // Firing up (dir 0,-1) while the ship moves right at +100.
        Projectile p = new Projectile(100, 100, 0, -1, 100, 0, 1.0, 10);
        assertEquals(100, p.getVx(), 1e-6, "ship vx should carry into the projectile");
        assertEquals(-Projectile.BASE_SPEED, p.getVy(), 1e-6);
    }

    @Test
    @DisplayName("Firing against strong opposing momentum is floored at MIN_SPEED")
    void minimumSpeedFloor() {
        // Muzzle points up (-Y, speed 520) but the ship moves down fast (+700 vy),
        // so the raw sum (-180) is slower than MIN_SPEED and must be re-normalised.
        Projectile p = new Projectile(100, 100, 0, -1, 0, 700, 1.0, 10);
        double sp = speed(p.getVx(), p.getVy());
        assertTrue(sp >= Projectile.MIN_SPEED - 1e-6,
                "speed must respect the minimum floor, was " + sp);
        assertEquals(Projectile.MIN_SPEED, sp, 1e-6);
    }

    @Test
    @DisplayName("A projectile despawns once its lifetime elapses")
    void expiresAfterLifetime() {
        Projectile p = new Projectile(100, 100, 0, -1, 0, 0, 0.5, 10);
        assertTrue(p.isAlive());
        double dt = 0.1;
        int ticks = 0;
        while (p.isAlive() && ticks < 100) {
            p.update(dt);
            ticks++;
        }
        assertFalse(p.isAlive(), "should expire after ~0.5s of updates");
        // Roughly 5 ticks (0.5/0.1) rather than something wildly off.
        assertTrue(ticks >= 4 && ticks <= 7, "expired in an unexpected number of ticks: " + ticks);
    }

    @Test
    @DisplayName("Projectile records and reports its damage value")
    void carriesDamage() {
        Projectile p = new Projectile(0, 0, 1, 0, 0, 0, 1.0, 27);
        assertEquals(27, p.getDamage());
    }
}
