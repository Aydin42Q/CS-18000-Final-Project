import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Owns the meta-progression that persists between runs and between launches
 * (SPEC §12): the player's banked money, the ranks of permanent upgrades, and
 * which sectors are unlocked. It is deliberately free of any Swing/AWT/game-window
 * dependency so it can be exercised headlessly from the JUnit suite.
 *
 * <p>State is written back to disk on every change that matters (money is saved
 * "as currency is collected" per SPEC §12). A file {@link Path} may be supplied;
 * when it is {@code null} the manager runs purely in memory, which is convenient
 * for tests that only check logic and for a first launch before a save exists.
 *
 * <p>Two kinds of sector unlock exist (SPEC §12):<ul>
 *   <li><b>Persistent</b> unlocks earned by winning a previous sector — saved to disk.</li>
 *   <li><b>Temporary</b> "unlock-all" grading bypass — never saved.</li>
 * </ul>
 */
public class ProgressionManager {

    // --- Upgrade catalog (SPEC §12 permanent shop) ---

    public enum UpgradeCategory { FLIGHT, WEAPONS, SURVIVAL }

    /** Immutable definition of a purchasable permanent upgrade. */
    public static final class UpgradeDef {
        public final String id;
        public final String name;
        public final UpgradeCategory category;
        public final String description;
        public final int maxRank;
        public final int baseCost;   // cost to buy the FIRST rank (from rank 0)
        public final int costGrowth; // additional cost per already-owned rank

        UpgradeDef(String id, String name, UpgradeCategory category, String description,
                   int maxRank, int baseCost, int costGrowth) {
            this.id = id;
            this.name = name;
            this.category = category;
            this.description = description;
            this.maxRank = maxRank;
            this.baseCost = baseCost;
            this.costGrowth = costGrowth;
        }

        /** Money required to advance from {@code currentRank} to the next rank. */
        public int costForNext(int currentRank) {
            return baseCost + currentRank * costGrowth;
        }
    }

    /** Health upgrade grants this many extra max HP per rank (SPEC §5/§12). */
    public static final int HEALTH_BONUS_PER_RANK = 25;
    private static final int SPEED_BONUS_PER_RANK = 25;
    private static final int MAGNET_BONUS_PER_RANK = 30;
    private static final int ACCELERATION_BONUS_PER_RANK = 10;
    private static final int DAMAGE_BONUS_PER_RANK = 8;
    private static final int FIRE_RATE_BONUS_PER_RANK = 6;
    private static final int TURN_RATE_BONUS_PER_RANK = 5;
    private static final int RAPID_FIRE_DURATION_BONUS_PER_RANK = 1;
    private static final double INVULNERABILITY_DURATION_BONUS_PER_RANK = 0.15;

    private static final String HEALTH = "health";
    private static final String SPEED = "speed";
    private static final String MAGNET = "magnet";
    private static final String ACCELERATION = "acceleration";
    private static final String DAMAGE = "damage";
    private static final String FIRE_RATE = "fire_rate";
    private static final String TURN_RATE = "turn_rate";
    private static final String RAPID_FIRE_DURATION = "rapid_fire_duration";
    private static final String INVULNERABILITY_DURATION = "invulnerability_duration";

    private static final Map<String, UpgradeDef> CATALOG = new LinkedHashMap<>();
    static {
        UpgradeDef[] defs = {
            new UpgradeDef(HEALTH, "Reinforced Hull", UpgradeCategory.SURVIVAL,
                    "+" + HEALTH_BONUS_PER_RANK + " max HP per rank", 5, 50, 25),
            new UpgradeDef(SPEED, "Ion Thrusters", UpgradeCategory.FLIGHT,
                    "+" + SPEED_BONUS_PER_RANK + " px/s top speed per rank", 5, 40, 20),
            new UpgradeDef(MAGNET, "Cargo Magnet", UpgradeCategory.SURVIVAL,
                    "+" + MAGNET_BONUS_PER_RANK + " px pickup radius per rank", 3, 30, 15),
            new UpgradeDef(ACCELERATION, "Thrust Boost", UpgradeCategory.FLIGHT,
                    "+" + ACCELERATION_BONUS_PER_RANK + "% acceleration per rank", 5, 45, 20),
            new UpgradeDef(DAMAGE, "Weapon Amplifiers", UpgradeCategory.WEAPONS,
                    "+" + DAMAGE_BONUS_PER_RANK + "% weapon damage per rank", 5, 60, 30),
            new UpgradeDef(FIRE_RATE, "Rapid Cycling", UpgradeCategory.WEAPONS,
                    "+" + FIRE_RATE_BONUS_PER_RANK + "% fire rate per rank", 5, 55, 25),
            new UpgradeDef(TURN_RATE, "Gyro Stabilizer", UpgradeCategory.FLIGHT,
                    "+" + TURN_RATE_BONUS_PER_RANK + "% turn rate per rank", 5, 35, 15),
            new UpgradeDef(RAPID_FIRE_DURATION, "Overdrive Cell", UpgradeCategory.WEAPONS,
                    "+" + RAPID_FIRE_DURATION_BONUS_PER_RANK + " s Rapid Fire duration per rank", 3, 35, 20),
            new UpgradeDef(INVULNERABILITY_DURATION, "Shield Emitters", UpgradeCategory.SURVIVAL,
                    "+" + INVULNERABILITY_DURATION_BONUS_PER_RANK + " s post-hit immunity per rank", 3, 55, 25),
        };
        for (UpgradeDef d : defs) CATALOG.put(d.id, d);
    }

