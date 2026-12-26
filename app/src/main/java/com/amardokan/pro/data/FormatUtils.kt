package com.amardokan.pro.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.net.URLEncoder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    private val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun toBanglaDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(bnDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatNumber(value: Int): String = toBanglaDigits(value.toString())

    fun formatTaka(amount: Double, useBanglaDigits: Boolean = true): String {
        val nf = NumberFormat.getNumberInstance(Locale("en", "IN"))
        nf.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        nf.minimumFractionDigits = 0
        val formatted = nf.format(amount)
        return "৳ ${if (useBanglaDigits) toBanglaDigits(formatted) else formatted}"
    }

    fun formatTakaAscii(amount: Double): String {
        val nf = NumberFormat.getNumberInstance(Locale.US)
        nf.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        return "Tk ${nf.format(amount)}"
    }

    fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        return toBanglaDigits(sdf.format(Date(millis)))
    }

    fun formatDateTime(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        return toBanglaDigits(sdf.format(Date(millis)))
    }

    fun formatDateIso(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(millis))
    }

    fun shareToWhatsApp(context: Context, phone: String, message: String) {
        val cleanedPhone = phone.replace(Regex("[^0-9+]"), "").let {
            when {
                it.startsWith("+") -> it.removePrefix("+")
                it.startsWith("01") && it.length == 11 -> "88$it"
                else -> it
            }
        }
        val encoded = URLEncoder.encode(message, "UTF-8")
        val uri = if (cleanedPhone.isNotBlank()) {
            Uri.parse("https://wa.me/$cleanedPhone?text=$encoded")
        } else {
            null
        }

        if (uri != null) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // Fall back to generic text share
            }
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(
                Intent.createChooser(shareIntent, "মেসেজ পাঠান").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (_: Exception) {
            Toast.makeText(context, "শেয়ার করার অ্যাপ পাওয়া যায়নি", Toast.LENGTH_SHORT).show()
        }
    }

    fun dialPhone(context: Context, phone: String) {
        val cleaned = phone.trim()
        if (cleaned.isBlank()) {
            Toast.makeText(context, "ফোন নম্বর দেওয়া হয়নি", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "ডায়ালার খোলা যায়নি", Toast.LENGTH_SHORT).show()
        }
    }

    fun buildSaleReceiptText(shopName: String, shopPhone: String, sale: Sale): String {
        val sb = StringBuilder()
        sb.appendLine("*$shopName*")
        if (shopPhone.isNotBlank()) sb.appendLine("ফোন: $shopPhone")
        sb.appendLine("মেমো নং: ${sale.invoiceNo}")
        sb.appendLine("তারিখ: ${formatDateTime(sale.timestamp)}")
        sb.appendLine("ক্রেতা: ${sale.customerName}")
        sb.appendLine("----------------------")
        sale.items.forEach { item ->
            sb.appendLine("${item.productName} x${toBanglaDigits(item.qty.toString())} = ${formatTaka(item.lineTotal)}")
        }
        sb.appendLine("----------------------")
        if (sale.discount > 0) sb.appendLine("ছাড়: ${formatTaka(sale.discount)}")
        sb.appendLine("*মোট বিল: ${formatTaka(sale.total)}*")
        sb.appendLine("পরিশোধ (${sale.paymentMethod.labelBn}): ${formatTaka(sale.paidAmount)}")
        if (sale.dueAmount > 0) sb.appendLine("বাকি: ${formatTaka(sale.dueAmount)}")
        sb.appendLine("ধন্যবাদ! আবার আসবেন।")
        return sb.toString()
    }
}
