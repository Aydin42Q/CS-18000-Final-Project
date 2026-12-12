import java.awt.*;
import java.awt.geom.Path2D;

/**
 * A collectible dropped by a destroyed {@link Asteroid} (SPEC §9 "Pickups").
 * Extends {@link Entity} for shared spatial state and world-wrapping movement; a
 * pickup drifts briefly, is then drawn toward the player by the {@link GamePanel}
 * magnet, and applies its effect on contact.
 *
 * <p>Kinds, matching the SPEC drop table:
 * <ul>
 *   <li>{@link Kind#COIN} — bankable money (SPEC §12 currency). Its {@code amount}
 *       is the coin value (1 / 5 / 25 / 100, scaling with difficulty).</li>
 *   <li>{@link Kind#HEALTH} — restores HP. Its {@code amount} is the heal value
 *       (5 / 10 / 20 / 50).</li>
 *   <li>{@link Kind#POWERUP} — a temporary effect carried by {@code power}. The
 *       effect itself lives in the {@link PowerUpType} framework.</li>
 *   <li>{@link Kind#XP} — experience crystal dropped by destroyed enemies
 *       (SPEC §9 "Experience crystals" / §10 "XP source: Destroyed enemies"). Its
 *       {@code amount} is the XP granted when collected by the {@link GamePanel}.</li>
 * </ul>
 *
 * <p>Pickups are not combatants: they have a large nominal health that is never
 * used for damage, and a short {@code life} so a stray drop despawns rather than
 * littering the world indefinitely.
 */
public class Pickup extends Entity {

    /** The three collectible categories an asteroid can drop (plus "nothing"). */
    public enum Kind { COIN, HEALTH, POWERUP, XP }

    /** Pickup pickup-radius (px): contact within this of the ship centre collects it. */
    public static final double COLLECT_RADIUS = 14;

    /** Seconds before an un-collected pickup fades out. */
    private static final double LIFETIME = 14.0;

    /** Radius of the visual icon / hit circle. */
    private static final double ICON_RADIUS = 9;

    // Neon palette per kind.
    private static final Color COIN_COLOR = new Color(255, 205, 60);
    private static final Color HEALTH_COLOR = new Color(60, 255, 130);
    private static final Color XP_COLOR = new Color(150, 110, 255);

    private final Kind kind;
    private final int amount;         // coin value OR heal amount (0 for powerups)
    private final PowerUpType power;  // non-null only for POWERUP kind

    private double life = LIFETIME;

    /** For POWERUP kind ({@code amount} unused). */
    private Pickup(double x, double y, Kind kind, int amount, PowerUpType power) {
        super(x, y, COLLECT_RADIUS, 1);
        this.kind = kind;
        this.amount = amount;
        this.power = power;
        // Negligible mass: pickups are pushed around by nothing and never bounce
        // off combatants (the GamePanel magnet handles their motion).
        setMass(0.1);
    }

    /** A money pickup worth {@code value} coins. */
    public static Pickup coin(double x, double y, int value) {
        return new Pickup(x, y, Kind.COIN, Math.max(1, value), null);
    }

    /** A health pickup that restores {@code value} HP. */
    public static Pickup health(double x, double y, int value) {
        return new Pickup(x, y, Kind.HEALTH, Math.max(1, value), null);
    }

    /** A temporary power-up pickup. */
    public static Pickup powerup(double x, double y, PowerUpType type) {
        return new Pickup(x, y, Kind.POWERUP, 0, type);
    }

    /** An experience crystal worth {@code value} XP, dropped by a destroyed enemy. */
    public static Pickup xp(double x, double y, int value) {
        return new Pickup(x, y, Kind.XP, Math.max(1, value), null);
    }

    /**
     * Drifts with its (damped) velocity. The GamePanel's magnet overrides velocity
     * when the player is close, so this just eases the initial outward "pop".
     */
    @Override
    public void update(double dt) {
        double damping = Math.pow(0.35, dt);
        vx *= damping;
        vy *= damping;
        applyMovement(dt);
        life -= dt;
        if (life <= 0) alive = false;
    }

