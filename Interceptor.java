import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;

/** A fast attacker that announces one straight pass and drifts out of the fight. */
public class Interceptor extends Enemy {
    private static final double BASE_RADIUS = 13.0;
    private static final int BASE_HEALTH = 40;
    private static final int CHARGE_DAMAGE = 22;
    private static final int APPROACH_DAMAGE = 6;
    private static final double APPROACH_SPEED = 240.0;
    private static final double CHARGE_SPEED = 580.0;
    private static final double MAX_CHARGE_SPEED = 850.0;
    private static final double CHARGE_RANGE = 285.0;
    private static final double WINDUP_TIME = 0.6;
    private static final double WINDUP_DRAG = 7.0;
    private static final double CHARGE_TIME = 0.64;
    private static final double EXIT_MARGIN = 60.0;
    private static final double MAX_DRIFT_TIME = 8.0;
    private static final double STALL_SPEED = 35.0;
    private static final double FADE_TIME = 0.35;

    private static final Color HULL = new Color(65, 190, 255);
    private static final Color HULL_FILL = new Color(16, 49, 94, 160);
    private static final Color THRUST = new Color(195, 239, 255);
    private static final BasicStroke OUTLINE = new BasicStroke(2f);
    private static final BasicStroke WARNING_LINE = new BasicStroke(
            2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[]{9f, 7f}, 0f);

    private enum Maneuver { APPROACH, WINDUP, CHARGE, DRIFT, FADING }

    private Maneuver maneuver = Maneuver.APPROACH;
    private double maneuverTime;

    public Interceptor(double x, double y, double scale) {
        this(x, y, EnemyDifficulty.uniform(scale));
    }

    Interceptor(double x, double y, EnemyDifficulty difficulty) {
        super(x, y, BASE_RADIUS, BASE_HEALTH, difficulty, CHARGE_SPEED, CHARGE_DAMAGE);
        maxSpeed = Math.min(maxSpeed, MAX_CHARGE_SPEED);
    }

    @Override
    public void update(double dt) {
        maneuverTime -= dt;
        switch (maneuver) {
            case APPROACH -> approach(dt);
            case WINDUP -> {
                brakeForCharge(dt);
                if (maneuverTime <= 0.0) {
                    maneuver = Maneuver.CHARGE;
                    maneuverTime = CHARGE_TIME;
                    vx = Math.sin(angle) * maxSpeed;
                    vy = -Math.cos(angle) * maxSpeed;
                }
            }
            case CHARGE -> {
                // Preserve the committed velocity. Collision impulses can still deflect it.
                if (maneuverTime <= 0.0) {
                    finishCharge();
                }
            }
            case DRIFT -> drift();
            case FADING -> {
                if (maneuverTime <= 0.0) {
                    despawn();
                }
            }
        }
        if (isAlive()) applyMovement(dt);
    }

    private void approach(double dt) {
        double gap = World.wrappedDistance(x, y, targetX, targetY);
        if (gap <= CHARGE_RANGE) {
            // Aim where steady travel leads after the warning and the initial charge.
            double leadTime = WINDUP_TIME + Math.min(CHARGE_TIME, gap / Math.max(1.0, maxSpeed));
            double dx = World.wrappedDx(x, targetX + targetVx * leadTime);
            double dy = World.wrappedDy(y, targetY + targetVy * leadTime);
            if (Math.hypot(dx, dy) > 1e-6) {
                angle = Math.atan2(dx, -dy);
            }
            maneuver = Maneuver.WINDUP;
            maneuverTime = WINDUP_TIME;
            brakeForCharge(dt);
            return;
        }
        faceToward(targetX, targetY, 6.0, dt);
        double speed = Math.min(APPROACH_SPEED * Math.sqrt(difficulty.speed()), maxSpeed);
        double response = 1.0 - Math.exp(-3.8 * dt);
        vx += (Math.sin(angle) * speed - vx) * response;
        vy += (-Math.cos(angle) * speed - vy) * response;
    }

    private void brakeForCharge(double dt) {
        double retention = Math.exp(-WINDUP_DRAG * dt);
        vx *= retention;
        vy *= retention;
    }

    void finishCharge() {
        if (maneuver != Maneuver.CHARGE) return;
        maneuver = Maneuver.DRIFT;
        maneuverTime = MAX_DRIFT_TIME;
    }

    private void drift() {
        double offscreenDistance = 0.5 * Math.hypot(GamePanel.VIEW_WIDTH, GamePanel.VIEW_HEIGHT)
                + radius + EXIT_MARGIN;
        if (World.wrappedDistance(x, y, targetX, targetY) > offscreenDistance) {
            despawn();
            return;
        }
        double speed = Math.hypot(vx, vy);
        if (speed < STALL_SPEED || maneuverTime <= 0.0) {
            maneuver = Maneuver.FADING;
            maneuverTime = FADE_TIME;
        } else {
            angle = Math.atan2(vx, -vy);
        }
    }

    @Override
    public int getContactDamage() {
        if (maneuver == Maneuver.CHARGE) return super.getContactDamage();
        return scaledDamage(APPROACH_DAMAGE);
    }

    @Override
    protected void drawForSector(Graphics2D g2, int viewWidth, int viewHeight,
                                 int cameraX, int cameraY, HullStyle style) {
        if (!isAlive()) return;
        double halfWidth = viewWidth / 2.0;
        double halfHeight = viewHeight / 2.0;
        double sx = halfWidth + World.wrappedDx(cameraX + halfWidth, x);
        double sy = halfHeight + World.wrappedDy(cameraY + halfHeight, y);
        double chargeDistance = maxSpeed * CHARGE_TIME;
        double margin = maneuver == Maneuver.WINDUP ? Math.max(radius, chargeDistance) : radius * 3.0;
        if (sx < -margin || sx > viewWidth + margin || sy < -margin || sy > viewHeight + margin) return;

        Graphics2D g = (Graphics2D) g2.create();
        if (maneuver == Maneuver.FADING) {
            g.setComposite(AlphaComposite.SrcOver.derive((float) (maneuverTime / FADE_TIME)));
        }
        g.translate(sx, sy);
        g.rotate(angle);
        if (maneuver == Maneuver.WINDUP) {
            double progress = 1.0 - maneuverTime / WINDUP_TIME;
            g.setColor(new Color(HULL.getRed(), HULL.getGreen(), HULL.getBlue(), (int) (120 + 120 * progress)));
            g.setStroke(WARNING_LINE);
            g.draw(new Line2D.Double(0, -radius, 0, -chargeDistance));
        }

        double r = radius;
        Path2D hull = new Path2D.Double();
        hull.moveTo(0, -r * 1.15);
        hull.lineTo(r * 0.93, r * 0.72);
        hull.lineTo(r * 0.35, r * 0.32);
        hull.lineTo(0, r * 0.66);
        hull.lineTo(-r * 0.35, r * 0.32);
        hull.lineTo(-r * 0.93, r * 0.72);
        hull.closePath();
        g.setStroke(OUTLINE);
        style.drawHull(g, hull, radius, HULL_FILL, HULL);
        if (maneuver == Maneuver.APPROACH || maneuver == Maneuver.CHARGE) {
            double length = maneuver == Maneuver.CHARGE ? r * 2.65 : r * 1.05;
            g.setColor(THRUST);
            g.draw(new Line2D.Double(0, r * 0.85, 0, length));
        }
        g.dispose();
    }
}
