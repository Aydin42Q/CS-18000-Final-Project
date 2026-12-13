import java.awt.*;
import java.awt.geom.*;

/**
 * The Scout: the first enemy in the SPEC's roster. A simple, aggressive unit
 * that pursues in bursts, then brakes and lunges for contact damage.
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
    private static final double BASE_MAX_SPEED = 350.0; // lunge top speed (px/s)
    private static final int CONTACT_DAMAGE = 10;  // nominal ram damage (base; overridden)

    // Velocity-scaled ram damage bounds (per SPEC: damage depends on impact speed).
    private static final int MIN_RAM_DAMAGE = 1;
    private static final int MAX_RAM_DAMAGE = 15;

    private static final int GRAZE_DAMAGE = 5;
    private static final double LEAD_TIME = 0.40;
    private static final double FACING_RATE = 9.0;
    private static final double PURSUIT_ACCELERATION = 1050.0;
    private static final double LUNGE_ACCELERATION = 1480.0;
    private static final double COAST_TIME = 0.32;
    private static final double LUNGE_RANGE = 190.0;
    private static final double WINDUP_TIME = 0.60;
    private static final double LUNGE_TIME = 0.70;
    private static final double RECOVERY_TIME = 0.53;
    private static final double LUNGE_COOLDOWN = 1.6;
    private static final java.util.Random PERSONALITY_RNG = new java.util.Random();
    private static final double MAX_SPEED_BIAS = 70.0;

    private enum Maneuver { PURSUIT, COAST, WINDUP, LUNGE, RECOVERY }

    private final double biasVx;
    private final double biasVy;
    private final double speedFactor;
    private final double pursuitTime;
    private final double windupTime;
    private Maneuver maneuver = Maneuver.PURSUIT;
    private double maneuverTimer;
    private double cooldownTimer;

    // --- Appearance ---
    private static final Color HULL_COLOR = new Color(255, 70, 90); // neon red
    private static final Color HULL_FILL = new Color(255, 70, 90, 40);
    private static final Color FLAME_COLOR = new Color(255, 170, 60); // engine orange
    private static final Color WINDUP_COLOR = new Color(255, 221, 130);

    private final double bodyLen;
    private final double bodyWid;

    public Scout(double x, double y, double scale) {
        this(x, y, EnemyDifficulty.uniform(scale));
    }

    Scout(double x, double y, EnemyDifficulty difficulty) {
        super(x, y, BASE_RADIUS, BASE_HEALTH, difficulty, BASE_MAX_SPEED, CONTACT_DAMAGE);
        // Body dimensions scale with the collision radius so the sprite fits the hitbox.
        this.bodyLen = radius * 2.4;
        this.bodyWid = radius * 1.5;
        // Different pursuit routes and timing keep packs from moving and lunging in lockstep.
        this.biasVx = (PERSONALITY_RNG.nextDouble() * 2.0 - 1.0) * MAX_SPEED_BIAS;
        this.biasVy = (PERSONALITY_RNG.nextDouble() * 2.0 - 1.0) * MAX_SPEED_BIAS;
        this.speedFactor = 0.90 + PERSONALITY_RNG.nextDouble() * 0.20;
        this.pursuitTime = 0.85 + PERSONALITY_RNG.nextDouble() * 0.45;
        this.windupTime = WINDUP_TIME + PERSONALITY_RNG.nextDouble() * 0.22;
        this.maneuverTimer = 0.45 + PERSONALITY_RNG.nextDouble() * 0.85;
        this.cooldownTimer = PERSONALITY_RNG.nextDouble() * 0.75;
    }

    /** Convenience constructor for the base (scale = 1.0) encounter. */
    public Scout(double x, double y) {
        this(x, y, 1.0);
    }

    @Override
    public void update(double dt) {
        maneuverTimer -= dt;
        cooldownTimer -= dt;
        switch (maneuver) {
            case PURSUIT -> {
                if (cooldownTimer <= 0 && World.wrappedDistance(x, y, targetX, targetY) < LUNGE_RANGE) {
                    begin(Maneuver.WINDUP, windupTime);
                } else if (maneuverTimer <= 0) {
                    begin(Maneuver.COAST, COAST_TIME);
                }
            }
            case COAST, RECOVERY -> {
                if (maneuverTimer <= 0) begin(Maneuver.PURSUIT, pursuitTime);
            }
            case WINDUP -> {
                if (maneuverTimer <= 0) begin(Maneuver.LUNGE, LUNGE_TIME);
            }
            case LUNGE -> {
                if (maneuverTimer <= 0) {
                    begin(Maneuver.RECOVERY, RECOVERY_TIME);
                    cooldownTimer = LUNGE_COOLDOWN;
                }
            }
        }

        switch (maneuver) {
            case PURSUIT -> steer(dt, 0.88, PURSUIT_ACCELERATION);
            case LUNGE -> steer(dt, 1.0, LUNGE_ACCELERATION);
            case COAST -> coast(dt, 0.6);
            case RECOVERY -> coast(dt, 2.0);
            case WINDUP -> {
                // Brake along the current velocity so aiming cannot add movement during the wind-up.
                double speed = Math.hypot(vx, vy);
                double retention = speed == 0 ? 0 : Math.max(0, 1.0 - 3.5 * maxSpeed * dt / speed);
                vx *= retention;
                vy *= retention;
            }
        }
        if (maneuver == Maneuver.WINDUP) {
            faceToward(targetX, targetY, FACING_RATE, dt);
        } else if (Math.hypot(vx, vy) > 1e-3) {
            faceToward(x + vx, y + vy, FACING_RATE, dt);
        }
        applyMovement(dt);
    }

    private void begin(Maneuver next, double duration) {
        maneuver = next;
        maneuverTimer = duration;
    }

    private void coast(double dt, double drag) {
        double retention = Math.exp(-drag * dt);
        vx *= retention;
        vy *= retention;
    }

    private void steer(double dt, double throttle, double acceleration) {
        double[] lead = predictedTarget(LEAD_TIME, biasVx, biasVy);
        double[] direction = directionTo(lead[0], lead[1]);
        double speed = maxSpeed * speedFactor * throttle;
        double changeX = direction[0] * speed - vx;
        double changeY = direction[1] * speed - vy;
        double change = Math.hypot(changeX, changeY);
        if (change == 0) return;

        // Velocity error redirects existing momentum while the engine is on.
        double response = Math.min(1.0 - Math.exp(-4.5 * dt), acceleration * dt / change);
        vx += changeX * response;
        vy += changeY * response;
    }

    /**
     * Ram damage scales with the Scout's current speed (its momentum at
     * impact). The warned lunge hits harder than incidental pursuit contact.
     */
    @Override
    public int getContactDamage() {
        double speed = Math.hypot(vx, vy);
        double fraction = Math.min(1.0, speed / Math.max(maxSpeed, 1e-6));
        int maximum = maneuver == Maneuver.LUNGE ? MAX_RAM_DAMAGE : GRAZE_DAMAGE;
        double damage = MIN_RAM_DAMAGE * (1.0 - fraction) + maximum * difficulty.damage() * fraction;
        return Math.max(MIN_RAM_DAMAGE, (int) Math.round(damage));
    }

    @Override
    protected void drawForSector(Graphics2D g2, int viewWidth, int viewHeight,
                                 int cameraX, int cameraY, HullStyle style) {
        // Draw across wrap seams so it stays visible near world edges.
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                int sx = (int) (x - cameraX + ox * World.WORLD_WIDTH);
                int sy = (int) (y - cameraY + oy * World.WORLD_HEIGHT);
                double margin = radius * 2.5;
                if (sx >= -margin && sx < viewWidth + margin
                        && sy >= -margin && sy < viewHeight + margin) {
                    drawShape(g2, sx, sy, style);
                }
            }
        }
    }

    private void drawShape(Graphics2D g2, int screenX, int screenY, HullStyle style) {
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

        if (maneuver == Maneuver.PURSUIT || maneuver == Maneuver.LUNGE) {
            Path2D flame = new Path2D.Double();
            flame.moveTo(-halfWid * 0.5, rearY);
            flame.lineTo(halfWid * 0.5, rearY);
            double flameLength = maneuver == Maneuver.LUNGE ? 1.5 : 0.9;
            flame.lineTo(0, rearY + halfWid * flameLength);
            flame.closePath();
            g.setColor(FLAME_COLOR);
            g.fill(flame);
        }

        // Neon hull outline + faint fill.
        g.setStroke(new BasicStroke(2f));
        style.drawHull(g, hull, radius, HULL_FILL, maneuver == Maneuver.WINDUP ? WINDUP_COLOR : HULL_COLOR);

        if (maneuver == Maneuver.WINDUP) {
            double progress = 1.0 - maneuverTimer / windupTime;
            double width = halfWid * (0.6 + progress);
            g.draw(new Line2D.Double(-width, frontY - 5, width, frontY - 5));
        }

        g.dispose();
    }
}
