import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.util.List;

/** A ship-aimed piercing beam that intensifies on a sustained burst. */
public class PhotonBeam extends Weapon {
    private static final double BURST_DURATION = 0.70;
    private static final double EXTENDED_BURST_DURATION = 1.05;
    private static final double COOLDOWN = 0.70;
    private static final double DAMAGE_INTERVAL = 0.20;
    private static final double RANGE = 480.0;
    private static final double FOCUS_START = 0.36;
    private static final double BASE_HALF_WIDTH = 4.0;
    private static final double WIDE_HALF_WIDTH = 8.0;
    private static final double FOCUS_WIDTH_BONUS = 5.0;
    private static final double FOCUS_DAMAGE_BONUS = 0.85;
    private static final double MAX_RANK_FOCUS_BONUS = 1.45;

    private BeamEffect active;
    private double burstDuration;
    private double burstRemaining;
    private double damageTimer;

    public PhotonBeam() {
        super(WeaponType.PHOTON_BEAM, COOLDOWN, RANGE, 0.0);
    }

    @Override
    public boolean isPiercing() { return true; }

    @Override
    public List<Projectile> update(double dt, boolean firing, Entity shooter,
                                   List<? extends Entity> targets) {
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
        burstDuration = rank >= 5 ? EXTENDED_BURST_DURATION : BURST_DURATION;
        burstRemaining = burstDuration;
        scheduleDamageTick();
        refreshBeam(shooter, true);
        return List.of(active);
    }

    private void scheduleDamageTick() {
        damageTimer = DAMAGE_INTERVAL * type.cooldownMultAt(rank) * fireRateMultiplier;
    }

    private void refreshBeam(Entity shooter, boolean damageTick) {
        double elapsed = burstDuration - burstRemaining;
        double focus = Math.clamp((elapsed - FOCUS_START) / (burstDuration - FOCUS_START), 0.0, 1.0);
        double focusBonus = rank >= 8 ? MAX_RANK_FOCUS_BONUS : FOCUS_DAMAGE_BONUS;
        int damage = (int) Math.round(getDamage() * (1.0 + focusBonus * focus));
        double width = rank >= 3 ? WIDE_HALF_WIDTH : BASE_HALF_WIDTH;
        active.refresh(shooter, getTargetingRange(), width + FOCUS_WIDTH_BONUS * focus,
                damage, focus, damageTick);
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
        private static final BasicStroke CORE_STROKE =
                new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

        private final Color glow;
        private final Color tint;
        private double dirX;
        private double dirY;
        private double range;
        private int damage;
        private double halfWidth;
        private double focus;
        private boolean damageTick;

        private BeamEffect(String name, Color tint) {
            super(0, 0, 0, 0, Double.POSITIVE_INFINITY, 1, name, true, 0, tint);
            this.tint = tint;
            glow = new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 70);
        }

        private void refresh(Entity shooter, double range, double halfWidth,
                             int damage, double focus, boolean damageTick) {
            dirX = Math.sin(shooter.getAngle());
            dirY = -Math.cos(shooter.getAngle());
            setPosition(shooter.getNoseX(), shooter.getNoseY());
            this.range = range;
            this.halfWidth = halfWidth;
            this.damage = damage;
            this.damageTick = damageTick;
            this.focus = focus;
            if (damageTick) clearStruck();
        }

        @Override
        public int getDamage() { return damage; }

        @Override
        public boolean piercesAsteroids() { return true; }

        @Override
        public boolean collides(Entity target) {
            if (!isAlive() || !damageTick) return false;
            double dx = World.wrappedDx(x, target.getX());
            double dy = World.wrappedDy(y, target.getY());
            double along = Math.clamp(dx * dirX + dy * dirY, 0.0, range);
            double gapX = dx - along * dirX;
            double gapY = dy - along * dirY;
            double reach = target.getRadius() + halfWidth;
            return gapX * gapX + gapY * gapY <= reach * reach;
        }

        @Override
        public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
            if (!isAlive()) return;
            Graphics2D beam = (Graphics2D) g2.create();
            beam.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            beam.setComposite(AlphaComposite.SrcOver.derive((float) (0.75 + 0.25 * focus)));
            BasicStroke glowStroke = new BasicStroke((float) (2.0 * halfWidth),
                    BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
            BasicStroke rayStroke = new BasicStroke((float) (3.0 + 5.0 * focus),
                    BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
            double viewHalfWidth = viewWidth / 2.0;
            double viewHalfHeight = viewHeight / 2.0;
            double sx = viewHalfWidth + World.wrappedDx(cameraX + viewHalfWidth, x);
            double sy = viewHalfHeight + World.wrappedDy(cameraY + viewHalfHeight, y);
            Line2D line = new Line2D.Double(sx, sy, sx + dirX * range, sy + dirY * range);
            beam.setStroke(glowStroke);
            beam.setColor(glow);
            beam.draw(line);
            beam.setStroke(rayStroke);
            beam.setColor(tint);
            beam.draw(line);
            beam.setStroke(CORE_STROKE);
            beam.setColor(Color.WHITE);
            beam.draw(line);
            beam.dispose();
        }
    }
}
