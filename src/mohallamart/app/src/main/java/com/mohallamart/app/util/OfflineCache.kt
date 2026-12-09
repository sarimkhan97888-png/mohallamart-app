package com.mohallamart.app.util

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Offline cache: pichhli baar server se aaya data phone me save rehta hai.
 * Internet na ho to wahi dikhta hai (saath me "offline" notice), taaki app khali na dikhe.
 * Logout par sab saaf ho jata hai.
 */
object OfflineCache {
    private const val MAX_BYTES = 400_000          // ek entry ki hadd, SharedPreferences bhari na ho
    private val gson = Gson()
    @Volatile private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences("mm_cache", Context.MODE_PRIVATE)
    }

    fun save(key: String, value: Any?) {
        val s = sp ?: return
        try {
            val json = gson.toJson(value)
            if (json.length <= MAX_BYTES) s.edit().putString(key, json).putLong("$key.t", System.currentTimeMillis()).apply()
        } catch (e: Exception) { /* cache best-effort hai */ }
    }

    fun <T> load(key: String, type: TypeToken<T>): T? {
        val s = sp ?: return null
        return try {
            s.getString(key, null)?.let { gson.fromJson<T>(it, type.type) }
        } catch (e: Exception) { null }
    }

    fun clear() { sp?.edit()?.clear()?.apply() }

    /** Sirf internet/server na milne par (code 0) cache chalega; baaki errors (login, 403...) asli dikhte hain. */
    fun usable(e: Throwable): Boolean = e.httpCode() == 0 || e.httpCode() >= 500

    fun notice(ctx: Context) = ctx.toast(tr("📴 Offline — showing saved data", "📴 ऑफ़लाइन — सेव किया हुआ डेटा दिख रहा है"))
}

private fun Throwable.httpCode(): Int = (this as? com.mohallamart.app.data.ApiException)?.code ?: -1
