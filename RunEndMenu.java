import java.awt.*;
import java.util.List;
import java.util.Map;

/**
 * A generic, neon-styled run-overlay drawn directly onto the {@link GamePanel}
 * canvas (SPEC §3 "run statistics screen" / victory, §13 "Menus: Consistent visual
 * theme"). It carries no Swing widgets — the whole interface keeps one visual
 * language and its button hit-testing ({@link #actionAt} / {@link #buttonIndexAt})
 * can be exercised headlessly from the JUnit suite.
 *
 * <p>The same renderer serves the three overlays the run can end on:
 * <ul>
 *   <li>{@link #victory()} — the 3-minute victory screen, offering endless
 *       continuation (SPEC §11 "Endless mode: Optional continuation").</li>
 *   <li>{@link #defeat()} — the death-before-victory screen (SPEC §11 "Defeat").</li>
 *   <li>{@link #completed()} — the death-after-victory (endless) screen
 *       (SPEC §11 "Completed run").</li>
 * </ul>
 *
 * <p>Layout is recomputed for the current viewport via {@link #layout}; the
 * resulting button rectangles drive both rendering and hit-testing.
 */
public class RunEndMenu {

    /** Choices the overlays can offer. */
    public enum Action { MAIN_MENU, RESTART, QUIT, CONTINUE_ENDLESS }

    /** One clickable overlay button: a display label bound to an {@link Action}. */
    public static final class Button {
        public final String label;
        public final Action action;
        Button(String label, Action action) {
            this.label = label;
            this.action = action;
        }
    }

    // Neon palette shared with the rest of the game.
    static final Color NEON_CYAN = new Color(0, 255, 200);
    static final Color NEON_MAGENTA = new Color(255, 80, 220);
    static final Color NEON_GOLD = new Color(255, 205, 60);
    static final Color NEON_LIME = new Color(150, 255, 90);
    private static final Color DIM = new Color(170, 175, 205);

    private final String title;
    private final String subtitle;
    private final Color accent;
    private final Button[] buttons;
    private final Rectangle[] rects;

    private int panelX, panelY, panelW, panelH;

    public RunEndMenu(String title, String subtitle, Color accent, List<Button> buttons) {
        this.title = title;
        this.subtitle = subtitle;
        this.accent = accent;
        this.buttons = buttons.toArray(new Button[0]);
        this.rects = new Rectangle[this.buttons.length];
        for (int i = 0; i < rects.length; i++) rects[i] = new Rectangle();
    }

    // --- Factories for the three run-end overlays ---

    private static Button btn(String label, Action a) { return new Button(label, a); }

    /** Death before reaching 3 minutes. */
    public static RunEndMenu defeat() {
        return new RunEndMenu("SHIP DESTROYED", "Your run has ended", NEON_MAGENTA,
                List.of(btn("MAIN MENU", Action.MAIN_MENU),
                        btn("RESTART", Action.RESTART),
                        btn("QUIT", Action.QUIT)));
    }

    /** Death after already winning (died during endless). */
    public static RunEndMenu completed() {
        return new RunEndMenu("RUN COMPLETED", "You beat the 3-minute mark", NEON_CYAN,
                List.of(btn("MAIN MENU", Action.MAIN_MENU),
                        btn("RESTART", Action.RESTART),
                        btn("QUIT", Action.QUIT)));
    }

    /** Survived 3 minutes: continue into endless, or end the run. */
    public static RunEndMenu victory() {
        return victory("Continue endlessly, or end the run");
    }

    static RunEndMenu victory(String subtitle) {
        return new RunEndMenu("SECTOR CLEARED", subtitle, NEON_GOLD,
                List.of(btn("ENDLESS", Action.CONTINUE_ENDLESS),
                        btn("MAIN MENU", Action.MAIN_MENU),
                        btn("QUIT", Action.QUIT)));
    }

    /** Recomputes the panel frame and button rectangles for a {@code vw x vh} view. */
    public void layout(int vw, int vh) {
        panelW = Math.min(600, vw - 60);
        panelH = Math.min(500, vh - 40);
        panelX = (vw - panelW) / 2;
        panelY = (vh - panelH) / 2;

        int n = buttons.length;
        final int pad = 28, gap = 14, bh = 42;
        int avail = panelW - pad * 2;
        int bw = Math.min(150, (avail - gap * (n - 1)) / Math.max(1, n));
        int rowW = bw * n + gap * (n - 1);
        int startX = panelX + (panelW - rowW) / 2;
        int by = panelY + panelH - bh - 28;
        for (int i = 0; i < n; i++) {
            rects[i] = new Rectangle(startX + i * (bw + gap), by, bw, bh);
        }
    }

    /** Number of action buttons. */
    public int buttonCount() { return buttons.length; }

    /** The rectangle of button {@code i} (valid after {@link #layout}). */
    public Rectangle buttonRect(int i) { return rects[i]; }

    /** The {@link Action} bound to button {@code i}. */
    public Action actionAt(int i) { return buttons[i].action; }

    /**
     * Returns the {@link Action} for the button under {@code (mx,my)}, or
     * {@code null} when the point is outside every button.
     */
    public Action actionAt(int mx, int my) {
        int idx = buttonIndexAt(mx, my);
        return idx < 0 ? null : buttons[idx].action;
    }

    /** Index of the button under {@code (mx,my)}, or {@code -1} when none. */
    public int buttonIndexAt(int mx, int my) {
        for (int i = 0; i < rects.length; i++) {
            if (rects[i].contains(mx, my)) return i;
        }
        return -1;
    }

