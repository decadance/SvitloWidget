package app.svitlograf

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import org.json.JSONObject

/** Last outcome of each data source, persisted for diagnostics and logged only when it changes. */
object SourceHealth {
    fun <T> attempt(ctx: Context, id: String, url: String, block: () -> T): T? {
        val host = Net.host(url)
        val key = "$id-$host"
        return try {
            block().also { record(ctx, key, true, host) }
        } catch (e: Exception) {
            record(ctx, key, false, host, e.message?.takeIf { it.matches(Regex("HTTP [0-9]{3}")) } ?: e.javaClass.simpleName)
            null
        }
    }

    @Synchronized
    fun record(ctx: Context, id: String, ok: Boolean, via: String, error: String? = null) {
        val sp = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        val key = "health_$id"
        val now = System.currentTimeMillis()
        val cur = JSONObject().put("ok", ok).put("at", now).put("via", via)
        if (!error.isNullOrEmpty()) cur.put("error", error)
        val prev = runCatching { JSONObject(sp.getString(key, null) ?: return@runCatching null) }.getOrNull()
        sp.edit { putString(key, cur.toString()) }
        val same = prev != null && prev.optBoolean("ok") == ok &&
            prev.optString("via") == via && prev.optString("error") == error.orEmpty()
        if (same) return
        val text = "$id ${if (ok) "ok" else "failed"} via $via" + if (!error.isNullOrEmpty()) " ($error)" else ""
        if (ok) Log.i("Sources", text) else Log.w("Sources", text)
    }
}
