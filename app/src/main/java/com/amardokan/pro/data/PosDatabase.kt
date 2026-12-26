package com.amardokan.pro.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class PosDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val lock = Any()
    private val _state = MutableStateFlow(PosDatabaseState())
    val state: StateFlow<PosDatabaseState> = _state.asStateFlow()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE products (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                barcode TEXT DEFAULT '',
                category TEXT DEFAULT 'সাধারণ',
                imei_serial TEXT DEFAULT '',
                purchase_price REAL NOT NULL DEFAULT 0,
                selling_price REAL NOT NULL DEFAULT 0,
                stock_qty INTEGER NOT NULL DEFAULT 0,
                low_stock_threshold INTEGER NOT NULL DEFAULT 5,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_products_barcode ON products(barcode)")

        db.execSQL(
            """
            CREATE TABLE customers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                phone TEXT DEFAULT '',
                address TEXT DEFAULT '',
                due_balance REAL NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE due_transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                customer_id INTEGER NOT NULL,
                type TEXT NOT NULL,
                amount REAL NOT NULL,
                note TEXT DEFAULT '',
                timestamp INTEGER NOT NULL,
                FOREIGN KEY(customer_id) REFERENCES customers(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE suppliers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                phone TEXT DEFAULT '',
                company TEXT DEFAULT '',
                payable_balance REAL NOT NULL DEFAULT 0,
                note TEXT DEFAULT '',
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE expenses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                amount REAL NOT NULL,
                note TEXT DEFAULT '',
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE sales (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                invoice_no TEXT NOT NULL,
                customer_id INTEGER,
                customer_name TEXT DEFAULT 'সাধারণ ক্রেতা',
                subtotal REAL NOT NULL,
                discount REAL NOT NULL DEFAULT 0,
                total REAL NOT NULL,
                profit REAL NOT NULL,
                paid_amount REAL NOT NULL,
                due_amount REAL NOT NULL,
                payment_method TEXT NOT NULL,
                note TEXT DEFAULT '',
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE sale_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                sale_id INTEGER NOT NULL,
                product_id INTEGER DEFAULT 0,
                product_name TEXT NOT NULL,
                qty INTEGER NOT NULL,
                purchase_price REAL NOT NULL,
                unit_price REAL NOT NULL,
                line_total REAL NOT NULL,
                FOREIGN KEY(sale_id) REFERENCES sales(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE subscriptions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                service_name TEXT NOT NULL,
                customer_name TEXT NOT NULL,
                customer_phone TEXT DEFAULT '',
                account_note TEXT DEFAULT '',
                cost_price REAL NOT NULL DEFAULT 0,
                sale_price REAL NOT NULL DEFAULT 0,
                start_date INTEGER NOT NULL,
                expiry_date INTEGER NOT NULL,
                status TEXT NOT NULL DEFAULT 'ACTIVE'
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Non-destructive migrations for future versions
        if (oldVersion < 2) {
            tryAddColumn(db, "products", "imei_serial", "TEXT DEFAULT ''")
            tryAddColumn(db, "subscriptions", "account_note", "TEXT DEFAULT ''")
        }
    }

    private fun tryAddColumn(db: SQLiteDatabase, table: String, column: String, def: String) {
        try {
            db.execSQL("ALTER TABLE $table ADD COLUMN $column $def")
        } catch (_: Exception) {
            // Column already exists
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val db = readableDatabase
            val products = queryProducts(db)
            val customers = queryCustomers(db)
            val dueTxs = queryDueTransactions(db)
            val suppliers = querySuppliers(db)
            val expenses = queryExpenses(db)
            val sales = querySales(db)
            val subscriptions = querySubscriptions(db)
            val summary = computeSummary(products, customers, expenses, sales, subscriptions)
            _state.value = PosDatabaseState(
                products = products,
                customers = customers,
                dueTransactions = dueTxs,
                suppliers = suppliers,
                expenses = expenses,
                sales = sales,
                subscriptions = subscriptions,
                dashboard = summary
            )
        }
    }

    private fun startOfTodayMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun computeSummary(
        products: List<Product>,
        customers: List<Customer>,
        expenses: List<Expense>,
        sales: List<Sale>,
        subscriptions: List<SubscriptionItem>
    ): DashboardSummary {
        val todayStart = startOfTodayMillis()
        val todaySalesList = sales.filter { it.timestamp >= todayStart }
        val todayExpensesList = expenses.filter { it.timestamp >= todayStart }
        return DashboardSummary(
            todaySales = todaySalesList.sumOf { it.total },
            todayProfit = todaySalesList.sumOf { it.profit },
            totalDue = customers.sumOf { it.dueBalance.coerceAtLeast(0.0) },
            todayExpenses = todayExpensesList.sumOf { it.amount },
            upcomingRenewals = subscriptions.count { it.isUpcomingRenewal },
            lowStockCount = products.count { it.isLowStock },
            todayInvoiceCount = todaySalesList.size
        )
    }

    private fun queryProducts(db: SQLiteDatabase): List<Product> {
        val list = mutableListOf<Product>()
        db.rawQuery("SELECT * FROM products ORDER BY name COLLATE NOCASE ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Product(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        barcode = c.getString(c.getColumnIndexOrThrow("barcode")) ?: "",
                        category = c.getString(c.getColumnIndexOrThrow("category")) ?: "সাধারণ",
                        imeiSerial = c.getString(c.getColumnIndexOrThrow("imei_serial")) ?: "",
                        purchasePrice = c.getDouble(c.getColumnIndexOrThrow("purchase_price")),
                        sellingPrice = c.getDouble(c.getColumnIndexOrThrow("selling_price")),
                        stockQty = c.getInt(c.getColumnIndexOrThrow("stock_qty")),
                        lowStockThreshold = c.getInt(c.getColumnIndexOrThrow("low_stock_threshold")),
                        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        return list
    }

    private fun queryCustomers(db: SQLiteDatabase): List<Customer> {
        val list = mutableListOf<Customer>()
        db.rawQuery("SELECT * FROM customers ORDER BY due_balance DESC, name ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Customer(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        phone = c.getString(c.getColumnIndexOrThrow("phone")) ?: "",
                        address = c.getString(c.getColumnIndexOrThrow("address")) ?: "",
                        dueBalance = c.getDouble(c.getColumnIndexOrThrow("due_balance")),
                        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        return list
    }

    private fun queryDueTransactions(db: SQLiteDatabase): List<DueTransaction> {
        val list = mutableListOf<DueTransaction>()
        val sql = """
            SELECT d.*, c.name AS customer_name
            FROM due_transactions d
            LEFT JOIN customers c ON d.customer_id = c.id
            ORDER BY d.timestamp DESC LIMIT 200
        """.trimIndent()
        db.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    DueTransaction(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        customerId = c.getLong(c.getColumnIndexOrThrow("customer_id")),
                        customerName = c.getString(c.getColumnIndexOrThrow("customer_name")) ?: "",
                        type = c.getString(c.getColumnIndexOrThrow("type")),
                        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
                        note = c.getString(c.getColumnIndexOrThrow("note")) ?: "",
                        timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp"))
                    )
                )
            }
        }
        return list
    }

    private fun querySuppliers(db: SQLiteDatabase): List<Supplier> {
        val list = mutableListOf<Supplier>()
        db.rawQuery("SELECT * FROM suppliers ORDER BY payable_balance DESC, name ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Supplier(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        phone = c.getString(c.getColumnIndexOrThrow("phone")) ?: "",
                        company = c.getString(c.getColumnIndexOrThrow("company")) ?: "",
                        payableBalance = c.getDouble(c.getColumnIndexOrThrow("payable_balance")),
                        note = c.getString(c.getColumnIndexOrThrow("note")) ?: "",
                        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                    )
                )
            }
        }
        return list
    }

    private fun queryExpenses(db: SQLiteDatabase): List<Expense> {
        val list = mutableListOf<Expense>()
        db.rawQuery("SELECT * FROM expenses ORDER BY timestamp DESC LIMIT 200", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Expense(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        category = c.getString(c.getColumnIndexOrThrow("category")),
                        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
                        note = c.getString(c.getColumnIndexOrThrow("note")) ?: "",
                        timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp"))
                    )
                )
            }
        }
        return list
    }

    private fun querySales(db: SQLiteDatabase): List<Sale> {
        val itemsBySale = mutableMapOf<Long, MutableList<SaleItem>>()
        db.rawQuery("SELECT * FROM sale_items", null).use { c ->
            while (c.moveToNext()) {
                val saleId = c.getLong(c.getColumnIndexOrThrow("sale_id"))
                val item = SaleItem(
                    id = c.getLong(c.getColumnIndexOrThrow("id")),
                    saleId = saleId,
                    productId = c.getLong(c.getColumnIndexOrThrow("product_id")),
                    productName = c.getString(c.getColumnIndexOrThrow("product_name")),
                    qty = c.getInt(c.getColumnIndexOrThrow("qty")),
                    purchasePrice = c.getDouble(c.getColumnIndexOrThrow("purchase_price")),
                    unitPrice = c.getDouble(c.getColumnIndexOrThrow("unit_price")),
                    lineTotal = c.getDouble(c.getColumnIndexOrThrow("line_total"))
                )
                itemsBySale.getOrPut(saleId) { mutableListOf() }.add(item)
            }
        }

        val list = mutableListOf<Sale>()
        db.rawQuery("SELECT * FROM sales ORDER BY timestamp DESC LIMIT 150", null).use { c ->
            while (c.moveToNext()) {
                val saleId = c.getLong(c.getColumnIndexOrThrow("id"))
                val custIdIdx = c.getColumnIndexOrThrow("customer_id")
                list.add(
                    Sale(
                        id = saleId,
                        invoiceNo = c.getString(c.getColumnIndexOrThrow("invoice_no")),
                        customerId = if (c.isNull(custIdIdx)) null else c.getLong(custIdIdx),
                        customerName = c.getString(c.getColumnIndexOrThrow("customer_name")) ?: "সাধারণ ক্রেতা",
                        subtotal = c.getDouble(c.getColumnIndexOrThrow("subtotal")),
                        discount = c.getDouble(c.getColumnIndexOrThrow("discount")),
                        total = c.getDouble(c.getColumnIndexOrThrow("total")),
                        profit = c.getDouble(c.getColumnIndexOrThrow("profit")),
                        paidAmount = c.getDouble(c.getColumnIndexOrThrow("paid_amount")),
                        dueAmount = c.getDouble(c.getColumnIndexOrThrow("due_amount")),
                        paymentMethod = PaymentMethod.fromCode(
                            c.getString(c.getColumnIndexOrThrow("payment_method")) ?: "CASH"
                        ),
                        note = c.getString(c.getColumnIndexOrThrow("note")) ?: "",
                        timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp")),
                        items = itemsBySale[saleId].orEmpty()
                    )
                )
            }
        }
        return list
    }

    private fun querySubscriptions(db: SQLiteDatabase): List<SubscriptionItem> {
        val list = mutableListOf<SubscriptionItem>()
        db.rawQuery("SELECT * FROM subscriptions ORDER BY expiry_date ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    SubscriptionItem(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        serviceName = c.getString(c.getColumnIndexOrThrow("service_name")),
                        customerName = c.getString(c.getColumnIndexOrThrow("customer_name")),
                        customerPhone = c.getString(c.getColumnIndexOrThrow("customer_phone")) ?: "",
                        accountNote = c.getString(c.getColumnIndexOrThrow("account_note")) ?: "",
                        costPrice = c.getDouble(c.getColumnIndexOrThrow("cost_price")),
                        salePrice = c.getDouble(c.getColumnIndexOrThrow("sale_price")),
                        startDateMillis = c.getLong(c.getColumnIndexOrThrow("start_date")),
                        expiryDateMillis = c.getLong(c.getColumnIndexOrThrow("expiry_date")),
                        status = c.getString(c.getColumnIndexOrThrow("status")) ?: "ACTIVE"
                    )
                )
            }
        }
        return list
    }

    suspend fun findProductByBarcode(code: String): Product? = withContext(Dispatchers.IO) {
        val clean = code.trim()
        if (clean.isEmpty()) return@withContext null
        synchronized(lock) {
            readableDatabase.rawQuery(
                "SELECT * FROM products WHERE barcode = ? OR imei_serial = ? LIMIT 1",
                arrayOf(clean, clean)
            ).use { c ->
                if (c.moveToFirst()) {
                    Product(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        barcode = c.getString(c.getColumnIndexOrThrow("barcode")) ?: "",
                        category = c.getString(c.getColumnIndexOrThrow("category")) ?: "সাধারণ",
                        imeiSerial = c.getString(c.getColumnIndexOrThrow("imei_serial")) ?: "",
                        purchasePrice = c.getDouble(c.getColumnIndexOrThrow("purchase_price")),
                        sellingPrice = c.getDouble(c.getColumnIndexOrThrow("selling_price")),
                        stockQty = c.getInt(c.getColumnIndexOrThrow("stock_qty")),
                        lowStockThreshold = c.getInt(c.getColumnIndexOrThrow("low_stock_threshold")),
                        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
                    )
                } else null
            }
        }
    }

    suspend fun upsertProduct(product: Product): Long = withContext(Dispatchers.IO) {
        val id = synchronized(lock) {
            val cv = ContentValues().apply {
                put("name", product.name.trim())
                put("barcode", product.barcode.trim())
                put("category", product.category.trim().ifBlank { "সাধারণ" })
                put("imei_serial", product.imeiSerial.trim())
                put("purchase_price", product.purchasePrice)
                put("selling_price", product.sellingPrice)
                put("stock_qty", product.stockQty)
                put("low_stock_threshold", product.lowStockThreshold)
                put("updated_at", System.currentTimeMillis())
            }
            if (product.id > 0) {
                writableDatabase.update("products", cv, "id=?", arrayOf(product.id.toString()))
                product.id
            } else {
                writableDatabase.insert("products", null, cv)
            }
        }
        refresh()
        id
    }

    suspend fun incrementProductStock(productId: Long, delta: Int) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            writableDatabase.execSQL(
                "UPDATE products SET stock_qty = MAX(0, stock_qty + ?), updated_at = ? WHERE id = ?",
                arrayOf<Any>(delta, System.currentTimeMillis(), productId)
            )
        }
        refresh()
    }

    suspend fun deleteProduct(productId: Long) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            writableDatabase.delete("products", "id=?", arrayOf(productId.toString()))
        }
        refresh()
    }

    suspend fun upsertCustomer(customer: Customer): Long = withContext(Dispatchers.IO) {
        val id = synchronized(lock) {
            val cv = ContentValues().apply {
                put("name", customer.name.trim())
                put("phone", customer.phone.trim())
                put("address", customer.address.trim())
                put("due_balance", customer.dueBalance)
                put("updated_at", System.currentTimeMillis())
            }
            if (customer.id > 0) {
                writableDatabase.update("customers", cv, "id=?", arrayOf(customer.id.toString()))
                customer.id
            } else {
                writableDatabase.insert("customers", null, cv)
            }
        }
        refresh()
        id
    }

    suspend fun findOrCreateCustomerByName(name: String): Long = withContext(Dispatchers.IO) {
        val trimmed = name.trim().ifBlank { "সাধারণ ক্রেতা" }
        val id = synchronized(lock) {
            val db = writableDatabase
            db.rawQuery(
                "SELECT id FROM customers WHERE LOWER(name) = LOWER(?) LIMIT 1",
                arrayOf(trimmed)
            ).use { c ->
                if (c.moveToFirst()) return@synchronized c.getLong(0)
            }
            db.insert("customers", null, ContentValues().apply {
                put("name", trimmed)
                put("phone", "")
                put("address", "")
                put("due_balance", 0.0)
                put("updated_at", System.currentTimeMillis())
            })
        }
        refresh()
        id
    }

    suspend fun recordDueTransaction(
        customerId: Long,
        type: String, // "DUE" or "COLLECT"
        amount: Double,
        note: String
    ) = withContext(Dispatchers.IO) {
        if (amount <= 0) return@withContext
        synchronized(lock) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insert("due_transactions", null, ContentValues().apply {
                    put("customer_id", customerId)
                    put("type", type)
                    put("amount", amount)
                    put("note", note.trim())
                    put("timestamp", System.currentTimeMillis())
                })
                val delta = if (type == "DUE") amount else -amount
                db.execSQL(
                    "UPDATE customers SET due_balance = due_balance + ?, updated_at = ? WHERE id = ?",
                    arrayOf<Any>(delta, System.currentTimeMillis(), customerId)
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        refresh()
    }

    suspend fun deleteCustomer(customerId: Long) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            writableDatabase.delete("customers", "id=?", arrayOf(customerId.toString()))
        }
        refresh()
    }

    suspend fun upsertSupplier(supplier: Supplier): Long = withContext(Dispatchers.IO) {
        val id = synchronized(lock) {
            val cv = ContentValues().apply {
                put("name", supplier.name.trim())
                put("phone", supplier.phone.trim())
                put("company", supplier.company.trim())
                put("payable_balance", supplier.payableBalance)
                put("note", supplier.note.trim())
                put("updated_at", System.currentTimeMillis())
            }
            if (supplier.id > 0) {
                writableDatabase.update("suppliers", cv, "id=?", arrayOf(supplier.id.toString()))
                supplier.id
            } else {
                writableDatabase.insert("suppliers", null, cv)
            }
        }
        refresh()
        id
    }

    suspend fun adjustSupplierBalance(supplierId: Long, delta: Double) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            writableDatabase.execSQL(
                "UPDATE suppliers SET payable_balance = MAX(0, payable_balance + ?), updated_at = ? WHERE id = ?",
                arrayOf<Any>(delta, System.currentTimeMillis(), supplierId)
            )
        }
        refresh()
    }

    suspend fun deleteSupplier(supplierId: Long) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            writableDatabase.delete("suppliers", "id=?", arrayOf(supplierId.toString()))
        }
        refresh()
    }

    suspend fun addExpense(category: String, amount: Double, note: String) = withContext(Dispatchers.IO) {
        if (amount <= 0) return@withContext
        synchronized(lock) {
            writableDatabase.insert("expenses", null, ContentValues().apply {
                put("category", category.trim().ifBlank { "অন্যান্য" })
                put("amount", amount)
                put("note", note.trim())
                put("timestamp", System.currentTimeMillis())
            })
        }
        refresh()
    }

    suspend fun deleteExpense(expenseId: Long) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            writableDatabase.delete("expenses", "id=?", arrayOf(expenseId.toString()))
        }
        refresh()
    }

    suspend fun recordSale(
        cartItems: List<CartItem>,
        discount: Double,
        paymentMethod: PaymentMethod,
        customerId: Long?,
        customerName: String,
        paidAmountInput: Double?,
        note: String = ""
    ): Sale = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val invoiceNo = "INV-${SimpleDateFormat("yyMMdd-HHmmss", Locale.US).format(Date(now))}"
        val subtotal = cartItems.sumOf { it.lineTotal }
        val cleanDiscount = discount.coerceIn(0.0, subtotal)
        val total = (subtotal - cleanDiscount).coerceAtLeast(0.0)
        val rawProfit = cartItems.sumOf { it.lineProfit } - cleanDiscount
        val paidAmount = when {
            paymentMethod == PaymentMethod.DUE -> (paidAmountInput ?: 0.0).coerceIn(0.0, total)
            paidAmountInput != null -> paidAmountInput.coerceIn(0.0, total)
            else -> total
        }
        val dueAmount = (total - paidAmount).coerceAtLeast(0.0)

        val sale = synchronized(lock) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                var effectiveCustomerId = customerId
                val finalCustomerName = customerName.trim().ifBlank { "সাধারণ ক্রেতা" }
                if (dueAmount > 0 && effectiveCustomerId == null) {
                    effectiveCustomerId = db.rawQuery(
                        "SELECT id FROM customers WHERE LOWER(name) = LOWER(?) LIMIT 1",
                        arrayOf(finalCustomerName)
                    ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
                        ?: db.insert("customers", null, ContentValues().apply {
                            put("name", finalCustomerName)
                            put("phone", "")
                            put("address", "")
                            put("due_balance", 0.0)
                            put("updated_at", now)
                        })
                }

                val saleId = db.insert("sales", null, ContentValues().apply {
                    put("invoice_no", invoiceNo)
                    if (effectiveCustomerId != null) put("customer_id", effectiveCustomerId) else putNull("customer_id")
                    put("customer_name", finalCustomerName)
                    put("subtotal", subtotal)
                    put("discount", cleanDiscount)
                    put("total", total)
                    put("profit", rawProfit)
                    put("paid_amount", paidAmount)
                    put("due_amount", dueAmount)
                    put("payment_method", paymentMethod.code)
                    put("note", note.trim())
                    put("timestamp", now)
                })

                val savedItems = mutableListOf<SaleItem>()
                cartItems.forEach { ci ->
                    val itemId = db.insert("sale_items", null, ContentValues().apply {
                        put("sale_id", saleId)
                        put("product_id", ci.product.id)
                        put("product_name", ci.product.name)
                        put("qty", ci.qty)
                        put("purchase_price", ci.product.purchasePrice)
                        put("unit_price", ci.unitPrice)
                        put("line_total", ci.lineTotal)
                    })
                    savedItems.add(
                        SaleItem(
                            id = itemId,
                            saleId = saleId,
                            productId = ci.product.id,
                            productName = ci.product.name,
                            qty = ci.qty,
                            purchasePrice = ci.product.purchasePrice,
                            unitPrice = ci.unitPrice,
                            lineTotal = ci.lineTotal
                        )
                    )
                    if (ci.product.id > 0) {
                        db.execSQL(
                            "UPDATE products SET stock_qty = MAX(0, stock_qty - ?), updated_at = ? WHERE id = ?",
                            arrayOf<Any>(ci.qty, now, ci.product.id)
                        )
                    }
                }

                if (dueAmount > 0 && effectiveCustomerId != null) {
                    db.insert("due_transactions", null, ContentValues().apply {
                        put("customer_id", effectiveCustomerId)
                        put("type", "DUE")
                        put("amount", dueAmount)
                        put("note", "মেমো: $invoiceNo")
                        put("timestamp", now)
                    })
                    db.execSQL(
                        "UPDATE customers SET due_balance = due_balance + ?, updated_at = ? WHERE id = ?",
                        arrayOf<Any>(dueAmount, now, effectiveCustomerId)
                    )
                }

                db.setTransactionSuccessful()
                Sale(
                    id = saleId,
                    invoiceNo = invoiceNo,
                    customerId = effectiveCustomerId,
                    customerName = finalCustomerName,
                    subtotal = subtotal,
                    discount = cleanDiscount,
                    total = total,
                    profit = rawProfit,
                    paidAmount = paidAmount,
                    dueAmount = dueAmount,
                    paymentMethod = paymentMethod,
                    note = note.trim(),
                    timestamp = now,
                    items = savedItems
                )
            } finally {
                db.endTransaction()
            }
        }
        refresh()
        sale
    }

    suspend fun upsertSubscription(item: SubscriptionItem): Long = withContext(Dispatchers.IO) {
        val id = synchronized(lock) {
            val cv = ContentValues().apply {
                put("service_name", item.serviceName.trim())
                put("customer_name", item.customerName.trim())
                put("customer_phone", item.customerPhone.trim())
                put("account_note", item.accountNote.trim())
                put("cost_price", item.costPrice)
                put("sale_price", item.salePrice)
                put("start_date", item.startDateMillis)
                put("expiry_date", item.expiryDateMillis)
                put("status", item.status)
            }
            if (item.id > 0) {
                writableDatabase.update("subscriptions", cv, "id=?", arrayOf(item.id.toString()))
                item.id
            } else {
                writableDatabase.insert("subscriptions", null, cv)
            }
        }
        refresh()
        id
    }

    suspend fun renewSubscription(id: Long, extendDays: Int = 30) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            writableDatabase.rawQuery(
                "SELECT expiry_date FROM subscriptions WHERE id=?",
                arrayOf(id.toString())
            ).use { c ->
                if (c.moveToFirst()) {
                    val currentExpiry = c.getLong(0).coerceAtLeast(now)
                    val newExpiry = currentExpiry + extendDays * 86_400_000L
                    writableDatabase.update(
                        "subscriptions",
                        ContentValues().apply {
                            put("expiry_date", newExpiry)
                            put("status", "RENEWED")
                        },
                        "id=?",
                        arrayOf(id.toString())
                    )
                }
            }
        }
        refresh()
    }

    suspend fun deleteSubscription(id: Long) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            writableDatabase.delete("subscriptions", "id=?", arrayOf(id.toString()))
        }
        refresh()
    }

    suspend fun loadDemoDataIfEmpty() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val db = writableDatabase
            val now = System.currentTimeMillis()
            val hasProducts = db.rawQuery("SELECT COUNT(*) FROM products", null).use {
                it.moveToFirst() && it.getInt(0) > 0
            }
            if (hasProducts) return@synchronized
            db.beginTransaction()
            try {
                db.insert("products", null, ContentValues().apply {
                    put("name", "ফাস্ট চার্জার 25W")
                    put("barcode", "8901234560012")
                    put("category", "অ্যাক্সেসরিজ")
                    put("imei_serial", "CHG-25W-001")
                    put("purchase_price", 240.0)
                    put("selling_price", 350.0)
                    put("stock_qty", 18)
                    put("low_stock_threshold", 5)
                    put("updated_at", now)
                })
                db.insert("products", null, ContentValues().apply {
                    put("name", "টাইপ-সি ডাটা কেবল")
                    put("barcode", "8901234560029")
                    put("category", "অ্যাক্সেসরিজ")
                    put("purchase_price", 80.0)
                    put("selling_price", 150.0)
                    put("stock_qty", 4)
                    put("low_stock_threshold", 6)
                    put("updated_at", now)
                })
                db.insert("products", null, ContentValues().apply {
                    put("name", "ব্লুটুথ ইয়ারবাডস Pro")
                    put("barcode", "8901234560036")
                    put("category", "অডিও")
                    put("imei_serial", "EB-PRO-8891")
                    put("purchase_price", 650.0)
                    put("selling_price", 950.0)
                    put("stock_qty", 9)
                    put("low_stock_threshold", 3)
                    put("updated_at", now)
                })
                val custId = db.insert("customers", null, ContentValues().apply {
                    put("name", "রহিম উদ্দিন")
                    put("phone", "01711000001")
                    put("address", "মিরপুর ১০, ঢাকা")
                    put("due_balance", 500.0)
                    put("updated_at", now)
                })
                db.insert("due_transactions", null, ContentValues().apply {
                    put("customer_id", custId)
                    put("type", "DUE")
                    put("amount", 500.0)
                    put("note", "পূর্বের বাকি")
                    put("timestamp", now - 86_400_000L)
                })
                db.insert("suppliers", null, ContentValues().apply {
                    put("name", "করিম ইলেকট্রনিক্স")
                    put("phone", "01811000002")
                    put("company", "স্টেডিয়াম মার্কেট")
                    put("payable_balance", 2500.0)
                    put("note", "মাসিক পাইকারি")
                    put("updated_at", now)
                })
                db.insert("expenses", null, ContentValues().apply {
                    put("category", "চা-নাস্তা")
                    put("amount", 120.0)
                    put("note", "সকালের নাস্তা")
                    put("timestamp", now)
                })
                db.insert("subscriptions", null, ContentValues().apply {
                    put("service_name", "Canva Pro (১ মাস)")
                    put("customer_name", "তানভীর হাসান")
                    put("customer_phone", "01911000003")
                    put("account_note", "tanvir@mail.com")
                    put("cost_price", 150.0)
                    put("sale_price", 250.0)
                    put("start_date", now - 28L * 86_400_000L)
                    put("expiry_date", now + 2L * 86_400_000L)
                    put("status", "ACTIVE")
                })
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        refresh()
    }

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val root = JSONObject()
            root.put("version", DB_VERSION)
            root.put("exportedAt", System.currentTimeMillis())

            val tables = listOf(
                "products", "customers", "due_transactions",
                "suppliers", "expenses", "sales", "sale_items", "subscriptions"
            )
            val db = readableDatabase
            for (table in tables) {
                val arr = JSONArray()
                db.rawQuery("SELECT * FROM $table", null).use { c ->
                    while (c.moveToNext()) {
                        val obj = JSONObject()
                        for (i in 0 until c.columnCount) {
                            val name = c.getColumnName(i)
                            when (c.getType(i)) {
                                android.database.Cursor.FIELD_TYPE_INTEGER -> obj.put(name, c.getLong(i))
                                android.database.Cursor.FIELD_TYPE_FLOAT -> obj.put(name, c.getDouble(i))
                                android.database.Cursor.FIELD_TYPE_STRING -> obj.put(name, c.getString(i))
                                android.database.Cursor.FIELD_TYPE_NULL -> obj.put(name, JSONObject.NULL)
                            }
                        }
                        arr.put(obj)
                    }
                }
                root.put(table, arr)
            }
            root.toString(2)
        }
    }

    suspend fun importJson(jsonString: String): Boolean = withContext(Dispatchers.IO) {
        val success = try {
            val root = JSONObject(jsonString)
            synchronized(lock) {
                val db = writableDatabase
                db.beginTransaction()
                try {
                    val deleteOrder = listOf(
                        "sale_items", "sales", "due_transactions",
                        "customers", "products", "suppliers", "expenses", "subscriptions"
                    )
                    deleteOrder.forEach { db.delete(it, null, null) }

                    val insertOrder = listOf(
                        "products", "customers", "due_transactions",
                        "suppliers", "expenses", "sales", "sale_items", "subscriptions"
                    )
                    for (table in insertOrder) {
                        val arr = root.optJSONArray(table) ?: continue
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val cv = ContentValues()
                            val keys = obj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val v = obj.opt(k)
                                when (v) {
                                    is Int -> cv.put(k, v)
                                    is Long -> cv.put(k, v)
                                    is Double -> cv.put(k, v)
                                    is String -> cv.put(k, v)
                                    is Boolean -> cv.put(k, if (v) 1 else 0)
                                    JSONObject.NULL, null -> cv.putNull(k)
                                }
                            }
                            db.insertWithOnConflict(table, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                        }
                    }
                    db.setTransactionSuccessful()
                    true
                } finally {
                    db.endTransaction()
                }
            }
        } catch (_: Exception) {
            false
        }
        if (success) refresh()
        success
    }

    companion object {
        const val DB_NAME = "amar_dokan_pro.db"
        const val DB_VERSION = 2
    }
}