    /**
     * Draws the translucent backdrop, the panel, the run-stat summary and the
     * configured action buttons.
     *
     * @param g2       graphics context (already locked for the model snapshot)
     * @param stats    the finished run's statistics
     * @param vw       current viewport width
     * @param vh       current viewport height
     * @param hoverIdx index of the button the mouse is over, or {@code -1}
     */
    public void draw(Graphics2D g2, RunStats stats, int vw, int vh, int hoverIdx) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Dim the frozen world behind the panel.
        g2.setColor(new Color(3, 3, 16, 210));
        g2.fillRect(0, 0, vw, vh);

        // Panel body + neon border.
        g2.setColor(new Color(10, 12, 30));
        g2.fillRoundRect(panelX, panelY, panelW, panelH, 18, 18);
        g2.setColor(accent);
        g2.setStroke(new BasicStroke(2f));
        g2.drawRoundRect(panelX, panelY, panelW, panelH, 18, 18);

        int cx = panelX + panelW / 2;
        int y = panelY + 44;

        g2.setFont(new Font("Consolas", Font.BOLD, 30));
        g2.setColor(accent);
        drawCentered(g2, title, cx, y);
        y += 22;
        g2.setFont(new Font("Consolas", Font.PLAIN, 13));
        g2.setColor(DIM);
        drawCentered(g2, subtitle, cx, y);
        y += 30;

        drawSummary(g2, stats, y);

        // Buttons.
        g2.setFont(new Font("Consolas", Font.BOLD, 15));
        for (int i = 0; i < rects.length; i++) {
            Rectangle r = rects[i];
            boolean hot = (i == hoverIdx);
            Color col = accentFor(buttons[i].action);
            g2.setColor(hot ? new Color(col.getRed(), col.getGreen(), col.getBlue(), 70)
                            : new Color(16, 18, 40));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
            g2.setColor(col);
            g2.setStroke(new BasicStroke(hot ? 2.5f : 1.6f));
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
            drawCentered(g2, buttons[i].label, r.x + r.width / 2, r.y + r.height / 2 + 5);
        }
    }

    /** Per-action button accent colour (so QUIT/RESTART/etc. read distinctly). */
    private static Color accentFor(Action a) {
        switch (a) {
            case MAIN_MENU: return NEON_CYAN;
            case RESTART: return NEON_GOLD;
            case CONTINUE_ENDLESS: return NEON_LIME;
            case QUIT:
            default: return NEON_MAGENTA;
        }
    }

    /** Draws the two-column statistics block (totals + per-weapon damage). */
    private void drawSummary(Graphics2D g2, RunStats stats, int startY) {
        int leftX = panelX + 40;
        int rightX = panelX + panelW - 40;   // right-aligned column
        int lh = 22;
        int y = startY;

        g2.setFont(new Font("Consolas", Font.PLAIN, 16));

        y = statLine(g2, leftX, rightX, y, lh, "Survived",
                String.format("%d:%02d", (int) stats.getSurvivalTime() / 60,
                        (int) stats.getSurvivalTime() % 60));
        y = statLine(g2, leftX, rightX, y, lh, "Level reached",
                String.valueOf(stats.getLevelReached()));
        y = statLine(g2, leftX, rightX, y, lh, "Coins collected",
                String.valueOf(stats.getCoinsCollected()));
        y = statLine(g2, leftX, rightX, y, lh, "Enemies killed",
                String.valueOf(stats.getEnemiesKilled()));
        y = statLine(g2, leftX, rightX, y, lh, "Asteroids destroyed",
                String.valueOf(stats.getAsteroidsDestroyed()));
        y = statLine(g2, leftX, rightX, y, lh, "Total damage dealt",
                String.valueOf(stats.getTotalDamageDealt()));

        // Per-weapon damage breakdown.
        y += 8;
        g2.setFont(new Font("Consolas", Font.BOLD, 14));
        g2.setColor(DIM);
        g2.drawString("DAMAGE BY WEAPON", leftX, y);
        y += 4;
        g2.setColor(new Color(80, 84, 120));
        g2.drawLine(leftX, y, rightX, y);
        y += lh - 4;

        g2.setFont(new Font("Consolas", Font.PLAIN, 15));
        Map<String, Integer> dmg = stats.getDamageByWeapon();
        if (dmg.isEmpty()) {
            g2.setColor(DIM);
            g2.drawString("No damage dealt", leftX, y);
        } else {
            for (Map.Entry<String, Integer> e : dmg.entrySet()) {
                y = statLine(g2, leftX, rightX, y, lh, "  " + e.getKey(), String.valueOf(e.getValue()));
            }
        }
    }

    /** Draws one label/value row; returns the y for the next row. */
    private int statLine(Graphics2D g2, int leftX, int rightX, int y, int lh,
                         String label, String value) {
        g2.setColor(DIM);
        g2.drawString(label, leftX, y);
        g2.setColor(new Color(225, 228, 245));
        int w = g2.getFontMetrics().stringWidth(value);
        g2.drawString(value, rightX - w, y);
        return y + lh;
    }

    /** Draws {@code text} horizontally centred on {@code cx} at baseline {@code y}. */
    private void drawCentered(Graphics2D g2, String text, int cx, int y) {
        int w = g2.getFontMetrics().stringWidth(text);
        g2.drawString(text, cx - w / 2, y);
    }
}
