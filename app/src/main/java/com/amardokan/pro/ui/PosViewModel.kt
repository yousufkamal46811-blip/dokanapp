package com.amardokan.pro.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amardokan.pro.ai.GeminiAccountingClient
import com.amardokan.pro.data.AiEntryType
import com.amardokan.pro.data.AiParsedEntry
import com.amardokan.pro.data.AppSettings
import com.amardokan.pro.data.BackupManager
import com.amardokan.pro.data.CartItem
import com.amardokan.pro.data.Customer
import com.amardokan.pro.data.OcrLineItem
import com.amardokan.pro.data.PaymentMethod
import com.amardokan.pro.data.PosDatabase
import com.amardokan.pro.data.PosDatabaseState
import com.amardokan.pro.data.Product
import com.amardokan.pro.data.Sale
import com.amardokan.pro.data.ScannerMode
import com.amardokan.pro.data.SecurePreferences
import com.amardokan.pro.data.SubscriptionItem
import com.amardokan.pro.data.Supplier
import com.amardokan.pro.data.UserRole
import com.amardokan.pro.printer.BluetoothPrinterManager
import com.amardokan.pro.printer.PairedPrinter
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AppScreen {
    HOME, POS, SCANNER, LEDGER, SUBSCRIPTIONS, SETTINGS
}

class PosViewModel(application: Application) : AndroidViewModel(application) {

    val database = PosDatabase(application)
    val prefs = SecurePreferences(application)
    val backupManager = BackupManager(application, database)
    val printerManager = BluetoothPrinterManager(application)
    private val aiClient = GeminiAccountingClient()

    val dbState: StateFlow<PosDatabaseState> = database.state
    val settings: StateFlow<AppSettings> = prefs.settings

    private val _currentScreen = MutableStateFlow(AppScreen.HOME)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _cart = MutableStateFlow<List<CartItem>>(emptyList())
    val cart: StateFlow<List<CartItem>> = _cart.asStateFlow()

    private val _lastSale = MutableStateFlow<Sale?>(null)
    val lastSale: StateFlow<Sale?> = _lastSale.asStateFlow()

    // Scanner real-time state
    private val _scannerMode = MutableStateFlow(ScannerMode.SALE)
    val scannerMode: StateFlow<ScannerMode> = _scannerMode.asStateFlow()

    private val _totalScanCount = MutableStateFlow(0)
    val totalScanCount: StateFlow<Int> = _totalScanCount.asStateFlow()

    private val _perItemScanCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val perItemScanCounts: StateFlow<Map<String, Int>> = _perItemScanCounts.asStateFlow()

    private val _lastScannedCode = MutableStateFlow("")
    val lastScannedCode: StateFlow<String> = _lastScannedCode.asStateFlow()

    private val _lastScannedName = MutableStateFlow("")
    val lastScannedName: StateFlow<String> = _lastScannedName.asStateFlow()

    private val _unknownScannedCode = MutableStateFlow<String?>(null)
    val unknownScannedCode: StateFlow<String?> = _unknownScannedCode.asStateFlow()

    // AI state
    private val _aiBusy = MutableStateFlow(false)
    val aiBusy: StateFlow<Boolean> = _aiBusy.asStateFlow()

    private val _aiPreview = MutableStateFlow<AiParsedEntry?>(null)
    val aiPreview: StateFlow<AiParsedEntry?> = _aiPreview.asStateFlow()

    private val _ocrItems = MutableStateFlow<List<OcrLineItem>>(emptyList())
    val ocrItems: StateFlow<List<OcrLineItem>> = _ocrItems.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _isUnlocked = MutableStateFlow(!prefs.settings.value.appLockEnabled || !prefs.hasPin())
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _pairedPrinters = MutableStateFlow<List<PairedPrinter>>(emptyList())
    val pairedPrinters: StateFlow<List<PairedPrinter>> = _pairedPrinters.asStateFlow()

