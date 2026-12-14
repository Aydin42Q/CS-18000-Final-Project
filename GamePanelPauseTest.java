import static org.junit.jupiter.api.Assertions.*;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class GamePanelPauseTest {

    @Test
    void escapeFreezesTheRunUntilPressedAgain() throws Exception {
        GamePanel game = startRun();
        Player player = (Player) field(game, "player");
        InputHandler input = (InputHandler) field(game, "input");
        player.applyPowerUp(PowerUpType.RAPID_FIRE);
        tap(game, KeyEvent.VK_SPACE);
        key(game, KeyEvent.VK_W, false);
        update(game, 0.05);
        assertTrue(Math.hypot(player.getVx(), player.getVy()) > 0.0);
        double runTime = (double) field(game, "runTime");
        double rapidFireTime = player.getPowerUpRemaining(PowerUpType.RAPID_FIRE);
        double x = player.getX();
        double y = player.getY();

        key(game, KeyEvent.VK_ESCAPE, false);
        key(game, KeyEvent.VK_ESCAPE, false);
        key(game, KeyEvent.VK_ESCAPE, true);
        key(game, KeyEvent.VK_W, true);
        tap(game, KeyEvent.VK_K);
        tap(game, KeyEvent.VK_L);
        tap(game, KeyEvent.VK_SPACE);
        update(game, 1.0);

        assertEquals("PAUSED", field(game, "phase").toString());
        assertEquals(runTime, (double) field(game, "runTime"));
        assertEquals(rapidFireTime, player.getPowerUpRemaining(PowerUpType.RAPID_FIRE));
        assertEquals(x, player.getX());
        assertEquals(y, player.getY());
        assertFalse(input.isAutoFire());

        tap(game, KeyEvent.VK_ESCAPE);
        update(game, 0.05);

        assertEquals("PLAYING", field(game, "phase").toString());
        assertEquals(runTime + 0.05, (double) field(game, "runTime"), 1e-9);
        assertEquals(rapidFireTime - 0.05, player.getPowerUpRemaining(PowerUpType.RAPID_FIRE), 1e-9);
        assertFalse(input.isAutoFire());
    }

    @Test
    void pauseResumesThePendingLevelUpWithoutChangingItsOffers() throws Exception {
        GamePanel game = startRun();
        WeaponLoadout loadout = (WeaponLoadout) field(game, "loadout");
        assertEquals(1, loadout.size());
        assertTrue(loadout.has(WeaponType.PULSE_CANNON));

        tap(game, KeyEvent.VK_K);
        update(game, 0.0);
        LevelUpMenu menu = (LevelUpMenu) field(game, "levelUpMenu");
        assertNotNull(menu);
        List<UpgradeOption> offers = menu.getOptions();
        // The starter is the only owned weapon, so at least one of the two weapon offers is new.
        int index = offers.get(0).category == UpgradeOption.Category.NEW_WEAPON ? 0 : 1;
        WeaponType type = offers.get(index).weaponType;

        tap(game, KeyEvent.VK_ESCAPE);
        tap(game, KeyEvent.VK_1 + index);
        tap(game, KeyEvent.VK_R);
        double runTime = (double) field(game, "runTime");
        update(game, 1.0);
        assertEquals("PAUSED", field(game, "phase").toString());
        assertEquals(runTime, (double) field(game, "runTime"));
        assertEquals(1, loadout.size());

        clickResume(game);
        update(game, 0.5);

        assertEquals("LEVEL_UP", field(game, "phase").toString());
        assertEquals(runTime, (double) field(game, "runTime"));
        assertSame(menu, field(game, "levelUpMenu"));
        assertEquals(offers, menu.getOptions());
        assertTrue(menu.isRerollAvailable());
        assertEquals(1, loadout.size());

        tap(game, KeyEvent.VK_1 + index);
        update(game, 0.0);
        assertEquals("PLAYING", field(game, "phase").toString());
        assertEquals(2, loadout.size());
        assertEquals(type, loadout.weapons().get(1).getType());
    }

    private static GamePanel startRun() throws Exception {
        GamePanel game = new GamePanel();
        Method start = GamePanel.class.getDeclaredMethod("startRun", GamePanel.Level.class);
        start.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> {
            try {
                game.setSize(GamePanel.VIEW_WIDTH, GamePanel.VIEW_HEIGHT);
                start.invoke(game, GamePanel.Level.SECTOR_ONE);
            } catch (ReflectiveOperationException ex) {
                throw new AssertionError(ex);
            }
        });
        // Avoid random asteroid contacts affecting this input and timer test.
        ((List<?>) field(game, "asteroids")).clear();
        return game;
    }

    private static void tap(GamePanel game, int code) throws Exception {
        key(game, code, false);
        key(game, code, true);
    }

    private static void clickResume(GamePanel game) throws Exception {
        PauseMenu menu = (PauseMenu) field(game, "pauseMenu");
        SwingUtilities.invokeAndWait(() -> {
            // Position inside Resume at the standard game viewport.
            int x = 300;
            int y = 555;
            assertEquals(PauseMenu.Action.RESUME, menu.actionAt(x, y));
            game.dispatchEvent(new MouseEvent(game, MouseEvent.MOUSE_CLICKED, 0, 0,
                    x, y, 1, false, MouseEvent.BUTTON1));
        });
    }

    private static void key(GamePanel game, int code, boolean released) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            int kind = released ? KeyEvent.KEY_RELEASED : KeyEvent.KEY_PRESSED;
            KeyEvent event = new KeyEvent(game, kind, 0, 0, code, KeyEvent.CHAR_UNDEFINED);
            for (KeyListener listener : game.getKeyListeners()) {
                if (released) listener.keyReleased(event);
                else listener.keyPressed(event);
            }
            if (event.isConsumed()) return;
            KeyStroke stroke = KeyStroke.getKeyStroke(code, 0, released);
            Object binding = game.getInputMap(JComponent.WHEN_FOCUSED).get(stroke);
            Action action = binding == null ? null : game.getActionMap().get(binding);
            if (action != null) action.actionPerformed(new ActionEvent(game, ActionEvent.ACTION_PERFORMED, ""));
        });
    }

    private static void update(GamePanel game, double dt) throws Exception {
        Method update = GamePanel.class.getDeclaredMethod("update", double.class);
        update.setAccessible(true);
        update.invoke(game, dt);
    }

    private static Object field(GamePanel game, String name) throws Exception {
        Field field = GamePanel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(game);
    }
}
