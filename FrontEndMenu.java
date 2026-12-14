import java.awt.*;
import java.awt.event.ActionEvent;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

/** The title, level-selection, and permanent upgrade screens shown between runs. */
final class FrontEndMenu extends JPanel {
    private static final String MAIN = "main";
    private static final String LEVELS = "levels";
    private static final String UPGRADES = "upgrades";
    private static final String TEST_COIN_KEY = "C";
    private static final int TEST_COIN_GRANT = 25;
    private static final Color CYAN = new Color(96, 235, 255);
    private static final Color VIOLET = new Color(192, 166, 255);
    private static final Color CORAL = new Color(250, 116, 120);
    private static final Color GREEN = new Color(133, 235, 175);
    private static final Color GOLD = new Color(255, 211, 115);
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
    private static final int SHOP_WIDTH = 638;

    private final CardLayout cards = new CardLayout();
    private final World world;
    private final Predicate<GamePanel.Level> isLevelUnlocked;
    private final ProgressionManager progression;
    private final MenuButton levelSelect = new MenuButton("Level Select", null, CYAN, 306, 52);
    private final MenuButton upgrades = new MenuButton("Upgrades", null, GOLD, 306, 52);
    private final Map<GamePanel.Level, MenuButton> levelButtons = new EnumMap<>(GamePanel.Level.class);
    private final JPanel levels = new JPanel(new GridLayout(0, 2, LEVEL_COLUMN_GAP, 12));
    private final JLabel unlockHint = text("Clear a sector to unlock the next.", BODY, DIM);
    private final MenuButton unlockAllButton = new MenuButton("Unlock All", null, DIM, 146, 44);
    private final JLabel titleCoinBalance = text("Coins: 0", BODY, GOLD);
    private final JLabel coinBalance = text("Coins: 0", LABEL, GOLD);
    private final JLabel purchaseStatus = text("", BODY, DIM);
    private final MenuButton shopBack = new MenuButton("Back", null, DIM, 120, 44);
    private final List<UpgradeRow> upgradeRows = new ArrayList<>();
    private final CardLayout shopCards = new CardLayout();
    private final JPanel shopPages = new JPanel(shopCards);
    private final Map<ProgressionManager.UpgradeCategory, ShopTab> shopTabs =
            new EnumMap<>(ProgressionManager.UpgradeCategory.class);

    FrontEndMenu(World world, Consumer<GamePanel.Level> startLevel, Runnable quit,
                 Predicate<GamePanel.Level> isLevelUnlocked, Runnable unlockAll,
                 ProgressionManager progression) {
        this.world = world;
        this.isLevelUnlocked = isLevelUnlocked;
        this.progression = progression;
        setLayout(cards);
        add(mainScreen(quit), MAIN);
        add(levelScreen(startLevel, unlockAll), LEVELS);
        add(upgradeScreen(), UPGRADES);
    }

    void showMainMenu() {
        showMainMenu(levelSelect);
    }

    private void showMainMenu(MenuButton focus) {
        refreshTitleCoinBalance();
        cards.show(this, MAIN);
        focus.requestFocusInWindow();
    }

    private JPanel mainScreen(Runnable quit) {
        levelSelect.addActionListener(event -> {
            refreshLevels();
            cards.show(this, LEVELS);
            levelButtons.get(GamePanel.Level.SECTOR_ONE).requestFocusInWindow();
        });
        upgrades.addActionListener(event -> showUpgrades());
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

        titleCoinBalance.setHorizontalAlignment(SwingConstants.CENTER);
        titleCoinBalance.setPreferredSize(new Dimension(SHOP_WIDTH, titleCoinBalance.getPreferredSize().height));
        titleCoinBalance.setMaximumSize(titleCoinBalance.getPreferredSize());
        refreshTitleCoinBalance();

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
        content.add(Box.createVerticalStrut(12));
        addCentered(content, titleCoinBalance);

        JPanel screen = centeredScreen(content);
        // Award once per release so holding the key grants only one batch.
        bindKey(screen, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, "released " + TEST_COIN_KEY, this::grantTestCoins);
        return screen;
    }

    private void grantTestCoins() {
        try {
            progression.addMoney(TEST_COIN_GRANT);
        } catch (UncheckedIOException ex) {
            System.err.println(ex);
        }
        refreshTitleCoinBalance();
    }

    private void refreshTitleCoinBalance() {
        String suffix = progression.hasUnsavedChanges() ? " (save pending)" : "";
        titleCoinBalance.setText(String.format("Coins: %,d%s", progression.getMoney(), suffix));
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

        return screenWithBack(content, back);
    }

