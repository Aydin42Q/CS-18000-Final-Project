import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

/** Lays a trail of explosive hazards, with faster deployment while covering ground. */
public class MineLayer extends Weapon {

    private static final double COOLDOWN = 0.95;
    private static final double STATIONARY_DELAY_MULTIPLIER = 2.0;
    private static final double DEPLOYMENT_SPACING = 110;
    private static final double BLAST_RADIUS = 52;
    private static final double RELEASE_SPEED = 85;
    private static final double LIFETIME = 12;
    private static final double ARMING_TIME = 0.42;
    private static final double DRAG = 5;
    private static final int MINE_RADIUS = 7;

    private double stationaryDelay;
    private double lastDeploymentX;
    private double lastDeploymentY;

    public MineLayer() {
        super(WeaponType.MINE_LAYER, COOLDOWN, BLAST_RADIUS, 0);
    }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        tickCooldown(dt);
        stationaryDelay = Math.max(0, stationaryDelay - dt);
        if (!firing || !isReady()) return List.of();
        if (stationaryDelay > 0 && World.wrappedDistance(lastDeploymentX, lastDeploymentY,
                shooter.getX(), shooter.getY()) < DEPLOYMENT_SPACING) {
            return List.of();
        }

        cooldownTimer = effectiveCooldown();
        stationaryDelay = cooldownTimer * STATIONARY_DELAY_MULTIPLIER;
        lastDeploymentX = shooter.getX();
        lastDeploymentY = shooter.getY();

        double[] aft = {-Math.sin(shooter.getAngle()), Math.cos(shooter.getAngle())};
        double releaseOffset = shooter.getRadius() + 12;
        double triggerRadius = rank >= 8 ? 45 : rank >= 3 ? 24 : MINE_RADIUS;
        double blastRadius = getTargetingRange();
        int count = getProjectilesPerShot();
        int damage = getDamage();
        List<Projectile> mines = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double[] direction = getVolleyDirection(aft, i);
            double x = World.wrapX(shooter.getX() + direction[0] * releaseOffset);
            double y = World.wrapY(shooter.getY() + direction[1] * releaseOffset);
            double vx = shooter.getVx() + direction[0] * RELEASE_SPEED;
            double vy = shooter.getVy() + direction[1] * RELEASE_SPEED;
            mines.add(new Mine(x, y, vx, vy, damage, triggerRadius, blastRadius,
                    getName(), type.color));
        }
        return mines;
    }

    @Override
    public void reset() {
        super.reset();
        stationaryDelay = 0;
    }

    private static final class Mine extends Projectile {

        private static final double ARMING_RING_RADIUS = 13;
        private static final Color BODY_FILL = new Color(36, 15, 27);
        private static final BasicStroke OUTLINE = new BasicStroke(1.6f);
        private static final BasicStroke RING = new BasicStroke(1f);
        private static final BasicStroke SENSOR_RING = new BasicStroke(1.2f, BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_ROUND, 1f, new float[]{4f, 4f}, 0f);
        private static final Path2D BODY = createBody();

        private final double triggerRadius;
        private final double blastRadius;
        private double age;

        Mine(double x, double y, double vx, double vy, int damage, double triggerRadius,
             double blastRadius, String weaponName, Color color) {
            super(x, y, vx, vy, LIFETIME, damage, weaponName, false, MINE_RADIUS, color);
            this.triggerRadius = triggerRadius;
            this.blastRadius = blastRadius;
        }

        @Override
        public void update(double dt) {
            if (dt <= 0) return;
            age += dt;

            // Integrate launch drift under drag so settling distance is frame-rate independent.
            double speedRetention = Math.exp(-DRAG * dt);
            double averageSpeedFraction = -Math.expm1(-DRAG * dt) / (DRAG * dt);
            double nextVx = vx * speedRetention;
            double nextVy = vy * speedRetention;
            vx *= averageSpeedFraction;
            vy *= averageSpeedFraction;
            super.update(dt);
            vx = nextVx;
            vy = nextVy;
        }

        @Override
        public boolean collides(Entity other) {
            // A drifting asteroid can strike the charge, but only ships trip its proximity sensor.
            double fuseRadius = other instanceof Asteroid ? MINE_RADIUS : triggerRadius;
            return age >= ARMING_TIME && World.wrappedDistance(x, y, other.getX(), other.getY())
                    < fuseRadius + other.getRadius();
        }

        @Override
        public double getBlastRadius() {
            return blastRadius;
        }

        @Override
        public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
            double cx = viewWidth / 2.0;
            double cy = viewHeight / 2.0;
            double sx = cx + World.wrappedDx(cameraX + cx, x);
            double sy = cy + World.wrappedDy(cameraY + cy, y);
            boolean armed = age >= ARMING_TIME;
            double extent = armed ? blastRadius : ARMING_RING_RADIUS;
            if (sx < -extent || sx > viewWidth + extent
                    || sy < -extent || sy > viewHeight + extent) return;

            Graphics2D g = (Graphics2D) g2.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate(sx, sy);
            Color color = getColor();
            if (armed) {
                g.setStroke(RING);
                g.setColor(tint(color, 42));
                g.draw(circle(blastRadius));
                if (triggerRadius > MINE_RADIUS) {
                    g.setStroke(SENSOR_RING);
                    g.setColor(tint(color, 150));
                    g.draw(circle(triggerRadius));
                }
            } else {
                g.setStroke(RING);
                g.setColor(tint(color, 45));
                g.draw(circle(ARMING_RING_RADIUS));
                g.setStroke(OUTLINE);
                g.setColor(color);
                double r = ARMING_RING_RADIUS;
                g.draw(new Arc2D.Double(-r, -r, 2 * r, 2 * r,
                        90, -360 * age / ARMING_TIME, Arc2D.OPEN));
            }

            g.setStroke(OUTLINE);
            g.setColor(BODY_FILL);
            g.fill(BODY);
            g.setColor(armed ? color : tint(color, 120));
            g.draw(BODY);
            if (armed) {
                double pulse = 0.5 + 0.5 * Math.sin(age * 2 * Math.PI);
                g.setColor(tint(color, 130 + (int) (125 * pulse)));
                g.fill(circle(2.6));
            }
            g.dispose();
        }

        private static Color tint(Color color, int alpha) {
            return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
        }

        private static Ellipse2D circle(double radius) {
            return new Ellipse2D.Double(-radius, -radius, 2 * radius, 2 * radius);
        }

        private static Path2D createBody() {
            Path2D body = new Path2D.Double();
            for (int i = 0; i < 6; i++) {
                double bearing = i * Math.PI / 3;
                double px = Math.sin(bearing) * MINE_RADIUS;
                double py = -Math.cos(bearing) * MINE_RADIUS;
                if (i == 0) body.moveTo(px, py);
                else body.lineTo(px, py);
            }
            body.closePath();
            return body;
        }
    }
}
