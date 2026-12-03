import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;

/**
 * Tracks keyboard state. W/S = forward/backward thrust, A/D = turn,
 * Space = toggle automatic firing (on by default).
 */
public class InputHandler implements KeyListener {

    private boolean up, down, left, right;
    private boolean autoFire = true;

    // --- Testing feature: P spawns a Scout on the next update tick ---
    private boolean spawnScoutRequested = false;

    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();
        switch (code) {
            case KeyEvent.VK_W: up = true; break;
            case KeyEvent.VK_S: down = true; break;
            case KeyEvent.VK_A: left = true; break;
            case KeyEvent.VK_D: right = true; break;
            case KeyEvent.VK_SPACE: autoFire = !autoFire; break;
            // TESTING: spawn a Scout enemy into the world.
            case KeyEvent.VK_P: spawnScoutRequested = true; break;
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        int code = e.getKeyCode();
        switch (code) {
            case KeyEvent.VK_W: up = false; break;
            case KeyEvent.VK_S: down = false; break;
            case KeyEvent.VK_A: left = false; break;
            case KeyEvent.VK_D: right = false; break;
        }
    }

    @Override
    public void keyTyped(KeyEvent e) { }

    public boolean isUp() { return up; }
    public boolean isDown() { return down; }
    public boolean isLeft() { return left; }
    public boolean isRight() { return right; }
    public boolean isAutoFire() { return autoFire; }

    /**
     * Returns true (once) if a Scout spawn was requested since the last call,
     * clearing the flag. Used by the GamePanel's test feature.
     */
    public boolean consumeSpawnScout() {
        boolean v = spawnScoutRequested;
        spawnScoutRequested = false;
        return v;
    }
}
