package com.amardokan.pro.ai

import android.graphics.Bitmap
import android.util.Base64
import com.amardokan.pro.data.AiEntryType
import com.amardokan.pro.data.AiParsedEntry
import com.amardokan.pro.data.OcrLineItem
import com.amardokan.pro.data.PaymentMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

class GeminiAccountingClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun extractNonThoughtText(responseJson: String): String {
        val root = JSONObject(responseJson)
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts") ?: return ""

        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            // Safe thought-part filtering for Gemini 2.5 thinking models
            if (part.optBoolean("thought", false)) continue
            val text = part.optString("text", "")
            if (text.isNotBlank()) sb.append(text)
        }
        return sb.toString()
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    suspend fun parseAccountingStatement(
        apiKey: String,
        banglaText: String
    ): Result<AiParsedEntry> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("AI ব্যবহারের জন্য সেটিংস থেকে আপনার Gemini API Key দিন।")
            )
        }
        val cleanInput = banglaText.trim()
        if (cleanInput.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("একটি হিসাবের বাক্য লিখুন বা বলুন।"))
        }

        val prompt = """
            You are an accounting parser for a Bangladeshi retail shop POS app ("Amar Dokan Pro").
            Parse the following Bangla/Banglish statement into a SINGLE JSON object with NO extra text:
            {
              "type": "SALE" | "DUE" | "COLLECT" | "EXPENSE" | "STOCK_IN",
              "title": "short Bangla summary",
              "personName": "customer/supplier name or empty string",
              "itemName": "product name or empty string",
              "qty": integer >= 1,
              "amount": total amount in BDT as number,
              "paymentMethod": "CASH" | "BKASH" | "NAGAD" | "BANK" | "DUE",
              "category": "Bangla category name like সাধারণ, ভাড়া, বিদ্যুৎ, চা-নাস্তা",
              "note": "brief note"
            }
            Convert Bangla digits (০-৯) to numbers carefully.
            Examples:
            "রহিমের নামে ৫০০ টাকা বাকি লেখো" -> type="DUE", personName="রহিম", amount=500, paymentMethod="DUE"
            "২টা চার্জার ৭০০ টাকা ক্যাশ বিক্রি" -> type="SALE", itemName="চার্জার", qty=2, amount=700, paymentMethod="CASH"
            "দোকান ভাড়া ৩০০০ টাকা খরচ" -> type="EXPENSE", category="ভাড়া", amount=3000
            Statement: "$cleanInput"
        """.trimIndent()

        try {
            val payload = JSONObject().apply {
                put("contents", JSONArray().put(
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                ))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.1)
                    put("responseMimeType", "application/json")
                })
            }
            val request = Request.Builder()
                .url("$BASE_URL?key=$apiKey")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Gemini API ত্রুটি (${response.code})। API Key যাচাই করুন।")
                    )
                }
                val text = extractNonThoughtText(body)
                val obj = JSONObject(text)
                val type = when (obj.optString("type", "SALE").uppercase()) {
                    "DUE" -> AiEntryType.DUE
                    "COLLECT" -> AiEntryType.COLLECT
                    "EXPENSE" -> AiEntryType.EXPENSE
                    "STOCK_IN" -> AiEntryType.STOCK_IN
                    else -> AiEntryType.SALE
                }
                val entry = AiParsedEntry(
                    type = type,
                    title = obj.optString("title", cleanInput),
                    personName = obj.optString("personName", ""),
                    itemName = obj.optString("itemName", ""),
                    qty = obj.optInt("qty", 1).coerceAtLeast(1),
                    amount = obj.optDouble("amount", 0.0).coerceAtLeast(0.0),
                    paymentMethod = PaymentMethod.fromCode(obj.optString("paymentMethod", "CASH")),
                    category = obj.optString("category", "সাধারণ"),
                    note = obj.optString("note", cleanInput),
                    rawInput = cleanInput
                )
                Result.success(entry)
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("AI বিশ্লেষণ ব্যর্থ হয়েছে: ${e.message ?: "ইন্টারনেট সংযোগ দেখুন"}")
            )
        }
    }

    suspend fun parseMemoPhotoOcr(
        apiKey: String,
        bitmap: Bitmap
    ): Result<List<OcrLineItem>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("মেমো OCR ব্যবহারের জন্য সেটিংস থেকে আপনার Gemini API Key দিন।")
            )
        }

        val scaled = scaleBitmapDown(bitmap, 1280)
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        val prompt = """
            Read this wholesale invoice / memo / bill photo carefully.
            Extract all product line items into a JSON array with NO extra text:
            [
              {
                "name": "product name",
                "qty": integer >= 1,
                "purchasePrice": unit purchase price in BDT as number,
                "sellingPrice": suggested retail selling price (purchasePrice * 1.2 if not shown) as number
              }
            ]
            Convert Bangla digits (০-৯) to standard numbers. Return [] if no items are readable.
        """.trimIndent()

        try {
            val parts = JSONArray().apply {
                put(JSONObject().put("text", prompt))
                put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().apply {
                            put("mime_type", "image/jpeg")
                            put("data", base64)
                        }
                    )
                )
            }
            val payload = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.1)
                    put("responseMimeType", "application/json")
                })
            }

            val request = Request.Builder()
                .url("$BASE_URL?key=$apiKey")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("OCR API ত্রুটি (${response.code})। API Key যাচাই করুন।")
                    )
                }
                val text = extractNonThoughtText(body)
                val arr = JSONArray(text)
                val result = mutableListOf<OcrLineItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val name = obj.optString("name", "").trim()
                    if (name.isBlank()) continue
                    val purchase = obj.optDouble("purchasePrice", 0.0).coerceAtLeast(0.0)
                    val selling = obj.optDouble("sellingPrice", purchase * 1.2).coerceAtLeast(purchase)
                    result.add(
                        OcrLineItem(
                            name = name,
                            qty = obj.optInt("qty", 1).coerceAtLeast(1),
                            purchasePrice = purchase,
                            sellingPrice = selling,
                            selected = true
                        )
                    )
                }
                if (result.isEmpty()) {
                    Result.failure(IllegalStateException("ছবি থেকে কোনো পণ্যের তালিকা পড়া যায়নি।"))
                } else {
                    Result.success(result)
                }
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("মেমো OCR ব্যর্থ হয়েছে: ${e.message ?: "ইন্টারনেট সংযোগ দেখুন"}")
            )
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    companion object {
        private const val BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
    }
}
