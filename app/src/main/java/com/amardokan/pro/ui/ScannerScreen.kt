package com.amardokan.pro.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amardokan.pro.data.FormatUtils
import com.amardokan.pro.data.Product
import com.amardokan.pro.data.ScannerMode
import com.amardokan.pro.ui.theme.AmberSecondary
import com.amardokan.pro.ui.theme.EmeraldBright
import com.amardokan.pro.ui.theme.EmeraldPrimary
import com.amardokan.pro.ui.theme.JetBrainsMonoFamily
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    mode: ScannerMode,
    totalScanCount: Int,
    perItemCounts: Map<String, Int>,
    lastScannedCode: String,
    lastScannedName: String,
    unknownCode: String?,
    onModeChange: (ScannerMode) -> Unit,
    onBarcodeDetected: (String) -> Unit,
    onResetCounts: () -> Unit,
    onAddNewProduct: (Product) -> Unit,
    onDismissUnknown: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchOn by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualCode by remember { mutableStateOf("") }

    // 1200ms duplicate-scan cooldown tracking
    var lastHitCode by remember { mutableStateOf("") }
    var lastHitTimeMs by remember { mutableLongStateOf(0L) }

    // Pop animation on every scan
    var popTrigger by remember { mutableStateOf(false) }
    val counterScale by animateFloatAsState(
        targetValue = if (popTrigger) 1.18f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "scan_counter_pop"
    )
    LaunchedEffect(totalScanCount) {
        if (totalScanCount > 0) {
            popTrigger = true
            delay(180)
            popTrigger = false
        }
    }

    val toneGen = remember {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
        } catch (_: Exception) {
            null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            try {
                toneGen?.release()
            } catch (_: Exception) {
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val triggerScanHit: (String) -> Unit = { code ->
        val now = System.currentTimeMillis()
        val isDuplicateWithinCooldown = code == lastHitCode && (now - lastHitTimeMs) < 1200L
        if (!isDuplicateWithinCooldown) {
            lastHitCode = code
            lastHitTimeMs = now
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            try {
                toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 110)
            } catch (_: Exception) {
            }
            onBarcodeDetected(code)
        }
    }

    val barcodeOptions = remember {
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E
            )
            .build()
    }
    val barcodeScanner = remember { BarcodeScanning.getClient(barcodeOptions) }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            barcodeScanner.close()
            analyzerExecutor.shutdown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val imageAnalysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            imageAnalysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                                @SuppressLint("UnsafeOptInUsageError")
                                val mediaImage = imageProxy.image
                                if (mediaImage != null && unknownCode == null && !showManualDialog) {
                                    val inputImage = InputImage.fromMediaImage(
                                        mediaImage,
                                        imageProxy.imageInfo.rotationDegrees
                                    )
                                    barcodeScanner.process(inputImage)
                                        .addOnSuccessListener { barcodes ->
                                            val value = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                                            if (!value.isNullOrBlank()) {
                                                previewView.post { triggerScanHit(value) }
                                            }
                                        }
                                        .addOnCompleteListener { imageProxy.close() }
                                } else {
                                    imageProxy.close()
                                }
                            }
                            cameraProvider.unbindAll()
                            cameraRef = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageAnalysis
                            )
                        } catch (_: Exception) {
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "QR ও বারকোড স্ক্যান করতে ক্যামেরা অনুমতি দিন",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("ক্যামেরা অনুমতি দিন")
                }
            }
        }

        // Translucent Viewfinder Cutout Overlay
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(Color.Black.copy(alpha = 0.45f))
            val boxW = (size.width * 0.72f).coerceAtMost(320.dp.toPx())
            val boxH = (boxW * 0.72f)
            val left = (size.width - boxW) / 2f
            val top = (size.height - boxH) / 2f - 10.dp.toPx()
            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                blendMode = BlendMode.Clear
            )
            drawRoundRect(
                color = if (mode == ScannerMode.SALE) EmeraldBright else AmberSecondary,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                style = Stroke(width = 4.dp.toPx())
            )
            // Center scan laser line
            drawLine(
                color = Color(0xFFFF5252),
                start = Offset(left + 16.dp.toPx(), top + boxH / 2f),
                end = Offset(left + boxW - 16.dp.toPx(), top + boxH / 2f),
                strokeWidth = 2.5.dp.toPx()
            )
        }

        // Top Bar: Back + Mode Toggle + Torch
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("scanner_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "ফিরে যান",
                            tint = Color.White
                        )
                    }
                }

                // Mode Toggle Pill
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Black.copy(alpha = 0.65f)
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        ScannerMode.entries.forEach { item ->
                            val selected = mode == item
                            val bg = when {
                                selected && item == ScannerMode.SALE -> EmeraldPrimary
                                selected && item == ScannerMode.STOCK_IN -> AmberSecondary
                                else -> Color.Transparent
                            }
                            Surface(
                                onClick = { onModeChange(item) },
                                shape = RoundedCornerShape(20.dp),
                                color = bg,
                                modifier = Modifier.testTag("scanner_mode_${item.name.lowercase()}")
                            ) {
                                Text(
                                    text = item.labelBn,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (torchOn) AmberSecondary else Color.Black.copy(alpha = 0.55f)
                ) {
                    IconButton(
                        onClick = {
                            torchOn = !torchOn
                            cameraRef?.cameraControl?.enableTorch(torchOn)
                        },
                        modifier = Modifier.testTag("scanner_torch_button")
                    ) {
                        Icon(
                            if (torchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = "ফ্ল্যাশলাইট",
                            tint = Color.White
                        )
                    }
                }
            }

            // HUGE REAL-TIME SCAN COUNTER OVERLAY (36sp-44sp Bold!)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = (if (mode == ScannerMode.SALE) EmeraldPrimary else Color(0xFF92400E)).copy(alpha = 0.90f),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .scale(counterScale)
                    .testTag("scanner_giant_counter")
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "মোট স্ক্যান: ${FormatUtils.formatNumber(totalScanCount)}",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        lineHeight = 46.sp
                    )
                    if (lastScannedName.isNotBlank()) {
                        val itemCount = perItemCounts[lastScannedCode] ?: 0
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = lastScannedName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFFFEF3C7),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = "× ${FormatUtils.formatNumber(itemCount)}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "যেকোনো QR বা বারকোড ফ্রেমের মধ্যে ধরুন",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Bottom Controls: Reset Count + Manual Input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .align(Alignment.BottomCenter)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onResetCounts,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("scanner_reset_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("রিসেট কাউন্ট")
            }
            Button(
                onClick = { showManualDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberSecondary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("scanner_manual_button")
            ) {
                Icon(Icons.Default.Keyboard, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("কোড লিখুন")
            }
        }
    }

    // Manual barcode entry fallback dialog
    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null) },
            title = { Text("ম্যানুয়াল বারকোড/QR দিন") },
            text = {
                OutlinedTextField(
                    value = manualCode,
                    onValueChange = { manualCode = it },
                    label = { Text("বারকোড / IMEI / QR কোড") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val c = manualCode.trim()
                        manualCode = ""
                        showManualDialog = false
                        if (c.isNotEmpty()) onBarcodeDetected(c)
                    }
                ) { Text("স্ক্যান করুন") }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text("বাতিল") }
            }
        )
    }

    // Unknown barcode -> Quick "নতুন পণ্য যোগ করুন" dialog pre-filled with scanned code
    if (unknownCode != null) {
        QuickAddProductDialog(
            prefilledBarcode = unknownCode,
            onDismiss = onDismissUnknown,
            onSave = { product -> onAddNewProduct(product) }
        )
    }
}

