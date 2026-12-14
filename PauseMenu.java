import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Ship inspection and run controls displayed while gameplay is paused. */
final class PauseMenu {
    enum Action { RESUME, MAIN_MENU }

    private static final int WIDTH = 600;
    private static final int HEIGHT = 500;
    private static final int PAD = 28;
    private static final Color ACCENT = RunEndMenu.NEON_CYAN;
    private static final Color TEXT = new Color(235, 238, 250);
    private static final Color MUTED = new Color(170, 175, 205);
    private static final Color RULE = new Color(61, 69, 104);
    private static final Font LABEL = new Font("Consolas", Font.BOLD, 13);
    private static final Font BODY = new Font("Consolas", Font.PLAIN, 15);
    private static final Font TITLE = new Font("Consolas", Font.BOLD, 32);

    private final Rectangle resumeButton = new Rectangle(PAD, 435, 158, 40);
    private final Rectangle menuButton = new Rectangle(WIDTH - PAD - 132, 435, 132, 40);
    private double x, y, scale;

    void layout(int width, int height) {
        scale = Math.max(0, Math.min(1, Math.min((width - 32.0) / WIDTH, (height - 176.0) / HEIGHT)));
        x = (width - WIDTH * scale) / 2;
        y = (height - HEIGHT * scale) / 2;
    }

    int buttonIndexAt(int mouseX, int mouseY) {
        if (scale == 0) return -1;
        double panelX = (mouseX - x) / scale;
        double panelY = (mouseY - y) / scale;
        if (resumeButton.contains(panelX, panelY)) return 0;
        if (menuButton.contains(panelX, panelY)) return 1;
        return -1;
    }

    Action actionAt(int mouseX, int mouseY) {
        return switch (buttonIndexAt(mouseX, mouseY)) {
            case 0 -> Action.RESUME;
            case 1 -> Action.MAIN_MENU;
            default -> null;
        };
    }

    void draw(Graphics2D g2, Player player, int width, int height, int hoveredButton) {
        if (scale == 0) return;
        Graphics2D g = (Graphics2D) g2.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(3, 3, 16, 185));
        g.fillRect(0, 0, width, height);
        g.translate(x, y);
        g.scale(scale, scale);

        g.setColor(new Color(10, 12, 30));
        g.fillRoundRect(0, 0, WIDTH, HEIGHT, 18, 18);
        g.setColor(ACCENT);
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(0, 0, WIDTH, HEIGHT, 18, 18);

        g.setFont(LABEL);
        g.drawString("PAUSED", PAD, 36);
        g.setFont(TITLE);
        g.setColor(TEXT);
        g.drawString("Ship statistics", PAD, 72);
        drawHull(g, player);

        DecimalFormat numbers = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
        drawStats(g, player, numbers);
        drawPowerUps(g, player, numbers);
        drawButton(g, resumeButton, "Resume [Esc]", ACCENT, hoveredButton == 0);
        drawButton(g, menuButton, "Main menu", MUTED, hoveredButton == 1);
        g.dispose();
    }

    private static void drawHull(Graphics2D g, Player player) {
        int right = WIDTH - PAD;
        int barWidth = 130;
        g.setFont(LABEL);
        g.setColor(MUTED);
        drawRight(g, "CURRENT HULL", right, 32);
        g.setFont(BODY);
        g.setColor(ACCENT);
        drawRight(g, player.getHealth() + " / " + player.getMaxHealth() + " HP", right, 54);
        g.setColor(RULE);
        g.fillRoundRect(right - barWidth, 63, barWidth, 5, 5, 5);
        g.setColor(ACCENT);
        int filled = barWidth * player.getHealth() / player.getMaxHealth();
        g.fillRoundRect(right - barWidth, 63, filled, 5, 5, 5);
    }

    private static void drawStats(Graphics2D g, Player player, DecimalFormat numbers) {
        int totalX = WIDTH - PAD;
        int runX = totalX - 116;
        int baseX = runX - 136;
        g.setFont(LABEL);
        g.setColor(MUTED);
        g.drawString("STAT", PAD, 110);
        drawRight(g, "BASE", baseX, 110);
        g.setColor(ACCENT);
        drawRight(g, "RUN MODIFIER", runX, 110);
        g.setColor(MUTED);
        drawRight(g, "TOTAL", totalX, 110);
        g.setColor(RULE);
        g.drawLine(PAD, 118, totalX, 118);

        int rowY = 140;
        g.setFont(BODY);
        for (Player.ShipStat stat : player.getShipStats()) {
            g.setColor(TEXT);
            g.drawString(stat.name(), PAD, rowY);
            drawRight(g, format(numbers, stat.base(), stat.unit()), baseX, rowY);
            drawRight(g, format(numbers, stat.base() + stat.runBonus(), stat.unit()), totalX, rowY);
            g.setColor(stat.runBonus() > 0 ? ACCENT : MUTED);
            String modifier = stat.runBonus() > 0 ? "+" : "";
            drawRight(g, modifier + format(numbers, stat.runBonus(), stat.unit()), runX, rowY);
            rowY += 25;
        }
        g.setColor(RULE);
        g.drawLine(PAD, rowY - 13, totalX, rowY - 13);
        g.setFont(LABEL.deriveFont(Font.PLAIN));
        g.setColor(MUTED);
        g.drawString("Base includes shop upgrades. Run modifiers come from level-ups.", PAD, rowY + 4);
    }

    private static void drawPowerUps(Graphics2D g, Player player, DecimalFormat numbers) {
        int x = PAD;
        g.setFont(LABEL);
        for (PowerUpType power : PowerUpType.values()) {
            double remaining = player.getPowerUpRemaining(power);
            if (remaining <= 0) continue;
            String effect = power.fireRateMultiplier == 1 ? ""
                    : " · " + numbers.format(1 / power.fireRateMultiplier) + "× fire rate";
            String label = power.displayName + "  " + numbers.format(remaining) + "s" + effect;
            g.setColor(power.color);
            g.drawString(label, x, 402);
            x += g.getFontMetrics().stringWidth(label) + 24;
        }
    }

    private static void drawButton(Graphics2D g, Rectangle r, String label, Color color, boolean hovered) {
        g.setColor(hovered ? new Color(35, 52, 72) : new Color(16, 18, 40));
        g.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g.setColor(color);
        g.setStroke(new BasicStroke(hovered ? 2f : 1f));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g.setFont(BODY);
        int labelX = r.x + (r.width - g.getFontMetrics().stringWidth(label)) / 2;
        g.drawString(label, labelX, r.y + 25);
    }

    private static String format(DecimalFormat numbers, double value, String unit) {
        return numbers.format(value) + ("%".equals(unit) ? unit : " " + unit);
    }

    private static void drawRight(Graphics2D g, String text, int right, int y) {
        g.drawString(text, right - g.getFontMetrics().stringWidth(text), y);
    }
}
