import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The set of weapons the player currently carries (SPEC §7 "Maximum equipped weapons:
 * 6"). This is the framework that lets the game grow past the single Pulse Cannon:
 * every {@link Weapon} is stored keyed by its {@link WeaponType}, so acquiring a
 * second distinct weapon is just {@link #add(WeaponType)}, and firing drives all of
 * them on independent cooldowns.
 *
 * <p>Adding more weapons requires no changes here — the {@link GamePanel} iterates
 * {@link #weapons()} every tick and the {@link UpgradeGenerator} enumerates the
 * {@link WeaponType} catalogue, so a new {@link WeaponType} + {@link Weapon} subclass
 * slots straight in.
 */
public class WeaponLoadout {

    /** Hard cap on simultaneously-equipped weapons (SPEC §7). */
    public static final int MAX_WEAPONS = 6;

    private final Map<WeaponType, Weapon> byType = new EnumMap<>(WeaponType.class);
    /** Preserves acquisition order for stable HUD/draw ordering. */
    private final List<Weapon> order = new ArrayList<>();

    public boolean hasSlot() { return order.size() < MAX_WEAPONS; }

    /** True when a weapon of {@code type} is already equipped. */
    public boolean has(WeaponType type) { return byType.containsKey(type); }

    /** Number of weapons currently equipped. */
    public int size() { return order.size(); }

    /**
     * Acquires a new weapon of {@code type} at rank 1 and returns it, or {@code null}
     * when the type is unknown/unimplemented, already equipped, or the loadout is full.
     */
    public Weapon add(WeaponType type) {
        if (type == null || !type.implemented()) return null;
        if (byType.containsKey(type) || order.size() >= MAX_WEAPONS) return null;
        Weapon w = type.create();
        byType.put(type, w);
        order.add(w);
        return w;
    }

    /**
     * Raises the equipped weapon of {@code type} one rank.
     * @return {@code true} if it existed and leveled up (was not already maxed)
     */
    public boolean upgrade(WeaponType type) {
        Weapon w = byType.get(type);
        return w != null && w.upgradeRank();
    }

    /** The equipped weapon of {@code type}, or {@code null}. */
    public Weapon get(WeaponType type) { return byType.get(type); }

    /** The rank of an equipped weapon (0 if not owned). */
    public int rankOf(WeaponType type) {
        Weapon w = byType.get(type);
        return w == null ? 0 : w.getRank();
    }

    /** Every weapon an upgrade is still available for (owned, not max rank). */
    public List<WeaponType> upgradeableTypes() {
        List<WeaponType> out = new ArrayList<>();
        for (Weapon w : order) {
            if (!w.isMaxRank()) out.add(w.getType());
        }
        return out;
    }

    /** Read-only, acquisition-ordered view of the equipped weapons. */
    public List<Weapon> weapons() { return Collections.unmodifiableList(order); }

    /**
     * Ticks every weapon and returns all projectiles fired this frame. The
     * rapid-fire power-up multiplier is applied to each weapon here so a single call
     * fully advances the loadout's firing cadence.
     */
    public List<Projectile> updateAll(double dt, boolean firing, Entity shooter,
                                      List<? extends Entity> targets,
                                      double fireRateMultiplier, double damageMultiplier) {
        List<Projectile> spawned = new ArrayList<>();
        for (Weapon w : order) {
            w.setFireRateMultiplier(fireRateMultiplier);
            w.setDamageMultiplier(damageMultiplier);
            spawned.addAll(w.update(dt, firing, shooter, targets));
        }
        return spawned;
    }

    /** True when any equipped weapon currently has an enemy locked on. */
    public boolean anyLockedOn() {
        for (Weapon w : order) if (w.isLockedOn()) return true;
        return false;
    }

    /** Clears cooldowns/locks/transient multipliers on every weapon (run restart). */
    public void reset() {
        for (Weapon w : order) w.reset();
    }

    /** Drops every weapon (run restart); the caller re-adds the starting loadout. */
    public void clear() {
        byType.clear();
        order.clear();
    }
}
