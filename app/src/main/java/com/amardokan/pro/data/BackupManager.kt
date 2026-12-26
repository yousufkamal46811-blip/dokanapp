package com.amardokan.pro.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

class BackupManager(private val context: Context, private val database: PosDatabase) {

    suspend fun exportToUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val json = database.exportJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return@withContext Result.failure(IllegalStateException("ফাইল লেখা যায়নি"))
            Result.success("ব্যাকআপ সফলভাবে সংরক্ষিত হয়েছে")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            } ?: return@withContext Result.failure(IllegalStateException("ফাইল পড়া যায়নি"))
            val ok = database.importJson(content)
            if (ok) Result.success("ডেটা সফলভাবে রিস্টোর হয়েছে")
            else Result.failure(IllegalArgumentException("অবৈধ ব্যাকআপ ফাইল"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
