package com.amardokan.pro.data

enum class PaymentMethod(val code: String, val labelBn: String) {
    CASH("CASH", "ক্যাশ"),
    BKASH("BKASH", "বিকাশ"),
    NAGAD("NAGAD", "নগদ"),
    BANK("BANK", "ব্যাংক"),
    DUE("DUE", "বাকি");

    companion object {
        fun fromCode(code: String): PaymentMethod =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: CASH
    }
}

enum class UserRole(val code: String, val labelBn: String) {
    OWNER("OWNER", "মালিক (Owner)"),
    STAFF("STAFF", "স্টাফ (Staff)")
}

enum class ScannerMode(val labelBn: String) {
    SALE("বিক্রি (Sale)"),
    STOCK_IN("স্টক ইন (Add Stock)")
}

data class Product(
    val id: Long = 0,
    val name: String,
    val barcode: String = "",
    val category: String = "সাধারণ",
    val imeiSerial: String = "",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val stockQty: Int = 0,
    val lowStockThreshold: Int = 5,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isLowStock: Boolean get() = stockQty <= lowStockThreshold
}

data class Customer(
    val id: Long = 0,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val dueBalance: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis()
)

data class DueTransaction(
    val id: Long = 0,
    val customerId: Long,
    val customerName: String = "",
    val type: String, // "DUE" or "COLLECT"
    val amount: Double,
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class Supplier(
    val id: Long = 0,
    val name: String,
    val phone: String = "",
    val company: String = "",
    val payableBalance: Double = 0.0,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

data class Expense(
    val id: Long = 0,
    val category: String,
    val amount: Double,
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class CartItem(
    val product: Product,
    val qty: Int = 1,
    val unitPrice: Double = product.sellingPrice
) {
    val lineTotal: Double get() = qty * unitPrice
    val lineProfit: Double get() = qty * (unitPrice - product.purchasePrice)
}

data class SaleItem(
    val id: Long = 0,
    val saleId: Long = 0,
    val productId: Long = 0,
    val productName: String,
    val qty: Int,
    val purchasePrice: Double,
    val unitPrice: Double,
    val lineTotal: Double
)

data class Sale(
    val id: Long = 0,
    val invoiceNo: String,
    val customerId: Long? = null,
    val customerName: String = "সাধারণ ক্রেতা",
    val subtotal: Double,
    val discount: Double = 0.0,
    val total: Double,
    val profit: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val paymentMethod: PaymentMethod,
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val items: List<SaleItem> = emptyList()
)

data class SubscriptionItem(
    val id: Long = 0,
    val serviceName: String,
    val customerName: String,
    val customerPhone: String = "",
    val accountNote: String = "",
    val costPrice: Double = 0.0,
    val salePrice: Double = 0.0,
    val startDateMillis: Long = System.currentTimeMillis(),
    val expiryDateMillis: Long = System.currentTimeMillis() + 30L * 86_400_000L,
    val status: String = "ACTIVE" // ACTIVE, RENEWED, EXPIRED
) {
    val profit: Double get() = salePrice - costPrice
    val daysRemaining: Long
        get() = ((expiryDateMillis - System.currentTimeMillis()) / 86_400_000L)
    val isUpcomingRenewal: Boolean
        get() = status != "EXPIRED" && daysRemaining in -1..3
}

data class DashboardSummary(
    val todaySales: Double = 0.0,
    val todayProfit: Double = 0.0,
    val totalDue: Double = 0.0,
    val todayExpenses: Double = 0.0,
    val upcomingRenewals: Int = 0,
    val lowStockCount: Int = 0,
    val todayInvoiceCount: Int = 0
)

data class AppSettings(
    val shopName: String = "আমার দোকান প্রো",
    val shopPhone: String = "",
    val shopAddress: String = "",
    val geminiApiKey: String = "",
    val appLockEnabled: Boolean = false,
    val pinCode: String = "",
    val activeRole: UserRole = UserRole.OWNER,
    val printerAddress: String = "",
    val printerName: String = "",
    val printerWidthMm: Int = 58
)

sealed class AiEntryType {
    data object SALE : AiEntryType()
    data object DUE : AiEntryType()
    data object COLLECT : AiEntryType()
    data object EXPENSE : AiEntryType()
    data object STOCK_IN : AiEntryType()
}

data class AiParsedEntry(
    val type: AiEntryType,
    val title: String,
    val personName: String = "",
    val itemName: String = "",
    val qty: Int = 1,
    val amount: Double = 0.0,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val category: String = "সাধারণ",
    val note: String = "",
    val rawInput: String = ""
)

data class OcrLineItem(
    val name: String,
    val qty: Int = 1,
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val selected: Boolean = true
)

data class PosDatabaseState(
    val products: List<Product> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val dueTransactions: List<DueTransaction> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val sales: List<Sale> = emptyList(),
    val subscriptions: List<SubscriptionItem> = emptyList(),
    val dashboard: DashboardSummary = DashboardSummary()
)
