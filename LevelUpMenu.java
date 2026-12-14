import java.awt.*;
import java.util.List;

/**
 * The level-up overlay (SPEC §3 "when a player levels up ... a menu appear to allow
 * the player to select from one of three upgrades", §10 "Upgrade choices: 3 /
 * Rerolls: 1 per level-up", §13 "Level-up interface: Three choices and reroll").
 *
 * <p>Like {@link RunEndMenu} it is drawn straight onto the {@link GamePanel} canvas
 * with Graphics2D and owns its own click hit-testing, so a JUnit test can lay it out
 * headlessly and confirm which card a given screen coordinate selects — no game loop
 * or window required. It holds only the current {@link UpgradeOption}s; applying a
 * choice is the {@link GamePanel}'s job (see {@code applyChoice}).
 *
 * <p>One to three cards are shown (the {@link UpgradeGenerator} may return fewer when
 * weapon options run low; if none remain it returns a single consolation card). The
 * reroll button is drawn but reported non-clickable once a level-up's single reroll
 * has been used.
 */
public class LevelUpMenu {

    // Neon palette shared with the rest of the game.
    private static final Color PANEL_BG = new Color(10, 12, 30);
    private static final Color DIM = new Color(170, 175, 205);
    private static final Color REROLL_COLOR = new Color(150, 255, 90);
    private static final Color REROLL_USED = new Color(80, 84, 120);

    /** Sentinel returned by {@link #actionAt} for a hit on the reroll button. */
    public static final int REROLL = -2;

    private List<UpgradeOption> options;
    private int level;               // for the headline "LEVEL n"
    private boolean rerollAvailable; // false once this level-up's single reroll is spent

    private final Rectangle[] cardRects = new Rectangle[UpgradeGenerator.MAX_CHOICES];
    private final Rectangle rerollRect = new Rectangle();
    private int panelX, panelY, panelW, panelH;

    public LevelUpMenu(List<UpgradeOption> options, int level, boolean rerollAvailable) {
        this.options = List.copyOf(options);
        this.level = level;
        this.rerollAvailable = rerollAvailable;
    }

    /** Replaces the offer set (e.g. after a reroll), preserving the used-reroll state. */
    public void setOptions(List<UpgradeOption> newOptions) {
        this.options = List.copyOf(newOptions);
    }

    public List<UpgradeOption> getOptions() { return options; }
    public boolean isRerollAvailable() { return rerollAvailable; }
    /** Marks the single reroll as spent (SPEC §10 "Rerolls: 1 per level-up"). */
    public void consumeReroll() { this.rerollAvailable = false; }

    /**
     * Computes the panel frame and the card/reroll rectangles for a {@code vw x vh}
     * view. Called each frame by the {@link GamePanel} and directly by tests so
     * {@link #actionAt} / {@link #cardRect} have valid geometry.
     */
    public void layout(int vw, int vh) {
        int n = options.size();
        final int cardW = 210, cardH = 280, gap = 20;
        panelW = n * cardW + (n - 1) * gap;
        panelH = cardH;
        panelX = (vw - panelW) / 2;
        panelY = (vh - panelH) / 2;

        int cardY = panelY;
        for (int i = 0; i < n; i++) {
            cardRects[i] = new Rectangle(panelX + i * (cardW + gap), cardY, cardW, cardH);
        }
        for (int i = n; i < cardRects.length; i++) cardRects[i] = null;

        // Reroll button centred under the card row.
        final int rbw = 150, rbh = 36;
        rerollRect.setBounds(panelX + (panelW - rbw) / 2, panelY + panelH + 16, rbw, rbh);
    }

    /** Rectangle of card {@code i} (valid after {@link #layout}). */
    public Rectangle cardRect(int i) {
        return (i >= 0 && i < options.size()) ? cardRects[i] : null;
    }

    /** The reroll button's rectangle (valid after {@link #layout}). */
    public Rectangle rerollRect() { return rerollRect; }

    /** Number of cards currently offered. */
    public int cardCount() { return options.size(); }

    /**
     * Resolves a click to an action: {@code 0..n-1} selects that card,
     * {@link #REROLL} selects the reroll button (only when available), and
     * {@code -1} means nothing was hit.
     */
    public int actionAt(int mx, int my) {
        for (int i = 0; i < options.size(); i++) {
            Rectangle r = cardRects[i];
            if (r != null && r.contains(mx, my)) return i;
        }
        if (rerollAvailable && rerollRect.contains(mx, my)) return REROLL;
        return -1;
    }

    /**
     * Paints the dimmed backdrop, each upgrade card (title / tag / value / blurb,
     * colour-accented) and the reroll button.
     *
     * @param g2     graphics context (already under the model lock)
     * @param vw     viewport width
     * @param vh     viewport height
     * @param hover  index from {@link #actionAt}, or {@code -1}; highlights that card
     */
    public void draw(Graphics2D g2, int vw, int vh, int hover) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Dim the frozen world behind the panel.
        g2.setColor(new Color(3, 3, 16, 210));
        g2.fillRect(0, 0, vw, vh);

