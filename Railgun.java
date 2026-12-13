import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.List;

/** High-speed bolts that pierce enemies and gain wider coverage at higher ranks. */
public class Railgun extends Weapon {
    private static final double BOLT_SPEED = 1250.0;
    private static final double BOLT_LIFETIME = 0.85;

    public Railgun() {
        super(WeaponType.RAILGUN, 1.20, 790.0, 28.0);
    }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        acquireTarget(shooter, targets);
        if (!canFire(dt, firing)) return List.of();

        double[] center = getLockedDirection(shooter);
        int count = getProjectilesPerShot();
        int damage = getDamage();
        int radius = rank >= 8 ? 11 : 4;
        List<Projectile> volley = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            volley.add(new RailBolt(shooter, getVolleyDirection(center, i),
                    damage, rank >= 3, radius));
        }
        return volley;
    }

    @Override
    public boolean isPiercing() { return true; }

    private static final class RailBolt extends Projectile {
        private final boolean throughAsteroids;
        private double sweepMidX;
        private double sweepMidY;
        private double sweepDx;
        private double sweepDy;
        private double asteroidImpactFraction = Double.POSITIVE_INFINITY;

        RailBolt(Entity shooter, double[] direction, int damage, boolean throughAsteroids, int radius) {
            super(shooter.getNoseX(), shooter.getNoseY(), direction[0], direction[1],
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
            double dx = World.wrappedDx(sweepMidX, other.getX());
            double dy = World.wrappedDy(sweepMidY, other.getY());
            double reach = radius + other.getRadius();
            double lengthSquared = sweepDx * sweepDx + sweepDy * sweepDy;
            if (lengthSquared == 0) {
                return dx * dx + dy * dy < reach * reach ? 0 : Double.POSITIVE_INFINITY;
            }

            double closest = (dx * sweepDx + dy * sweepDy) / lengthSquared;
            double cross = dx * sweepDy - dy * sweepDx;
            double halfChordSquared = reach * reach - cross * cross / lengthSquared;
            if (halfChordSquared <= 0) return Double.POSITIVE_INFINITY;

            // Relative to the sweep midpoint, the frame covers fractions -0.5 to 0.5.
            double halfChord = Math.sqrt(halfChordSquared / lengthSquared);
            double entry = closest - halfChord;
            double exit = closest + halfChord;
            if (entry >= 0.5 || exit <= -0.5) return Double.POSITIVE_INFINITY;
            return Math.max(0, entry + 0.5);
        }

        @Override
        public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
            double trailLength = 18 + radius;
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
                        graphics.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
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
