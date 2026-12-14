import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.util.List;

/** Draws the run's equipped weapons in acquisition order. */
final class WeaponHud {
    private static final int MARGIN = 16;
    private static final int GAP = 8;
    private static final int SLOT_WIDTH = 132;
    private static final int SLOT_HEIGHT = 50;
    private static final Color SLOT_BG = new Color(10, 12, 30, 230);
    private static final Color EMPTY_BORDER = new Color(74, 80, 111);
    private static final Color MUTED_TEXT = new Color(170, 175, 205);
    private static final Color WEAPON_NAME = new Color(235, 238, 250);
    private static final Font LABEL_FONT = new Font("Consolas", Font.BOLD, 12);
    private static final Font NAME_FONT = new Font("Consolas", Font.BOLD, 13);
    private static final Font DETAIL_FONT = new Font("Consolas", Font.PLAIN, 12);

    private WeaponHud() {}

    static void draw(Graphics2D g2, WeaponLoadout loadout, int width, int height) {
        int slotCount = WeaponLoadout.MAX_WEAPONS;
        int fullWidth = slotCount * SLOT_WIDTH + (slotCount - 1) * GAP;
        int columns = width >= fullWidth + 2 * MARGIN ? slotCount : slotCount / 2;
        int slotWidth = Math.min(SLOT_WIDTH, (width - 2 * MARGIN - (columns - 1) * GAP) / columns);
        int rows = (slotCount + columns - 1) / columns;
        int x = (width - columns * slotWidth - (columns - 1) * GAP) / 2;
        int y = height - MARGIN - rows * SLOT_HEIGHT - (rows - 1) * GAP;
        if (slotWidth <= 0 || y < 24) return;

        Graphics2D hud = (Graphics2D) g2.create();
        hud.setStroke(new BasicStroke(1f));
        hud.setFont(LABEL_FONT);
        hud.setColor(MUTED_TEXT);
        hud.drawString("WEAPONS", x, y - 8);

        List<Weapon> weapons = loadout.weapons();
        for (int i = 0; i < slotCount; i++) {
            int slotX = x + (i % columns) * (slotWidth + GAP);
            int slotY = y + (i / columns) * (SLOT_HEIGHT + GAP);
            Weapon weapon = i < weapons.size() ? weapons.get(i) : null;
            drawSlot(hud, slotX, slotY, slotWidth, weapon);
        }
        hud.dispose();
    }

    private static void drawSlot(Graphics2D g2, int x, int y, int width, Weapon weapon) {
        Color accent = weapon == null ? EMPTY_BORDER : weapon.getType().color;
        g2.setColor(SLOT_BG);
        g2.fillRoundRect(x, y, width, SLOT_HEIGHT, 10, 10);
        g2.setColor(accent);
        g2.drawRoundRect(x, y, width, SLOT_HEIGHT, 10, 10);

        int centerX = x + width / 2;
        if (weapon == null) {
            g2.setColor(MUTED_TEXT);
            g2.setFont(DETAIL_FONT);
            drawCentered(g2, "Empty", centerX, y + 29);
            return;
        }

        g2.setFont(NAME_FONT);
        g2.setColor(WEAPON_NAME);
        drawCentered(g2, weapon.getType().displayName, centerX, y + 21);
        g2.setFont(DETAIL_FONT);
        g2.setColor(accent);
        drawCentered(g2, "Rank " + weapon.getRank(), centerX, y + 38);
    }

    private static void drawCentered(Graphics2D g2, String label, int centerX, int y) {
        g2.drawString(label, centerX - g2.getFontMetrics().stringWidth(label) / 2, y);
    }
}
