import static org.junit.jupiter.api.Assertions.*;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GamePanelProgressionTest {

    @TempDir
    Path saveDirectory;

    @Test
    void pickupPersistsDuringPlayAndThroughASecondRun() throws Exception {
        Path save = saveDirectory.resolve("progression.sav");
        GamePanel game = new GamePanel(new ProgressionManager(save));
        startRun(game);
        collectCoin(game, 25);

        RunStats stats = (RunStats) field(game, "runStats");
        assertEquals(25, stats.getCoinsCollected());
        assertEquals(25, new ProgressionManager(save).getMoney());

        SwingUtilities.invokeAndWait(game::showMainMenu);
        startRun(game);
        assertEquals(0, stats.getCoinsCollected());
        collectCoin(game, 5);
        assertEquals(5, stats.getCoinsCollected());
        assertEquals(30, new ProgressionManager(save).getMoney());
    }

    @Test
    void returningToTitleRetriesAnUnsavedPickupOnce() throws Exception {
        Path saveParent = saveDirectory.resolve("occupied");
        Path save = saveParent.resolve("progression.sav");
        ProgressionManager progression = new ProgressionManager(save);
        Files.createFile(saveParent);
        GamePanel game = new GamePanel(progression);
        startRun(game);
        collectCoin(game, 25);

        assertEquals(25, progression.getMoney());
        assertTrue(progression.hasUnsavedChanges());
        Files.delete(saveParent);
        SwingUtilities.invokeAndWait(game::showMainMenu);

        assertFalse(progression.hasUnsavedChanges());
        assertEquals(25, new ProgressionManager(save).getMoney());
    }

    @Test
    void savedUpgradesAffectThrustDamageAndFireRateOnEveryRun() throws Exception {
        Path save = saveDirectory.resolve("progression.sav");
        ProgressionManager purchases = new ProgressionManager(save);
        purchases.addMoney(200);
        assertTrue(purchases.purchase("acceleration"));
        assertTrue(purchases.purchase("damage"));
        assertTrue(purchases.purchase("fire_rate"));

        GamePanel stockGame = new GamePanel();
        startRun(stockGame);
        Opening stock = playOpening(stockGame);

        GamePanel upgradedGame = new GamePanel(new ProgressionManager(save));
        startRun(upgradedGame);
        Opening upgraded = playOpening(upgradedGame);
        assertTrue(upgraded.thrustSpeed() > stock.thrustSpeed());
        assertTrue(upgraded.shotDamage() > stock.shotDamage());
        assertTrue(upgraded.stepsBetweenShots() < stock.stepsBetweenShots());

        Player player = (Player) field(upgradedGame, "player");
        player.applyStat(StatType.GLOBAL_DAMAGE, 100);
        player.applyStat(StatType.FIRE_RATE, 100);
        SwingUtilities.invokeAndWait(upgradedGame::showMainMenu);
        startRun(upgradedGame);
        assertEquals(upgraded, playOpening(upgradedGame));
    }

    private record Opening(double thrustSpeed, int shotDamage, int stepsBetweenShots) { }

    private static Opening playOpening(GamePanel game) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            KeyEvent forward = new KeyEvent(game, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_W, 'w');
            for (KeyListener listener : game.getKeyListeners()) listener.keyPressed(forward);
        });
        update(game, 0.05);

        Player player = (Player) field(game, "player");
        double thrustSpeed = Math.hypot(player.getVx(), player.getVy());
        List<?> shots = (List<?>) field(game, "projectiles");
        assertEquals(1, shots.size());
        int shotDamage = ((Projectile) shots.get(0)).getDamage();
        for (int steps = 1; steps <= 40; steps++) {
            update(game, 0.01);
            if (shots.size() > 1) return new Opening(thrustSpeed, shotDamage, steps);
        }
        return fail("Pulse Cannon never fired its second shot");
    }

    private static void startRun(GamePanel game) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            clickButton(game, "Level Select");
            clickButton(game, "Sector 1");
        });
        // The initial asteroid field is random and can affect a pickup or opening shot.
        ((List<?>) field(game, "asteroids")).clear();
    }

    private static void clickButton(Container menu, String label) {
        JButton button = findVisibleButton(menu, label);
        assertNotNull(button, "Missing visible button: " + label);
        button.doClick(0);
    }

    private static JButton findVisibleButton(Container menu, String label) {
        for (Component child : menu.getComponents()) {
            if (!child.isVisible()) continue;
            if (child instanceof JButton button && label.equals(button.getText())) return button;
            if (child instanceof Container nested) {
                JButton match = findVisibleButton(nested, label);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static void collectCoin(GamePanel game, int coins) throws ReflectiveOperationException {
        Player player = (Player) field(game, "player");
        @SuppressWarnings("unchecked")
        List<Pickup> pickups = (List<Pickup>) field(game, "pickups");
        pickups.add(Pickup.coin(player.getX(), player.getY(), coins));
        update(game, 0.0);
    }

    private static void update(GamePanel game, double dt) throws ReflectiveOperationException {
        Method update = GamePanel.class.getDeclaredMethod("update", double.class);
        update.setAccessible(true);
        update.invoke(game, dt);
    }

    private static Object field(GamePanel game, String name) throws ReflectiveOperationException {
        Field field = GamePanel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(game);
    }
}
