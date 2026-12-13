import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;

/** Warns along a fixed firing lane, then briefly fills it with a long-range beam. */
public class Annihilator extends Enemy {
    private static final double ENGAGE_RANGE = 455.0;
    private static final double BEAM_RANGE = 640.0;
    private static final double BEAM_HALF_WIDTH = 10.0;
    private static final double WINDUP = 1.2;
    private static final double BEAM_DURATION = 0.3;
    private static final double COOLDOWN = 3.25;
    private static final double LOCK_SPEED = 22.0;

    private static final Color HULL = new Color(189, 115, 255);
    private static final Color FILL = new Color(122, 54, 222, 65);
    private static final Color WARNING_LANE = new Color(206, 122, 255, 62);
    private static final Color FIRING_GLOW = new Color(202, 123, 255, 120);
    private static final BasicStroke OUTLINE = new BasicStroke(2f);
    private static final BasicStroke WARNING_DASHES = new BasicStroke(2f, BasicStroke.CAP_BUTT,
            BasicStroke.JOIN_ROUND, 1f, new float[]{12f, 7f}, 0f);
    private static final BasicStroke LANE = new BasicStroke((float) (2 * BEAM_HALF_WIDTH),
            BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final BasicStroke BEAM_BODY = new BasicStroke(12f, BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND);
    private static final BasicStroke BEAM_CORE = new BasicStroke(4f, BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND);

    private enum Phase { APPROACH, WINDUP, FIRING }

    private Phase phase = Phase.APPROACH;
    private double timer = 0.8;
    private double beamDirX;
    private double beamDirY;
    private boolean hitPlayer;

    public Annihilator(double x, double y, double scale) {
        this(x, y, EnemyDifficulty.uniform(scale));
    }

    Annihilator(double x, double y, EnemyDifficulty difficulty) {
        super(x, y, 26.0, 96, difficulty, 182.0, 14);
        noseOffset = radius * 0.87;
        setTarget(x, y);
    }

    @Override
    public void update(double dt) {
        timer = Math.max(0, timer - dt);
        if (phase == Phase.APPROACH) {
            approach(dt);
        } else {
            steer(0, 0, 10.0, dt);
            if (timer == 0) {
                if (phase == Phase.WINDUP) {
                    phase = Phase.FIRING;
                    timer = BEAM_DURATION;
                } else {
                    phase = Phase.APPROACH;
                    timer = COOLDOWN;
                }
            }
        }
        applyMovement(dt);
    }

    private void approach(double dt) {
        double dx = World.wrappedDx(x, targetX);
        double dy = World.wrappedDy(y, targetY);
        double distance = Math.hypot(dx, dy);
        faceToward(targetX, targetY, 1.6, dt);

        if (distance > ENGAGE_RANGE) {
            steer(dx / distance * maxSpeed, dy / distance * maxSpeed, 2.1, dt);
        } else {
            // Brake first so the warned line stays nearly fixed once its aim locks.
            steer(0, 0, 10.0, dt);
            if (timer == 0 && Math.hypot(vx, vy) <= LOCK_SPEED) {
                lockBeam(dx, dy);
            }
        }
    }

    private void steer(double desiredVx, double desiredVy, double response, double dt) {
        double blend = 1.0 - Math.exp(-response * dt);
        vx += (desiredVx - vx) * blend;
        vy += (desiredVy - vy) * blend;
    }

    private void lockBeam(double dx, double dy) {
        if (Math.hypot(dx, dy) > 0.001) angle = Math.atan2(dx, -dy);
        beamDirX = Math.sin(angle);
        beamDirY = -Math.cos(angle);
        hitPlayer = false;
        phase = Phase.WINDUP;
        timer = WINDUP;
    }

    /** Returns the damage from the first player contact during each beam. */
    int consumeBeamHit(Entity target) {
        if (!isAlive() || phase != Phase.FIRING || hitPlayer || !target.isAlive()) return 0;

        double dx = World.wrappedDx(getNoseX(), target.getX());
        double dy = World.wrappedDy(getNoseY(), target.getY());
        double along = Math.clamp(dx * beamDirX + dy * beamDirY, 0.0, BEAM_RANGE);
        double gapX = dx - beamDirX * along;
        double gapY = dy - beamDirY * along;
        double reach = BEAM_HALF_WIDTH + target.getRadius();
        if (gapX * gapX + gapY * gapY > reach * reach) return 0;

        hitPlayer = true;
        return scaledDamage(24);
    }

    @Override
    protected void drawForSector(Graphics2D g2, int viewWidth, int viewHeight,
                                 int cameraX, int cameraY, HullStyle style) {
        double halfWidth = viewWidth / 2.0;
        double halfHeight = viewHeight / 2.0;
        double screenX = halfWidth + World.wrappedDx(cameraX + halfWidth, x);
        double screenY = halfHeight + World.wrappedDy(cameraY + halfHeight, y);

        // Draw the lane even when its source is just outside the viewport.
        if (phase != Phase.APPROACH) drawBeam(g2, screenX, screenY);

        double padding = style.drawMargin(radius * 1.35, radius);
        if (screenX < -padding || screenX > viewWidth + padding
                || screenY < -padding || screenY > viewHeight + padding) return;

        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(screenX, screenY);
        g.rotate(angle);
        g.setStroke(OUTLINE);

        Path2D hull = new Path2D.Double();
        hull.moveTo(-radius * 0.84, -radius * 0.92);
        hull.lineTo(-radius * 0.28, -radius * 0.36);
        hull.lineTo(-radius * 0.18, radius * 0.02);
        hull.lineTo(radius * 0.18, radius * 0.02);
        hull.lineTo(radius * 0.28, -radius * 0.36);
        hull.lineTo(radius * 0.84, -radius * 0.92);
        hull.lineTo(radius, radius * 0.22);
        hull.lineTo(radius * 0.53, radius * 0.73);
        hull.lineTo(-radius * 0.53, radius * 0.73);
        hull.lineTo(-radius, radius * 0.22);
        hull.closePath();
        style.drawHull(g, hull, radius, FILL, HULL);

        double progress = switch (phase) {
            case APPROACH -> 0.0;
            case WINDUP -> 1.0 - timer / WINDUP;
            case FIRING -> 1.0;
        };
        double coreRadius = radius * (0.12 + progress * 0.11);
        g.setColor(phase == Phase.FIRING ? Color.WHITE : HULL);
        g.fill(new Ellipse2D.Double(-coreRadius, -noseOffset - coreRadius,
                coreRadius * 2, coreRadius * 2));
        g.dispose();
    }

    private void drawBeam(Graphics2D g2, double screenX, double screenY) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double sx = screenX + beamDirX * noseOffset;
        double sy = screenY + beamDirY * noseOffset;
        Line2D lane = new Line2D.Double(sx, sy, sx + beamDirX * BEAM_RANGE, sy + beamDirY * BEAM_RANGE);

        g.setStroke(LANE);
        g.setColor(phase == Phase.FIRING ? FIRING_GLOW : WARNING_LANE);
        g.draw(lane);
        if (phase == Phase.WINDUP) {
            int alpha = (int) (170 + 85 * (1.0 - timer / WINDUP));
            g.setColor(new Color(HULL.getRed(), HULL.getGreen(), HULL.getBlue(), alpha));
            g.setStroke(WARNING_DASHES);
            g.draw(lane);
        } else {
            g.setColor(HULL);
            g.setStroke(BEAM_BODY);
            g.draw(lane);
            g.setColor(Color.WHITE);
            g.setStroke(BEAM_CORE);
            g.draw(lane);
        }
        g.dispose();
    }
}
