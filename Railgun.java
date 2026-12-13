import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.List;

/** Long-range precision weapon that favors high-health targets with heavy piercing shots. */
public class Railgun extends Weapon {
    private static final double COOLDOWN = 2.5;
    private static final double BOLT_SPEED = 1370.0;
    private static final double BOLT_LIFETIME = 0.92;
    private static final double RAIL_SPACING = 16.0;

    public Railgun() {
        super(WeaponType.RAILGUN, COOLDOWN, 895.0, 360.0);
    }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        acquireTarget(shooter, targets);
        if (!canFire(dt, firing)) return List.of();

        double[] direction = aimRail(shooter);
        int count = getProjectilesPerShot();
        int damage = getDamage();
        int radius = rank >= 8 ? 11 : 4;
        List<Projectile> volley = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            double offset = (i - (count - 1) * 0.5) * RAIL_SPACING;
            volley.add(new RailBolt(shooter, direction, offset, damage, rank >= 3, radius));
        }
        return volley;
    }

    @Override
    public boolean isPiercing() { return true; }

    @Override
    protected int targetPriority(Entity target) { return target.getHealth(); }

    @Override
    protected boolean canLockOn(Entity shooter, Entity target) {
        return interceptTime(shooter, target) < BOLT_LIFETIME;
    }

    private double[] aimRail(Entity shooter) {
        Entity target = getLockedTarget();
        if (target == null) return getLockedDirection(shooter);

        double time = interceptTime(shooter, target);
        double offsetX = World.wrappedDx(shooter.getNoseX(), target.getX())
                + (target.getVx() - shooter.getVx()) * time;
        double offsetY = World.wrappedDy(shooter.getNoseY(), target.getY())
                + (target.getVy() - shooter.getVy()) * time;
        double distance = Math.hypot(offsetX, offsetY);
        if (distance <= 1e-6) return getLockedDirection(shooter);
        return new double[]{offsetX / distance, offsetY / distance};
    }

    private static double interceptTime(Entity shooter, Entity target) {
        double dx = World.wrappedDx(shooter.getNoseX(), target.getX());
        double dy = World.wrappedDy(shooter.getNoseY(), target.getY());
        double distanceSquared = dx * dx + dy * dy;
        if (distanceSquared == 0) return 0;

        double relativeVx = target.getVx() - shooter.getVx();
        double relativeVy = target.getVy() - shooter.getVy();
        double speedDifference = relativeVx * relativeVx + relativeVy * relativeVy
                - BOLT_SPEED * BOLT_SPEED;
        double closingTerm = dx * relativeVx + dy * relativeVy;
        // Solve for when the rail can reach a moving target after inheriting ship velocity.
        double discriminant = closingTerm * closingTerm - speedDifference * distanceSquared;
        if (discriminant < 0) return Double.POSITIVE_INFINITY;
        double divisor = Math.sqrt(discriminant) - closingTerm;
        return divisor > 0 ? distanceSquared / divisor : Double.POSITIVE_INFINITY;
    }

    private static final class RailBolt extends Projectile {
        private static final double TRAIL_LENGTH = 48.0;
        private static final BasicStroke TRAIL_CORE = new BasicStroke(2f, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND);

        private final boolean throughAsteroids;
        private double sweepMidX;
        private double sweepMidY;
        private double sweepDx;
        private double sweepDy;
        private double asteroidImpactFraction = Double.POSITIVE_INFINITY;

        RailBolt(Entity shooter, double[] direction, double offset,
                 int damage, boolean throughAsteroids, int radius) {
            super(shooter.getNoseX() - direction[1] * offset,
                    shooter.getNoseY() + direction[0] * offset, direction[0], direction[1],
                    shooter.getVx(), shooter.getVy(), BOLT_LIFETIME, damage,
                    WeaponType.RAILGUN.displayName, true, BOLT_SPEED, radius, WeaponType.RAILGUN.color);
            this.throughAsteroids = throughAsteroids;
            sweepMidX = x;
            sweepMidY = y;
        }

        @Override
        public boolean piercesAsteroids() { return throughAsteroids; }

        @Override
        public void update(double dt) {
            asteroidImpactFraction = Double.POSITIVE_INFINITY;
            sweepDx = vx * dt;
            sweepDy = vy * dt;
            sweepMidX = x + 0.5 * sweepDx;
            sweepMidY = y + 0.5 * sweepDy;
            super.update(dt);
        }

        @Override
        public boolean collides(Entity other) {
            return entryFraction(other) < asteroidImpactFraction;
        }

        @Override
        Asteroid limitSweepAtAsteroid(List<Asteroid> candidates) {
            asteroidImpactFraction = Double.POSITIVE_INFINITY;
            if (throughAsteroids) return null;

            Asteroid blocker = null;
            for (Asteroid asteroid : candidates) {
                if (!asteroid.isAlive()) continue;
                double entry = entryFraction(asteroid);
                if (entry < asteroidImpactFraction) {
                    asteroidImpactFraction = entry;
                    blocker = asteroid;
                }
            }
            return blocker;
        }

        /** First overlap along this frame's swept path, measured from the start. */
        private double entryFraction(Entity other) {
            return sweepEntryFraction(other, sweepMidX, sweepMidY, sweepDx, sweepDy);
        }

        @Override
        public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
            double trailLength = TRAIL_LENGTH + radius;
            double speed = Math.hypot(vx, vy);
            double trailX = trailLength * vx / speed;
            double trailY = trailLength * vy / speed;
            double margin = trailLength + radius;
            Graphics2D graphics = (Graphics2D) g2.create();
            try {
                for (int ox = -1; ox <= 1; ox++) {
                    for (int oy = -1; oy <= 1; oy++) {
                        double sx = x - cameraX + ox * World.WORLD_WIDTH;
                        double sy = y - cameraY + oy * World.WORLD_HEIGHT;
                        if (sx < -margin || sx > viewWidth + margin
                                || sy < -margin || sy > viewHeight + margin) continue;

                        Line2D trail = new Line2D.Double(sx, sy, sx - trailX, sy - trailY);
                        graphics.setStroke(new BasicStroke((float) radius, BasicStroke.CAP_ROUND,
                                BasicStroke.JOIN_ROUND));
                        graphics.setColor(getColor());
                        graphics.draw(trail);
                        graphics.setStroke(TRAIL_CORE);
                        graphics.setColor(Color.WHITE);
                        graphics.draw(trail);
                    }
                }
            } finally {
                graphics.dispose();
            }
        }
    }
}
