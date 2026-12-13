import java.awt.*;
import java.awt.geom.Path2D;
import java.util.Random;

/**
 * An asteroid: a destructible, physics-based world hazard (SPEC §9). Extends
 * {@link Entity} for shared spatial/combat state and world-wrapping movement.
 *
 * <p>Behaviours per the SPEC:
 * <ul>
 *   <li><b>Movement</b> — drifts on a constant random velocity (physics-based,
 *       no thrust) and wraps at world edges; bounces off anything it hits.</li>
 *   <li><b>Animation</b> — spins in place (SPEC §13 "Asteroid animation: Spinning").
 *       The spin is a purely cosmetic {@code spin} angle independent of travel.</li>
 *   <li><b>Shape</b> — an irregular polygon generated once at spawn from a random
 *       radial jitter, so no two asteroids look alike.</li>
 *   <li><b>Damage</b> — collision damage scales with impact speed, mirroring the
 *       {@link Scout}'s velocity-scaled ram (see {@link #damageForRelativeSpeed}).</li>
 *   <li><b>Drops</b> — when destroyed, rolls one of coin / health / power-up, or
 *       nothing (see {@link #rollDrop}). Denominations scale with difficulty.</li>
 * </ul>
 */
public class Asteroid extends Entity {

    /** Shared RNG for per-asteroid shape/drift; tests inject their own via overload. */
    private static final Random GLOBAL_RNG = new Random();

    // --- Base stats (at scale = 1.0) ---
    private static final int BASE_HEALTH = 20;       // 2 Pulse Cannon shots
    private static final double MIN_RADIUS = 14;     // px, smallest asteroid
    private static final double MAX_RADIUS = 34;     // px, largest asteroid
    private static final double BASE_DRIFT_MIN = 24; // px/s slowest random drift
    private static final double BASE_DRIFT_MAX = 78; // px/s fastest random drift
    private static final double MAX_SPIN_RATE = 1.3; // rad/s cosmetic spin magnitude

    // Velocity-scaled impact damage bounds (per SPEC: damage depends on impact speed).
    private static final int MIN_IMPACT_DAMAGE = 2;
    private static final int MAX_IMPACT_DAMAGE = 18;
    // Relative closing speed (px/s) at which impact damage maxes out.
    private static final double IMPACT_REF_SPEED = 520.0;

    // --- Difficulty-scaled loot ladders (SPEC §9/§12) ---
    // Higher difficulty (scale) unlocks the larger denominations in each ladder.
    private static final int[] COIN_TIERS = {1, 5, 25, 100};
    private static final int[] HEALTH_TIERS = {5, 10, 20, 50};

    // Drop chances (must sum <= 1; the remainder is "nothing").
    private static final double DROP_NOTHING = 0.30;
    private static final double DROP_COIN = 0.40;      // cumulative after nothing
    private static final double DROP_HEALTH = 0.62;    // cumulative after coin
    // remainder (up to 1.0) => power-up

    // --- Irregular shape ---
    private final int vertexCount;
    private final double[] vertexRadii;   // per-vertex radial scale factor (~0.65..1.15 of radius)
    private final double[] vertexAngles;  // per-vertex angle (radians), with angular jitter
    private double spin;                  // current cosmetic rotation (radians)
    private final double spinRate;        // rad/s

    /** Difficulty multiplier kept for the loot-drop denomination tier (§9). */
    private final double scale;

    /**
     * @param x,y   spawn position (world coords)
     * @param scale difficulty multiplier (1.0 = base); raises health & size slightly
     */
    public Asteroid(double x, double y, double scale) {
        this(x, y, scale, GLOBAL_RNG);
    }

