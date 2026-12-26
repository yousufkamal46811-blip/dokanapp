package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amardokan.pro.data.ScannerMode
import com.amardokan.pro.ui.AppLockScreen
import com.amardokan.pro.ui.AppScreen
import com.amardokan.pro.ui.HomeScreen
import com.amardokan.pro.ui.LedgerAndInventoryScreen
import com.amardokan.pro.ui.PosScreen
import com.amardokan.pro.ui.PosViewModel
import com.amardokan.pro.ui.ScannerScreen
import com.amardokan.pro.ui.SettingsScreen
import com.amardokan.pro.ui.SubscriptionsScreen
import com.amardokan.pro.ui.theme.AmarDokanTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AmarDokanTheme {
                val vm: PosViewModel = viewModel()
                val dbState by vm.dbState.collectAsStateWithLifecycle()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val currentScreen by vm.currentScreen.collectAsStateWithLifecycle()
                val cart by vm.cart.collectAsStateWithLifecycle()
                val lastSale by vm.lastSale.collectAsStateWithLifecycle()
                val scannerMode by vm.scannerMode.collectAsStateWithLifecycle()
                val totalScanCount by vm.totalScanCount.collectAsStateWithLifecycle()
                val perItemCounts by vm.perItemScanCounts.collectAsStateWithLifecycle()
                val lastScannedCode by vm.lastScannedCode.collectAsStateWithLifecycle()
                val lastScannedName by vm.lastScannedName.collectAsStateWithLifecycle()
                val unknownCode by vm.unknownScannedCode.collectAsStateWithLifecycle()
                val aiBusy by vm.aiBusy.collectAsStateWithLifecycle()
                val aiPreview by vm.aiPreview.collectAsStateWithLifecycle()
                val ocrItems by vm.ocrItems.collectAsStateWithLifecycle()
                val isUnlocked by vm.isUnlocked.collectAsStateWithLifecycle()
                val pairedPrinters by vm.pairedPrinters.collectAsStateWithLifecycle()

                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    vm.messages.collect { msg ->
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                if (!isUnlocked && settings.appLockEnabled) {
                    AppLockScreen(
                        shopName = settings.shopName,
                        onUnlockWithPin = vm::unlockWithPin,
                        onUnlockWithBiometric = vm::unlockWithBiometric
                    )
                } else if (currentScreen == AppScreen.SCANNER) {
                    ScannerScreen(
                        mode = scannerMode,
                        totalScanCount = totalScanCount,
                        perItemCounts = perItemCounts,
                        lastScannedCode = lastScannedCode,
                        lastScannedName = lastScannedName,
                        unknownCode = unknownCode,
                        onModeChange = vm::setScannerMode,
                        onBarcodeDetected = vm::handleBarcodeScanned,
                        onResetCounts = vm::resetScanCounts,
                        onAddNewProduct = vm::addProductFromScan,
                        onDismissUnknown = vm::dismissUnknownBarcode,
                        onBack = { vm.navigate(AppScreen.HOME) }
                    )
                } else {
                    if (currentScreen != AppScreen.HOME) {
                        BackHandler { vm.navigate(AppScreen.HOME) }
                    }
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                NavigationBarItem(
                                    selected = currentScreen == AppScreen.HOME,
                                    onClick = { vm.navigate(AppScreen.HOME) },
                                    icon = { Icon(Icons.Default.Home, contentDescription = "হোম") },
                                    label = { Text("হোম", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("nav_home")
                                )
                                NavigationBarItem(
                                    selected = currentScreen == AppScreen.POS,
                                    onClick = { vm.navigate(AppScreen.POS) },
                                    icon = { Icon(Icons.Default.PointOfSale, contentDescription = "POS") },
                                    label = { Text("বিক্রি", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("nav_pos")
                                )
                                NavigationBarItem(
                                    selected = false,
                                    onClick = { vm.openScanner(ScannerMode.SALE) },
                                    icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = "স্ক্যানার") },
                                    label = { Text("স্ক্যান", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("nav_scan")
                                )
                                NavigationBarItem(
                                    selected = currentScreen == AppScreen.LEDGER,
                                    onClick = { vm.navigate(AppScreen.LEDGER) },
                                    icon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = "খাতা") },
                                    label = { Text("খাতা", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("nav_ledger")
                                )
                                NavigationBarItem(
                                    selected = currentScreen == AppScreen.SUBSCRIPTIONS,
                                    onClick = { vm.navigate(AppScreen.SUBSCRIPTIONS) },
                                    icon = { Icon(Icons.Default.Subscriptions, contentDescription = "রিনিউয়াল") },
                                    label = { Text("রিনিউ", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("nav_subs")
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (currentScreen) {
                                AppScreen.HOME -> HomeScreen(
                                    dbState = dbState,
                                    settings = settings,
                                    aiBusy = aiBusy,
                                    aiPreview = aiPreview,
                                    ocrItems = ocrItems,
                                    onNavigate = vm::navigate,
                                    onOpenScanner = vm::openScanner,
                                    onParseAiText = vm::parseAiText,
                                    onConfirmAiEntry = vm::confirmAiEntry,
                                    onDismissAiPreview = vm::dismissAiPreview,
                                    onMemoPhotoSelected = vm::scanMemoPhoto,
                                    onUpdateOcrItems = vm::updateOcrItems,
                                    onImportOcrItems = vm::importSelectedOcrItems,
                                    onDismissOcr = vm::clearOcrItems,
                                    onLockNow = vm::lockNow
                                )
                                AppScreen.POS -> PosScreen(
                                    dbState = dbState,
                                    cart = cart,
                                    settings = settings,
                                    lastSale = lastSale,
                                    onAddToCart = vm::addToCart,
                                    onUpdateCartQty = vm::updateCartQty,
                                    onClearCart = vm::clearCart,
                                    onOpenScanner = vm::openScanner,
                                    onCheckout = vm::checkoutCart,
                                    onPrintThermal = vm::printSaleThermal,
                                    onDismissLastSale = vm::clearLastSale
                                )
                                AppScreen.LEDGER -> LedgerAndInventoryScreen(
                                    dbState = dbState,
                                    settings = settings,
                                    onOpenScanner = vm::openScanner,
                                    onSaveProduct = vm::saveProduct,
                                    onAdjustStock = vm::adjustStock,
                                    onDeleteProduct = vm::deleteProduct,
                                    onSaveCustomer = vm::saveCustomer,
                                    onRecordDueOrCollect = vm::recordDueOrCollect,
                                    onDeleteCustomer = vm::deleteCustomer,
                                    onSaveSupplier = vm::saveSupplier,
                                    onPaySupplier = vm::paySupplier,
                                    onDeleteSupplier = vm::deleteSupplier,
                                    onAddExpense = vm::addExpense,
                                    onDeleteExpense = vm::deleteExpense
                                )
                                AppScreen.SUBSCRIPTIONS -> SubscriptionsScreen(
                                    subscriptions = dbState.subscriptions,
                                    settings = settings,
                                    onSaveSubscription = vm::saveSubscription,
                                    onRenewSubscription = vm::renewSubscription,
                                    onDeleteSubscription = vm::deleteSubscription
                                )
                                AppScreen.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    hasPin = vm.prefs.hasPin(),
                                    pairedPrinters = pairedPrinters,
                                    onSaveShopInfo = vm::saveShopInfo,
                                    onSaveGeminiKey = vm::saveGeminiApiKey,
                                    onSwitchRole = vm::switchRole,
                                    onConfigureAppLock = vm::configureAppLock,
                                    onRefreshPrinters = vm::refreshPairedPrinters,
                                    onSavePrinter = vm::savePrinter,
                                    onExportBackup = vm::exportBackup,
                                    onImportBackup = vm::importBackup,
                                    onLoadDemoData = vm::loadDemoData
                                )
                                AppScreen.SCANNER -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}