        // Headline above the cards.
        g2.setFont(new Font("Consolas", Font.BOLD, 28));
        g2.setColor(NEON_GOLD());
        drawCentered(g2, "LEVEL " + level, vw / 2, panelY - 44);
        g2.setFont(new Font("Consolas", Font.PLAIN, 13));
        g2.setColor(DIM);
        drawCentered(g2, "Choose an upgrade  ·  press 1-" + options.size() + " or click  ·  [Esc] ship stats",
                vw / 2, panelY - 22);

        // Cards.
        for (int i = 0; i < options.size(); i++) drawCard(g2, cardRects[i], options.get(i), i == hover);

        // Reroll button.
        boolean hot = hover == REROLL;
        Color rc = rerollAvailable ? REROLL_COLOR : REROLL_USED;
        g2.setColor(hot && rerollAvailable
                ? new Color(rc.getRed(), rc.getGreen(), rc.getBlue(), 70) : PANEL_BG);
        g2.fillRoundRect(rerollRect.x, rerollRect.y, rerollRect.width, rerollRect.height, 10, 10);
        g2.setColor(rc);
        g2.setStroke(new BasicStroke(hot ? 2.5f : 1.6f));
        g2.drawRoundRect(rerollRect.x, rerollRect.y, rerollRect.width, rerollRect.height, 10, 10);
        g2.setFont(new Font("Consolas", Font.BOLD, 15));
        drawCentered(g2, rerollAvailable ? "REROLL  [R]" : "REROLL USED",
                rerollRect.x + rerollRect.width / 2, rerollRect.y + rerollRect.height / 2 + 5);
    }

    private void drawCard(Graphics2D g2, Rectangle r, UpgradeOption opt, boolean hot) {
        Color col = opt.color;
        // Body.
        g2.setColor(PANEL_BG);
        g2.fillRoundRect(r.x, r.y, r.width, r.height, 14, 14);
        // Border (brighter when hovered).
        g2.setColor(hot ? col : new Color(col.getRed(), col.getGreen(), col.getBlue(), 150));
        g2.setStroke(new BasicStroke(hot ? 3f : 2f));
        g2.drawRoundRect(r.x, r.y, r.width, r.height, 14, 14);
        // Accent bar along the top.
        g2.setColor(col);
        g2.fillRoundRect(r.x + 10, r.y + 10, r.width - 20, 6, 4, 4);

        int pad = 18;
        int y = r.y + 44;
        int cx = r.x + r.width / 2;

        // Category tag badge.
        g2.setFont(new Font("Consolas", Font.BOLD, 11));
        g2.setColor(col);
        drawCentered(g2, opt.tag, cx, y);
        y += 30;

        // Title (wrap if long).
        g2.setFont(new Font("Consolas", Font.BOLD, 17));
        g2.setColor(new Color(235, 238, 250));
        y = drawWrappedCentered(g2, opt.title, cx, y, r.width - pad * 2, 20);
        y += 6;

        // Big value, when the option carries one (stat magnitude / milestone).
        if (opt.category == UpgradeOption.Category.STAT) {
            g2.setFont(new Font("Consolas", Font.BOLD, 24));
            g2.setColor(col);
            drawCentered(g2, opt.tag, cx, y + 12);
            y += 34;
        }

        // Description (small, wrapped).
        g2.setFont(new Font("Consolas", Font.PLAIN, 12));
        g2.setColor(DIM);
        drawWrappedCentered(g2, opt.description, cx, y, r.width - pad * 2, 15);

        // Card number hint at the bottom.
        int idx = options.indexOf(opt) + 1;
        g2.setFont(new Font("Consolas", Font.BOLD, 13));
        g2.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 200));
        drawCentered(g2, "[" + idx + "]", cx, r.y + r.height - 16);
    }

    private static Color NEON_GOLD() { return new Color(255, 205, 60); }

    private void drawCentered(Graphics2D g2, String text, int cx, int y) {
        int w = g2.getFontMetrics().stringWidth(text);
        g2.drawString(text, cx - w / 2, y);
    }

    /** Draws {@code text} word-wrapped and centred; returns the baseline of the last line. */
    private int drawWrappedCentered(Graphics2D g2, String text, int cx, int y,
                                    int maxWidth, int lineH) {
        String[] words = text.split("\\s+");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (g2.getFontMetrics().stringWidth(candidate) > maxWidth && line.length() > 0) {
                drawCentered(g2, line.toString(), cx, y);
                y += lineH;
                line.setLength(0);
                line.append(word);
            } else {
                line.setLength(0);
                line.append(candidate);
            }
        }
        if (line.length() > 0) {
            drawCentered(g2, line.toString(), cx, y);
            y += lineH;
        }
        return y;
    }
}
