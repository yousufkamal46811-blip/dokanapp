package com.amardokan.pro.ui

import android.app.Activity
import android.content.Intent
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amardokan.pro.data.AiEntryType
import com.amardokan.pro.data.AiParsedEntry
import com.amardokan.pro.data.AppSettings
import com.amardokan.pro.data.FormatUtils
import com.amardokan.pro.data.OcrLineItem
import com.amardokan.pro.data.PosDatabaseState
import com.amardokan.pro.data.ScannerMode
import com.amardokan.pro.data.UserRole
import com.amardokan.pro.ui.theme.AmberSecondary
import com.amardokan.pro.ui.theme.DueCrimson
import com.amardokan.pro.ui.theme.DueCrimsonBg
import com.amardokan.pro.ui.theme.EmeraldPrimary
import com.amardokan.pro.ui.theme.ExpenseAmber
import com.amardokan.pro.ui.theme.ExpenseAmberBg
import com.amardokan.pro.ui.theme.ProfitGreen
import com.amardokan.pro.ui.theme.ProfitGreenBg
import com.amardokan.pro.ui.theme.TealTertiary

@Composable
fun HomeScreen(
    dbState: PosDatabaseState,
    settings: AppSettings,
    aiBusy: Boolean,
    aiPreview: AiParsedEntry?,
    ocrItems: List<OcrLineItem>,
    onNavigate: (AppScreen) -> Unit,
    onOpenScanner: (ScannerMode) -> Unit,
    onParseAiText: (String) -> Unit,
    onConfirmAiEntry: (AiParsedEntry) -> Unit,
    onDismissAiPreview: () -> Unit,
    onMemoPhotoSelected: (android.graphics.Bitmap) -> Unit,
    onUpdateOcrItems: (List<OcrLineItem>) -> Unit,
    onImportOcrItems: (List<OcrLineItem>) -> Unit,
    onDismissOcr: () -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val summary = dbState.dashboard
    val isOwner = settings.activeRole == UserRole.OWNER
    var showAiDialog by remember { mutableStateOf(false) }
    var aiInputText by remember { mutableStateOf("") }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                aiInputText = spoken
                showAiDialog = true
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bitmap = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, _, _ ->
                        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            } catch (_: Exception) {
                null
            }
            if (bitmap != null) {
                onMemoPhotoSelected(bitmap)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Header Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF065035), EmeraldPrimary, Color(0xFF0D8359))
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.shopName,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isOwner) "মালিক ড্যাশবোর্ড • অফলাইন সুরক্ষিত" else "স্টাফ মোড • লাভ ও ক্রয়মূল্য লুকানো",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFD1FAE5)
                            )
                        }
                        Row {
                            if (settings.appLockEnabled) {
                                IconButton(
                                    onClick = onLockNow,
                                    modifier = Modifier.testTag("lock_now_button")
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = "অ্যাপ লক", tint = Color.White)
                                }
                            }
                            IconButton(
                                onClick = { onNavigate(AppScreen.SETTINGS) },
                                modifier = Modifier.testTag("header_settings_button")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = "সেটিংস", tint = Color.White)
                            }
                        }
                    }

                    // Primary Sales Metric Highlight
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "আজকের বিক্রি (${FormatUtils.formatNumber(summary.todayInvoiceCount)} মেমো)",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFD1FAE5)
                            )
                            Text(
                                text = FormatUtils.formatTaka(summary.todaySales),
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Button(
                            onClick = { onOpenScanner(ScannerMode.SALE) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberSecondary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("hero_scan_button")
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("স্ক্যান", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // KPI Grid — 2x2 + 1 alert row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardMetricCard(
                        title = "আজকের লাভ",
                        value = if (isOwner) FormatUtils.formatTaka(summary.todayProfit) else "•••••",
                        icon = Icons.Default.TrendingUp,
                        accent = ProfitGreen,
                        badgeBg = ProfitGreenBg,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.POS) }
                    )
                    DashboardMetricCard(
                        title = "মোট বাকি",
                        value = FormatUtils.formatTaka(summary.totalDue),
                        icon = Icons.Default.Wallet,
                        accent = DueCrimson,
                        badgeBg = DueCrimsonBg,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.LEDGER) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardMetricCard(
                        title = "আজকের খরচ",
                        value = FormatUtils.formatTaka(summary.todayExpenses),
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        accent = ExpenseAmber,
                        badgeBg = ExpenseAmberBg,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.LEDGER) }
                    )
                    DashboardMetricCard(
                        title = "আসন্ন রিনিউয়াল",
                        value = "${FormatUtils.formatNumber(summary.upcomingRenewals)} টি",
                        icon = Icons.Default.NotificationsActive,
                        accent = TealTertiary,
                        badgeBg = Color(0xFFCFFAFE),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.SUBSCRIPTIONS) }
                    )
                }
            }
        }

        // Low Stock Alert Banner
        if (summary.lowStockCount > 0) {
            item {
                Card(
                    onClick = { onNavigate(AppScreen.LEDGER) },
                    colors = CardDefaults.cardColors(containerColor = ExpenseAmberBg),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("low_stock_alert_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(ExpenseAmber.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = ExpenseAmber)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "কম স্টক অ্যালার্ট (${FormatUtils.formatNumber(summary.lowStockCount)}টি পণ্য)",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFF7C2D12)
                            )
                            Text(
                                text = "স্টক ইন স্ক্যানার দিয়ে দ্রুত পুনরায় যোগ করুন",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF9A3412)
                            )
                        }
                        TextButton(onClick = { onOpenScanner(ScannerMode.STOCK_IN) }) {
                            Text("স্টক ইন", color = ExpenseAmber, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Quick Action Grid
        item {
            Text(
                text = "দ্রুত কাজ",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    label = "নতুন বিক্রি",
                    icon = Icons.Default.PointOfSale,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_pos_tile"),
                    onClick = { onNavigate(AppScreen.POS) }
                )
                QuickActionTile(
                    label = "স্টক স্ক্যান",
                    icon = Icons.Default.AddBox,
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_stock_scan_tile"),
                    onClick = { onOpenScanner(ScannerMode.STOCK_IN) }
                )
                QuickActionTile(
                    label = "পণ্য ও খাতা",
                    icon = Icons.Default.Inventory2,
                    container = MaterialTheme.colorScheme.tertiaryContainer,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_inventory_tile"),
                    onClick = { onNavigate(AppScreen.LEDGER) }
                )
            }
        }

        // Gemini AI Assistant Section (Optional User Key)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI স্মার্ট এন্ট্রি ও মেমো OCR", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (settings.geminiApiKey.isNotBlank())
                                    "Gemini 2.5 Flash সক্রিয়"
                                else
                                    "ঐচ্ছিক — সেটিংস থেকে API Key দিলে চালু হবে",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (settings.geminiApiKey.isNotBlank()) ProfitGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showAiDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_voice_entry_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ভয়েস/টেক্সট এন্ট্রি", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_memo_ocr_button")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("মেমো ছবি OCR", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    AnimatedVisibility(visible = aiBusy) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("AI বিশ্লেষণ করছে...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // Recent Sales List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("সাম্প্রতিক বিক্রি", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { onNavigate(AppScreen.POS) }) {
                    Text("সব দেখুন")
                }
            }
        }

        if (dbState.sales.isEmpty()) {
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
                        Icon(
                            Icons.Default.PointOfSale,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text("এখনো কোনো বিক্রি রেকর্ড হয়নি", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "নতুন বিক্রি করতে POS ট্যাব বা স্ক্যানার ব্যবহার করুন।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(dbState.sales.take(6), key = { it.id }) { sale ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sale.customerName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${sale.invoiceNo} • ${FormatUtils.formatDateTime(sale.timestamp)} • ${sale.paymentMethod.labelBn}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                FormatUtils.formatTaka(sale.total),
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldPrimary
                            )
                            if (sale.dueAmount > 0) {
                                Text(
                                    "বাকি ${FormatUtils.formatTaka(sale.dueAmount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DueCrimson
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    // AI Voice/Text Dialog
    if (showAiDialog) {
        AlertDialog(
            onDismissRequest = { showAiDialog = false },
            title = { Text("AI বাংলা ভয়েস/টেক্সট এন্ট্রি") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (settings.geminiApiKey.isBlank())
                            "সতর্কতা: সেটিংসে Gemini API Key দেওয়া হয়নি। আগে সেটিংস থেকে আপনার কী যোগ করুন।"
                        else
                            "উদাহরণ: \"রহিমের নামে ৫০০ টাকা বাকি লেখো\" অথবা \"২টা চার্জার ৭০০ টাকা ক্যাশ বিক্রি\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (settings.geminiApiKey.isBlank()) DueCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = aiInputText,
                        onValueChange = { aiInputText = it },
                        label = { Text("হিসাব লিখুন বা বলুন") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_statement_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "আপনার হিসাবটি বাংলায় বলুন")
                            }
                            try {
                                voiceLauncher.launch(intent)
                            } catch (_: Exception) {
                                // Speech recognizer unavailable on device
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("বাংলায় মুখে বলুন")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAiDialog = false
                        onParseAiText(aiInputText)
                    },
                    enabled = aiInputText.isNotBlank() && settings.geminiApiKey.isNotBlank(),
                    modifier = Modifier.testTag("ai_parse_submit_button")
                ) {
                    Text("বিশ্লেষণ করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiDialog = false }) { Text("বাতিল") }
            }
        )
    }

    // AI Structured Preview Confirmation Dialog
    if (aiPreview != null) {
        val typeLabel = when (aiPreview.type) {
            AiEntryType.SALE -> "বিক্রি (Sale)"
            AiEntryType.DUE -> "বাকি (Due)"
            AiEntryType.COLLECT -> "বাকি আদায়"
            AiEntryType.EXPENSE -> "খরচ (Expense)"
            AiEntryType.STOCK_IN -> "স্টক ইন"
        }
        AlertDialog(
            onDismissRequest = onDismissAiPreview,
            title = { Text("AI এন্ট্রি যাচাই করুন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ধরন: $typeLabel", fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    Text("শিরোনাম: ${aiPreview.title}")
                    if (aiPreview.personName.isNotBlank()) Text("নাম: ${aiPreview.personName}")
                    if (aiPreview.itemName.isNotBlank()) Text("পণ্য: ${aiPreview.itemName} (×${FormatUtils.formatNumber(aiPreview.qty)})")
                    Text("পরিমাণ: ${FormatUtils.formatTaka(aiPreview.amount)}", fontWeight = FontWeight.Bold)
                    Text("পেমেন্ট: ${aiPreview.paymentMethod.labelBn}")
                    if (aiPreview.category.isNotBlank()) Text("ক্যাটাগরি: ${aiPreview.category}")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        aiInputText = ""
                        onConfirmAiEntry(aiPreview)
                    },
                    modifier = Modifier.testTag("ai_confirm_save_button")
                ) {
                    Text("হিসাবে সেভ করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAiPreview) { Text("বাতিল") }
            }
        )
    }

    // OCR Editable Line Items Dialog
    if (ocrItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = onDismissOcr,
            title = { Text("মেমো OCR ফলাফল (${FormatUtils.formatNumber(ocrItems.size)}টি)") },
            text = {
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ocrItems.indices.toList()) { idx ->
                        val item = ocrItems[idx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = item.selected,
                                onCheckedChange = { checked ->
                                    val copy = ocrItems.toMutableList()
                                    copy[idx] = item.copy(selected = checked)
                                    onUpdateOcrItems(copy)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "পরিমাণ: ${FormatUtils.formatNumber(item.qty)} • কেনা: ${FormatUtils.formatTaka(item.purchasePrice)}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onImportOcrItems(ocrItems) }) {
                    Text("স্টকে যোগ করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissOcr) { Text("বন্ধ করুন") }
            }
        )
    }
}

@Composable
private fun DashboardMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    badgeBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    container: Color,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
