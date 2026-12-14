import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Tracks keyboard state. W/S = forward/backward thrust, A/D = turn,
 * Space = toggle automatic firing (on by default).
 */
public class InputHandler implements KeyListener {

    private boolean up, down, left, right;
    private boolean autoFire = true;
    private boolean paused;

    // The game loop interprets number keys using the current screen.
    private final ConcurrentLinkedQueue<Integer> numberKeys = new ConcurrentLinkedQueue<>();
    private final Set<Integer> heldNumberKeys = new HashSet<>();

    // --- Testing feature: L advances the run timer by 30s on the next update tick ---
    private boolean timeSkipRequested = false;

    // --- Testing feature: K grants one level-up's worth of XP on the next tick ---
    private boolean levelTestRequested = false;

    // --- Level-up selection (SPEC §10 / §13): number keys pick a card, R rerolls ---
    private boolean rerollRequested = false;

    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();
        if (numberForKey(code) > 0) {
            if (heldNumberKeys.add(code) && !paused) numberKeys.add(code);
            return;
        }

        switch (code) {
            case KeyEvent.VK_W: up = true; return;
            case KeyEvent.VK_S: down = true; return;
            case KeyEvent.VK_A: left = true; return;
            case KeyEvent.VK_D: right = true; return;
        }
        if (paused) return;

        switch (code) {
            case KeyEvent.VK_SPACE: autoFire = !autoFire; break;
            // TESTING: skip the run timer ahead by 30 seconds.
            case KeyEvent.VK_L: timeSkipRequested = true; break;
            // TESTING: grant one level-up's worth of XP (reaches the level-up menu fast).
            case KeyEvent.VK_K: levelTestRequested = true; break;
            // Reroll the current level-up offer once (SPEC §10 "Rerolls: 1 per level-up").
            case KeyEvent.VK_R: rerollRequested = true; break;
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        int code = e.getKeyCode();
        heldNumberKeys.remove(code);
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

    private static int numberForKey(int code) {
        if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_6) return code - KeyEvent.VK_1 + 1;
        if (code >= KeyEvent.VK_NUMPAD1 && code <= KeyEvent.VK_NUMPAD6) return code - KeyEvent.VK_NUMPAD1 + 1;
        return 0;
    }

    EnemyType consumeEnemySpawn() {
        Integer code = numberKeys.poll();
        return code == null ? null : EnemyType.forSpawnNumber(numberForKey(code));
    }

    void clearNumberKeys() {
        numberKeys.clear();
    }

    void reset() {
        releaseHeldKeys();
        autoFire = true;
        paused = false;
        clearPendingActions();
    }

    void releaseHeldKeys() {
        up = down = left = right = false;
        heldNumberKeys.clear();
    }

    void setPaused(boolean paused) {
        this.paused = paused;
        if (paused) clearPendingActions();
    }

    private void clearPendingActions() {
        clearNumberKeys();
        timeSkipRequested = false;
        levelTestRequested = false;
        rerollRequested = false;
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
        int choice = 0;
        for (Integer code; (code = numberKeys.poll()) != null;) {
            int number = numberForKey(code);
            if (number <= 3) choice = number;
            else if (code == KeyEvent.VK_NUMPAD5) rerollRequested = true;
        }
        return choice;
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
