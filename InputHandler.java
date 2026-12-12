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

    // --- Testing feature: L advances the run timer by 30s on the next update tick ---
    private boolean timeSkipRequested = false;

    // --- Testing feature: K grants one level-up's worth of XP on the next tick ---
    private boolean levelTestRequested = false;

    // --- Level-up selection (SPEC §10 / §13): number keys pick a card, R rerolls ---
    // 1-based choice index consumed once by the GamePanel (0 = none).
    private int levelUpChoice = 0;
    private boolean rerollRequested = false;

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
            // TESTING: skip the run timer ahead by 30 seconds.
            case KeyEvent.VK_L: timeSkipRequested = true; break;
            // TESTING: grant one level-up's worth of XP (reaches the level-up menu fast).
            case KeyEvent.VK_K: levelTestRequested = true; break;
            // Level-up card selection by number (top row and numpad).
            case KeyEvent.VK_1: case KeyEvent.VK_NUMPAD1: levelUpChoice = 1; break;
            case KeyEvent.VK_2: case KeyEvent.VK_NUMPAD2: levelUpChoice = 2; break;
            case KeyEvent.VK_3: case KeyEvent.VK_NUMPAD3: levelUpChoice = 3; break;
            // Reroll the current level-up offer once (SPEC §10 "Rerolls: 1 per level-up").
            case KeyEvent.VK_R: case KeyEvent.VK_NUMPAD5: rerollRequested = true; break;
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

    /**
     * Returns true (once) if a timer skip was requested since the last call,
     * clearing the flag. Used by the GamePanel's test feature.
     */
    public boolean consumeTimeSkip() {
        boolean v = timeSkipRequested;
        timeSkipRequested = false;
        return v;
    }

    /**
     * Returns true (once) if a test level-up (K) was requested since the last call,
     * clearing the flag. Used by the GamePanel's testing feature.
     */
    public boolean consumeLevelTest() {
        boolean v = levelTestRequested;
        levelTestRequested = false;
        return v;
    }

    /**
     * Returns the 1-based level-up card index chosen since the last call (0 when
     * none), clearing the flag. Used by the GamePanel while the level-up overlay shows.
     */
    public int consumeLevelUpChoice() {
        int v = levelUpChoice;
        levelUpChoice = 0;
        return v;
    }

    /**
     * Returns true (once) if a level-up reroll was requested since the last call,
     * clearing the flag. Used by the GamePanel's level-up overlay.
     */
    public boolean consumeReroll() {
        boolean v = rerollRequested;
        rerollRequested = false;
        return v;
    }
}
