import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

/** Launches accelerating homing missiles that spread impact damage across enemy groups. */
public class MissileBattery extends Weapon {

    private static final double COOLDOWN = 1.55;
    private static final double TARGETING_RANGE = 600;
    private static final double CONE_DEGREES = 100;
    private static final double MUZZLE_SPEED = 250;
    private static final double BOOST_SPEED = 505;
    private static final double BOOST_ACCELERATION = 540;
    private static final double LIFETIME = 2.8;
    private static final Color EXHAUST = new Color(255, 150, 65, 195);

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
        double blastRadius = rank >= 5 ? 54 + (rank - 5) * 5 : 24;
        double guidanceRange = getTargetingRange();
        int count = getProjectilesPerShot();
        int damage = getDamage();
        List<Projectile> salvo = new ArrayList<>(count);
        List<Entity> assigned = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double[] direction = getVolleyDirection(aim, i);
            Entity target = getLockedTarget();
            if (count > 1) {
                Entity nextTarget = chooseSalvoTarget(shooter, targets, assigned, direction, guidanceRange);
                if (nextTarget != null) {
                    target = nextTarget;
                    assigned.add(nextTarget);
                }
            }
            salvo.add(new Missile(shooter, direction, damage, turnRate, guidanceRange,
                    blastRadius, target, getName(), type.color));
        }
        return salvo;
    }

    private static Entity chooseSalvoTarget(Entity shooter, List<? extends Entity> targets,
                                            List<Entity> assigned, double[] direction, double range) {
        if (targets == null) return null;

        Entity best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (Entity candidate : targets) {
            if (candidate == null || !candidate.isAlive() || assigned.contains(candidate)) continue;
            double dx = World.wrappedDx(shooter.getX(), candidate.getX());
            double dy = World.wrappedDy(shooter.getY(), candidate.getY());
            double distance = Math.hypot(dx, dy);
            if (distance <= 0 || distance > range) continue;
            double alignment = (dx * direction[0] + dy * direction[1]) / distance;
            if (alignment < 0) continue;

            // Favor targets on each missile's side of the fan, with range breaking close ties.
            double score = (1.0 - alignment) + 0.30 * distance / range;
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private static final class Missile extends Projectile {

        private final double turnRate;
        private final double guidanceRange;
        private final double blastRadius;
        private final double topSpeed;
        private double speed;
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
            topSpeed = speed + BOOST_SPEED - MUZZLE_SPEED;
            angle = Math.atan2(vx, -vy);
        }

        @Override
        public void update(double dt) {
            update(dt, List.of());
        }

        @Override
        public void update(double dt, List<? extends Entity> targets) {
            speed = Math.min(topSpeed, speed + BOOST_ACCELERATION * dt);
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
            }
            vx = Math.sin(angle) * speed;
            vy = -Math.cos(angle) * speed;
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
            if (sx < -27 || sx > viewWidth + 27 || sy < -27 || sy > viewHeight + 27) return;

            Graphics2D missile = (Graphics2D) g2.create();
            missile.translate(sx, sy);
            missile.rotate(angle);
            double flameLength = 7 + 12 * speed / topSpeed;
            Path2D flame = new Path2D.Double();
            flame.moveTo(-3, 4);
            flame.lineTo(3, 4);
            flame.lineTo(0, 5 + flameLength);
            flame.closePath();
            missile.setColor(EXHAUST);
            missile.fill(flame);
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
            missile.drawLine(0, -5, 0, 3);
            missile.dispose();
        }
    }
}
