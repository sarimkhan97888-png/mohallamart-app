package com.mohallamart.app.ui

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.databinding.ActivitySplashBinding
import com.mohallamart.app.util.Integrity
import com.mohallamart.app.util.Lang
import com.mohallamart.app.util.tr

/** App khulte hi logo animation: logo scale+fade, glow pulse, naam upar uthta hua, phir fade se aage. */
class SplashActivity : AppCompatActivity() {
    private lateinit var b: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private var pulse: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        Lang.init(applicationContext)
        setTheme(com.mohallamart.app.R.style.Theme_MohallaMart)   // splash theme sirf shuruaati frame ke liye tha
        super.onCreate(savedInstanceState)
        b = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(b.root)

        if (Integrity.isTampered(this)) {
            MaterialAlertDialogBuilder(this)
                .setTitle(tr("Unsafe app build", "असुरक्षित ऐप संस्करण"))
                .setMessage(tr("This build is not secure. Please install the official MohallaMart app.",
                    "यह संस्करण सुरक्षित नहीं है। कृपया आधिकारिक MohallaMart ऐप इंस्टॉल करें।"))
                .setCancelable(false)
                .setPositiveButton(tr("Close", "बंद करें")) { _, _ -> finishAffinity() }
                .show()
            return
        }
        animate()
        handler.postDelayed({ goNext() }, 1700)
    }

    private fun animate() {
        b.logo.apply { alpha = 0f; scaleX = 0.35f; scaleY = 0.35f; rotation = -12f }
        b.glow.apply { alpha = 0f; scaleX = 0.5f; scaleY = 0.5f }
        b.tvName.apply { alpha = 0f; translationY = 48f }
        b.tvTag.apply { alpha = 0f; translationY = 32f }

        b.logo.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f)
            .setDuration(700).setInterpolator(OvershootInterpolator(1.5f)).start()
        b.glow.animate().alpha(0.9f).scaleX(1.1f).scaleY(1.1f).setDuration(800)
            .setInterpolator(DecelerateInterpolator()).withEndAction {
                pulse = ObjectAnimator.ofPropertyValuesHolder(
                    b.glow,
                    PropertyValuesHolder.ofFloat("scaleX", 1.1f, 1.3f),
                    PropertyValuesHolder.ofFloat("scaleY", 1.1f, 1.3f),
                    PropertyValuesHolder.ofFloat("alpha", 0.9f, 0.45f)
                ).apply {
                    duration = 650
                    repeatMode = ObjectAnimator.REVERSE
                    repeatCount = ObjectAnimator.INFINITE
                    start()
                }
            }.start()
        b.tvName.animate().alpha(1f).translationY(0f).setStartDelay(350).setDuration(500)
            .setInterpolator(DecelerateInterpolator()).start()
        b.tvTag.animate().alpha(1f).translationY(0f).setStartDelay(600).setDuration(500)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    private fun goNext() {
        if (isFinishing) return
        startActivity(Intent(this, LoginActivity::class.java))
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        pulse?.cancel()
    }
}
