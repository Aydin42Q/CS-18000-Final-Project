import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Intercepts incoming shots and zaps nearby enemies in any direction. */
public class PointDefense extends Weapon {
    private static final double COOLDOWN = 0.40;
    private static final double RANGE = 165.0;
    private static final double CLOSE_DAMAGE_MULTIPLIER = 1.5;
    private static final double THREAT_LOOKAHEAD = 0.6;
    private static final double DEFENSE_MARGIN = 12.0;

    private List<Projectile> hostileProjectiles = List.of();

    public PointDefense() {
        super(WeaponType.POINT_DEFENSE, COOLDOWN, RANGE, 360.0);
    }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        boolean hasTarget = acquireTarget(shooter, targets);
        tickCooldown(dt);
        if (!firing || !isReady() || (!hasTarget && hostileProjectiles.isEmpty())) return List.of();

        double range = getTargetingRange();
        int capacity = getProjectilesPerShot();
        List<Projectile> volley = new ArrayList<>(capacity);
        hostileProjectiles.stream()
                .filter(Projectile::isAlive)
                .map(shot -> new Threat(shot, timeToIntercept(shooter, shot, range)))
                .filter(threat -> Double.isFinite(threat.time()))
                .sorted(Comparator.comparingDouble(Threat::time))
                .limit(capacity)
                .forEachOrdered(threat -> {
                    volley.add(new BeamPulse(shooter, threat.shot(), 0, true));
                    threat.shot().despawn();
                });

        if (hasTarget && volley.size() < capacity) {
            int damage = getDamage();
            targets.stream()
                    .filter(target -> target != null && target.isAlive())
                    .distinct()
                    .map(target -> new Lock(target, distance(shooter, target)))
                    .filter(lock -> lock.distance() <= range)
                    .sorted(Comparator.comparingDouble(Lock::distance))
                    .limit(capacity - volley.size())
                    .forEachOrdered(lock -> volley.add(new BeamPulse(shooter, lock.target(),
                            rank >= 5 && lock.distance() <= range / 2
                                    ? (int) Math.round(damage * CLOSE_DAMAGE_MULTIPLIER) : damage, false)));
        }

        if (!volley.isEmpty()) cooldownTimer = effectiveCooldown();
        return volley;
    }

    void trackHostileProjectiles(List<Projectile> shots) {
        hostileProjectiles = shots;
    }

    @Override
    public void reset() {
        super.reset();
        hostileProjectiles = List.of();
    }

    private static double timeToIntercept(Entity shooter, Projectile shot, double range) {
        double dx = World.wrappedDx(shooter.getX(), shot.getX());
        double dy = World.wrappedDy(shooter.getY(), shot.getY());
        double distanceSquared = dx * dx + dy * dy;
        if (distanceSquared > range * range) return Double.POSITIVE_INFINITY;

        double reach = shooter.getRadius() + shot.getRadius();
        if (distanceSquared <= reach * reach) return 0.0;

        double vx = shot.getVx() - shooter.getVx();
        double vy = shot.getVy() - shooter.getVy();
        double speedSquared = vx * vx + vy * vy;
        double closing = -(dx * vx + dy * vy);
        if (closing <= 0.0 || speedSquared == 0.0) return Double.POSITIVE_INFINITY;

        double time = closing / speedSquared;
        double missX = dx + vx * time;
        double missY = dy + vy * time;
        double margin = reach + DEFENSE_MARGIN;
        return time <= THREAT_LOOKAHEAD && missX * missX + missY * missY <= margin * margin
                ? time : Double.POSITIVE_INFINITY;
    }

    private static double distance(Entity shooter, Entity target) {
        return Math.hypot(World.wrappedDx(shooter.getX(), target.getX()),
                World.wrappedDy(shooter.getY(), target.getY()));
    }

    private record Lock(Entity target, double distance) {}
    private record Threat(Projectile shot, double time) {}

    private static final class BeamPulse extends Projectile {
        private static final double LIFETIME = 0.12;
        private static final BasicStroke GLOW =
                new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        private static final BasicStroke BEAM =
                new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        private static final BasicStroke CORE =
                new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

        private final Entity target;
        private final double dx;
        private final double dy;
        private final Color glowColor;
        private final boolean interception;
        private double age;
        private int frames;

        private BeamPulse(Entity shooter, Entity target, int damage, boolean interception) {
            super(shooter.getX(), shooter.getY(), 0, 0, LIFETIME, damage,
                    WeaponType.POINT_DEFENSE.displayName, true, 0, WeaponType.POINT_DEFENSE.color);
            this.target = target;
            this.interception = interception;
            dx = World.wrappedDx(x, target.getX());
            dy = World.wrappedDy(y, target.getY());
            Color tint = getColor();
            glowColor = new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 70);
        }

        @Override
        public void update(double dt) {
            super.update(dt);
            age += dt;
            frames++;
        }

        @Override
        public boolean collides(Entity other) {
            // GamePanel updates the trace before resolving the pulse's first-frame hit.
            return !interception && isAlive() && frames <= 1 && other == target && target.isAlive();
        }

        @Override
        public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
            if (!isAlive()) return;
            double halfWidth = viewWidth / 2.0;
            double halfHeight = viewHeight / 2.0;
            double sx = halfWidth + World.wrappedDx(cameraX + halfWidth, x);
            double sy = halfHeight + World.wrappedDy(cameraY + halfHeight, y);
            Path2D ray = new Path2D.Double();
            ray.moveTo(sx, sy);
            ray.lineTo(sx + dx * 0.32 - dy * 0.045, sy + dy * 0.32 + dx * 0.045);
            ray.lineTo(sx + dx * 0.68 + dy * 0.035, sy + dy * 0.68 - dx * 0.035);
            ray.lineTo(sx + dx, sy + dy);

            Graphics2D beam = (Graphics2D) g2.create();
            try {
                beam.setComposite(AlphaComposite.SrcOver.derive((float) (1 - age / LIFETIME)));
                beam.setStroke(GLOW);
                beam.setColor(glowColor);
                beam.draw(ray);
                beam.setStroke(BEAM);
                beam.setColor(getColor());
                beam.draw(ray);
                beam.setStroke(CORE);
                beam.setColor(Color.WHITE);
                beam.draw(ray);
                if (interception) {
                    double radius = 4.0 + age * 105.0;
                    beam.setStroke(BEAM);
                    beam.setColor(getColor());
                    beam.draw(new Ellipse2D.Double(sx + dx - radius, sy + dy - radius, 2 * radius, 2 * radius));
                }
            } finally {
                beam.dispose();
            }
        }
    }
}
