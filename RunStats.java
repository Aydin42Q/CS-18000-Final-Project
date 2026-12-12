import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Accumulates the per-run statistics shown on the death / run-completed screen
 * (SPEC §3 "run statistics screen"). It is deliberately free of any Swing/AWT
 * dependency so the tallying rules can be exercised headlessly from the JUnit
 * suite (SPEC §14: "Victory, defeat and restarting").
 *
 * <p>Tracked figures:
 * <ul>
 *   <li>damage dealt, bucketed by originating weapon name (SPEC §7 weapons);</li>
 *   <li>coins collected during the run (SPEC §9 money drops);</li>
 *   <li>enemies killed and asteroids destroyed (SPEC §8 / §9);</li>
 *   <li>the player's experience level (SPEC §10) — a placeholder until the XP /
 *       level-up system lands, so it is simply carried as a field;</li>
 *   <li>total survival time in seconds (SPEC §11 victory threshold).</li>
 * </ul>
 *
 * <p>A fresh instance represents a fresh run; {@link #reset()} returns a reused
 * instance to that same empty baseline for restart-without-relaunch (SPEC §3).
 */
public class RunStats {

    /** Display bucket for damage whose weapon could not be attributed. */
    public static final String UNKNOWN_WEAPON = "Unknown";

    /** Seconds survived that count as a victory (SPEC §11 "Survive 180 seconds"). */
    public static final double VICTORY_TIME = 180.0;

    private final Map<String, Integer> damageByWeapon = new LinkedHashMap<>();
    private int coinsCollected;
    private int enemiesKilled;
    private int asteroidsDestroyed;
    private int levelReached = 1;   // placeholder: player starts at level 1
    private double survivalTime;

    /**
     * Adds {@code amount} damage to the tally for {@code weaponName}. Null/blank
     * names fall back to {@link #UNKNOWN_WEAPON}; non-positive amounts are ignored.
     */
    public void recordDamage(String weaponName, int amount) {
        if (amount <= 0) return;
        String key = (weaponName == null || weaponName.isBlank()) ? UNKNOWN_WEAPON : weaponName;
        damageByWeapon.merge(key, amount, Integer::sum);
    }

    /** Adds {@code amount} coins to the run total (non-positive amounts ignored). */
    public void recordCoins(int amount) {
        if (amount <= 0) return;
        coinsCollected += amount;
    }

    /** Counts one destroyed enemy. */
    public void recordEnemyKill() {
        enemiesKilled++;
    }

    /** Counts one destroyed asteroid. */
    public void recordAsteroidDestroyed() {
        asteroidsDestroyed++;
    }

    /** Sets the player's current experience level (placeholder for the XP system). */
    public void setLevel(int level) {
        this.levelReached = Math.max(1, level);
    }

    /** Sets the run's elapsed survival time (seconds) for the summary screen. */
    public void setSurvivalTime(double seconds) {
        this.survivalTime = Math.max(0.0, seconds);
    }

    // --- Read-only views for the summary screen ---

    /** Immutable view of damage per weapon, in first-seen order. */
    public Map<String, Integer> getDamageByWeapon() {
        return Collections.unmodifiableMap(damageByWeapon);
    }

    public int getCoinsCollected() { return coinsCollected; }
    public int getEnemiesKilled() { return enemiesKilled; }
    public int getAsteroidsDestroyed() { return asteroidsDestroyed; }
    public int getLevelReached() { return levelReached; }
    public double getSurvivalTime() { return survivalTime; }

    /** Sum of damage across every weapon bucket. */
    public int getTotalDamageDealt() {
        int total = 0;
        for (int v : damageByWeapon.values()) total += v;
        return total;
    }

    /** True once the run has lasted long enough to count as a completed run. */
    public boolean isCompleted() {
        return survivalTime >= VICTORY_TIME;
    }

    /** Restores an empty baseline for a brand-new run (restart without relaunch). */
    public void reset() {
        damageByWeapon.clear();
        coinsCollected = 0;
        enemiesKilled = 0;
        asteroidsDestroyed = 0;
        levelReached = 1;
        survivalTime = 0.0;
    }
}
