import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * SPEC §12 (permanent progression) and §14, which mandates <em>at least three</em>
 * tests for permanent progression. This suite covers currency accrual and
 * persistence, upgrade purchasing, currency deduction and insufficient funds,
 * rank restrictions, save/load round-trips, the non-persistent grading bypass,
 * and the application of permanent upgrades to newly started runs. All tests run
 * headlessly against {@link ProgressionManager}; no game window is instantiated.
 */
class ProgressionTest {

    @TempDir
    Path tempDir;

    private Path savePath;

    @BeforeEach
    void setUp() {
        savePath = tempDir.resolve("progression.sav");
    }

    /** "health" upgrade costs: rank 0->1 = 50, 1->2 = 75 (base 50 + growth 25). */
    @Test
    @DisplayName("New progression starts with no money and only sector 1 unlocked")
    void freshProgressionDefaults() {
        ProgressionManager pm = new ProgressionManager(savePath);
        assertEquals(0, pm.getMoney());
        assertTrue(pm.isSectorUnlocked("1"));
        assertFalse(pm.isSectorUnlocked("2"));
        assertEquals(0, pm.getRank("health"));
    }

    @Test
    @DisplayName("Money from pickups is banked and negative amounts are ignored")
    void moneyAccumulates() {
        ProgressionManager pm = new ProgressionManager(savePath);
        pm.addMoney(30);
        pm.addMoney(12);
        assertEquals(42, pm.getMoney());
        pm.addMoney(-100);
        assertEquals(42, pm.getMoney());
        pm.addMoney(0);
        assertEquals(42, pm.getMoney());
    }

    @Test
    @DisplayName("Purchase deducts the exact cost and raises the upgrade rank")
    void purchaseDeductsCurrency() {
        ProgressionManager pm = new ProgressionManager(savePath);
        int cost = pm.getUpgradeCost("health");
        assertEquals(50, cost, "first health rank should cost 50");
        pm.addMoney(200);

        assertTrue(pm.purchase("health"));
        assertEquals(200 - cost, pm.getMoney());
        assertEquals(1, pm.getRank("health"));

        // Next rank is more expensive (base + growth): 50 + 25 = 75.
        int next = pm.getUpgradeCost("health");
        assertEquals(75, next);
        assertTrue(pm.purchase("health"));
        assertEquals(200 - cost - next, pm.getMoney()); // 200 - 50 - 75 = 75
        assertEquals(75, pm.getMoney());
        assertEquals(2, pm.getRank("health"));
    }

    @Test
    @DisplayName("Insufficient funds blocks the purchase and leaves state untouched")
    void insufficientFundsBlocksPurchase() {
        ProgressionManager pm = new ProgressionManager(savePath);
        pm.addMoney(49); // one short of the 50 cost
        assertFalse(pm.canPurchase("health"));
        assertFalse(pm.purchase("health"));
        assertEquals(49, pm.getMoney(), "failed purchase must not deduct money");
        assertEquals(0, pm.getRank("health"));

        // Exactly enough now succeeds.
        pm.addMoney(1);
        assertTrue(pm.canPurchase("health"));
        assertTrue(pm.purchase("health"));
        assertEquals(0, pm.getMoney());
    }

    @Test
    @DisplayName("Upgrades cannot be bought beyond their maximum rank")
    void rankRestrictionAtMax() {
        ProgressionManager pm = new ProgressionManager(savePath);
        pm.addMoney(Integer.MAX_VALUE / 2);
        // "magnet" has maxRank 3.
        for (int i = 0; i < 3; i++) {
            assertTrue(pm.purchase("magnet"), "rank " + (i + 1) + " should purchase");
        }
        assertEquals(3, pm.getRank("magnet"));
        assertEquals(pm.getMaxRank("magnet"), pm.getRank("magnet"));
        assertFalse(pm.canPurchase("magnet"), "maxed upgrade is not purchasable");
        assertFalse(pm.purchase("magnet"));
        assertEquals(-1, pm.getUpgradeCost("magnet"), "maxed upgrade has no next cost");
    }

