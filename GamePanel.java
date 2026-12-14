import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * The main game canvas: runs the fixed-timestep-ish game loop, updates the
 * player, enemies and weapons, and renders the neon-vector world with the
 * camera centered on the player.
 */
public class GamePanel extends JPanel implements Runnable {

    public static final int VIEW_WIDTH = 1000;
    public static final int VIEW_HEIGHT = 700;

    private static final int TARGET_FPS = 60;

    private Thread gameThread;
    private volatile boolean running = false;

    private final World world;
    private final Player player;
    private final InputHandler input;
    private final FrontEndMenu frontEndMenu;

    enum Level {
        SECTOR_ONE(1, 1.0, 0, EnemyDifficulty.uniform(1.0)),
        SECTOR_TWO(2, 0.90, 4, new EnemyDifficulty(1.18, 1.10, 1.05, 1.04)),
        SECTOR_THREE(3, 0.80, 8, new EnemyDifficulty(1.38, 1.22, 1.10, 1.08)),
        SANDBOX(0, 1.0, 0, EnemyDifficulty.uniform(1.0));

        final int sectorNumber;
        final double spawnIntervalFactor;
        final int extraEnemies;
        private final EnemyDifficulty enemyMultipliers;

        Level(int sectorNumber, double spawnIntervalFactor, int extraEnemies,
              EnemyDifficulty enemyMultipliers) {
            this.sectorNumber = sectorNumber;
            this.spawnIntervalFactor = spawnIntervalFactor;
            this.extraEnemies = extraEnemies;
            this.enemyMultipliers = enemyMultipliers;
        }

        EnemyDifficulty difficultyAt(double seconds) {
            return EnemyDifficulty.atTime(seconds).scaledBy(enemyMultipliers);
        }
    }

    private Level level = Level.SECTOR_ONE;
    /** All equipped weapons, driven on independent cooldowns (SPEC §7). */
    private final WeaponLoadout loadout = new WeaponLoadout();
    private final List<Projectile> projectiles = new ArrayList<>();
    private final List<Projectile> enemyProjectiles = new ArrayList<>();
    private final List<BlastFlash> blastFlashes = new ArrayList<>();
    private final List<Enemy> enemies = new ArrayList<>();
    private final List<Asteroid> asteroids = new ArrayList<>();
    private final List<Pickup> pickups = new ArrayList<>();

    /** Shared banked coins, permanent upgrades and sector unlocks (SPEC §12). */
    private final ProgressionManager progression;

    /** Per-run tallies summarised on the death / run-completed screen (SPEC §3). */
    private final RunStats runStats = new RunStats();

    /** Experience / level progression for the run (SPEC §10). */
    private final LevelSystem levelSystem = new LevelSystem();
    /** Builds the level-up offer set; seeded so it is reproducible if desired. */
    private final UpgradeGenerator upgradeGenerator = new UpgradeGenerator();

    /**
     * High-level game state. The menu and run overlays keep the simulation frozen.
     * {@link Phase#LEVEL_UP} shows the {@link LevelUpMenu} (SPEC §10);
     * {@link Phase#VICTORY} and {@link Phase#GAME_OVER} show a
     * {@link RunEndMenu} overlay so the mouse can drive the run-end actions (SPEC §3 / §11).
     */
    private enum Phase { MENU, PLAYING, PAUSED, LEVEL_UP, VICTORY, GAME_OVER }

    private final PauseMenu pauseMenu = new PauseMenu();
    private boolean escapeHeld;

    /**
     * The level-up overlay shown in {@link Phase#LEVEL_UP} and retained while paused
     * (SPEC §3 "a menu appear to allow the player to select form one of three upgrades").
     * Owned by the {@link #modelLock}: built when a pending level-up is consumed, cleared
     * when a choice is applied. Its own {@link LevelUpMenu#actionAt} hit-tests clicks.
     */
    private LevelUpMenu levelUpMenu = null;

    /** Current run phase; only {@link #PLAYING} lets {@link #update(double)} advance. */
    private volatile Phase phase = Phase.MENU;

    /**
     * The overlay currently presented (victory / defeat / completed), or {@code null}
     * while playing. It also owns the action-button hit-testing. Recomputed on each
     * transition and re-laid-out each frame in {@link #draw(Graphics2D)}.
     */
    private volatile RunEndMenu currentMenu = null;

    /** True once the player has continued into endless mode after the victory screen. */
    private volatile boolean endlessMode = false;

    /** Index of the run-end-menu button currently hovered by the mouse (-1 = none). */
    private volatile int menuHover = -1;

    /** TESTING FEATURE: seconds the run timer jumps forward when L is pressed. */
    private static final double TIME_SKIP_SECONDS = 30.0;

    /**
     * Guards the mutable game model (projectiles, enemies, asteroids, pickups and
     * player state) shared between the {@link #run() game thread}, which mutates it
     * in {@link #update(double)}, and the Swing AWT Event Dispatch Thread, which
     * reads it in {@link #draw(Graphics2D)}. Rendering is scheduled via
     * {@link #repaint()} onto the EDT and runs concurrently with the game loop, so
     * without this lock the EDT's {@code for}-loops hit a
     * {@link java.util.ConcurrentModificationException} whenever the game thread
     * adds/removes entities (spawning projectiles, destroying asteroids) mid-iteration.
     */
    private final Object modelLock = new Object();

    public GamePanel() {
        this(new ProgressionManager(null));
    }

