import java.awt.Color;
import java.util.Locale;

/**
 * The framework for every stackable <em>run</em> statistic a level-up can grant
 * (SPEC §10 "Stat upgrades", §5 player statistics). {@link UpgradeGenerator}
 * enumerates {@link #values()} for random stat offers, and {@link Player} applies
 * the resulting bonuses.
 *
 * <p>Design split required by the brief: <b>weapon</b> upgrades are static and
 * consistent (they live in {@link WeaponType}'s fixed rank table), whereas
 * <b>stat</b> upgrades are randomized <em>and escalate</em> as the run goes on. The
 * escalation is captured by {@link #bandAt(double)} — a {@code [min,max]} roll range
 * that rises with elapsed run time. The generator draws a value from that
 * band; the band's growth is deterministic so it can be tested headlessly.
 *
 * <p>Each stat declares its {@link Unit} for roll precision and display formatting,
 * and a {@code color} for the level-up card.
 */
public enum StatType {

    /** Flat hit-point maximum increase (applied via {@link Player#addMaxHealthBonus}). */
    MAX_HEALTH("Max Health", Unit.FLAT, new Color(0, 255, 120),
            10.0, 18.0, 4.0, "Add maximum hull HP"),

    /** Flat top-speed increase (applied via {@link Player#addMoveSpeedBonus}). */
    MOVE_SPEED("Move Speed", Unit.FLAT, new Color(0, 200, 255),
            12.0, 20.0, 4.0, "Raise the ship's maximum velocity"),

    /** Percent faster firing, applied globally to every weapon (multiplier < 1). */
    FIRE_RATE("Fire Rate", Unit.PERCENT, new Color(255, 170, 60),
            5.0, 10.0, 1.25, "Every weapon fires faster"),

    /** Percent global weapon damage (applied to all projectiles). */
    GLOBAL_DAMAGE("Weapon Damage", Unit.PERCENT, new Color(255, 90, 200),
            6.0, 12.0, 1.5, "All weapons deal more damage"),

    /** Flat pickup magnet-radius increase. */
    MAGNET("Magnet Range", Unit.FLAT, new Color(150, 120, 255),
            20.0, 35.0, 6.0, "Draw loot from farther away"),

    TURN_RATE("Turn Rate", Unit.ANGULAR_SPEED, new Color(100, 175, 255),
            0.15, 0.25, 0.04, "Rotate the ship faster"),

    POST_HIT_IMMUNITY("Post-hit Immunity", Unit.SECONDS, new Color(120, 200, 255),
            0.07, 0.13, 0.02, "Stay immune longer after taking damage");

    /** Precision and suffix for a rolled stat bonus. */
    public enum Unit {
        FLAT("", 0), PERCENT("%", 0), ANGULAR_SPEED(" rad/s", 2), SECONDS(" s", 2);

        private final int rollScale;
        private final String format;
        private final String suffix;

        Unit(String suffix, int decimalPlaces) {
            this.suffix = suffix;
            rollScale = (int) Math.pow(10, decimalPlaces);
            format = "+%." + decimalPlaces + "f%s";
        }
    }

    public final String displayName;
    public final Unit unit;
    public final Color color;
    /** Short description shown on the level-up card. */
    public final String blurb;

    // Escalating band: baseMin/baseMax at run time 0, each grows by slope per minute.
    private final double baseMin;
    private final double baseMax;
    private final double slopePerMinute;

    StatType(String displayName, Unit unit, Color color,
             double baseMin, double baseMax, double slopePerMinute, String blurb) {
        this.displayName = displayName;
        this.unit = unit;
        this.color = color;
        this.baseMin = baseMin;
        this.baseMax = baseMax;
        this.slopePerMinute = slopePerMinute;
        this.blurb = blurb;
    }

    /**
     * The {@code [min,max]} roll band for this stat at a given elapsed run time.
     * The band rises with time (both bounds grow by {@code slopePerMinute} per
     * minute) so a stat taken late in a 3-minute run is worth noticeably more than
     * the same stat taken early. Values are never negative.
     *
     * @param runTimeSeconds elapsed survival time in seconds
     */
    public double[] bandAt(double runTimeSeconds) {
        double minutes = Math.max(0.0, runTimeSeconds / 60.0);
        double lo = Math.max(0.0, baseMin + slopePerMinute * minutes);
        double hi = Math.max(lo, baseMax + slopePerMinute * minutes);
        return new double[]{lo, hi};
    }

    /**
     * Convenience: a deterministic mid-band value at {@code runTimeSeconds}, used by
     * tests and by callers that want a representative number without RNG.
     */
    public double representativeValue(double runTimeSeconds) {
        double[] b = bandAt(runTimeSeconds);
        return (b[0] + b[1]) / 2.0;
    }

    /** Rounds a rolled bonus to the card's precision, with a minimum of one increment. */
    double roundRoll(double value) {
        return Math.max(1, Math.round(value * unit.rollScale)) / (double) unit.rollScale;
    }

    /** Formats {@code value} for display under this stat's unit. */
    public String format(double value) {
        return String.format(Locale.ROOT, unit.format, value, unit.suffix);
    }
}
