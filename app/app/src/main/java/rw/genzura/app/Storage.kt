package rw.genzura.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts text with a key that never leaves the phone's secure key store. */
private object Vault {
    private const val KEY = "genzura_history"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    fun lock(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    fun unlock(text: String): String {
        val data = Base64.decode(text, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12)) }
        return String(cipher.doFinal(data, 12, data.size - 12))
    }
}

/** Keeps the last checked links (encrypted) and the settings on the phone. */
object Storage {
    private const val PREFS = "genzura"
    private const val OLD_HISTORY = "history"          // version 1, not encrypted
    private const val HISTORY = "history_v2"
    private const val PROTECTION = "whatsapp_protection"
    private const val LANGUAGE = "language"
    private const val MAX_ITEMS = 100

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun loadHistory(context: Context): List<CheckResult> {
        val saved = prefs(context).getString(HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(Vault.unlock(saved))
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                CheckResult(o.getString("url"), o.getString("host"), o.getDouble("risk"), Verdict.valueOf(o.getString("verdict")),
                    emptyList(), o.getLong("time"), o.optString("source", "Manual"))
            }
        } catch (e: Exception) {
            emptyList()          // unreadable data is dropped, never shown wrongly
        }
    }

    @Synchronized
    fun addToHistory(context: Context, result: CheckResult) {
        val array = JSONArray()
        (listOf(result) + loadHistory(context)).take(MAX_ITEMS).forEach { r ->
            array.put(JSONObject().put("url", r.url).put("host", r.host).put("risk", r.risk).put("verdict", r.verdict.name)
                .put("time", r.time).put("source", r.source))
        }
        try {
            prefs(context).edit().remove(OLD_HISTORY).putString(HISTORY, Vault.lock(array.toString())).apply()
        } catch (e: java.security.GeneralSecurityException) {
            // without a working key store the link is checked but not saved
        }
    }

    @Synchronized
    fun clearHistory(context: Context) {
        prefs(context).edit().remove(HISTORY).remove(OLD_HISTORY).apply()
    }

    fun language(context: Context): String? = prefs(context).getString(LANGUAGE, null)

    fun setLanguage(context: Context, code: String) {
        prefs(context).edit().putString(LANGUAGE, code).apply()
    }

    fun isProtectionOn(context: Context) = prefs(context).getBoolean(PROTECTION, true)

    fun setProtection(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(PROTECTION, on).apply()
    }
}
