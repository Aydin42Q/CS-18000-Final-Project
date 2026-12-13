import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

/** Launches missiles that steer towards nearby enemies after leaving the ship. */
public class MissileBattery extends Weapon {

    private static final double COOLDOWN = 1.15;
    private static final double TARGETING_RANGE = 525;
    private static final double CONE_DEGREES = 70;
    private static final double MUZZLE_SPEED = 390;
    private static final double LIFETIME = 2.8;

    public MissileBattery() {
        super(WeaponType.MISSILE_BATTERY, COOLDOWN, TARGETING_RANGE, CONE_DEGREES);
    }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        acquireTarget(shooter, targets);
        if (!canFire(dt, firing)) return List.of();

        double[] aim = getLockedDirection(shooter);
        double turnRate = Math.toRadians(rank >= 8 ? 310 : 185);
        double blastRadius = rank >= 5 ? 38 + (rank - 5) * 4 : 0;
        double guidanceRange = getTargetingRange();
        int count = getProjectilesPerShot();
        int damage = getDamage();
        List<Projectile> salvo = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double[] direction = getVolleyDirection(aim, i);
            salvo.add(new Missile(shooter, direction, damage, turnRate, guidanceRange,
                    blastRadius, getLockedTarget(), getName(), type.color));
        }
        return salvo;
    }

    private static final class Missile extends Projectile {

        private final double turnRate;
        private final double guidanceRange;
        private final double blastRadius;
        private final double speed;
        private Entity target;

        Missile(Entity shooter, double[] direction, int damage, double turnRate,
                double guidanceRange, double blastRadius, Entity target, String weaponName,
                Color color) {
            super(shooter.getNoseX(), shooter.getNoseY(), direction[0], direction[1],
                    shooter.getVx(), shooter.getVy(), LIFETIME, damage, weaponName,
                    false, MUZZLE_SPEED, 5, color);
            this.turnRate = turnRate;
            this.guidanceRange = guidanceRange;
            this.blastRadius = blastRadius;
            this.target = target;
            speed = Math.hypot(vx, vy);
            angle = Math.atan2(vx, -vy);
        }

        @Override
        public void update(double dt, List<? extends Entity> targets) {
            if (target == null || !target.isAlive() || distanceTo(target) > guidanceRange) {
                target = nearestEnemy(targets);
            }
            if (target != null) {
                double dx = World.wrappedDx(x, target.getX());
                double dy = World.wrappedDy(y, target.getY());
                double desiredAngle = Math.atan2(dx, -dy);
                double turn = normalizeAngle(desiredAngle - angle);
                // As the missile closes in, its travel can change the target bearing
                // faster than the base turn rate. Tighten the turn to avoid orbiting it.
                double distance = Math.max(radius, Math.hypot(dx, dy));
                double trackingRate = turnRate + 1.25 * speed / distance;
                double maxTurn = trackingRate * dt;
                angle = normalizeAngle(angle + Math.max(-maxTurn, Math.min(maxTurn, turn)));
                vx = Math.sin(angle) * speed;
                vy = -Math.cos(angle) * speed;
            }
            super.update(dt);
        }

        private Entity nearestEnemy(List<? extends Entity> targets) {
            if (targets == null) return null;
            double bestDistance = guidanceRange;
            Entity closest = null;
            for (Entity candidate : targets) {
                if (candidate == null || !candidate.isAlive()) continue;
                double distance = distanceTo(candidate);
                if (distance <= bestDistance) {
                    bestDistance = distance;
                    closest = candidate;
                }
            }
            return closest;
        }

        private double distanceTo(Entity entity) {
            return World.wrappedDistance(x, y, entity.getX(), entity.getY());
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
            if (sx < -16 || sx > viewWidth + 16 || sy < -16 || sy > viewHeight + 16) return;

            Graphics2D missile = (Graphics2D) g2.create();
            missile.translate(sx, sy);
            missile.rotate(angle);
            Path2D body = new Path2D.Double();
            body.moveTo(0, -9);
            body.lineTo(4, -1);
            body.lineTo(4, 5);
            body.lineTo(-4, 5);
            body.lineTo(-4, -1);
            body.closePath();
            missile.setColor(getColor());
            missile.fill(body);
            missile.drawLine(-5, 5, -5, 1);
            missile.drawLine(5, 5, 5, 1);
            missile.setColor(Color.WHITE);
            missile.drawLine(0, 7, 0, 12);
            missile.dispose();
        }
    }
}
