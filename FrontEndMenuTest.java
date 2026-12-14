import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Exercises the permanent upgrade shop through the main menu (SPEC §3 and §12). */
class FrontEndMenuTest {
    @TempDir
    Path tempDir;

    @Test
    void purchasingUpdatesTheShopAndSurvivesRelaunch() throws Exception {
        Path saveFile = tempDir.resolve("progression.sav");
        ProgressionManager progression = new ProgressionManager(saveFile);
        progression.addMoney(95);

        SwingUtilities.invokeAndWait(() -> {
            GamePanel game = new GamePanel(progression);
            button(game, "Upgrades").doClick(0);
            assertLabel(game, "Coins: 95");
            assertLabel(game, "Ion Thrusters");
            assertLabel(game, "Thrust Boost");
            assertLabel(game, "Gyro Stabilizer");

            button(game, "Weapons").doClick(0);
            assertLabel(game, "Coins: 95");
            assertLabel(game, "Weapon Amplifiers");
            assertLabel(game, "Rapid Cycling");
            assertLabel(game, "Overdrive Cell");

            button(game, "Survival").doClick(0);
            assertLabel(game, "Reinforced Hull");
            assertLabel(game, "Cargo Magnet");
            assertLabel(game, "Shield Emitters");

            AbstractButton hull = button(game, "Buy for 50 coins");
            assertTrue(hull.isEnabled());
            hull.doClick(0);

            assertLabel(game, "Coins: 45");
            assertLabel(game, "Rank 1 / 5");
            assertLabel(game, "Reinforced Hull upgraded to rank 1.");
            AbstractButton nextHull = button(game, "75 coins required");
            assertFalse(nextHull.isEnabled());
            nextHull.doClick(0);
            assertEquals(45, progression.getMoney());
            assertEquals(1, progression.getRank("health"));

            button(game, "Back").doClick(0);
            assertTrue(button(game, "Level Select").isEnabled());
        });

        ProgressionManager reloaded = new ProgressionManager(saveFile);
        SwingUtilities.invokeAndWait(() -> {
            GamePanel game = new GamePanel(reloaded);
            button(game, "Upgrades").doClick(0);
            assertLabel(game, "Coins: 45");
            assertTrue(button(game, "Buy for 40 coins").isEnabled());
            button(game, "Survival").doClick(0);
            assertLabel(game, "Rank 1 / 5");
        });
    }

    @Test
    void titleCoinShortcutGrantsAndSavesTwentyFiveCoinsPerRelease() throws Exception {
        Path saveFile = tempDir.resolve("progression.sav");
        ProgressionManager progression = new ProgressionManager(saveFile);
        KeyStroke releaseC = KeyStroke.getKeyStroke("released C");

        SwingUtilities.invokeAndWait(() -> {
            GamePanel game = new GamePanel(progression);
            assertLabel(game, "C");
            assertLabel(game, "Add 25 coins (testing)");

            Runnable grantCoins = ancestorKeyAction(button(game, "Level Select"), releaseC);
            assertNotNull(grantCoins);
            grantCoins.run();
            assertEquals(25, progression.getMoney());
            assertLabel(game, "Coins: 25");
            grantCoins.run();
            assertEquals(50, progression.getMoney());
            assertLabel(game, "Coins: 50");

            button(game, "Upgrades").doClick(0);
            assertNull(ancestorKeyAction(button(game, "Flight"), releaseC));
            assertLabel(game, "Coins: 50");
        });

        assertEquals(50, new ProgressionManager(saveFile).getMoney());
    }

    private static Runnable ancestorKeyAction(Component target, KeyStroke key) {
        for (Container parent = target.getParent(); parent != null; parent = parent.getParent()) {
            if (!(parent instanceof JComponent component)) continue;
            Object actionKey = component.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                    .get(key);
            if (actionKey == null) continue;
            Action action = component.getActionMap().get(actionKey);
            if (action != null && action.isEnabled()) {
                return () -> action.actionPerformed(
                        new ActionEvent(component, ActionEvent.ACTION_PERFORMED, key.toString()));
            }
        }
        return null;
    }

    private static AbstractButton button(Container root, String text) {
        return visibleComponents(root, AbstractButton.class).stream()
                .filter(button -> text.equals(button.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing visible button: " + text));
    }

    private static void assertLabel(Container root, String text) {
        assertTrue(visibleComponents(root, JLabel.class).stream()
                .anyMatch(label -> text.equals(label.getText())), "Missing visible label: " + text);
    }

    private static <T extends Component> List<T> visibleComponents(Container root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (!child.isVisible()) continue;
            if (type.isInstance(child)) found.add(type.cast(child));
            if (child instanceof Container container) found.addAll(visibleComponents(container, type));
        }
        return found;
    }
}