    /** The sector that is always available on a fresh save. */
    public static final String DEFAULT_SECTOR = "1";
    /** Total number of playable sectors (SPEC §11: 3). */
    public static final int SECTOR_COUNT = 3;

    // --- Live state ---
    private int money;
    private final Map<String, Integer> ranks = new LinkedHashMap<>();
    private final Set<String> unlockedSectors = new LinkedHashSet<>();   // persisted
    private final Set<String> tempUnlockedSectors = new LinkedHashSet<>(); // NOT persisted

    private final Path saveFile; // null => in-memory only
    private boolean unsavedChanges;

    /** @param saveFile disk location for persistence, or {@code null} for in-memory. */
    public ProgressionManager(Path saveFile) {
        this.saveFile = saveFile;
        // Sector 1 is unlocked by default on a brand-new progression.
        unlockedSectors.add(DEFAULT_SECTOR);
        reload();
    }

    // --- Money (SPEC §12 currency) ---

    public int getMoney() { return money; }

    /**
     * Banks collected money (from money pickups). Persisted immediately, per SPEC
     * §12 ("Saving: As currency is collected"). Non-positive amounts are ignored.
     */
    public void addMoney(int amount) {
        if (amount <= 0) return;
        money = (int) Math.min(Integer.MAX_VALUE, (long) money + amount);
        unsavedChanges = saveFile != null;
        save();
    }

    // --- Purchasing (SPEC §12 upgrade shop) ---

    public static List<UpgradeDef> getUpgradeCatalog() {
        return List.copyOf(CATALOG.values());
    }

    public static boolean isKnownUpgrade(String id) {
        return CATALOG.containsKey(id);
    }

    public int getRank(String id) {
        return ranks.getOrDefault(id, 0);
    }

    public int getMaxRank(String id) {
        UpgradeDef d = CATALOG.get(id);
        return d == null ? 0 : d.maxRank;
    }

    /** Cost of the next rank for {@code id}, or {@code -1} if unknown/maxed. */
    public int getUpgradeCost(String id) {
        UpgradeDef d = CATALOG.get(id);
        if (d == null) return -1;
        if (getRank(id) >= d.maxRank) return -1;
        return d.costForNext(getRank(id));
    }

    /** True when the upgrade exists, is not maxed, and the player can afford it. */
    public boolean canPurchase(String id) {
        UpgradeDef d = CATALOG.get(id);
        if (d == null) return false;
        int rank = getRank(id);
        if (rank >= d.maxRank) return false;
        return money >= d.costForNext(rank);
    }

    /**
     * Attempts to buy one rank of {@code id}. On success it deducts the cost,
     * increments the rank and persists; on failure (unknown id, maxed, or
     * insufficient funds) nothing changes. If saving fails, rolls back the
     * purchase and reports the I/O error. Returns whether the purchase occurred.
     */
    public boolean purchase(String id) {
        UpgradeDef d = CATALOG.get(id);
        if (d == null) return false;
        int rank = getRank(id);
        if (rank >= d.maxRank) return false;
        int cost = d.costForNext(rank);
        if (money < cost) return false; // insufficient funds
        int previousMoney = money;
        money -= cost;
        ranks.put(id, rank + 1);
        try {
            save();
        } catch (UncheckedIOException ex) {
            money = previousMoney;
            if (rank == 0) {
                ranks.remove(id);
            } else {
                ranks.put(id, rank);
            }
            throw ex;
        }
        return true;
    }

    // --- Derived bonuses (applied to newly started runs, SPEC §12) ---

    /** Extra max HP granted by owned {@code health} ranks. */
    public int getHealthBonus() {
        return getRank(HEALTH) * HEALTH_BONUS_PER_RANK;
    }