    private JPanel upgradeScreen() {
        JPanel tabs = buildShopTabs();
        shopPages.setOpaque(false);
        shopPages.setMaximumSize(shopPages.getPreferredSize());

        shopBack.addActionListener(event -> showMainMenu(upgrades));
        JPanel footer = new JPanel(new BorderLayout(18, 0));
        footer.setOpaque(false);
        footer.add(shopBack, BorderLayout.WEST);
        footer.add(purchaseStatus, BorderLayout.CENTER);
        footer.setPreferredSize(new Dimension(SHOP_WIDTH, shopBack.getPreferredSize().height));
        footer.setMaximumSize(footer.getPreferredSize());

        coinBalance.setHorizontalAlignment(SwingConstants.CENTER);
        coinBalance.setPreferredSize(new Dimension(SHOP_WIDTH, coinBalance.getPreferredSize().height));
        coinBalance.setMaximumSize(coinBalance.getPreferredSize());
        JPanel content = column();
        addCentered(content, text("Upgrades", TITLE, WHITE));
        content.add(Box.createVerticalStrut(8));
        addCentered(content, coinBalance);
        content.add(Box.createVerticalStrut(4));
        addCentered(content, text("Permanent bonuses apply when you start a run.", BODY, DIM));
        content.add(Box.createVerticalStrut(22));
        addCentered(content, tabs);
        content.add(Box.createVerticalStrut(12));
        addCentered(content, shopPages);
        content.add(Box.createVerticalStrut(18));
        addCentered(content, footer);
        return screenWithBack(content, shopBack);
    }

    private JPanel buildShopTabs() {
        JPanel tabs = new JPanel(new GridLayout(1, 0, 10, 0));
        tabs.setOpaque(false);
        tabs.setPreferredSize(new Dimension(SHOP_WIDTH, 42));
        tabs.setMaximumSize(tabs.getPreferredSize());
        ButtonGroup group = new ButtonGroup();
        ProgressionManager.UpgradeCategory[] categories = ProgressionManager.UpgradeCategory.values();
        for (int i = 0; i < categories.length; i++) {
            ProgressionManager.UpgradeCategory category = categories[i];
            ProgressionManager.UpgradeCategory previous = categories[(i + categories.length - 1) % categories.length];
            ProgressionManager.UpgradeCategory next = categories[(i + 1) % categories.length];
            ShopTab tab = new ShopTab(category);
            group.add(tab);
            shopTabs.put(category, tab);
            tabs.add(tab);
            shopPages.add(upgradePage(category), category.name());
            tab.addActionListener(event -> showShopPage(category));
            bindKey(tab, WHEN_FOCUSED, "LEFT", () -> focusShopPage(previous));
            bindKey(tab, WHEN_FOCUSED, "RIGHT", () -> focusShopPage(next));
        }
        return tabs;
    }

    private JPanel upgradePage(ProgressionManager.UpgradeCategory category) {
        JPanel rows = new JPanel(new GridLayout(0, 1, 0, 10));
        rows.setOpaque(false);
        for (ProgressionManager.UpgradeDef definition : ProgressionManager.getUpgradeCatalog()) {
            if (definition.category != category) continue;
            UpgradeRow row = new UpgradeRow(definition);
            upgradeRows.add(row);
            rows.add(row);
        }
        return rows;
    }

    private void showUpgrades() {
        purchaseStatus.setText("");
        refreshUpgrades();
        cards.show(this, UPGRADES);
        focusShopPage(ProgressionManager.UpgradeCategory.FLIGHT);
    }

    private void focusShopPage(ProgressionManager.UpgradeCategory category) {
        showShopPage(category);
        shopTabs.get(category).requestFocusInWindow();
    }

    private void showShopPage(ProgressionManager.UpgradeCategory category) {
        shopTabs.get(category).setSelected(true);
        shopCards.show(shopPages, category.name());
    }

    private void refreshUpgrades() {
        coinBalance.setText(String.format("Coins: %,d", progression.getMoney()));
        for (UpgradeRow row : upgradeRows) row.refresh();
    }

    private static JPanel screenWithBack(JPanel content, MenuButton back) {
        JPanel screen = centeredScreen(content);
        bindKey(screen, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, "ESCAPE", back::doClick);
        return screen;
    }

