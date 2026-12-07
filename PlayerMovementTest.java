import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §5 (player and movement) and §14 ("Movement and momentum"). Verifies the
 * momentum-based physics of {@link Player}: thrust accelerates along heading,
 * turning rotates the heading, the speed clamp holds, friction bleeds off
 * velocity, and the integrated position wraps through {@link World}. No window.
 */
class PlayerMovementTest {

    private static final double DT = 1.0 / 60.0;

    @Test
    @DisplayName("Player spawns at 100 HP with zero velocity")
    void initialState() {
        Player p = new Player(1500, 1500);
        assertEquals(Player.MAX_HEALTH, p.getHealth());
        assertEquals(0, p.getVx(), 1e-9);
        assertEquals(0, p.getVy(), 1e-9);
        assertTrue(p.isAlive());
    }

    @Test
    @DisplayName("Forward thrust accelerates the ship along its heading (up = -Y at angle 0)")
    void forwardThrustAccelerates() {
        Player p = new Player(1500, 1500);
        // angle 0 faces up (-Y). Hold W for one tick.
        p.update(DT, true, false, false, false);
        assertTrue(p.getVy() < 0, "thrust should push upward (negative vy), got " + p.getVy());
        assertEquals(0, p.getVx(), 1e-6);
        assertTrue(p.isThrusting());
    }

    @Test
    @DisplayName("Backward thrust pushes opposite the heading")
    void backwardThrust() {
        Player p = new Player(1500, 1500);
        p.update(DT, false, true, false, false);
        assertTrue(p.getVy() > 0, "reverse should push downward (positive vy), got " + p.getVy());
    }

    @Test
    @DisplayName("Turning with A/D rotates the heading")
    void turning() {
        Player p = new Player(1500, 1500);
        double start = p.getAngle();
        p.update(DT, false, false, false, true); // D = right
        assertTrue(p.getAngle() > start, "right turn should increase angle");
        p.update(DT, false, false, true, false); // A = left
        assertTrue(p.getAngle() < start + 1e-9 + 0.2, "left turn should decrease angle again");
    }

    @Test
    @DisplayName("Sustained thrust is capped at MAX_SPEED (momentum has a ceiling)")
    void speedClamp() {
        Player p = new Player(1500, 1500);
        for (int i = 0; i < 600; i++) {
            p.update(DT, true, false, false, false);
        }
        double speed = Math.hypot(p.getVx(), p.getVy());
        assertTrue(speed <= Player.MAX_SPEED + 1e-6,
                "speed must never exceed clamp, was " + speed);
        assertTrue(speed > Player.MAX_SPEED * 0.9,
                "long thrust should approach the clamp, was " + speed);
    }

    @Test
    @DisplayName("With no input, friction gradually bleeds off velocity (drift slows)")
    void frictionDampsVelocity() {
        Player p = new Player(1500, 1500);
        // Build up some speed first.
        for (int i = 0; i < 60; i++) {
            p.update(DT, true, false, false, false);
        }
        double before = Math.hypot(p.getVx(), p.getVy());
        // Coast (no input) for a second.
        for (int i = 0; i < 60; i++) {
            p.update(DT, false, false, false, false);
        }
        double after = Math.hypot(p.getVx(), p.getVy());
        assertTrue(after < before, "friction should reduce speed while coasting");
        assertTrue(after > 0, "ship should retain some momentum (drift), not stop instantly");
    }

    @Test
    @DisplayName("Movement integrates position with world wrapping past the edges")
    void positionWraps() {
        // Place the ship just inside the left edge, facing left (dirX = sin(angle) = -1),
        // then thrust. "angle" is a protected Entity field, reachable from this
        // default-package test.
        Player p = new Player(5, 1500);
        p.angle = -Math.PI / 2.0; // faces -X
        for (int i = 0; i < 30; i++) {
            p.update(DT, true, false, false, false);
        }
        // After moving left from x=5 it should have wrapped to near the right edge.
        assertTrue(p.getX() > World.WORLD_WIDTH / 2.0,
                "x should have wrapped across the left seam toward the right edge, was " + p.getX());
        assertTrue(p.getX() >= 0 && p.getX() < World.WORLD_WIDTH);
    }
}
