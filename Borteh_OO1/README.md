# Borteh's Luxury — Borteh_OO1


Borteh_OO1 is a retail point-of-sale application for Borteh's Luxury. This refined release separates the workflow into three focused screens: Sales Desk, Checkout and Product Inventory. Checkout has its own full-height basket and payment panel; duplicate product selections are merged into one line. The application logic and interface remain separated into two Java files so the group can present the workflow and visual design independently.

## Project structure

```text
BORTEH_OO1/
├── RetailPOS.java          # Startup, models, cashier security, payments and PostgreSQL operations
├── BortehDesign.java       # Four-second splash, cashier sign-in, glass UI and event handling
├── schema.sql              # PostgreSQL setup and upgrade script
├── pom.xml                 # Maven build and PostgreSQL JDBC driver
├── README.md               # This guide
├── start.txt               # PowerShell startup and connection commands
└── assets/                 # Brand logo and five supplied category photographs
    ├── borteh-logo.png
    ├── category-makeup.jpg
    ├── category-perfume.jpg
    ├── category-purse.jpg
    ├── category-hair.jpg
    └── category-jewellery.jpg
```

The Java source and configuration files stay at the root. `start.txt` contains the repeatable PowerShell startup sequence. The `assets` folder contains only the six visual resources. Product photographs selected in Inventory are stored as PostgreSQL `BYTEA` data; no separate product-photo folder is generated.

## Requirements

- JDK 17 or newer (JDK 21 is recommended)
- Apache Maven 3.8 or newer
- PostgreSQL Server (local PostgreSQL 17 is supported)
- pgAdmin 4 for database setup and verification

## 1. Update the existing PostgreSQL database

The program uses the existing local database:

- Database: `retail_pos`
- Host: `localhost`
- Port: `5432`
- User: `postgres` (or your configured database user)

The UI refinement in this release does not change the database schema. If you have already applied the previous Borteh_OO1 schema and your cashier login/products work, you do not need to rerun `schema.sql`. For a fresh database or an installation that has not yet received the earlier Borteh_OO1 schema, run it once; it safely adds:

- `products.image_data` for product images;
- `sales.customer_name` for customer names on saved transactions;
- `sales.cashier_id` for the cashier who processed a sale;
- a `cashiers` table for individual cashier accounts.

It does not delete existing product or sales history. It retires the five old grocery demonstration SKUs from the active catalogue and inserts fictional Borteh's Luxury sample products where their SKU does not already exist.

Steps:

1. Open pgAdmin and select the existing `retail_pos` database.
2. Open Query Tool.
3. Open `schema.sql`, paste its full contents into Query Tool and press F5.
4. Check the verification results at the bottom of the script.

The sample product names, prices and quantities are fictional test data. Replace them with verified business information before using the system operationally.

## 2. Configure the Java database connection

