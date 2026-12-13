import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Defensive blades that sweep faster as the ship picks up speed. */
public class OrbitalDrones extends Weapon {
    private static final double HIT_INTERVAL = 0.20;
    private static final double ORBIT_RADIUS = 54.0;
    private static final double OUTER_OFFSET = 34.0;
    private static final double ORBIT_SPEED = 2.8;
    private static final double SPEED_FOR_FULL_BOOST = 300.0;
    private static final double MAX_ORBIT_BOOST = 0.7;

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
        boolean forming = drones.size() != count;
        if (firing && drones.size() < count) {
            spawned = new ArrayList<>(count - drones.size());
            while (drones.size() < count) {
                Drone drone = new Drone(getName(), type.color);
                drones.add(drone);
                spawned.add(drone);
            }
        }

        double speed = Math.hypot(shooter.getVx(), shooter.getVy());
        double momentum = Math.min(1.0, speed / SPEED_FOR_FULL_BOOST);
        orbitAngle = normalizeAngle(orbitAngle + ORBIT_SPEED * (1.0 + MAX_ORBIT_BOOST * momentum) * dt);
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
            Drone drone = drones.get(i);
            drone.refresh(dt, shooter, heading, orbitRadius, outer, firing, damage, hitInterval, forming);
            drone.guideVisible = i == 0 || i == innerCount;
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
        private static final BasicStroke GUIDE_STROKE = new BasicStroke(1f);

        private final Map<Entity, Double> nextHitAt = new HashMap<>();
        private final Color tint;
        private final Color glow;
        private final Color guideTint;
        private final Path2D hull = new Path2D.Double();
        private double elapsed;
        private double hitInterval;
        private boolean firing;
        private int damage;
        private double midX;
        private double midY;
        private double stepX;
        private double stepY;
        private double orbitX;
        private double orbitY;
        private double orbitRadius;
        private double heading;
        private boolean outer;
        private boolean guideVisible;

        private Drone(String name, Color tint) {
            super(0, 0, 0, 0, Double.POSITIVE_INFINITY, 1, name, true, CONTACT_RADIUS, tint);
            this.tint = tint;
            glow = new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 65);
            guideTint = new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 45);
            hull.moveTo(0, -10);
            hull.lineTo(8, 4);
            hull.lineTo(3, 2);
            hull.lineTo(0, 6);
            hull.lineTo(-3, 2);
            hull.lineTo(-8, 4);
            hull.closePath();
        }

        private void refresh(double dt, Entity shooter, double heading, double orbitRadius,
                             boolean outer, boolean firing, int damage, double hitInterval, boolean forming) {
            boolean sweep = this.firing && firing && !forming && dt > 0.0;
            double previousX = x;
            double previousY = y;
            this.firing = firing;
            this.damage = damage;
            this.hitInterval = hitInterval;
            this.heading = heading;
            this.orbitRadius = orbitRadius;
            this.outer = outer;
            orbitX = shooter.getX();
            orbitY = shooter.getY();
            elapsed += dt;
            if (!nextHitAt.isEmpty()) nextHitAt.values().removeIf(next -> next <= elapsed);

            setPosition(orbitX + Math.sin(heading) * orbitRadius,
                    orbitY - Math.cos(heading) * orbitRadius);
            angle = heading + (outer ? -Math.PI / 2 : Math.PI / 2);
            stepX = sweep ? World.wrappedDx(previousX, x) : 0.0;
            stepY = sweep ? World.wrappedDy(previousY, y) : 0.0;
            midX = x - stepX * 0.5;
            midY = y - stepY * 0.5;
        }

        @Override
        public boolean collides(Entity target) {
            return firing && isAlive() && Double.isFinite(sweepEntryFraction(target, midX, midY, stepX, stepY));
        }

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
            double orbitScreenX = halfWidth + World.wrappedDx(cameraX + halfWidth, orbitX);
            double orbitScreenY = halfHeight + World.wrappedDy(cameraY + halfHeight, orbitY);
            double extent = orbitRadius + CONTACT_RADIUS;
            if (orbitScreenX < -extent || orbitScreenX > viewWidth + extent
                    || orbitScreenY < -extent || orbitScreenY > viewHeight + extent) return;
            Graphics2D drone = (Graphics2D) g2.create();
            drone.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            drawOrbit(drone, orbitScreenX, orbitScreenY);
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

        private void drawOrbit(Graphics2D g, double centerX, double centerY) {
            double left = centerX - orbitRadius;
            double top = centerY - orbitRadius;
            double diameter = orbitRadius * 2;
            if (guideVisible) {
                g.setColor(guideTint);
                g.setStroke(GUIDE_STROKE);
                g.draw(new Ellipse2D.Double(left, top, diameter, diameter));
            }

            double arcStart = 90.0 - Math.toDegrees(heading);
            double arcLength = outer ? -32.0 : 32.0;
            g.setColor(glow);
            g.setStroke(GLOW_STROKE);
            g.draw(new Arc2D.Double(left, top, diameter, diameter, arcStart, arcLength, Arc2D.OPEN));
        }
    }
}
