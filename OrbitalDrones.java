import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Defensive drones that orbit the ship and damage enemies on contact. */
public class OrbitalDrones extends Weapon {
    private static final double HIT_INTERVAL = 0.20;
    private static final double ORBIT_RADIUS = 54.0;
    private static final double OUTER_OFFSET = 34.0;
    private static final double ORBIT_SPEED = 2.8;

    private final List<Drone> drones = new ArrayList<>();
    private double orbitAngle;

    public OrbitalDrones() {
        super(WeaponType.ORBITAL_DRONES, HIT_INTERVAL, ORBIT_RADIUS, 0);
    }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        if (drones.isEmpty() && !firing) return List.of();

        List<Projectile> spawned = List.of();
        int count = getProjectilesPerShot();
        if (firing && drones.size() < count) {
            spawned = new ArrayList<>(count - drones.size());
            while (drones.size() < count) {
                Drone drone = new Drone(getName(), type.color);
                drones.add(drone);
                spawned.add(drone);
            }
        }

        orbitAngle = normalizeAngle(orbitAngle + ORBIT_SPEED * dt);
        int outerCount = rank >= 8 ? 2 : rank >= 5 ? 1 : 0;
        int innerCount = count - outerCount;
        double innerRadius = getTargetingRange();
        double hitInterval = effectiveCooldown();
        int damage = getDamage();
        for (int i = 0; i < drones.size(); i++) {
            boolean outer = i >= innerCount;
            double heading;
            double orbitRadius;
            if (outer) {
                heading = -orbitAngle + Math.PI / 3 + 2 * Math.PI * (i - innerCount) / outerCount;
                orbitRadius = innerRadius + OUTER_OFFSET;
            } else {
                heading = orbitAngle + 2 * Math.PI * i / innerCount;
                orbitRadius = innerRadius;
            }
            drones.get(i).refresh(dt, shooter, heading, orbitRadius, outer, firing, damage, hitInterval);
        }
        return spawned;
    }

    @Override
    public void reset() {
        super.reset();
        for (Drone drone : drones) drone.despawn();
        drones.clear();
        orbitAngle = 0;
    }

    private static final class Drone extends Projectile {
        private static final int CONTACT_RADIUS = 10;
        private static final BasicStroke GLOW_STROKE = new BasicStroke(4f);
        private static final BasicStroke HULL_STROKE = new BasicStroke(1.5f);

        private final Map<Entity, Double> nextHitAt = new HashMap<>();
        private final Color tint;
        private final Color glow;
        private final Path2D hull = new Path2D.Double();
        private double elapsed;
        private double hitInterval;
        private boolean firing;
        private int damage;

        private Drone(String name, Color tint) {
            super(0, 0, 0, 0, Double.POSITIVE_INFINITY, 1, name, true, CONTACT_RADIUS, tint);
            this.tint = tint;
            glow = new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 65);
            hull.moveTo(0, -10);
            hull.lineTo(8, 4);
            hull.lineTo(3, 2);
            hull.lineTo(0, 6);
            hull.lineTo(-3, 2);
            hull.lineTo(-8, 4);
            hull.closePath();
        }

        private void refresh(double dt, Entity shooter, double heading, double orbitRadius,
                             boolean outer, boolean firing, int damage, double hitInterval) {
            this.firing = firing;
            this.damage = damage;
            this.hitInterval = hitInterval;
            elapsed += dt;
            if (!nextHitAt.isEmpty()) nextHitAt.values().removeIf(next -> next <= elapsed);

            setPosition(shooter.getX() + Math.sin(heading) * orbitRadius,
                    shooter.getY() - Math.cos(heading) * orbitRadius);
            angle = heading + (outer ? -Math.PI / 2 : Math.PI / 2);
        }

        @Override
        public boolean collides(Entity target) { return firing && super.collides(target); }

        @Override
        public int getDamage() { return damage; }

        @Override
        public boolean piercesAsteroids() { return true; }

        @Override
        public boolean hasStruck(Entity target) { return nextHitAt.containsKey(target); }

        @Override
        public void markStruck(Entity target) { nextHitAt.put(target, elapsed + hitInterval); }

        @Override
        public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
            if (!firing || !isAlive()) return;
            double halfWidth = viewWidth / 2.0;
            double halfHeight = viewHeight / 2.0;
            double sx = halfWidth + World.wrappedDx(cameraX + halfWidth, x);
            double sy = halfHeight + World.wrappedDy(cameraY + halfHeight, y);
            if (sx < -CONTACT_RADIUS || sx > viewWidth + CONTACT_RADIUS
                    || sy < -CONTACT_RADIUS || sy > viewHeight + CONTACT_RADIUS) return;

            Graphics2D drone = (Graphics2D) g2.create();
            drone.translate(sx, sy);
            drone.rotate(angle);
            drone.setStroke(GLOW_STROKE);
            drone.setColor(glow);
            drone.draw(hull);
            drone.setStroke(HULL_STROKE);
            drone.setColor(tint);
            drone.draw(hull);
            drone.setColor(Color.WHITE);
            drone.fillOval(-2, -4, 4, 4);
            drone.dispose();
        }
    }
}
