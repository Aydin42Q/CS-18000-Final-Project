import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §6 (collision system) and §14 ("Collision damage and separation"). Tests
 * the shared {@link Entity} primitives that the {@code GamePanel} collision
 * handlers rely on: damage application / death at zero HP, wrapped circle
 * overlap detection, and momentum-based separation in {@code bounceOff}. Uses the
 * concrete {@link Player} and {@link Scout} classes; no window is created.
 */
class CombatTest {

    @Test
    @DisplayName("takeDamage decrements health and kills the entity at zero (clamped)")
    void damageDecrementAndDeath() {
        Scout s = new Scout(1500, 1500, 1.0);
        int start = s.getHealth();
        assertTrue(start > 0);
        s.takeDamage(10);
        assertEquals(start - 10, s.getHealth());
        assertTrue(s.isAlive());

        // A hit larger than the remaining health must clamp to 0 and kill.
        s.takeDamage(s.getHealth() + 1000);
        assertEquals(0, s.getHealth());
        assertFalse(s.isAlive());
    }

    @Test
    @DisplayName("collides() detects overlap using wrapped distance across the seam")
    void collidesAcrossSeam() {
        // Two small entities on opposite sides of the left/right seam, within
        // contact distance only when wrapping is considered.
        Player a = new Player(4, 1500);
        Scout b = new Scout(World.WORLD_WIDTH - 4, 1500, 1.0);
        // Linear gap ~ WORLD_WIDTH-8 (huge); wrapped gap ~ 8 < a.radius+b.radius.
        double rsum = a.getRadius() + b.getRadius();
        assertTrue(8.0 < rsum, "test setup assumes the pair overlap when wrapped (rsum=" + rsum + ")");
        assertTrue(a.collides(b), "wrapped proximity should register as a collision");
    }

    @Test
    @DisplayName("collides() is false when the entities are far apart")
    void noCollisionWhenApart() {
        Player a = new Player(100, 100);
        Scout b = new Scout(900, 900, 1.0);
        assertFalse(a.collides(b));
    }

    @Test
    @DisplayName("bounceOff separates overlapping entities (no residual overlap)")
    void bounceSeparatesPositions() {
        Player a = new Player(1500, 1500);
        Scout b = new Scout(1500, 1506, 1.0); // slightly overlapping a
        double rsum = a.getRadius() + b.getRadius();
        double gapBefore = World.wrappedDistance(a.getX(), a.getY(), b.getX(), b.getY());
        assertTrue(gapBefore < rsum, "precondition: entities should overlap");

        a.bounceOff(b, 0.8);

        double gapAfter = World.wrappedDistance(a.getX(), a.getY(), b.getX(), b.getY());
        assertTrue(gapAfter >= rsum - 1e-6,
                "after the impulse the pair must be pushed apart (gap " + gapAfter + " < rsum " + rsum + ")");
    }

    @Test
    @DisplayName("bounceOff reverses a head-on approach (bounces apart) per momentum")
    void bounceReversesApproachVelocity() {
        // Two equal-ish movers approaching head-on along X.
        Scout a = new Scout(1000, 1500, 1.0);
        Scout b = new Scout(1018, 1500, 1.0); // overlap (radius ~11 each => rsum ~22)
        a.vx = 200;  // moving right toward b
        a.vy = 0;
        b.vx = -200; // moving left toward a
        b.vy = 0;

        double relApproachBefore = b.vx - a.vx; // negative (closing)
        a.bounceOff(b, 1.0);                    // perfectly elastic
        double relAfter = b.vx - a.vx;

        assertTrue(relApproachBefore < 0, "setup: entities are approaching");
        assertTrue(relAfter > 0, "elastic bounce should make them separate (rel " + relAfter + ")");
    }

    @Test
    @DisplayName("Heavier entities are deflected less than lighter ones on impact")
    void massAffectsDeflection() {
        // Player (mass 2) vs Scout (mass 1): the lighter scout must change speed more.
        Player pl = new Player(1500, 1500);   // mass 2.0, stationary
        Scout sc = new Scout(1510, 1500, 1.0); // mass 1.0, moving toward player
        sc.vx = -200; // moving left into the player
        double scBefore = Math.abs(sc.getVx());
        double plBefore = Math.abs(pl.getVx());
        pl.bounceOff(sc, 0.8);
        double scDelta = Math.abs(Math.abs(sc.getVx()) - scBefore);
        double plDelta = Math.abs(pl.getVx() - plBefore);
        assertTrue(scDelta > plDelta,
                "the lighter scout should be deflected more than the heavier player");
    }
}
