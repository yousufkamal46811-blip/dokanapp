package com.amardokan.pro.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecurePreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun getOrCreateKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                KEYSTORE_PROVIDER
            )
            keyGenerator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val key = getOrCreateKey() ?: return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }

    private fun decrypt(encoded: String): String {
        if (encoded.isEmpty()) return ""
        val key = getOrCreateKey() ?: return ""
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = combined[0].toInt()
            if (ivLen <= 0 || ivLen > 32 || combined.size <= 1 + ivLen) return ""
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    private fun hashPin(pin: String): String {
        if (pin.isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("amardokan_salt_$pin".toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    private fun loadSettings(): AppSettings {
        val roleCode = prefs.getString(KEY_ACTIVE_ROLE, UserRole.OWNER.code)
        val role = if (roleCode == UserRole.STAFF.code) UserRole.STAFF else UserRole.OWNER
        val encKey = prefs.getString(KEY_GEMINI_API_ENC, "") ?: ""
        return AppSettings(
            shopName = prefs.getString(KEY_SHOP_NAME, "আমার দোকান প্রো") ?: "আমার দোকান প্রো",
            shopPhone = prefs.getString(KEY_SHOP_PHONE, "") ?: "",
            shopAddress = prefs.getString(KEY_SHOP_ADDRESS, "") ?: "",
            geminiApiKey = decrypt(encKey),
            appLockEnabled = prefs.getBoolean(KEY_APP_LOCK, false),
            pinCode = if ((prefs.getString(KEY_PIN_HASH, "") ?: "").isNotEmpty()) "SET" else "",
            activeRole = role,
            printerAddress = prefs.getString(KEY_PRINTER_ADDR, "") ?: "",
            printerName = prefs.getString(KEY_PRINTER_NAME, "") ?: "",
            printerWidthMm = prefs.getInt(KEY_PRINTER_WIDTH, 58)
        )
    }

    fun saveShopInfo(name: String, phone: String, address: String) {
        prefs.edit()
            .putString(KEY_SHOP_NAME, name.trim().ifBlank { "আমার দোকান প্রো" })
            .putString(KEY_SHOP_PHONE, phone.trim())
            .putString(KEY_SHOP_ADDRESS, address.trim())
            .apply()
        _settings.value = loadSettings()
    }

    fun saveGeminiApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        prefs.edit()
            .putString(KEY_GEMINI_API_ENC, if (trimmed.isEmpty()) "" else encrypt(trimmed))
            .apply()
        _settings.value = loadSettings()
    }

    fun setAppLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
        _settings.value = loadSettings()
    }

    fun savePin(pin: String) {
        prefs.edit().putString(KEY_PIN_HASH, hashPin(pin.trim())).apply()
        _settings.value = loadSettings()
    }

    fun hasPin(): Boolean = (prefs.getString(KEY_PIN_HASH, "") ?: "").isNotEmpty()

    fun verifyPin(pin: String): Boolean {
        val saved = prefs.getString(KEY_PIN_HASH, "") ?: ""
        if (saved.isEmpty()) return true
        return saved == hashPin(pin.trim())
    }

    fun setActiveRole(role: UserRole) {
        prefs.edit().putString(KEY_ACTIVE_ROLE, role.code).apply()
        _settings.value = loadSettings()
    }

    fun savePrinter(address: String, name: String, widthMm: Int) {
        prefs.edit()
            .putString(KEY_PRINTER_ADDR, address)
            .putString(KEY_PRINTER_NAME, name)
            .putInt(KEY_PRINTER_WIDTH, if (widthMm == 80) 80 else 58)
            .apply()
        _settings.value = loadSettings()
    }

    companion object {
        private const val PREFS_NAME = "amar_dokan_secure_prefs"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "amar_dokan_gemini_key_alias"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_SHOP_NAME = "shop_name"
        private const val KEY_SHOP_PHONE = "shop_phone"
        private const val KEY_SHOP_ADDRESS = "shop_address"
        private const val KEY_GEMINI_API_ENC = "gemini_api_enc"
        private const val KEY_APP_LOCK = "app_lock_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_ACTIVE_ROLE = "active_role"
        private const val KEY_PRINTER_ADDR = "printer_addr"
        private const val KEY_PRINTER_NAME = "printer_name"
        private const val KEY_PRINTER_WIDTH = "printer_width"
    }
}