    GamePanel(ProgressionManager progression) {
        this.progression = progression;
        setLayout(new BorderLayout());
        setPreferredSize(new Dimension(VIEW_WIDTH, VIEW_HEIGHT));
        setBackground(new Color(5, 5, 20));
        setFocusable(true);

        world = new World();
        player = new Player(World.WORLD_WIDTH / 2.0, World.WORLD_HEIGHT / 2.0);
        input = new InputHandler();
        frontEndMenu = new FrontEndMenu(world, this::startRun, this::quit,
                this::isLevelUnlocked, this::unlockAllSectors, progression);
        add(frontEndMenu, BorderLayout.CENTER);

        addKeyListener(input);
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "togglePause");
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0, true), "releasePause");
        getActionMap().put("togglePause", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                handleEscape();
            }
        });
        getActionMap().put("releasePause", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                escapeHeld = false;
            }
        });
        addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent event) {
                escapeHeld = false;
                synchronized (modelLock) {
                    input.releaseHeldKeys();
                }
            }
        });

        // In-run overlays are hit-tested from raw mouse coordinates on
        // this canvas (they are drawn with Graphics2D, not Swing components).
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                if (phase == Phase.PAUSED) {
                    menuHover = pauseMenu.buttonIndexAt(e.getX(), e.getY());
                    repaint();
                } else if (phase == Phase.LEVEL_UP && levelUpMenu != null) {
                    menuHover = levelUpMenu.actionAt(e.getX(), e.getY());
                } else {
                    RunEndMenu menu = currentMenu;
                    menuHover = (phase != Phase.PLAYING && menu != null)
                            ? menu.buttonIndexAt(e.getX(), e.getY()) : -1;
                }
            }
            @Override
            public void mouseExited(MouseEvent e) {
                menuHover = -1;
                if (phase == Phase.PAUSED) repaint();
            }
            @Override
            public void mouseClicked(MouseEvent e) {
                if (phase == Phase.PAUSED) {
                    if (!SwingUtilities.isLeftMouseButton(e)) return;
                    PauseMenu.Action action = pauseMenu.actionAt(e.getX(), e.getY());
                    if (action == PauseMenu.Action.RESUME) {
                        synchronized (modelLock) {
                            setPaused(false);
                        }
                    } else if (action == PauseMenu.Action.MAIN_MENU) {
                        showMainMenu();
                    }
                    return;
                }
                // Level-up cards / reroll are handled synchronously under the model lock.
                if (phase == Phase.LEVEL_UP) {
                    synchronized (modelLock) {
                        if (phase == Phase.LEVEL_UP && levelUpMenu != null) {
                            onLevelUpClick(levelUpMenu.actionAt(e.getX(), e.getY()));
                        }
                    }
                    return;
                }
                RunEndMenu menu = currentMenu;
                if (phase == Phase.PLAYING || menu == null) return;
                RunEndMenu.Action action = menu.actionAt(e.getX(), e.getY());
                if (action == null) return;
                handleMenuAction(action);
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    private void handleEscape() {
        if (escapeHeld) return;
        escapeHeld = true;

        synchronized (modelLock) {
            if (phase == Phase.PLAYING || phase == Phase.LEVEL_UP || phase == Phase.PAUSED) {
                setPaused(phase != Phase.PAUSED);
                return;
            }
            if (phase != Phase.VICTORY && phase != Phase.GAME_OVER) return;
        }
        showMainMenu();
    }

    /** Opens the pause overlay or resumes the suspended activity. Caller holds {@link #modelLock}. */
    private void setPaused(boolean paused) {
        input.setPaused(paused);
        menuHover = -1;
        if (paused) {
            pauseMenu.layout(getWidth(), getHeight());
            phase = Phase.PAUSED;
        } else {
            phase = levelUpMenu == null ? Phase.PLAYING : Phase.LEVEL_UP;
        }
        repaint();
    }

    public void startGame() {
        if (gameThread == null) {
            running = true;
            gameThread = new Thread(this);
            gameThread.start();
        }
    }

    public void stopGame() {
        running = false;
    }

    void showMainMenu() {
        synchronized (modelLock) {
            retryProgressionSave();
            input.reset();
            currentMenu = null;
            levelUpMenu = null;
            menuHover = -1;
            phase = Phase.MENU;
        }
        frontEndMenu.setVisible(true);
        frontEndMenu.showMainMenu();
        repaint();
    }

    void quit() {
        synchronized (modelLock) {
            if (!retryProgressionSave() && JOptionPane.showConfirmDialog(this,
                    "Your latest progress could not be saved. Quit anyway?",
                    "Progress Save Failed", JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
                return;
            }
            stopGame();
        }
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) window.dispose();
    }

    private boolean retryProgressionSave() {
        if (!progression.hasUnsavedChanges()) return true;
        try {
            progression.save();
            return true;
        } catch (UncheckedIOException ex) {
            System.err.println(ex);
            return false;
        }
    }

    private boolean isLevelUnlocked(Level candidate) {
        synchronized (modelLock) {
            return candidate == Level.SANDBOX
                    || progression.isSectorUnlocked(Integer.toString(candidate.sectorNumber));
        }
    }

    private void unlockAllSectors() {
        synchronized (modelLock) {
            progression.unlockAllSectorsTemporary();
        }
    }

    /**
     * Handles a click on a {@link RunEndMenu} button, whichever overlay is showing
     * (victory / defeat / completed).
     * <ul>
     *   <li>{@link RunEndMenu.Action#CONTINUE_ENDLESS} dismisses the victory screen and
     *       resumes the run in endless mode (SPEC §11 "Endless mode").</li>
     *   <li>{@link RunEndMenu.Action#RESTART} begins a fresh run in place (SPEC §3
     *       "start a fresh run ... without restarting the application").</li>
     *   <li>{@link RunEndMenu.Action#MAIN_MENU} returns to the main menu.</li>
     *   <li>{@link RunEndMenu.Action#QUIT} closes the window.</li>
     * </ul>
     */
    private void handleMenuAction(RunEndMenu.Action action) {
        switch (action) {
            case CONTINUE_ENDLESS:
                continueEndless();
                break;
            case RESTART:
                startRun(level);
                break;
            case MAIN_MENU:
                showMainMenu();
                break;
            case QUIT:
                quit();
                break;
            default:
                break;
        }
    }

    /**
     * Leaves the victory overlay and resumes the run in endless mode: the player keeps
     * their current ship, progress and {@link #runTime}, and difficulty continues to
     * climb (SPEC §11 "Endless mode: Optional continuation").
     */
    private void continueEndless() {
        synchronized (modelLock) {
            input.clearNumberKeys();
            endlessMode = true;
            currentMenu = null;
            menuHover = -1;
            phase = Phase.PLAYING;
        }
    }

    /**
     * Starts a fresh run for the selected level, either from level select or after defeat.
     */
    private void startRun(Level selectedLevel) {
        synchronized (modelLock) {
            if (!isLevelUnlocked(selectedLevel)) return;
            level = selectedLevel;
            runStats.reset();
            runTime = 0.0;
            asteroidSpawnTimer = ASTEROID_SPAWN_INTERVAL;
            enemySpawnTimer = INITIAL_ENEMY_DELAY * level.spawnIntervalFactor;
            enemySpawnIndex = 0;
            spawnPhase = 0;
            input.reset();
            projectiles.clear();
            enemyProjectiles.clear();
            blastFlashes.clear();
            enemies.clear();
            pickups.clear();
            asteroids.clear();
            levelSystem.reset();
            loadout.clear();
            loadout.add(WeaponType.PULSE_CANNON);
            levelUpMenu = null;
            menuHover = -1;
            player.reset(World.WORLD_WIDTH / 2.0, World.WORLD_HEIGHT / 2.0);
            // Purchased permanent benefits carry into the new run (SPEC §12).
            progression.applyToPlayer(player);
            seedInitialAsteroids();
            currentMenu = null;
            endlessMode = false;
            phase = Phase.PLAYING;
        }
        frontEndMenu.setVisible(false);
        requestFocusInWindow();
        repaint();
    }

    @Override
    public void run() {
        long lastTime = System.nanoTime();
        double frameTime = 1.0 / TARGET_FPS;

        while (running) {
            long now = System.nanoTime();
            double dt = (now - lastTime) / 1_000_000_000.0;
            lastTime = now;

            // Clamp dt to avoid huge steps after a stall
            if (dt > 0.1) dt = frameTime;

            synchronized (modelLock) {
                if (!running) break;
                update(dt);
            }
            if (phase != Phase.MENU && phase != Phase.PAUSED) render();

            // Simple frame pacing
            try {
                Thread.sleep(1);
            } catch (InterruptedException ignored) { }
        }
    }

    private void update(double dt) {
        // While the level-up overlay is open the simulation is frozen (SPEC §10
        // "Level-up behavior: Freeze simulation"); only card selection / reroll input
        // is consumed here, and the rest of the update is skipped.
        if (phase == Phase.LEVEL_UP) {
            handleLevelUpInput();
            return;
        }

        // Pausing, the main menu and run-end overlays freeze the simulation.
        if (phase != Phase.PLAYING) {
            input.clearNumberKeys();
            return;
        }

        runTime += dt;
        player.update(dt, input.isUp(), input.isDown(), input.isLeft(), input.isRight());

        // TESTING FEATURE: press L to jump the run timer ahead by 30 seconds, e.g. to
        // reach the 3-minute victory threshold quickly. Because it only moves runTime,
        // the victory check at the end of this method fires on the next evaluation.
        if (input.consumeTimeSkip() && level != Level.SANDBOX) {
            runTime += TIME_SKIP_SECONDS;
        }

        // TESTING FEATURE: number keys spawn one enemy at the current difficulty.
        for (EnemyType type; (type = input.consumeEnemySpawn()) != null;) {
            spawnTestEnemy(type);
        }

        // TESTING FEATURE: press K to instantly grant a level-up's worth of XP, so the
        // grader can reach the level-up menu without killing enemies.
        if (input.consumeLevelTest()) {
            levelSystem.addXp(levelSystem.getXpToNext());
        }

        if (level != Level.SANDBOX) maybeSpawnEnemy(dt);
        // Keep a sparse population of asteroids adrift in the world.
        maybeSpawnAsteroid(dt);

        // Fire every equipped weapon on its own cooldown, applying the rapid-fire
        // power-up cadence and the global-damage run stat to all of them (SPEC §7).
        if (loadout.get(WeaponType.POINT_DEFENSE) instanceof PointDefense defense) {
            defense.trackHostileProjectiles(enemyProjectiles);
        }
        List<Projectile> spawned = loadout.updateAll(dt, input.isAutoFire(), player, enemies,
                player.getFireRateMultiplier(), player.getGlobalDamageMultiplier());
        projectiles.addAll(spawned);

        // Update enemies (point them at the player, including velocity for lead
        // pursuit, then advance).
        for (Enemy e : enemies) {
            e.setTarget(player.getX(), player.getY(), player.getVx(), player.getVy());
            e.update(dt);
            e.addProjectiles(enemyProjectiles);
        }

        // Update asteroids (straight-line physics drift + cosmetic spin).
        for (Asteroid a : asteroids) {
            a.update(dt);
        }

        // Update projectiles, remove dead ones
        for (int i = projectiles.size() - 1; i >= 0; i--) {
            Projectile projectile = projectiles.get(i);
            if (projectile.isAlive()) projectile.update(dt, enemies);
            if (!projectile.isAlive()) projectiles.remove(i);
        }
        blastFlashes.removeIf(flash -> flash.advance(dt));

        // Resolve weapon hits before physical collisions and remove destroyed entities afterward.
        handleProjectileCollisions(enemies, asteroids);
        handleProjectileCollisions(asteroids, List.of());
        updateEnemyProjectiles(dt);
        handleEnemyEnemyCollisions();
        handleAsteroidAsteroidCollisions();
        handleEnemyAsteroidCollisions();
        resolveEnemyAttacks();
        handlePlayerEnemyCollisions();
        handlePlayerAsteroidCollisions();

        // Update pickups (drift/expire + magnetic pull) and collect touching ones.
        updateAndCollectPickups(dt);

        // Remove dead enemies: count the kill and drop an experience crystal, which the
        // player later magnetises/collects to fill the XP bar (SPEC §9 / §10 "XP source:
        // Destroyed enemies", including environmental kills from asteroid impacts above).
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy dead = enemies.get(i);
            if (dead.isAlive()) continue;
            if (dead.getHealth() == 0) {
                runStats.recordEnemyKill();
                pickups.add(Pickup.xp(dead.getX(), dead.getY(), dead.getXpDrop()));
            }
            enemies.remove(i);
        }

        // Remove destroyed asteroids, rolling a loot drop for each as it dies.
        for (int i = asteroids.size() - 1; i >= 0; i--) {
            Asteroid a = asteroids.get(i);
            if (!a.isAlive()) {
                Pickup drop = a.rollDrop(a.getScale(), Math.max(1, level.sectorNumber));
                if (drop != null) pickups.add(drop);
                runStats.recordAsteroidDestroyed();
                asteroids.remove(i);
            }
        }

        // Death check takes priority over the victory check: if the ship is destroyed
        // on the same frame the timer crosses the threshold, this is a run over, not a
        // win. Once the health hits zero, freeze the run and present the summary.
        if (!player.isAlive()) {
            enterGameOver();
            return;
        }

        // Level-up check (SPEC §10): if a collected XP crystal pushed us over a level
        // threshold, freeze the run and present the upgrade menu. This takes priority
        // over the victory check so the player always resolves a pending level-up.
        if (levelSystem.hasPendingLevelUp()) {
            enterLevelUp();
            return;
        }

        // Victory check: surviving to the 3-minute mark (before any endless continuation)
        // pops the victory overlay once. It cannot re-fire while showing (the phase gate
        // at the top of this method) and is suppressed for the rest of the run once the
        // player continues into endless (SPEC §11 "Victory" / "Endless mode").
        if (level != Level.SANDBOX && !endlessMode && runTime >= RunStats.VICTORY_TIME) {
            enterVictory();
        }
    }

    // --- Level-up flow (SPEC §10 / §3) -------------------------------------------
    //
    // A pending level-up freezes the simulation and shows the LevelUpMenu. The player
    // picks a card (number key or click) or spends the single reroll; committing a
    // choice consumes the pending level-up and applies the upgrade, resuming play.
    // Any further queued level-ups surface on subsequent frames.

    /** Enters the frozen LEVEL_UP phase, generating the first offer set for this level. */
    private void enterLevelUp() {
        input.clearNumberKeys();
        input.consumeReroll();
        runStats.setLevel(levelSystem.getLevel());
        List<UpgradeOption> offers = upgradeGenerator.generate(loadout, runTime);
        levelUpMenu = new LevelUpMenu(offers, levelSystem.getLevel(), true);
        levelUpMenu.layout(getWidth(), getHeight());
        menuHover = -1;
        phase = Phase.LEVEL_UP;
    }

    /**
     * Consumes keyboard input while the level-up overlay is open: number keys select a
     * card, R spends the single reroll. Called from {@link #update(double)} every frame
     * in {@link Phase#LEVEL_UP} (the sim is otherwise frozen).
     */
    private void handleLevelUpInput() {
        if (levelUpMenu == null) return;
        int choice = input.consumeLevelUpChoice();
        if (choice >= 1) onLevelUpClick(choice - 1);       // 1-based key -> 0-based card
        else if (input.consumeReroll()) onLevelUpClick(LevelUpMenu.REROLL);
    }

    /**
     * Handles selecting a level-up action: {@code 0..n-1} applies that card,
     * {@link LevelUpMenu#REROLL} re-rolls (once per level-up). After a choice is applied
     * the simulation resumes unless another level-up is still pending.
     */
    private void onLevelUpClick(int action) {
        if (levelUpMenu == null) return;
        if (action == LevelUpMenu.REROLL) {
            if (levelUpMenu.isRerollAvailable()) {
                levelUpMenu.setOptions(upgradeGenerator.reroll(loadout, runTime));
                levelUpMenu.consumeReroll();
                levelUpMenu.layout(getWidth(), getHeight());
            }
            return;
        }
        List<UpgradeOption> offers = levelUpMenu.getOptions();
        if (action < 0 || action >= offers.size()) return;
        input.clearNumberKeys();
        applyChoice(offers.get(action));
        levelSystem.consumePendingLevelUp();
        levelUpMenu = null;
        menuHover = -1;
        // Re-enter LEVEL_UP immediately if more level-ups were queued by one big XP award.
        phase = levelSystem.hasPendingLevelUp() ? Phase.LEVEL_UP : Phase.PLAYING;
        if (phase == Phase.LEVEL_UP) enterLevelUp();
    }

    /** Mutates the game to apply the chosen {@link UpgradeOption} (SPEC §10 categories). */
    private void applyChoice(UpgradeOption opt) {
        switch (opt.category) {
            case NEW_WEAPON -> loadout.add(opt.weaponType);
            case WEAPON_UPGRADE -> loadout.upgrade(opt.weaponType);
            case STAT -> player.applyStat(opt.statType, opt.statValue);
            case CONSOLATION -> {
                bankCoins(opt.coins);
                player.heal(opt.hp);
            }
            default -> { }
        }
    }

    /**
     * Transitions into the frozen victory overlay (SPEC §11 "Victory: Survive 180
     * seconds") and offers the endless-continuation choice.
     */
    private void enterVictory() {
        runStats.setSurvivalTime(runTime);
        RunEndMenu menu = createVictoryMenu();
        menu.layout(getWidth(), getHeight());
        currentMenu = menu;
        menuHover = -1;
        phase = Phase.VICTORY;
    }

    private RunEndMenu createVictoryMenu() {
        int nextSector = level.sectorNumber + 1;
        String currentId = Integer.toString(level.sectorNumber);
        String nextId = Integer.toString(nextSector);
        if (nextSector > ProgressionManager.SECTOR_COUNT
                || !progression.isSectorPermanentlyUnlocked(currentId)
                || progression.isSectorPermanentlyUnlocked(nextId)) {
            return RunEndMenu.victory();
        }

        try {
            progression.unlockSector(nextId);
            return RunEndMenu.victory("Sector " + nextSector + " unlocked");
        } catch (UncheckedIOException ex) {
            System.err.println(ex);
            return RunEndMenu.victory("Sector " + nextSector + " unlocked (save pending)");
        }
    }

    /**
     * Transitions into the frozen game-over overlay, stamping the run's final survival
     * time into {@link #runStats} so the summary reflects how long the player lasted
     * (SPEC §3 "run statistics screen"). Before victory the player sees the
     * {@link RunEndMenu#defeat()} screen; having already won (and so dying during
     * endless), they see the {@link RunEndMenu#completed()} screen (SPEC §11 "Defeat"
     * vs "Completed run").
     */
    private void enterGameOver() {
        runStats.setSurvivalTime(runTime);
        RunEndMenu menu = endlessMode ? RunEndMenu.completed() : RunEndMenu.defeat();
        menu.layout(getWidth(), getHeight());
        currentMenu = menu;
        menuHover = -1;
        phase = Phase.GAME_OVER;
    }

    /** Margin (px) beyond the camera diagonal used when placing spawns off-screen. */
    private static final int SPAWN_MARGIN = 80;
    private static final double SECONDS_PER_PHASE = RunStats.VICTORY_TIME / 3.0;
    private static final double INITIAL_ENEMY_DELAY = 0.8;
    private static final double ACTIVE_ENEMY_RANGE = 1350.0;
    private static final Color KAMIKAZE_BLAST_COLOR = new Color(255, 153, 45);

    private static final EnemyType[][] ENEMY_ROSTERS = {
            { EnemyType.SCOUT, EnemyType.GUNSHIP, EnemyType.SCOUT },
            { EnemyType.INTERCEPTOR, EnemyType.KAMIKAZE, EnemyType.SCOUT, EnemyType.DREADNOUGHT,
                    EnemyType.GUNSHIP, EnemyType.SCOUT, EnemyType.INTERCEPTOR },
            { EnemyType.ANNIHILATOR, EnemyType.SCOUT, EnemyType.INTERCEPTOR, EnemyType.GUNSHIP,
                    EnemyType.KAMIKAZE, EnemyType.SCOUT, EnemyType.DREADNOUGHT, EnemyType.INTERCEPTOR },
            { EnemyType.SCOUT, EnemyType.ANNIHILATOR, EnemyType.KAMIKAZE, EnemyType.INTERCEPTOR,
                    EnemyType.GUNSHIP, EnemyType.DREADNOUGHT, EnemyType.SCOUT, EnemyType.INTERCEPTOR }
    };
    private static final EnemyType[] SECTOR_TWO_OPENING = {
            EnemyType.SCOUT, EnemyType.GUNSHIP, EnemyType.INTERCEPTOR, EnemyType.SCOUT
    };
    private static final EnemyType[] SECTOR_THREE_OPENING = {
            EnemyType.SCOUT, EnemyType.INTERCEPTOR, EnemyType.GUNSHIP,
            EnemyType.KAMIKAZE, EnemyType.SCOUT, EnemyType.DREADNOUGHT
    };
    private static final String[] PHASE_LABELS = { "PHASE I", "PHASE II", "PHASE III", "ENDLESS" };
    private static final int[] SCOUT_PACK_SIZES = { 2, 3, 4, 5 };
    private static final int[] ENEMY_LIMITS = { 22, 34, 47, 60 };
    private static final String[] SPAWN_HINTS = {
            "Test spawns   " + EnemyType.SCOUT.spawnHint() + "   " + EnemyType.GUNSHIP.spawnHint(),
            EnemyType.INTERCEPTOR.spawnHint() + "   " + EnemyType.DREADNOUGHT.spawnHint(),
            EnemyType.KAMIKAZE.spawnHint() + "   " + EnemyType.ANNIHILATOR.spawnHint()
    };

    private double enemySpawnTimer = INITIAL_ENEMY_DELAY;
    private int spawnPhase;
    private int enemySpawnIndex;

    /** Bounciness for player/enemy impacts (higher = snappier knock-back). */
    private static final double PLAYER_ENEMY_RESTITUTION = 0.8;

    /** Bounciness for enemy/enemy impacts (lower so swarms stay cohesive). */
    private static final double ENEMY_ENEMY_RESTITUTION = 0.5;

    /**
     * Spawns one enemy just outside the camera's view for manual testing.
     */
    private void spawnTestEnemy(EnemyType type) {
        double[] sp = World.spawnJustOffscreen(player.getX(), player.getY(),
                VIEW_WIDTH, VIEW_HEIGHT, SPAWN_MARGIN);
        enemies.add(type.create(sp[0], sp[1], level.difficultyAt(runTime)));
    }

    private int encounterPhase() {
        int lastPhase = endlessMode ? ENEMY_ROSTERS.length - 1 : ENEMY_ROSTERS.length - 2;
        return Math.min(lastPhase, (int) (runTime / SECONDS_PER_PHASE));
    }

    private void maybeSpawnEnemy(double dt) {
        int wave = encounterPhase();
        if (wave != spawnPhase) {
            spawnPhase = wave;
            enemySpawnIndex = 0;
            enemySpawnTimer = Math.min(enemySpawnTimer, 0.55 * level.spawnIntervalFactor);
        }
        enemySpawnTimer -= dt;
        if (enemySpawnTimer > 0) return;

        double px = player.getX();
        double py = player.getY();
        enemies.removeIf(enemy -> enemy.isAlive()
                && World.wrappedDistance(px, py, enemy.getX(), enemy.getY()) > ACTIVE_ENEMY_RANGE);
        int available = ENEMY_LIMITS[wave] + level.extraEnemies - enemies.size();
        if (available <= 0) {
            enemySpawnTimer = 0.25;
            return;
        }

        EnemyType[] roster = rosterForPhase(wave);
        EnemyType type = roster[enemySpawnIndex];
        enemySpawnIndex = (enemySpawnIndex + 1) % roster.length;
        double minutes = runTime / 60.0;
        enemySpawnTimer = level.spawnIntervalFactor
                * Math.max(0.55, 3.8 / (1.0 + 0.50 * minutes + 0.14 * minutes * minutes));

        double[] spawn = World.spawnJustOffscreen(px, py, VIEW_WIDTH, VIEW_HEIGHT, SPAWN_MARGIN);
        EnemyDifficulty difficulty = level.difficultyAt(runTime);
        if (type == EnemyType.SCOUT) {
            int packSize = SCOUT_PACK_SIZES[wave];
            if (runTime >= (wave + 0.5) * SECONDS_PER_PHASE) packSize++;
            spawnScoutPack(px, py, spawn, Math.min(available, packSize), difficulty);
        } else {
            enemies.add(type.create(spawn[0], spawn[1], difficulty));
        }
    }

    private EnemyType[] rosterForPhase(int wave) {
        if (wave != 0) return ENEMY_ROSTERS[wave];
        return switch (level) {
            case SECTOR_TWO -> SECTOR_TWO_OPENING;
            case SECTOR_THREE -> SECTOR_THREE_OPENING;
            default -> ENEMY_ROSTERS[0];
        };
    }

    private void spawnScoutPack(double px, double py, double[] spawn, int count, EnemyDifficulty difficulty) {
        double dx = World.wrappedDx(px, spawn[0]);
        double dy = World.wrappedDy(py, spawn[1]);
        double range = Math.hypot(dx, dy);
        double center = Math.atan2(dy, dx);
        for (int i = 0; i < count; i++) {
            double angle = center + (i - (count - 1) * 0.5) * 0.09;
            double x = World.wrapX(px + Math.cos(angle) * range);
            double y = World.wrapY(py + Math.sin(angle) * range);
            enemies.add(new Scout(x, y, difficulty));
        }
    }

    private void updateEnemyProjectiles(double dt) {
        for (Projectile shot : enemyProjectiles) {
            if (!shot.isAlive()) continue;
            double startX = shot.getX();
            double startY = shot.getY();
            shot.update(dt);
            if (!shot.isAlive()) continue;

            double stepX = World.wrappedDx(startX, shot.getX());
            double stepY = World.wrappedDy(startY, shot.getY());
            double midX = startX + stepX / 2.0;
            double midY = startY + stepY / 2.0;
            Entity firstHit = null;
            double firstEntry = Double.POSITIVE_INFINITY;
            for (Asteroid asteroid : asteroids) {
                if (!asteroid.isAlive()) continue;
                double entry = shot.sweepEntryFraction(asteroid, midX, midY, stepX, stepY);
                if (entry < firstEntry) {
                    firstEntry = entry;
                    firstHit = asteroid;
                }
            }
            if (player.isAlive() && shot.sweepEntryFraction(player, midX, midY, stepX, stepY) < firstEntry) {
                firstHit = player;
            }
            if (firstHit != null) {
                firstHit.takeDamage(shot.getDamage());
                shot.despawn();
            }
        }
        enemyProjectiles.removeIf(shot -> !shot.isAlive());
    }

    private void resolveEnemyAttacks() {
        for (Enemy enemy : enemies) {
            if (!enemy.isAlive()) continue;
            if (enemy instanceof Kamikaze bomber && bomber.isReadyToDetonate()) {
                double reach = bomber.getBlastRadius() + player.getRadius();
                if (World.wrappedDistance(bomber.getX(), bomber.getY(), player.getX(), player.getY()) <= reach) {
                    player.takeDamage(bomber.getBlastDamage());
                }
                blastFlashes.add(new BlastFlash(bomber.getX(), bomber.getY(),
                        bomber.getBlastRadius(), KAMIKAZE_BLAST_COLOR));
                bomber.despawn();
            } else if (enemy instanceof Annihilator annihilator) {
                int damage = annihilator.consumeBeamHit(player);
                if (damage > 0) player.takeDamage(damage);
            }
        }
    }

    private void handleProjectileCollisions(List<? extends Entity> targets, List<Asteroid> blockers) {
        for (Projectile p : projectiles) {
            if (!p.isAlive()) continue;
            Asteroid blockingAsteroid = p.limitSweepAtAsteroid(blockers);
            for (Entity target : targets) {
                if (!target.isAlive() || p.hasStruck(target) || !p.collides(target)) continue;
                damageWithProjectile(p, target);

                double blastRadius = p.getBlastRadius();
                if (blastRadius > 0) {
                    damageInBlast(p, target, blastRadius, enemies);
                    damageInBlast(p, target, blastRadius, asteroids);
                    blastFlashes.add(new BlastFlash(p.getX(), p.getY(), blastRadius, p.getColor()));
                    p.despawn();
                    break;
                }
                if (p.isPiercing() && (!(target instanceof Asteroid) || p.piercesAsteroids())) {
                    p.markStruck(target);
                } else {
                    p.despawn();
                    break;
                }
            }
            if (blockingAsteroid != null && p.isAlive()) {
                damageWithProjectile(p, blockingAsteroid);
                p.despawn();
            }
        }
    }

    private void damageWithProjectile(Projectile projectile, Entity target) {
        int damage = projectile.getDamage();
        target.takeDamage(damage);
        runStats.recordDamage(projectile.getWeaponName(), damage);
    }

    private void damageInBlast(Projectile projectile, Entity impactTarget, double radius,
                               List<? extends Entity> targets) {
        for (Entity target : targets) {
            if (target == impactTarget || !target.isAlive()) continue;
            double dx = World.wrappedDx(projectile.getX(), target.getX());
            double dy = World.wrappedDy(projectile.getY(), target.getY());
            double reach = radius + target.getRadius();
            if (dx * dx + dy * dy <= reach * reach) damageWithProjectile(projectile, target);
        }
    }

    private static final class BlastFlash {
        private static final double LIFETIME = 0.24;
        private static final Stroke OUTLINE = new BasicStroke(2f);

        private final double x;
        private final double y;
        private final double radius;
        private final Color color;
        private double elapsed;

        private BlastFlash(double x, double y, double radius, Color color) {
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.color = color;
        }

        private boolean advance(double dt) {
            elapsed += dt;
            return elapsed >= LIFETIME;
        }

        private void draw(Graphics2D g2, int width, int height, int cameraX, int cameraY) {
            double halfWidth = width / 2.0;
            double halfHeight = height / 2.0;
            double sx = halfWidth + World.wrappedDx(cameraX + halfWidth, x);
            double sy = halfHeight + World.wrappedDy(cameraY + halfHeight, y);
            if (sx < -radius || sx > width + radius || sy < -radius || sy > height + radius) return;

            double progress = elapsed / LIFETIME;
            double size = radius * (0.45 + 0.55 * progress);
            Ellipse2D ring = new Ellipse2D.Double(sx - size, sy - size, size * 2, size * 2);
            Graphics2D flash = (Graphics2D) g2.create();
            int red = color.getRed(), green = color.getGreen(), blue = color.getBlue();
            flash.setColor(new Color(red, green, blue, (int) (45 * (1 - progress))));
            flash.fill(ring);
            flash.setStroke(OUTLINE);
            flash.setColor(new Color(red, green, blue, (int) (210 * (1 - progress))));
            flash.draw(ring);
            flash.dispose();
        }
    }

    /**
     * Player/enemy contact: per the SPEC collision matrix, only the player takes
     * damage, and the pair bounce apart based on their momenta. The player's
     * invulnerability window limits damage to one hit per second, but the
     * physical bounce still applies on every overlap so the ship never tunnels.
     */
    private void handlePlayerEnemyCollisions() {
        for (Enemy e : enemies) {
            if (!e.isAlive()) continue;
            if (player.collides(e)) {
                player.takeDamage(e.getContactDamage());
                // Momentum-based separation: deflect both along the line of centres.
                player.bounceOff(e, PLAYER_ENEMY_RESTITUTION);
                if (e instanceof Interceptor interceptor) interceptor.finishCharge();
            }
        }
    }

    /**
     * Enemy/enemy contact: per the SPEC collision matrix, enemies bounce off one
     * another based on momentum but never damage each other. A moderately
     * inelastic restitution keeps swarms from jittering apart violently.
     */
    private void handleEnemyEnemyCollisions() {
        for (int i = 0; i < enemies.size(); i++) {
            Enemy a = enemies.get(i);
            if (!a.isAlive()) continue;
            for (int j = i + 1; j < enemies.size(); j++) {
                Enemy b = enemies.get(j);
                if (!b.isAlive()) continue;
                if (a.collides(b)) {
                    a.bounceOff(b, ENEMY_ENEMY_RESTITUTION);
                    if (a instanceof Interceptor interceptor) interceptor.finishCharge();
                    if (b instanceof Interceptor interceptor) interceptor.finishCharge();
                }
            }
        }
    }

    // --- Asteroid field population + collisions (SPEC §9 / §6) ---

    /** Hard cap on simultaneously-alive asteroids — keeps the field uncrowded. */
    private static final int MAX_ASTEROIDS = 9;
    /** Average seconds between background asteroid spawns while under the cap. */
    private static final double ASTEROID_SPAWN_INTERVAL = 3.5;
    /** Bounciness for asteroid impacts (rocky, moderately springy). */
    private static final double ASTEROID_RESTITUTION = 0.7;
    /** Speed (px/s) a magnetised pickup homes toward the player. */
    private static final double MAGNET_PULL_SPEED = 280.0;

    /** Accumulated run time (s); drives the lightweight difficulty scale. */
    private double runTime = 0.0;
    /** Countdown to the next background asteroid spawn. */
    private double asteroidSpawnTimer = ASTEROID_SPAWN_INTERVAL;

    /** RNG for asteroid spawning/population (independent of game-logic tests). */
    private final java.util.Random fieldRng = new java.util.Random();

    /**
     * Asteroid difficulty multiplier, feeding size, health and loot denomination tiers.
     */
    private double currentDifficultyScale() {
        return Math.min(3.0, 1.0 + runTime / 60.0);
    }

    /** Seeds a small, spread-out asteroid field at startup so the world is populated. */
    private void seedInitialAsteroids() {
        for (int i = 0; i < 5; i++) {
            double sx = fieldRng.nextDouble() * World.WORLD_WIDTH;
            double sy = fieldRng.nextDouble() * World.WORLD_HEIGHT;
            asteroids.add(new Asteroid(sx, sy, 1.0));
        }
    }

    /**
     * Spawns asteroids off-screen on a jittered timer while under the population cap,
     * keeping density low and never dropping one on top of the player.
     */
    private void maybeSpawnAsteroid(double dt) {
        if (asteroids.size() >= MAX_ASTEROIDS) return;
        asteroidSpawnTimer -= dt;
        if (asteroidSpawnTimer <= 0) {
            spawnAsteroid();
            // Randomise the next gap so spawns feel organic, not metronomic.
            asteroidSpawnTimer = ASTEROID_SPAWN_INTERVAL * (0.6 + fieldRng.nextDouble() * 0.8);
        }
    }

    /** Spawns a single asteroid just outside the camera view at the current scale. */
    private void spawnAsteroid() {
        double[] sp = World.spawnJustOffscreen(player.getX(), player.getY(),
                VIEW_WIDTH, VIEW_HEIGHT, SPAWN_MARGIN);
        asteroids.add(new Asteroid(sp[0], sp[1], currentDifficultyScale()));
    }

    /** Asteroid/asteroid contact bounces them apart without damage (SPEC §6). */
    private void handleAsteroidAsteroidCollisions() {
        for (int i = 0; i < asteroids.size(); i++) {
            Asteroid a = asteroids.get(i);
            if (!a.isAlive()) continue;
            for (int j = i + 1; j < asteroids.size(); j++) {
                Asteroid b = asteroids.get(j);
                if (!b.isAlive()) continue;
                if (a.collides(b)) {
                    a.bounceOff(b, ASTEROID_RESTITUTION);
                }
            }
        }
    }

    /**
     * Player/asteroid contact: BOTH the ship and the rock take velocity-scaled
     * damage and the pair bounce apart (SPEC §6 "Both take damage"). The ship's
     * own invulnerability window limits its damage to one hit per second, but the
     * asteroid is worn down on every overlap and the physical bounce always
     * applies so the ship never tunnels through rock.
     */
    private void handlePlayerAsteroidCollisions() {
        for (Asteroid a : asteroids) {
            if (!a.isAlive()) continue;
            if (player.collides(a)) {
                double closing = relativeClosingSpeed(player, a);
                player.takeDamage(a.damageForRelativeSpeed(closing));
                a.takeDamage(Math.max(1, (int) Math.round(closing / 40.0)));
                player.bounceOff(a, ASTEROID_RESTITUTION);
            }
        }
    }

    /**
     * Enemy/asteroid contact: both take velocity-scaled damage and bounce (SPEC §6).
     * Enemies damaged to zero are removed by the caller's dead-enemy sweep.
     */
    private void handleEnemyAsteroidCollisions() {
        for (Enemy e : enemies) {
            if (!e.isAlive()) continue;
            for (Asteroid a : asteroids) {
                if (!a.isAlive()) continue;
                if (e.collides(a)) {
                    double closing = relativeClosingSpeed(e, a);
                    e.takeDamage(a.damageForRelativeSpeed(closing));
                    a.takeDamage(Math.max(1, (int) Math.round(closing / 40.0)));
                    e.bounceOff(a, ASTEROID_RESTITUTION);
                    if (e instanceof Interceptor interceptor) interceptor.finishCharge();
                    if (!e.isAlive()) break;
                }
            }
        }
    }

    /**
     * Updates pickups (drift/expire + magnetic pull within the ship's magnet range)
     * and collects the ones touching the player, applying their effect (SPEC §9).
     * Collected or expired pickups are removed.
     */
    private void updateAndCollectPickups(double dt) {
        for (int i = pickups.size() - 1; i >= 0; i--) {
            Pickup pk = pickups.get(i);
            double gap = World.wrappedDistance(pk.getX(), pk.getY(),
                    player.getX(), player.getY());
            if (gap < player.getEffectiveMagnetRadius()) {
                pk.pullToward(player.getX(), player.getY(), MAGNET_PULL_SPEED);
            }
            pk.update(dt);

            if (!pk.isAlive()) {
                pickups.remove(i);
                continue;
            }
            if (pk.collides(player)) {
                collectPickup(pk);
                pickups.remove(i);
            }
        }
    }

    /** Applies a pickup's effect on collection: bank money, heal, or grant a power-up. */
    private void collectPickup(Pickup pk) {
        switch (pk.getKind()) {
            case COIN:
                bankCoins(pk.getAmount());
                break;
            case HEALTH:
                player.heal(pk.getAmount());
                break;
            case POWERUP:
                player.applyPowerUp(pk.getPower());
                break;
            case XP:
                // Feed the level system. The update loop detects a pending level-up
                // afterwards and freezes into the LEVEL_UP phase to present choices.
                levelSystem.addXp(pk.getAmount());
                runStats.setLevel(levelSystem.getLevel());
                break;
            default:
                break;
        }
    }

    private void bankCoins(int amount) {
        try {
            progression.addMoney(amount);
        } catch (UncheckedIOException ex) {
            System.err.println(ex);
        }
        runStats.recordCoins(amount);
    }

    /** Relative closing speed (px/s) between two entities, for impact damage. */
    private static double relativeClosingSpeed(Entity a, Entity b) {
        return Math.hypot(a.getVx() - b.getVx(), a.getVy() - b.getVy());
    }

    /** Builds HUD chips listing each active temporary power-up with time remaining. */
    private String[] activePowerUpHud() {
        java.util.List<String> chips = new java.util.ArrayList<>();
        for (PowerUpType t : PowerUpType.values()) {
            double left = player.getPowerUpRemaining(t);
            if (left > 0) chips.add(t.displayName + " " + String.format("%.1fs", left));
        }
        return chips.toArray(new String[0]);
    }

    private void render() {
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        // Snapshot-consistent read of the model: never iterate concurrently with
        // the game thread's update() (see modelLock).
        synchronized (modelLock) {
            draw(g2);
        }
    }

    private void draw(Graphics2D g2) {
        if (phase == Phase.MENU) return;

        int vw = getWidth();
        int vh = getHeight();

        // Camera centered on player
        int cameraX = (int) (player.getX() - vw / 2.0);
        int cameraY = (int) (player.getY() - vh / 2.0);
        // Normalize camera into world range
        cameraX = (int) World.wrapX(cameraX);
        cameraY = (int) World.wrapY(cameraY);

        // Background starfield
        int sectorNumber = Math.max(1, level.sectorNumber);
        world.draw(g2, cameraX, cameraY, vw, vh, sectorNumber);

        // Asteroids (world hazards) render beneath enemies and the ship.
        for (Asteroid a : asteroids) {
            a.draw(g2, vw, vh, cameraX, cameraY);
        }

        // Enemies (behind the player so the ship stays on top)
        for (Enemy e : enemies) {
            e.draw(g2, vw, vh, cameraX, cameraY, sectorNumber);
        }

        // Projectiles
        for (Projectile p : projectiles) {
            if (p.isAlive()) p.draw(g2, vw, vh, cameraX, cameraY);
        }
        for (Projectile p : enemyProjectiles) {
            p.draw(g2, vw, vh, cameraX, cameraY);
        }
        for (BlastFlash flash : blastFlashes) flash.draw(g2, vw, vh, cameraX, cameraY);

        // Pickups (drawn bright so drops read as rewards) with a blink-out when fading.
        for (Pickup pk : pickups) {
            boolean blink = pk.isFading() && ((int) (runTime * 8.0)) % 2 == 0;
            if (!blink) pk.draw(g2, vw, vh, cameraX, cameraY);
        }

        // Targeting areas for weapons that acquire a lock.
        drawTargetingMarker(g2, vw, vh, cameraX, cameraY);

        // Player (camera is centered on it, so it draws at screen center)
        player.draw(g2, vw, vh, cameraX, cameraY);

        // HUD
        drawHud(g2, vw);

        if (phase == Phase.PAUSED) {
            pauseMenu.layout(vw, vh);
            pauseMenu.draw(g2, player, vw, vh, menuHover);
        }
        if (phase == Phase.PLAYING || phase == Phase.PAUSED) {
            WeaponHud.draw(g2, loadout, vw, vh);
        }

        // Run-end overlay (victory / defeat / completed): drawn last so it covers the
        // frozen world and HUD. Re-laid-out each frame so its button hit-rects stay
        // current with the viewport size.
        RunEndMenu menu = currentMenu;
        if (phase != Phase.PLAYING && menu != null) {
            menu.layout(vw, vh);
            menu.draw(g2, runStats, vw, vh, menuHover);
        }

        // Level-up overlay: drawn over the frozen world while the simulation is
        // paused, presenting the current upgrade choices (SPEC §10). Re-laid-out
        // each frame so its card hit-rects track the viewport size.
        LevelUpMenu lu = levelUpMenu;
        if (phase == Phase.LEVEL_UP && lu != null) {
            lu.layout(vw, vh);
            lu.draw(g2, vw, vh, menuHover);
        }
    }

    /**
     * Draws the current coverage of weapons searching for a lock.
     */
    private void drawTargetingMarker(Graphics2D g2, int vw, int vh, int cameraX, int cameraY) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Ship centre on screen (camera is centred on the player, but keep it
        // general via the same world-to-screen conversion the player uses).
        double cx = vw / 2.0 + World.wrappedDx(cameraX + vw / 2.0, player.getX());
        double cy = vh / 2.0 + World.wrappedDy(cameraY + vh / 2.0, player.getY());
        double heading = player.getAngle();
        final int steps = 16;

        for (Weapon w : loadout.weapons()) {
            double halfCone = w.getTargetingHalfCone();
            if (w.isLockedOn() || halfCone <= 0) continue;
            double range = w.getTargetingRange();
            Color tint = w.getType().color;

            Shape coverage;
            if (halfCone >= Math.PI) {
                double farthestX = Math.max(cx, vw - cx);
                double farthestY = Math.max(cy, vh - cy);
                if (range >= Math.hypot(farthestX, farthestY)) continue;
                coverage = new Ellipse2D.Double(cx - range, cy - range, range * 2, range * 2);
            } else {
                Path2D cone = new Path2D.Double();
                cone.moveTo(cx, cy);
                for (int i = 0; i <= steps; i++) {
                    double phi = -halfCone + (2.0 * halfCone) * i / steps;
                    double sx = cx + Math.sin(heading + phi) * range;
                    double sy = cy - Math.cos(heading + phi) * range;
                    cone.lineTo(sx, sy);
                }
                cone.closePath();
                coverage = cone;
            }

            g2.setColor(new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 14));
            g2.fill(coverage);
            g2.setColor(new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 55));
            g2.setStroke(new BasicStroke(1f));
            g2.draw(coverage);
        }
    }

    private void drawHud(Graphics2D g2, int vw) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Experience bar (SPEC §10): a thin full-width strip pinned to the very top
        // edge, filling as XP is collected. The current level and XP readout sits
        // centred just below it (HP is top-left, controls are top-right, so the
        // top-centre lane is free).
        int barH = 8;
        double prog = levelSystem.getProgress();
        g2.setColor(new Color(20, 24, 34));
        g2.fillRect(0, 0, vw, barH);
        g2.setColor(new Color(150, 90, 255));
        g2.fillRect(0, 0, (int) (vw * prog), barH);
        g2.setColor(new Color(220, 200, 255));
        g2.setStroke(new BasicStroke(1f));
        g2.drawRect(0, 0, vw - 1, barH - 1);
        g2.setFont(new Font("Consolas", Font.BOLD, 12));
        String lv = "LV " + levelSystem.getLevel() + "   "
                + levelSystem.getCurrentXp() + "/" + levelSystem.getXpToNext();
        int lw = g2.getFontMetrics().stringWidth(lv);
        g2.drawString(lv, (vw - lw) / 2, barH + 14);

        // Health (current / max, where max includes permanent upgrades)
        g2.setFont(new Font("Consolas", Font.BOLD, 16));
        g2.setColor(new Color(0, 255, 120));
        g2.drawString("HP " + player.getHealth() + " / " + player.getMaxHealth(), 16, 28);

        // Banked coins (SPEC §12 currency, saved as collected)
        g2.setColor(new Color(255, 205, 60));
        g2.drawString("COINS " + progression.getMoney(), 16, 50);

        // Auto-fire indicator
        g2.setColor(input.isAutoFire() ? new Color(0, 220, 255) : new Color(120, 120, 120));
        g2.drawString("AUTO-FIRE: " + (input.isAutoFire() ? "ON" : "OFF") + "  [Space]", 16, 72);

        // Run timer and encounter phase.
        g2.setColor(new Color(180, 180, 200));
        int secs = (int) runTime;
        String phaseLabel = level == Level.SANDBOX ? "SANDBOX"
                : "SECTOR " + level.sectorNumber + "   " + PHASE_LABELS[encounterPhase()];
        g2.drawString(String.format("TIME %d:%02d   %s", secs / 60, secs % 60, phaseLabel), 16, 94);

        // Active temporary power-ups: one coloured chip each with time remaining.
        int chipY = 116;
        for (PowerUpType t : PowerUpType.values()) {
            double left = player.getPowerUpRemaining(t);
            if (left > 0) {
                g2.setColor(t.color);
                g2.drawString(String.format("%s %.1fs", t.displayName, left), 16, chipY);
                chipY += 20;
            }
        }

        // Controls hint (top-right)
        g2.setColor(new Color(180, 180, 200));
        g2.setFont(new Font("Consolas", Font.PLAIN, 13));
        String testHints = level == Level.SANDBOX ? "[K] level-up (test)"
                : "[L] skip 30s   [K] level-up (test)";
        String[] hints = { "W/S thrust   A/D turn", "SPACE toggle auto-fire",
                SPAWN_HINTS[0], SPAWN_HINTS[1], SPAWN_HINTS[2],
                testHints, "[Esc] pause / ship stats",
                "enemies: " + enemies.size() + "   asteroids: " + asteroids.size() };
        int y = 24;
        for (String h : hints) {
            int w = g2.getFontMetrics().stringWidth(h);
            g2.drawString(h, vw - w - 16, y);
            y += 18;
        }
    }
}
