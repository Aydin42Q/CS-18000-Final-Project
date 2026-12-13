import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/** A proximity attacker that cuts its engines and shows its blast radius while arming. */
public class Kamikaze extends Enemy {
    private static final double BASE_RADIUS = 11.5;
    private static final int BASE_HEALTH = 20;
    private static final int CONTACT_DAMAGE = 5;
    private static final double BASE_SPEED = 305.0;
    private static final double MAX_APPROACH_SPEED = 375.0;
    private static final double BASE_BLAST_RADIUS = 96.0;
    private static final double MAX_BLAST_RADIUS = 145.0;
    private static final int BASE_BLAST_DAMAGE = 30;
    private static final double FUSE_TIME = 0.9;

    private static final Color HULL = new Color(255, 153, 45);
    private static final Color HULL_FILL = new Color(87, 47, 14, 190);
    private static final Color REACTOR = new Color(255, 223, 153);
    private static final BasicStroke OUTLINE = new BasicStroke(2f);

    private boolean arming;
    private double fuseRemaining;

    public Kamikaze(double x, double y, double scale) {
        this(x, y, EnemyDifficulty.uniform(scale));
    }

    Kamikaze(double x, double y, EnemyDifficulty difficulty) {
        super(x, y, BASE_RADIUS, BASE_HEALTH, difficulty, BASE_SPEED, CONTACT_DAMAGE);
        maxSpeed = Math.min(maxSpeed, MAX_APPROACH_SPEED);
    }

    @Override
    public void update(double dt) {
        if (!arming && World.wrappedDistance(x, y, targetX, targetY) <= getBlastRadius() * 0.8) {
            arming = true;
            fuseRemaining = FUSE_TIME;
        }
        if (arming) {
            double braking = Math.exp(-7.5 * dt);
            vx *= braking;
            vy *= braking;
            fuseRemaining = Math.max(0.0, fuseRemaining - dt);
        } else {
            double[] lead = predictedTarget(0.16);
            faceToward(lead[0], lead[1], 7.0, dt);
            double response = 1.0 - Math.exp(-4.2 * dt);
            vx += (Math.sin(angle) * maxSpeed - vx) * response;
            vy += (-Math.cos(angle) * maxSpeed - vy) * response;
        }
        applyMovement(dt);
    }

    public boolean isReadyToDetonate() {
        return isAlive() && arming && fuseRemaining <= 0.0;
    }

    public double getBlastRadius() {
        return Math.min(BASE_BLAST_RADIUS * Math.sqrt(difficulty.damage()), MAX_BLAST_RADIUS);
    }

    public int getBlastDamage() {
        return scaledDamage(BASE_BLAST_DAMAGE);
    }

    @Override
    protected void drawForSector(Graphics2D g2, int viewWidth, int viewHeight,
                                 int cameraX, int cameraY, HullStyle style) {
        double halfWidth = viewWidth / 2.0;
        double halfHeight = viewHeight / 2.0;
        double sx = halfWidth + World.wrappedDx(cameraX + halfWidth, x);
        double sy = halfHeight + World.wrappedDy(cameraY + halfHeight, y);
        double margin = style.drawMargin(arming ? getBlastRadius() : radius * 1.25, radius);
        if (sx < -margin || sx > viewWidth + margin || sy < -margin || sy > viewHeight + margin) return;

        Graphics2D g = (Graphics2D) g2.create();
        g.translate(sx, sy);
        g.setStroke(OUTLINE);
        if (arming) {
            drawFuse(g);
        }

        g.rotate(angle);
        double r = radius;
        Path2D hull = new Path2D.Double();
        hull.moveTo(0, -r * 1.15);
        hull.lineTo(r, 0);
        hull.lineTo(r * 0.52, r * 0.86);
        hull.lineTo(-r * 0.52, r * 0.86);
        hull.lineTo(-r, 0);
        hull.closePath();
        style.drawHull(g, hull, radius, HULL_FILL, HULL);
        double core = r * (arming ? 0.46 : 0.26);
        g.setColor(arming ? REACTOR : HULL);
        g.fill(new Ellipse2D.Double(-core, -core, core * 2.0, core * 2.0));
        g.dispose();
    }

    private void drawFuse(Graphics2D g) {
        double r = getBlastRadius();
        double progress = 1.0 - fuseRemaining / FUSE_TIME;
        Ellipse2D zone = new Ellipse2D.Double(-r, -r, r * 2.0, r * 2.0);
        g.setColor(new Color(255, 153, 45, (int) (20 + 38 * progress)));
        g.fill(zone);
        g.setColor(HULL);
        g.draw(zone);

        g.setColor(REACTOR);
        double fuseRadius = r * 0.94;
        g.draw(new Arc2D.Double(-fuseRadius, -fuseRadius, fuseRadius * 2.0, fuseRadius * 2.0,
                90.0, -360.0 * progress, Arc2D.OPEN));
    }
}