    init {
        viewModelScope.launch {
            database.refresh()
        }
    }

    fun navigate(screen: AppScreen) {
        _currentScreen.value = screen
    }

    fun openScanner(mode: ScannerMode) {
        _scannerMode.value = mode
        _currentScreen.value = AppScreen.SCANNER
    }

    fun setScannerMode(mode: ScannerMode) {
        _scannerMode.value = mode
    }

    fun resetScanCounts() {
        _totalScanCount.value = 0
        _perItemScanCounts.value = emptyMap()
        _lastScannedCode.value = ""
        _lastScannedName.value = ""
    }

    fun dismissUnknownBarcode() {
        _unknownScannedCode.value = null
    }

    fun handleBarcodeScanned(rawCode: String) {
        val code = rawCode.trim()
        if (code.isEmpty()) return
        viewModelScope.launch {
            val product = database.findProductByBarcode(code)
            val newTotal = _totalScanCount.value + 1
            _totalScanCount.value = newTotal
            _lastScannedCode.value = code
            val counts = _perItemScanCounts.value.toMutableMap()
            counts[code] = (counts[code] ?: 0) + 1
            _perItemScanCounts.value = counts

            if (product != null) {
                _lastScannedName.value = product.name
                if (_scannerMode.value == ScannerMode.SALE) {
                    addToCart(product)
                    _messages.tryEmit("কার্টে যোগ হয়েছে: ${product.name}")
                } else {
                    database.incrementProductStock(product.id, 1)
                    _messages.tryEmit("স্টক +১ হয়েছে: ${product.name}")
                }
            } else {
                _lastScannedName.value = "অজানা কোড ($code)"
                _unknownScannedCode.value = code
            }
        }
    }

    fun addProductFromScan(product: Product) {
        viewModelScope.launch {
            val id = database.upsertProduct(product)
            val saved = product.copy(id = id)
            _unknownScannedCode.value = null
            _lastScannedName.value = saved.name
            if (_scannerMode.value == ScannerMode.SALE) {
                addToCart(saved)
                _messages.tryEmit("নতুন পণ্য যোগ ও কার্টে যুক্ত: ${saved.name}")
            } else {
                _messages.tryEmit("নতুন পণ্য স্টকে যোগ হয়েছে: ${saved.name}")
            }
        }
    }

    fun addToCart(product: Product) {
        val list = _cart.value.toMutableList()
        val idx = list.indexOfFirst { it.product.id == product.id && it.product.id > 0L }
        if (idx >= 0) {
            list[idx] = list[idx].copy(qty = list[idx].qty + 1)
        } else {
            list.add(CartItem(product = product, qty = 1, unitPrice = product.sellingPrice))
        }
        _cart.value = list
    }

    fun updateCartQty(index: Int, newQty: Int) {
        val list = _cart.value.toMutableList()
        if (index !in list.indices) return
        if (newQty <= 0) {
            list.removeAt(index)
        } else {
            list[index] = list[index].copy(qty = newQty)
        }
        _cart.value = list
    }

    fun clearCart() {
        _cart.value = emptyList()
    }

    fun clearLastSale() {
        _lastSale.value = null
    }

    fun checkoutCart(
        discount: Double,
        paymentMethod: PaymentMethod,
        customerId: Long?,
        customerName: String,
        paidAmount: Double?,
        note: String = ""
    ) {
        val items = _cart.value
        if (items.isEmpty()) {
            _messages.tryEmit("কার্টে কোনো পণ্য নেই")
            return
        }
        viewModelScope.launch {
            val sale = database.recordSale(
                cartItems = items,
                discount = discount,
                paymentMethod = paymentMethod,
                customerId = customerId,
                customerName = customerName,
                paidAmountInput = paidAmount,
                note = note
            )
            _cart.value = emptyList()
            _lastSale.value = sale
            _messages.tryEmit("বিক্রি সম্পন্ন! মেমো: ${sale.invoiceNo}")
        }
    }

