import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Builds the level-up offer set (SPEC §10 "Upgrade choices": three, categories New
 * weapon / Weapon upgrade / Stat). It is a pure function of the current
 * {@link WeaponLoadout}, the run time, and a seedable {@link Random} — no game state
 * is mutated — so the whole selection policy is unit-testable headlessly (SPEC §14).
 *
 * <p><b>The policy (matches the brief):</b>
 * <ol>
 *   <li>Gather <em>weapon options</em>: every {@link UpgradeOption.Category#NEW_WEAPON}
 *       the player could add (implemented, unowned, slot free) plus every
 *       {@link UpgradeOption.Category#WEAPON_UPGRADE} for owned, not-yet-maxed weapons.</li>
 *   <li>Offer <b>up to three</b> cards. When weapon options exist, up to two of them
 *       are shown (so a weapon choice is usually present) topped up with distinct
 *       randomized {@link StatType} offers. Fewer weapon cards appear when fewer
 *       options exist — but stat offers always fill the remaining slots, because
 *       stats are an effectively infinite, escalating pool.</li>
 *   <li>When there are <b>no</b> weapon options at all (everything owned and maxed),
 *       the weapon slot is taken by a single {@link UpgradeOption.Category#CONSOLATION}
 *       "Supplies" card (25 coins and 25 HP, SPEC §10 "Exhausted upgrade pool") and the
 *       other two slots are still filled with randomized stat offers.</li>
 * </ol>
 *
 * <p>Weapon cards are static/deterministic per rank (see {@link WeaponType}); stat cards
 * are randomized and their magnitudes scale with {@code runTimeSeconds} (see
 * {@link StatType#bandAt}).
 */
public class UpgradeGenerator {

    /** SPEC §10 "Upgrade choices": three. */
    public static final int MAX_CHOICES = 3;
    /** At most this many weapon cards among the choices (the rest are stats). */
    public static final int MAX_WEAPON_CARDS = 2;

    /** Consolation reward when no weapon upgrade remains (SPEC §10 exhausted pool). */
    public static final int CONSOLATION_COINS = 25;
    public static final int CONSOLATION_HP = 25;

    private final Random rng;

    public UpgradeGenerator() { this(new Random()); }

    /** Seeded constructor for deterministic tests. */
    public UpgradeGenerator(long seed) { this(new Random(seed)); }

    public UpgradeGenerator(Random rng) { this.rng = rng; }

    /**
     * Produces the offer set for one level-up.
     *
     * @param loadout         the player's current weapons (source of weapon options)
     * @param runTimeSeconds  elapsed run time, used to escalate stat magnitudes
     */
    public List<UpgradeOption> generate(WeaponLoadout loadout, double runTimeSeconds) {
        List<UpgradeOption> weaponOptions = collectWeaponOptions(loadout);
        List<UpgradeOption> offers = new ArrayList<>();

        if (weaponOptions.isEmpty()) {
            // Nothing left to upgrade weapon-wise: the Supplies consolation card takes
            // the weapon slot, and the remaining slots are still filled with stats below.
            offers.add(UpgradeOption.consolation(CONSOLATION_COINS, CONSOLATION_HP));
        } else {
            Collections.shuffle(weaponOptions, rng);
            int weaponSlots = Math.min(MAX_WEAPON_CARDS, weaponOptions.size());
            for (int i = 0; i < weaponSlots; i++) offers.add(weaponOptions.get(i));
        }

        // Top up the remaining slots with distinct, time-escalated stat offers.
        List<StatType> statPool = new ArrayList<>(List.of(StatType.values()));
        Collections.shuffle(statPool, rng);
        for (StatType s : statPool) {
            if (offers.size() >= MAX_CHOICES) break;
            offers.add(UpgradeOption.stat(s, rollStatValue(s, runTimeSeconds)));
        }
        return offers;
    }

    /**
     * Rerolls a fresh set of the same size/shape for the level-up's single reroll
     * (SPEC §10 "Rerolls: 1 per level-up"). Semantically identical to {@link #generate};
     * kept separate so the {@link GamePanel} intent ("a reroll", not "a new level") is
     * explicit and so future reroll rules (e.g. excluding previously-shown options)
     * have one obvious home.
     */
    public List<UpgradeOption> reroll(WeaponLoadout loadout, double runTimeSeconds) {
        return generate(loadout, runTimeSeconds);
    }

    // --- internals ---

    /** All NEW_WEAPON + WEAPON_UPGRADE cards currently available (one kind per type). */
    private List<UpgradeOption> collectWeaponOptions(WeaponLoadout loadout) {
        List<UpgradeOption> out = new ArrayList<>();

        // New weapons: implemented, not owned, and a slot is free.
        if (loadout.hasSlot()) {
            for (WeaponType t : WeaponType.values()) {
                if (t.implemented() && !loadout.has(t)) {
                    out.add(UpgradeOption.newWeapon(t));
                }
            }
        }
        // Weapon upgrades: owned weapons below max rank.
        for (WeaponType t : loadout.upgradeableTypes()) {
            out.add(UpgradeOption.weaponUpgrade(t, loadout.rankOf(t) + 1));
        }
        return out;
    }

    /** Uniform draw from the stat's time-escalated band, rounded to a whole number. */
    private double rollStatValue(StatType type, double runTimeSeconds) {
        double[] band = type.bandAt(runTimeSeconds);
        double v = band[0] + rng.nextDouble() * (band[1] - band[0]);
        return Math.max(1, Math.round(v));
    }
}
