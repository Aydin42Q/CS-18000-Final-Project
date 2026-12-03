import java.awt.*;
import java.awt.geom.*;

/**
 * The Scout: the first enemy in the SPEC's roster. A simple, aggressive unit
 * that continuously pursues the player and tries to ram them for contact
 * damage. It has no ranged attack.
 *
 * <p>Visualised as a neon teardrop whose short end is flattened into a flat
 * thruster plate at the rear; the rounded blunt end is the ramming front and
 * points along the heading. Engine flame trails from the flat thruster.
 *
 * <p>Scaling: all stats derive from the {@link Enemy} base values multiplied by
 * the run difficulty {@code scale}. At base scale it carries just enough health
 * to die to three Pulse Cannon shots (3 * 10 = 30 HP).
 */
public class Scout extends Enemy {

    // --- Base stats (at scale = 1.0) ---
    private static final int BASE_HEALTH = 30;     // dies to 3 Pulse Cannon shots (10 dmg each)
    private static final double BASE_RADIUS = 11;  // collision radius (px)
    // A touch faster than the player's clamp (Player.MAX_SPEED = 320) so a
    // head-on chase closes, but the player can still break away with good piloting.
    private static final double BASE_MAX_SPEED = 350.0; // pursuit top speed (px/s)
    private static final int CONTACT_DAMAGE = 10;  // nominal ram damage (base; overridden)

    // Velocity-scaled ram damage bounds (per SPEC: damage depends on impact speed).
    private static final int MIN_RAM_DAMAGE = 1;
    private static final int MAX_RAM_DAMAGE = 15;

    // --- AI tuning (seek / steering model) ---
    //
    // Movement uses "seek" steering rather than thrusting along a turn-rate-limited
    // heading. We compute the velocity that would take us straight into the target
    // (desired), then accelerate by the error between it and our current velocity,
    // clamped to MAX_FORCE. Because that error has a component that cancels any
    // sideways/tangential motion, a scout cannot settle into a stable orbit around
    // the player (the failure mode of heading-limited pursuers) — it always curves
    // inward. MAX_FORCE sets agility; higher = tighter, snappier converging turns.
    private static final double MAX_FORCE = 1100.0; // max steering accel (px/s^2)
    private static final double LEAD_TIME = 0.45;   // seconds of target extrapolation to intercept
    private static final double FACING_RATE = 9.0;  // radians/s the sprite turns toward travel (cosmetic)

    // Subtle serpentine weave: a small lateral acceleration that decays with range.
    // Kept gentle so it never overwhelms the seek convergence (no orbiting).
    private static final double WOBBLE_FREQ = 1.6;  // Hz of the weave oscillation
    private static final double WOBBLE_AMP = 130.0; // lateral accel magnitude (px/s^2), well below MAX_FORCE
    private static final double WOBBLE_RANGE = 260.0; // px: weave only when this close to the player

    /** Internal clock driving the serpentine weave phase. */
    private double age = 0.0;

    /**
     * Per-scout random bias added to the estimated player velocity when
     * predicting the lead point. Sampled once at spawn so each Scout "sees" the
     * player's motion slightly differently and the swarm fans out along varied
     * approach paths rather than converging identically. Magnitude is bounded
     * well below the player's max speed so no scout ever mis-estimates wildly.
     */
    private final double biasVx;
    private final double biasVy;