    /** True in the final seconds so the {@link GamePanel} can blink it out. */
    public boolean isFading() {
        return life < 3.0;
    }

    /**
     * Steers this pickup straight toward {@code (tx,ty)} at {@code speed} px/s along
     * the wrapped line of centres, implementing the SPEC §10 "magnetic radius"
     * collection: once the player is close the pickup homes in rather than drifting.
     */
    public void pullToward(double tx, double ty, double speed) {
        double dx = World.wrappedDx(x, tx);
        double dy = World.wrappedDy(y, ty);
        double len = Math.hypot(dx, dy);
        if (len < 1e-6) return;
        this.vx = dx / len * speed;
        this.vy = dy / len * speed;
    }

    public Kind getKind() { return kind; }
    public int getAmount() { return amount; }
    /** Non-null only when {@link #getKind()} is {@link Kind#POWERUP}. */
    public PowerUpType getPower() { return power; }

    @Override
    public void draw(Graphics2D g2, int viewWidth, int viewHeight, int cameraX, int cameraY) {
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                int sx = (int) (x - cameraX + ox * World.WORLD_WIDTH);
                int sy = (int) (y - cameraY + oy * World.WORLD_HEIGHT);
                if (sx >= -ICON_RADIUS && sx < viewWidth + ICON_RADIUS
                        && sy >= -ICON_RADIUS && sy < viewHeight + ICON_RADIUS) {
                    drawIcon(g2, sx, sy);
                }
            }
        }
    }

    private void drawIcon(Graphics2D g2, int screenX, int screenY) {
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(screenX, screenY);

        switch (kind) {
            case COIN: {
                // Filled gold disc with a bright rim.
                g.setColor(new Color(COIN_COLOR.getRed(), COIN_COLOR.getGreen(), COIN_COLOR.getBlue(), 70));
                g.fillOval((int) -ICON_RADIUS, (int) -ICON_RADIUS,
                        (int) (ICON_RADIUS * 2), (int) (ICON_RADIUS * 2));
                g.setColor(COIN_COLOR);
                g.setStroke(new BasicStroke(2f));
                g.drawOval((int) -ICON_RADIUS, (int) -ICON_RADIUS,
                        (int) (ICON_RADIUS * 2), (int) (ICON_RADIUS * 2));
                break;
            }
            case HEALTH: {
                // Green plus.
                g.setColor(HEALTH_COLOR);
                g.setStroke(new BasicStroke(3f));
                double a = ICON_RADIUS * 0.85;
                g.drawLine((int) -a, 0, (int) a, 0);
                g.drawLine(0, (int) -a, 0, (int) a);
                break;
            }
            case XP: {
                // Small purple diamond (experience crystal).
                Path2D d = new Path2D.Double();
                double r = ICON_RADIUS * 0.9;
                d.moveTo(0, -r);
                d.lineTo(r * 0.7, 0);
                d.lineTo(0, r);
                d.lineTo(-r * 0.7, 0);
                d.closePath();
                g.setColor(new Color(XP_COLOR.getRed(), XP_COLOR.getGreen(), XP_COLOR.getBlue(), 80));
                g.fill(d);
                g.setColor(XP_COLOR);
                g.setStroke(new BasicStroke(2f));
                g.draw(d);
                break;
            }
            case POWERUP: {
                // Diamond tinted with the power-up's own colour.
                Color c = power.color;
                Path2D d = new Path2D.Double();
                double r = ICON_RADIUS * 1.05;
                d.moveTo(0, -r);
                d.lineTo(r, 0);
                d.lineTo(0, r);
                d.lineTo(-r, 0);
                d.closePath();
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 70));
                g.fill(d);
                g.setColor(c);
                g.setStroke(new BasicStroke(2f));
                g.draw(d);
                break;
            }
            default:
                break;
        }
        g.dispose();
    }
}