Open the Borteh_OO1 folder in VS Code. Create a new PowerShell terminal and run the following commands (adjust the installed JDK/Maven path if yours differs):

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
$env:Path = "$env:JAVA_HOME\bin;C:\Tools\apache-maven-3.10.1\bin;$env:Path"
$env:POS_DB_URL = "jdbc:postgresql://localhost:5432/retail_pos"
$env:POS_DB_USER = "postgres"
$secure = Read-Host "PostgreSQL password" -AsSecureString
$env:POS_DB_PASSWORD = (New-Object System.Net.NetworkCredential("", $secure)).Password
```

Keep this terminal open while the application is running. These environment variables are local to this terminal session. Never place the database password in Java source, `pom.xml`, README, GitHub or screenshots.

## 3. Run Borteh_OO1

For the exact startup commands for this Windows setup, open `start.txt` and run the commands in the same PowerShell terminal.

From the folder containing `pom.xml`, run:

```powershell
mvn clean compile exec:java
```

The application shows the Borteh's Luxury splash screen for four seconds, then opens cashier access.

### First launch: create the first cashier account

When the `cashiers` table has no active accounts, the sign-in screen switches to **First-time cashier setup**. Enter:

- Cashier's full name (this is printed on receipts)
- Username (3–30 letters, numbers, dots, underscores or dashes)
- PIN (4–8 digits)
- PIN confirmation

Select **Create account and start shift**. The application stores a random salt and a PBKDF2-HMAC-SHA256 PIN hash in PostgreSQL. It does not store the PIN as plain text.

### Later launches: cashier sign-in

Enter the saved username and PIN, then select **Sign in and start shift**. The logged-in cashier's display name appears in the sales screen and is recorded against each sale. Use **Sign out** to end the current shift and return to cashier access.

To add another staff member, select **Add cashier** in the main window. The current cashier must authorise the action with their own PIN, then enter the new cashier's full name, username and PIN. The new account can sign in after the current cashier signs out.

If cashier access reports that the database is unavailable, check PostgreSQL is running, confirm the environment variables in the same terminal, and make sure the updated `schema.sql` has been executed against `retail_pos`.

## 4. Features

### Sales Desk

- Five illustrated category cards: Makeup, Perfume, Purses, Hair and Jewellery.
- Product filtering by category and search by product name, SKU or category.
- Full-width product catalogue with photo thumbnails, selling prices and stock balances.
- Add a selected product or double-click a row to add it quickly.
- The **Review checkout** action opens the separate Checkout screen and displays the current item count.
- The Sales Desk is for browsing and selecting products; the basket is deliberately not shown here.

### Checkout

- Dedicated, full-height basket table with line count, unit count, quantities and line totals.
- Repeated selections of the same product merge into one basket line.
- Use `− Quantity`, `+ Quantity`, `Remove line` and `Clear basket` to manage the order.
- Customer name field; a blank field is saved and printed as `Walk-in Customer`.
- Payment method selection, cash validation and change calculation.
- Clearly labelled `Card (Demo)` option; it does not collect card details or contact a bank.
- Receipt includes receipt number, customer, logged-in cashier, date/time, payment method, item lines, total, received amount and change.
- Transaction, sale items and stock deductions are committed together in one database transaction.

### Inventory management

- Add new products or update existing product information.
- Choose a JPG, JPEG, PNG or GIF product photo (maximum 5 MB).
- Save the selected product photo inside PostgreSQL `BYTEA` data.
- Maintain SKU, category, price, stock and low-stock reorder level.
- Low-stock quantities are highlighted in the product tables.
- Deactivate a product without deleting its sales history.

### Visual experience and accessibility

- Borteh's Luxury logo, cream/ivory and champagne-gold visual identity.
- Four-second branded splash screen followed by the cashier sign-in form.
- A clean, segmented three-screen navigation inspired by modern desktop settings interfaces.
- Rounded ivory panels, restrained borders, soft shadows and clear spacing.
- Login form uses one fixed-width centred column; first-time setup expands naturally to show the additional fields.
- No basket pulse or animated screen-transition effects; navigation is immediate and predictable.
- Subtle hover feedback remains on interactive buttons and category cards.
- Gold focus rings for keyboard-focused text inputs.
- Accessible names and descriptions on key application controls.

Swing does not provide browser-style CSS or true backdrop blur. The glass-inspired surfaces are drawn with Java2D gradients, translucent fills, highlights and layered shadows. UI transitions are intentionally not animated so that checkout remains calm and responsive.

## 5. Presentation guide for the two Java files

### `RetailPOS.java` — application logic and database

1. Startup and application launch.
2. Product, cashier, basket and receipt models.
3. Payment interface with cash and card-demonstration implementations (polymorphism).
4. Cashier account creation, secure sign-in and PIN-authorised additional account registration using salted PBKDF2 PIN hashes.
5. PostgreSQL connection, product loading and inventory updates.
6. Transactional checkout: stock locking, sale header, sale lines, stock deduction, commit and rollback.

### `BortehDesign.java` — interface and event handling

1. Brand colours, logo, window icon and main application layout.
2. Four-second animated splash and cashier login/first-run account setup.
3. Sales Desk with category filters, product catalogue and product selection.
4. Separate Checkout screen with basket controls, customer/payment details and receipt presentation.
5. Inventory form and product photo selection/preview.
6. Settings-inspired segmented navigation, rounded panels, focused input states and low-stock visual feedback.
7. Event listeners for buttons, table selection/double-click, category filters, search, sign-in and sign-out.

## 6. Demonstration and verification

Before the class demonstration, test these operations on the group's computer:

1. Run `schema.sql` and confirm the three core tables and `cashiers` table exist.
2. Launch the program and create the first cashier account.
3. Exit, relaunch, and sign in with the cashier username and PIN.
4. Confirm the signed-in cashier name appears on the sales screen.
5. Confirm Borteh's Luxury sample products load from PostgreSQL.
6. Enter a customer name and add products to the basket.
7. Try cash below the total due; confirm the sale is rejected.
8. Complete a valid sale and inspect the receipt for both customer and cashier names.
9. In pgAdmin, confirm the sale and sale items were saved and stock was reduced.
10. Add a new inventory item, choose a product photo and save it.
11. Restart the application and confirm the product and photo remain available.
12. Sign out and verify the cashier login screen appears again.

Useful pgAdmin verification queries:

```sql
SELECT id, sku, name, category, unit_price, stock_quantity,
       image_data IS NOT NULL AS has_photo
FROM public.products
WHERE is_active = TRUE
ORDER BY category, name;

SELECT id, receipt_number, cashier_name, customer_name,
       total_amount, payment_method, created_at
FROM public.sales
ORDER BY created_at DESC;

SELECT id, username, display_name, is_active
FROM public.cashiers
ORDER BY id;
```

## Open-source and academic note

The classroom project is prepared for publication under the MIT License. Replace the group attribution with the actual group details before publishing. Use meaningful Git commits and branches, invite the lecturer using a verified GitHub identity, and never commit database credentials or private customer information.

The uploaded PROG209 brief expressly names Supabase or MySQL for persistence, while this implementation uses the user's existing local PostgreSQL installation. Confirm that the lecturer accepts local PostgreSQL before final submission.

## MIT License

Copyright (c) 2026 Borteh's Luxury project group. Replace this attribution with the actual group name or members before publishing.

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.


## 1.5.0 image quality and responsive layout update

- Product, category and logo images use cached 1x/2x/3x multi-resolution variants so Swing can select sharper bitmaps on Windows display scaling.
- The five original category photographs remain at their full source resolution; category tiles are rendered from the full-resolution sources and resized as the window changes.
- Product table thumbnails are enlarged from the previous 60 × 60 rendering, and the inventory photo preview is larger.
- The window remains resizable and supports a practical minimum size of 820 × 600.
- Below approximately 1080 pixels of window width, Checkout and Product Inventory automatically switch from side-by-side panes to stacked panes.
- Checkout details and the inventory editor scroll vertically on compact screens rather than clipping their controls.
- Category cards resize with the available width and reflow into multiple columns on very narrow displays.
- No PostgreSQL schema change is required for this update. Keep using the current `start.txt` connection procedure.


### Display sizing guidance

The application opens maximised but remains resizable. To resize it, use the Windows Restore button beside the close button, then drag a window edge or corner. On compact screens the checkout and inventory panes stack vertically; scroll inside those panes to reach fields that do not fit at once. The main window minimum is 820 × 600 pixels.
