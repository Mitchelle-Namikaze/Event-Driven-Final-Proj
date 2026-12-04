import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * PROG209 - Borteh's Luxury Retail Point-of-Sale System
 *
 * SET 1 - STARTUP
 * SET 2 - DATA MODELS AND PAYMENT POLYMORPHISM
 * SET 3 - POSTGRESQL CONNECTION, CASHIER ACCESS AND INVENTORY OPERATIONS
 * SET 4 - SALES TRANSACTION, CUSTOMER/CASHIER RECORDS AND STOCK CONTROL
 *
 * The visual layout is kept in BortehDesign.java so this file stays focused
 * on the application workflow and is easier to explain during presentation.
 */
public class RetailPOS {

    // =====================================================================
    // SET 1 - APPLICATION STARTUP
    // =====================================================================
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Swing will use its default look and feel if Windows styling is unavailable.
        }

        SwingUtilities.invokeLater(BortehDesign::showSplashScreen);
    }

    // =====================================================================
    // SET 2 - DATA MODELS AND PAYMENT POLYMORPHISM
    // =====================================================================
    static final class Product {
        final int id;
        final String sku;
        final String name;
        final String category;
        final BigDecimal price;
        final int stock;
        final int reorderLevel;
        final boolean active;
        final byte[] imageData;

        Product(int id, String sku, String name, String category, BigDecimal price,
                int stock, int reorderLevel, boolean active, byte[] imageData) {
            this.id = id;
            this.sku = sku;
            this.name = name;
            this.category = category;
            this.price = money(price);
            this.stock = stock;
            this.reorderLevel = reorderLevel;
            this.active = active;
            this.imageData = imageData;
        }
    }

    static final class Cashier {
        final long id;
        final String username;
        final String displayName;

        Cashier(long id, String username, String displayName) {
            this.id = id;
            this.username = username;
            this.displayName = displayName;
        }
    }

    static final class CartItem {
        final Product product;
        int quantity = 1;

        CartItem(Product product) {
            this.product = product;
        }

        BigDecimal lineTotal() {
            return money(product.price.multiply(BigDecimal.valueOf(quantity)));
        }
    }

    // Both payment classes follow this contract; checkout does not need to
    // know the internal details of each payment type (polymorphism).
    interface PaymentMethod {
        String databaseCode();
        PaymentResult process(BigDecimal total, BigDecimal amountTendered);
        String displayName();
    }

    static final class CashPayment implements PaymentMethod {
        @Override public String databaseCode() { return "CASH"; }
        @Override public String displayName() { return "Cash"; }

        @Override
        public PaymentResult process(BigDecimal total, BigDecimal amountTendered) {
            BigDecimal received = money(amountTendered);
            if (received.compareTo(total) < 0) {
                throw new IllegalArgumentException("Cash received is less than the total due.");
            }
            return new PaymentResult(received, money(received.subtract(total)));
        }
    }

    // Demonstration only. This option does not process real bank-card payments.
    static final class CardDemoPayment implements PaymentMethod {
        @Override public String databaseCode() { return "CARD-DEMO"; }
        @Override public String displayName() { return "Card (Demo)"; }

        @Override
        public PaymentResult process(BigDecimal total, BigDecimal ignored) {
            return new PaymentResult(total, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }
    }

    static final class PaymentResult {
        final BigDecimal received;
        final BigDecimal change;

        PaymentResult(BigDecimal received, BigDecimal change) {
            this.received = money(received);
            this.change = money(change);
        }
    }

    static final class SaleReceipt {
        final long saleId;
        final String receiptNumber;
        final PaymentResult payment;
        final String cashierName;
        final String customerName;

        SaleReceipt(long saleId, String receiptNumber, PaymentResult payment,
                    String cashierName, String customerName) {
            this.saleId = saleId;
            this.receiptNumber = receiptNumber;
            this.payment = payment;
            this.cashierName = cashierName;
            this.customerName = customerName;
        }
    }

    // =====================================================================
    // SET 3 - POSTGRESQL CONNECTION AND INVENTORY OPERATIONS
    // =====================================================================
    static final class PosService {
        private final String databaseUrl = System.getenv().getOrDefault(
                "POS_DB_URL", "jdbc:postgresql://localhost:5432/retail_pos");
        private final String databaseUser = System.getenv().getOrDefault("POS_DB_USER", "postgres");
        private final String databasePassword = System.getenv().getOrDefault("POS_DB_PASSWORD", "");

        private Connection connect() throws SQLException {
            if (databasePassword.isBlank()) {
                throw new SQLException("POS_DB_PASSWORD is not set in this terminal.");
            }
            return DriverManager.getConnection(databaseUrl, databaseUser, databasePassword);
        }

        boolean testConnection() {
            try (Connection connection = connect(); Statement statement = connection.createStatement()) {
                statement.execute("SELECT 1");
                return true;
            } catch (SQLException ex) {
                System.err.println("PostgreSQL connection: " + ex.getMessage());
                return false;
            }
        }

        // =================================================================
        // SET 3A - CASHIER ACCOUNTS AND SECURE SIGN-IN
        // PINs are salted and hashed with PBKDF2; plain PINs are never stored.
        // =================================================================
        int activeCashierCount() throws SQLException {
            try (Connection connection = connect();
                 Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery(
                         "SELECT COUNT(*) FROM public.cashiers WHERE is_active=TRUE")) {
                result.next();
                return result.getInt(1);
            }
        }

        Cashier authenticateCashier(String username, char[] pin) throws SQLException {
            String sql = "SELECT id, username, display_name, pin_salt, pin_hash, pin_iterations " +
                    "FROM public.cashiers WHERE LOWER(username)=LOWER(?) AND is_active=TRUE";
            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, username.trim());
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) return null;
                    byte[] salt = result.getBytes("pin_salt");
                    byte[] savedHash = result.getBytes("pin_hash");
                    int iterations = result.getInt("pin_iterations");
                    byte[] enteredHash = hashPin(pin, salt, iterations);
                    if (!MessageDigest.isEqual(savedHash, enteredHash)) return null;
                    return new Cashier(result.getLong("id"), result.getString("username"),
                            result.getString("display_name"));
                }
            }
        }

        Cashier createFirstCashier(String username, String displayName, char[] pin) throws SQLException {
            return createCashierAccount(username, displayName, pin, true);
        }

        Cashier createCashierAccount(String username, String displayName, char[] pin) throws SQLException {
            return createCashierAccount(username, displayName, pin, false);
        }

        private Cashier createCashierAccount(String username, String displayName,
                                               char[] pin, boolean firstAccountOnly) throws SQLException {
            String cleanUsername = username.trim().toLowerCase();
            String cleanName = displayName.trim();
            if (!cleanUsername.matches("[a-z0-9._-]{3,30}")) {
                throw new IllegalArgumentException("Username must be 3–30 characters and use letters, numbers, dots, dashes or underscores.");
            }
            if (cleanName.length() < 2 || cleanName.length() > 100) {
                throw new IllegalArgumentException("Enter a cashier name between 2 and 100 characters.");
            }
            validatePin(pin);

            final int iterations = 160_000;
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            byte[] hash = hashPin(pin, salt, iterations);

            try (Connection connection = connect()) {
                connection.setAutoCommit(false);
                try {
                    if (firstAccountOnly) {
                        // Prevent two first-run setup windows from creating two initial accounts.
                        try (Statement lock = connection.createStatement()) {
                            lock.execute("SELECT pg_advisory_xact_lock(2092026, 1)");
                        }
                        try (Statement count = connection.createStatement();
                             ResultSet result = count.executeQuery(
                                     "SELECT COUNT(*) FROM public.cashiers WHERE is_active=TRUE")) {
                            result.next();
                            if (result.getInt(1) > 0) {
                                throw new SQLException("A cashier account already exists. Please sign in instead.");
                            }
                        }
                    }
                    String sql = "INSERT INTO public.cashiers " +
                            "(username, display_name, pin_salt, pin_hash, pin_iterations) " +
                            "VALUES (?, ?, ?, ?, ?) RETURNING id";
                    long id;
                    try (PreparedStatement statement = connection.prepareStatement(sql)) {
                        statement.setString(1, cleanUsername);
                        statement.setString(2, cleanName);
                        statement.setBytes(3, salt);
                        statement.setBytes(4, hash);
                        statement.setInt(5, iterations);
                        try (ResultSet result = statement.executeQuery()) {
                            result.next();
                            id = result.getLong(1);
                        }
                    }
                    connection.commit();
                    return new Cashier(id, cleanUsername, cleanName);
                } catch (Exception ex) {
                    connection.rollback();
                    if (ex instanceof SQLException sqlException) throw sqlException;
                    throw new SQLException("Could not create cashier account.", ex);
                } finally {
                    connection.setAutoCommit(true);
                    Arrays.fill(hash, (byte) 0);
                }
            }
        }

        private static void validatePin(char[] pin) {
            if (pin == null || pin.length < 4 || pin.length > 8) {
                throw new IllegalArgumentException("PIN must contain 4 to 8 digits.");
            }
            for (char digit : pin) {
                if (!Character.isDigit(digit)) {
                    throw new IllegalArgumentException("PIN must contain digits only.");
                }
            }
        }

        private static byte[] hashPin(char[] pin, byte[] salt, int iterations) throws SQLException {
            PBEKeySpec spec = new PBEKeySpec(pin, salt, iterations, 256);
            try {
                return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                        .generateSecret(spec).getEncoded();
            } catch (Exception ex) {
                throw new SQLException("Secure PIN hashing is unavailable.", ex);
            } finally {
                spec.clearPassword();
            }
        }

        List<Product> loadProducts(boolean includeInactive) throws SQLException {
            String sql = "SELECT id, sku, name, category, unit_price, stock_quantity, " +
                    "reorder_level, is_active, image_data FROM public.products " +
                    (includeInactive ? "" : "WHERE is_active = TRUE ") + "ORDER BY name";
            List<Product> products = new ArrayList<>();

            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    products.add(new Product(
                            result.getInt("id"), result.getString("sku"), result.getString("name"),
                            result.getString("category"), result.getBigDecimal("unit_price"),
                            result.getInt("stock_quantity"), result.getInt("reorder_level"),
                            result.getBoolean("is_active"), result.getBytes("image_data")));
                }
            }
            return products;
        }

        void saveProduct(Product product) throws SQLException {
            String insertSql = "INSERT INTO public.products " +
                    "(sku, name, category, unit_price, stock_quantity, reorder_level, image_data) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)";
            String updateSql = "UPDATE public.products SET sku=?, name=?, category=?, unit_price=?, " +
                    "stock_quantity=?, reorder_level=?, image_data=?, updated_at=CURRENT_TIMESTAMP WHERE id=?";

            try (Connection connection = connect();
                 PreparedStatement statement = connection.prepareStatement(
                         product.id <= 0 ? insertSql : updateSql)) {
                statement.setString(1, product.sku);
                statement.setString(2, product.name);
                statement.setString(3, product.category);
                statement.setBigDecimal(4, product.price);
                statement.setInt(5, product.stock);
                statement.setInt(6, product.reorderLevel);
                if (product.imageData == null) statement.setNull(7, java.sql.Types.BINARY);
                else statement.setBytes(7, product.imageData);
                if (product.id > 0) statement.setInt(8, product.id);
                statement.executeUpdate();
            }
        }

        void deactivateProduct(int productId) throws SQLException {
            String sql = "UPDATE public.products SET is_active=FALSE, updated_at=CURRENT_TIMESTAMP WHERE id=?";
            try (Connection connection = connect(); PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, productId);
                statement.executeUpdate();
            }
        }

        // =================================================================
        // SET 4 - COMPLETE SALE, SAVE RECEIPT AND UPDATE STOCK
        // =================================================================
        SaleReceipt completeSale(List<CartItem> basket, Cashier cashier,
                                 String customerName, PaymentMethod method,
                                 PaymentResult payment) throws SQLException {
            BigDecimal total = basket.stream()
                    .map(CartItem::lineTotal)
                    .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);

            String receiptNumber = "BOR-" + LocalDateTime.now()
                    .format(DateTimeFormatter.ofPattern("yyMMdd-HHmmss")) +
                    "-" + (100 + new Random().nextInt(900));

            try (Connection connection = connect()) {
                connection.setAutoCommit(false);
                try {
                    // Lock stock rows before saving a sale so stock cannot go negative.
                    for (CartItem item : basket) {
                        String lockSql = "SELECT stock_quantity, unit_price, is_active " +
                                "FROM public.products WHERE id=? FOR UPDATE";
                        try (PreparedStatement lock = connection.prepareStatement(lockSql)) {
                            lock.setInt(1, item.product.id);
                            try (ResultSet result = lock.executeQuery()) {
                                if (!result.next() || !result.getBoolean("is_active")) {
                                    throw new SQLException(item.product.name + " is no longer available.");
                                }
                                if (result.getInt("stock_quantity") < item.quantity) {
                                    throw new SQLException("Insufficient stock for " + item.product.name + ".");
                                }
                                if (result.getBigDecimal("unit_price").compareTo(item.product.price) != 0) {
                                    throw new SQLException("The price of " + item.product.name +
                                            " has changed. Refresh the product list.");
                                }
                            }
                        }
                    }

                    long saleId;
                    String saleSql = "INSERT INTO public.sales " +
                            "(receipt_number, cashier_id, cashier_name, customer_name, subtotal, total_amount, " +
                            "payment_method, amount_received, change_due) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id";
                    try (PreparedStatement statement = connection.prepareStatement(saleSql)) {
                        statement.setString(1, receiptNumber);
                        statement.setLong(2, cashier.id);
                        statement.setString(3, cashier.displayName);
                        statement.setString(4, customerName);
                        statement.setBigDecimal(5, total);
                        statement.setBigDecimal(6, total);
                        statement.setString(7, method.databaseCode());
                        statement.setBigDecimal(8, payment.received);
                        statement.setBigDecimal(9, payment.change);
                        try (ResultSet result = statement.executeQuery()) {
                            result.next();
                            saleId = result.getLong(1);
                        }
                    }

                    for (CartItem item : basket) {
                        String itemSql = "INSERT INTO public.sale_items " +
                                "(sale_id, product_id, product_name_snapshot, unit_price, quantity, line_total) " +
                                "VALUES (?, ?, ?, ?, ?, ?)";
                        try (PreparedStatement statement = connection.prepareStatement(itemSql)) {
                            statement.setLong(1, saleId);
                            statement.setInt(2, item.product.id);
                            statement.setString(3, item.product.name);
                            statement.setBigDecimal(4, item.product.price);
                            statement.setInt(5, item.quantity);
                            statement.setBigDecimal(6, item.lineTotal());
                            statement.executeUpdate();
                        }

                        try (PreparedStatement statement = connection.prepareStatement(
                                "UPDATE public.products SET stock_quantity=stock_quantity-?, " +
                                        "updated_at=CURRENT_TIMESTAMP WHERE id=?")) {
                            statement.setInt(1, item.quantity);
                            statement.setInt(2, item.product.id);
                            statement.executeUpdate();
                        }
                    }

                    connection.commit();
                    return new SaleReceipt(saleId, receiptNumber, payment,
                            cashier.displayName, customerName);
                } catch (Exception ex) {
                    connection.rollback();
                    if (ex instanceof SQLException sqlException) throw sqlException;
                    throw new SQLException("Sale failed. All database changes were rolled back.", ex);
                } finally {
                    connection.setAutoCommit(true);
                }
            }
        }
    }

    static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