    // --- Dynamic speed: per-scout personality + surge/cool rhythm + lunge ---
    //
    // A pure seek pins every scout at exactly maxSpeed, which reads as a
    // single rigid organism. Three layers break that up:
    //  1. A per-scout top-speed factor (sampled at spawn) so scouts cruise at
    //     individually different speeds.
    //  2. A throttle rhythm: each scout's desired speed pulses between
    //     COAST_FLOOR..1.0 on its own frequency/phase (surge...ease...surge),
    //     so the swarm shimmer is out of step.
    //  3. A wind-up lunge: inside LUNGE_RANGE a scout first BRAKES to a crawl
    //     (WINDUP: a visible crouch), then commits to full thrust with a big
    //     force bonus (LUNGE: the strike), then recovers for LUNGE_COOLDOWN.
    //     The brake-then-burst delta is the telegraph; the slow wind-up also
    //     means an interrupted attack lands soft, while a committed one lands
    //     near the top of the 1..15 velocity-scaled ram damage. Timers give
    //     hysteresis so the phases never flicker at their boundaries.
    private static final double COAST_FLOOR = 0.72;   // minimum fraction of top speed while coasting
    private static final double THROTTLE_FREQ_MIN = 0.5; // Hz, per-scout random in [min, max]
    private static final double THROTTLE_FREQ_MAX = 1.0;
    private static final double LUNGE_RANGE = 240.0;  // px: inside this distance a scout winds up
    private static final double WINDUP_TIME = 0.55;   // s of braking/creep before the burst
    private static final double WINDUP_THROTTLE = 0.28; // fraction of top speed held during the crouch
    private static final double LUNGE_TIME = 1.0;     // s the committed burst lasts
    private static final double LUNGE_COOLDOWN = 1.6; // s of coasting after a lunge before another
    private static final double LUNGE_FORCE_MULT = 2.4; // steering agility bonus during the burst

    /** Shared RNG for per-scout personality; only read at construction. */
    private static final java.util.Random PERSONALITY_RNG = new java.util.Random();
    private static final double MAX_SPEED_BIAS = 70.0; // px/s upper bound on each bias component
    private static final double SPEED_FACTOR_MIN = 0.90; // per-scout top-speed multiplier range
    private static final double SPEED_FACTOR_MAX = 1.10;

    /** Per-scout personality for the dynamic-speed layers above. */
    private final double speedFactor;    // personal top-speed multiplier
    private final double throttleFreq;   // personal surge/cool frequency (Hz)
    private final double throttlePhase;  // personal surge/cool phase offset (radians)

    /** Lunge state machine: COAST -> WINDUP (brake) -> LUNGE (burst) -> COAST. */
    private static final int PHASE_COAST = 0;
    private static final int PHASE_WINDUP = 1;
    private static final int PHASE_LUNGE = 2;
    private int phase = PHASE_COAST;
    private double phaseTimer = 0.0;    // time left in the current WINDUP/LUNGE phase
    private double cooldownTimer = 0.0; // time until a new wind-up may start

    // --- Appearance ---
    private static final Color HULL_COLOR = new Color(255, 70, 90); // neon red
    private static final Color FLAME_COLOR = new Color(255, 170, 60); // engine orange

    private final double bodyLen;
    private final double bodyWid;

    public Scout(double x, double y, double scale) {
        super(x, y, BASE_RADIUS, BASE_HEALTH, scale, BASE_MAX_SPEED, CONTACT_DAMAGE);
        // Body dimensions scale with the collision radius so the sprite fits the hitbox.
        this.bodyLen = radius * 2.4;
        this.bodyWid = radius * 1.5;
        // Sample this scout's stable "personality": how far off it estimates the
        // player's velocity, its preferred cruise speed, and its surge rhythm.
        // Fixed for its lifetime so it behaves consistently.
        this.biasVx = (PERSONALITY_RNG.nextDouble() * 2.0 - 1.0) * MAX_SPEED_BIAS;
        this.biasVy = (PERSONALITY_RNG.nextDouble() * 2.0 - 1.0) * MAX_SPEED_BIAS;
        this.speedFactor = SPEED_FACTOR_MIN
                + PERSONALITY_RNG.nextDouble() * (SPEED_FACTOR_MAX - SPEED_FACTOR_MIN);
        this.throttleFreq = THROTTLE_FREQ_MIN
                + PERSONALITY_RNG.nextDouble() * (THROTTLE_FREQ_MAX - THROTTLE_FREQ_MIN);
        this.throttlePhase = PERSONALITY_RNG.nextDouble() * 2.0 * Math.PI;
        // Stagger first lunges so a freshly spawned pack doesn't commit in unison.
        this.cooldownTimer = PERSONALITY_RNG.nextDouble() * LUNGE_COOLDOWN;
    }

