package com.example.data.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) credential vault for SMB passwords.
 *
 * SECURITY INVARIANTS:
 * - Stored in a dedicated private SharedPreferences file (`overseer_smb_vault`) completely
 *   separate from `trueseekr_preferences` DataStore so secrets can never enter backup exports.
 * - Never logs plaintext passwords or encrypted blobs.
 * - Each password entry uses a fresh random 12-byte GCM IV.
 */
class SmbCredentialVault(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savePassword(serverId: String, password: String): Boolean {
        val cleanId = sanitizeId(serverId)
        if (cleanId.isEmpty()) return false
        if (password.isEmpty()) {
            deletePassword(cleanId)
            return true
        }
        return runCatching {
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
            val encodedIv = Base64.encodeToString(iv, Base64.NO_WRAP)
            val encodedCipher = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            prefs.edit().putString(entryKey(cleanId), "$encodedIv:$encodedCipher").apply()
            true
        }.getOrDefault(false)
    }

    fun getPassword(serverId: String): String? {
        val cleanId = sanitizeId(serverId)
        if (cleanId.isEmpty()) return null
        val stored = prefs.getString(entryKey(cleanId), null) ?: return null
        val parts = stored.split(':')
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    fun hasPassword(serverId: String): Boolean {
        val cleanId = sanitizeId(serverId)
        return cleanId.isNotEmpty() && prefs.contains(entryKey(cleanId))
    }

    fun deletePassword(serverId: String) {
        val cleanId = sanitizeId(serverId)
        if (cleanId.isNotEmpty()) {
            prefs.edit().remove(entryKey(cleanId)).apply()
        }
    }

    private fun entryKey(cleanId: String): String = "entry_$cleanId"

    private fun sanitizeId(raw: String): String =
        raw.trim().replace(Regex("[^A-Za-z0-9_-]"), "")

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "overseer_smb_vault_key_v1"
        private const val PREFS_NAME = "overseer_smb_vault"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}
