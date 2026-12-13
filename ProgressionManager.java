import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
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

    /** Immutable definition of a purchasable permanent upgrade. */
    public static final class UpgradeDef {
        public final String id;
        public final String name;
        public final int maxRank;
        public final int baseCost;   // cost to buy the FIRST rank (from rank 0)
        public final int costGrowth; // additional cost per already-owned rank

        UpgradeDef(String id, String name, int maxRank, int baseCost, int costGrowth) {
            this.id = id;
            this.name = name;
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

    private static final Map<String, UpgradeDef> CATALOG = new LinkedHashMap<>();
    static {
        UpgradeDef[] defs = {
            new UpgradeDef("health", "Reinforced Hull", 5, 50, 25),
            new UpgradeDef("speed",  "Ion Thrusters",   5, 40, 20),
            new UpgradeDef("magnet", "Cargo Magnet",    3, 30, 15),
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

    /** @param saveFile disk location for persistence, or {@code null} for in-memory. */
    public ProgressionManager(Path saveFile) {
        this.saveFile = saveFile;
        // Sector 1 is unlocked by default on a brand-new progression.
        unlockedSectors.add(DEFAULT_SECTOR);
        if (saveFile != null && Files.exists(saveFile)) {
            reload();
        }
    }

    // --- Money (SPEC §12 currency) ---

    public int getMoney() { return money; }

    /**
     * Banks collected money (from money pickups). Persisted immediately, per SPEC
     * §12 ("Saving: As currency is collected"). Non-positive amounts are ignored.
     */
    public void addMoney(int amount) {
        if (amount <= 0) return;
        money += amount;
        save();
    }

    // --- Purchasing (SPEC §12 upgrade shop) ---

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
     * insufficient funds) nothing changes. Returns whether the purchase occurred.
     */
    public boolean purchase(String id) {
        UpgradeDef d = CATALOG.get(id);
        if (d == null) return false;
        int rank = getRank(id);
        if (rank >= d.maxRank) return false;
        int cost = d.costForNext(rank);
        if (money < cost) return false; // insufficient funds
        money -= cost;
        ranks.put(id, rank + 1);
        save();
        return true;
    }

    // --- Derived bonuses (applied to newly started runs, SPEC §12) ---

    /** Extra max HP granted by owned {@code health} ranks. */
    public int getHealthBonus() {
        return getRank("health") * HEALTH_BONUS_PER_RANK;
    }

    /**
     * Applies the permanent bonuses to a freshly constructed {@link Player} so the
     * purchased benefits take effect for a new run (SPEC §12 "Purchased benefits").
     */
    public void applyToPlayer(Player player) {
        if (player == null) return;
        int bonus = getHealthBonus();
        if (bonus > 0) {
            player.setMaxHealth(Player.MAX_HEALTH + bonus);
        }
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
            } finally {
                Files.deleteIfExists(pendingSave);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to save progression", ex);
        }
    }

    /**
     * Re-reads the persisted state from disk, replacing the current
     * money/ranks/persistent-sector set. Temporary unlocks are cleared, matching a
     * fresh load (e.g. a new application launch). No-op in memory mode.
     */
    public void reload() {
        if (saveFile == null || !Files.exists(saveFile)) return;
        // Start from a clean slate each load.
        money = 0;
        ranks.clear();
        unlockedSectors.clear();
        unlockedSectors.add(DEFAULT_SECTOR);
        tempUnlockedSectors.clear();
        List<String> lines;
        try {
            lines = Files.readAllLines(saveFile, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to load progression", ex);
        }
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
                    if (CATALOG.containsKey(id)) {
                        ranks.put(id, Math.max(0, Integer.parseInt(val)));
                    }
                } else if (key.equals("sector")) {
                    unlockedSectors.add(val);
                }
            } catch (NumberFormatException ignored) {
                // Skip malformed lines rather than crash a load.
            }
        }
    }
}
