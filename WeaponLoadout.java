import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The player's equipped weapons, keyed by type and updated on independent cooldowns.
 */
public class WeaponLoadout {

    /** Hard cap on simultaneously-equipped weapons (SPEC §7). */
    public static final int MAX_WEAPONS = 4;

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
     * when the type is unavailable, already equipped, or the loadout is full.
     */
    public Weapon add(WeaponType type) {
        if (type == null || !type.implemented()) return null;
        if (byType.containsKey(type) || !hasSlot()) return null;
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
