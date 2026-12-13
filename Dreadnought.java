import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.List;

/** Heavy ship that locks its heading and warns the player before firing a rail shot. */
public class Dreadnought extends Enemy {
    private static final double BASE_RADIUS = 30.0;
    private static final int BASE_HEALTH = 150;
    private static final double BASE_SPEED = 82.0;
    private static final int CONTACT_DAMAGE = 18;
    private static final double TURN_RATE = 0.75;
    private static final double VELOCITY_RESPONSE = 2.6;

    private static final double ATTACK_RANGE = 250.0;
    private static final double AIM_THRESHOLD = Math.cos(Math.toRadians(2.0));
    private static final double WINDUP_TIME = 0.9;
    private static final double RECOVERY_TIME = 3.4;
    private static final double SHOT_SPEED = 1200.0;
    private static final double SHOT_LIFETIME = 0.42;
    private static final int SHOT_DAMAGE = 26;

    private static final Color HULL_COLOR = new Color(125, 164, 255);
    private static final Color HULL_FILL = new Color(125, 164, 255, 45);
    private static final Color PLATE_COLOR = new Color(65, 89, 165);
    private static final Color SHOT_COLOR = new Color(255, 119, 101);
    private static final BasicStroke HULL_STROKE = new BasicStroke(2.5f);
    private static final BasicStroke WARNING_STROKE = new BasicStroke(2f, BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND);

    private double windupRemaining;
    private double cooldownRemaining;
    private boolean shotReady;

    public Dreadnought(double x, double y, double scale) {
        this(x, y, EnemyDifficulty.uniform(scale));
    }

    Dreadnought(double x, double y, EnemyDifficulty difficulty) {
        super(x, y, BASE_RADIUS, BASE_HEALTH, difficulty, BASE_SPEED, CONTACT_DAMAGE);
        noseOffset = radius;
    }

    public Dreadnought(double x, double y) {
        this(x, y, 1.0);
    }

    @Override
    public void update(double dt) {
        if (windupRemaining > 0) {
            advanceWindup(dt);
            return;
        }

        cooldownRemaining = Math.max(0, cooldownRemaining - dt);
        faceToward(targetX, targetY, TURN_RATE, dt);
        double dx = World.wrappedDx(x, targetX);
        double dy = World.wrappedDy(y, targetY);
        double distance = Math.hypot(dx, dy);
        double forward = dx * Math.sin(angle) - dy * Math.cos(angle);
        double throttle = distance > 0 ? Math.max(0, forward / distance) : 0;

        // The hull must line up before the cannons charge. The firing angle
        // then stays fixed until the shot has left the ship.
        if (cooldownRemaining == 0 && distance <= ATTACK_RANGE && throttle >= AIM_THRESHOLD) {
            windupRemaining = WINDUP_TIME;
            return;
        }

        double response = 1.0 - Math.exp(-VELOCITY_RESPONSE * dt);
        vx += (Math.sin(angle) * maxSpeed * throttle - vx) * response;
        vy += (-Math.cos(angle) * maxSpeed * throttle - vy) * response;
        applyMovement(dt);
    }

    private void advanceWindup(double dt) {
        double elapsed = Math.min(dt, windupRemaining);
        double retainedVelocity = Math.exp(-VELOCITY_RESPONSE * elapsed);
        double driftTime = (1.0 - retainedVelocity) / VELOCITY_RESPONSE;
        setPosition(x + vx * driftTime, y + vy * driftTime);
        vx *= retainedVelocity;
        vy *= retainedVelocity;

        windupRemaining -= elapsed;
        if (windupRemaining == 0) {
            shotReady = true;
            cooldownRemaining = RECOVERY_TIME;
        }
    }

    @Override
    void addProjectiles(List<Projectile> enemyProjectiles) {
        if (!shotReady || !isAlive()) {
            return;
        }
        shotReady = false;
        enemyProjectiles.add(new RailShot(this, scaledDamage(SHOT_DAMAGE)));
    }

