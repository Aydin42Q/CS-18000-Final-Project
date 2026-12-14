import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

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

    private static WeaponLoadout fullLoadout() {
        WeaponLoadout loadout = new WeaponLoadout();
        for (WeaponType type : List.of(WeaponType.PULSE_CANNON, WeaponType.POINT_DEFENSE,
                WeaponType.RAILGUN, WeaponType.PHOTON_BEAM)) {
            assertNotNull(loadout.add(type));
        }
        assertEquals(4, loadout.size());
        assertFalse(loadout.hasSlot());
        return loadout;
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
    @DisplayName("Four equipped weapons block acquisitions and allow owned rank upgrades")
    void fullLoadoutOnlyOffersOwnedWeaponUpgrades() {
        WeaponLoadout loadout = fullLoadout();
        assertNull(loadout.add(WeaponType.MISSILE_BATTERY));
        assertFalse(loadout.has(WeaponType.MISSILE_BATTERY));
        for (Weapon weapon : loadout.weapons()) {
            if (weapon.getType() == WeaponType.PULSE_CANNON) continue;
            while (weapon.upgradeRank()) { }
        }
        UpgradeGenerator gen = new UpgradeGenerator(7L);
        List<UpgradeOption> offers = gen.generate(loadout, 30.0);

        assertEquals(UpgradeGenerator.MAX_CHOICES, offers.size());
        assertTrue(offers.stream().noneMatch(o -> o.category == UpgradeOption.Category.NEW_WEAPON));
        assertEquals(1, weaponCards(offers), "only Pulse Cannon Lv.2 is available as a weapon card");

        UpgradeOption weapon = offers.stream()
                .filter(o -> o.category == UpgradeOption.Category.WEAPON_UPGRADE)
                .findFirst().orElseThrow();
        assertEquals(WeaponType.PULSE_CANNON, weapon.weaponType);
        assertTrue(loadout.upgrade(weapon.weaponType));
        assertEquals(2, loadout.rankOf(weapon.weaponType));
    }

    @Test
    @DisplayName("Every new weapon can appear before the loadout fills")
    void allSixNewWeaponsCanBeOffered() {
        assertEquals(7, WeaponType.values().length);
        WeaponLoadout loadout = freshLoadout();
        Set<WeaponType> offered = EnumSet.noneOf(WeaponType.class);
        UpgradeGenerator gen = new UpgradeGenerator(42L);
        for (int i = 0; i < 30; i++) {
            for (UpgradeOption option : gen.generate(loadout, 0)) {
                if (option.category == UpgradeOption.Category.NEW_WEAPON) offered.add(option.weaponType);
            }
        }
        assertEquals(EnumSet.complementOf(EnumSet.of(WeaponType.PULSE_CANNON)), offered);
    }

    @Test
    @DisplayName("Every stat can be offered with a value rounded to its own precision")
    void statValuesRespectBand() {
        UpgradeGenerator gen = new UpgradeGenerator(42L);
        WeaponLoadout loadout = freshLoadout();
        Set<StatType> offered = EnumSet.noneOf(StatType.class);
        Set<StatType> fractional = EnumSet.of(StatType.TURN_RATE, StatType.POST_HIT_IMMUNITY);
        double runTime = 91.0;
        for (int i = 0; i < 30; i++) {
            for (UpgradeOption option : gen.generate(loadout, runTime)) {
                if (option.category != UpgradeOption.Category.STAT) continue;
                StatType stat = option.statType;
                offered.add(stat);
                double precision = fractional.contains(stat) ? 0.01 : 1.0;
                double units = option.statValue / precision;
                double tolerance = precision / 2 + 1e-9;
                double[] band = stat.bandAt(runTime);
                assertTrue(option.statValue > 0, stat + " upgrade must be positive");
                assertEquals(Math.rint(units), units, 1e-9, stat + " roll precision");
                assertTrue(option.statValue >= band[0] - tolerance, stat + " roll below band");
                assertTrue(option.statValue <= band[1] + tolerance, stat + " roll above band");
            }
        }
        assertEquals(EnumSet.allOf(StatType.class), offered);
    }

    @Test
    @DisplayName("Additional ship upgrades show their magnitudes with physical units")
    void shipStatCardValuesShowUnits() {
        assertEquals("+0.24 rad/s", UpgradeOption.stat(StatType.TURN_RATE, 0.24).tag);
        assertEquals("+0.10 s", UpgradeOption.stat(StatType.POST_HIT_IMMUNITY, 0.10).tag);
    }

    @Test
    @DisplayName("A full loadout of max-rank weapons offers Supplies and two stat upgrades")
    void exhaustedPoolOffersConsolationPlusStats() {
        WeaponLoadout lo = fullLoadout();
        for (Weapon weapon : lo.weapons()) {
            while (weapon.upgradeRank()) { }
        }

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
