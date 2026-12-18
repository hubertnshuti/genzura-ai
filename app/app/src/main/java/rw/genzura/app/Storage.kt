package rw.genzura.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the last checked links and the settings on the phone (SharedPreferences). */
object Storage {
    private const val PREFS = "genzura"
    private const val HISTORY = "history"
    private const val PROTECTION = "whatsapp_protection"
    private const val MAX_ITEMS = 100

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadHistory(context: Context): List<CheckResult> {
        val array = JSONArray(prefs(context).getString(HISTORY, "[]"))
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            CheckResult(
                url = o.getString("url"),
                host = o.getString("host"),
                risk = o.getDouble("risk"),
                reasons = emptyList(),
                time = o.getLong("time"),
                source = o.optString("source", "Manual")
            )
        }
    }

    @Synchronized
    fun addToHistory(context: Context, result: CheckResult) {
        val items = listOf(result) + loadHistory(context)
        val array = JSONArray()
        items.take(MAX_ITEMS).forEach { r ->
            array.put(
                JSONObject()
                    .put("url", r.url)
                    .put("host", r.host)
                    .put("risk", r.risk)
                    .put("time", r.time)
                    .put("source", r.source)
            )
        }
        prefs(context).edit().putString(HISTORY, array.toString()).apply()
    }

    fun clearHistory(context: Context) {
        prefs(context).edit().remove(HISTORY).apply()
    }

    fun isProtectionOn(context: Context) = prefs(context).getBoolean(PROTECTION, true)

    fun setProtection(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(PROTECTION, on).apply()
    }
}
