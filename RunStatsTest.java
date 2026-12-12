import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * SPEC §3 / §11 ("run statistics screen", "Victory, defeat and restarting") and
 * §14. Verifies the headless tallying that backs the run-end screens
 * ({@link RunStats}) and the {@link RunEndMenu} button hit-testing plus its
 * victory / defeat / completed overlays, without instantiating a game window.
 */
class RunStatsTest {

    @Nested
    @DisplayName("Damage tallies")
    class Damage {

        @Test
        @DisplayName("per-weapon damage buckets accumulate independently")
        void bucketsPerWeapon() {
            RunStats s = new RunStats();
            s.recordDamage("Pulse Cannon", 10);
            s.recordDamage("Pulse Cannon", 10);
            s.recordDamage("Railgun", 25);

            assertEquals(20, s.getDamageByWeapon().get("Pulse Cannon"));
            assertEquals(25, s.getDamageByWeapon().get("Railgun"));
            assertEquals(45, s.getTotalDamageDealt());
        }

        @Test
        @DisplayName("null/blank weapon names fall back to the Unknown bucket")
        void unknownWeaponFallback() {
            RunStats s = new RunStats();
            s.recordDamage(null, 7);
            s.recordDamage("   ", 3);
            assertEquals(10, s.getDamageByWeapon().get(RunStats.UNKNOWN_WEAPON));
        }

        @Test
        @DisplayName("non-positive damage is ignored")
        void ignoresNonPositive() {
            RunStats s = new RunStats();
            s.recordDamage("Pulse Cannon", 0);
            s.recordDamage("Pulse Cannon", -5);
            assertTrue(s.getDamageByWeapon().isEmpty());
            assertEquals(0, s.getTotalDamageDealt());
        }
    }

    @Nested
    @DisplayName("Counters and thresholds")
    class Counters {

        @Test
        @DisplayName("coins, kills and asteroids are counted; coins ignore non-positive")
        void counters() {
            RunStats s = new RunStats();
            s.recordCoins(5);
            s.recordCoins(0);
            s.recordCoins(-2);
            s.recordEnemyKill();
            s.recordEnemyKill();
            s.recordAsteroidDestroyed();
            assertEquals(5, s.getCoinsCollected());
            assertEquals(2, s.getEnemiesKilled());
            assertEquals(1, s.getAsteroidsDestroyed());
        }

        @Test
        @DisplayName("a run is completed only at or past the 3-minute mark")
        void completionThreshold() {
            RunStats s = new RunStats();
            s.setSurvivalTime(RunStats.VICTORY_TIME - 0.01);
            assertFalse(s.isCompleted());
            s.setSurvivalTime(RunStats.VICTORY_TIME);
            assertTrue(s.isCompleted());
        }

        @Test
        @DisplayName("level is a placeholder clamped to a minimum of 1")
        void levelClamped() {
            RunStats s = new RunStats();
            assertEquals(1, s.getLevelReached());
            s.setLevel(0);
            assertEquals(1, s.getLevelReached(), "level can never drop below 1");
            s.setLevel(4);
            assertEquals(4, s.getLevelReached());
        }
    }

    @Test
    @DisplayName("reset returns a reused instance to a fresh-run baseline")
    void resetClearsEverything() {
        RunStats s = new RunStats();
        s.recordDamage("Pulse Cannon", 10);
        s.recordCoins(25);
        s.recordEnemyKill();
        s.recordAsteroidDestroyed();
        s.setLevel(6);
        s.setSurvivalTime(120);

        s.reset();

        assertTrue(s.getDamageByWeapon().isEmpty());
        assertEquals(0, s.getCoinsCollected());
        assertEquals(0, s.getEnemiesKilled());
        assertEquals(0, s.getAsteroidsDestroyed());
        assertEquals(1, s.getLevelReached());
        assertEquals(0.0, s.getSurvivalTime());
        assertFalse(s.isCompleted());
    }

    @Nested
    @DisplayName("RunEndMenu overlays")
    class RunEndMenus {

        /** Asserts every laid-out button's centre resolves back to its own action. */
        private void assertHitTesting(RunEndMenu menu) {
            menu.layout(1000, 700);
            for (int i = 0; i < menu.buttonCount(); i++) {
                var r = menu.buttonRect(i);
                int cx = r.x + r.width / 2;
                int cy = r.y + r.height / 2;
                assertEquals(i, menu.buttonIndexAt(cx, cy));
                assertEquals(menu.actionAt(i), menu.actionAt(cx, cy),
                        "a button centre must resolve to that button's action");
            }
            // A point far outside every button hits nothing.
            assertNull(menu.actionAt(-500, -500));
            assertEquals(-1, menu.buttonIndexAt(-500, -500));
        }

        @Test
        @DisplayName("victory overlay offers an endless-continuation button")
        void victoryHasEndless() {
            RunEndMenu v = RunEndMenu.victory();
            boolean hasEndless = false;
            for (int i = 0; i < v.buttonCount(); i++) {
                if (v.actionAt(i) == RunEndMenu.Action.CONTINUE_ENDLESS) hasEndless = true;
            }
            assertTrue(hasEndless, "the victory screen must let the player continue endless");
        }

        @Test
        @DisplayName("defeat and completed overlays never offer endless continuation")
        void deathScreensHaveNoEndless() {
            for (RunEndMenu m : new RunEndMenu[]{RunEndMenu.defeat(), RunEndMenu.completed()}) {
                m.layout(1000, 700);
                for (int i = 0; i < m.buttonCount(); i++) {
                    assertNotEquals(RunEndMenu.Action.CONTINUE_ENDLESS, m.actionAt(i),
                            "a death screen must not offer CONTINUE_ENDLESS");
                }
            }
        }

        @Test
        @DisplayName("every overlay maps a click to the correct action button")
        void hitTesting() {
            assertHitTesting(RunEndMenu.victory());
            assertHitTesting(RunEndMenu.defeat());
            assertHitTesting(RunEndMenu.completed());
        }
    }
}