    // CRUD Actions
    fun saveProduct(product: Product) {
        viewModelScope.launch {
            database.upsertProduct(product)
            _messages.tryEmit("পণ্য সংরক্ষিত হয়েছে")
        }
    }

    fun adjustStock(productId: Long, delta: Int) {
        viewModelScope.launch {
            database.incrementProductStock(productId, delta)
        }
    }

    fun deleteProduct(productId: Long) {
        viewModelScope.launch {
            database.deleteProduct(productId)
            _messages.tryEmit("পণ্য মুছে ফেলা হয়েছে")
        }
    }

    fun saveCustomer(customer: Customer) {
        viewModelScope.launch {
            database.upsertCustomer(customer)
            _messages.tryEmit("ক্রেতা সংরক্ষিত হয়েছে")
        }
    }

    fun recordDueOrCollect(customerId: Long, type: String, amount: Double, note: String) {
        viewModelScope.launch {
            database.recordDueTransaction(customerId, type, amount, note)
            _messages.tryEmit(if (type == "DUE") "বাকি যুক্ত হয়েছে" else "বাকি আদায় হয়েছে")
        }
    }

    fun deleteCustomer(customerId: Long) {
        viewModelScope.launch { database.deleteCustomer(customerId) }
    }

    fun saveSupplier(supplier: Supplier) {
        viewModelScope.launch {
            database.upsertSupplier(supplier)
            _messages.tryEmit("সাপ্লায়ার সংরক্ষিত হয়েছে")
        }
    }

    fun paySupplier(supplierId: Long, amount: Double) {
        viewModelScope.launch {
            database.adjustSupplierBalance(supplierId, -amount)
            _messages.tryEmit("সাপ্লায়ার পেমেন্ট সংরক্ষিত হয়েছে")
        }
    }

    fun deleteSupplier(supplierId: Long) {
        viewModelScope.launch { database.deleteSupplier(supplierId) }
    }

    fun addExpense(category: String, amount: Double, note: String) {
        viewModelScope.launch {
            database.addExpense(category, amount, note)
            _messages.tryEmit("খরচ যুক্ত হয়েছে")
        }
    }

    fun deleteExpense(id: Long) {
        viewModelScope.launch { database.deleteExpense(id) }
    }

    fun saveSubscription(item: SubscriptionItem) {
        viewModelScope.launch {
            database.upsertSubscription(item)
            _messages.tryEmit("সাবস্ক্রিপশন সংরক্ষিত হয়েছে")
        }
    }

    fun renewSubscription(id: Long, extendDays: Int = 30) {
        viewModelScope.launch {
            database.renewSubscription(id, extendDays)
            _messages.tryEmit("সাবস্ক্রিপশন রিনিউ সম্পন্ন!")
        }
    }

    fun deleteSubscription(id: Long) {
        viewModelScope.launch { database.deleteSubscription(id) }
    }

