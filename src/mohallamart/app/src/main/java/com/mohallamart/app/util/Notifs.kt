package com.mohallamart.app.util

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mohallamart.app.R
import java.util.Locale

object Notifs {
    const val CH_ORDERS = "orders_alert_v2"
    const val CH_UPDATES = "updates_v1"
    const val CH_WATCH = "watcher_v1"

    private fun soundUri(ctx: Context): Uri = Uri.parse("android.resource://${ctx.packageName}/${R.raw.new_order}")

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("orders_alert_v1")      // purani (bina awaaz wali) channel hatao
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        nm.createNotificationChannel(NotificationChannel(CH_ORDERS, tr("New orders", "नए ऑर्डर"), NotificationManager.IMPORTANCE_HIGH).apply {
            description = tr("Loud alert when a new order arrives", "नया ऑर्डर आने पर तेज़ अलर्ट")
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 700)
            enableLights(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setSound(soundUri(ctx), attrs)
        })
        nm.createNotificationChannel(NotificationChannel(CH_UPDATES, tr("Order & shop updates", "ऑर्डर और दुकान की सूचनाएँ"), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_WATCH, tr("Shop is online", "दुकान ऑनलाइन"), NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
        })
    }

    /** Ek order ka alert ek hi baar (FCM aur backup-listener dono aayein to bhi). true = pehli baar. */
    @Synchronized
    fun markNotified(ctx: Context, orderId: Long): Boolean {
        val sp = ctx.applicationContext.getSharedPreferences("mm_notified", Context.MODE_PRIVATE)
        val set = sp.getStringSet("ids", emptySet())!!.toMutableSet()
        if (!set.add(orderId.toString())) return false
        val trimmed = if (set.size > 150) set.toList().takeLast(100).toSet() else set
        sp.edit().putStringSet("ids", trimmed).apply()
        return true
    }

    @SuppressLint("MissingPermission")
    fun show(ctx: Context, id: Int, title: String, body: String, channel: String, target: Intent) {
        ensureChannels(ctx)
        val pi = PendingIntent.getActivity(ctx, id, target, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val loud = channel == CH_ORDERS
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_store)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setCategory(if (loud) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(if (loud) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_DEFAULT)
        if (loud && Build.VERSION.SDK_INT < 26) {      // purane Android me awaaz builder se
            b.setSound(soundUri(ctx)).setVibrate(longArrayOf(0, 500, 250, 500, 250, 700))
        }
        try { NotificationManagerCompat.from(ctx).notify(id, b.build()) } catch (e: SecurityException) { /* permission nahi */ }
    }

    /** Store profile ka "Test alert" button: asli order jaisa notification + awaaz + bolkar. */
    fun testAlert(ctx: Context) {
        show(ctx, 999_001, tr("🛎️ Test: new order received!", "🛎️ टेस्ट: नया ऑर्डर आया है!"),
            tr("If you can hear this, alerts are working.", "अगर आपको ये सुनाई दे रहा है तो अलर्ट सही चल रहे हैं।"),
            CH_ORDERS, Intent(ctx, com.mohallamart.app.ui.store.StorePanelActivity::class.java))
        Voice.speakNewOrder(ctx)
    }
}

/** Naye order par bolkar batata hai (Hindi voice mile to Hindi, warna English). */
object Voice {
    fun speakNewOrder(ctx: Context) {
        var tts: TextToSpeech? = null
        tts = TextToSpeech(ctx.applicationContext) { status ->
            val t = tts ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) { t.shutdown(); return@TextToSpeech }
            val wantHi = Lang.isHi
            val ok = if (wantHi) t.setLanguage(Locale("hi", "IN")) else t.setLanguage(Locale.ENGLISH)
            val text = if (wantHi && ok != TextToSpeech.LANG_MISSING_DATA && ok != TextToSpeech.LANG_NOT_SUPPORTED) {
                "नया ऑर्डर आया है। नया ऑर्डर आया है।"
            } else {
                t.setLanguage(Locale.ENGLISH)
                "New order received. New order received."
            }
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { t.shutdown() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { t.shutdown() }
            })
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mm_new_order")
        }
    }
}
