package com.amardokan.pro.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.amardokan.pro.data.FormatUtils
import com.amardokan.pro.data.Sale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PairedPrinter(
    val name: String,
    val address: String
)

class BluetoothPrinterManager(private val context: Context) {

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun getAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(BluetoothManager::class.java)
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    fun listPairedPrinters(): Result<List<PairedPrinter>> {
        if (!hasConnectPermission()) {
            return Result.failure(SecurityException("ব্লুটুথ অনুমতি প্রয়োজন"))
        }
        val adapter = getAdapter()
            ?: return Result.failure(IllegalStateException("এই ডিভাইসে ব্লুটুথ নেই"))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("ব্লুটুথ চালু করুন"))
        }
        val devices = adapter.bondedDevices.orEmpty().map {
            PairedPrinter(name = it.name ?: "Bluetooth Printer", address = it.address)
        }
        return Result.success(devices)
    }

    fun buildEscPosReceipt(
        shopName: String,
        shopPhone: String,
        sale: Sale,
        widthMm: Int
    ): ByteArray {
        val cols = if (widthMm == 80) 48 else 32
        val sep = "-".repeat(cols)
        val out = mutableListOf<Byte>()
        fun addBytes(bytes: ByteArray) {
            bytes.forEach { out.add(it) }
        }
        fun line(text: String) {
            addBytes((text + "\n").toByteArray(Charsets.UTF_8))
        }

        // ESC @ initialize
        addBytes(byteArrayOf(0x1B, 0x40))
        // Center align
        addBytes(byteArrayOf(0x1B, 0x61, 0x01))
        // Bold ON
        addBytes(byteArrayOf(0x1B, 0x45, 0x01))
        line(shopName.ifBlank { "Amar Dokan Pro" })
        addBytes(byteArrayOf(0x1B, 0x45, 0x00))
        if (shopPhone.isNotBlank()) line("Tel: $shopPhone")
        line(sep)

        // Left align
        addBytes(byteArrayOf(0x1B, 0x61, 0x00))
        line("Memo: ${sale.invoiceNo}")
        line("Date: ${SimpleDateFormat("dd/MM/yy hh:mm a", Locale.US).format(Date(sale.timestamp))}")
        line("Cust: ${sale.customerName}")
        line(sep)

        sale.items.forEach { item ->
            val left = "${item.productName.take(cols - 12)} x${item.qty}"
            val right = FormatUtils.formatTakaAscii(item.lineTotal)
            val spaces = (cols - left.length - right.length).coerceAtLeast(1)
            line(left + " ".repeat(spaces) + right)
        }

        line(sep)
        fun kvLine(label: String, value: String) {
            val sp = (cols - label.length - value.length).coerceAtLeast(1)
            line(label + " ".repeat(sp) + value)
        }
        if (sale.discount > 0) kvLine("Discount:", "-${FormatUtils.formatTakaAscii(sale.discount)}")
        addBytes(byteArrayOf(0x1B, 0x45, 0x01))
        kvLine("TOTAL:", FormatUtils.formatTakaAscii(sale.total))
        addBytes(byteArrayOf(0x1B, 0x45, 0x00))
        kvLine("Paid (${sale.paymentMethod.code}):", FormatUtils.formatTakaAscii(sale.paidAmount))
        if (sale.dueAmount > 0) kvLine("DUE:", FormatUtils.formatTakaAscii(sale.dueAmount))
        line(sep)

        // Center footer + feed + partial cut
        addBytes(byteArrayOf(0x1B, 0x61, 0x01))
        line("Thank You! Come Again.")
        line("")
        line("")
        line("")
        addBytes(byteArrayOf(0x1D, 0x56, 0x42, 0x00))

        return out.toByteArray()
    }

    @SuppressLint("MissingPermission")
    suspend fun printSale(
        printerAddress: String,
        shopName: String,
        shopPhone: String,
        sale: Sale,
        widthMm: Int = 58
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!hasConnectPermission()) {
            return@withContext Result.failure(SecurityException("ব্লুটুথ প্রিন্ট অনুমতি দিন"))
        }
        val adapter = getAdapter()
            ?: return@withContext Result.failure(IllegalStateException("ব্লুটুথ পাওয়া যায়নি"))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("ব্লুটুথ চালু করুন"))
        }
        if (printerAddress.isBlank()) {
            return@withContext Result.failure(IllegalStateException("সেটিংস থেকে থার্মাল প্রিন্টার নির্বাচন করুন"))
        }
        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(printerAddress)
        } catch (_: Exception) {
            return@withContext Result.failure(IllegalStateException("প্রিন্টার ঠিকানা সঠিক নয়"))
        }
        try {
            adapter.cancelDiscovery()
            device.createRfcommSocketToServiceRecord(sppUuid).use { socket ->
                socket.connect()
                val payload = buildEscPosReceipt(shopName, shopPhone, sale, widthMm)
                socket.outputStream.use { os ->
                    os.write(payload)
                    os.flush()
                }
            }
            Result.success("থার্মাল প্রিন্ট সম্পন্ন হয়েছে")
        } catch (_: Exception) {
            Result.failure(IllegalStateException("প্রিন্টারে সংযোগ হয়নি। প্রিন্টার চালু আছে কিনা দেখুন।"))
        }
    }
}
