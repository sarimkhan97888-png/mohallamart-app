package com.mohallamart.app.data

import com.mohallamart.app.util.tr
import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import com.google.gson.JsonParser
import com.mohallamart.app.BuildConfig
import com.mohallamart.app.util.Lang
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, message: String) : Exception(message)

object Net {
    @Volatile private var inited = false
    lateinit var prefs: Prefs
    lateinit var api: ApiService
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Synchronized
    fun init(ctx: Context) {
        if (inited) return
        prefs = Prefs(ctx.applicationContext)
        Lang.init(ctx)
        com.mohallamart.app.util.OfflineCache.init(ctx)
        // 60s timeout: free Render/Koyeb server so ke uthta hai (cold start)
        val client = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))   // purana/weak TLS band
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                if (!chain.request().isHttps) throw IOException("HTTPS only")   // kabhi bhi http request nahi jayegi
                val t = prefs.token
                val rb = chain.request().newBuilder().header("Accept-Language", Lang.code)   // server isi bhasha me message deta hai
                if (t != null) rb.header("Authorization", "Bearer $t")
                chain.proceed(rb.build())
            }
            .build()
        api = Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
        inited = true
    }
}

/** Wrap every API call: kabhi crash nahi, hamesha saaf message. */
suspend fun <T> apiCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: HttpException) {
    Result.failure(ApiException(e.code(), parseError(e)))
} catch (e: IOException) {
    Result.failure(ApiException(0, tr("Couldn't connect to the internet or server. Please try again in a while.", "इंटरनेट या सर्वर से कनेक्ट नहीं हो पाया। थोड़ी देर बाद फिर कोशिश करें।")))
} catch (e: Exception) {
    Result.failure(ApiException(-1, tr("Something went wrong. Please try again.", "कुछ गड़बड़ हो गई। कृपया फिर कोशिश करें।")))
}

fun Throwable.userMessage(): String = message ?: tr("Something went wrong. Please try again.", "कुछ गड़बड़ हो गई। कृपया फिर कोशिश करें।")
fun Throwable.httpCode(): Int = (this as? ApiException)?.code ?: -1

private fun parseError(e: HttpException): String = try {
    val body = e.response()?.errorBody()?.string().orEmpty()
    val detail = JsonParser.parseString(body).asJsonObject.get("detail")
    when {
        detail == null -> tr("Server error (${e.code()})", "सर्वर त्रुटि (${e.code()})")
        detail.isJsonPrimitive -> detail.asString
        detail.isJsonArray -> detail.asJsonArray.firstOrNull()?.asJsonObject?.get("msg")?.asString
            ?.removePrefix("Value error, ") ?: tr("Invalid input", "गलत इनपुट")
        else -> tr("Invalid input", "गलत इनपुट")
    }
} catch (x: Exception) {
    tr("Server error (${e.code()})", "सर्वर त्रुटि (${e.code()})")
}

/** Push token ko server se sync karo (Firebase na ho to chupchap skip). */
object Push {
    /** Server ko batao ki user ki bhasha kya hai (push notification usi bhasha me jaye). */
    fun syncLang(scope: CoroutineScope) {
        if (Net.prefs.loggedIn) scope.launch { apiCall { Net.api.saveLang(LangIn(Lang.code)) } }
    }

    fun sync(scope: CoroutineScope) {
        syncLang(scope)
        try {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { t ->
                Net.prefs.fcmToken = t
                if (Net.prefs.loggedIn) scope.launch { apiCall { Net.api.saveFcm(FcmIn(t)) } }
            }
        } catch (e: Exception) { /* Firebase configure nahi hai */ }
    }
}
