import java.awt.Color;

/**
 * One selectable card on the level-up screen (SPEC §10 "Upgrade choices"). It is a
 * plain, immutable data holder — no game mutation lives here — so the
 * {@link UpgradeGenerator} that builds offers and the {@link LevelUpMenu} that draws
 * them stay free of side effects, and the whole selection rule can be tested headlessly.
 *
 * <p>The {@link Category} maps onto the SPEC §10 "Upgrade categories" plus the
 * exhaustion reward:
 * <ul>
 *   <li>{@link Category#NEW_WEAPON} — acquire a weapon not yet owned (payload {@code weaponType}).</li>
 *   <li>{@link Category#WEAPON_UPGRADE} — raise an owned weapon one rank (payload {@code weaponType}).</li>
 *   <li>{@link Category#STAT} — a randomized, time-escalated ship stat (payload {@code statType} + {@code statValue}).</li>
 *   <li>{@link Category#CONSOLATION} — no weapon upgrades remain: grant coins + HP (payload amounts).</li>
 * </ul>
 *
 * <p>Applying an option (mutating {@link Player} / {@link WeaponLoadout} / currency) is
 * the {@link GamePanel}'s job; it switches on {@link #category} and reads the payload.
 */
public final class UpgradeOption {

    /** The kind of upgrade a card represents. */
    public enum Category { NEW_WEAPON, WEAPON_UPGRADE, STAT, CONSOLATION }

    public final Category category;
    public final String title;        // card headline, e.g. "Pulse Cannon Lv.2"
    public final String description;  // secondary line, e.g. "+Damage / fire-rate / range"
    public final String tag;          // small badge, e.g. "NEW WEAPON" / "MILESTONE" / stat unit
    public final Color color;

    /** Payload: the weapon this card acquires/upgrades (null for STAT/CONSOLATION). */
    public final WeaponType weaponType;
    /** Payload: the stat this card grants (null unless STAT). */
    public final StatType statType;
    /** Payload: the stat magnitude (0 unless STAT). Percent stats are in percent units. */
    public final double statValue;
    /** Payload: coins granted (0 unless CONSOLATION). */
    public final int coins;
    /** Payload: HP restored (0 unless CONSOLATION). */
    public final int hp;

    private UpgradeOption(Category category, String title, String description, String tag,
                          Color color, WeaponType weaponType, StatType statType,
                          double statValue, int coins, int hp) {
        this.category = category;
        this.title = title;
        this.description = description;
        this.tag = tag;
        this.color = color;
        this.weaponType = weaponType;
        this.statType = statType;
        this.statValue = statValue;
        this.coins = coins;
        this.hp = hp;
    }

    // --- Factories ---

    /** Acquire a new weapon of {@code type}. */
    public static UpgradeOption newWeapon(WeaponType type) {
        return new UpgradeOption(Category.NEW_WEAPON, type.displayName,
                "Acquire a brand-new weapon", "NEW WEAPON", type.color,
                type, null, 0, 0, 0);
    }

    /** Upgrade an owned {@code type} to {@code toRank}. Milestone ranks advertise their qualitative change. */
    public static UpgradeOption weaponUpgrade(WeaponType type, int toRank) {
        boolean milestone = type.isMilestone(toRank);
        String tag = milestone ? "MILESTONE" : "RANK UP";
        String desc = type.upgradeBlurb(toRank);
        return new UpgradeOption(Category.WEAPON_UPGRADE,
                type.displayName + "  Lv." + toRank, desc, tag, type.color,
                type, null, 0, 0, 0);
    }

    /** Grant {@code type} at the rolled {@code value} (already escalated for run time). */
    public static UpgradeOption stat(StatType type, double value) {
        return new UpgradeOption(Category.STAT, type.displayName,
                type.blurb, type.format(value), type.color,
                null, type, value, 0, 0);
    }

    /** Exhaustion reward: {@code coins} banked and {@code hp} healed. */
    public static UpgradeOption consolation(int coins, int hp) {
        return new UpgradeOption(Category.CONSOLATION, "Supplies",
                "Nothing left to upgrade — " + coins + " coins & +" + hp + " HP",
                "REWARD", new Color(255, 205, 60),
                null, null, 0, coins, hp);
    }
}
