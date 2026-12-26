package com.amardokan.pro.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.amardokan.pro.data.FormatUtils
import com.amardokan.pro.data.Sale
import com.example.R
import java.io.File
import java.io.FileOutputStream

object BanglaPdfMemoGenerator {

    fun generateAndShareMemo(
        context: Context,
        shopName: String,
        shopPhone: String,
        shopAddress: String,
        sale: Sale
    ) {
        try {
            val doc = PdfDocument()
            val pageWidth = 420
            val pageHeight = (460 + sale.items.size * 34).coerceAtLeast(520)
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            val banglaFont: Typeface = ResourcesCompat.getFont(context, R.font.hind_siliguri)
                ?: Typeface.DEFAULT

            val headerBg = Paint().apply { color = Color.parseColor("#076543") }
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 92f, headerBg)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                typeface = Typeface.create(banglaFont, Typeface.BOLD)
            }
            val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D8F3E6")
                textSize = 11f
                typeface = banglaFont
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1B2420")
                textSize = 12f
                typeface = banglaFont
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#076543")
                textSize = 13f
                typeface = Typeface.create(banglaFont, Typeface.BOLD)
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#D0DDD6")
                strokeWidth = 1f
            }

            canvas.drawText(shopName, 24f, 40f, titlePaint)
            if (shopAddress.isNotBlank()) canvas.drawText(shopAddress, 24f, 60f, subWhite)
            if (shopPhone.isNotBlank()) canvas.drawText("ফোন: $shopPhone", 24f, 76f, subWhite)

            var y = 118f
            canvas.drawText("মেমো নং: ${sale.invoiceNo}", 24f, y, boldPaint)
            canvas.drawText(FormatUtils.formatDateTime(sale.timestamp), 255f, y, bodyPaint)
            y += 20f
            canvas.drawText("ক্রেতা: ${sale.customerName}", 24f, y, bodyPaint)
            canvas.drawText("পেমেন্ট: ${sale.paymentMethod.labelBn}", 255f, y, bodyPaint)
            y += 14f
            canvas.drawLine(24f, y, (pageWidth - 24).toFloat(), y, linePaint)
            y += 22f

            canvas.drawText("পণ্য", 24f, y, boldPaint)
            canvas.drawText("পরিমাণ", 220f, y, boldPaint)
            canvas.drawText("মূল্য", 315f, y, boldPaint)
            y += 10f
            canvas.drawLine(24f, y, (pageWidth - 24).toFloat(), y, linePaint)
            y += 20f

            for (item in sale.items) {
                canvas.drawText(item.productName.take(22), 24f, y, bodyPaint)
                canvas.drawText(FormatUtils.toBanglaDigits(item.qty.toString()), 230f, y, bodyPaint)
                canvas.drawText(FormatUtils.formatTaka(item.lineTotal), 315f, y, bodyPaint)
                y += 26f
            }

            canvas.drawLine(24f, y, (pageWidth - 24).toFloat(), y, linePaint)
            y += 22f
            canvas.drawText("উপ-মোট", 210f, y, bodyPaint)
            canvas.drawText(FormatUtils.formatTaka(sale.subtotal), 315f, y, bodyPaint)
            y += 20f
            if (sale.discount > 0) {
                canvas.drawText("ছাড়", 210f, y, bodyPaint)
                canvas.drawText("- ${FormatUtils.formatTaka(sale.discount)}", 315f, y, bodyPaint)
                y += 20f
            }
            boldPaint.textSize = 15f
            canvas.drawText("সর্বমোট", 210f, y, boldPaint)
            canvas.drawText(FormatUtils.formatTaka(sale.total), 315f, y, boldPaint)
            y += 22f
            bodyPaint.color = Color.parseColor("#0E8A57")
            canvas.drawText("পরিশোধিত: ${FormatUtils.formatTaka(sale.paidAmount)}", 210f, y, bodyPaint)
            y += 20f
            if (sale.dueAmount > 0) {
                bodyPaint.color = Color.parseColor("#C62828")
                canvas.drawText("বাকি: ${FormatUtils.formatTaka(sale.dueAmount)}", 210f, y, bodyPaint)
                y += 24f
            }

            y += 26f
            bodyPaint.color = Color.parseColor("#546B61")
            bodyPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("ধন্যবাদ! আবার আসবেন — আমার দোকান প্রো", pageWidth / 2f, y, bodyPaint)

            doc.finishPage(page)

            val memoDir = File(context.cacheDir, "memos").apply { mkdirs() }
            val pdfFile = File(memoDir, "${sale.invoiceNo}.pdf")
            FileOutputStream(pdfFile).use { doc.writeTo(it) }
            doc.close()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "মেমো ${sale.invoiceNo}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "PDF মেমো শেয়ার করুন"))
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "PDF তৈরি করতে সমস্যা হয়েছে: ${e.message ?: "অজানা ত্রুটি"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
