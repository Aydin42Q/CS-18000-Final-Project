import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §4 (world and camera) and §14 ("World wrapping and wrapped distance").
 * Exercises the static wrapping/geometry helpers on {@link World} — no game
 * window required.
 */
class WorldTest {

    @Test
    @DisplayName("wrapX wraps negative coordinates into [0, WORLD_WIDTH)")
    void wrapNegativeX() {
        assertEquals(World.WORLD_WIDTH - 10, World.wrapX(-10), 1e-9);
        assertEquals(World.WORLD_WIDTH - 10, World.wrapX(-10 - World.WORLD_WIDTH), 1e-9);
    }

    @Test
    @DisplayName("wrapY wraps coordinates beyond height back into range")
    void wrapOverflowY() {
        assertEquals(50, World.wrapY(World.WORLD_HEIGHT + 50), 1e-9);
        assertEquals(50, World.wrapY(50), 1e-9);
    }

    @Test
    @DisplayName("Wrapped distance across the seam is the short path, not the linear gap")
    void wrappedDistanceAcrossSeam() {
        // Two points 10px apart across the left/right world edge.
        double d = World.wrappedDistance(5, 100, World.WORLD_WIDTH - 5, 100);
        assertEquals(10, d, 1e-9);
        // The naive linear distance would be WORLD_WIDTH - 10.
        assertTrue(d < World.WORLD_WIDTH / 2.0);
    }

    @Test
    @DisplayName("Wrapped distance for nearby points equals ordinary Euclidean distance")
    void wrappedDistanceNearby() {
        double d = World.wrappedDistance(100, 100, 130, 140);
        assertEquals(Math.hypot(30, 40), d, 1e-9);
    }

    @Test
    @DisplayName("wrappedDx returns the signed shortest delta across the seam")
    void signedDeltaAcrossSeam() {
        // From near the right edge toward near the left edge: the short way is positive.
        double dx = World.wrappedDx(World.WORLD_WIDTH - 10, 10);
        assertEquals(20, dx, 1e-9);
        // And the reverse is the negative of that.
        assertEquals(-20, World.wrappedDx(10, World.WORLD_WIDTH - 10), 1e-9);
    }

    @Test
    @DisplayName("spawnJustOffscreen places enemies beyond the camera view")
    void spawnIsOffscreen() {
        int viewW = GamePanel.VIEW_WIDTH;
        int viewH = GamePanel.VIEW_HEIGHT;
        double cx = World.WORLD_WIDTH / 2.0;
        double cy = World.WORLD_HEIGHT / 2.0;
        double halfDiagonal = 0.5 * Math.hypot(viewW, viewH);
        // Sample many spawns; every one must be at least half the diagonal away.
        for (int i = 0; i < 500; i++) {
            double[] sp = World.spawnJustOffscreen(cx, cy, viewW, viewH, 80);
            double dist = World.wrappedDistance(cx, cy, sp[0], sp[1]);
            assertTrue(dist >= halfDiagonal,
                    "spawn should be outside the camera rectangle, was " + dist);
            // Result must be inside world bounds.
            assertTrue(sp[0] >= 0 && sp[0] < World.WORLD_WIDTH);
            assertTrue(sp[1] >= 0 && sp[1] < World.WORLD_HEIGHT);
        }
    }
}
