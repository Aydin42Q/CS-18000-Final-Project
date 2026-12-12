import java.awt.Color;

/**
 * The static catalogue of weapons and their fixed, balanced rank progressions
 * (SPEC §7). This is the counterpart to {@link StatType}: where stat offers are
 * randomized and escalate with time, <b>weapon</b> upgrades are deliberately
 * static and consistent so a given rank of a given weapon always grants the same,
 * tuned power (the brief's "balanced for scaling enemies").
 *
 * <p>Each weapon defines eight ranks (SPEC §7 "Maximum weapon rank: 8"). Ranks 1,
 * 2, 4, 6, 7 are <em>numerical</em> improvements (damage / fire-rate / projectiles /
 * range). Ranks <b>3, 5 and 8</b> are the qualitative milestones the brief calls for
 * (more projectiles, a piercing behaviour, an extra barrel): they are described by
 * {@link #milestone(int)} and the concrete {@link Weapon} changes its firing model
 * when it reaches them.
 *
 * <p>Only the Pulse Cannon is implemented today, but the structure is weapon-agnostic:
 * {@link #implemented()} reports whether a {@link Weapon} subclass exists, and
 * {@link #create()} constructs it. Adding a weapon means adding an enum constant and a
 * matching {@link Weapon} subclass; {@link UpgradeGenerator} and the level-up flow pick
 * it up automatically.
 */
public enum WeaponType {

    PULSE_CANNON("Pulse Cannon", new Color(0, 255, 200), true,
            // damage per rank (index 0 = rank 1)
            new int[]{10, 13, 16, 20, 24, 29, 35, 44},
            // projectiles per shot per rank (the rank-3 and rank-8 milestones jump this)
            new int[]{1, 1, 3, 3, 3, 4, 4, 6},
            // cooldown multiplier per rank (lower = faster); ranks 5/8 add barrels
            new double[]{1.0, 0.95, 0.95, 0.9, 0.75, 0.75, 0.7, 0.6},
            // spread (degrees) between projectiles; only used when count > 1
            new double[]{0, 0, 12, 12, 12, 16, 16, 20},
            // targeting-range bonus (px) over the base per rank
            new int[]{0, 40, 80, 120, 160, 200, 240, 300});

    /** Absolute cap on weapon rank (SPEC §7 "Maximum weapon rank: 8"). */
    public static final int MAX_RANK = 8;

    public final String displayName;
    public final Color color;

    /** Whether a concrete {@link Weapon} subclass exists that this type can build. */
    private final boolean implemented;

    private final int[] damage;
    private final int[] projectiles;
    private final double[] cooldownMult;
    private final double[] spreadDegrees;
    private final int[] rangeBonus;

    WeaponType(String displayName, Color color, boolean implemented,
               int[] damage, int[] projectiles, double[] cooldownMult,
               double[] spreadDegrees, int[] rangeBonus) {
        this.displayName = displayName;
        this.color = color;
        this.implemented = implemented;
        this.damage = damage;
        this.projectiles = projectiles;
        this.cooldownMult = cooldownMult;
        this.spreadDegrees = spreadDegrees;
        this.rangeBonus = rangeBonus;
    }

    /** True when {@link #create()} can return a working {@link Weapon} for this type. */
    public boolean implemented() { return implemented; }

    /**
     * Builds a fresh {@link Weapon} instance of this type. Only implemented types may
     * be created; the loadout only ever calls this for {@link #implemented()} types.
     */
    public Weapon create() {
        switch (this) {
            case PULSE_CANNON:
                return new PulseCannon(this);
            default:
                throw new IllegalStateException("No Weapon subclass for " + name());
        }
    }

    // --- Rank-indexed stat accessors (rank is 1-based; clamped to [1, MAX_RANK]) ---

    private static int idx(int rank) {
        return Math.max(1, Math.min(MAX_RANK, rank)) - 1;
    }

    public int damageAt(int rank) { return damage[idx(rank)]; }
    public int projectilesAt(int rank) { return projectiles[idx(rank)]; }
    public double cooldownMultAt(int rank) { return cooldownMult[idx(rank)]; }
    public double spreadDegreesAt(int rank) { return spreadDegrees[idx(rank)]; }
    public int rangeBonusAt(int rank) { return rangeBonus[idx(rank)]; }

    /** True when {@code rank} is a qualitative milestone (3, 5, 8) rather than a pure number bump. */
    public boolean isMilestone(int rank) {
        return rank == 3 || rank == 5 || rank == 8;
    }

    /**
     * Human-readable description of what reaching {@code rank} grants. For milestone
     * ranks it names the qualitative change so the level-up card can advertise it.
     */
    public String upgradeBlurb(int rank) {
        if (rank > MAX_RANK) return "Fully upgraded";
        if (rank <= 0) return displayName + " Lv." + rank;
        if (!isMilestone(rank)) return "+Damage / fire-rate / range";
        // Milestone text is the only weapon-specific description.
        if (this == PULSE_CANNON) {
            return switch (rank) {
                case 3 -> "Triple shot (3-way spread)";
                case 5 -> "Piercing bolts + faster cadence";
                case 8 -> "Six-shot spread burst";
                default -> milestone(rank);
            };
        }
        return milestone(rank);
    }

    /** Short label for the qualitative mechanic unlocked at {@code rank}, or {@code null}. */
    public String milestone(int rank) {
        if (rank == 3) return "MULTI-SHOT";
        if (rank == 5) return "PIERCING";
        if (rank == 8) return "SPREAD BURST";
        return null;
    }
}
