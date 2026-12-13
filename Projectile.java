import java.awt.*;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A weapon projectile or persistent damage effect. Launched shots inherit ship
 * velocity and keep a minimum speed when fired against opposing momentum.
 *
 * <p>Piercing shots record each hit so they can damage several enemies while
 * passing through. Persistent effects may refresh their hit records over time.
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
    private final Color color;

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
        this(x, y, dirX, dirY, shipVx, shipVy, lifetime, damage, weaponName, piercing,
                BASE_SPEED, RADIUS, piercing ? PIERCING_COLOR : COLOR);
    }

    /** Launches a moving shot with weapon-specific muzzle speed and appearance. */
    protected Projectile(double x, double y, double dirX, double dirY,
                         double shipVx, double shipVy, double lifetime, int damage,
                         String weaponName, boolean piercing, double muzzleSpeed,
                         int radius, Color color) {
        this(x, y, dirX * muzzleSpeed + shipVx, dirY * muzzleSpeed + shipVy,
                lifetime, damage, weaponName, piercing, radius, color);

        // Enforce minimum projectile speed (protect against opposing momentum)
        double speed = Math.hypot(vx, vy);
        if (speed < MIN_SPEED) {
            if (speed < 1e-6) {
                vx = dirX * MIN_SPEED;
                vy = dirY * MIN_SPEED;
            } else {
                vx *= MIN_SPEED / speed;
                vy *= MIN_SPEED / speed;
            }
        }
    }

    /** Creates an anchored or drifting effect with its velocity already determined. */
    protected Projectile(double x, double y, double vx, double vy, double lifetime,
                         int damage, String weaponName, boolean piercing, int radius, Color color) {
        super(World.wrapX(x), World.wrapY(y), radius, 1);
        this.vx = vx;
        this.vy = vy;
        this.life = lifetime;
        this.damage = damage;
        this.weaponName = weaponName;
        this.piercing = piercing;
        this.color = color;
    }

    /** True when this bolt passes through targets instead of despawning on the first hit. */
    public boolean isPiercing() { return piercing; }

    /** Whether the projectile also survives impacts with asteroids. */
    public boolean piercesAsteroids() { return false; }

    /** Lets a swept projectile stop at the first asteroid on its path. */
    Asteroid limitSweepAtAsteroid(List<Asteroid> candidates) { return null; }

    /** Radius of impact damage to nearby targets. Zero means a direct hit only. */
    public double getBlastRadius() { return 0; }

    /** True when this (piercing) bolt has already damaged {@code e}. */
    public boolean hasStruck(Entity e) { return struck.contains(e); }

    /** Records {@code e} as damaged by this piercing bolt so it is not hit twice. */
    public void markStruck(Entity e) { struck.add(e); }

    /** Starts a fresh damage tick for a persistent effect. */
    protected void clearStruck() { struck.clear(); }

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

    /** Advances the projectile with access to current targets for in-flight guidance. */
    public void update(double dt, List<? extends Entity> targets) {
        update(dt);
    }

    /** First circle overlap along a wrapped movement step, or infinity on a miss. */
    double sweepEntryFraction(Entity other, double midX, double midY, double stepX, double stepY) {
        double dx = World.wrappedDx(midX, other.getX());
        double dy = World.wrappedDy(midY, other.getY());
        double reach = radius + other.getRadius();
        double lengthSquared = stepX * stepX + stepY * stepY;
        if (lengthSquared == 0) {
            return dx * dx + dy * dy < reach * reach ? 0 : Double.POSITIVE_INFINITY;
        }

        double closest = (dx * stepX + dy * stepY) / lengthSquared;
        double cross = dx * stepY - dy * stepX;
        double halfChordSquared = reach * reach - cross * cross / lengthSquared;
        if (halfChordSquared <= 0) return Double.POSITIVE_INFINITY;

        // Relative to the sweep midpoint, the frame covers fractions -0.5 to 0.5.
        double halfChord = Math.sqrt(halfChordSquared / lengthSquared);
        double entry = closest - halfChord;
        double exit = closest + halfChord;
        if (entry >= 0.5 || exit <= -0.5) return Double.POSITIVE_INFINITY;
        return Math.max(0, entry + 0.5);
    }

    public double getX() { return x; }
    public double getY() { return y; }
    public double getVx() { return vx; }
    public double getVy() { return vy; }
    public int getDamage() { return damage; }
    /** Name of the weapon that spawned this projectile (for per-weapon damage tallies). */
    public String getWeaponName() { return weaponName; }
    Color getColor() { return color; }

    @Override
    public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
        int size = (int) radius;
        // Draw with wrapping so it appears on-screen near edges
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                int sx = (int) (x - cameraX + ox * World.WORLD_WIDTH);
                int sy = (int) (y - cameraY + oy * World.WORLD_HEIGHT);
                if (sx >= -size && sx < viewWidth + size &&
                    sy >= -size && sy < viewHeight + size) {
                    g2.setColor(color);
                    g2.fillOval(sx - size, sy - size, size * 2, size * 2);
                }
            }
        }
    }
}
