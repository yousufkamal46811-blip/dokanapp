package com.amardokan.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.amardokan.pro.data.CartItem
import com.amardokan.pro.data.FormatUtils
import com.amardokan.pro.data.PaymentMethod
import com.amardokan.pro.data.PosDatabaseState
import com.amardokan.pro.data.Product
import com.amardokan.pro.data.Sale
import com.amardokan.pro.data.ScannerMode
import com.amardokan.pro.data.UserRole
import com.amardokan.pro.pdf.BanglaPdfMemoGenerator
import com.amardokan.pro.ui.theme.DueCrimson
import com.amardokan.pro.ui.theme.EmeraldPrimary
import com.amardokan.pro.ui.theme.ProfitGreen

@Composable
fun PosScreen(
    dbState: PosDatabaseState,
    cart: List<CartItem>,
    settings: AppSettings,
    lastSale: Sale?,
    onAddToCart: (Product) -> Unit,
    onUpdateCartQty: (Int, Int) -> Unit,
    onClearCart: () -> Unit,
    onOpenScanner: (ScannerMode) -> Unit,
    onCheckout: (Double, PaymentMethod, Long?, String, Double?, String) -> Unit,
    onPrintThermal: (Sale) -> Unit,
    onDismissLastSale: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isOwner = settings.activeRole == UserRole.OWNER
    var searchQuery by remember { mutableStateOf("") }
    var showCheckoutDialog by remember { mutableStateOf(false) }

    val filteredProducts = remember(dbState.products, searchQuery) {
        if (searchQuery.isBlank()) dbState.products
        else dbState.products.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.barcode.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true)
        }
    }

    val cartSubtotal = cart.sumOf { it.lineTotal }
    val cartProfit = cart.sumOf { it.lineProfit }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Search + Barcode Scan bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("পণ্য বা বারকোড খুঁজুন...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("pos_search_input")
            )
            Surface(
                onClick = { onOpenScanner(ScannerMode.SALE) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("pos_scan_button")
            ) {
                Box(
                    modifier = Modifier.size(52.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.QrCodeScanner,
                        contentDescription = "স্ক্যান করে কার্টে যোগ করুন",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (cart.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "কার্ট (${FormatUtils.formatNumber(cart.sumOf { it.qty })} আইটেম)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                TextButton(onClick = onClearCart) {
                                    Text("খালি করুন", color = DueCrimson)
                                }
                            }
                            cart.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            item.product.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${FormatUtils.formatTaka(item.unitPrice)} × ${FormatUtils.formatNumber(item.qty)} = ${FormatUtils.formatTaka(item.lineTotal)}",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    IconButton(
                                        onClick = { onUpdateCartQty(idx, item.qty - 1) },
                                        modifier = Modifier.testTag("cart_dec_$idx")
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "কমান")
                                    }
                                    Text(
                                        FormatUtils.formatNumber(item.qty),
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(
                                        onClick = { onUpdateCartQty(idx, item.qty + 1) },
                                        modifier = Modifier.testTag("cart_inc_$idx")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "বাড়ান")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("পণ্যের তালিকা", style = MaterialTheme.typography.titleMedium)
            }

            if (filteredProducts.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("কোনো পণ্য পাওয়া যায়নি", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "স্ক্যানার দিয়ে বারকোড স্ক্যান করে নতুন পণ্য যোগ করুন বা খাতা ট্যাবে যান।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredProducts, key = { it.id }) { product ->
                    Surface(
                        onClick = { onAddToCart(product) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pos_product_${product.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(product.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "স্টক: ${FormatUtils.formatNumber(product.stockQty)}${if (product.barcode.isNotBlank()) " • ${product.barcode}" else ""}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (product.isLowStock) DueCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    FormatUtils.formatTaka(product.sellingPrice),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EmeraldPrimary
                                )
                                Text(
                                    "+ কার্ট",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        // Bottom Sticky Checkout Summary Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "মোট: ${FormatUtils.formatTaka(cartSubtotal)}",
                        style = MaterialTheme.typography.titleLarge,
                        color = EmeraldPrimary
                    )
                    if (isOwner && cart.isNotEmpty()) {
                        Text(
                            "আনুমানিক লাভ: ${FormatUtils.formatTaka(cartProfit)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ProfitGreen
                        )
                    }
                }
                Button(
                    onClick = { showCheckoutDialog = true },
                    enabled = cart.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("checkout_button")
                ) {
                    Text("বিল করুন", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showCheckoutDialog) {
        CheckoutDialog(
            subtotal = cartSubtotal,
            customers = dbState.customers.map { it.id to it.name },
            onDismiss = { showCheckoutDialog = false },
            onConfirm = { discount, method, custId, custName, paid ->
                showCheckoutDialog = false
                onCheckout(discount, method, custId, custName, paid, "")
            }
        )
    }

    if (lastSale != null) {
        AlertDialog(
            onDismissRequest = onDismissLastSale,
            icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ProfitGreen, modifier = Modifier.size(40.dp)) },
            title = { Text("বিক্রি সফল!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("মেমো নং: ${lastSale.invoiceNo}", fontWeight = FontWeight.Bold)
                    Text("ক্রেতা: ${lastSale.customerName}")
                    Text("সর্বমোট বিল: ${FormatUtils.formatTaka(lastSale.total)}", fontWeight = FontWeight.Bold)
                    Text("পরিশোধ (${lastSale.paymentMethod.labelBn}): ${FormatUtils.formatTaka(lastSale.paidAmount)}")
                    if (lastSale.dueAmount > 0) {
                        Text("বাকি: ${FormatUtils.formatTaka(lastSale.dueAmount)}", color = DueCrimson, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                BanglaPdfMemoGenerator.generateAndShareMemo(
                                    context = context,
                                    shopName = settings.shopName,
                                    shopPhone = settings.shopPhone,
                                    shopAddress = settings.shopAddress,
                                    sale = lastSale
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sale_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF")
                        }
                        OutlinedButton(
                            onClick = { onPrintThermal(lastSale) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sale_print_button")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("প্রিন্ট")
                        }
                    }
                    Button(
                        onClick = {
                            val text = FormatUtils.buildSaleReceiptText(settings.shopName, settings.shopPhone, lastSale)
                            FormatUtils.shareToWhatsApp(context, "", text)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sale_whatsapp_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("হোয়াটসঅ্যাপ রসিদ পাঠান")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissLastSale) { Text("সম্পন্ন") }
            }
        )
    }
}

@Composable
private fun CheckoutDialog(
    subtotal: Double,
    customers: List<Pair<Long, String>>,
    onDismiss: () -> Unit,
    onConfirm: (Double, PaymentMethod, Long?, String, Double?) -> Unit
) {
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var discountStr by remember { mutableStateOf("0") }
    var customerName by remember { mutableStateOf("সাধারণ ক্রেতা") }
    var paidStr by remember { mutableStateOf("") }

    val discount = discountStr.toDoubleOrNull()?.coerceIn(0.0, subtotal) ?: 0.0
    val netTotal = (subtotal - discount).coerceAtLeast(0.0)
    val paidVal = if (paidStr.isBlank()) {
        if (selectedMethod == PaymentMethod.DUE) 0.0 else netTotal
    } else paidStr.toDoubleOrNull()?.coerceIn(0.0, netTotal) ?: 0.0
    val dueVal = (netTotal - paidVal).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("বিল পরিশোধ করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("উপ-মোট: ${FormatUtils.formatTaka(subtotal)}", fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method.labelBn) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text("ক্রেতার নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = discountStr,
                        onValueChange = { discountStr = it },
                        label = { Text("ছাড় (৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = paidStr,
                        onValueChange = { paidStr = it },
                        label = { Text("জমা (৳)") },
                        placeholder = { Text(if (selectedMethod == PaymentMethod.DUE) "0" else netTotal.toInt().toString()) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    "সর্বমোট: ${FormatUtils.formatTaka(netTotal)}  |  বাকি: ${FormatUtils.formatTaka(dueVal)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (dueVal > 0) DueCrimson else ProfitGreen
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val matchedId = customers.firstOrNull { it.second.equals(customerName.trim(), ignoreCase = true) }?.first
                    onConfirm(discount, selectedMethod, matchedId, customerName, paidVal)
                },
                modifier = Modifier.testTag("confirm_checkout_button")
            ) {
                Text("মেমো নিশ্চিত করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}
