package com.amardokan.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amardokan.pro.data.AppSettings
import com.amardokan.pro.data.Customer
import com.amardokan.pro.data.FormatUtils
import com.amardokan.pro.data.PosDatabaseState
import com.amardokan.pro.data.Product
import com.amardokan.pro.data.ScannerMode
import com.amardokan.pro.data.Supplier
import com.amardokan.pro.data.UserRole
import com.amardokan.pro.ui.theme.DueCrimson
import com.amardokan.pro.ui.theme.EmeraldPrimary
import com.amardokan.pro.ui.theme.ExpenseAmber
import com.amardokan.pro.ui.theme.JetBrainsMonoFamily
import com.amardokan.pro.ui.theme.ProfitGreen

@Composable
fun LedgerAndInventoryScreen(
    dbState: PosDatabaseState,
    settings: AppSettings,
    onOpenScanner: (ScannerMode) -> Unit,
    onSaveProduct: (Product) -> Unit,
    onAdjustStock: (Long, Int) -> Unit,
    onDeleteProduct: (Long) -> Unit,
    onSaveCustomer: (Customer) -> Unit,
    onRecordDueOrCollect: (Long, String, Double, String) -> Unit,
    onDeleteCustomer: (Long) -> Unit,
    onSaveSupplier: (Supplier) -> Unit,
    onPaySupplier: (Long, Double) -> Unit,
    onDeleteSupplier: (Long) -> Unit,
    onAddExpense: (String, Double, String) -> Unit,
    onDeleteExpense: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isOwner = settings.activeRole == UserRole.OWNER
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("বাকি খাতা", "স্টক/IMEI", "সাপ্লায়ার", "খরচ")

    var showAddProduct by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showAddCustomer by remember { mutableStateOf(false) }
    var dueActionTarget by remember { mutableStateOf<Pair<Customer, String>?>(null) }
    var showAddSupplier by remember { mutableStateOf(false) }
    var paySupplierTarget by remember { mutableStateOf<Supplier?>(null) }
    var showAddExpense by remember { mutableStateOf(false) }
    var stockQuery by remember { mutableStateOf("") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (selectedTab) {
                        0 -> showAddCustomer = true
                        1 -> {
                            editingProduct = null
                            showAddProduct = true
                        }
                        2 -> showAddSupplier = true
                        else -> showAddExpense = true
                    }
                },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("ledger_add_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "নতুন যোগ করুন")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier.testTag("ledger_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                // TAB 0: বাকি খাতা (Customer Due Ledger)
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("মোট বকেয়া পাওনা", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        FormatUtils.formatTaka(dbState.dashboard.totalDue),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = DueCrimson
                                    )
                                }
                            }
                        }

                        if (dbState.customers.isEmpty()) {
                            item { EmptyHint("কোনো ক্রেতার বাকি খাতা নেই", "+ বাটনে চাপ দিয়ে নতুন ক্রেতা যোগ করুন।") }
                        } else {
                            items(dbState.customers, key = { it.id }) { cust ->
                                val history = dbState.dueTransactions.filter { it.customerId == cust.id }.take(2)
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(cust.name, style = MaterialTheme.typography.titleMedium)
                                                if (cust.phone.isNotBlank()) {
                                                    Text(cust.phone, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            Text(
                                                FormatUtils.formatTaka(cust.dueBalance),
                                                style = MaterialTheme.typography.titleLarge,
                                                color = if (cust.dueBalance > 0) DueCrimson else ProfitGreen
                                            )
                                        }
                                        if (history.isNotEmpty()) {
                                            history.forEach { tx ->
                                                Text(
                                                    "${if (tx.type == "DUE") "বাকি" else "আদায়"} ${FormatUtils.formatTaka(tx.amount)} • ${FormatUtils.formatDate(tx.timestamp)}${if (tx.note.isNotBlank()) " (${tx.note})" else ""}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = { dueActionTarget = cust to "DUE" },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("+ বাকি") }
                                            Button(
                                                onClick = { dueActionTarget = cust to "COLLECT" },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("আদায়") }
                                            IconButton(onClick = { FormatUtils.dialPhone(context, cust.phone) }) {
                                                Icon(Icons.Default.Call, contentDescription = "কল করুন", tint = EmeraldPrimary)
                                            }
                                            IconButton(
                                                onClick = {
                                                    val msg = "আসসালামু আলাইকুম ${cust.name}, ${settings.shopName}-এ আপনার বর্তমান বাকি ${FormatUtils.formatTaka(cust.dueBalance)}। অনুগ্রহ করে সুবিধামতো পরিশোধ করুন। ধন্যবাদ।"
                                                    FormatUtils.shareToWhatsApp(context, cust.phone, msg)
                                                }
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = "WhatsApp রিমাইন্ডার", tint = ProfitGreen)
                                            }
                                            IconButton(onClick = { onDeleteCustomer(cust.id) }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "মুছুন", tint = DueCrimson)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                // TAB 1: স্টক/IMEI (Inventory)
                1 -> {
                    val filtered = remember(dbState.products, stockQuery) {
                        if (stockQuery.isBlank()) dbState.products
                        else dbState.products.filter {
                            it.name.contains(stockQuery, ignoreCase = true) ||
                                it.barcode.contains(stockQuery, ignoreCase = true) ||
                                it.imeiSerial.contains(stockQuery, ignoreCase = true)
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = stockQuery,
                                    onValueChange = { stockQuery = it },
                                    placeholder = { Text("পণ্য, বারকোড বা IMEI খুঁজুন...") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    onClick = { onOpenScanner(ScannerMode.STOCK_IN) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.secondary
                                ) {
                                    Icon(
                                        Icons.Default.QrCodeScanner,
                                        contentDescription = "স্টক ইন স্ক্যান",
                                        tint = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }

                        if (filtered.isEmpty()) {
                            item { EmptyHint("স্টকে কোনো পণ্য নেই", "স্ক্যান বা + বাটনে চাপ দিয়ে পণ্য যোগ করুন।") }
                        } else {
                            items(filtered, key = { it.id }) { prod ->
                                Card(
                                    onClick = {
                                        editingProduct = prod
                                        showAddProduct = true
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(prod.name, style = MaterialTheme.typography.titleMedium)
                                                if (prod.barcode.isNotBlank()) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(prod.barcode, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                                if (prod.imeiSerial.isNotBlank()) {
                                                    Text(
                                                        "IMEI/SN: ${prod.imeiSerial}",
                                                        fontFamily = JetBrainsMonoFamily,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (prod.isLowStock) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    "স্টক: ${FormatUtils.formatNumber(prod.stockQty)}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (prod.isLowStock) DueCrimson else EmeraldPrimary,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                if (isOwner)
                                                    "ক্রয়: ${FormatUtils.formatTaka(prod.purchasePrice)}  •  বিক্রয়: ${FormatUtils.formatTaka(prod.sellingPrice)}"
                                                else
                                                    "বিক্রয়মূল্য: ${FormatUtils.formatTaka(prod.sellingPrice)}",
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = { onAdjustStock(prod.id, -1) }) {
                                                    Icon(Icons.Default.Remove, contentDescription = "স্টক কমান")
                                                }
                                                IconButton(onClick = { onAdjustStock(prod.id, 1) }) {
                                                    Icon(Icons.Default.Add, contentDescription = "স্টক বাড়ান")
                                                }
                                                IconButton(onClick = { onDeleteProduct(prod.id) }) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = "মুছুন", tint = DueCrimson)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                // TAB 2: সাপ্লায়ার
                2 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (dbState.suppliers.isEmpty()) {
                            item { EmptyHint("কোনো সাপ্লায়ার নেই", "+ বাটনে চাপ দিয়ে পাইকারি সাপ্লায়ার যোগ করুন।") }
                        } else {
                            items(dbState.suppliers, key = { it.id }) { sup ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(sup.name, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "${sup.company}${if (sup.phone.isNotBlank()) " • ${sup.phone}" else ""}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                FormatUtils.formatTaka(sup.payableBalance),
                                                style = MaterialTheme.typography.titleLarge,
                                                color = ExpenseAmber
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { paySupplierTarget = sup }) { Text("পেমেন্ট দিন") }
                                            IconButton(onClick = { FormatUtils.dialPhone(context, sup.phone) }) {
                                                Icon(Icons.Default.Call, contentDescription = "কল", tint = EmeraldPrimary)
                                            }
                                            IconButton(onClick = { onDeleteSupplier(sup.id) }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "মুছুন", tint = DueCrimson)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }

                // TAB 3: দৈনিক খরচ
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("আজকের মোট খরচ", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        FormatUtils.formatTaka(dbState.dashboard.todayExpenses),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = ExpenseAmber
                                    )
                                }
                            }
                        }

                        if (dbState.expenses.isEmpty()) {
                            item { EmptyHint("কোনো খরচ লেখা হয়নি", "+ বাটনে চাপ দিয়ে দৈনিক খরচ লিখুন।") }
                        } else {
                            items(dbState.expenses, key = { it.id }) { exp ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(exp.category, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${FormatUtils.formatDateTime(exp.timestamp)}${if (exp.note.isNotBlank()) " • ${exp.note}" else ""}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            FormatUtils.formatTaka(exp.amount),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = ExpenseAmber
                                        )
                                        IconButton(onClick = { onDeleteExpense(exp.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "মুছুন", tint = DueCrimson)
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }
            }
        }
    }

    // Dialogs
    if (showAddProduct) {
        ProductEditorDialog(
            initial = editingProduct,
            onDismiss = { showAddProduct = false },
            onSave = {
                showAddProduct = false
                onSaveProduct(it)
            }
        )
    }

    if (showAddCustomer) {
        AddCustomerDialog(
            onDismiss = { showAddCustomer = false },
            onSave = {
                showAddCustomer = false
                onSaveCustomer(it)
            }
        )
    }

    dueActionTarget?.let { (cust, type) ->
        AmountNoteDialog(
            title = if (type == "DUE") "${cust.name} — নতুন বাকি" else "${cust.name} — বাকি আদায়",
            onDismiss = { dueActionTarget = null },
            onConfirm = { amount, note ->
                dueActionTarget = null
                onRecordDueOrCollect(cust.id, type, amount, note)
            }
        )
    }

    if (showAddSupplier) {
        AddSupplierDialog(
            onDismiss = { showAddSupplier = false },
            onSave = {
                showAddSupplier = false
                onSaveSupplier(it)
            }
        )
    }

    paySupplierTarget?.let { sup ->
        AmountNoteDialog(
            title = "${sup.name} — পেমেন্ট দিন",
            onDismiss = { paySupplierTarget = null },
            onConfirm = { amount, _ ->
                paySupplierTarget = null
                onPaySupplier(sup.id, amount)
            }
        )
    }

    if (showAddExpense) {
        AddExpenseDialog(
            onDismiss = { showAddExpense = false },
            onSave = { cat, amt, note ->
                showAddExpense = false
                onAddExpense(cat, amt, note)
            }
        )
    }
}

@Composable
private fun EmptyHint(title: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProductEditorDialog(
    initial: Product?,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var barcode by remember { mutableStateOf(initial?.barcode ?: "") }
    var imei by remember { mutableStateOf(initial?.imeiSerial ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "সাধারণ") }
    var purchase by remember { mutableStateOf(initial?.purchasePrice?.takeIf { it > 0 }?.toString() ?: "") }
    var selling by remember { mutableStateOf(initial?.sellingPrice?.takeIf { it > 0 }?.toString() ?: "") }
    var stock by remember { mutableStateOf(initial?.stockQty?.toString() ?: "0") }
    var threshold by remember { mutableStateOf(initial?.lowStockThreshold?.toString() ?: "5") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "নতুন পণ্য যোগ করুন" else "পণ্য আপডেট করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("পণ্যের নাম *") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text("বারকোড/QR") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("ক্যাটাগরি") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = imei, onValueChange = { imei = it }, label = { Text("IMEI / সিরিয়াল নম্বর") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = purchase, onValueChange = { purchase = it }, label = { Text("ক্রয়মূল্য") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = selling, onValueChange = { selling = it }, label = { Text("বিক্রয়মূল্য *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = stock, onValueChange = { stock = it }, label = { Text("স্টক") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = threshold, onValueChange = { threshold = it }, label = { Text("অ্যালার্ট সীমা") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        Product(
                            id = initial?.id ?: 0,
                            name = name,
                            barcode = barcode,
                            category = category,
                            imeiSerial = imei,
                            purchasePrice = purchase.toDoubleOrNull() ?: 0.0,
                            sellingPrice = selling.toDoubleOrNull() ?: 0.0,
                            stockQty = stock.toIntOrNull() ?: 0,
                            lowStockThreshold = threshold.toIntOrNull() ?: 5
                        )
                    )
                },
                enabled = name.isNotBlank() && (selling.toDoubleOrNull() ?: 0.0) >= 0
            ) { Text("সেভ করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun AddCustomerDialog(onDismiss: () -> Unit, onSave: (Customer) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("0") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন ক্রেতা যোগ করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("ক্রেতার নাম *") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("মোবাইল নম্বর") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                OutlinedTextField(value = due, onValueChange = { due = it }, label = { Text("পূর্বের বাকি (৳)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(Customer(name = name, phone = phone, dueBalance = due.toDoubleOrNull() ?: 0.0)) },
                enabled = name.isNotBlank()
            ) { Text("সেভ করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun AddSupplierDialog(onDismiss: () -> Unit, onSave: (Supplier) -> Unit) {
    var name by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var balance by remember { mutableStateOf("0") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন সাপ্লায়ার") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("নাম *") }, singleLine = true)
                OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("প্রতিষ্ঠান/ঠিকানা") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("ফোন নম্বর") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                OutlinedTextField(value = balance, onValueChange = { balance = it }, label = { Text("দেনা পরিমাণ (৳)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(Supplier(name = name, company = company, phone = phone, payableBalance = balance.toDoubleOrNull() ?: 0.0)) },
                enabled = name.isNotBlank()
            ) { Text("সেভ করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun AddExpenseDialog(onDismiss: () -> Unit, onSave: (String, Double, String) -> Unit) {
    val cats = listOf("ভাড়া", "বিদ্যুৎ", "চা-নাস্তা", "বেতন", "যাতায়াত", "অন্যান্য")
    var selectedCat by remember { mutableStateOf(cats.first()) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন খরচ লিখুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cats.take(3).forEach { cat ->
                        FilterChip(selected = selectedCat == cat, onClick = { selectedCat = cat }, label = { Text(cat) })
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cats.drop(3).forEach { cat ->
                        FilterChip(selected = selectedCat == cat, onClick = { selectedCat = cat }, label = { Text(cat) })
                    }
                }
                OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("টাকার পরিমাণ *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("বিবরণ/নোট") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedCat, amount.toDoubleOrNull() ?: 0.0, note) },
                enabled = (amount.toDoubleOrNull() ?: 0.0) > 0
            ) { Text("সেভ করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}

@Composable
private fun AmountNoteDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("পরিমাণ (৳) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("মন্তব্য") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(amount.toDoubleOrNull() ?: 0.0, note) },
                enabled = (amount.toDoubleOrNull() ?: 0.0) > 0
            ) { Text("নিশ্চিত করুন") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}