@Composable
private fun QuickAddProductDialog(
    prefilledBarcode: String,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var purchaseStr by remember { mutableStateOf("") }
    var sellingStr by remember { mutableStateOf("") }
    var qtyStr by remember { mutableStateOf("1") }
    var imei by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন পণ্য যোগ করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "স্ক্যান কোড: $prefilledBarcode",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelLarge,
                    color = EmeraldPrimary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("পণ্যের নাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchaseStr,
                        onValueChange = { purchaseStr = it },
                        label = { Text("ক্রয়মূল্য") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellingStr,
                        onValueChange = { sellingStr = it },
                        label = { Text("বিক্রয়মূল্য *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it },
                        label = { Text("স্টক পরিমাণ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = imei,
                        onValueChange = { imei = it },
                        label = { Text("IMEI/সিরিয়াল") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sell = sellingStr.toDoubleOrNull() ?: 0.0
                    val buy = purchaseStr.toDoubleOrNull() ?: 0.0
                    val qty = qtyStr.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    onSave(
                        Product(
                            name = name.trim(),
                            barcode = prefilledBarcode,
                            imeiSerial = imei.trim(),
                            purchasePrice = buy,
                            sellingPrice = sell,
                            stockQty = qty
                        )
                    )
                },
                enabled = name.isNotBlank() && (sellingStr.toDoubleOrNull() ?: 0.0) > 0
            ) {
                Text("সেভ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}
