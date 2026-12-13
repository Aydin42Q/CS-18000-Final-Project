import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

/** Drops short-lived explosive hazards behind the ship. */
public class MineLayer extends Weapon {

    private static final double COOLDOWN = 1.4;
    private static final double BLAST_RADIUS = 52;
    private static final double RELEASE_SPEED = 85;
    private static final double LIFETIME = 8;
    private static final double ARMING_TIME = 0.32;
    private static final double DRAG = 5;
    private static final int MINE_RADIUS = 7;

    public MineLayer() {
        super(WeaponType.MINE_LAYER, COOLDOWN, BLAST_RADIUS, 0);
    }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        if (!canFire(dt, firing)) return List.of();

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

    private static final class Mine extends Projectile {

        private final double triggerRadius;
        private final double blastRadius;
        private double armingTime = ARMING_TIME;

        Mine(double x, double y, double vx, double vy, int damage, double triggerRadius,
             double blastRadius, String weaponName, Color color) {
            super(x, y, vx, vy, LIFETIME, damage, weaponName, false, MINE_RADIUS, color);
            this.triggerRadius = triggerRadius;
            this.blastRadius = blastRadius;
        }

        @Override
        public void update(double dt) {
            armingTime -= dt;
            double speedRetention = Math.exp(-DRAG * dt);
            // Integrate launch drift under drag so settling distance is frame-rate independent.
            if (dt > 0) {
                double averageSpeedFraction = -Math.expm1(-DRAG * dt) / (DRAG * dt);
                double nextVx = vx * speedRetention;
                double nextVy = vy * speedRetention;
                vx *= averageSpeedFraction;
                vy *= averageSpeedFraction;
                super.update(dt);
                vx = nextVx;
                vy = nextVy;
            }
        }

        @Override
        public boolean collides(Entity other) {
            return armingTime <= 0 && World.wrappedDistance(x, y, other.getX(), other.getY())
                    < triggerRadius + other.getRadius();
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
            if (sx < -triggerRadius || sx > viewWidth + triggerRadius
                    || sy < -triggerRadius || sy > viewHeight + triggerRadius) return;

            Color color = getColor();
            if (armingTime <= 0 && triggerRadius > MINE_RADIUS) {
                g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 72));
                g2.draw(new Ellipse2D.Double(sx - triggerRadius, sy - triggerRadius,
                        2 * triggerRadius, 2 * triggerRadius));
            }
            Path2D body = new Path2D.Double();
            for (int i = 0; i < 6; i++) {
                double bearing = i * Math.PI / 3;
                double px = sx + Math.sin(bearing) * MINE_RADIUS;
                double py = sy - Math.cos(bearing) * MINE_RADIUS;
                if (i == 0) body.moveTo(px, py);
                else body.lineTo(px, py);
            }
            body.closePath();
            g2.setColor(new Color(32, 13, 22));
            g2.fill(body);
            g2.setColor(color);
            g2.draw(body);
            if (armingTime <= 0) {
                g2.fill(new Ellipse2D.Double(sx - 2, sy - 2, 4, 4));
            }
        }
    }
}
