import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.util.Comparator;
import java.util.List;

/** Short-range beam pulses that lock onto nearby enemies in any direction. */
public class PointDefense extends Weapon {
    private static final double COOLDOWN = 0.40;
    private static final double RANGE = 165.0;
    private static final double CLOSE_DAMAGE_MULTIPLIER = 1.5;

    public PointDefense() {
        super(WeaponType.POINT_DEFENSE, COOLDOWN, RANGE, 360.0);
    }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        boolean hasTarget = acquireTarget(shooter, targets);
        if (!canFire(dt, firing && hasTarget)) return List.of();

        double range = getTargetingRange();
        int damage = getDamage();
        return targets.stream()
                .filter(target -> target != null && target.isAlive())
                .distinct()
                .map(target -> new Lock(target, distance(shooter, target)))
                .filter(lock -> lock.distance() <= range)
                .sorted(Comparator.comparingDouble(Lock::distance))
                .limit(getProjectilesPerShot())
                .<Projectile>map(lock -> new BeamPulse(shooter, lock.target(),
                        rank >= 5 && lock.distance() <= range / 2
                                ? (int) Math.round(damage * CLOSE_DAMAGE_MULTIPLIER) : damage))
                .toList();
    }

    private static double distance(Entity shooter, Entity target) {
        return Math.hypot(World.wrappedDx(shooter.getX(), target.getX()),
                World.wrappedDy(shooter.getY(), target.getY()));
    }

    private record Lock(Entity target, double distance) {}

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
        private double age;
        private int frames;

        private BeamPulse(Entity shooter, Entity target, int damage) {
            super(shooter.getX(), shooter.getY(), 0, 0, LIFETIME, damage,
                    WeaponType.POINT_DEFENSE.displayName, true, 0, WeaponType.POINT_DEFENSE.color);
            this.target = target;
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
            return isAlive() && frames <= 1 && other == target && target.isAlive();
        }

        @Override
        public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
            if (!isAlive()) return;
            double halfWidth = viewWidth / 2.0;
            double halfHeight = viewHeight / 2.0;
            double sx = halfWidth + World.wrappedDx(cameraX + halfWidth, x);
            double sy = halfHeight + World.wrappedDy(cameraY + halfHeight, y);
            Line2D ray = new Line2D.Double(sx, sy, sx + dx, sy + dy);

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
            } finally {
                beam.dispose();
            }
        }
    }
}
