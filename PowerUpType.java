import java.awt.*;

/**
 * Catalogue of temporary beneficial effects an {@link Asteroid} can drop
 * (SPEC §9 "Power-ups: Temporary beneficial effects").
 *
 * <p>This enum is the whole power-up framework: every effect is described by an
 * immutable entry carrying its display name, base duration and HUD/render colour,
 * and it is activated purely through timed state on the {@link Player}. Adding a
 * new power-up is a one-line change here — the drop table in {@link Asteroid},
 * the {@link Pickup} renderer and the active-effect HUD all iterate
 * {@link #values()} and pick up the new entry automatically.
 *
 * <p>Effects that alter firing cadence expose a {@code fireRateMultiplier}
 * (lower = faster); the {@link GamePanel} feeds the player's current multiplier
 * into the equipped weapons each tick. Effects that grant immunity are handled by
 * {@link Player#isInvulnerable()}, which ORs a timed power-up window with the
 * ship's own post-hit grace period.
 */
public enum PowerUpType {

    /** Fire noticeably faster while active (500 ms → 200 ms Pulse Cannon cadence). */
    RAPID_FIRE("Rapid Fire", 8.0, new Color(255, 150, 40), 0.4),

    /** Immune to all contact/projectile damage while active. */
    INVULNERABILITY("Invulnerability", 5.0, new Color(120, 200, 255), 1.0);

    /** Human-readable name for the HUD. */
    public final String displayName;

    /** Base duration in seconds that {@link Player#applyPowerUp} runs for. */
    public final double duration;

    /** Neon colour used to render the pickup and the HUD chip. */
    public final Color color;

    /**
     * Multiplier applied to weapon cooldowns while active ({@code < 1} speeds up
     * firing, {@code 1} leaves cadence untouched). Kept on the enum so a new
     * damage-cadence power-up only needs a value here.
     */
    public final double fireRateMultiplier;

    PowerUpType(String displayName, double duration, Color color, double fireRateMultiplier) {
        this.displayName = displayName;
        this.duration = duration;
        this.color = color;
        this.fireRateMultiplier = fireRateMultiplier;
    }
}