    /** Convenience constructor for the base (scale = 1.0) encounter. */
    public Scout(double x, double y) {
        this(x, y, 1.0);
    }

    @Override
    public void update(double dt) {
        age += dt;

        double gap = World.wrappedDistance(x, y, targetX, targetY);

        // --- Wind-up lunge state machine: COAST -> WINDUP -> LUNGE -> COAST ---
        // Timers provide hysteresis: phases advance only on their own clocks, so
        // a scout crossing the range boundary mid-phase never flickers states.
        switch (phase) {
            case PHASE_WINDUP:
                phaseTimer -= dt;
                if (phaseTimer <= 0) {
                    phase = PHASE_LUNGE;     // brake done: release the strike
                    phaseTimer = LUNGE_TIME;
                }
                break;
            case PHASE_LUNGE:
                phaseTimer -= dt;
                if (phaseTimer <= 0) {
                    phase = PHASE_COAST;
                    cooldownTimer = LUNGE_COOLDOWN; // recover before winding up again
                }
                break;
            default: // PHASE_COAST
                if (cooldownTimer > 0) {
                    cooldownTimer -= dt;
                } else if (gap < LUNGE_RANGE) {
                    phase = PHASE_WINDUP;    // crouch: brake before bursting
                    phaseTimer = WINDUP_TIME;
                }
                break;
        }
        final boolean lunging = phase == PHASE_LUNGE;
        final boolean winding = phase == PHASE_WINDUP;

        // --- Per-scout desired speed: personal top speed x throttle rhythm ---
        double personalMax = maxSpeed * speedFactor;
        double throttle;
        if (lunging) {
            throttle = 1.0; // committed: full burn, no coasting, no weave
        } else if (winding) {
            throttle = WINDUP_THROTTLE; // braking crouch before the burst
        } else {
            // Surge-and-coast oscillation, [COAST_FLOOR..1.0], own freq & phase.
            double wave = Math.sin(age * throttleFreq * 2.0 * Math.PI + throttlePhase);
            throttle = 0.5 * (1.0 + wave) * (1.0 - COAST_FLOOR) + COAST_FLOOR;
        }

        // Lead pursuit: aim at where the player will be, not where they are, so
        // the faster Scout intercepts instead of trailing a fleeing target. The
        // per-scout velocity bias makes each one's estimate (and therefore its
        // approach path) slightly different from its squadmates'.
        double[] lead = predictedTarget(LEAD_TIME, biasVx, biasVy);

        // Unit vector toward the lead point (wrapped for world seams).
        double dx = World.wrappedDx(x, lead[0]);
        double dy = World.wrappedDy(y, lead[1]);
        double dist = Math.hypot(dx, dy);
        if (dist < 1e-6) {
            dx = 0; dy = 0;
        } else {
            dx /= dist; dy /= dist;
        }

        // SEEK: the velocity that closes straight to the target at the current
        // throttle setting...
        double desVx = dx * personalMax * throttle;
        double desVy = dy * personalMax * throttle;
        // ...the steering force is the difference from what we're doing now. This
        // error term removes tangential velocity, which is what prevents orbiting.
        double steerX = desVx - vx;
        double steerY = desVy - vy;

        // Clamp the steering force to finite agility: the burst gets a big bonus
        // (sharp launch off the crouch); the wind-up gets a small one (snappy
        // braking); coasting uses the normal cap.
        double forceCap = lunging ? MAX_FORCE * LUNGE_FORCE_MULT
                          : winding ? MAX_FORCE * 1.3
                          : MAX_FORCE;
        double steerMag = Math.hypot(steerX, steerY);
        if (steerMag > forceCap) {
            steerX = steerX / steerMag * forceCap;
            steerY = steerY / steerMag * forceCap;
        }

        // Subtle serpentine weave: a small acceleration perpendicular to the
        // approach vector, fading out at long range and suppressed while
        // winding-up/lunging so the crouch-and-strike reads as a deliberate
        // telegraph. Gentle enough (<< MAX_FORCE) that the seek term still
        // dominates and pulls the scout inward.
        if (!lunging && !winding) {
            double rangeFactor = Math.max(0.0, 1.0 - gap / WOBBLE_RANGE);
            double weave = Math.sin(age * WOBBLE_FREQ * 2.0 * Math.PI) * WOBBLE_AMP * rangeFactor;
            // Perpendicular to the (unit) approach vector.
            steerX += -dy * weave;
            steerY += dx * weave;
        }

        // Integrate velocity, then clamp to the scout's personal top speed.
        vx += steerX * dt;
        vy += steerY * dt;
        double speed = Math.hypot(vx, vy);
        if (speed > personalMax) {
            vx = vx / speed * personalMax;
            vy = vy / speed * personalMax;
        }

        // The sprite visually faces its direction of travel (cosmetic only — the
        // physics above no longer depends on heading).
        if (speed > 1e-3) {
            double want = Math.atan2(vx, -vy);
            double delta = want - angle;
            delta = (delta + Math.PI) % (2 * Math.PI);
            if (delta < 0) delta += 2 * Math.PI;
            delta -= Math.PI;
            double maxTurn = FACING_RATE * dt;
            if (delta > maxTurn) delta = maxTurn;
            else if (delta < -maxTurn) delta = -maxTurn;
            angle += delta;
        }

        applyMovement(dt);
    }

