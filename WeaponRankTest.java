import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §7 "Maximum weapon rank: 8" and §14 "Weapon acquisition and rank
 * restrictions". Verifies the static, consistent weapon-rank framework:
 * {@link WeaponType}'s fixed per-rank tables and {@link Weapon}'s rank
 * progression, including that ranks 3/5/8 are the qualitative milestones
 * (multi-shot, piercing, spread burst) the brief calls for, and that rank
 * cannot exceed the cap.
 */
class WeaponRankTest {

    private static Weapon cannonAtRank(int rank) {
        Weapon w = WeaponType.PULSE_CANNON.create();
        while (w.getRank() < rank) {
            if (!w.upgradeRank()) break;
        }
        return w;
    }

    @Test
    @DisplayName("A brand-new weapon starts at rank 1 with the rank-1 stats")
    void startsAtRankOne() {
        Weapon w = WeaponType.PULSE_CANNON.create();
        assertEquals(1, w.getRank());
        assertEquals(WeaponType.PULSE_CANNON.damageAt(1), w.getDamage());
        assertEquals(1, w.getProjectilesPerShot());
        assertFalse(w.isPiercing());
        assertFalse(w.isMaxRank());
    }

    @Test
    @DisplayName("Rank cannot be raised past MAX_RANK (8)")
    void rankIsCappedAtEight() {
        Weapon w = WeaponType.PULSE_CANNON.create();
        int upgrades = 0;
        while (w.upgradeRank()) upgrades++;

        assertEquals(WeaponType.MAX_RANK - 1, upgrades);
        assertEquals(WeaponType.MAX_RANK, w.getRank());
        assertTrue(w.isMaxRank());
        assertFalse(w.upgradeRank());
    }

    @Test
    @DisplayName("Damage, projectiles and range are read straight from the static rank table")
    void statsTrackRankTable() {
        for (int rank : new int[]{1, 2, 3, 4, 5, 6, 7, 8}) {
            Weapon w = cannonAtRank(rank);
            assertEquals(rank, w.getRank());
            assertEquals(WeaponType.PULSE_CANNON.damageAt(rank), w.getDamage());
            assertEquals(WeaponType.PULSE_CANNON.projectilesAt(rank), w.getProjectilesPerShot());
            assertEquals(WeaponType.PULSE_CANNON.spreadDegreesAt(rank), w.getSpreadDegrees(), 1e-9);
        }
    }

    @Test
    @DisplayName("Rank 3 is the multi-shot milestone (projectile count jumps)")
    void rankThreeMultiShot() {
        Weapon w = cannonAtRank(3);
        assertTrue(WeaponType.PULSE_CANNON.isMilestone(3));
        assertTrue(w.getProjectilesPerShot() > 1);
        assertTrue(w.getProjectilesPerShot() > WeaponType.PULSE_CANNON.projectilesAt(2),
                "rank-3 milestone should add projectiles over rank 2");
        assertEquals("MULTI-SHOT", WeaponType.PULSE_CANNON.milestone(3));
    }

    @Test
    @DisplayName("Rank 5 unlocks piercing bolts; rank 4 does not")
    void rankFivePiercing() {
        assertFalse(cannonAtRank(4).isPiercing());
        assertTrue(cannonAtRank(5).isPiercing());
        assertTrue(WeaponType.PULSE_CANNON.isMilestone(5));
    }

    @Test
    @DisplayName("Rank 8 is the final qualitative milestone (largest volley)")
    void rankEightSpreadBurst() {
        Weapon w = cannonAtRank(8);
        assertTrue(WeaponType.PULSE_CANNON.isMilestone(8));
        assertEquals(WeaponType.PULSE_CANNON.projectilesAt(8), w.getProjectilesPerShot());
        assertTrue(w.getProjectilesPerShot() >= WeaponType.PULSE_CANNON.projectilesAt(7));
    }

    @Test
    @DisplayName("Non-milestone ranks are pure numerical bumps")
    void onlyThreeFiveEightAreMilestones() {
        for (int r = 1; r <= WeaponType.MAX_RANK; r++) {
            boolean milestone = WeaponType.PULSE_CANNON.isMilestone(r);
            assertEquals(r == 3 || r == 5 || r == 8, milestone, "rank " + r);
        }
    }

    @Test
    @DisplayName("Rank accessors clamp out-of-range requests into [1, MAX_RANK]")
    void accessorsClamp() {
        WeaponType t = WeaponType.PULSE_CANNON;
        assertEquals(t.damageAt(1), t.damageAt(0));
        assertEquals(t.damageAt(1), t.damageAt(-10));
        assertEquals(t.damageAt(WeaponType.MAX_RANK), t.damageAt(99));
    }
}
