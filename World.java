import java.awt.*;
import java.util.Random;

/**
 * Represents the game world with wrapping boundaries and a starfield background.
 */
public class World {

    // World dimensions (larger than the viewport)
    public static final int WORLD_WIDTH = 3000;
    public static final int WORLD_HEIGHT = 3000;

    // Number of stars in the background
    private static final int NUM_STARS = 300;

    // Star positions and brightness
    private final int[] starX;
    private final int[] starY;
    private final int[] starBrightness;

    /** Separate RNG used for runtime spawn placement (not the starfield). */
    private static final Random spawnRand = new Random();

    public World() {
        Random rand = new Random(42); // Fixed seed for consistent starfield
        starX = new int[NUM_STARS];
        starY = new int[NUM_STARS];
        starBrightness = new int[NUM_STARS];

        for (int i = 0; i < NUM_STARS; i++) {
            starX[i] = rand.nextInt(WORLD_WIDTH);
            starY[i] = rand.nextInt(WORLD_HEIGHT);
            starBrightness[i] = 80 + rand.nextInt(175); // 80-255
        }
    }

    /**
     * Wraps a coordinate to stay within world bounds.
     */
    public static double wrapX(double x) {
        x = x % WORLD_WIDTH;
        if (x < 0) x += WORLD_WIDTH;
        return x;
    }

    public static double wrapY(double y) {
        y = y % WORLD_HEIGHT;
        if (y < 0) y += WORLD_HEIGHT;
        return y;
    }

    /**
     * Returns the shortest wrapped distance between two X coordinates.
     */
    public static double wrappedDistanceX(double x1, double x2) {
        double diff = Math.abs(x1 - x2);
        return Math.min(diff, WORLD_WIDTH - diff);
    }

    /**
     * Returns the shortest wrapped distance between two Y coordinates.
     */
    public static double wrappedDistanceY(double y1, double y2) {
        double diff = Math.abs(y1 - y2);
        return Math.min(diff, WORLD_HEIGHT - diff);
    }

    /**
     * Returns the shortest wrapped Euclidean distance between two points.
     */
    public static double wrappedDistance(double x1, double y1, double x2, double y2) {
        double dx = wrappedDistanceX(x1, x2);
        double dy = wrappedDistanceY(y1, y2);
        return Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * Picks a random world position that is guaranteed to be outside the
     * rectangular viewport of a viewer centred on (viewCenterX, viewCenterY).
     *
     * <p>The point is placed at a random angle on a circle of radius
     * {@code halfDiagonal + margin}, where {@code halfDiagonal} is half the
     * camera's diagonal. Because that radius exceeds half the diagonal, the
     * result is always beyond the camera rectangle regardless of aspect ratio,
     * then wrapped back into world bounds. Per SPEC §4: enemies spawn outside
     * the view of the camera.
     *
     * @return a double[2] {x, y} world position off-screen from the viewer
     */
    public static double[] spawnJustOffscreen(double viewCenterX, double viewCenterY,
                                              int viewWidth, int viewHeight, int margin) {
        double halfDiagonal = 0.5 * Math.hypot(viewWidth, viewHeight);
        double r = halfDiagonal + margin;
        double theta = spawnRand.nextDouble() * 2 * Math.PI;
        double sx = wrapX(viewCenterX + Math.cos(theta) * r);
        double sy = wrapY(viewCenterY + Math.sin(theta) * r);
        return new double[]{sx, sy};
    }

    /**
     * Signed shortest wrapped delta from x1 toward x2, in [-WORLD_WIDTH/2, +WORLD_WIDTH/2].
     * Used for steering/aiming across the wrap seam.
     */
    public static double wrappedDx(double x1, double x2) {
        double d = x2 - x1;
        double half = WORLD_WIDTH / 2.0;
        while (d > half) d -= WORLD_WIDTH;
        while (d < -half) d += WORLD_WIDTH;
        return d;
    }

    /**
     * Signed shortest wrapped delta from y1 toward y2, in [-WORLD_HEIGHT/2, +WORLD_HEIGHT/2].
     */
    public static double wrappedDy(double y1, double y2) {
        double d = y2 - y1;
        double half = WORLD_HEIGHT / 2.0;
        while (d > half) d -= WORLD_HEIGHT;
        while (d < -half) d += WORLD_HEIGHT;
        return d;
    }

    /**
     * Draws the starfield background, offset by camera position with wrapping.
     */
    public void draw(Graphics2D g2, int cameraX, int cameraY, int viewWidth, int viewHeight) {
        // Fill background
        g2.setColor(new Color(5, 5, 20));
        g2.fillRect(0, 0, viewWidth, viewHeight);

        // Draw stars with parallax-like wrapping
        for (int i = 0; i < NUM_STARS; i++) {
            // Calculate screen position with wrapping
            int sx = (starX[i] - cameraX) % WORLD_WIDTH;
            int sy = (starY[i] - cameraY) % WORLD_HEIGHT;
            if (sx < 0) sx += WORLD_WIDTH;
            if (sy < 0) sy += WORLD_HEIGHT;

            // Only draw if visible on screen
            if (sx >= 0 && sx < viewWidth && sy >= 0 && sy < viewHeight) {
                int b = starBrightness[i];
                g2.setColor(new Color(b, b, Math.min(255, b + 40)));
                g2.fillRect(sx, sy, 2, 2);
            }
        }
    }
}
