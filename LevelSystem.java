/**
 * Tracks a run's experience and level (SPEC §10 "Experience and Run Upgrades").
 * Destroyed enemies drop XP which is fed to {@link #addXp(int)} as the player
 * collects it; when the XP bar fills, the player gains a level and a level-up is
 * queued for the {@link GamePanel} to present (the simulation freezes until the
 * player picks an upgrade, so a big single award can queue several level-ups at once
 * and they are consumed one menu at a time).
 *
 * <p>Deliberately free of any Swing/AWT dependency so the XP curve and the
 * "does this award level me up" rules can be exercised headlessly (SPEC §14
 * "Experience progression").
 *
 * <p>The curve is static and deterministic: the XP needed to advance <em>from</em>
 * level {@code L} is {@link #xpForLevel(int)} = {@code BASE + STEP * (L - 1)}, so each
 * successive level costs a fixed increment more than the last.
 */
public class LevelSystem {

    /** XP required to go from level 1 to level 2. */
    public static final int BASE_XP = 8;
    /** Additional XP required per level already reached (linear escalation). */
    public static final int XP_STEP = 6;

    private int level = 1;
    private int xpIntoLevel = 0;
    /** Level-ups earned but not yet presented/consumed (one menu each). */
    private int pendingLevelUps = 0;

    /**
     * XP needed to advance <em>out of</em> {@code level} (i.e. to reach {@code level+1}).
     * Monotonically increasing with level.
     */
    public static int xpForLevel(int level) {
        int l = Math.max(1, level);
        return BASE_XP + XP_STEP * (l - 1);
    }

    /**
     * Adds {@code amount} XP (non-positive ignored), levelling up as many times as the
     * award allows and queueing one pending level-up per level gained.
     *
     * @return the number of levels gained by this call
     */
    public int addXp(int amount) {
        if (amount <= 0) return 0;
        xpIntoLevel += amount;
        int gained = 0;
        while (xpIntoLevel >= xpForLevel(level)) {
            xpIntoLevel -= xpForLevel(level);
            level++;
            gained++;
            pendingLevelUps++;
        }
        return gained;
    }

    /** True when at least one level-up is waiting to be shown. */
    public boolean hasPendingLevelUp() {
        return pendingLevelUps > 0;
    }

    /**
     * Consumes one pending level-up (called when the player commits a choice).
     * @return {@code true} if one was available and consumed
     */
    public boolean consumePendingLevelUp() {
        if (pendingLevelUps <= 0) return false;
        pendingLevelUps--;
        return true;
    }

    // --- Read-only views for the HUD ---

    public int getLevel() { return level; }
    public int getCurrentXp() { return xpIntoLevel; }
    /** XP needed to leave the current level (for the bar). */
    public int getXpToNext() { return xpForLevel(level); }
    /** Pending (unshown) level-ups, exposed for tests/HUD. */
    public int getPendingLevelUps() { return pendingLevelUps; }

    /** Progress toward the next level in {@code [0,1)} for the XP bar. */
    public double getProgress() {
        int need = xpForLevel(level);
        return need <= 0 ? 0.0 : Math.min(1.0, (double) xpIntoLevel / need);
    }

    /** Resets to a fresh run (level 1, no XP, nothing pending). */
    public void reset() {
        level = 1;
        xpIntoLevel = 0;
        pendingLevelUps = 0;
    }
}
