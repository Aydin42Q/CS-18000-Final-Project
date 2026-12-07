import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §8 (enemies: the Scout "pursues the player"), §7/scaling (§11 difficulty
 * scale) and §14 ("enemy logic"). Verifies {@link Scout} stat scaling, its
 * seek-pursuit behaviour across a stationary and moving target, wrap-seam
 * pursuit, and its velocity-scaled ram damage — all headlessly.
 */
class ScoutTest {

    private static final double DT = 1.0 / 60.0;

    @Test
    @DisplayName("Difficulty scale multiplies base health, radius and top speed")
    void statScaling() {
        Scout base = new Scout(1500, 1500, 1.0);
        Scout tough = new Scout(1500, 1500, 2.0);
        assertEquals(30, base.getHealth());
        assertEquals(60, tough.getHealth(), "2x scale should double HP");
        assertEquals(base.getRadius() * 2.0, tough.getRadius(), 1e-9);
        assertEquals(base.getMaxSpeed() * 2.0, tough.getMaxSpeed(), 1e-9);
        assertEquals(2.0, tough.getScale(), 1e-9);
    }

    @Test
    @DisplayName("A fractional scale can never drop health below 1")
    void healthNeverBelowOne() {
        Scout s = new Scout(1500, 1500, 0.01);
        assertTrue(s.getHealth() >= 1);
    }

    @Test
    @DisplayName("Scout pursues its target: the wrapped gap closes over time")
    void pursuesTarget() {
        Scout s = new Scout(1000, 1000, 1.0);
        double tx = 1400, ty = 1000;
        double d0 = World.wrappedDistance(s.getX(), s.getY(), tx, ty);
        for (int i = 0; i < 180; i++) { // ~3 seconds
            s.setTarget(tx, ty, 0, 0);
            s.update(DT);
        }
        double d1 = World.wrappedDistance(s.getX(), s.getY(), tx, ty);
        assertTrue(d1 < d0 - 50.0,
                "scout should close on the target: " + d0 + " -> " + d1);
    }

    @Test
    @DisplayName("Pursuit respects world wrapping: chases across the seam the short way")
    void pursuesAcrossSeam() {
        Scout s = new Scout(100, 1500, 1.0);
        double tx = 2800, ty = 1500; // 300px away via the left-edge seam, not 2700
        double d0 = World.wrappedDistance(s.getX(), s.getY(), tx, ty);
        assertEquals(300.0, d0, 1.0, "setup: seam-adjacent gap should be ~300");
        for (int i = 0; i < 120; i++) {
            s.setTarget(tx, ty, 0, 0);
            s.update(DT);
        }
        double d1 = World.wrappedDistance(s.getX(), s.getY(), tx, ty);
        assertTrue(d1 < d0 - 50.0,
                "scout should pursue across the seam the short way: " + d0 + " -> " + d1);
    }

    @Test
    @DisplayName("Ram damage scales with speed: 1 when stationary, higher while sprinting")
    void ramDamageScalesWithSpeed() {
        Scout idle = new Scout(1500, 1500, 1.0);
        assertEquals(1, idle.getContactDamage(), "a stationary scout grazes for minimum damage");

        Scout sprinting = new Scout(1500, 1500, 1.0);
        // Force it to (near) top speed along +X.
        sprinting.vx = sprinting.getMaxSpeed();
        sprinting.vy = 0;
        int dmg = sprinting.getContactDamage();
        assertTrue(dmg > 1, "a full-speed ram must hit harder than a graze, got " + dmg);
        assertTrue(dmg <= 15, "ram damage must stay bounded at MAX_RAM_DAMAGE, got " + dmg);
    }

    @Test
    @DisplayName("Scout velocity is clamped to its (per-personality) top speed")
    void speedIsClamped() {
        Scout s = new Scout(1000, 1000, 1.0);
        for (int i = 0; i < 600; i++) { // 10s of pursuit
            s.setTarget(2000, 1000, 0, 0);
            s.update(DT);
            double speed = Math.hypot(s.getVx(), s.getVy());
            // Personal factor is at most 1.10; allow a small tolerance.
            assertTrue(speed <= s.getMaxSpeed() * 1.15,
                    "scout exceeded its top speed: " + speed + " > " + s.getMaxSpeed());
        }
    }

    @Test
    @DisplayName("Scout position stays within the wrapped world bounds while pursuing")
    void staysInsideWorld() {
        Scout s = new Scout(2990, 10, 1.0);
        for (int i = 0; i < 300; i++) {
            s.setTarget(50, 2950, 120, -90); // moving target, chase across seams
            s.update(DT);
            assertTrue(s.getX() >= 0 && s.getX() < World.WORLD_WIDTH);
            assertTrue(s.getY() >= 0 && s.getY() < World.WORLD_HEIGHT);
        }
    }
}
