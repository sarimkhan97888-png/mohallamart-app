package com.mohallamart.app.data

import com.mohallamart.app.util.tr
import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("mm_prefs", Context.MODE_PRIVATE)

    // Login token encrypted storage (Android Keystore). Keystore kharab ho to hi normal prefs par fallback.
    private val secure: SharedPreferences = try {
        EncryptedSharedPreferences.create(
            "mm_secure", MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC), ctx.applicationContext,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        sp
    }

    private fun str(k: String) = sp.getString(k, "") ?: ""
    private fun put(k: String, v: String?) = sp.edit().putString(k, v).apply()
    private fun getD(k: String): Double? =
        if (sp.contains(k)) java.lang.Double.longBitsToDouble(sp.getLong(k, 0L)) else null
    private fun putD(k: String, v: Double?) {
        val e = sp.edit()
        if (v == null) e.remove(k) else e.putLong(k, java.lang.Double.doubleToRawLongBits(v))
        e.apply()
    }

    var token: String?
        get() = secure.getString("token", null)
        set(v) = secure.edit().putString("token", v).apply()
    var fcmToken: String?
        get() = sp.getString("fcm", null)
        set(v) = put("fcm", v)

    var userId: Long
        get() = sp.getLong("user_id", 0L)
        set(v) = sp.edit().putLong("user_id", v).apply()
    var userName: String
        get() = str("name")
        set(v) = put("name", v)
    var userEmail: String
        get() = str("email")
        set(v) = put("email", v)
    var userPhone: String
        get() = str("phone")
        set(v) = put("phone", v)
    var userPhoto: String
        get() = str("photo")
        set(v) = put("photo", v)
    var area: String
        get() = str("area")
        set(v) = put("area", v)
    var landmark: String
        get() = str("landmark")
        set(v) = put("landmark", v)
    var fullAddress: String
        get() = str("full_address")
        set(v) = put("full_address", v)
    var lat: Double?
        get() = getD("lat")
        set(v) = putD("lat", v)
    var lng: Double?
        get() = getD("lng")
        set(v) = putD("lng", v)

    /** Server batata hai (ADMIN_EMAILS me email ho to true). Sirf Admin tab dikhane ke liye; asli check server par hota hai. */
    var isAdmin: Boolean
        get() = sp.getBoolean("is_admin", false)
        set(v) = sp.edit().putBoolean("is_admin", v).apply()

    /** Dukaan ka aakhri jana hua status (PENDING/APPROVED/REJECTED) - approve hone par "badhai" dikhane ke liye. */
    var lastStoreStatus: String
        get() = str("last_store_status")
        set(v) = put("last_store_status", v)

    val loggedIn: Boolean get() = token != null
    /** Customer profile complete = phone + location saved */
    val hasProfile: Boolean get() = userPhone.isNotEmpty() && lat != null && lng != null

    fun saveUser(u: User) {
        userId = u.id
        userName = u.name ?: ""
        userEmail = u.email ?: ""
        userPhone = u.phone ?: ""
        userPhoto = u.photoUrl ?: ""
        area = u.areaName ?: ""
        landmark = u.landmark ?: ""
        fullAddress = u.fullAddress ?: ""
        lat = u.latitude
        lng = u.longitude
    }

    /** Short text for the home header */
    fun areaLabel(): String = when {
        area.isNotEmpty() -> area
        fullAddress.isNotEmpty() -> fullAddress.take(40)
        else -> tr("My location", "मेरी लोकेशन")
    }

    fun logout() {
        val keepFcm = fcmToken
        val keepLang = sp.getString("lang", null)   // logout par bhasha na badle
        sp.edit().clear().apply()
        com.mohallamart.app.util.OfflineCache.clear()
        if (secure !== sp) secure.edit().clear().apply()
        fcmToken = keepFcm
        if (keepLang != null) sp.edit().putString("lang", keepLang).apply()
    }
}
