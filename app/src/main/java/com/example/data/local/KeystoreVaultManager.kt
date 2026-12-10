package com.example.data.local

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class VaultSecretEntry(
    val alias: String,
    val maskedPreview: String,
    val updatedAt: Long
)

data class KeystoreStatus(
    val providerAvailable: Boolean,
    val keyGenerated: Boolean,
    val algorithm: String,
    val entryCount: Int
)

class KeystoreVaultManager(context: Context) {
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences("lilith_keystore_vault", Context.MODE_PRIVATE)
    }
    private val keyAlias = "lilith_os_vault_aes256"
    private val androidKeyStore = "AndroidKeyStore"
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _entries = MutableStateFlow<List<VaultSecretEntry>>(emptyList())
    val entries: StateFlow<List<VaultSecretEntry>> = _entries.asStateFlow()

    init {
        ioScope.launch {
            refreshEntries()
        }
    }

    private var robolectricTestKey: SecretKey? = null

    private fun isRobolectricRuntime(): Boolean =
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    private fun getOrCreateAesKey(): SecretKey {
        if (isRobolectricRuntime()) {
            robolectricTestKey?.let { return it }
            val gen = KeyGenerator.getInstance("AES").apply { init(256) }
            return gen.generateKey().also { robolectricTestKey = it }
        }
        val keyStore = KeyStore.getInstance(androidKeyStore).apply { load(null) }
        val existing = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, androidKeyStore)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    suspend fun saveSecret(name: String, secretValue: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(name.isNotBlank()) { "Key alias cannot be blank" }
            require(secretValue.isNotBlank()) { "Secret value cannot be blank" }
            val key = getOrCreateAesKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(secretValue.toByteArray(Charsets.UTF_8))

            val payload = JSONObject().apply {
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("cipher", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                put("masked", maskSecret(secretValue))
                put("updatedAt", System.currentTimeMillis())
            }
            prefs.edit().putString(name.trim(), payload.toString()).apply()
            refreshEntries()
        }
    }

    suspend fun decryptSecret(name: String): String? = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        val raw = prefs.getString(trimmed, null) ?: run {
            val matchedKey = prefs.all.keys.firstOrNull { it.equals(trimmed, ignoreCase = true) }
            if (matchedKey != null) prefs.getString(matchedKey, null) else null
        } ?: return@withContext null
        runCatching {
            val payload = JSONObject(raw)
            val iv = Base64.decode(payload.getString("iv"), Base64.NO_WRAP)
            val cipherBytes = Base64.decode(payload.getString("cipher"), Base64.NO_WRAP)
            val key = getOrCreateAesKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun deleteSecret(name: String) = withContext(Dispatchers.IO) {
        prefs.edit().remove(name).apply()
        refreshEntries()
    }

    fun getKeystoreStatus(): KeystoreStatus {
        return runCatching {
            val ks = KeyStore.getInstance(androidKeyStore).apply { load(null) }
            val hasKey = ks.containsAlias(keyAlias)
            KeystoreStatus(
                providerAvailable = true,
                keyGenerated = hasKey,
                algorithm = "AES-256-GCM / AndroidKeyStore",
                entryCount = _entries.value.size
            )
        }.getOrElse {
            KeystoreStatus(
                providerAvailable = false,
                keyGenerated = false,
                algorithm = "Unavailable",
                entryCount = _entries.value.size
            )
        }
    }

    private fun refreshEntries() {
        val list = prefs.all.mapNotNull { (alias, rawValue) ->
            val rawStr = rawValue as? String ?: return@mapNotNull null
            runCatching {
                val obj = JSONObject(rawStr)
                VaultSecretEntry(
                    alias = alias,
                    maskedPreview = obj.optString("masked", "••••"),
                    updatedAt = obj.optLong("updatedAt", 0L)
                )
            }.getOrNull()
        }.sortedByDescending { it.updatedAt }
        _entries.value = list
    }

    private fun maskSecret(value: String): String {
        if (value.length <= 6) return "••••••"
        return "${value.take(3)}••••••••${value.takeLast(3)}"
    }
}
