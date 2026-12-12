import java.awt.*;
import java.util.HashSet;
import java.util.Set;

/**
 * A weapon projectile. Extends {@link Entity} for shared spatial state and world
 * wrapping. Inherits ship velocity per SPEC and protects a minimum muzzle speed so
 * opposing momentum cannot stall it.
 *
 * <p>Piercing: a rank-5 milestone weapon fires bolts that pass <em>through</em>
 * enemies, damaging each only once. A piercing projectile therefore never despawns on
 * the first hit; the {@link GamePanel} consults {@link #isPiercing()} /
 * {@link #hasStruck(Entity)} and records each entity in {@link #struck} so a single
 * bolt cannot repeatedly damage the same target across overlapping frames.
 */
public class Projectile extends Entity {

    public static final double BASE_SPEED = 520.0;   // muzzle speed px/s
    public static final double MIN_SPEED = 200.0;    // protected minimum speed
    public static final int RADIUS = 3;
    private static final Color COLOR = new Color(255, 80, 220); // neon magenta
    private static final Color PIERCING_COLOR = new Color(120, 220, 255); // cyan, rank-5+

    private double life; // seconds remaining
    private final int damage; // damage dealt on hit
    private final String weaponName; // originating weapon, for run-stat attribution

    /** When true the bolt survives impacts (piercing) instead of despawning. */
    private final boolean piercing;
    /** Entities this piercing bolt has already damaged this life (so it hits each once). */
    private final Set<Entity> struck = new HashSet<>();

    /**
     * Backwards-compatible constructor with no weapon attribution. The
     * weapon name defaults to {@link RunStats#UNKNOWN_WEAPON}.
     */
    public Projectile(double x, double y, double dirX, double dirY,
                      double shipVx, double shipVy, double lifetime, int damage) {
        this(x, y, dirX, dirY, shipVx, shipVy, lifetime, damage, RunStats.UNKNOWN_WEAPON, false);
    }

    /**
     * @param dirX, dirY unit firing direction (shooter heading)
     * @param shipVx, shipVy shooter velocity to inherit
     * @param lifetime seconds before the projectile despawns
     * @param weaponName name of the originating weapon, so the death screen can
     *                   bucket damage per weapon (SPEC §7 / §3 run statistics)
     */
    public Projectile(double x, double y, double dirX, double dirY,
                      double shipVx, double shipVy, double lifetime, int damage,
                      String weaponName) {
        this(x, y, dirX, dirY, shipVx, shipVy, lifetime, damage, weaponName, false);
    }

    /**
     * Full constructor including the piercing flag (rank-5+ Pulse Cannon bolts).
     */
    public Projectile(double x, double y, double dirX, double dirY,
                      double shipVx, double shipVy, double lifetime, int damage,
                      String weaponName, boolean piercing) {
        super(x, y, RADIUS, 1);
        this.life = lifetime;
        this.damage = damage;
        this.weaponName = weaponName;
        this.piercing = piercing;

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

    /** True when this bolt passes through targets instead of despawning on the first hit. */
    public boolean isPiercing() { return piercing; }

    /** True when this (piercing) bolt has already damaged {@code e}. */
    public boolean hasStruck(Entity e) { return struck.contains(e); }

    /** Records {@code e} as damaged by this piercing bolt so it is not hit twice. */
    public void markStruck(Entity e) { struck.add(e); }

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
    /** Name of the weapon that spawned this projectile (for per-weapon damage tallies). */
    public String getWeaponName() { return weaponName; }

    @Override
    public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
        // Draw with wrapping so it appears on-screen near edges
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                int sx = (int) (x - cameraX + ox * World.WORLD_WIDTH);
                int sy = (int) (y - cameraY + oy * World.WORLD_HEIGHT);
                if (sx >= -RADIUS && sx < viewWidth + RADIUS &&
                    sy >= -RADIUS && sy < viewHeight + RADIUS) {
                    g2.setColor(piercing ? PIERCING_COLOR : COLOR);
                    g2.fillOval(sx - RADIUS, sy - RADIUS, RADIUS * 2, RADIUS * 2);
                }
            }
        }
    }
}
