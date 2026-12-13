import java.awt.*;
import java.awt.event.ActionEvent;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

/** The title and level-selection screens shown between runs. */
final class FrontEndMenu extends JPanel {
    private static final String MAIN = "main";
    private static final String LEVELS = "levels";
    private static final Color CYAN = new Color(96, 235, 255);
    private static final Color VIOLET = new Color(192, 166, 255);
    private static final Color CORAL = new Color(250, 116, 120);
    private static final Color GREEN = new Color(133, 235, 175);
    private static final Color WHITE = new Color(239, 243, 255);
    private static final Color DIM = new Color(169, 183, 211);
    private static final Color EDGE = new Color(53, 71, 105);
    private static final Color PANEL = new Color(12, 19, 38);
    private static final Font TITLE = new Font(Font.SANS_SERIF, Font.BOLD, 55);
    private static final Font BODY = new Font(Font.SANS_SERIF, Font.PLAIN, 16);
    private static final Font LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Font KEY = new Font(Font.MONOSPACED, Font.BOLD, 13);
    private static final int LEVEL_BUTTON_WIDTH = 310;
    private static final int LEVEL_COLUMN_GAP = 18;

    private final CardLayout cards = new CardLayout();
    private final World world;
    private final Predicate<GamePanel.Level> isLevelUnlocked;
    private final MenuButton levelSelect = new MenuButton("Level Select", null, CYAN, 306, 52);
    private final Map<GamePanel.Level, MenuButton> levelButtons = new EnumMap<>(GamePanel.Level.class);
    private final JPanel levels = new JPanel(new GridLayout(0, 2, LEVEL_COLUMN_GAP, 12));
    private final JLabel unlockHint = text("Clear a sector to unlock the next.", BODY, DIM);
    private final MenuButton unlockAllButton = new MenuButton("Unlock All", null, DIM, 146, 44);

    FrontEndMenu(World world, Consumer<GamePanel.Level> startLevel, Runnable quit,
                 Predicate<GamePanel.Level> isLevelUnlocked, Runnable unlockAll) {
        this.world = world;
        this.isLevelUnlocked = isLevelUnlocked;
        setLayout(cards);
        add(mainScreen(quit), MAIN);
        add(levelScreen(startLevel, unlockAll), LEVELS);
    }

    void showMainMenu() {
        cards.show(this, MAIN);
        levelSelect.requestFocusInWindow();
    }

    private JPanel mainScreen(Runnable quit) {
        levelSelect.addActionListener(event -> {
            refreshLevels();
            cards.show(this, LEVELS);
            levelButtons.get(GamePanel.Level.SECTOR_ONE).requestFocusInWindow();
        });
        MenuButton upgrades = new MenuButton("Upgrades", "Coming later", DIM, 306, 52);
        upgrades.setEnabled(false);
        MenuButton exit = new MenuButton("Quit", null, DIM, 306, 52);
        exit.addActionListener(event -> quit.run());

        JPanel actions = column();
        actions.add(levelSelect);
        actions.add(Box.createVerticalStrut(10));
        actions.add(upgrades);
        actions.add(Box.createVerticalStrut(10));
        actions.add(exit);

        Box options = Box.createHorizontalBox();
        options.add(actions);
        options.add(Box.createHorizontalStrut(18));
        options.add(controls());

        JPanel content = column();
        addCentered(content, shipEmblem());
        content.add(Box.createVerticalStrut(12));
        addCentered(content, text(Main.TITLE, TITLE, WHITE));
        content.add(Box.createVerticalStrut(8));
        addCentered(content, text("Survive 3 minutes to clear the sector.", BODY, DIM));
        content.add(Box.createVerticalStrut(4));
        addCentered(content, text("Collect XP and coins to upgrade your ship.", BODY, DIM));
        content.add(Box.createVerticalStrut(38));
        addCentered(content, options);
        return centeredScreen(content);
    }