    /**
     * Ram damage scales with the Scout's current speed (its momentum at
     * impact): a grazing slow contact deals {@link #MIN_RAM_DAMAGE}, a full-speed
     * hit deals {@link #MAX_RAM_DAMAGE}.
     */
    @Override
    public int getContactDamage() {
        double speed = Math.hypot(vx, vy);
        double frac = maxSpeed > 1e-6 ? speed / maxSpeed : 0.0;
        int dmg = (int) Math.round(MIN_RAM_DAMAGE + frac * (MAX_RAM_DAMAGE - MIN_RAM_DAMAGE));
        return Math.max(MIN_RAM_DAMAGE, Math.min(MAX_RAM_DAMAGE, dmg));
    }

    @Override
    public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
        // Draw across wrap seams so it stays visible near world edges.
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                int sx = (int) (x - cameraX + ox * World.WORLD_WIDTH);
                int sy = (int) (y - cameraY + oy * World.WORLD_HEIGHT);
                if (sx >= -radius && sx < viewWidth + radius
                        && sy >= -radius && sy < viewHeight + radius) {
                    drawShape(g2, sx, sy);
                }
            }
        }
    }

    private void drawShape(Graphics2D g2, int screenX, int screenY) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(screenX, screenY);
        g.rotate(angle);

        double halfLen = bodyLen / 2.0;
        double halfWid = bodyWid / 2.0;
        double frontY = -halfLen;     // rounded ram end (toward heading)
        double rearY = halfLen;       // flat thruster end

        // Teardrop body: semicircular blunt nose tapering to a flat rear.
        Path2D hull = new Path2D.Double();
        hull.moveTo(-halfWid, rearY);                       // rear-left corner
        hull.lineTo(halfWid, rearY);                         // rear-right corner (flat thruster edge)
        hull.curveTo(halfWid, frontY + halfWid * 0.4,
                     halfWid * 0.6, frontY,
                     0, frontY);                             // right side up to the nose tip
        hull.curveTo(-halfWid * 0.6, frontY,
                     -halfWid, frontY + halfWid * 0.4,
                     -halfWid, rearY);                       // left side back down
        hull.closePath();

        // Engine flame off the flat thruster (short end).
        Path2D flame = new Path2D.Double();
        flame.moveTo(-halfWid * 0.5, rearY);
        flame.lineTo(halfWid * 0.5, rearY);
        flame.lineTo(0, rearY + halfWid * 0.9);
        flame.closePath();
        g.setColor(FLAME_COLOR);
        g.fill(flame);

        // Neon hull outline + faint fill.
        g.setColor(new Color(HULL_COLOR.getRed(), HULL_COLOR.getGreen(), HULL_COLOR.getBlue(), 40));
        g.fill(hull);
        g.setColor(HULL_COLOR);
        g.setStroke(new BasicStroke(2f));
        g.draw(hull);

        g.dispose();
    }
}
