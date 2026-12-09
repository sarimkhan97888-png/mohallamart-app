package com.mohallamart.app.fcm

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mohallamart.app.R
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.Order
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.data.httpCode
import com.mohallamart.app.ui.store.StorePanelActivity
import com.mohallamart.app.util.Notifs
import com.mohallamart.app.util.Voice
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Backup listener: dukaan ONLINE ho to har 8 sec naye orders dekhta hai.
 * Push (Firebase) na bhi chale tab bhi awaaz + notification aayega.
 */
class OrderWatcherService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    companion object {
        private const val NOTIF_ID = 77
        /** run=true: chalu, false: band. Activity foreground me ho tabhi chalu karo (Android 12+ rule). */
        fun sync(ctx: Context, run: Boolean) {
            val i = Intent(ctx, OrderWatcherService::class.java)
            try {
                if (run) ContextCompat.startForegroundService(ctx, i) else ctx.stopService(i)
            } catch (e: Exception) { /* background se start nahi ho sakta; app khulne par dobara chalega */ }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Net.init(applicationContext)
        Notifs.ensureChannels(this)
        val open = PendingIntent.getActivity(this, 0, Intent(this, StorePanelActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, Notifs.CH_WATCH)
            .setSmallIcon(R.drawable.ic_store)
            .setContentTitle(tr("🟢 Your shop is online", "🟢 आपकी दुकान ऑनलाइन है"))
            .setContentText(tr("Listening for new orders", "नए ऑर्डर सुन रहे हैं"))
            .setOngoing(true).setContentIntent(open).setPriority(NotificationCompat.PRIORITY_LOW).build()
        ServiceCompat.startForeground(this, NOTIF_ID, n,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        if (job == null) job = scope.launch { loop() }
        return START_STICKY
    }

    private suspend fun loop() {
        while (scope.isActive) {
            if (!Net.prefs.loggedIn) { stopSelf(); return }
            val r = apiCall { Net.api.storeOrders("new") }
            r.onSuccess { list -> list.forEach { if (Notifs.markNotified(applicationContext, it.id)) alert(it) } }
            r.onFailure { if (it.httpCode() == 401 || it.httpCode() == 403) { stopSelf(); return } }
            delay(8_000)
        }
    }

    private fun alert(o: Order) {
        val i = Intent(this, StorePanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        Notifs.show(this, 1_000_000 + o.id.toInt(), tr("🛎️ New order received!", "🛎️ नया ऑर्डर आया है!"),
            "${o.orderCode} • ${rupee(o.totalAmount)} • ${o.customerName ?: ""}", Notifs.CH_ORDERS, i)
        Handler(Looper.getMainLooper()).post { Voice.speakNewOrder(applicationContext) }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