    private JPanel levelScreen(Consumer<GamePanel.Level> startLevel, Runnable unlockAll) {
        levelButtons.put(GamePanel.Level.SECTOR_ONE, levelButton(GamePanel.Level.SECTOR_ONE,
                "Sector 1", "Survive 3 minutes of enemy waves.", CYAN, startLevel));
        levelButtons.put(GamePanel.Level.SECTOR_TWO, levelButton(GamePanel.Level.SECTOR_TWO,
                "Sector 2", "Tougher waves  ·  2× asteroid coins", VIOLET, startLevel));
        levelButtons.put(GamePanel.Level.SECTOR_THREE, levelButton(GamePanel.Level.SECTOR_THREE,
                "Sector 3", "Deadlier waves  ·  3× asteroid coins", CORAL, startLevel));
        levelButtons.put(GamePanel.Level.SANDBOX, levelButton(GamePanel.Level.SANDBOX,
                "Sandbox", "Free flight with manual enemy spawns.", GREEN, startLevel));
        levels.setOpaque(false);

        MenuButton back = new MenuButton("Back", null, DIM, 120, 44);
        back.addActionListener(event -> showMainMenu());
        unlockAllButton.setToolTipText("Unlock all sectors for this session");
        unlockAllButton.addActionListener(event -> {
            unlockAll.run();
            refreshLevels();
            levelButtons.get(GamePanel.Level.SECTOR_ONE).requestFocusInWindow();
        });

        Box footer = Box.createHorizontalBox();
        footer.add(back);
        footer.add(Box.createHorizontalGlue());
        footer.add(unlockAllButton);
        footer.setMaximumSize(new Dimension(2 * LEVEL_BUTTON_WIDTH + LEVEL_COLUMN_GAP,
                back.getPreferredSize().height));

        JPanel content = column();
        addCentered(content, text("Level Select", TITLE, WHITE));
        addCentered(content, unlockHint);
        content.add(Box.createVerticalStrut(30));
        addCentered(content, levels);
        content.add(Box.createVerticalStrut(22));
        addCentered(content, footer);

        JPanel screen = centeredScreen(content);
        screen.getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ESCAPE"), "back");
        screen.getActionMap().put("back", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                showMainMenu();
            }
        });
        return screen;
    }

    private static MenuButton levelButton(GamePanel.Level level, String label, String detail,
                                          Color accent, Consumer<GamePanel.Level> startLevel) {
        MenuButton button = new MenuButton(label, detail, accent, LEVEL_BUTTON_WIDTH, 96);
        button.addActionListener(event -> startLevel.accept(level));
        return button;
    }

    private void refreshLevels() {
        levels.removeAll();
        boolean hasLockedSectors = false;
        for (Map.Entry<GamePanel.Level, MenuButton> entry : levelButtons.entrySet()) {
            GamePanel.Level level = entry.getKey();
            if (level == GamePanel.Level.SANDBOX || isLevelUnlocked.test(level)) {
                levels.add(entry.getValue());
            } else {
                hasLockedSectors = true;
            }
        }
        unlockHint.setVisible(hasLockedSectors);
        unlockAllButton.setEnabled(hasLockedSectors);
        levels.revalidate();
        levels.repaint();
    }

    private static JPanel controls() {
        JPanel panel = new JPanel(new GridLayout(4, 1, 0, 4));
        panel.setBackground(PANEL);
        panel.setBorder(BorderFactory.createCompoundBorder(new LineBorder(EDGE),
                new EmptyBorder(14, 19, 14, 19)));
        panel.setPreferredSize(new Dimension(314, 176));
        panel.add(text("Flight Controls", LABEL, WHITE));
        panel.add(control("W / S", "Forward / reverse thrust"));
        panel.add(control("A / D", "Turn left / right"));
        panel.add(control("SPACE", "Toggle auto-fire"));
        return panel;
    }

    private static JPanel control(String key, String description) {
        JPanel row = new JPanel(new BorderLayout(14, 0));
        row.setOpaque(false);
        JLabel keys = text(key, KEY, CYAN);
        keys.setPreferredSize(new Dimension(54, 20));
        row.add(keys, BorderLayout.WEST);
        row.add(text(description, BODY, DIM), BorderLayout.CENTER);
        return row;
    }

    private static JPanel centeredScreen(JComponent content) {
        JPanel screen = new JPanel(new GridBagLayout());
        screen.setOpaque(false);
        screen.add(content);
        return screen;
    }

    private static JPanel column() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        return panel;
    }

    private static void addCentered(JPanel panel, JComponent component) {
        component.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(component);
    }

    private static JLabel text(String value, Font font, Color color) {
        JLabel label = new JLabel(value);
        label.setFont(font);
        label.setForeground(color);
        return label;
    }

    private static JComponent shipEmblem() {
        JComponent emblem = new JComponent() {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(EDGE);
                g.drawOval(19, 3, 56, 56);
                g.drawLine(2, 31, 14, 31);
                g.drawLine(80, 31, 92, 31);
                g.setColor(PANEL);
                Polygon ship = new Polygon(new int[] {47, 63, 47, 31}, new int[] {12, 43, 36, 43}, 4);
                g.fillPolygon(ship);
                g.setColor(CYAN);
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawPolygon(ship);
                g.drawLine(47, 43, 47, 51);
                g.dispose();
            }
        };
        Dimension size = new Dimension(94, 62);
        emblem.setPreferredSize(size);
        emblem.setMaximumSize(size);
        return emblem;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        int width = getWidth();
        int height = getHeight();
        world.draw(g, 600, 900, width, height);
        g.setPaint(new RadialGradientPaint(width / 2f, height / 2f, Math.max(1, width * 0.58f),
                new float[] {0f, 1f}, new Color[] {new Color(14, 32, 57, 195), new Color(5, 5, 20, 75)}));
        g.fillRect(0, 0, width, height);
        g.setColor(EDGE);
        g.drawRoundRect(34, 34, width - 69, height - 69, 18, 18);
        g.dispose();
    }

    /** Keeps Swing's keyboard navigation and hit testing with the game's neon styling. */
    private static final class MenuButton extends JButton {
        private final String detail;
        private final Color accent;

        MenuButton(String title, String detail, Color accent, int width, int height) {
            super(title);
            this.detail = detail;
            this.accent = accent;
            Dimension size = new Dimension(width, height);
            setPreferredSize(size);
            setMaximumSize(size);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setRolloverEnabled(true);
            getAccessibleContext().setAccessibleDescription(detail);
            getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ENTER"), "activate");
            getActionMap().put("activate", new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent event) {
                    doClick();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int width = getWidth();
            int height = getHeight();
            boolean enabled = isEnabled();
            boolean hot = enabled && (hasFocus() || getModel().isRollover());
            Color line = enabled ? accent : EDGE;
            g.setColor(hot ? new Color(25, 43, 66) : PANEL);
            g.fillRoundRect(1, 1, width - 3, height - 3, 9, 9);
            g.setColor(line);
            g.setStroke(new BasicStroke(hot ? 2f : 1f));
            g.drawRoundRect(1, 1, width - 3, height - 3, 9, 9);

            g.setFont(LABEL);
            FontMetrics metrics = g.getFontMetrics();
            int baseline = (height - metrics.getHeight()) / 2 + metrics.getAscent();
            g.setColor(enabled ? WHITE : DIM);
            g.drawString(getText(), 17, detail == null ? baseline : baseline - 9);
            if (detail != null) {
                g.setFont(BODY.deriveFont(14f));
                g.setColor(DIM);
                g.drawString(detail, 17, baseline + 11);
            }

            if (enabled) {
                int x = width - 20;
                int y = height / 2;
                g.setColor(accent);
                int direction = getText().equals("Back") ? -1 : 1;
                g.drawLine(x - 10, y, x, y);
                int tip = direction > 0 ? x : x - 10;
                g.drawLine(tip, y, tip - 4 * direction, y - 4);
                g.drawLine(tip, y, tip - 4 * direction, y + 4);
            }
            g.dispose();
        }
    }
}
