import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/** Circles at medium range and fires single aimed bolts. */
public class Gunship extends Enemy {
    private static final double ORBIT_RANGE = 265.0;
    private static final double FIRE_RANGE = 310.0;
    private static final double AIM_TOLERANCE = Math.cos(Math.toRadians(10));
    private static final double FIRE_COOLDOWN = 1.15;
    private static final double WINDUP = 0.48;
    private static final double BOLT_SPEED = 370.0;
    private static final Color HULL = new Color(190, 244, 75);
    private static final Color FILL = new Color(190, 244, 75, 38);
    private static final Color BOLT = new Color(231, 255, 155);
    private static final Color CHARGE_GLOW = new Color(200, 255, 90, 120);
    private static final BasicStroke OUTLINE = new BasicStroke(1.8f);

    private final double orbitDirection;
    private double fireTimer = 0.65;
    private double chargeTimer;
    private double muzzleFlash;
    private Projectile shot;

    public Gunship(double x, double y, double scale) {
        this(x, y, EnemyDifficulty.uniform(scale));
    }

    Gunship(double x, double y, EnemyDifficulty difficulty) {
        super(x, y, 16.0, 44, difficulty, 245.0, 10);
        noseOffset = radius * 0.95;
        orbitDirection = Math.random() < 0.5 ? -1.0 : 1.0;
        setTarget(x, y);
    }

    @Override
    public void update(double dt) {
        double dx = World.wrappedDx(x, targetX);
        double dy = World.wrappedDy(y, targetY);
        double distance = Math.hypot(dx, dy);
        if (distance > 0.001) {
            // Closing or opening the gap takes priority far from the preferred ring.
            double radial = Math.clamp((distance - ORBIT_RANGE) / 130.0, -1.0, 1.0);
            double tangent = orbitDirection * 0.66 * (1.0 - Math.abs(radial));
            double desiredVx = maxSpeed * (dx * radial - dy * tangent) / distance;
            double desiredVy = maxSpeed * (dy * radial + dx * tangent) / distance;
            double steering = 1.0 - Math.exp(-2.7 * dt);
            vx += (desiredVx - vx) * steering;
            vy += (desiredVy - vy) * steering;
        }
        applyMovement(dt);

        // Lead briefly and account for the velocity carried by the launched bolt.
        double leadTime = Math.min(0.34, distance / BOLT_SPEED);
        double aimX = World.wrapX(targetX + (targetVx - vx) * leadTime);
        double aimY = World.wrapY(targetY + (targetVy - vy) * leadTime);
        faceToward(aimX, aimY, 4.5, dt);
        muzzleFlash = Math.max(0, muzzleFlash - dt);
        updateWeapon(dt, aimX, aimY);
    }

    private void updateWeapon(double dt, double aimX, double aimY) {
        boolean inRange = World.wrappedDistance(x, y, targetX, targetY) <= FIRE_RANGE;
        if (chargeTimer > 0) {
            chargeTimer = inRange ? Math.max(0, chargeTimer - dt) : 0;
            if (chargeTimer == 0) {
                if (inRange && isAimedAt(aimX, aimY)) {
                    fire();
                } else {
                    fireTimer = 0.25;
                }
            }
            return;
        }

        fireTimer = Math.max(0, fireTimer - dt);
        if (fireTimer == 0 && inRange && shot == null && isAimedAt(aimX, aimY)) {
            chargeTimer = WINDUP;
        }
    }

    private boolean isAimedAt(double aimX, double aimY) {
        double dx = World.wrappedDx(x, aimX);
        double dy = World.wrappedDy(y, aimY);
        return Math.sin(angle) * dx - Math.cos(angle) * dy >= Math.hypot(dx, dy) * AIM_TOLERANCE;
    }

    private void fire() {
        double dirX = Math.sin(angle);
        double dirY = -Math.cos(angle);
        int damage = scaledDamage(9);
        shot = new Projectile(getNoseX(), getNoseY(), dirX, dirY, vx, vy,
                1.8, damage, "Gunship", false, BOLT_SPEED, 4, BOLT);
        fireTimer = FIRE_COOLDOWN;
        muzzleFlash = 0.12;
    }

    @Override
    void addProjectiles(List<Projectile> enemyProjectiles) {
        if (shot != null) {
            enemyProjectiles.add(shot);
            shot = null;
        }
    }

    @Override
    protected void drawForSector(Graphics2D g2, int viewWidth, int viewHeight,
                                 int cameraX, int cameraY, HullStyle style) {
        double halfWidth = viewWidth / 2.0;
        double halfHeight = viewHeight / 2.0;
        double screenX = halfWidth + World.wrappedDx(cameraX + halfWidth, x);
        double screenY = halfHeight + World.wrappedDy(cameraY + halfHeight, y);
        double padding = style.drawMargin(radius * 1.45, radius);
        if (screenX < -padding || screenX > viewWidth + padding
                || screenY < -padding || screenY > viewHeight + padding) return;

        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(screenX, screenY);
        g.rotate(angle);
        g.setStroke(OUTLINE);

        Path2D hull = new Path2D.Double();
        hull.moveTo(0, -noseOffset);
        hull.lineTo(radius * 0.43, -radius * 0.20);
        hull.lineTo(radius, radius * 0.08);
        hull.lineTo(radius * 0.85, radius * 0.69);
        hull.lineTo(0, radius * 0.42);
        hull.lineTo(-radius * 0.85, radius * 0.69);
        hull.lineTo(-radius, radius * 0.08);
        hull.lineTo(-radius * 0.43, -radius * 0.20);
        hull.closePath();
        style.drawHull(g, hull, radius, FILL, HULL);

        Rectangle2D engine = new Rectangle2D.Double(-radius * 0.77, radius * 0.38,
                radius * 0.27, radius * 0.22);
        g.fill(engine);
        engine.setRect(radius * 0.50, engine.getY(), engine.getWidth(), engine.getHeight());
        g.fill(engine);

        if (chargeTimer > 0) {
            double progress = 1.0 - chargeTimer / WINDUP;
            double ring = 7.0 + 5.0 * progress;
            g.setColor(CHARGE_GLOW);
            g.draw(new Ellipse2D.Double(-ring, -noseOffset - ring, ring * 2, ring * 2));
            double core = 2.0 + 4.0 * progress;
            g.setColor(BOLT);
            g.fill(new Ellipse2D.Double(-core, -noseOffset - core, core * 2, core * 2));
        } else if (muzzleFlash > 0) {
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(-4, -noseOffset - 4, 8, 8));
        }
        g.dispose();
    }
}
