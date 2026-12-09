package com.mohallamart.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.mohallamart.app.data.Cart
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.httpCode
import com.mohallamart.app.data.userMessage
import com.mohallamart.app.util.errorDialog

/** Har activity isse extend kare: Net/Prefs ready rehte hain (process restart ke baad bhi). */
abstract class BaseActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Net.init(applicationContext)
        super.onCreate(savedInstanceState)
    }

    /** API error dikhao. 401 = session khatam -> login par bhejo. */
    fun fail(e: Throwable) {
        if (e.httpCode() == 401) {
            Net.prefs.logout()
            Cart.clear()
            startActivity(Intent(this, LoginActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        } else errorDialog(e.userMessage())
    }
}