    /** Overload letting tests inject a deterministic {@link Random}. */
    public Asteroid(double x, double y, double scale, Random rng) {
        super(x, y, randomRadius(rng, scale), baseHealth(scale, rng));
        this.scale = scale;

        // Cosmetic spin: random direction and magnitude.
        this.spinRate = (rng.nextDouble() * 2.0 - 1.0) * MAX_SPIN_RATE;

        // Random drift velocity on a random heading, magnitude scaled by difficulty.
        double speed = (BASE_DRIFT_MIN + rng.nextDouble() * (BASE_DRIFT_MAX - BASE_DRIFT_MIN))
                * (0.85 + 0.30 * Math.min(scale, 2.0));
        double heading = rng.nextDouble() * 2.0 * Math.PI;
        this.vx = Math.cos(heading) * speed;
        this.vy = Math.sin(heading) * speed;

        // Irregular outline: N vertices with radial + angular jitter around a circle.
        this.vertexCount = 8 + rng.nextInt(5); // 8..12 vertices
        this.vertexRadii = new double[vertexCount];
        this.vertexAngles = new double[vertexCount];
        double baseStep = 2.0 * Math.PI / vertexCount;
        double angle = rng.nextDouble() * 2.0 * Math.PI;
        for (int i = 0; i < vertexCount; i++) {
            // Radial jitter keeps a rocky, lumpy silhouette but never collapses to a point.
            this.vertexRadii[i] = 0.66 + rng.nextDouble() * 0.49; // 0.66..1.15
            // Angular jitter up to ±40% of the even spacing for irregularity.
            this.vertexAngles[i] = angle + (rng.nextDouble() * 2.0 - 1.0) * baseStep * 0.4;
            angle += baseStep;
        }

        // Mass grows with area (r^2) so big asteroids shove small ones on impact.
        setMass(radius * radius / 300.0);
    }

    /** Random collision radius within the difficulty-broadened size band. */
    private static double randomRadius(Random rng, double scale) {
        double lo = MIN_RADIUS;
        double hi = MAX_RADIUS * (0.9 + 0.25 * Math.min(scale, 2.0));
        return lo + rng.nextDouble() * (hi - lo);
    }

    /** Health from base, nudged by the asteroid's size and the difficulty scale. */
    private static int baseHealth(double scale, Random rng) {
        int h = (int) Math.round(BASE_HEALTH * scale * (0.8 + rng.nextDouble() * 0.6));
        return Math.max(1, h);
    }

    @Override
    public void update(double dt) {
        spin += spinRate * dt;   // cosmetic rotation only; travel is the velocity vector
        applyMovement(dt);       // straight-line physics drift with world wrapping
    }

    /**
     * Impact damage for a collision happening at the given relative closing speed
     * (px/s) between this asteroid and the struck entity. A grazing slow contact
     * deals {@link #MIN_IMPACT_DAMAGE}; a solid hit at {@link #IMPACT_REF_SPEED} or
     * faster deals {@link #MAX_IMPACT_DAMAGE}. Mirrors the Scout's speed-scaled ram.
     */
    public int damageForRelativeSpeed(double relativeSpeed) {
        double frac = Math.abs(relativeSpeed) / IMPACT_REF_SPEED;
        int dmg = (int) Math.round(MIN_IMPACT_DAMAGE + frac * (MAX_IMPACT_DAMAGE - MIN_IMPACT_DAMAGE));
        return Math.max(MIN_IMPACT_DAMAGE, Math.min(MAX_IMPACT_DAMAGE, dmg));
    }

    /**
     * Rolls this asteroid's loot on destruction (SPEC §9 "Resource drops").
     *
     * @param scale current run difficulty — selects the coin/health denomination tier
     * @param rng   RNG to sample from (injected so callers/tests can seed deterministically)
     * @return a fresh {@link Pickup} positioned at this asteroid, or {@code null} for "nothing"
     */
    public Pickup rollDrop(double scale, Random rng) {
        return rollDrop(scale, 1, rng);
    }