    private static void bindKey(JComponent component, int condition, String key, Runnable action) {
        component.getInputMap(condition).put(KeyStroke.getKeyStroke(key), key);
        component.getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        });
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
        JPanel panel = new JPanel(new GridLayout(5, 1, 0, 4));
        panel.setBackground(PANEL);
        panel.setBorder(BorderFactory.createCompoundBorder(new LineBorder(EDGE),
                new EmptyBorder(14, 19, 14, 19)));
        panel.setPreferredSize(new Dimension(314, 176));
        panel.add(text("Flight Controls", LABEL, WHITE));
        panel.add(control("W / S", "Forward / reverse thrust"));
        panel.add(control("A / D", "Turn left / right"));
        panel.add(control("SPACE", "Toggle auto-fire"));
        panel.add(control(TEST_COIN_KEY, "Add " + TEST_COIN_GRANT + " coins (testing)"));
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

    private static final class ShopTab extends JToggleButton {
        ShopTab(ProgressionManager.UpgradeCategory category) {
            super(switch (category) {
                case FLIGHT -> "Flight";
                case WEAPONS -> "Weapons";
                case SURVIVAL -> "Survival";
            });
            setBorderPainted(false);
            setContentAreaFilled(false);
            setRolloverEnabled(true);
            bindKey(this, WHEN_FOCUSED, "ENTER", () -> doClick(0));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int width = getWidth();
            int height = getHeight();
            boolean highlighted = isSelected() || getModel().isRollover();
            g.setColor(highlighted ? new Color(25, 43, 66) : PANEL);
            g.fillRoundRect(1, 1, width - 3, height - 3, 9, 9);
            g.setColor(highlighted ? CYAN : EDGE);
            g.setStroke(new BasicStroke(isSelected() ? 2f : 1f));
            g.drawRoundRect(1, 1, width - 3, height - 3, 9, 9);
            if (hasFocus()) {
                g.setColor(WHITE);
                g.setStroke(new BasicStroke(1f));
                g.drawRoundRect(5, 5, width - 11, height - 11, 5, 5);
            }

            g.setFont(LABEL);
            FontMetrics metrics = g.getFontMetrics();
            g.setColor(highlighted || hasFocus() ? WHITE : DIM);
            int baseline = (height - metrics.getHeight()) / 2 + metrics.getAscent();
            g.drawString(getText(), (width - metrics.stringWidth(getText())) / 2, baseline);
            g.dispose();
        }
    }

    private final class UpgradeRow extends JPanel {
        private final ProgressionManager.UpgradeDef definition;
        private final JLabel rank = text("", KEY, DIM);
        private final MenuButton buy = new MenuButton("", null, GOLD, 230, 44);

        UpgradeRow(ProgressionManager.UpgradeDef definition) {
            super(new BorderLayout(18, 0));
            this.definition = definition;
            setBackground(PANEL);
            setBorder(BorderFactory.createCompoundBorder(new LineBorder(EDGE),
                    new EmptyBorder(11, 18, 11, 14)));
            setPreferredSize(new Dimension(SHOP_WIDTH, 86));

            JPanel details = new JPanel(new GridLayout(3, 1));
            details.setOpaque(false);
            details.add(text(definition.name, LABEL, WHITE));
            details.add(text(definition.description, BODY, DIM));
            details.add(rank);
            add(details, BorderLayout.CENTER);

            JPanel actions = new JPanel(new GridBagLayout());
            actions.setOpaque(false);
            actions.add(buy);
            add(actions, BorderLayout.EAST);
            buy.addActionListener(event -> purchase());
        }

        void refresh() {
            rank.setText("Rank " + progression.getRank(definition.id) + " / " + definition.maxRank);
            int cost = progression.getUpgradeCost(definition.id);
            boolean affordable = progression.canPurchase(definition.id);
            String label = "Max rank";
            if (cost >= 0) {
                label = affordable ? "Buy for " + cost + " coins" : cost + " coins required";
            }
            buy.setText(label);
            buy.getAccessibleContext().setAccessibleName(definition.name + " · " + label);
            buy.setEnabled(affordable);
        }

        private void purchase() {
            purchaseStatus.setText("");
            boolean hadFocus = buy.hasFocus();
            try {
                if (progression.purchase(definition.id)) {
                    purchaseStatus.setForeground(GREEN);
                    purchaseStatus.setText(definition.name + " upgraded to rank "
                            + progression.getRank(definition.id) + ".");
                }
            } catch (UncheckedIOException ex) {
                System.err.println(ex);
                purchaseStatus.setForeground(CORAL);
                purchaseStatus.setText("Save failed. Try the purchase again.");
            }
            refreshUpgrades();
            if (hadFocus && !buy.isEnabled()) shopTabs.get(definition.category).requestFocusInWindow();
        }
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
            bindKey(this, WHEN_FOCUSED, "ENTER", this::doClick);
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
