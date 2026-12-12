import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §10 "Experience and Run Upgrades" (headless half) and §14 "Experience
 * progression". Exercises {@link LevelSystem}'s XP curve, single- and
 * multi-level-up awards, the pending-level-up queue the {@link GamePanel} drains
 * one menu at a time, and the progress readout that drives the top XP bar.
 */
class LevelSystemTest {

    @Test
    @DisplayName("XP curve is linear: BASE_XP then +XP_STEP per level")
    void curveIsLinear() {
        assertEquals(LevelSystem.BASE_XP, LevelSystem.xpForLevel(1));
        assertEquals(LevelSystem.BASE_XP + LevelSystem.XP_STEP, LevelSystem.xpForLevel(2));
        // Monotonically increasing cost per successive level.
        assertTrue(LevelSystem.xpForLevel(5) > LevelSystem.xpForLevel(4));
        // Level clamps at 1 for nonsense inputs.
        assertEquals(LevelSystem.xpForLevel(1), LevelSystem.xpForLevel(0));
    }

    @Test
    @DisplayName("Awarding the exact threshold levels up once and queues a single pending level-up")
    void exactThresholdLevelsUp() {
        LevelSystem ls = new LevelSystem();
        int need = ls.getXpToNext(); // 8 at level 1

        int gained = ls.addXp(need);

        assertEquals(1, gained);
        assertEquals(2, ls.getLevel());
        assertEquals(0, ls.getCurrentXp());
        assertEquals(1, ls.getPendingLevelUps());
        assertTrue(ls.hasPendingLevelUp());
    }

    @Test
    @DisplayName("A partial award fills the bar without levelling up")
    void partialAwardNoLevelUp() {
        LevelSystem ls = new LevelSystem();
        int need = ls.getXpToNext();

        int gained = ls.addXp(need - 1);

        assertEquals(0, gained);
        assertEquals(1, ls.getLevel());
        assertEquals(need - 1, ls.getCurrentXp());
        assertFalse(ls.hasPendingLevelUp());
    }

    @Test
    @DisplayName("A large award levels up several times and queues one pending per level")
    void multiLevelAwardQueuesPending() {
        LevelSystem ls = new LevelSystem();
        int two = ls.getXpToNext() + LevelSystem.xpForLevel(2); // 8 + 14 = 22 -> level 3

        int gained = ls.addXp(two);

        assertEquals(2, gained);
        assertEquals(3, ls.getLevel());
        assertEquals(2, ls.getPendingLevelUps());
    }

    @Test
    @DisplayName("consumePendingLevelUp drains the queue one at a time")
    void consumesPendingOneAtATime() {
        LevelSystem ls = new LevelSystem();
        ls.addXp(ls.getXpToNext() + LevelSystem.xpForLevel(2)); // 2 pending
        assertEquals(2, ls.getPendingLevelUps());

        assertTrue(ls.consumePendingLevelUp());
        assertEquals(1, ls.getPendingLevelUps());
        assertTrue(ls.consumePendingLevelUp());
        assertEquals(0, ls.getPendingLevelUps());
        // Nothing left to consume.
        assertFalse(ls.consumePendingLevelUp());
    }

    @Test
    @DisplayName("Non-positive awards are ignored")
    void ignoresNonPositiveAward() {
        LevelSystem ls = new LevelSystem();
        assertEquals(0, ls.addXp(0));
        assertEquals(0, ls.addXp(-5));
        assertEquals(1, ls.getLevel());
        assertEquals(0, ls.getCurrentXp());
    }

    @Test
    @DisplayName("getProgress is the fraction toward the next level, capped at 1")
    void progressReflectsFill() {
        LevelSystem ls = new LevelSystem();
        int need = ls.getXpToNext();
        assertEquals(0.0, ls.getProgress(), 1e-9);

        ls.addXp(need / 2);
        assertEquals(0.5, ls.getProgress(), 0.13); // integer halves may round

        ls.reset();
        assertEquals(0.0, ls.getProgress(), 1e-9);
        assertEquals(1, ls.getLevel());
    }
}
