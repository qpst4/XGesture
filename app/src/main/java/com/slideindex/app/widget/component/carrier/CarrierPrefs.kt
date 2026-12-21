package com.slideindex.app.widget.component.carrier

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 「话费流量」微件非敏感设置（是否隐藏手机号）。
 *
 * 存储：`carrier_usage_prefs`，已登记在 `SettingsBackupExternalStore.CARRIER_USAGE`。
 */
object CarrierPrefs {
    const val PREFS_NAME = "carrier_usage_prefs"
    private const val KEY_HIDE_PHONE = "hide_phone"

    private val _hidePhoneFlow = MutableStateFlow<Boolean?>(null)
    val hidePhoneFlow: StateFlow<Boolean?> = _hidePhoneFlow.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hidePhone(context: Context): Boolean {
        val cached = _hidePhoneFlow.value
        if (cached != null) return cached
        val value = prefs(context).getBoolean(KEY_HIDE_PHONE, true)
        _hidePhoneFlow.value = value
        return value
    }

    fun setHidePhone(context: Context, hide: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIDE_PHONE, hide).apply()
        _hidePhoneFlow.value = hide
    }

    fun refreshAfterImport(context: Context) {
        _hidePhoneFlow.value = prefs(context).getBoolean(KEY_HIDE_PHONE, true)
    }
}

/**
 * 「话费流量」运营商账号凭据存储（Android Keystore AES-256-GCM 加密）。
 *
 * 存储：`carrier_credentials`，已在 `SettingsStorageAudit` 登记为 `NEVER`
 * （Keystore 密钥与本机硬件绑定，导出到其他设备无法解密）。
 */
object CarrierCredentialStore {
    const val PREFS_NAME = "carrier_credentials"
    private const val KEY_ACCOUNTS_ENC = "accounts_enc_v1"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "xgesture_carrier_cred_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private val _versionFlow = MutableStateFlow(0L)
    val versionFlow: StateFlow<Long> = _versionFlow.asStateFlow()

    @Volatile
    var lastAddedAccountId: String? = null

    private const val TAG = "CarrierCredStore"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    private fun decrypt(payload: String): String? {
        val parts = payload.split(":", limit = 2)
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    @Synchronized
    fun loadAccounts(context: Context): List<CarrierAccount> {
        val raw = prefs(context).getString(KEY_ACCOUNTS_ENC, null) ?: return emptyList()
        val json = runCatching { decrypt(raw) }
            .onFailure { Log.w(TAG, "decrypt accounts failed", it) }
            .getOrNull() ?: return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(CarrierAccount.fromJson(it)) }
                }
            }
        }.onFailure { Log.w(TAG, "parse accounts json failed", it) }
            .getOrDefault(emptyList())
    }

    @Synchronized
    fun saveAccounts(context: Context, accounts: List<CarrierAccount>): Boolean {
        return runCatching {
            val arr = JSONArray()
            accounts.forEach { arr.put(it.toJson()) }
            val encrypted = encrypt(arr.toString())
            prefs(context).edit().putString(KEY_ACCOUNTS_ENC, encrypted).apply()
            _versionFlow.value = System.currentTimeMillis()
            Log.d(
                TAG,
                "saveAccounts ok count=${accounts.size} ids=${accounts.joinToString { "${it.id}(${it.type.id})" }}",
            )
            true
        }.onFailure { Log.e(TAG, "saveAccounts failed", it) }
            .getOrDefault(false)
    }

    @Synchronized
    fun upsertAccount(context: Context, account: CarrierAccount): Boolean {
        val current = loadAccounts(context).toMutableList()
        val idx = current.indexOfFirst {
            it.id == account.id || (it.type == account.type && account.phone.isNotBlank() && it.phone == account.phone)
        }
        if (idx >= 0) {
            current[idx] = account
        } else {
            current.add(account)
        }
        val ok = saveAccounts(context, current)
        if (ok) {
            lastAddedAccountId = account.id
        }
        return ok
    }

    @Synchronized
    fun removeAccount(context: Context, accountId: String): Boolean {
        val current = loadAccounts(context).filterNot { it.id == accountId }
        val ok = saveAccounts(context, current)
        if (ok) {
            CarrierCacheRepository.removeCache(context, accountId)
        }
        return ok
    }
}