    /** Rolls a drop with the sector's bonus applied to coin values. */
    Pickup rollDrop(double scale, int coinMultiplier, Random rng) {
        double r = rng.nextDouble();
        if (r < DROP_NOTHING) return null;

        // Highest unlocked tier index grows with difficulty: tier = clamp(scale).
        int maxTier = maxTierForScale(scale);

        if (r < DROP_COIN) {
            int tier = pickTier(rng, maxTier);
            return Pickup.coin(x, y, COIN_TIERS[tier] * coinMultiplier);
        } else if (r < DROP_HEALTH) {
            int tier = pickTier(rng, maxTier);
            return Pickup.health(x, y, HEALTH_TIERS[tier]);
        } else {
            return Pickup.powerup(x, y, pickPowerUp(rng));
        }
    }

    /** Convenience roll using the shared RNG. */
    public Pickup rollDrop(double scale) {
        return rollDrop(scale, GLOBAL_RNG);
    }

    Pickup rollDrop(double scale, int coinMultiplier) {
        return rollDrop(scale, coinMultiplier, GLOBAL_RNG);
    }

    /**
     * Maps difficulty to the top loot tier (0-based index into the ladders). The
     * four SPEC phases map onto tiers 0..3, so an asteroid only drops a 100-coin
     * or 50-HP bundle deep into a run.
     */
    private static int maxTierForScale(double scale) {
        if (scale >= 2.5) return 3;   // late endless / hardest
        if (scale >= 2.0) return 2;   // Phase III
        if (scale >= 1.0) return 1;   // Phase II / late Phase I
        return 0;                      // early Phase I
    }

    /** Picks a tier uniformly within [0, maxTier], biased slightly toward lower tiers. */
    private static int pickTier(Random rng, int maxTier) {
        int t = rng.nextInt(maxTier + 1);
        // One re-roll biased downward keeps big drops rarer than small ones.
        if (t == maxTier && maxTier > 0 && rng.nextDouble() < 0.5) {
            t = rng.nextInt(maxTier); // strictly below the top tier
        }
        return t;
    }

    /** Uniformly selects a power-up from the extensible {@link PowerUpType} framework. */
    private static PowerUpType pickPowerUp(Random rng) {
        PowerUpType[] all = PowerUpType.values();
        return all[rng.nextInt(all.length)];
    }

    // --- Getters used by the GamePanel ---
    /** Approximate visual radius for culling/bounds (a touch larger than hitbox). */
    public double getVisualRadius() {
        return radius * 1.2;
    }

    /** The difficulty scale this asteroid spawned with (drives its loot tier). */
    public double getScale() {
        return scale;
    }

    /**
     * Package-private test seam: returns a copy of the per-vertex radial scale
     * factors that define this asteroid's silhouette. Values vary around ~1.0
     * (irregular); a perfectly circular rock would return identical entries.
     */
    double[] vertexProfileForTests() {
        return vertexRadii.clone();
    }

    @Override
    public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
        // Draw across wrap seams so it stays visible near world edges.
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                int sx = (int) (x - cameraX + ox * World.WORLD_WIDTH);
                int sy = (int) (y - cameraY + oy * World.WORLD_HEIGHT);
                double b = getVisualRadius();
                if (sx >= -b && sx < viewWidth + b && sy >= -b && sy < viewHeight + b) {
                    drawShape(g2, sx, sy);
                }
            }
        }
    }

    private void drawShape(Graphics2D g2, int screenX, int screenY) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(screenX, screenY);
        g.rotate(spin);

        // Build the irregular outline from the stored per-vertex jitter.
        Path2D hull = new Path2D.Double();
        for (int i = 0; i < vertexCount; i++) {
            double rr = radius * vertexRadii[i];
            double px = Math.cos(vertexAngles[i]) * rr;
            double py = Math.sin(vertexAngles[i]) * rr;
            if (i == 0) hull.moveTo(px, py);
            else hull.lineTo(px, py);
        }
        hull.closePath();

        // Neon-grey rock: faint fill + brighter outline.
        g.setColor(new Color(150, 150, 165, 28));
        g.fill(hull);
        g.setColor(new Color(185, 185, 200));
        g.setStroke(new BasicStroke(2f));
        g.draw(hull);

        g.dispose();
    }
}
