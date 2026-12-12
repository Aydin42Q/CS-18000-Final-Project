import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SPEC §10 "Upgrade choices" + "Exhausted upgrade pool" (headless half) and §14
 * "Experience progression". {@link UpgradeGenerator} is a pure function of the
 * {@link WeaponLoadout}, the run time and a seedable RNG, so its whole selection
 * policy — card count, the weapon/stat split, the consolation fallback, and the
 * time-escalation of stat magnitudes — is verified without any Swing or game loop.
 */
class UpgradeGeneratorTest {

    private static WeaponLoadout freshLoadout() {
        WeaponLoadout lo = new WeaponLoadout();
        lo.add(WeaponType.PULSE_CANNON);
        return lo;
    }

    private static long weaponCards(List<UpgradeOption> offers) {
        return offers.stream()
                .filter(o -> o.category == UpgradeOption.Category.NEW_WEAPON
                        || o.category == UpgradeOption.Category.WEAPON_UPGRADE)
                .count();
    }

    @Test
    @DisplayName("A start-of-run offer never exceeds MAX_CHOICES and always includes a weapon card")
    void boundedChoicesIncludeWeapon() {
        UpgradeGenerator gen = new UpgradeGenerator(42L);
        List<UpgradeOption> offers = gen.generate(freshLoadout(), 0.0);

        assertTrue(offers.size() >= 1 && offers.size() <= UpgradeGenerator.MAX_CHOICES);
        assertTrue(weaponCards(offers) >= 1, "a weapon option is always present when one exists");
        assertTrue(weaponCards(offers) <= UpgradeGenerator.MAX_WEAPON_CARDS);
    }

    @Test
    @DisplayName("The single owned, upgradeable weapon yields exactly one weapon card plus stat top-ups")
    void oneWeaponUpgradePlusStats() {
        UpgradeGenerator gen = new UpgradeGenerator(7L);
        List<UpgradeOption> offers = gen.generate(freshLoadout(), 30.0);

        assertEquals(UpgradeGenerator.MAX_CHOICES, offers.size());
        assertEquals(1, weaponCards(offers), "only Pulse Cannon Lv.2 is available as a weapon card");

        UpgradeOption weapon = offers.stream()
                .filter(o -> o.category == UpgradeOption.Category.WEAPON_UPGRADE)
                .findFirst().orElseThrow();
        assertEquals(WeaponType.PULSE_CANNON, weapon.weaponType);
    }

    @Test
    @DisplayName("Every offered STAT card's value lies inside that stat's time-escalated band")
    void statValuesRespectBand() {
        UpgradeGenerator gen = new UpgradeGenerator(123L);
        List<UpgradeOption> offers = gen.generate(freshLoadout(), 90.0);
        double runTime = 90.0;

        for (UpgradeOption o : offers) {
            if (o.category != UpgradeOption.Category.STAT) continue;
            double[] band = o.statType.bandAt(runTime);
            // rollStatValue rounds and floors at 1, so allow a 0.5 rounding margin.
            assertTrue(o.statValue >= Math.floor(band[0]) - 0.5,
                    o.statType + " value " + o.statValue + " below band " + band[0]);
            assertTrue(o.statValue <= Math.ceil(band[1]) + 0.5,
                    o.statType + " value " + o.statValue + " above band " + band[1]);
        }
    }

    @Test
    @DisplayName("When every weapon is owned and maxed, Supplies takes the weapon slot and two stats fill the rest")
    void exhaustedPoolOffersConsolationPlusStats() {
        WeaponLoadout lo = freshLoadout();
        while (lo.upgrade(WeaponType.PULSE_CANNON)) { /* drive to MAX_RANK */ }
        assertTrue(lo.get(WeaponType.PULSE_CANNON).isMaxRank());

        List<UpgradeOption> offers = new UpgradeGenerator(1L).generate(lo, 120.0);

        assertEquals(UpgradeGenerator.MAX_CHOICES, offers.size());
        UpgradeOption opt = offers.get(0);
        assertEquals(UpgradeOption.Category.CONSOLATION, opt.category);
        assertEquals(UpgradeGenerator.CONSOLATION_COINS, opt.coins);
        assertEquals(UpgradeGenerator.CONSOLATION_HP, opt.hp);
        // The remaining slots are stat offers, not weapon cards.
        assertEquals(0, weaponCards(offers));
        assertEquals(UpgradeGenerator.MAX_CHOICES - 1,
                offers.stream().filter(o -> o.category == UpgradeOption.Category.STAT).count());
    }

    @Test
    @DisplayName("reroll() honours the same shape as generate() (a fresh offer set, not a new level)")
    void rerollMatchesGenerateShape() {
        WeaponLoadout lo = freshLoadout();
        UpgradeGenerator gen = new UpgradeGenerator(2024L);
        List<UpgradeOption> first = gen.generate(lo, 60.0);
        List<UpgradeOption> rerolled = gen.reroll(lo, 60.0);

        assertEquals(first.size(), rerolled.size());
        assertTrue(weaponCards(rerolled) >= 1);
    }
}
