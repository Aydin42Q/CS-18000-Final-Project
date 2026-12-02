import java.awt.*;

/**
 * Abstract superclass shared by every moving object in the world: the player,
 * asteroids, enemies and projectiles. It centralises the common spatial state
 * (position, velocity, heading, collision radius), health, and the world-wrapping
 * movement used by all of them. Concrete subclasses implement their own
 * {@link #update(double)} behaviour and {@link #draw(Graphics2D, int, int, int, int)}
 * rendering.
 */
public abstract class Entity {

    // --- Spatial / kinematic state ---
    protected double x;
    protected double y;
    protected double vx;
    protected double vy;
    protected double angle; // radians, 0 = facing up (-Y)

    // --- Collision / combat state ---
    protected double radius; // collision radius in pixels
    protected int health;
    protected boolean alive = true;

    /** Distance from the centre to the nose/muzzle, used as a projectile spawn offset. */
    protected double noseOffset;

    /**
     * @param radius collision radius (px)
     * @param health starting health
     */
    protected Entity(double x, double y, double radius, int health) {
        this.x = x;
        this.y = y;
        this.radius = radius;
        this.health = health;
    }

    /**
     * Advances this entity by one tick. Subclasses implement their own behaviour;
     * most integrate velocity via {@link #applyMovement(double)}.
     */
    public abstract void update(double dt);

    /**
     * Draws this entity. The whole world is rendered in a wrapped space, so each
     * entity converts its world position to a screen position relative to the camera.
     *
     * @param g2         graphics context
     * @param viewWidth  width of the viewport in pixels
     * @param viewHeight height of the viewport in pixels
     * @param cameraX    camera top-left in world coordinates
     * @param cameraY    camera top-left in world coordinates
     */
    public abstract void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY);

    /**
     * Integrates velocity into position with world wrapping. Shared by every entity
     * that moves through the world.
     */
    protected void applyMovement(double dt) {
        x = World.wrapX(x + vx * dt);
        y = World.wrapY(y + vy * dt);
    }

    /**
     * Applies damage; the entity dies (and stops being drawn/updated) at zero health.
     */
    public void takeDamage(int amount) {
        health -= amount;
        if (health <= 0) {
            health = 0;
            alive = false;
        }
    }

    /**
     * True when this entity's collision circle overlaps another's (using wrapped distance).
     */
    public boolean collides(Entity other) {
        return World.wrappedDistance(x, y, other.x, other.y) < radius + other.radius;
    }

    // --- Getters ---
    public double getX() { return x; }
    public double getY() { return y; }
    public double getVx() { return vx; }
    public double getVy() { return vy; }
    public double getAngle() { return angle; }
    public double getRadius() { return radius; }
    public int getHealth() { return health; }
    public boolean isAlive() { return alive; }

    /**
     * World position of the nose/muzzle, the point projectiles spawn from.
     */
    public double getNoseX() {
        return x + Math.sin(angle) * noseOffset;
    }

    public double getNoseY() {
        return y - Math.cos(angle) * noseOffset;
    }
}