    @Override
    protected void drawForSector(Graphics2D g2, int viewWidth, int viewHeight,
                                 int cameraX, int cameraY, HullStyle style) {
        double extent = style.drawMargin(radius, radius);
        if (windupRemaining > 0) {
            double speed = Math.hypot(vx, vy);
            extent += speed / VELOCITY_RESPONSE + (SHOT_SPEED + speed) * SHOT_LIFETIME;
        }
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                double sx = x - cameraX + ox * World.WORLD_WIDTH;
                double sy = y - cameraY + oy * World.WORLD_HEIGHT;
                if (sx >= -extent && sx < viewWidth + extent
                        && sy >= -extent && sy < viewHeight + extent) {
                    drawShip(g2, sx, sy, style);
                }
            }
        }
    }

    private void drawShip(Graphics2D g2, double screenX, double screenY, HullStyle style) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(screenX, screenY);
        g.rotate(angle);

        double r = radius;
        Path2D hull = new Path2D.Double();
        hull.moveTo(-0.28 * r, -r);
        hull.lineTo(0.28 * r, -r);
        hull.lineTo(0.96 * r, -0.20 * r);
        hull.lineTo(0.80 * r, 0.58 * r);
        hull.lineTo(0.46 * r, 0.82 * r);
        hull.lineTo(-0.46 * r, 0.82 * r);
        hull.lineTo(-0.80 * r, 0.58 * r);
        hull.lineTo(-0.96 * r, -0.20 * r);
        hull.closePath();

        g.setStroke(HULL_STROKE);
        style.drawHull(g, hull, radius, HULL_FILL, HULL_COLOR);

        g.setColor(PLATE_COLOR);
        for (int side = -1; side <= 1; side += 2) {
            g.draw(new Line2D.Double(side * 0.28 * r, -0.72 * r, side * 0.58 * r, -0.16 * r));
            g.draw(new Line2D.Double(side * 0.58 * r, -0.16 * r, side * 0.45 * r, 0.50 * r));
        }

        if (windupRemaining > 0) {
            drawWarning(g);
        }
        g.dispose();
    }

    private void drawWarning(Graphics2D g) {
        double progress = 1.0 - windupRemaining / WINDUP_TIME;
        g.setColor(new Color(SHOT_COLOR.getRed(), SHOT_COLOR.getGreen(), SHOT_COLOR.getBlue(),
                85 + (int) (110 * progress)));
        g.setStroke(WARNING_STROKE);

        // Match the actual launch point and projectile velocity, including
        // the movement the ship retains after braking through the windup.
        double sin = Math.sin(angle);
        double cos = Math.cos(angle);
        double localVx = vx * cos + vy * sin;
        double localVy = -vx * sin + vy * cos;
        double retainedVelocity = Math.exp(-VELOCITY_RESPONSE * windupRemaining);
        double driftTime = (1.0 - retainedVelocity) / VELOCITY_RESPONSE;
        double launchX = localVx * driftTime;
        double launchY = localVy * driftTime - noseOffset;
        double shotVx = localVx * retainedVelocity;
        double shotVy = -SHOT_SPEED + localVy * retainedVelocity;
        double speed = Math.hypot(shotVx, shotVy);
        double directionX = speed < 1e-6 ? 0 : shotVx / speed;
        double directionY = speed < 1e-6 ? -1 : shotVy / speed;
        double range = SHOT_LIFETIME * Math.max(Projectile.MIN_SPEED, speed);

        Path2D chevrons = new Path2D.Double();
        for (double distance = 16; distance <= range; distance += 22) {
            double tipX = launchX + directionX * distance;
            double tipY = launchY + directionY * distance;
            double tailX = tipX - directionX * 7;
            double tailY = tipY - directionY * 7;
            chevrons.moveTo(tailX - directionY * 5, tailY + directionX * 5);
            chevrons.lineTo(tipX, tipY);
            chevrons.lineTo(tailX + directionY * 5, tailY - directionX * 5);
        }
        g.draw(chevrons);

        double glow = radius * (0.20 + 0.22 * progress);
        g.setColor(SHOT_COLOR);
        g.fill(new Ellipse2D.Double(-glow, -noseOffset - glow, 2 * glow, 2 * glow));
    }

    private static final class RailShot extends Projectile {
        private static final int SHOT_RADIUS = 4;
        private static final double TRAIL_LENGTH = 26.0;
        private static final BasicStroke TRAIL = new BasicStroke(6f, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND);
        private static final BasicStroke TRAIL_CORE = new BasicStroke(2f, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND);

        private RailShot(Dreadnought ship, int damage) {
            super(ship.getNoseX(), ship.getNoseY(), Math.sin(ship.angle), -Math.cos(ship.angle),
                    ship.vx, ship.vy, SHOT_LIFETIME, damage, "Dreadnought", false,
                    SHOT_SPEED, SHOT_RADIUS, SHOT_COLOR);
        }

        @Override
        public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
            double speed = Math.hypot(vx, vy);
            double trailX = vx * TRAIL_LENGTH / speed;
            double trailY = vy * TRAIL_LENGTH / speed;
            double margin = TRAIL_LENGTH + SHOT_RADIUS;
            Graphics2D g = (Graphics2D) g2.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (int ox = -1; ox <= 1; ox++) {
                for (int oy = -1; oy <= 1; oy++) {
                    double sx = x - cameraX + ox * World.WORLD_WIDTH;
                    double sy = y - cameraY + oy * World.WORLD_HEIGHT;
                    if (sx >= -margin && sx < viewWidth + margin
                            && sy >= -margin && sy < viewHeight + margin) {
                        Line2D streak = new Line2D.Double(sx, sy, sx - trailX, sy - trailY);
                        g.setColor(SHOT_COLOR);
                        g.setStroke(TRAIL);
                        g.draw(streak);
                        g.setColor(Color.WHITE);
                        g.setStroke(TRAIL_CORE);
                        g.draw(streak);
                    }
                }
            }
            g.dispose();
        }
    }
}