    // AI Operations
    fun parseAiText(input: String) {
        viewModelScope.launch {
            _aiBusy.value = true
            val result = aiClient.parseAccountingStatement(settings.value.geminiApiKey, input)
            _aiBusy.value = false
            result.onSuccess { entry ->
                _aiPreview.value = entry
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "AI বিশ্লেষণ ব্যর্থ হয়েছে")
            }
        }
    }

    fun dismissAiPreview() {
        _aiPreview.value = null
    }

    fun confirmAiEntry(entry: AiParsedEntry) {
        viewModelScope.launch {
            when (entry.type) {
                AiEntryType.DUE -> {
                    val custId = database.findOrCreateCustomerByName(entry.personName.ifBlank { "অজানা ক্রেতা" })
                    database.recordDueTransaction(custId, "DUE", entry.amount, entry.note.ifBlank { entry.title })
                    _messages.tryEmit("বাকি খাতায় যুক্ত হয়েছে: ${entry.personName}")
                }
                AiEntryType.COLLECT -> {
                    val custId = database.findOrCreateCustomerByName(entry.personName.ifBlank { "অজানা ক্রেতা" })
                    database.recordDueTransaction(custId, "COLLECT", entry.amount, entry.note.ifBlank { entry.title })
                    _messages.tryEmit("আদায় যুক্ত হয়েছে: ${entry.personName}")
                }
                AiEntryType.EXPENSE -> {
                    database.addExpense(entry.category.ifBlank { "সাধারণ" }, entry.amount, entry.note.ifBlank { entry.title })
                    _messages.tryEmit("খরচ যুক্ত হয়েছে")
                }
                AiEntryType.STOCK_IN -> {
                    val name = entry.itemName.ifBlank { entry.title }
                    val existing = dbState.value.products.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    if (existing != null) {
                        database.incrementProductStock(existing.id, entry.qty)
                    } else {
                        val unitCost = if (entry.qty > 0) entry.amount / entry.qty else entry.amount
                        database.upsertProduct(
                            Product(
                                name = name,
                                purchasePrice = unitCost,
                                sellingPrice = unitCost * 1.2,
                                stockQty = entry.qty
                            )
                        )
                    }
                    _messages.tryEmit("স্টক ইন হয়েছে: $name")
                }
                AiEntryType.SALE -> {
                    val name = entry.itemName.ifBlank { entry.title }
                    val unitPrice = if (entry.qty > 0) entry.amount / entry.qty else entry.amount
                    val matched = dbState.value.products.firstOrNull { it.name.contains(name, ignoreCase = true) }
                    val product = matched ?: Product(
                        id = 0,
                        name = name,
                        purchasePrice = 0.0,
                        sellingPrice = unitPrice,
                        stockQty = 0
                    )
                    val sale = database.recordSale(
                        cartItems = listOf(CartItem(product, entry.qty, unitPrice)),
                        discount = 0.0,
                        paymentMethod = entry.paymentMethod,
                        customerId = null,
                        customerName = entry.personName.ifBlank { "সাধারণ ক্রেতা" },
                        paidAmountInput = if (entry.paymentMethod == PaymentMethod.DUE) 0.0 else entry.amount,
                        note = entry.note
                    )
                    _lastSale.value = sale
                    _messages.tryEmit("AI বিক্রি সম্পন্ন: ${sale.invoiceNo}")
                }
            }
            _aiPreview.value = null
        }
    }

    fun scanMemoPhoto(bitmap: Bitmap) {
        viewModelScope.launch {
            _aiBusy.value = true
            val result = aiClient.parseMemoPhotoOcr(settings.value.geminiApiKey, bitmap)
            _aiBusy.value = false
            result.onSuccess { items ->
                _ocrItems.value = items
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "মেমো OCR ব্যর্থ হয়েছে")
            }
        }
    }

    fun updateOcrItems(items: List<OcrLineItem>) {
        _ocrItems.value = items
    }

    fun clearOcrItems() {
        _ocrItems.value = emptyList()
    }

    fun importSelectedOcrItems(items: List<OcrLineItem>) {
        val chosen = items.filter { it.selected && it.name.isNotBlank() }
        if (chosen.isEmpty()) return
        viewModelScope.launch {
            chosen.forEach { item ->
                val existing = dbState.value.products.firstOrNull {
                    it.name.equals(item.name.trim(), ignoreCase = true)
                }
                if (existing != null) {
                    database.upsertProduct(
                        existing.copy(
                            purchasePrice = if (item.purchasePrice > 0) item.purchasePrice else existing.purchasePrice,
                            sellingPrice = if (item.sellingPrice > 0) item.sellingPrice else existing.sellingPrice,
                            stockQty = existing.stockQty + item.qty
                        )
                    )
                } else {
                    database.upsertProduct(
                        Product(
                            name = item.name.trim(),
                            purchasePrice = item.purchasePrice,
                            sellingPrice = item.sellingPrice,
                            stockQty = item.qty
                        )
                    )
                }
            }
            _ocrItems.value = emptyList()
            _messages.tryEmit("${chosen.size}টি পণ্য স্টকে যুক্ত হয়েছে")
        }
    }

    // Settings, Printer, Backup, Lock
    fun saveShopInfo(name: String, phone: String, address: String) {
        prefs.saveShopInfo(name, phone, address)
        _messages.tryEmit("দোকানের তথ্য সংরক্ষিত হয়েছে")
    }

    fun saveGeminiApiKey(key: String) {
        prefs.saveGeminiApiKey(key)
        _messages.tryEmit(if (key.isBlank()) "Gemini API Key মুছে ফেলা হয়েছে" else "Gemini API Key নিরাপদে সংরক্ষিত হয়েছে")
    }

    fun switchRole(role: UserRole, ownerPinInput: String = ""): Boolean {
        if (role == UserRole.OWNER && settings.value.activeRole == UserRole.STAFF && prefs.hasPin()) {
            if (!prefs.verifyPin(ownerPinInput)) {
                _messages.tryEmit("ভুল পিন! মালিক মোডে যেতে সঠিক পিন দিন।")
                return false
            }
        }
        prefs.setActiveRole(role)
        _messages.tryEmit(if (role == UserRole.OWNER) "মালিক মোড চালু হয়েছে" else "স্টাফ মোড চালু হয়েছে (লাভ/ক্রয়মূল্য লুকানো)")
        return true
    }

    fun configureAppLock(enabled: Boolean, newPin: String? = null) {
        if (!newPin.isNullOrBlank()) {
            prefs.savePin(newPin)
        }
        prefs.setAppLock(enabled)
        _messages.tryEmit(if (enabled) "অ্যাপ লক চালু হয়েছে" else "অ্যাপ লক বন্ধ হয়েছে")
    }

    fun unlockWithPin(pin: String): Boolean {
        val ok = prefs.verifyPin(pin)
        if (ok) _isUnlocked.value = true
        return ok
    }

    fun unlockWithBiometric() {
        _isUnlocked.value = true
    }

    fun lockNow() {
        if (settings.value.appLockEnabled) {
            _isUnlocked.value = false
        }
    }

    fun refreshPairedPrinters() {
        printerManager.listPairedPrinters()
            .onSuccess { _pairedPrinters.value = it }
            .onFailure { _messages.tryEmit(it.message ?: "প্রিন্টার তালিকা পাওয়া যায়নি") }
    }

    fun savePrinter(address: String, name: String, widthMm: Int) {
        prefs.savePrinter(address, name, widthMm)
        _messages.tryEmit("প্রিন্টার সংরক্ষিত: $name")
    }

    fun printSaleThermal(sale: Sale) {
        val s = settings.value
        viewModelScope.launch {
            printerManager.printSale(
                printerAddress = s.printerAddress,
                shopName = s.shopName,
                shopPhone = s.shopPhone,
                sale = sale,
                widthMm = s.printerWidthMm
            ).onSuccess {
                _messages.tryEmit(it)
            }.onFailure {
                _messages.tryEmit(it.message ?: "প্রিন্ট ব্যর্থ হয়েছে")
            }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            backupManager.exportToUri(uri)
                .onSuccess { _messages.tryEmit(it) }
                .onFailure { _messages.tryEmit("ব্যাকআপ ব্যর্থ: ${it.message}") }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            backupManager.importFromUri(uri)
                .onSuccess { _messages.tryEmit(it) }
                .onFailure { _messages.tryEmit("রিস্টোর ব্যর্থ: ${it.message}") }
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            database.loadDemoDataIfEmpty()
            _messages.tryEmit("ডেমো পণ্য, ক্রেতা ও সাবস্ক্রিপশন যোগ হয়েছে")
        }
    }
}