    /**
     * Applies the permanent bonuses to a fresh or reset {@link Player} so the
     * purchased benefits take effect for a new run (SPEC §12 "Purchased benefits").
     */
    public void applyToPlayer(Player player) {
        if (player == null) return;
        player.setPermanentFlightBonuses(
                getRank(SPEED) * SPEED_BONUS_PER_RANK,
                getRank(ACCELERATION) * ACCELERATION_BONUS_PER_RANK,
                getRank(TURN_RATE) * TURN_RATE_BONUS_PER_RANK);
        player.setPermanentWeaponBonuses(
                getRank(DAMAGE) * DAMAGE_BONUS_PER_RANK,
                getRank(FIRE_RATE) * FIRE_RATE_BONUS_PER_RANK,
                getRank(RAPID_FIRE_DURATION) * RAPID_FIRE_DURATION_BONUS_PER_RANK);
        player.setPermanentSurvivalBonuses(Player.MAX_HEALTH + getHealthBonus(),
                getRank(MAGNET) * MAGNET_BONUS_PER_RANK,
                getRank(INVULNERABILITY_DURATION) * INVULNERABILITY_DURATION_BONUS_PER_RANK);
    }

    // --- Sector unlocks (SPEC §12) ---

    public boolean isSectorUnlocked(String sectorId) {
        return isSectorPermanentlyUnlocked(sectorId) || tempUnlockedSectors.contains(sectorId);
    }

    boolean isSectorPermanentlyUnlocked(String sectorId) {
        return unlockedSectors.contains(sectorId);
    }

    /**
     * Earns a persistent sector unlock (e.g. after winning the previous sector)
     * and saves it. The default sector and unknown ids behave sensibly.
     */
    public void unlockSector(String sectorId) {
        if (sectorId == null || sectorId.isEmpty()) return;
        if (unlockedSectors.add(sectorId)) {
            unsavedChanges = saveFile != null;
            save();
        }
    }

    /**
     * Grading-only bypass: unlocks every sector for the current session but does
     * NOT persist (SPEC §12 "Temporary grading unlocks: Not saved").
     */
    public void unlockAllSectorsTemporary() {
        for (int i = 1; i <= SECTOR_COUNT; i++) {
            tempUnlockedSectors.add(String.valueOf(i));
        }
        // Intentionally no save().
    }

    public List<String> persistedUnlockedSectors() {
        return new ArrayList<>(unlockedSectors);
    }

    // --- Persistence (SPEC §12) ---

    /** Whether a persistent change is waiting for a failed write to be retried. */
    public boolean hasUnsavedChanges() { return unsavedChanges; }

    /**
     * Writes the current persisted state to the save file. No-op when running
     * in memory (null path). Temporary unlocks are never written.
     */
    public void save() {
        if (saveFile == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("money=").append(money).append('\n');
        for (Map.Entry<String, Integer> e : ranks.entrySet()) {
            if (e.getValue() > 0) {
                sb.append("rank.").append(e.getKey()).append('=').append(e.getValue()).append('\n');
            }
        }
        for (String s : unlockedSectors) {
            sb.append("sector=").append(s).append('\n');
        }
        Path target = saveFile.toAbsolutePath();
        Path directory = target.getParent();
        try {
            Files.createDirectories(directory);
            Path pendingSave = Files.createTempFile(directory, "progression-", ".tmp");
            try {
                Files.writeString(pendingSave, sb, StandardCharsets.UTF_8);
                try {
                    Files.move(pendingSave, target, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(pendingSave, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ex) {
                try {
                    Files.deleteIfExists(pendingSave);
                } catch (IOException cleanupError) {
                    ex.addSuppressed(cleanupError);
                }
                throw ex;
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to save progression", ex);
        }
        unsavedChanges = false;
    }

    /**
     * Re-reads the persisted state from disk, replacing the current
     * money/ranks/persistent-sector set. Temporary unlocks are cleared, matching a
     * fresh load (e.g. a new application launch). No-op in memory mode.
     */
    public void reload() {
        if (saveFile == null) return;
        List<String> lines;
        try {
            lines = Files.readAllLines(saveFile, StandardCharsets.UTF_8);
        } catch (NoSuchFileException ex) {
            return;
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to load progression", ex);
        }
        // Replace the live state only once the file has been read successfully.
        money = 0;
        ranks.clear();
        unlockedSectors.clear();
        unlockedSectors.add(DEFAULT_SECTOR);
        tempUnlockedSectors.clear();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty() || !line.contains("=")) continue;
            int eq = line.indexOf('=');
            String key = line.substring(0, eq).trim();
            String val = line.substring(eq + 1).trim();
            try {
                if (key.equals("money")) {
                    money = Math.max(0, Integer.parseInt(val));
                } else if (key.startsWith("rank.")) {
                    String id = key.substring("rank.".length());
                    UpgradeDef upgrade = CATALOG.get(id);
                    if (upgrade != null) {
                        ranks.put(id, Math.clamp(Integer.parseInt(val), 0, upgrade.maxRank));
                    }
                } else if (key.equals("sector")) {
                    unlockedSectors.add(val);
                }
            } catch (NumberFormatException ignored) {
                // Skip malformed lines rather than crash a load.
            }
        }
        unsavedChanges = false;
    }
}
