import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.util.List;

/** A beam that deals repeated piercing damage during each burst, then recharges. */
public class PhotonBeam extends Weapon {
    private static final double BURST_DURATION = 0.70;
    private static final double COOLDOWN = 0.70;
    private static final double DAMAGE_INTERVAL = 0.20;
    private static final double RANGE = 480.0;
    private static final double CONE_DEGREES = 38.0;
    private static final int MAX_RAYS = 6;

    private BeamEffect active;
    private double burstRemaining;
    private double damageTimer;

    public PhotonBeam() {
        super(WeaponType.PHOTON_BEAM, COOLDOWN, RANGE, CONE_DEGREES);
    }

    @Override
    public boolean isPiercing() { return true; }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
        acquireTarget(shooter, targets);

        if (active != null) {
            if (!firing) {
                startCooldown();
                return List.of();
            }
            if (dt < burstRemaining) {
                burstRemaining -= dt;
                damageTimer -= dt;
                boolean damageTick = damageTimer <= 0;
                if (damageTick) scheduleDamageTick();
                refreshBeam(shooter, damageTick);
                return List.of();
            }
            dt -= burstRemaining;
            startCooldown();
        }

        tickCooldown(dt);
        if (!firing || !isReady()) return List.of();

        active = new BeamEffect(getName(), type.color);
        burstRemaining = BURST_DURATION;
        scheduleDamageTick();
        refreshBeam(shooter, true);
        return List.of(active);
    }

    private void scheduleDamageTick() {
        damageTimer = DAMAGE_INTERVAL * type.cooldownMultAt(rank) * fireRateMultiplier;
    }

    private void refreshBeam(Entity shooter, boolean damageTick) {
        double[] aim = getLockedDirection(shooter);
        double heading = Math.atan2(aim[0], -aim[1]);
        active.refresh(shooter, heading, getTargetingRange(), getSpreadDegrees(),
                getProjectilesPerShot(), getDamage(), damageTick);
    }

    private void startCooldown() {
        stopBeam();
        cooldownTimer = effectiveCooldown();
    }

    @Override
    public void reset() {
        super.reset();
        stopBeam();
    }

    private void stopBeam() {
        if (active != null) active.despawn();
        active = null;
        burstRemaining = 0;
        damageTimer = 0;
    }

    private static final class BeamEffect extends Projectile {
        private static final double HALF_WIDTH = 4.0;
        private static final BasicStroke GLOW_STROKE =
                new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        private static final BasicStroke RAY_STROKE =
                new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        private static final BasicStroke CORE_STROKE =
                new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

        private final Color glow;
        private final Color tint;
        private final double[] startX = new double[MAX_RAYS];
        private final double[] startY = new double[MAX_RAYS];
        private final double[] rayX = new double[MAX_RAYS];
        private final double[] rayY = new double[MAX_RAYS];
        private final double[] rayLengthSquared = new double[MAX_RAYS];
        private int rays;
        private int damage;
        private boolean damageTick;

        private BeamEffect(String name, Color tint) {
            super(0, 0, 0, 0, Double.POSITIVE_INFINITY, 1, name, true, 0, tint);
            this.tint = tint;
            glow = new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 70);
        }

        private void refresh(Entity shooter, double heading, double range, double spreadDegrees,
                             int count, int damage, boolean damageTick) {
            this.damage = damage;
            this.damageTick = damageTick;
            if (damageTick) clearStruck();

            rays = 0;
            double noseX = shooter.getNoseX();
            double noseY = shooter.getNoseY();
            addRay(noseX, noseY, heading, range);
            if (count >= 3) {
                double halfSpread = Math.toRadians(spreadDegrees) / 2.0;
                addRay(noseX, noseY, heading - halfSpread, range);
                addRay(noseX, noseY, heading + halfSpread, range);
            }
            if (count >= 4) {
                addHullRay(shooter, shooter.getAngle() + Math.PI, range * 0.75);
            }
            if (count >= 6) {
                double shipHeading = shooter.getAngle();
                addHullRay(shooter, shipHeading - Math.PI / 2, range * 0.65);
                addHullRay(shooter, shipHeading + Math.PI / 2, range * 0.65);
            }
            setPosition(noseX, noseY);
        }

        private void addHullRay(Entity shooter, double heading, double length) {
            double offset = shooter.getRadius();
            double startX = shooter.getX() + Math.sin(heading) * offset;
            double startY = shooter.getY() - Math.cos(heading) * offset;
            addRay(startX, startY, heading, length);
        }

        private void addRay(double x, double y, double heading, double length) {
            startX[rays] = World.wrapX(x);
            startY[rays] = World.wrapY(y);
            rayX[rays] = Math.sin(heading) * length;
            rayY[rays] = -Math.cos(heading) * length;
            rayLengthSquared[rays] = length * length;
            rays++;
        }

        @Override
        public int getDamage() { return damage; }

        @Override
        public boolean piercesAsteroids() { return true; }

        @Override
        public boolean collides(Entity target) {
            if (!isAlive() || !damageTick) return false;
            double reach = target.getRadius() + HALF_WIDTH;
            for (int i = 0; i < rays; i++) {
                double dx = World.wrappedDx(startX[i], target.getX());
                double dy = World.wrappedDy(startY[i], target.getY());
                double along = (dx * rayX[i] + dy * rayY[i]) / rayLengthSquared[i];
                double nearest = Math.max(0, Math.min(1, along));
                double gapX = dx - nearest * rayX[i];
                double gapY = dy - nearest * rayY[i];
                if (gapX * gapX + gapY * gapY <= reach * reach) return true;
            }
            return false;
        }

        @Override
        public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
            if (!isAlive()) return;
            Graphics2D beam = (Graphics2D) g2.create();
            double halfWidth = viewWidth / 2.0;
            double halfHeight = viewHeight / 2.0;
            Line2D line = new Line2D.Double();
            for (int i = 0; i < rays; i++) {
                double sx = halfWidth + World.wrappedDx(cameraX + halfWidth, startX[i]);
                double sy = halfHeight + World.wrappedDy(cameraY + halfHeight, startY[i]);
                line.setLine(sx, sy, sx + rayX[i], sy + rayY[i]);
                beam.setStroke(GLOW_STROKE);
                beam.setColor(glow);
                beam.draw(line);
                beam.setStroke(RAY_STROKE);
                beam.setColor(tint);
                beam.draw(line);
                beam.setStroke(CORE_STROKE);
                beam.setColor(Color.WHITE);
                beam.draw(line);
            }
            beam.dispose();
        }
    }
}
