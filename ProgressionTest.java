import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.UncheckedIOException;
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

    @Test
    @DisplayName("Saved speed and magnet ranks combine with temporary bonuses until restart")
    void permanentMovementBonusesSurviveRunReset() {
        ProgressionManager first = new ProgressionManager(savePath);
        first.addMoney(150);
        assertTrue(first.purchase("speed"));
        assertTrue(first.purchase("magnet"));
        assertTrue(first.purchase("magnet"));

        Player player = new Player(1500, 1500);
        new ProgressionManager(savePath).applyToPlayer(player);
        assertEquals(Player.MAX_SPEED + 25, player.getEffectiveMaxSpeed());
        assertEquals(60, player.getMagnetBonus());

        player.applyStat(StatType.MOVE_SPEED, 12);
        player.applyStat(StatType.MAGNET, 20);
        assertEquals(Player.MAX_SPEED + 37, player.getEffectiveMaxSpeed());
        assertEquals(80, player.getMagnetBonus());

        player.reset(1500, 1500);
        assertEquals(Player.MAX_SPEED + 25, player.getEffectiveMaxSpeed());
        assertEquals(60, player.getMagnetBonus());
    }

    @Test
    @DisplayName("Saved flight ranks change forward thrust, reverse thrust and turning")
    void savedFlightUpgradesChangeShipPhysics() {
        ProgressionManager first = new ProgressionManager(savePath);
        first.addMoney(200);
        assertTrue(first.purchase("acceleration"));
        assertTrue(first.purchase("acceleration"));
        assertTrue(first.purchase("turn_rate"));

        Player baseline = new Player(1500, 1500);
        Player upgraded = new Player(1500, 1500);
        new ProgressionManager(savePath).applyToPlayer(upgraded);

        baseline.update(0.1, true, false, false, false);
        upgraded.update(0.1, true, false, false, false);
        assertEquals(baseline.getVy() * 1.2, upgraded.getVy(), 1e-9);
        assertEquals(baseline.getEffectiveMaxSpeed(), upgraded.getEffectiveMaxSpeed());

        baseline.reset(1500, 1500);
        upgraded.reset(1500, 1500);
        baseline.update(0.1, false, true, false, false);
        upgraded.update(0.1, false, true, false, false);
        assertEquals(baseline.getVy() * 1.2, upgraded.getVy(), 1e-9);

        baseline.update(0.1, false, false, false, true);
        upgraded.update(0.1, false, false, false, true);
        assertEquals(baseline.getAngle() * 1.05, upgraded.getAngle(), 1e-9);
    }

    @Test
    @DisplayName("Saved weapon ranks combine with temporary stats and extend Rapid Fire")
    void savedWeaponUpgradesAffectDamageCadenceAndRapidFire() {
        ProgressionManager first = new ProgressionManager(savePath);
        first.addMoney(300);
        assertTrue(first.purchase("damage"));
        assertTrue(first.purchase("damage"));
        assertTrue(first.purchase("fire_rate"));
        assertTrue(first.purchase("rapid_fire_duration"));

        Player player = new Player(1500, 1500);
        new ProgressionManager(savePath).applyToPlayer(player);
        assertEquals(1.16, player.getGlobalDamageMultiplier(), 1e-9);
        assertEquals(1.0 / 1.06, player.getFireRateMultiplier(), 1e-9);

        player.applyStat(StatType.GLOBAL_DAMAGE, 10);
        player.applyStat(StatType.FIRE_RATE, 15);
        player.applyPowerUp(PowerUpType.RAPID_FIRE);
        assertEquals(1.26, player.getGlobalDamageMultiplier(), 1e-9);
        assertEquals(PowerUpType.RAPID_FIRE.fireRateMultiplier / 1.21, player.getFireRateMultiplier(), 1e-9);
        assertEquals(PowerUpType.RAPID_FIRE.duration + 1, player.getPowerUpRemaining(PowerUpType.RAPID_FIRE));

        player.reset(1500, 1500);
        assertEquals(1.16, player.getGlobalDamageMultiplier(), 1e-9);
        assertEquals(1.0 / 1.06, player.getFireRateMultiplier(), 1e-9);
        assertFalse(player.hasPowerUp(PowerUpType.RAPID_FIRE));
    }

    @Test
    @DisplayName("Saved shield ranks extend post-hit invulnerability")
    void savedShieldRanksExtendPostHitGrace() {
        ProgressionManager first = new ProgressionManager(savePath);
        first.addMoney(100);
        assertTrue(first.purchase("invulnerability_duration"));

        Player player = new Player(1500, 1500);
        new ProgressionManager(savePath).applyToPlayer(player);
        player.takeDamage(10);
        player.update(Player.INVULN_TIME + 0.1);
        assertTrue(player.isInvulnerable());
        player.update(0.06);
        assertFalse(player.isInvulnerable());
    }

    @Test
    @DisplayName("A failed save keeps earned coins for retry and rolls back a purchase")
    void failedSaveCanRetryWithoutRepurchasing() throws IOException {
        Path blockedDirectory = tempDir.resolve("blocked");
        Path blockedSave = blockedDirectory.resolve("progression.sav");
        ProgressionManager pm = new ProgressionManager(blockedSave);
        Files.createFile(blockedDirectory);

        assertThrows(UncheckedIOException.class, () -> pm.addMoney(60));
        assertTrue(pm.hasUnsavedChanges());
        assertThrows(UncheckedIOException.class, () -> pm.purchase("health"));
        assertEquals(60, pm.getMoney());
        assertEquals(0, pm.getRank("health"));
        assertTrue(pm.hasUnsavedChanges());

        Files.delete(blockedDirectory);
        pm.save();
        assertFalse(pm.hasUnsavedChanges());
        ProgressionManager reloaded = new ProgressionManager(blockedSave);
        assertEquals(60, reloaded.getMoney());
        assertEquals(0, reloaded.getRank("health"));
    }
}
