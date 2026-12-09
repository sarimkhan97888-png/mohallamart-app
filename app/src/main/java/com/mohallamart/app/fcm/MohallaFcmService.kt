package com.mohallamart.app.fcm

import android.content.Intent
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.mohallamart.app.data.FcmIn
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.ui.customer.MainActivity
import com.mohallamart.app.ui.customer.OrderTrackingActivity
import com.mohallamart.app.ui.store.StorePanelActivity
import com.mohallamart.app.util.Notifs
import com.mohallamart.app.util.Voice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Server data-only push: type = NEW_ORDER | ADMIN_SUPPORT | ORDER_CANCELLED | ORDER_UPDATE | STORE_APPROVED | STORE_REJECTED */
class MohallaFcmService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        Net.init(applicationContext)
        Net.prefs.fcmToken = token
        if (Net.prefs.loggedIn) CoroutineScope(Dispatchers.IO).launch { apiCall { Net.api.saveFcm(FcmIn(token)) } }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        Net.init(applicationContext)
        if (!Net.prefs.loggedIn) return
        val d = message.data
        val title = d["title"] ?: return
        val body = d["body"] ?: ""
        val orderId = d["order_id"]?.toLongOrNull() ?: 0L
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP

        when (d["type"]) {
            "NEW_ORDER" -> {
                if (!Notifs.markNotified(this, orderId)) return      // backup-listener ne pehle hi bata diya
                val i = Intent(this, StorePanelActivity::class.java).addFlags(flags)
                Notifs.show(this, 1_000_000 + orderId.toInt(), title, body, Notifs.CH_ORDERS, i)
                Voice.speakNewOrder(applicationContext)
            }
            "ORDER_CANCELLED" -> {
                val i = Intent(this, StorePanelActivity::class.java).addFlags(flags)
                Notifs.show(this, 2_000_000 + orderId.toInt(), title, body, Notifs.CH_UPDATES, i)
            }
            "ORDER_UPDATE" -> {
                val i = Intent(this, OrderTrackingActivity::class.java)
                    .putExtra(OrderTrackingActivity.EXTRA_ID, orderId).addFlags(flags)
                Notifs.show(this, 3_000_000 + orderId.toInt(), title, body, Notifs.CH_UPDATES, i)
            }
            "ADMIN_NEW_STORE", "ADMIN_SUPPORT" -> {
                val i = Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, "admin").addFlags(flags)
                Notifs.show(this, 5_000_000 + (System.currentTimeMillis() % 100000).toInt(), title, body, Notifs.CH_ORDERS, i)
            }
            "SUPPORT_REPLY" -> {
                val i = Intent(this, com.mohallamart.app.ui.SupportActivity::class.java).addFlags(flags)
                Notifs.show(this, 6_000_000 + (System.currentTimeMillis() % 100000).toInt(), title, body, Notifs.CH_UPDATES, i)
            }
            else -> { // STORE_APPROVED / STORE_REJECTED
                val i = Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, "profile").addFlags(flags)
                Notifs.show(this, 4_000_000, title, body, Notifs.CH_UPDATES, i)
            }
        }
    }
}