    @Test
    @DisplayName("Unknown upgrade ids cannot be purchased")
    void unknownUpgradeRejected() {
        ProgressionManager pm = new ProgressionManager(savePath);
        pm.addMoney(1000);
        assertFalse(pm.isKnownUpgrade("lasers"));
        assertFalse(pm.purchase("lasers"));
        assertFalse(pm.canPurchase("lasers"));
        assertEquals(1000, pm.getMoney(), "money must be untouched by an invalid purchase");
    }

    @Test
    @DisplayName("Money and purchases survive a save/load cycle (persist between launches)")
    void saveAndLoadRoundTrip() {
        ProgressionManager first = new ProgressionManager(savePath);
        first.addMoney(200);
        assertTrue(first.purchase("health")); // spends 50 -> 150 left
        assertTrue(first.purchase("speed"));  // spends 40 -> 110 left
        first.unlockSector("2");              // persistent unlock from winning

        // Simulate a new application launch reading the same file.
        ProgressionManager second = new ProgressionManager(savePath);
        assertEquals(110, second.getMoney());
        assertEquals(1, second.getRank("health"));
        assertEquals(1, second.getRank("speed"));
        assertTrue(second.isSectorUnlocked("2"));
        assertFalse(second.isSectorUnlocked("3"));
    }

    @Test
    @DisplayName("Money collected during a run is written to disk immediately")
    void currencySavedAsCollected() throws IOException {
        ProgressionManager pm = new ProgressionManager(savePath);
        pm.addMoney(77);
        assertTrue(Files.exists(savePath), "collecting money must save (SPEC §12)");
        String contents = new String(Files.readAllBytes(savePath), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(contents.contains("money=77"), "save file should record the banked money");
    }

    @Test
    @DisplayName("The unlock-all grading bypass works but is never persisted")
    void temporaryUnlockNotSaved() throws IOException {
        ProgressionManager pm = new ProgressionManager(savePath);
        pm.addMoney(1); // force a save with the current persistent state
        pm.unlockAllSectorsTemporary();
        assertTrue(pm.isSectorUnlocked("1"));
        assertTrue(pm.isSectorUnlocked("2"));
        assertTrue(pm.isSectorUnlocked("3"));

        String contents = new String(Files.readAllBytes(savePath), java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(contents.contains("sector=2"), "temporary unlocks must not be written to disk");
        assertFalse(contents.contains("sector=3"));

        // A "restart" (reload) loses the temporary unlocks.
        pm.reload();
        assertFalse(pm.isSectorUnlocked("2"), "temporary unlocks must not survive a reload");
        assertTrue(pm.isSectorUnlocked("1"), "the default sector stays unlocked");
    }

    @Test
    @DisplayName("Permanent health upgrades raise max HP on a newly started run")
    void permanentUpgradesApplyToNewRun() {
        ProgressionManager pm = new ProgressionManager(savePath);
        // No purchase: a fresh run uses the 100 HP base.
        Player fresh = new Player(1500, 1500);
        pm.applyToPlayer(fresh);
        assertEquals(Player.MAX_HEALTH, fresh.getMaxHealth());

        // Buy 2 ranks of Reinforced Hull: +25 max HP each.
        pm.addMoney(500);
        assertTrue(pm.purchase("health"));
        assertTrue(pm.purchase("health"));
        assertEquals(50, pm.getHealthBonus());

        Player upgraded = new Player(1500, 1500);
        pm.applyToPlayer(upgraded);
        assertEquals(150, upgraded.getMaxHealth());
        assertEquals(150, upgraded.getHealth(), "a new run starts at its upgraded max HP");
        assertTrue(upgraded.getHealth() > Player.MAX_HEALTH);

        // Restarting the run (reset) must refill to the upgraded maximum, not the base.
        upgraded.takeDamage(120);
        upgraded.reset(1500, 1500);
        assertEquals(150, upgraded.getHealth());
    }
}
