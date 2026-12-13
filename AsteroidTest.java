import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §9 (asteroids & pickups) and §14 ("Collision damage", "Experience
 * progression"). Exercises the {@link Asteroid} entity and the drop framework
 * ({@link Pickup}, {@link PowerUpType}) headlessly — no game window is created.
 *
 * <p>Covers: irregular per-asteroid shape, straight-line physics drift with world
 * wrapping, velocity-scaled impact damage (mirroring the Scout ram), the loot
 * roll (coin / health / power-up / nothing) with difficulty-gated denominations,
 * and the temporary power-up framework on the {@link Player} (rapid-fire cadence
 * multiplier and an invulnerability window, both expiring over time).
 */
class AsteroidTest {

    // --- Shape ---

    @Test
    @DisplayName("Asteroid outline is irregular: vertex radii are not all equal")
    void shapeIsIrregular() {
        Asteroid a = new Asteroid(1500, 1500, 1.0, new Random(7));
        double[] profile = a.vertexProfileForTests();
        assertTrue(profile.length >= 8, "should have a multi-vertex silhouette");
        double first = profile[0];
        boolean anyDifferent = false;
        for (double v : profile) {
            if (Math.abs(v - first) > 1e-9) { anyDifferent = true; break; }
        }
        assertTrue(anyDifferent, "an irregular asteroid must have varied vertex radii");
    }

    @Test
    @DisplayName("Two asteroids generated from different seeds look different")
    void shapeIsRandomisedPerAsteroid() {
        Asteroid a = new Asteroid(1500, 1500, 1.0, new Random(11));
        Asteroid b = new Asteroid(1500, 1500, 1.0, new Random(99));
        double[] pa = a.vertexProfileForTests();
        double[] pb = b.vertexProfileForTests();
        boolean same = pa.length == pb.length;
        if (same) {
            for (int i = 0; i < pa.length; i++) {
                if (Math.abs(pa[i] - pb[i]) > 1e-9) { same = false; break; }
            }
        }
        assertFalse(same, "differently-seeded asteroids should differ in shape/size");
    }

    // --- Movement (physics-based drift + wrapping) ---

    @Test
    @DisplayName("Asteroid drifts in a straight line at constant velocity")
    void driftIsLinear() {
        Asteroid a = new Asteroid(1500, 1500, 1.0, new Random(3));
        double vx0 = a.getVx();
        double vy0 = a.getVy();
        a.update(0.1);
        assertEquals(vx0, a.getVx(), 1e-9, "drift velocity must not change (no thrust/drag)");
        assertEquals(vy0, a.getVy(), 1e-9);
        // Position advanced by velocity * dt along whichever axis is nonzero.
        double moved = Math.hypot(
                World.wrappedDx(1500, a.getX()),
                World.wrappedDy(1500, a.getY()));
        assertEquals(Math.hypot(vx0, vy0) * 0.1, moved, 1e-6);
    }

    @Test
    @DisplayName("Asteroid position stays wrapped inside the world bounds")
    void driftWraps() {
        // Aim a fast asteroid straight at the right seam.
        Asteroid a = new Asteroid(World.WORLD_WIDTH - 5, 1500, 1.0, new Random(4));
        a.getVx(); // touch accessors
        // Force a deterministic rightward velocity toward the seam.
        a.vx = 2000; a.vy = 0;
        a.update(0.1); // +200px -> wraps around to a small x
        assertTrue(a.getX() >= 0 && a.getX() < World.WORLD_WIDTH,
                "wrapped x must remain within world bounds, was " + a.getX());
    }

    // --- Velocity-scaled damage ---

    @Test
    @DisplayName("Impact damage scales with relative speed and stays within bounds")
    void damageScalesWithSpeed() {
        Asteroid a = new Asteroid(1500, 1500, 1.0, new Random(5));
        int dmgSlow = a.damageForRelativeSpeed(0.0);
        int dmgMid = a.damageForRelativeSpeed(260.0);
        int dmgFast = a.damageForRelativeSpeed(520.0);
        int dmgHuge = a.damageForRelativeSpeed(10000.0);
        assertTrue(dmgSlow <= dmgMid, "damage should be non-decreasing in speed");
        assertTrue(dmgMid <= dmgFast);
        assertEquals(dmgFast, dmgHuge, "damage must clamp at the maximum beyond the reference speed");
        assertTrue(dmgSlow >= 1, "there is always a minimum impact damage");
        assertTrue(dmgFast >= dmgSlow);
        // Max should be meaningfully larger than min (a real speed scaling).
        assertTrue(dmgHuge > dmgSlow);
    }

    // --- Loot drops ---

    @Test
    @DisplayName("Drop roll yields only valid pickups (coin/health/power-up) or nothing")
    void dropsAreValidOrNothing() {
        Random rng = new Random(1234);
        Set<String> kindsSeen = new HashSet<>();
        int nothing = 0;
        for (int i = 0; i < 4000; i++) {
            Asteroid a = new Asteroid(1500, 1500, 1.0, new Random(i));
            Pickup pk = a.rollDrop(1.0, rng);
            if (pk == null) { nothing++; kindsSeen.add("NOTHING"); continue; }
            switch (pk.getKind()) {
                case COIN:
                    assertTrue(pk.getAmount() >= 1);
                    kindsSeen.add("COIN");
                    break;
                case HEALTH:
                    assertTrue(pk.getAmount() >= 1);
                    kindsSeen.add("HEALTH");
                    break;
                case POWERUP:
                    assertNotNull(pk.getPower());
                    kindsSeen.add("POWERUP");
                    break;
                default:
                    fail("unknown pickup kind " + pk.getKind());
            }
        }
        // All four outcomes should occur across many rolls.
        assertTrue(kindsSeen.contains("COIN"), "coins should drop sometimes");
        assertTrue(kindsSeen.contains("HEALTH"), "health should drop sometimes");
        assertTrue(kindsSeen.contains("POWERUP"), "power-ups should drop sometimes");
        assertTrue(kindsSeen.contains("NOTHING") && nothing > 0, "sometimes nothing should drop");
    }

    @Test
    @DisplayName("Coin denominations are from the {1,5,25,100} ladder")
    void coinDenominationsAreLadderValues() {
        Set<Integer> allowed = new HashSet<>();
        allowed.add(1); allowed.add(5); allowed.add(25); allowed.add(100);
        Random rng = new Random(2718);
        int coins = 0;
        for (int i = 0; i < 4000; i++) {
            Asteroid a = new Asteroid(1500, 1500, 3.0, new Random(i));
            Pickup pk = a.rollDrop(3.0, rng);
            if (pk != null && pk.getKind() == Pickup.Kind.COIN) {
                assertTrue(allowed.contains(pk.getAmount()),
                        "unexpected coin value " + pk.getAmount());
                coins++;
            }
        }
        assertTrue(coins > 0, "sanity: some coins should have dropped");
    }

    @Test
    @DisplayName("Harder sectors increase coin values while preserving the rest of the loot roll")
    void sectorBonusMultipliesCoinValues() {
        Asteroid asteroid = new Asteroid(1500, 1500, 2.5, new Random(7));

        for (int multiplier : new int[] {2, 3}) {
            Random baseRolls = new Random(2718);
            Random sectorRolls = new Random(2718);
            boolean sawCoin = false;
            for (int i = 0; i < 128; i++) {
                Pickup base = asteroid.rollDrop(asteroid.getScale(), baseRolls);
                Pickup bonus = asteroid.rollDrop(asteroid.getScale(), multiplier, sectorRolls);
                if (base == null) {
                    assertNull(bonus);
                    continue;
                }

                assertNotNull(bonus);
                assertEquals(base.getKind(), bonus.getKind());
                assertEquals(base.getPower(), bonus.getPower());
                if (base.getKind() == Pickup.Kind.COIN) {
                    assertEquals(base.getAmount() * multiplier, bonus.getAmount());
                    sawCoin = true;
                } else {
                    assertEquals(base.getAmount(), bonus.getAmount());
                }
            }
            assertTrue(sawCoin);
        }
    }

    @Test
    @DisplayName("Low difficulty caps drops to the smallest tier (1 coin / 5 HP)")
    void lowDifficultySmallTiers() {
        Random rng = new Random(31);
        // scale < 1.0 => maxTier 0 => only the first ladder entry can drop.
        for (int i = 0; i < 4000; i++) {
            Asteroid a = new Asteroid(1500, 1500, 0.2, new Random(i));
            Pickup pk = a.rollDrop(0.2, rng);
            if (pk == null) continue;
            if (pk.getKind() == Pickup.Kind.COIN) {
                assertEquals(1, pk.getAmount(), "early game should only drop 1-coin value");
            } else if (pk.getKind() == Pickup.Kind.HEALTH) {
                assertEquals(5, pk.getAmount(), "early game should only drop 5-HP value");
            }
        }
    }

    @Test
    @DisplayName("High difficulty can unlock the largest denominations")
    void highDifficultyBigTiers() {
        Random rng = new Random(97);
        boolean saw100 = false;
        boolean saw50 = false;
        for (int i = 0; i < 8000 && !(saw100 && saw50); i++) {
            Asteroid a = new Asteroid(1500, 1500, 3.0, new Random(i));
            Pickup pk = a.rollDrop(3.0, rng);
            if (pk == null) continue;
            if (pk.getKind() == Pickup.Kind.COIN && pk.getAmount() == 100) saw100 = true;
            if (pk.getKind() == Pickup.Kind.HEALTH && pk.getAmount() == 50) saw50 = true;
        }
        assertTrue(saw100, "late game should be able to drop a 100 coin value");
        assertTrue(saw50, "late game should be able to drop a 50 HP value");
    }

    // --- Power-up framework on the player ---

    @Test
    @DisplayName("Rapid fire power-up lowers the weapon fire-rate multiplier, then expires")
    void rapidFireSpeedsUpAndExpires() {
        Player p = new Player(1500, 1500);
        assertEquals(1.0, p.getFireRateMultiplier(), 1e-9, "no power-up => neutral multiplier");

        p.applyPowerUp(PowerUpType.RAPID_FIRE);
        assertTrue(p.hasPowerUp(PowerUpType.RAPID_FIRE));
        assertEquals(PowerUpType.RAPID_FIRE.fireRateMultiplier,
                p.getFireRateMultiplier(), 1e-9);
        assertTrue(p.getFireRateMultiplier() < 1.0, "rapid fire should speed up firing");

        // Tick past the duration: the effect must clear on the next update.
        for (int i = 0; i < 200; i++) p.update(0.1);
        assertFalse(p.hasPowerUp(PowerUpType.RAPID_FIRE), "effect should have expired");
        assertEquals(1.0, p.getFireRateMultiplier(), 1e-9);
    }

    @Test
    @DisplayName("Invulnerability power-up blocks damage and then expires")
    void invulnerabilityBlocksDamageAndExpires() {
        Player p = new Player(1500, 1500);
        p.applyPowerUp(PowerUpType.INVULNERABILITY);
        assertTrue(p.isInvulnerable(), "power-up grants immunity");

        int hp = p.getHealth();
        p.takeDamage(40);
        assertEquals(hp, p.getHealth(), "damage must be ignored while invulnerable");

        // Run out the effect; normal post-hit grace behaviour returns.
        for (int i = 0; i < 200; i++) p.update(0.1);
        assertFalse(p.hasPowerUp(PowerUpType.INVULNERABILITY));
        assertFalse(p.isInvulnerable());
        p.takeDamage(10);
        assertEquals(hp - 10, p.getHealth(), "damage applies again after the power-up ends");
    }

    @Test
    @DisplayName("Every PowerUpType is constructible and the framework is iterable")
    void powerUpFrameworkIsExtensible() {
        // At least the two named SPEC effects exist; adding more requires no code change here.
        assertNotNull(PowerUpType.valueOf("RAPID_FIRE"));
        assertNotNull(PowerUpType.valueOf("INVULNERABILITY"));
        assertTrue(PowerUpType.values().length >= 2);
        for (PowerUpType t : PowerUpType.values()) {
            assertNotNull(t.displayName);
            assertTrue(t.duration > 0, "every power-up needs a positive duration");
            assertTrue(t.fireRateMultiplier > 0, "multiplier must be positive");
        }
    }
}
