import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.image.BufferedImage;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Visual design and interaction layer for Borteh's Luxury.
 * This file contains the splash screen, branded window, category cards,
 * image previews, glass-style panels, table styling and UI event wiring.
 */
final class BortehDesign extends JFrame {
    // =====================================================================
    // SET 1 - BRAND COLOURS, IMAGES AND WINDOW SETUP
    // =====================================================================
    private static final Color GOLD = new Color(184, 132, 65);
    private static final Color DEEP_GOLD = new Color(132, 78, 38);
    private static final Color TERRACOTTA = new Color(171, 76, 43);
    private static final Color INK = new Color(55, 43, 35);
    private static final Color MUTED = new Color(135, 121, 108);
    private static final Color CANVAS = new Color(249, 246, 240);
    private static final Color PALE_GOLD = new Color(248, 237, 216);
    private static final Color WHITE = new Color(255, 255, 255);
    private static final Font BODY = new Font("Tahoma", Font.PLAIN, 12);
    private static final Font BOLD = new Font("Tahoma", Font.BOLD, 12);

    // Cache decoded originals and rendered multi-resolution icons. The UI uses
    // 1x/2x/3x variants so Windows display scaling does not stretch tiny bitmaps.
    private static final Map<String, BufferedImage> SOURCE_IMAGE_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, ImageIcon> IMAGE_ICON_CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(96, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, ImageIcon> eldest) {
                    return size() > 220;
                }
            });
    private static final String[] CATEGORIES = {"Makeup", "Perfume", "Purses", "Hair", "Jewellery"};
    private static final String[] CATEGORY_IMAGES = {
            "/assets/category-makeup.jpg", "/assets/category-perfume.jpg",
            "/assets/category-purse.jpg", "/assets/category-hair.jpg",
            "/assets/category-jewellery.jpg"
    };

    private final RetailPOS.PosService service = new RetailPOS.PosService();
    private final RetailPOS.Cashier cashierSession;
    private final List<RetailPOS.Product> products = new ArrayList<>();
    private final List<RetailPOS.CartItem> basket = new ArrayList<>();
    private final ProductTableModel productModel = new ProductTableModel();
    private final ProductTableModel inventoryModel = new ProductTableModel();
    private final BasketTableModel basketModel = new BasketTableModel();
    private final JTable productTable = new JTable(productModel);
    private final JTable inventoryTable = new JTable(inventoryModel);
    private final JTable basketTable = new JTable(basketModel);

    private final JLabel databaseStatus = new JLabel("Checking PostgreSQL...");
    private final JLabel totalLabel = new JLabel("Le 0.00");
    private final JLabel basketCountLabel = new JLabel("0 LINES · 0 ITEMS");
    private final JLabel basketHintLabel = new JLabel("Your basket is empty. Add products from the collection.");
    private final JLabel imagePreview = new JLabel("No product image selected", SwingConstants.CENTER);
    private final JTextField searchField = new JTextField();
    private final JTextField customerField = new JTextField();
    private final JTextField cashField = new JTextField("0.00");
    private final JComboBox<String> paymentBox = new JComboBox<>(new String[]{"Cash", "Card (Demo)"});
    private final JComboBox<String> categoryField = new JComboBox<>(
            new String[]{"Makeup", "Perfume", "Purses", "Hair", "Jewellery", "Other"});
    private final JTextField skuField = new JTextField();
    private final JTextField nameField = new JTextField();
    private final JTextField priceField = new JTextField();
    private final JTextField stockField = new JTextField();
    private final JTextField reorderField = new JTextField("0");
    private final JButton uploadImageButton = new GoldButton("Choose product photo");
    private final JButton saveProductButton = new GoldButton("Save product");
    private final JButton deactivateButton = new SoftButton("Deactivate selected");
    private final JButton addButton = new GoldButton("Add to basket  +");
    private final JButton checkoutButton = new GoldButton("Complete sale");
    private final JButton openCheckoutButton = new GoldButton("Review checkout  →");
    private JTabbedPane tabs;
    private JSplitPane checkoutSplit;
    private JSplitPane inventorySplit;
    private JPanel categoryPanel;
    private JPanel headerPanel;
    private JLabel cashierStatusLabel;
    private JLabel collectionLabel;
    private JLabel brandTaglineLabel;
    private JLabel footerCurrencyLabel;
    private final List<JLabel> categoryImageLabels = new ArrayList<>();
    private final List<String> categoryImageResources = new ArrayList<>();
    private final JButton addCashierButton = new SoftButton("Add cashier");
    private final JButton signOutButton = new SoftButton("Sign out");

    private byte[] selectedImageData;
    private int selectedProductId = -1;
    private String categoryFilter = "All";
    private boolean databaseConnected;
    private final List<CategoryTileButton> categoryButtons = new ArrayList<>();

    BortehDesign(RetailPOS.Cashier cashierSession) {
        this.cashierSession = cashierSession;
        setTitle("Borteh's Luxury | Borteh_OO1");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        // The window can be restored and resized down to a practical laptop size.
        setMinimumSize(new Dimension(820, 600));
        setSize(1280, 800);
        setLocationRelativeTo(null);
        setResizable(true);
        setExtendedState(JFrame.MAXIMIZED_BOTH);
        setIconImage(loadImage("/assets/borteh-logo.png"));

        buildWindow();
        styleTables();
        connectEvents();
        refreshAllProducts();
        addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) {
                SwingUtilities.invokeLater(BortehDesign.this::adjustResponsiveLayout);
            }
        });
        SwingUtilities.invokeLater(this::adjustResponsiveLayout);

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent event) {
                // No background UI timers are kept alive after the POS closes.
            }
        });
    }

    static void showSplashScreen() {
        new BrandSplash().show();
    }

    private static void showCashierLoginAndLaunch() {
        CashierLoginDialog login = new CashierLoginDialog();
        login.setVisible(true);
        if (login.authenticatedCashier != null) {
            new BortehDesign(login.authenticatedCashier).setVisible(true);
        } else {
            System.exit(0);
        }
    }

    private void signOut() {
        if (!basket.isEmpty()) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "Your current basket will be cleared. Sign out of this shift?",
                    "Confirm sign out", JOptionPane.YES_NO_OPTION);
            if (answer != JOptionPane.YES_OPTION) return;
        }
        dispose();
        SwingUtilities.invokeLater(BortehDesign::showCashierLoginAndLaunch);
    }

    private void buildWindow() {
        LuxuryBackground shell = new LuxuryBackground(new BorderLayout(14, 12));
        shell.setBorder(new EmptyBorder(12, 16, 10, 16));
        headerPanel = (JPanel) buildHeader();
        shell.add(headerPanel, BorderLayout.NORTH);

        // A quiet, segmented three-screen navigation inspired by modern desktop settings.
        tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.setFont(new Font("Tahoma", Font.BOLD, 12));
        tabs.setBackground(CANVAS);
        tabs.setForeground(INK);
        tabs.setOpaque(false);
        tabs.setBorder(new EmptyBorder(3, 0, 0, 0));
        tabs.setUI(new javax.swing.plaf.basic.BasicTabbedPaneUI() {
            @Override protected void installDefaults() {
                super.installDefaults();
                tabInsets = new Insets(10, 18, 10, 18);
                selectedTabPadInsets = new Insets(0, 0, 0, 0);
                contentBorderInsets = new Insets(2, 0, 0, 0);
            }
            @Override protected void paintTabBackground(Graphics graphics, int placement, int index,
                    int x, int y, int width, int height, boolean selected) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(selected ? new Color(255, 255, 255, 245) : new Color(238, 232, 222, 170));
                g.fillRoundRect(x + 2, y + 2, width - 4, height - 3, 13, 13);
                if (selected) {
                    g.setColor(new Color(222, 203, 175));
                    g.drawRoundRect(x + 2, y + 2, width - 4, height - 3, 13, 13);
                }
                g.dispose();
            }
            @Override protected void paintTabBorder(Graphics graphics, int placement, int index,
                    int x, int y, int width, int height, boolean selected) { }
            @Override protected void paintContentBorder(Graphics graphics, int placement, int selectedIndex) { }
        });
        tabs.addTab("  SALES DESK  ", buildSalesScreen());
        tabs.addTab("  CHECKOUT  (0)  ", buildCheckoutScreen());
        tabs.addTab("  PRODUCT INVENTORY  ", buildInventoryScreen());
        for (int i = 0; i < tabs.getTabCount(); i++) {
            tabs.setBackgroundAt(i, i == 0 ? WHITE : new Color(244, 240, 233));
            tabs.setForegroundAt(i, DEEP_GOLD);
        }
        shell.add(tabs, BorderLayout.CENTER);
        shell.add(buildFooter(), BorderLayout.SOUTH);
        setContentPane(shell);
    }

    // =====================================================================
    // SET 2 - BRANDED HEADER, CATEGORY CARDS AND SALES SCREEN
    // =====================================================================
    private JComponent buildHeader() {
        GlassPanel header = new GlassPanel(new BorderLayout(16, 6));
        header.setBorder(new EmptyBorder(9, 16, 9, 18));
        header.setPreferredSize(new Dimension(100, 100));
        header.setMinimumSize(new Dimension(100, 82));

        JLabel logo = new JLabel(iconFromResource("/assets/borteh-logo.png", 76, 76));
        logo.setPreferredSize(new Dimension(82, 82));
        header.add(logo, BorderLayout.WEST);

        JPanel identity = new JPanel();
        identity.setOpaque(false);
        identity.setLayout(new BoxLayout(identity, BoxLayout.Y_AXIS));
        JLabel name = new JLabel("BORTEH'S LUXURY");
        name.setFont(new Font("Georgia", Font.BOLD, 25));
        name.setForeground(DEEP_GOLD);
        JLabel sub = new JLabel("Borteh_OO1  •  Since 2021  •  Luxury retail management");
        sub.setFont(new Font("Tahoma", Font.PLAIN, 11));
        sub.setForeground(MUTED);
        identity.add(Box.createVerticalGlue());
        identity.add(name);
        identity.add(Box.createVerticalStrut(5));
        identity.add(sub);
        identity.add(Box.createVerticalGlue());
        header.add(identity, BorderLayout.CENTER);

        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
        JPanel sessionLine = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        sessionLine.setOpaque(false);
        cashierStatusLabel = new JLabel("SHIFT ACTIVE  ·  " + cashierSession.displayName);
        cashierStatusLabel.setFont(new Font("Tahoma", Font.BOLD, 10));
        cashierStatusLabel.setForeground(new Color(71, 119, 83));
        cashierStatusLabel.setToolTipText("Signed in cashier: " + cashierSession.displayName);
        signOutButton.setFont(new Font("Tahoma", Font.BOLD, 9));
        sessionLine.add(cashierStatusLabel);
        sessionLine.add(addCashierButton);
        sessionLine.add(signOutButton);
        collectionLabel = new JLabel("THE LUXURY COLLECTION");
        collectionLabel.setFont(new Font("Tahoma", Font.BOLD, 10));
        collectionLabel.setForeground(GOLD);
        brandTaglineLabel = new JLabel("Beauty  •  Style  •  Elegance");
        brandTaglineLabel.setFont(new Font("Georgia", Font.ITALIC, 12));
        brandTaglineLabel.setForeground(MUTED);
        sessionLine.setAlignmentX(Component.RIGHT_ALIGNMENT);
        collectionLabel.setAlignmentX(Component.RIGHT_ALIGNMENT);
        brandTaglineLabel.setAlignmentX(Component.RIGHT_ALIGNMENT);
        right.add(Box.createVerticalGlue());
        right.add(sessionLine);
        right.add(Box.createVerticalStrut(6));
        right.add(collectionLabel);
        right.add(Box.createVerticalStrut(2));
        right.add(brandTaglineLabel);
        right.add(Box.createVerticalGlue());
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JComponent buildSalesScreen() {
        JPanel root = new JPanel(new BorderLayout(14, 14));
        root.setOpaque(true);
        root.setBackground(CANVAS);
        root.setBorder(new EmptyBorder(10, 4, 8, 4));

        JPanel intro = new JPanel(new BorderLayout());
        intro.setOpaque(false);
        JPanel introText = new JPanel();
        introText.setOpaque(false);
        introText.setLayout(new BoxLayout(introText, BoxLayout.Y_AXIS));
        JLabel heading = new JLabel("Welcome, " + cashierSession.displayName);
        heading.setFont(new Font("Georgia", Font.BOLD, 21));
        heading.setForeground(INK);
        JLabel caption = new JLabel("Discover the collection, then review the order at checkout.");
        caption.setFont(BODY);
        caption.setForeground(MUTED);
        introText.add(heading);
        introText.add(Box.createVerticalStrut(3));
        introText.add(caption);
        intro.add(introText, BorderLayout.WEST);
        JLabel code = new JLabel("BORTEH_OO1  /  SALES DESK");
        code.setFont(new Font("Tahoma", Font.BOLD, 10));
        code.setForeground(GOLD);
        intro.add(code, BorderLayout.EAST);
        root.add(intro, BorderLayout.NORTH);

        JPanel centre = new JPanel(new BorderLayout(0, 12));
        centre.setOpaque(false);
        centre.add(buildCategoryCards(), BorderLayout.NORTH);
        centre.add(buildProductCatalogue(), BorderLayout.CENTER);
        root.add(centre, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildCategoryCards() {
        categoryPanel = new JPanel(new GridLayout(1, 6, 10, 8));
        categoryPanel.setOpaque(false);
        categoryPanel.setBorder(new EmptyBorder(2, 2, 2, 2));
        categoryPanel.add(categoryTile("All", null, "All products"));
        for (int i = 0; i < CATEGORIES.length; i++) {
            categoryPanel.add(categoryTile(CATEGORIES[i], CATEGORY_IMAGES[i], CATEGORIES[i]));
        }
        categoryPanel.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) {
                resizeCategoryTiles();
            }
        });
        updateCategoryTileStyles();
        SwingUtilities.invokeLater(this::resizeCategoryTiles);
        return categoryPanel;
    }

    private JButton categoryTile(String category, String imageResource, String displayName) {
        CategoryTileButton tile = new CategoryTileButton();
        tile.setLayout(new BorderLayout(0, 5));
        tile.setPreferredSize(new Dimension(190, 154));
        tile.setBackground(WHITE);
        tile.setOpaque(false);
        tile.setContentAreaFilled(false);
        tile.setBorderPainted(false);
        tile.setBorder(new EmptyBorder(6, 6, 6, 6));
        tile.setFocusPainted(false);
        tile.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        tile.getAccessibleContext().setAccessibleName(displayName + " category");
        tile.getAccessibleContext().setAccessibleDescription("Filter the product catalogue to " + displayName + ".");

        JLabel image;
        if (imageResource == null) {
            image = new JLabel("ALL", SwingConstants.CENTER);
            image.setFont(new Font("Georgia", Font.BOLD, 22));
            image.setForeground(TERRACOTTA);
            image.setPreferredSize(new Dimension(170, 110));
        } else {
            image = new JLabel(coverIconFromResource(imageResource, 170, 110), SwingConstants.CENTER);
            image.setPreferredSize(new Dimension(170, 110));
        }
        categoryImageLabels.add(image);
        categoryImageResources.add(imageResource);
        JLabel title = new JLabel(displayName.toUpperCase(Locale.ROOT), SwingConstants.CENTER);
        title.setFont(new Font("Tahoma", Font.BOLD, 10));
        title.setForeground(DEEP_GOLD);
        tile.add(image, BorderLayout.CENTER);
        tile.add(title, BorderLayout.SOUTH);
        tile.addActionListener(e -> {
            categoryFilter = category;
            updateCategoryTileStyles();
            applyProductFilters();
        });
        tile.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) {
                tile.setHovering(true);
            }
            @Override public void mouseExited(MouseEvent e) {
                tile.setHovering(false);
            }
        });
        categoryButtons.add(tile);
        return tile;
    }

    private void updateCategoryTileStyles() {
        for (int i = 0; i < categoryButtons.size(); i++) {
            String category = i == 0 ? "All" : CATEGORIES[i - 1];
            CategoryTileButton tile = categoryButtons.get(i);
            boolean selected = categoryFilter.equals(category);
            tile.setBackground(selected ? new Color(255, 246, 224) : WHITE);
            tile.setSelectedCategory(selected);
            tile.repaint();
        }
    }

    // Reflow category tiles and pane splits whenever the user resizes the window.
    // This keeps the layout usable on standard laptops as well as larger displays.
    private void adjustResponsiveLayout() {
        if (!isDisplayable() && getWidth() <= 0) return;
        int width = Math.max(820, getWidth());
        boolean compact = width < 1080;
        boolean veryCompact = width < 940;

        if (checkoutSplit != null) {
            int desired = compact ? JSplitPane.VERTICAL_SPLIT : JSplitPane.HORIZONTAL_SPLIT;
            if (checkoutSplit.getOrientation() != desired) {
                checkoutSplit.setOrientation(desired);
                checkoutSplit.setResizeWeight(compact ? 0.56 : 0.66);
                checkoutSplit.setDividerLocation(compact ? 0.56 : 0.65);
            }
        }
        if (inventorySplit != null) {
            int desired = compact ? JSplitPane.VERTICAL_SPLIT : JSplitPane.HORIZONTAL_SPLIT;
            if (inventorySplit.getOrientation() != desired) {
                inventorySplit.setOrientation(desired);
                inventorySplit.setResizeWeight(compact ? 0.58 : 0.68);
                inventorySplit.setDividerLocation(compact ? 0.58 : 0.68);
            }
        }

        if (brandTaglineLabel != null) brandTaglineLabel.setVisible(!compact);
        if (collectionLabel != null) collectionLabel.setVisible(!veryCompact);
        if (cashierStatusLabel != null) {
            cashierStatusLabel.setFont(new Font("Tahoma", Font.BOLD, veryCompact ? 9 : 10));
        }
        if (headerPanel != null) {
            headerPanel.setPreferredSize(new Dimension(100, compact ? 88 : 100));
        }
        if (footerCurrencyLabel != null) footerCurrencyLabel.setVisible(!veryCompact);

        int productRowHeight = compact ? 82 : 96;
        if (productTable != null) productTable.setRowHeight(productRowHeight);
        if (inventoryTable != null) inventoryTable.setRowHeight(productRowHeight);
        if (productTable != null && productTable.getColumnModel().getColumnCount() > 0) {
            productTable.getColumnModel().getColumn(0).setPreferredWidth(compact ? 82 : 100);
            productTable.getColumnModel().getColumn(0).setMaxWidth(compact ? 90 : 110);
        }
        if (inventoryTable != null && inventoryTable.getColumnModel().getColumnCount() > 0) {
            inventoryTable.getColumnModel().getColumn(0).setPreferredWidth(compact ? 82 : 100);
            inventoryTable.getColumnModel().getColumn(0).setMaxWidth(compact ? 90 : 110);
        }
        resizeCategoryTiles();
        revalidate();
        repaint();
    }

    private void resizeCategoryTiles() {
        if (categoryPanel == null || categoryButtons.isEmpty()) return;
        int available = categoryPanel.getWidth();
        if (available <= 0) available = Math.max(820, getWidth()) - 72;
        available = Math.max(560, available - 4);

        int columns = available < 760 ? 3 : 6;
        int rows = (categoryButtons.size() + columns - 1) / columns;
        int gap = 10;
        int tileWidth = Math.max(118, (available - gap * (columns - 1)) / columns);
        int imageWidth = Math.max(104, tileWidth - 16);
        int imageHeight = Math.max(76, Math.min(138, (int) Math.round(imageWidth * 0.64)));
        int tileHeight = imageHeight + 42;

        LayoutManager current = categoryPanel.getLayout();
        if (!(current instanceof GridLayout grid)
                || grid.getRows() != rows || grid.getColumns() != columns) {
            categoryPanel.setLayout(new GridLayout(rows, columns, gap, 8));
        }
        for (int i = 0; i < categoryButtons.size(); i++) {
            CategoryTileButton tile = categoryButtons.get(i);
            tile.setPreferredSize(new Dimension(tileWidth, tileHeight));
            JLabel imageLabel = categoryImageLabels.get(i);
            imageLabel.setPreferredSize(new Dimension(imageWidth, imageHeight));
            String resource = categoryImageResources.get(i);
            if (resource != null) {
                imageLabel.setIcon(coverIconFromResource(resource, imageWidth, imageHeight));
            }
        }
        categoryPanel.setPreferredSize(new Dimension(available, rows * tileHeight + (rows - 1) * 8 + 4));
        categoryPanel.revalidate();
        categoryPanel.repaint();
    }

    private JComponent buildProductCatalogue() {
        GlassPanel panel = new GlassPanel(new BorderLayout(10, 12));
        panel.setBorder(new EmptyBorder(16, 16, 16, 16));
        panel.setMinimumSize(new Dimension(430, 280));

        JPanel top = new JPanel(new BorderLayout(12, 8));
        top.setOpaque(false);
        JPanel labels = new JPanel();
        labels.setOpaque(false);
        labels.setLayout(new BoxLayout(labels, BoxLayout.Y_AXIS));
        JLabel title = sectionTitle("THE COLLECTION");
        JLabel sub = new JLabel("Select an item to add it to the basket");
        sub.setFont(new Font("Tahoma", Font.PLAIN, 10));
        sub.setForeground(MUTED);
        labels.add(title);
        labels.add(Box.createVerticalStrut(3));
        labels.add(sub);
        top.add(labels, BorderLayout.WEST);
        styleInput(searchField);
        searchField.setPreferredSize(new Dimension(210, 36));
        searchField.setToolTipText("Search by product name, SKU or category");
        top.add(searchField, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH);

        productTable.setModel(productModel);
        productTable.getAccessibleContext().setAccessibleName("Borteh's Luxury product catalogue");
        productTable.getAccessibleContext().setAccessibleDescription("Active products with SKU, category, selling price, stock and photo.");
        productTable.setAutoCreateRowSorter(true);
        productTable.getColumnModel().getColumn(0).setPreferredWidth(100);
        productTable.getColumnModel().getColumn(0).setMaxWidth(110);
        productTable.getColumnModel().getColumn(1).setPreferredWidth(86);
        productTable.getColumnModel().getColumn(2).setPreferredWidth(190);
        productTable.getColumnModel().getColumn(3).setPreferredWidth(100);
        productTable.getColumnModel().getColumn(4).setPreferredWidth(90);
        productTable.getColumnModel().getColumn(5).setPreferredWidth(75);
        productTable.getColumnModel().getColumn(0).setCellRenderer(new ProductImageRenderer());
        panel.add(new JScrollPane(productTable), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        JLabel hint = new JLabel("Tip: double-click a product row to add it quickly.");
        hint.setFont(new Font("Tahoma", Font.ITALIC, 10));
        hint.setForeground(MUTED);
        bottom.add(hint, BorderLayout.WEST);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        openCheckoutButton.setFont(new Font("Tahoma", Font.BOLD, 10));
        addButton.setFont(new Font("Tahoma", Font.BOLD, 10));
        actions.add(addButton);
        actions.add(openCheckoutButton);
        bottom.add(actions, BorderLayout.EAST);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private JComponent buildCheckoutScreen() {
        JPanel root = new JPanel(new BorderLayout(14, 12));
        root.setOpaque(true);
        root.setBackground(CANVAS);
        root.setBorder(new EmptyBorder(10, 4, 8, 4));

        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        JPanel titleStack = new JPanel();
        titleStack.setOpaque(false);
        titleStack.setLayout(new BoxLayout(titleStack, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Checkout");
        title.setFont(new Font("Georgia", Font.BOLD, 22));
        title.setForeground(INK);
        JLabel subtitle = new JLabel("Review the basket, confirm customer details and complete the sale.");
        subtitle.setFont(BODY);
        subtitle.setForeground(MUTED);
        titleStack.add(title);
        titleStack.add(Box.createVerticalStrut(3));
        titleStack.add(subtitle);
        heading.add(titleStack, BorderLayout.WEST);
        JLabel step = new JLabel("BORTEH_OO1  /  ORDER REVIEW");
        step.setFont(new Font("Tahoma", Font.BOLD, 10));
        step.setForeground(GOLD);
        heading.add(step, BorderLayout.EAST);
        root.add(heading, BorderLayout.NORTH);

        JComponent orderDetails = buildCheckoutDetailsPanel();
        JScrollPane detailsScroll = new JScrollPane(orderDetails);
        detailsScroll.setBorder(null);
        detailsScroll.setOpaque(false);
        detailsScroll.getViewport().setOpaque(false);
        detailsScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        detailsScroll.getVerticalScrollBar().setUnitIncrement(18);
        detailsScroll.setMinimumSize(new Dimension(270, 210));

        checkoutSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                buildBasketPanel(), detailsScroll);
        checkoutSplit.setResizeWeight(0.66);
        checkoutSplit.setDividerSize(9);
        checkoutSplit.setBorder(null);
        checkoutSplit.setOpaque(false);
        root.add(checkoutSplit, BorderLayout.CENTER);
        return root;
    }

    private JComponent buildBasketPanel() {
        GlassPanel panel = new GlassPanel(new BorderLayout(10, 12));
        panel.setBorder(new EmptyBorder(16, 16, 14, 16));
        panel.setMinimumSize(new Dimension(300, 230));

        JPanel titleArea = new JPanel(new BorderLayout(8, 0));
        titleArea.setOpaque(false);
        titleArea.add(sectionTitle("YOUR BASKET"), BorderLayout.WEST);
        basketCountLabel.setFont(new Font("Tahoma", Font.BOLD, 10));
        basketCountLabel.setForeground(GOLD);
        basketCountLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        titleArea.add(basketCountLabel, BorderLayout.EAST);
        panel.add(titleArea, BorderLayout.NORTH);

        basketTable.setModel(basketModel);
        basketTable.getAccessibleContext().setAccessibleName("Current sales basket");
        basketTable.getAccessibleContext().setAccessibleDescription(
                "Products and quantities selected for this sale. Repeated selections are merged into one line.");
        basketTable.setRowHeight(38);
        basketTable.getColumnModel().getColumn(0).setPreferredWidth(250);
        basketTable.getColumnModel().getColumn(1).setPreferredWidth(60);
        basketTable.getColumnModel().getColumn(2).setPreferredWidth(105);
        basketTable.getColumnModel().getColumn(3).setPreferredWidth(115);

        JScrollPane basketScroll = new JScrollPane(basketTable);
        basketScroll.setPreferredSize(new Dimension(620, 300));
        basketScroll.setMinimumSize(new Dimension(250, 130));
        basketScroll.getViewport().setBackground(WHITE);
        basketScroll.setBorder(new LineBorder(new Color(226, 216, 201), 1, true));
        panel.add(basketScroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(8, 6));
        bottom.setOpaque(false);
        basketHintLabel.setFont(new Font("Tahoma", Font.PLAIN, 10));
        basketHintLabel.setForeground(MUTED);
        bottom.add(basketHintLabel, BorderLayout.NORTH);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        actions.setOpaque(false);
        JButton decreaseButton = new SoftButton("− Quantity");
        JButton increaseButton = new SoftButton("+ Quantity");
        JButton removeButton = new SoftButton("Remove line");
        JButton clearButton = new SoftButton("Clear basket");
        for (JButton button : List.of(decreaseButton, increaseButton, removeButton, clearButton)) {
            button.setFont(new Font("Tahoma", Font.BOLD, 10));
            button.setBorder(new EmptyBorder(7, 11, 7, 11));
        }
        actions.add(decreaseButton);
        actions.add(increaseButton);
        actions.add(removeButton);
        actions.add(clearButton);
        decreaseButton.addActionListener(e -> decreaseSelectedBasketItem());
        increaseButton.addActionListener(e -> increaseSelectedBasketItem());
        removeButton.addActionListener(e -> removeSelectedBasketItem());
        clearButton.addActionListener(e -> clearBasket());
        bottom.add(actions, BorderLayout.SOUTH);
        panel.add(bottom, BorderLayout.SOUTH);
        updateBasketSummary();
        return panel;
    }

    private JComponent buildCheckoutDetailsPanel() {
        GlassPanel panel = new GlassPanel(new BorderLayout(12, 12));
        panel.setBorder(new EmptyBorder(18, 18, 18, 18));
        panel.setMinimumSize(new Dimension(270, 330));
        panel.setPreferredSize(new Dimension(350, 410));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.add(sectionTitle("ORDER DETAILS"));
        JLabel note = new JLabel("Customer and payment information");
        note.setFont(new Font("Tahoma", Font.PLAIN, 10));
        note.setForeground(MUTED);
        top.add(Box.createVerticalStrut(4));
        top.add(note);
        panel.add(top, BorderLayout.NORTH);

        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0; c.gridy = 0; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(8, 0, 4, 0);
        fields.add(formLabel("CUSTOMER NAME"), c);
        c.gridy++;
        styleInput(customerField);
        customerField.setPreferredSize(new Dimension(100, 38));
        customerField.setToolTipText("Leave blank for Walk-in Customer");
        fields.add(customerField, c);
        c.gridy++;
        c.insets = new Insets(14, 0, 4, 0);
        fields.add(formLabel("PAYMENT METHOD"), c);
        c.gridy++;
        c.insets = new Insets(0, 0, 4, 0);
        styleCombo(paymentBox);
        paymentBox.setPreferredSize(new Dimension(100, 38));
        fields.add(paymentBox, c);
        c.gridy++;
        c.insets = new Insets(14, 0, 4, 0);
        fields.add(formLabel("CASH RECEIVED (LE)"), c);
        c.gridy++;
        c.insets = new Insets(0, 0, 4, 0);
        styleInput(cashField);
        cashField.setPreferredSize(new Dimension(100, 38));
        fields.add(cashField, c);
        panel.add(fields, BorderLayout.CENTER);

        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        JSeparator separator = new JSeparator();
        separator.setForeground(new Color(230, 220, 204));
        bottom.add(separator);
        bottom.add(Box.createVerticalStrut(12));
        JPanel total = new JPanel(new BorderLayout(8, 0));
        total.setOpaque(false);
        total.add(sectionTitle("TOTAL DUE"), BorderLayout.WEST);
        totalLabel.setFont(new Font("Georgia", Font.BOLD, 25));
        totalLabel.setForeground(DEEP_GOLD);
        total.add(totalLabel, BorderLayout.EAST);
        bottom.add(total);
        bottom.add(Box.createVerticalStrut(14));
        checkoutButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        checkoutButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        checkoutButton.setPreferredSize(new Dimension(100, 42));
        bottom.add(checkoutButton);
        bottom.add(Box.createVerticalStrut(10));
        JLabel saved = new JLabel("Sales are recorded securely in PostgreSQL.", SwingConstants.CENTER);
        saved.setFont(new Font("Tahoma", Font.ITALIC, 9));
        saved.setForeground(MUTED);
        saved.setAlignmentX(Component.CENTER_ALIGNMENT);
        bottom.add(saved);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    // =====================================================================
    // SET 3 - INVENTORY SCREEN AND PRODUCT PHOTO UPLOAD
    // =====================================================================
    private JComponent buildInventoryScreen() {
        JPanel root = new JPanel(new BorderLayout(14, 0));
        root.setOpaque(true);
        root.setBackground(CANVAS);
        root.setBorder(new EmptyBorder(14, 4, 10, 4));

        GlassPanel tablePanel = new GlassPanel(new BorderLayout(8, 10));
        tablePanel.setBorder(new EmptyBorder(16, 16, 16, 16));
        JPanel tableHead = new JPanel(new BorderLayout());
        tableHead.setOpaque(false);
        tableHead.add(sectionTitle("INVENTORY MANAGEMENT"), BorderLayout.WEST);
        JLabel note = new JLabel("SELECT A ROW TO EDIT");
        note.setFont(new Font("Tahoma", Font.BOLD, 9));
        note.setForeground(GOLD);
        tableHead.add(note, BorderLayout.EAST);
        tablePanel.add(tableHead, BorderLayout.NORTH);
        inventoryTable.setModel(inventoryModel);
        inventoryTable.getAccessibleContext().setAccessibleName("Product inventory table");
        inventoryTable.getAccessibleContext().setAccessibleDescription("Select a product to update its details, image, stock or status.");
        inventoryTable.setAutoCreateRowSorter(true);
        inventoryTable.getColumnModel().getColumn(0).setPreferredWidth(100);
        inventoryTable.getColumnModel().getColumn(0).setMaxWidth(110);
        inventoryTable.getColumnModel().getColumn(0).setCellRenderer(new ProductImageRenderer());
        tablePanel.add(new JScrollPane(inventoryTable), BorderLayout.CENTER);

        GlassPanel form = new GlassPanel(new BorderLayout(8, 10));
        form.setBorder(new EmptyBorder(16, 16, 16, 16));
        form.setPreferredSize(new Dimension(390, 560));
        form.setMinimumSize(new Dimension(280, 330));
        form.add(sectionTitle("PRODUCT DETAILS"), BorderLayout.NORTH);

        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        addField(fields, 0, "SKU / Product code", skuField);
        addField(fields, 1, "Product name", nameField);
        addField(fields, 2, "Category", categoryField);
        addField(fields, 3, "Selling price (Le)", priceField);
        addField(fields, 4, "Stock quantity", stockField);
        addField(fields, 5, "Low-stock alert level", reorderField);
        styleInput(skuField); styleInput(nameField); styleInput(priceField);
        styleInput(stockField); styleInput(reorderField); styleCombo(categoryField);
        categoryField.setEditable(true);
        form.add(fields, BorderLayout.CENTER);

        JPanel photoBox = new JPanel(new BorderLayout(9, 0));
        photoBox.setOpaque(false);
        imagePreview.setPreferredSize(new Dimension(178, 136));
        imagePreview.getAccessibleContext().setAccessibleName("Product photo preview");
        imagePreview.getAccessibleContext().setAccessibleDescription("Preview of the photograph selected for this product.");
        imagePreview.setFont(new Font("Tahoma", Font.PLAIN, 9));
        imagePreview.setForeground(MUTED);
        imagePreview.setBorder(new LineBorder(new Color(228, 211, 184), 1, true));
        photoBox.add(imagePreview, BorderLayout.WEST);
        JPanel photoActions = new JPanel();
        photoActions.setOpaque(false);
        photoActions.setLayout(new BoxLayout(photoActions, BoxLayout.Y_AXIS));
        photoActions.add(uploadImageButton);
        JButton removePhoto = new SoftButton("Remove photo");
        removePhoto.setAlignmentX(Component.LEFT_ALIGNMENT);
        photoActions.add(Box.createVerticalStrut(6));
        photoActions.add(removePhoto);
        removePhoto.addActionListener(e -> {
            selectedImageData = null;
            showImagePreview(null);
        });
        photoBox.add(photoActions, BorderLayout.CENTER);

        JPanel actions = new JPanel(new GridLayout(1, 2, 8, 0));
        actions.setOpaque(false);
        actions.add(saveProductButton);
        actions.add(deactivateButton);
        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.add(photoBox);
        bottom.add(Box.createVerticalStrut(12));
        bottom.add(actions);
        bottom.add(Box.createVerticalStrut(8));
        JLabel photoNote = new JLabel("Product photos are stored inside PostgreSQL.");
        photoNote.setFont(new Font("Tahoma", Font.ITALIC, 9));
        photoNote.setForeground(MUTED);
        bottom.add(photoNote);
        form.add(bottom, BorderLayout.SOUTH);

        JScrollPane formScroll = new JScrollPane(form);
        formScroll.setBorder(null);
        formScroll.setOpaque(false);
        formScroll.getViewport().setOpaque(false);
        formScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        formScroll.getVerticalScrollBar().setUnitIncrement(18);

        inventorySplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tablePanel, formScroll);
        inventorySplit.setResizeWeight(0.68);
        inventorySplit.setDividerSize(8);
        inventorySplit.setBorder(null);
        inventorySplit.setOpaque(false);
        root.add(inventorySplit, BorderLayout.CENTER);
        return root;
    }

    private void addField(JPanel panel, int row, String label, JComponent field) {
        GridBagConstraints left = new GridBagConstraints();
        left.gridx = 0; left.gridy = row; left.weightx = 0.40;
        left.fill = GridBagConstraints.HORIZONTAL;
        left.insets = new Insets(5, 0, 5, 9);
        JLabel caption = formLabel(label);
        panel.add(caption, left);

        GridBagConstraints right = new GridBagConstraints();
        right.gridx = 1; right.gridy = row; right.weightx = 0.60;
        right.fill = GridBagConstraints.HORIZONTAL;
        right.insets = new Insets(5, 0, 5, 0);
        panel.add(field, right);
    }

    private void chooseProductPhoto() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Choose a product photo");
        chooser.setFileFilter(new FileNameExtensionFilter(
                "Product images (JPG, JPEG, PNG, GIF)", "jpg", "jpeg", "png", "gif"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File selected = chooser.getSelectedFile();
        try {
            if (Files.size(selected.toPath()) > 5L * 1024 * 1024) {
                showError("Please choose an image smaller than 5 MB.");
                return;
            }
            byte[] data = Files.readAllBytes(selected.toPath());
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
            if (image == null) {
                showError("The selected file is not a supported image.");
                return;
            }
            selectedImageData = data;
            showImagePreview(selectedImageData);
        } catch (IOException ex) {
            showError("Could not read the selected image: " + ex.getMessage());
        }
    }

    private void showImagePreview(byte[] imageData) {
        if (imageData == null) {
            imagePreview.setIcon(null);
            imagePreview.setText("No product image selected");
            return;
        }
        imagePreview.setText("");
        imagePreview.setIcon(imageIcon(imageData, 168, 126));
    }

    // =====================================================================
    // SET 4 - EVENT HANDLING, SEARCH, CART, CHECKOUT AND RECEIPT
    // =====================================================================
    private void connectEvents() {
        uploadImageButton.addActionListener(e -> chooseProductPhoto());
        saveProductButton.addActionListener(e -> saveProduct());
        deactivateButton.addActionListener(e -> deactivateSelectedProduct());
        addButton.addActionListener(e -> addSelectedProduct());
        checkoutButton.addActionListener(e -> completeSale());
        openCheckoutButton.addActionListener(e -> openCheckout());
        addCashierButton.addActionListener(e -> addCashierAccount());
        signOutButton.addActionListener(e -> signOut());
        productTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) addSelectedProduct();
            }
        });
        inventoryTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && inventoryTable.getSelectedRow() >= 0) {
                int row = inventoryTable.convertRowIndexToModel(inventoryTable.getSelectedRow());
                loadProductIntoForm(inventoryModel.getProductAt(row));
            }
        });
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyProductFilters(); }
            @Override public void removeUpdate(DocumentEvent e) { applyProductFilters(); }
            @Override public void changedUpdate(DocumentEvent e) { applyProductFilters(); }
        });
        paymentBox.addActionListener(e -> cashField.setEnabled(paymentBox.getSelectedIndex() == 0));
        cashField.setEnabled(true);
    }

    private void openCheckout() {
        if (tabs != null) tabs.setSelectedIndex(1);
    }

    private void refreshAllProducts() {
        databaseConnected = service.testConnection();
        if (!databaseConnected) {
            updateConnectionStatus(false, "Could not connect. Check PostgreSQL and POS_DB_PASSWORD.");
            products.clear();
            productModel.setProducts(products);
            inventoryModel.setProducts(products);
            checkoutButton.setEnabled(false);
            return;
        }
        try {
            products.clear();
            products.addAll(service.loadProducts(true));
            productModel.setProducts(products);
            inventoryModel.setProducts(service.loadProducts(false));
            applyProductFilters();
            updateConnectionStatus(true, products.size() + " active products loaded");
            checkoutButton.setEnabled(true);
        } catch (Exception ex) {
            databaseConnected = false;
            updateConnectionStatus(false, ex.getMessage());
            showError("Could not load products: " + ex.getMessage());
        }
    }

    private void updateConnectionStatus(boolean connected, String detail) {
        if (connected) {
            databaseStatus.setText("● PostgreSQL connected  |  " + detail);
            databaseStatus.setForeground(new Color(48, 126, 83));
        } else {
            databaseStatus.setText("● PostgreSQL not connected  |  " + detail);
            databaseStatus.setForeground(new Color(170, 65, 48));
        }
    }

    private void applyProductFilters() {
        String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<RetailPOS.Product> filtered = products.stream()
                .filter(product -> categoryFilter.equals("All") || product.category.equalsIgnoreCase(categoryFilter))
                .filter(product -> query.isEmpty() || product.name.toLowerCase(Locale.ROOT).contains(query)
                        || product.sku.toLowerCase(Locale.ROOT).contains(query)
                        || product.category.toLowerCase(Locale.ROOT).contains(query))
                .toList();
        productModel.setProducts(filtered);
    }

    private void addSelectedProduct() {
        int selectedRow = productTable.getSelectedRow();
        if (selectedRow < 0) {
            showError("Select a product from the collection first.");
            return;
        }
        RetailPOS.Product product = productModel.getProductAt(productTable.convertRowIndexToModel(selectedRow));
        if (product.stock < 1) {
            showError("This product is out of stock.");
            return;
        }
        for (RetailPOS.CartItem item : basket) {
            if (item.product.id == product.id) {
                if (item.quantity >= product.stock) {
                    showError("Basket quantity cannot exceed available stock.");
                    return;
                }
                item.quantity++;
                basketModel.refresh();
                updateTotal();
                showBasketFeedback(product.name + " quantity increased to " + item.quantity + ".");
                return;
            }
        }
        basket.add(new RetailPOS.CartItem(product));
        basketModel.refresh();
        updateTotal();
        showBasketFeedback(product.name + " added to your basket.");
    }

    private void increaseSelectedBasketItem() {
        int row = basketTable.getSelectedRow();
        if (row < 0) { showError("Select a basket line first."); return; }
        RetailPOS.CartItem item = basket.get(basketTable.convertRowIndexToModel(row));
        if (item.quantity >= item.product.stock) {
            showError("Basket quantity cannot exceed available stock.");
            return;
        }
        item.quantity++;
        basketModel.refresh();
        basketTable.setRowSelectionInterval(row, row);
        updateTotal();
    }

    private void decreaseSelectedBasketItem() {
        int row = basketTable.getSelectedRow();
        if (row < 0) { showError("Select a basket line first."); return; }
        int modelRow = basketTable.convertRowIndexToModel(row);
        RetailPOS.CartItem item = basket.get(modelRow);
        if (item.quantity <= 1) basket.remove(modelRow);
        else item.quantity--;
        basketModel.refresh();
        updateTotal();
    }

    private void showBasketFeedback(String message) {
        // Status text is intentionally static; the checkout should not flash or pulse.
        basketHintLabel.setText(message);
        basketHintLabel.setForeground(new Color(142, 91, 43));
    }

    private void removeSelectedBasketItem() {
        int row = basketTable.getSelectedRow();
        if (row >= 0) {
            basket.remove(basketTable.convertRowIndexToModel(row));
            basketModel.refresh();
            updateTotal();
        }
    }

    private void clearBasket() {
        basket.clear();
        basketModel.refresh();
        updateTotal();
    }

    private void updateTotal() {
        BigDecimal total = basket.stream().map(RetailPOS.CartItem::lineTotal)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        totalLabel.setText("Le " + total.toPlainString());
        updateBasketSummary();
    }

    private void updateBasketSummary() {
        int units = basket.stream().mapToInt(item -> item.quantity).sum();
        basketCountLabel.setText(basket.size() + " LINE" + (basket.size() == 1 ? "" : "S")
                + "  ·  " + units + " ITEM" + (units == 1 ? "" : "S"));
        openCheckoutButton.setText("Review checkout  ·  " + units + "  →");
        openCheckoutButton.setEnabled(units > 0);
        if (tabs != null && tabs.getTabCount() > 1) {
            tabs.setTitleAt(1, "  CHECKOUT  (" + units + ")  ");
        }
        if (basket.isEmpty()) {
            basketHintLabel.setText("Your basket is empty. Add products from the collection.");
            basketHintLabel.setForeground(MUTED);
        } else {
            basketHintLabel.setText("Same product selections merge into one line. Select a row to adjust quantity.");
            basketHintLabel.setForeground(new Color(111, 101, 87));
        }
    }

    private void addCashierAccount() {
        JTextField displayName = new JTextField();
        JTextField username = new JTextField();
        JPasswordField managerPin = new JPasswordField();
        JPasswordField newPin = new JPasswordField();
        JPasswordField confirmPin = new JPasswordField();
        styleInput(displayName);
        styleInput(username);
        styleInput(managerPin);
        styleInput(newPin);
        styleInput(confirmPin);

        JPanel form = new JPanel(new GridLayout(5, 2, 10, 9));
        form.setBorder(new EmptyBorder(12, 12, 8, 12));
        form.add(formLabel("Your PIN (authorise)"));
        form.add(managerPin);
        form.add(formLabel("New cashier full name"));
        form.add(displayName);
        form.add(formLabel("New username"));
        form.add(username);
        form.add(formLabel("New cashier PIN"));
        form.add(newPin);
        form.add(formLabel("Confirm new PIN"));
        form.add(confirmPin);

        int choice = JOptionPane.showConfirmDialog(this, form,
                "Add a cashier account · Borteh_OO1", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;

        char[] authorisation = managerPin.getPassword();
        char[] pin = newPin.getPassword();
        char[] confirmation = confirmPin.getPassword();
        try {
            RetailPOS.Cashier verified = service.authenticateCashier(cashierSession.username, authorisation);
            if (verified == null) {
                throw new IllegalArgumentException("Your cashier PIN is incorrect. The new account was not created.");
            }
            if (!Arrays.equals(pin, confirmation)) {
                throw new IllegalArgumentException("The new cashier PIN entries do not match.");
            }
            RetailPOS.Cashier created = service.createCashierAccount(
                    username.getText(), displayName.getText(), pin);
            JOptionPane.showMessageDialog(this,
                    "Cashier account created successfully.\nUsername: " + created.username +
                            "\nThe new cashier can now sign in after you sign out.",
                    "Cashier account created", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            showError(ex.getMessage());
        } finally {
            Arrays.fill(authorisation, '\0');
            Arrays.fill(pin, '\0');
            Arrays.fill(confirmation, '\0');
        }
    }

    private void completeSale() {
        try {
            if (!databaseConnected) throw new IllegalStateException("PostgreSQL is not connected.");
            if (basket.isEmpty()) throw new IllegalArgumentException("Your basket is empty.");

            String customer = customerField.getText().trim();
            if (customer.isBlank()) customer = "Walk-in Customer";
            if (customer.length() > 120) {
                throw new IllegalArgumentException("Customer name must not exceed 120 characters.");
            }

            RetailPOS.PaymentMethod paymentMethod = paymentBox.getSelectedIndex() == 0
                    ? new RetailPOS.CashPayment() : new RetailPOS.CardDemoPayment();
            BigDecimal total = basket.stream().map(RetailPOS.CartItem::lineTotal)
                    .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
            BigDecimal tendered = paymentMethod instanceof RetailPOS.CashPayment
                    ? new BigDecimal(cashField.getText().trim()) : total;
            RetailPOS.PaymentResult payment = paymentMethod.process(total, tendered);
            List<RetailPOS.CartItem> soldItems = new ArrayList<>(basket);
            RetailPOS.SaleReceipt receipt = service.completeSale(
                    soldItems, cashierSession, customer, paymentMethod, payment);
            showReceipt(receipt, paymentMethod, soldItems, total);
            clearBasket();
            cashField.setText("0.00");
            customerField.setText("");
            refreshAllProducts();
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    private void showReceipt(RetailPOS.SaleReceipt receipt,
                             RetailPOS.PaymentMethod method, List<RetailPOS.CartItem> soldItems,
                             BigDecimal total) {
        StringBuilder html = new StringBuilder("<html><body style='font-family:Tahoma;width:370px;color:#372b23'>");
        html.append("<div style='text-align:center;color:#8b542b'><h2>BORTEH'S LUXURY</h2>")
                .append("<small>Borteh_OO1  ·  Since 2021</small><p>SALES RECEIPT</p></div><hr>")
                .append("Receipt: ").append(receipt.receiptNumber)
                .append("<br>Customer: ").append(escape(receipt.customerName))
                .append("<br>Cashier: ").append(escape(receipt.cashierName))
                .append("<br>Date: ").append(java.time.LocalDateTime.now().format(
                        java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")))
                .append("<br>Payment: ").append(method.displayName())
                .append("<hr><table width='100%'>");
        for (RetailPOS.CartItem item : soldItems) {
            html.append("<tr><td>").append(escape(item.product.name)).append(" x ").append(item.quantity)
                    .append("</td><td align='right'>Le ").append(item.lineTotal().toPlainString()).append("</td></tr>");
        }
        html.append("</table><hr><b>Total: Le ").append(total.toPlainString()).append("</b><br>")
                .append("Payment received: Le ").append(receipt.payment.received.toPlainString()).append("<br>")
                .append("Change: Le ").append(receipt.payment.change.toPlainString())
                .append("<p style='text-align:center'>Thank you for choosing Borteh's Luxury.</p></body></html>");
        JOptionPane.showMessageDialog(this, new JLabel(html.toString()),
                "Sale saved - " + receipt.receiptNumber, JOptionPane.INFORMATION_MESSAGE);
    }

    private void saveProduct() {
        try {
            if (!databaseConnected) throw new IllegalStateException("Connect to PostgreSQL before changing inventory.");
            String category = String.valueOf(categoryField.getEditor().getItem()).trim();
            RetailPOS.Product product = new RetailPOS.Product(
                    selectedProductId,
                    skuField.getText().trim(),
                    nameField.getText().trim(),
                    category,
                    new BigDecimal(priceField.getText().trim()),
                    Integer.parseInt(stockField.getText().trim()),
                    Integer.parseInt(reorderField.getText().trim()),
                    true,
                    selectedImageData);
            validateProduct(product);
            service.saveProduct(product);
            refreshAllProducts();
            clearProductForm();
            JOptionPane.showMessageDialog(this, "Product saved successfully.",
                    "Borteh's Luxury", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    private void loadProductIntoForm(RetailPOS.Product product) {
        selectedProductId = product.id;
        skuField.setText(product.sku);
        nameField.setText(product.name);
        categoryField.setSelectedItem(product.category);
        priceField.setText(product.price.toPlainString());
        stockField.setText(String.valueOf(product.stock));
        reorderField.setText(String.valueOf(product.reorderLevel));
        selectedImageData = product.imageData;
        showImagePreview(selectedImageData);
    }

    private void deactivateSelectedProduct() {
        try {
            if (!databaseConnected) throw new IllegalStateException("Connect to PostgreSQL first.");
            if (selectedProductId <= 0) throw new IllegalArgumentException("Select a product from the inventory table.");
            int answer = JOptionPane.showConfirmDialog(this,
                    "Deactivate this product? It will no longer appear in the sales catalogue.",
                    "Confirm product deactivation", JOptionPane.YES_NO_OPTION);
            if (answer == JOptionPane.YES_OPTION) {
                service.deactivateProduct(selectedProductId);
                refreshAllProducts();
                clearProductForm();
            }
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    private void clearProductForm() {
        selectedProductId = -1;
        skuField.setText("");
        nameField.setText("");
        categoryField.setSelectedItem("Makeup");
        priceField.setText("");
        stockField.setText("");
        reorderField.setText("0");
        selectedImageData = null;
        showImagePreview(null);
        inventoryTable.clearSelection();
    }

    private void validateProduct(RetailPOS.Product product) {
        if (product.sku.isBlank() || product.name.isBlank() || product.category.isBlank()) {
            throw new IllegalArgumentException("SKU, product name and category are required.");
        }
        if (product.price.signum() < 0 || product.stock < 0 || product.reorderLevel < 0) {
            throw new IllegalArgumentException("Price and stock values cannot be negative.");
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this,
                message == null || message.isBlank() ? "An unexpected error occurred." : message,
                "Borteh's Luxury", JOptionPane.WARNING_MESSAGE);
    }

    private JComponent buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.setBorder(new EmptyBorder(2, 4, 0, 4));
        databaseStatus.setFont(new Font("Tahoma", Font.BOLD, 10));
        databaseStatus.setForeground(MUTED);
        footerCurrencyLabel = new JLabel("Currency: Sierra Leonean Leone (Le)   •   Borteh_OO1");
        footerCurrencyLabel.setFont(new Font("Tahoma", Font.PLAIN, 10));
        footerCurrencyLabel.setForeground(MUTED);
        footer.add(databaseStatus, BorderLayout.WEST);
        footer.add(footerCurrencyLabel, BorderLayout.EAST);
        return footer;
    }

    // =====================================================================
    // SET 5 - TABLE MODELS, IMAGE RENDERERS AND REUSABLE DESIGN COMPONENTS
    // =====================================================================
    private void styleTables() {
        styleTable(productTable);
        styleTable(inventoryTable);
        styleTable(basketTable);
        productTable.getColumnModel().getColumn(5).setCellRenderer(new LowStockRenderer());
        inventoryTable.getColumnModel().getColumn(5).setCellRenderer(new LowStockRenderer());
    }

    private void styleTable(JTable table) {
        table.setRowHeight(table == basketTable ? 34 : 96);
        table.setFont(BODY);
        table.setForeground(INK);
        table.setBackground(WHITE);
        table.setGridColor(new Color(239, 231, 218));
        table.setSelectionBackground(new Color(248, 235, 211));
        table.setSelectionForeground(INK);
        table.setFillsViewportHeight(true);
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setFont(new Font("Tahoma", Font.BOLD, 10));
        table.getTableHeader().setForeground(DEEP_GOLD);
        table.getTableHeader().setBackground(new Color(250, 243, 230));
        table.getTableHeader().setPreferredSize(new Dimension(10, 36));
        table.setRowMargin(1);
    }

    private JLabel sectionTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("Tahoma", Font.BOLD, 12));
        label.setForeground(DEEP_GOLD);
        return label;
    }

    private JLabel formLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("Tahoma", Font.BOLD, 10));
        label.setForeground(MUTED);
        return label;
    }

    private static void styleInput(JTextField field) {
        field.setFont(BODY);
        field.setForeground(INK);
        field.setBackground(new Color(255, 254, 251));
        field.setCaretColor(TERRACOTTA);
        field.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(229, 216, 197), 1, true),
                new EmptyBorder(8, 10, 8, 10)));
        field.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) {
                field.setBorder(BorderFactory.createCompoundBorder(
                        new LineBorder(GOLD, 2, true), new EmptyBorder(7, 9, 7, 9)));
            }
            @Override public void focusLost(FocusEvent event) {
                field.setBorder(BorderFactory.createCompoundBorder(
                        new LineBorder(new Color(229, 216, 197), 1, true),
                        new EmptyBorder(8, 10, 8, 10)));
            }
        });
    }

    private void styleCombo(JComboBox<?> combo) {
        combo.setFont(BODY);
        combo.setBackground(WHITE);
        combo.setForeground(INK);
        combo.setBorder(new LineBorder(new Color(229, 216, 197), 1, true));
    }

    private static Image loadImage(String resource) {
        return loadBufferedResource(resource);
    }

    private static BufferedImage loadBufferedResource(String resource) {
        BufferedImage cached = SOURCE_IMAGE_CACHE.get(resource);
        if (cached != null) return cached;
        try (var input = BortehDesign.class.getResourceAsStream(resource)) {
            if (input == null) return null;
            BufferedImage image = ImageIO.read(input);
            if (image != null) {
                BufferedImage existing = SOURCE_IMAGE_CACHE.putIfAbsent(resource, image);
                return existing == null ? image : existing;
            }
        } catch (IOException ignored) { }
        return null;
    }

    private static ImageIcon iconFromResource(String resource, int width, int height) {
        BufferedImage image = loadBufferedResource(resource);
        if (image == null) return placeholderIcon(width, height);
        return createHiDpiIcon("fit:" + resource + ":" + width + "x" + height,
                image, width, height, false);
    }

    private static ImageIcon coverIconFromResource(String resource, int width, int height) {
        BufferedImage image = loadBufferedResource(resource);
        if (image == null) return placeholderIcon(width, height);
        return createHiDpiIcon("cover:" + resource + ":" + width + "x" + height,
                image, width, height, true);
    }

    private static ImageIcon imageIcon(byte[] data, int width, int height) {
        if (data == null || data.length == 0) return null;
        String key = "product:" + Integer.toHexString(Arrays.hashCode(data)) + ":" + data.length
                + ":" + width + "x" + height;
        synchronized (IMAGE_ICON_CACHE) {
            ImageIcon cached = IMAGE_ICON_CACHE.get(key);
            if (cached != null) return cached;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
            if (image == null) return null;
            return createHiDpiIcon(key, image, width, height, false);
        } catch (IOException ex) {
            return null;
        }
    }

    private static ImageIcon placeholderIcon(int width, int height) {
        return new ImageIcon(new BufferedImage(Math.max(1, width), Math.max(1, height),
                BufferedImage.TYPE_INT_ARGB));
    }

    // Build genuine 1x, 2x and 3x bitmap variants. Swing selects the suitable
    // variant under Windows display scaling instead of enlarging a low-res icon.
    private static ImageIcon createHiDpiIcon(String key, BufferedImage source,
                                              int width, int height, boolean cover) {
        synchronized (IMAGE_ICON_CACHE) {
            ImageIcon cached = IMAGE_ICON_CACHE.get(key);
            if (cached != null) return cached;
        }
        BufferedImage oneX = renderImage(source, width, height, cover);
        BufferedImage twoX = renderImage(source, width * 2, height * 2, cover);
        BufferedImage threeX = renderImage(source, width * 3, height * 3, cover);
        Image variants = new BaseMultiResolutionImage(oneX, twoX, threeX);
        ImageIcon icon = new ImageIcon(variants);
        synchronized (IMAGE_ICON_CACHE) {
            IMAGE_ICON_CACHE.put(key, icon);
        }
        return icon;
    }

    // For cover images, crop once to the requested aspect ratio before resizing.
    // For product photos, preserve the complete image and letterbox transparently.
    private static BufferedImage renderImage(BufferedImage source, int targetWidth,
                                              int targetHeight, boolean cover) {
        BufferedImage prepared = source;
        double targetAspect = (double) targetWidth / targetHeight;
        double sourceAspect = (double) source.getWidth() / source.getHeight();
        if (cover) {
            if (sourceAspect > targetAspect) {
                int cropWidth = Math.max(1, (int) Math.round(source.getHeight() * targetAspect));
                int x = (source.getWidth() - cropWidth) / 2;
                prepared = source.getSubimage(x, 0, cropWidth, source.getHeight());
            } else if (sourceAspect < targetAspect) {
                int cropHeight = Math.max(1, (int) Math.round(source.getWidth() / targetAspect));
                int y = (source.getHeight() - cropHeight) / 2;
                prepared = source.getSubimage(0, y, source.getWidth(), cropHeight);
            }
        }
        double scale = cover
                ? Math.max((double) targetWidth / prepared.getWidth(), (double) targetHeight / prepared.getHeight())
                : Math.min((double) targetWidth / prepared.getWidth(), (double) targetHeight / prepared.getHeight());
        int drawWidth = Math.max(1, (int) Math.round(prepared.getWidth() * scale));
        int drawHeight = Math.max(1, (int) Math.round(prepared.getHeight() * scale));
        BufferedImage scaled = resizeHighQuality(prepared, drawWidth, drawHeight);
        BufferedImage canvas = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(scaled, (targetWidth - drawWidth) / 2, (targetHeight - drawHeight) / 2, null);
        g.dispose();
        return canvas;
    }

    // Multi-step downsampling prevents the softness caused by a single 2048px-to-icon resize.
    private static BufferedImage resizeHighQuality(BufferedImage source, int targetWidth, int targetHeight) {
        BufferedImage current = source;
        while (current.getWidth() / 2 >= targetWidth && current.getHeight() / 2 >= targetHeight) {
            int nextWidth = Math.max(targetWidth, current.getWidth() / 2);
            int nextHeight = Math.max(targetHeight, current.getHeight() / 2);
            BufferedImage next = new BufferedImage(nextWidth, nextHeight, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = next.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
            g.drawImage(current, 0, 0, nextWidth, nextHeight, null);
            g.dispose();
            current = next;
        }
        if (current.getWidth() != targetWidth || current.getHeight() != targetHeight) {
            BufferedImage next = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = next.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
            g.drawImage(current, 0, 0, targetWidth, targetHeight, null);
            g.dispose();
            current = next;
        }
        return current;
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static final class ProductTableModel extends AbstractTableModel {
        private final String[] columns = {"Photo", "SKU", "Product name", "Category", "Price (Le)", "Stock"};
        private List<RetailPOS.Product> rows = new ArrayList<>();

        void setProducts(List<RetailPOS.Product> products) {
            rows = new ArrayList<>(products);
            fireTableDataChanged();
        }
        RetailPOS.Product getProductAt(int row) { return rows.get(row); }
        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return columns.length; }
        @Override public String getColumnName(int column) { return columns[column]; }
        @Override public Class<?> getColumnClass(int column) { return column == 0 ? byte[].class : Object.class; }
        @Override public Object getValueAt(int row, int column) {
            RetailPOS.Product product = rows.get(row);
            return switch (column) {
                case 0 -> product.imageData;
                case 1 -> product.sku;
                case 2 -> product.name;
                case 3 -> product.category;
                case 4 -> "Le " + product.price.toPlainString();
                default -> product.stock;
            };
        }
    }

    private final class LowStockRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable table, Object value,
                boolean selected, boolean focused, int row, int column) {
            Component component = super.getTableCellRendererComponent(
                    table, value, selected, focused, row, column);
            component.setFont(BODY);
            if (!selected) {
                try {
                    int modelRow = table.convertRowIndexToModel(row);
                    ProductTableModel model = (ProductTableModel) table.getModel();
                    RetailPOS.Product product = model.getProductAt(modelRow);
                    if (product.stock <= product.reorderLevel) {
                        component.setBackground(new Color(255, 239, 231));
                        component.setForeground(new Color(157, 71, 48));
                        component.setFont(BOLD);
                    } else {
                        component.setBackground(table.getBackground());
                        component.setForeground(INK);
                    }
                } catch (RuntimeException ignored) {
                    component.setBackground(table.getBackground());
                    component.setForeground(INK);
                }
            }
            return component;
        }
    }

    private final class ProductImageRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            JLabel label = new JLabel();
            label.setHorizontalAlignment(SwingConstants.CENTER);
            label.setOpaque(true);
            label.setBackground(selected ? table.getSelectionBackground() : table.getBackground());
            label.setBorder(new EmptyBorder(3, 3, 3, 3));
            byte[] data = value instanceof byte[] ? (byte[]) value : null;
            int imageSize = Math.min(88, Math.max(64, table.getRowHeight() - 10));
            ImageIcon icon = imageIcon(data, imageSize, imageSize);
            if (icon != null) label.setIcon(icon);
            else {
                label.setText("✦");
                label.setFont(new Font("Georgia", Font.BOLD, 19));
                label.setForeground(GOLD);
            }
            return label;
        }
    }

    private final class BasketTableModel extends AbstractTableModel {
        private final String[] columns = {"Product", "Qty", "Unit (Le)", "Total (Le)"};
        @Override public int getRowCount() { return basket.size(); }
        @Override public int getColumnCount() { return columns.length; }
        @Override public String getColumnName(int column) { return columns[column]; }
        @Override public Object getValueAt(int row, int column) {
            RetailPOS.CartItem item = basket.get(row);
            return switch (column) {
                case 0 -> item.product.name;
                case 1 -> item.quantity;
                case 2 -> item.product.price.toPlainString();
                default -> item.lineTotal().toPlainString();
            };
        }
        void refresh() { fireTableDataChanged(); }
    }

    private static final class CategoryTileButton extends JButton {
        private boolean hovering;
        private boolean selectedCategory;

        void setHovering(boolean value) {
            hovering = value;
            repaint();
        }

        void setSelectedCategory(boolean selected) {
            selectedCategory = selected;
            repaint();
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int shadowAlpha = hovering ? 22 : 12;
            g.setColor(new Color(98, 71, 42, shadowAlpha));
            g.fillRoundRect(2, 5, getWidth() - 4, getHeight() - 8, 18, 18);
            Color base = selectedCategory ? new Color(255, 247, 229)
                    : hovering ? new Color(252, 249, 243) : new Color(255, 255, 255, 246);
            g.setColor(base);
            g.fillRoundRect(1, 1, getWidth() - 3, getHeight() - 8, 17, 17);
            g.setColor(new Color(GOLD.getRed(), GOLD.getGreen(), GOLD.getBlue(),
                    selectedCategory ? 210 : hovering ? 150 : 85));
            g.setStroke(new BasicStroke(selectedCategory ? 1.7f : 1f));
            g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 8, 17, 17);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    // Calm, rounded glass surfaces inspired by modern desktop settings panels.
    private static class GlassPanel extends JPanel {
        GlassPanel(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth() - 10;
            int h = getHeight() - 10;
            if (w > 0 && h > 0) {
                g.setColor(new Color(71, 54, 35, 15));
                g.fillRoundRect(5, 7, w, h, 24, 24);
                g.setPaint(new GradientPaint(0, 2, new Color(255, 255, 255, 249),
                        0, Math.max(3, h), new Color(255, 252, 247, 238)));
                g.fillRoundRect(2, 2, w, h, 22, 22);
                g.setColor(new Color(255, 255, 255, 210));
                g.drawRoundRect(2, 2, w - 1, h - 1, 22, 22);
                g.setColor(new Color(224, 207, 180, 145));
                g.drawRoundRect(3, 3, w - 3, h - 3, 21, 21);
            }
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    // Static ivory/champagne canvas. Navigation changes are immediate, not animated.
    private final class LuxuryBackground extends JPanel {
        LuxuryBackground(LayoutManager layout) {
            super(layout);
            setOpaque(true);
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new GradientPaint(0, 0, new Color(255, 253, 249),
                    getWidth(), getHeight(), new Color(242, 235, 224)));
            g.fillRect(0, 0, getWidth(), getHeight());
            g.dispose();
        }
    }

    private static class GoldButton extends JButton {
        private Color fill = new Color(247, 235, 213);
        private javax.swing.Timer animation;
        GoldButton(String text) {
            super(text);
            setFont(new Font("Tahoma", Font.BOLD, 11));
            setForeground(DEEP_GOLD);
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setBorder(new EmptyBorder(11, 17, 11, 17));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(text);
            getAccessibleContext().setAccessibleDescription("Borteh's Luxury action: " + text);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { animate(new Color(235, 213, 176)); }
                @Override public void mouseExited(MouseEvent e) { animate(new Color(247, 235, 213)); }
            });
        }
        private void animate(Color target) {
            if (animation != null) animation.stop();
            animation = new Timer(16, null);
            animation.addActionListener(event -> {
                fill = blend(fill, target, 0.22f);
                repaint();
                if (Math.abs(fill.getRed() - target.getRed()) < 2
                        && Math.abs(fill.getGreen() - target.getGreen()) < 2
                        && Math.abs(fill.getBlue() - target.getBlue()) < 2) {
                    fill = target;
                    repaint();
                    animation.stop();
                }
            });
            animation.start();
        }
        private Color blend(Color from, Color to, float amount) {
            int red = Math.round(from.getRed() + (to.getRed() - from.getRed()) * amount);
            int green = Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * amount);
            int blue = Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * amount);
            return new Color(red, green, blue);
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(121, 88, 46, 24));
            g.fillRoundRect(1, 4, getWidth() - 2, getHeight() - 3, 18, 18);
            g.setPaint(new GradientPaint(0, 0, blend(fill, WHITE, 0.30f),
                    0, getHeight(), fill));
            g.fillRoundRect(0, 0, getWidth(), getHeight() - 3, 17, 17);
            g.setColor(new Color(255, 255, 255, 120));
            g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 5, 16, 16);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private static final class SoftButton extends JButton {
        private float hover = 0f;
        private javax.swing.Timer animation;
        SoftButton(String text) {
            super(text);
            setFont(new Font("Tahoma", Font.BOLD, 10));
            setForeground(MUTED);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setBorder(new EmptyBorder(9, 14, 9, 14));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent event) { animateTo(1f); }
                @Override public void mouseExited(MouseEvent event) { animateTo(0f); }
            });
        }
        private void animateTo(float target) {
            if (animation != null) animation.stop();
            animation = new javax.swing.Timer(16, event -> {
                hover += (target - hover) * 0.28f;
                if (Math.abs(target - hover) < 0.025f) {
                    hover = target;
                    animation.stop();
                }
                repaint();
            });
            animation.start();
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int lift = Math.round(2 * hover);
            g.setColor(new Color(120, 88, 49, 15 + Math.round(18 * hover)));
            g.fillRoundRect(1, 4 - lift, getWidth() - 3, getHeight() - 5 + lift, 15, 15);
            g.setColor(new Color(255, 255, 255, 210));
            g.fillRoundRect(1, 1 - lift, getWidth() - 3, getHeight() - 6 + lift, 14, 14);
            g.setColor(new Color(GOLD.getRed(), GOLD.getGreen(), GOLD.getBlue(), 75 + Math.round(75 * hover)));
            g.drawRoundRect(1, 1 - lift, getWidth() - 3, getHeight() - 6 + lift, 14, 14);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    // =====================================================================
    // SET 6 - FOUR-SECOND BRAND INTRODUCTION
    // =====================================================================
    private static final class BrandSplash {
        private final JWindow window = new JWindow();
        private final JProgressBar progress = new JProgressBar(0, 100);
        private final JLabel shimmer = new JLabel("✦");

        void show() {
            JPanel backdrop = new JPanel(new GridBagLayout()) {
                @Override protected void paintComponent(Graphics graphics) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setPaint(new GradientPaint(0, 0, new Color(255, 253, 248),
                            getWidth(), getHeight(), new Color(235, 220, 195)));
                    g.fillRect(0, 0, getWidth(), getHeight());
                    g.dispose();
                    super.paintComponent(graphics);
                }
            };
            backdrop.setOpaque(false);
            GlassPanel card = new GlassPanel(new BorderLayout(10, 14));
            card.setBorder(new EmptyBorder(27, 42, 28, 42));
            card.setPreferredSize(new Dimension(540, 410));

            JLabel logo = new JLabel(iconFromResource("/assets/borteh-logo.png", 154, 154), SwingConstants.CENTER);
            card.add(logo, BorderLayout.NORTH);
            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            JLabel brand = new JLabel("BORTEH'S LUXURY", SwingConstants.CENTER);
            brand.setFont(new Font("Georgia", Font.BOLD, 29));
            brand.setForeground(DEEP_GOLD);
            brand.setAlignmentX(Component.CENTER_ALIGNMENT);
            JLabel code = new JLabel("Borteh_OO1  ·  Since 2021");
            code.setFont(new Font("Tahoma", Font.BOLD, 11));
            code.setForeground(MUTED);
            code.setAlignmentX(Component.CENTER_ALIGNMENT);
            JLabel line = new JLabel("Beauty  ·  Style  ·  Elegance");
            line.setFont(new Font("Georgia", Font.ITALIC, 14));
            line.setForeground(TERRACOTTA);
            line.setAlignmentX(Component.CENTER_ALIGNMENT);
            shimmer.setFont(new Font("Georgia", Font.PLAIN, 25));
            shimmer.setForeground(GOLD);
            shimmer.setAlignmentX(Component.CENTER_ALIGNMENT);
            text.add(brand);
            text.add(Box.createVerticalStrut(9));
            text.add(code);
            text.add(Box.createVerticalStrut(7));
            text.add(line);
            text.add(Box.createVerticalStrut(12));
            text.add(shimmer);
            card.add(text, BorderLayout.CENTER);

            progress.setBorderPainted(false);
            progress.setBackground(new Color(239, 228, 210));
            progress.setForeground(GOLD);
            progress.setPreferredSize(new Dimension(420, 8));
            card.add(progress, BorderLayout.SOUTH);
            backdrop.add(card);
            window.setContentPane(backdrop);
            Image icon = loadImage("/assets/borteh-logo.png");
            if (icon != null) window.setIconImage(icon);
            window.pack();
            window.setLocationRelativeTo(null);
            window.setVisible(true);

            final long started = System.nanoTime();
            javax.swing.Timer timer = new javax.swing.Timer(16, event -> {
                double elapsedMs = (System.nanoTime() - started) / 1_000_000.0;
                double progressValue = Math.min(1.0, elapsedMs / 4000.0);
                // Ease-out progress feels smoother than a stepped counter.
                double eased = 1.0 - Math.pow(1.0 - progressValue, 2.4);
                progress.setValue((int) Math.round(eased * 100));
                shimmer.setForeground(new Color(160 + (int)(35 * Math.sin(elapsedMs / 260.0)), 112, 52));
                if (progressValue >= 1.0) {
                    ((javax.swing.Timer) event.getSource()).stop();
                    window.dispose();
                    SwingUtilities.invokeLater(BortehDesign::showCashierLoginAndLaunch);
                }
            });
            timer.start();
        }
    }

    // =====================================================================
    // SET 7 - CASHIER SIGN-IN AND FIRST-RUN ACCOUNT SETUP
    // =====================================================================
    private static final class CashierLoginDialog extends JDialog {
        private final RetailPOS.PosService service = new RetailPOS.PosService();
        private final JTextField displayNameField = new JTextField();
        private final JTextField usernameField = new JTextField();
        private final JPasswordField pinField = new JPasswordField();
        private final JPasswordField confirmPinField = new JPasswordField();
        private final JPanel displayNameRow;
        private final JPanel confirmPinRow;
        private final JLabel heading = new JLabel("Welcome back", SwingConstants.CENTER);
        private final JLabel modeText = new JLabel("Sign in to open the sales desk", SwingConstants.CENTER);
        private final JLabel statusText = new JLabel("Checking secure cashier access...", SwingConstants.CENTER);
        private final JButton actionButton = new GoldButton("Sign in and start shift");
        private boolean firstSetup;
        private boolean databaseReady;
        private RetailPOS.Cashier authenticatedCashier;

        CashierLoginDialog() {
            super((Frame) null, "Borteh's Luxury — Cashier Access", Dialog.ModalityType.APPLICATION_MODAL);
            setUndecorated(true);
            setDefaultCloseOperation(DISPOSE_ON_CLOSE);
            Dimension screenSize = Toolkit.getDefaultToolkit().getScreenSize();
            int dialogWidth = Math.min(540, Math.max(460, screenSize.width - 80));
            int dialogHeight = Math.min(760, Math.max(600, screenSize.height - 40));
            setSize(dialogWidth, dialogHeight);

            JPanel backdrop = new JPanel(new GridBagLayout()) {
                @Override protected void paintComponent(Graphics graphics) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setPaint(new GradientPaint(0, 0, new Color(255, 254, 250),
                            getWidth(), getHeight(), new Color(229, 211, 181)));
                    g.fillRect(0, 0, getWidth(), getHeight());
                    radialGlow(g, getWidth() - 35, 75, 240, new Color(204, 157, 92, 45));
                    radialGlow(g, 40, getHeight() - 20, 210, new Color(187, 111, 76, 28));
                    g.dispose();
                    super.paintComponent(graphics);
                }
                private void radialGlow(Graphics2D g, int cx, int cy, int radius, Color colour) {
                    g.setPaint(new RadialGradientPaint(new Point(cx, cy), radius,
                            new float[]{0f, 1f}, new Color[]{colour,
                            new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), 0)}));
                    g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
                }
            };
            backdrop.setOpaque(false);

            GlassPanel card = new GlassPanel(new BorderLayout());
            card.setBorder(new EmptyBorder(22, 26, 20, 26));
            card.setPreferredSize(new Dimension(Math.min(458, dialogWidth - 58), dialogHeight - 34));

            // GridBagLayout centres one fixed-width form column, avoiding BoxLayout drift.
            JPanel content = new JPanel();
            content.setOpaque(false);
            content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
            content.setBorder(new EmptyBorder(2, 0, 8, 0));
            // Let the form size itself from visible fields: compact for sign-in,
            // naturally taller only during first-cashier setup.
            content.setMinimumSize(new Dimension(356, 0));
            content.setMaximumSize(new Dimension(356, 600));

            JLabel logo = new JLabel(iconFromResource("/assets/borteh-logo.png", 82, 82));
            logo.setAlignmentX(Component.CENTER_ALIGNMENT);
            content.add(logo);
            content.add(Box.createVerticalStrut(4));
            JLabel brand = new JLabel("BORTEH'S LUXURY");
            brand.setFont(new Font("Georgia", Font.BOLD, 24));
            brand.setForeground(DEEP_GOLD);
            brand.setAlignmentX(Component.CENTER_ALIGNMENT);
            content.add(brand);
            content.add(Box.createVerticalStrut(3));
            JLabel code = new JLabel("Borteh_OO1  ·  RETAIL MANAGEMENT");
            code.setFont(new Font("Tahoma", Font.BOLD, 9));
            code.setForeground(GOLD);
            code.setAlignmentX(Component.CENTER_ALIGNMENT);
            content.add(code);
            content.add(Box.createVerticalStrut(10));

            heading.setFont(new Font("Georgia", Font.BOLD, 20));
            heading.setForeground(INK);
            heading.setAlignmentX(Component.CENTER_ALIGNMENT);
            modeText.setFont(new Font("Tahoma", Font.PLAIN, 11));
            modeText.setForeground(MUTED);
            modeText.setAlignmentX(Component.CENTER_ALIGNMENT);
            content.add(heading);
            content.add(Box.createVerticalStrut(3));
            content.add(modeText);
            content.add(Box.createVerticalStrut(11));

            displayNameRow = loginFieldRow("Cashier's full name", displayNameField);
            displayNameRow.setVisible(false);
            confirmPinRow = loginFieldRow("Confirm PIN", confirmPinField);
            confirmPinRow.setVisible(false);
            content.add(loginFieldRow("Username", usernameField));
            content.add(Box.createVerticalStrut(6));
            content.add(displayNameRow);
            content.add(Box.createVerticalStrut(6));
            content.add(loginFieldRow("4–8 digit PIN", pinField));
            content.add(Box.createVerticalStrut(6));
            content.add(confirmPinRow);
            content.add(Box.createVerticalStrut(8));

            statusText.setFont(new Font("Tahoma", Font.PLAIN, 10));
            statusText.setForeground(MUTED);
            statusText.setAlignmentX(Component.CENTER_ALIGNMENT);
            content.add(statusText);
            content.add(Box.createVerticalStrut(7));

            actionButton.setAlignmentX(Component.CENTER_ALIGNMENT);
            actionButton.setPreferredSize(new Dimension(356, 40));
            actionButton.setMaximumSize(new Dimension(356, 40));
            content.add(actionButton);
            content.add(Box.createVerticalStrut(8));
            JButton exitButton = new SoftButton("Exit application");
            exitButton.setAlignmentX(Component.CENTER_ALIGNMENT);
            content.add(exitButton);
            JLabel privacy = new JLabel("Your PIN is protected using salted password hashing.");
            privacy.setFont(new Font("Tahoma", Font.ITALIC, 9));
            privacy.setForeground(MUTED);
            privacy.setAlignmentX(Component.CENTER_ALIGNMENT);
            content.add(Box.createVerticalStrut(8));
            content.add(privacy);

            JPanel centred = new JPanel(new GridBagLayout());
            centred.setOpaque(false);
            GridBagConstraints formConstraints = new GridBagConstraints();
            formConstraints.gridx = 0;
            formConstraints.gridy = 0;
            formConstraints.anchor = GridBagConstraints.CENTER;
            formConstraints.fill = GridBagConstraints.NONE;
            centred.add(content, formConstraints);
            card.add(centred, BorderLayout.CENTER);

            GridBagConstraints cardConstraints = new GridBagConstraints();
            cardConstraints.gridx = 0;
            cardConstraints.gridy = 0;
            cardConstraints.anchor = GridBagConstraints.CENTER;
            cardConstraints.insets = new Insets(10, 10, 10, 10);
            backdrop.add(card, cardConstraints);
            setContentPane(backdrop);
            setLocationRelativeTo(null);

            actionButton.addActionListener(event -> authenticateOrCreate());
            pinField.addActionListener(event -> authenticateOrCreate());
            confirmPinField.addActionListener(event -> authenticateOrCreate());
            exitButton.addActionListener(event -> dispose());
            checkDatabaseAndSetMode();
            SwingUtilities.invokeLater(() -> usernameField.requestFocusInWindow());
        }

        private JPanel loginFieldRow(String caption, JComponent field) {
            JPanel row = new JPanel(new BorderLayout(0, 5));
            row.setOpaque(false);
            JLabel label = new JLabel(caption.toUpperCase(Locale.ROOT));
            label.setFont(new Font("Tahoma", Font.BOLD, 9));
            label.setForeground(MUTED);
            if (field instanceof JPasswordField password) stylePassword(password);
            else if (field instanceof JTextField text) styleInput(text);
            field.setPreferredSize(new Dimension(100, 34));
            row.add(label, BorderLayout.NORTH);
            row.add(field, BorderLayout.CENTER);
            row.setAlignmentX(Component.CENTER_ALIGNMENT);
            row.setMaximumSize(new Dimension(356, 52));
            row.setMinimumSize(new Dimension(356, 52));
            row.setPreferredSize(new Dimension(356, 52));
            return row;
        }

        private void stylePassword(JPasswordField field) {
            field.setFont(BODY);
            field.setForeground(INK);
            field.setBackground(new Color(255, 254, 251));
            field.setCaretColor(TERRACOTTA);
            field.setBorder(BorderFactory.createCompoundBorder(
                    new LineBorder(new Color(229, 216, 197), 1, true),
                    new EmptyBorder(8, 10, 8, 10)));
            field.addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent event) {
                    field.setBorder(BorderFactory.createCompoundBorder(
                            new LineBorder(GOLD, 2, true), new EmptyBorder(7, 9, 7, 9)));
                }
                @Override public void focusLost(FocusEvent event) {
                    field.setBorder(BorderFactory.createCompoundBorder(
                            new LineBorder(new Color(229, 216, 197), 1, true),
                            new EmptyBorder(8, 10, 8, 10)));
                }
            });
        }

        private void checkDatabaseAndSetMode() {
            try {
                int accountCount = service.activeCashierCount();
                databaseReady = true;
                firstSetup = accountCount == 0;
                displayNameRow.setVisible(firstSetup);
                confirmPinRow.setVisible(firstSetup);
                heading.setText(firstSetup ? "Set up your first cashier" : "Welcome back");
                modeText.setText(firstSetup
                        ? "Create the store's first cashier account to begin."
                        : "Sign in securely to open the sales desk.");
                actionButton.setText(firstSetup ? "Create account and start shift" : "Sign in and start shift");
                statusText.setText(firstSetup
                        ? "FIRST-TIME SETUP  ·  Choose a username and 4–8 digit PIN."
                        : "SECURE ACCESS  ·  Enter your cashier username and PIN.");
                statusText.setForeground(new Color(76, 119, 83));
                actionButton.setEnabled(true);
            } catch (SQLException ex) {
                databaseReady = false;
                statusText.setText("Database unavailable. Run the updated schema.sql and retry.");
                statusText.setToolTipText(ex.getMessage());
                statusText.setForeground(new Color(166, 63, 48));
                actionButton.setText("Retry database connection");
                actionButton.setEnabled(true);
            }
        }

        private void authenticateOrCreate() {
            if (!databaseReady) {
                checkDatabaseAndSetMode();
                return;
            }
            char[] pin = pinField.getPassword();
            try {
                if (firstSetup) {
                    char[] confirmation = confirmPinField.getPassword();
                    if (!Arrays.equals(pin, confirmation)) {
                        statusText.setText("The PIN entries do not match.");
                        statusText.setForeground(new Color(166, 63, 48));
                        return;
                    }
                    authenticatedCashier = service.createFirstCashier(
                            usernameField.getText(), displayNameField.getText(), pin);
                } else {
                    if (usernameField.getText().isBlank() || pin.length == 0) {
                        statusText.setText("Enter your username and PIN.");
                        statusText.setForeground(new Color(166, 63, 48));
                        return;
                    }
                    authenticatedCashier = service.authenticateCashier(usernameField.getText(), pin);
                    if (authenticatedCashier == null) {
                        statusText.setText("Username or PIN is incorrect, or this account is inactive.");
                        statusText.setForeground(new Color(166, 63, 48));
                        pinField.setText("");
                        return;
                    }
                }
                dispose();
            } catch (Exception ex) {
                statusText.setText(ex.getMessage() == null ? "Sign-in failed. Please try again." : ex.getMessage());
                statusText.setForeground(new Color(166, 63, 48));
            } finally {
                Arrays.fill(pin, '\0');
                char[] confirmation = confirmPinField.getPassword();
                Arrays.fill(confirmation, '\0');
            }
        }
    }

}
