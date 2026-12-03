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

    /**
     * Mass used when resolving physical collisions (arbitrary units). Heavier
     * entities are deflected less by an impact; defaults to 1.0.
     */
    protected double mass = 1.0;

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
     * Removes this entity from the world immediately (e.g. a projectile that has
     * collided). Independent of health.
     */
    public void despawn() {
        alive = false;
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

    /**
     * Sets the world position (wrapping it into bounds). Used by collision
     * resolution to separate overlapping entities.
     */
    public void setPosition(double nx, double ny) {
        this.x = World.wrapX(nx);
        this.y = World.wrapY(ny);
    }

    /**
     * Resolves a physical collision with {@code other} using an impulse along
     * the (wrapped) line of centres, so the pair bounces off each other based
     * on their momenta (mass × velocity). Both entities are pushed apart to
     * remove any positional overlap, distributed by inverse mass. No damage is
     * applied here — callers handle that per the SPEC collision matrix.
     *
     * @param other        the entity being collided with
     * @param restitution  bounciness of the impact (0 = perfectly inelastic,
     *                     1 = perfectly elastic)
     */
    public void bounceOff(Entity other, double restitution) {
        // Vector from this entity's centre to the other's, wrapped for world edges.
        double dx = World.wrappedDx(x, other.x);
        double dy = World.wrappedDy(y, other.y);
        double dist = Math.hypot(dx, dy);
        if (dist < 1e-6) {
            // Perfectly overlapping: pick an arbitrary normal to break the tie.
            dx = 1; dy = 0; dist = 1;
        }
        double nx = dx / dist;
        double ny = dy / dist;

        double invMassA = 1.0 / mass;
        double invMassB = 1.0 / other.mass;
        double invMassSum = invMassA + invMassB;

        // Positional correction: separate the overlap in proportion to inverse mass.
        double overlap = radius + other.radius - dist;
        if (overlap > 0) {
            setPosition(x - nx * overlap * (invMassA / invMassSum),
                        y - ny * overlap * (invMassA / invMassSum));
            other.setPosition(other.x + nx * overlap * (invMassB / invMassSum),
                              other.y + ny * overlap * (invMassB / invMassSum));
        }

        // Relative velocity along the normal; skip if already separating.
        double rvx = other.vx - vx;
        double rvy = other.vy - vy;
        double velAlongNormal = rvx * nx + rvy * ny;
        if (velAlongNormal > 0) return;

        // Impulse magnitude (equal and opposite along the normal).
        double j = -(1.0 + restitution) * velAlongNormal / invMassSum;

        vx -= j * invMassA * nx;
        vy -= j * invMassA * ny;
        other.vx += j * invMassB * nx;
        other.vy += j * invMassB * ny;
    }

    /** Sets the collision mass (impulse response weight). */
    protected void setMass(double m) {
        this.mass = Math.max(1e-6, m);
    }

    // --- Getters ---
    public double getMass() { return mass; }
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
