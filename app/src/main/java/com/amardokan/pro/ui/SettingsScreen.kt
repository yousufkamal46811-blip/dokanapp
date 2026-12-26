package com.amardokan.pro.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Dataset
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.amardokan.pro.data.AppSettings
import com.amardokan.pro.data.UserRole
import com.amardokan.pro.printer.PairedPrinter
import com.amardokan.pro.ui.theme.EmeraldPrimary

@Composable
fun SettingsScreen(
    settings: AppSettings,
    hasPin: Boolean,
    pairedPrinters: List<PairedPrinter>,
    onSaveShopInfo: (String, String, String) -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onSwitchRole: (UserRole, String) -> Boolean,
    onConfigureAppLock: (Boolean, String?) -> Unit,
    onRefreshPrinters: () -> Unit,
    onSavePrinter: (String, String, Int) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onLoadDemoData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var shopName by remember(settings.shopName) { mutableStateOf(settings.shopName) }
    var shopPhone by remember(settings.shopPhone) { mutableStateOf(settings.shopPhone) }
    var shopAddress by remember(settings.shopAddress) { mutableStateOf(settings.shopAddress) }
    var geminiKey by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showOwnerVerifyDialog by remember { mutableStateOf(false) }
    var selectedWidth by remember(settings.printerWidthMm) { mutableStateOf(settings.printerWidthMm) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onRefreshPrinters()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackup(uri)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("সেটিংস ও নিরাপত্তা", style = MaterialTheme.typography.headlineMedium)
        }

        // Shop Info
        item {
            SettingsCard(title = "দোকানের তথ্য", icon = Icons.Default.Store) {
                OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("দোকানের নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = shopPhone, onValueChange = { shopPhone = it }, label = { Text("ফোন নম্বর") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = shopAddress, onValueChange = { shopAddress = it }, label = { Text("ঠিকানা") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { onSaveShopInfo(shopName, shopPhone, shopAddress) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("তথ্য সংরক্ষণ করুন") }
            }
        }

        // Role Switch (Owner vs Staff)
        item {
            SettingsCard(title = "ব্যবহারকারীর রোল (Owner / Staff)", icon = Icons.Default.Person) {
                Text(
                    "স্টাফ মোডে ক্রয়মূল্য ও নিট লাভ গোপন থাকবে।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.activeRole == UserRole.OWNER,
                        onClick = {
                            if (settings.activeRole == UserRole.STAFF && hasPin) {
                                showOwnerVerifyDialog = true
                            } else {
                                onSwitchRole(UserRole.OWNER, "")
                            }
                        },
                        label = { Text(UserRole.OWNER.labelBn) },
                        modifier = Modifier.testTag("role_owner_chip")
                    )
                    FilterChip(
                        selected = settings.activeRole == UserRole.STAFF,
                        onClick = { onSwitchRole(UserRole.STAFF, "") },
                        label = { Text(UserRole.STAFF.labelBn) },
                        modifier = Modifier.testTag("role_staff_chip")
                    )
                }
            }
        }

        // Biometric / PIN App Lock
        item {
            SettingsCard(title = "অ্যাপ লক (বায়োমেট্রিক / PIN)", icon = Icons.Default.Lock) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("অ্যাপ লক সক্রিয় রাখুন", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = settings.appLockEnabled,
                        onCheckedChange = { enable ->
                            if (enable && !hasPin) {
                                showPinDialog = true
                            } else {
                                onConfigureAppLock(enable, null)
                            }
                        }
                    )
                }
                OutlinedButton(
                    onClick = { showPinDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (hasPin) "নতুন PIN পরিবর্তন করুন" else "৪ সংখ্যার PIN সেট করুন")
                }
            }
        }

        // Optional Gemini API Key (Encrypted locally)
        item {
            SettingsCard(title = "Gemini AI API Key (ঐচ্ছিক)", icon = Icons.Default.AutoAwesome) {
                Text(
                    "আপনার নিজের কী এখানে দিলে তা Android Keystore-এ এনক্রিপ্টেড অবস্থায় শুধু এই ফোনেই সংরক্ষিত থাকবে। ফাঁকা থাকলে AI ভয়েস/OCR বন্ধ থাকবে।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = { geminiKey = it },
                    label = { Text("Gemini API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_gemini_key_input")
                )
                Button(
                    onClick = { onSaveGeminiKey(geminiKey) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_save_gemini_key_button")
                ) { Text("কী সংরক্ষণ করুন") }
            }
        }

        // Bluetooth Thermal Printer
        item {
            SettingsCard(title = "ব্লুটুথ থার্মাল প্রিন্টার (ESC/POS)", icon = Icons.Default.Print) {
                Text(
                    if (settings.printerName.isNotBlank())
                        "নির্বাচিত: ${settings.printerName} (${settings.printerWidthMm}mm)"
                    else
                        "কোনো প্রিন্টার নির্বাচিত নেই",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = EmeraldPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedWidth == 58,
                        onClick = {
                            selectedWidth = 58
                            if (settings.printerAddress.isNotBlank()) {
                                onSavePrinter(settings.printerAddress, settings.printerName, 58)
                            }
                        },
                        label = { Text("58mm রোল") }
                    )
                    FilterChip(
                        selected = selectedWidth == 80,
                        onClick = {
                            selectedWidth = 80
                            if (settings.printerAddress.isNotBlank()) {
                                onSavePrinter(settings.printerAddress, settings.printerName, 80)
                            }
                        },
                        label = { Text("80mm রোল") }
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            onRefreshPrinters()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Bluetooth, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("পেয়ার্ড প্রিন্টার খুঁজুন")
                }
                pairedPrinters.forEach { dev ->
                    OutlinedButton(
                        onClick = { onSavePrinter(dev.address, dev.name, selectedWidth) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${dev.name} (${dev.address})")
                    }
                }
            }
        }

        // Backup & Restore + Optional Demo Data
        item {
            SettingsCard(title = "লোকাল ব্যাকআপ ও ডেটা", icon = Icons.Default.Backup) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { exportLauncher.launch("amar_dokan_backup.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("ব্যাকআপ")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("রিস্টোর")
                    }
                }
                OutlinedButton(
                    onClick = onLoadDemoData,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("load_demo_data_button")
                ) {
                    Icon(Icons.Default.Dataset, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("নমুনা/ডেমো ডেটা যোগ করুন")
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("৪ সংখ্যার PIN সেট করুন") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6) pin = it },
                    label = { Text("নতুন PIN (কমপক্ষে ৪ সংখ্যা)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPinDialog = false
                        onConfigureAppLock(true, pin)
                    },
                    enabled = pin.length >= 4
                ) { Text("সেভ করুন") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("বাতিল") } }
        )
    }

    if (showOwnerVerifyDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showOwnerVerifyDialog = false },
            title = { Text("মালিক PIN যাচাই করুন") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text("PIN দিন") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onSwitchRole(UserRole.OWNER, pin)) {
                            showOwnerVerifyDialog = false
                        }
                    }
                ) { Text("নিশ্চিত করুন") }
            },
            dismissButton = { TextButton(onClick = { showOwnerVerifyDialog = false }) { Text("বাতিল") } }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = EmeraldPrimary)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}
