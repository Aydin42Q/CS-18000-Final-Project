import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §10 "Stat upgrades" (the run-stat half applied to {@link Player}) and §9
 * "Experience crystals" (the {@link Enemy} XP drop). Verifies that
 * {@link Player#applyStat} dispatches each {@link StatType} to the right aggregate,
 * that MAX_HEALTH is additive on top of a permanent ceiling and heals immediately,
 * that {@link Player#reset} strips run bonuses while keeping permanent shop HP, and
 * that an {@link Enemy}'s XP scales with its difficulty-scaled max health.
 */
class PlayerStatTest {

    private static Player player() {
        return new Player(1500, 1500);
    }

    @Test
    @DisplayName("MOVE_SPEED / MAGNET / GLOBAL_DAMAGE / FIRE_RATE feed the right getters")
    void scalarStatsDispatch() {
        Player p = player();
        double baseSpeed = p.getEffectiveMaxSpeed();

        p.applyStat(StatType.MOVE_SPEED, 40.0);
        assertEquals(baseSpeed + 40.0, p.getEffectiveMaxSpeed(), 1e-9);

        p.applyStat(StatType.MAGNET, 25.0);
        assertEquals(25.0, p.getMagnetBonus(), 1e-9);

        p.applyStat(StatType.GLOBAL_DAMAGE, 10.0);
        assertEquals(1.10, p.getGlobalDamageMultiplier(), 1e-9);

        p.applyStat(StatType.FIRE_RATE, 100.0);
        // 100% faster => cooldown halved => multiplier 0.5.
        assertEquals(0.5, p.getFireRateMultiplier(), 1e-9);
    }

    @Test
    @DisplayName("MAX_HEALTH raises the ceiling additively and heals the ship immediately")
    void maxHealthRaisesAndHeals() {
        Player p = player();
        p.takeDamage(50);            // drop current HP well below max
        int maxBefore = p.getMaxHealth();
        int hpBefore = p.getHealth();

        p.applyStat(StatType.MAX_HEALTH, 20.0);

        assertEquals(maxBefore + 20, p.getMaxHealth());
        assertEquals(hpBefore + 20, p.getHealth());
        assertEquals(20, p.getMaxHealthBonus());
    }

    @Test
    @DisplayName("Stacking the same stat is additive")
    void statStacks() {
        Player p = player();
        p.applyStat(StatType.MAGNET, 10.0);
        p.applyStat(StatType.MAGNET, 15.0);
        assertEquals(25.0, p.getMagnetBonus(), 1e-9);
    }

    @Test
    void turnRateBonusAddsToShopTurnRate() {
        Player shopOnly = player();
        shopOnly.setPermanentFlightBonuses(0, 0, 25);
        Player upgraded = player();
        upgraded.setPermanentFlightBonuses(0, 0, 25);
        upgraded.applyStat(StatType.TURN_RATE, 0.12);
        upgraded.applyStat(StatType.TURN_RATE, 0.11);

        double dt = 1.0 / 60.0;
        shopOnly.update(dt, false, false, false, true);
        upgraded.update(dt, false, false, false, true);
        assertEquals(shopOnly.getAngle() + 0.23 * dt, upgraded.getAngle(), 1e-9);
    }

    @Test
    void postHitImmunityBonusAppliesOnTheNextHit() {
        Player p = player();
        p.setPermanentSurvivalBonuses(Player.MAX_HEALTH, 0, 0.15);
        double shopDuration = Player.INVULN_TIME + 0.15;

        p.takeDamage(10);
        p.applyStat(StatType.POST_HIT_IMMUNITY, 0.17);
        p.update(shopDuration + 0.01);
        assertFalse(p.isInvulnerable());

        p.takeDamage(10);
        p.update(shopDuration + 0.01);
        assertTrue(p.isInvulnerable());
        p.takeDamage(10);
        assertEquals(Player.MAX_HEALTH - 20, p.getHealth());

        p.update(0.17);
        assertFalse(p.isInvulnerable());

        PowerUpType invulnerability = PowerUpType.INVULNERABILITY;
        p.applyPowerUp(invulnerability);
        assertEquals(invulnerability.duration, p.getPowerUpRemaining(invulnerability), 1e-9);
    }

    @Test
    @DisplayName("Non-positive or non-finite stat values are ignored")
    void ignoresBadValues() {
        Player p = player();
        p.applyStat(StatType.MOVE_SPEED, 0.0);
        p.applyStat(StatType.MOVE_SPEED, -10.0);
        p.applyStat(StatType.MOVE_SPEED, Double.NaN);
        p.applyStat(null, 50.0);
        assertEquals(Player.MAX_SPEED, p.getEffectiveMaxSpeed(), 1e-9);
    }

    @Test
    @DisplayName("reset() clears run-stat bonuses but preserves permanent shop max HP")
    void resetKeepsPermanentDropsRun() {
        Player p = player();
        p.setMaxHealth(150);          // permanent shop upgrade (before run bonuses)
        p.applyStat(StatType.MAX_HEALTH, 40.0);
        p.applyStat(StatType.MAGNET, 30.0);
        p.applyStat(StatType.GLOBAL_DAMAGE, 10.0);
        assertEquals(190, p.getMaxHealth());

        p.reset(1500, 1500);

        assertEquals(150, p.getMaxHealth());     // permanent kept, run bonus gone
        assertEquals(150, p.getHealth());        // refilled to permanent max
        assertEquals(0, p.getMaxHealthBonus());
        assertEquals(0.0, p.getMagnetBonus(), 1e-9);
        assertEquals(1.0, p.getGlobalDamageMultiplier(), 1e-9);
    }

    @Test
    void shipStatsKeepShopAndRunBonusesSeparate() {
        Player p = player();
        p.setPermanentSurvivalBonuses(120, 0, 0.15);
        p.setPermanentFlightBonuses(0, 0, 25);
        p.setPermanentWeaponBonuses(15, 20, 2);
        p.applyStat(StatType.GLOBAL_DAMAGE, 45);
        p.applyStat(StatType.MAX_HEALTH, 12.6);
        p.applyStat(StatType.TURN_RATE, 0.23);
        p.applyStat(StatType.POST_HIT_IMMUNITY, 0.17);

        List<Player.ShipStat> expected = List.of(
                new Player.ShipStat("Weapon Damage Bonus", 15, 45, "%"),
                new Player.ShipStat("Max Health", 120, 13, "HP"),
                new Player.ShipStat("Turn Rate", 4.5, 0.23, "rad/s"),
                new Player.ShipStat("Post-hit Immunity", 1.15, 0.17, "s")
        );
        List<Player.ShipStat> beforeReset = p.getShipStats();
        assertTrue(beforeReset.containsAll(expected), beforeReset::toString);

        p.reset(1500, 1500);

        List<Player.ShipStat> afterReset = p.getShipStats();
        for (Player.ShipStat stat : expected) {
            Player.ShipStat resetStat = new Player.ShipStat(stat.name(), stat.base(), 0, stat.unit());
            assertTrue(afterReset.contains(resetStat), resetStat::toString);
        }
    }

    @Test
    @DisplayName("Enemy XP drop equals round(maxHealth / 5) and grows with difficulty scale")
    void enemyXpScalesWithHealth() {
        Scout weak = new Scout(800, 800, 1.0);
        Scout tough = new Scout(800, 800, 2.0);

        assertEquals(Math.max(1, (int) Math.round(weak.getMaxHealthValue() / 5.0)),
                weak.getXpDrop());
        assertTrue(tough.getXpDrop() >= weak.getXpDrop());
        assertTrue(tough.getXpDrop() > 1, "a scaled-up enemy drops more than the floor of 1");
    }
}
