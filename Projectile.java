import java.awt.*;

/**
 * A weapon projectile. Extends {@link Entity} for shared spatial state and world
 * wrapping. Inherits ship velocity per SPEC and protects a minimum muzzle speed so
 * opposing momentum cannot stall it.
 */
public class Projectile extends Entity {

    public static final double BASE_SPEED = 520.0;   // muzzle speed px/s
    public static final double MIN_SPEED = 200.0;    // protected minimum speed
    public static final int RADIUS = 3;
    private static final Color COLOR = new Color(255, 80, 220); // neon magenta

    private double life; // seconds remaining
    private final int damage; // damage dealt on hit

    /**
     * @param dirX, dirY unit firing direction (shooter heading)
     * @param shipVx, shipVy shooter velocity to inherit
     * @param lifetime seconds before the projectile despawns
     */
    public Projectile(double x, double y, double dirX, double dirY,
                      double shipVx, double shipVy, double lifetime, int damage) {
        super(x, y, RADIUS, 1);
        this.life = lifetime;
        this.damage = damage;

        double projVx = dirX * BASE_SPEED + shipVx;
        double projVy = dirY * BASE_SPEED + shipVy;

        // Enforce minimum projectile speed (protect against opposing momentum)
        double speed = Math.hypot(projVx, projVy);
        if (speed < MIN_SPEED) {
            if (speed < 1e-6) {
                projVx = dirX * MIN_SPEED;
                projVy = dirY * MIN_SPEED;
            } else {
                projVx = projVx / speed * MIN_SPEED;
                projVy = projVy / speed * MIN_SPEED;
            }
        }

        this.vx = projVx;
        this.vy = projVy;
    }

    /**
     * Advances the projectile; marks it dead when its life expires.
     */
    @Override
    public void update(double dt) {
        applyMovement(dt);
        life -= dt;
        if (life <= 0) {
            alive = false;
        }
    }

    public double getX() { return x; }
    public double getY() { return y; }
    public double getVx() { return vx; }
    public double getVy() { return vy; }
    public int getDamage() { return damage; }

    @Override
    public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
        // Draw with wrapping so it appears on-screen near edges
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                int sx = (int) (x - cameraX + ox * World.WORLD_WIDTH);
                int sy = (int) (y - cameraY + oy * World.WORLD_HEIGHT);
                if (sx >= -RADIUS && sx < viewWidth + RADIUS &&
                    sy >= -RADIUS && sy < viewHeight + RADIUS) {
                    g2.setColor(COLOR);
                    g2.fillOval(sx - RADIUS, sy - RADIUS, RADIUS * 2, RADIUS * 2);
                }
            }
        }
    }
}
