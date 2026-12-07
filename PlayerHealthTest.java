import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §5 (100 HP, 1s invulnerability after a hit), §9 (health pickups restore
 * HP) and §14 ("Health restoration and invulnerability"). Exercises {@link Player}
 * damage/heal/invulnerability timing headlessly.
 */
class PlayerHealthTest {

    private static final double DT = 1.0 / 60.0;

    @Test
    @DisplayName("Damage reduces HP; a lethal hit kills the player")
    void damageReducesHealth() {
        Player p = new Player(1500, 1500);
        p.takeDamage(30);
        assertEquals(70, p.getHealth());
        assertTrue(p.isAlive());

        // The first hit starts the 1s invulnerability window (SPEC §5), so a
        // follow-up is ignored until it elapses. Coast past it, then land a
        // lethal hit.
        double elapsed = 0;
        while (elapsed < Player.INVULN_TIME + 0.05) {
            p.update(DT, false, false, false, false);
            elapsed += DT;
        }
        assertFalse(p.isInvulnerable());
        p.takeDamage(1000); // overkill must clamp to 0 and kill
        assertEquals(0, p.getHealth());
        assertFalse(p.isAlive());
    }

    @Test
    @DisplayName("After a hit the player is invulnerable and ignores further damage")
    void invulnerabilityBlocksFollowUpDamage() {
        Player p = new Player(1500, 1500);
        p.takeDamage(10);            // first hit lands -> 90 HP, starts invuln window
        assertEquals(90, p.getHealth());
        assertTrue(p.isInvulnerable());
        // A second hit during the window must be ignored entirely.
        p.takeDamage(50);
        assertEquals(90, p.getHealth(), "damage should be nullified while invulnerable");
    }

    @Test
    @DisplayName("Invulnerability expires after INVULN_TIME so damage lands again")
    void invulnerabilityExpires() {
        Player p = new Player(1500, 1500);
        p.takeDamage(10); // 90 HP
        assertTrue(p.isInvulnerable());
        // Advance time past the 1s window (coasting, no movement input).
        double elapsed = 0;
        while (elapsed < Player.INVULN_TIME + 0.05) {
            p.update(DT, false, false, false, false);
            elapsed += DT;
        }
        assertFalse(p.isInvulnerable(), "grace window should have elapsed");
        p.takeDamage(5); // now it should register
        assertEquals(85, p.getHealth());
    }

    @Test
    @DisplayName("heal() restores HP but never exceeds the maximum")
    void healClampsToMax() {
        Player p = new Player(1500, 1500);
        p.takeDamage(40); // 60 HP
        assertEquals(60, p.getHealth());
        int restored = p.heal(25);
        assertEquals(25, restored);
        assertEquals(85, p.getHealth());
        // Overheal clamps at MAX_HEALTH.
        p.heal(9999);
        assertEquals(Player.MAX_HEALTH, p.getHealth());
    }

    @Test
    @DisplayName("A dead player cannot be healed back to life by a pickup")
    void cannotHealDead() {
        Player p = new Player(1500, 1500);
        p.takeDamage(Player.MAX_HEALTH); // lethal
        assertFalse(p.isAlive());
        p.heal(50);
        assertEquals(0, p.getHealth());
        assertFalse(p.isAlive(), "health pickups must not revive a destroyed ship");
    }

    @Test
    @DisplayName("reset() revives the player to full HP and clears velocity (restart)")
    void resetRestoresFullState() {
        Player p = new Player(1500, 1500);
        for (int i = 0; i < 30; i++) p.update(DT, true, false, false, false); // build speed
        p.takeDamage(60);
        assertTrue(p.getVx() != 0 || p.getVy() != 0);
        p.reset(200, 200);
        assertTrue(p.isAlive());
        assertEquals(Player.MAX_HEALTH, p.getHealth());
        assertEquals(0, p.getVx(), 1e-9);
        assertEquals(0, p.getVy(), 1e-9);
        assertFalse(p.isInvulnerable());
        assertEquals(200, p.getX(), 1e-9);
    }
}
