package com.mohallamart.app.ui.store

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.R
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.StoreSession
import com.mohallamart.app.data.StoreUpdateIn
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityStorePanelBinding
import com.mohallamart.app.fcm.OrderWatcherService
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.show
import com.mohallamart.app.util.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Dukaan-daar panel: Orders | Products | Profile + Online/Offline switch + naye-order badge. */
class StorePanelActivity : BaseActivity() {
    private lateinit var b: ActivityStorePanelBinding
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityStorePanelBinding.inflate(layoutInflater)
        setContentView(b.root)
        // purane fragments (process restart ke baad) hata do, store load hone ke baad naye banenge
        if (savedInstanceState != null) {
            supportFragmentManager.fragments.forEach { supportFragmentManager.beginTransaction().remove(it).commitNow() }
        }
        b.swOnline.setOnClickListener { toggleOnline() }
        load()
    }

    private fun load() {
        b.progress.show(true)
        lifecycleScope.launch {
            apiCall { Net.api.myStore() }
                .onSuccess { st ->
                    if (st.status != "APPROVED") {
                        errorDialog(tr("Your shop is not approved yet.", "आपकी दुकान अभी मंज़ूर नहीं हुई है।"))
                        finish()
                    } else {
                        StoreSession.store = st
                        refreshHeader()
                        setupNav()
                        startBadgePolling()
                    }
                }
                .onFailure { fail(it) }
            b.progress.show(false)
        }
    }

    private fun setupNav() {
        b.nav.setOnItemSelectedListener { item ->
            val f: Fragment = when (item.itemId) {
                R.id.snav_products -> StoreProductsFragment()
                R.id.snav_add -> StoreProductsFragment.newAddMode()
                R.id.snav_profile -> StoreProfileFragment()
                else -> StoreOrdersFragment()
            }
            supportFragmentManager.beginTransaction().replace(R.id.container, f).commit()
            true
        }
        b.nav.selectedItemId = R.id.snav_orders
    }

    /** Orders tab par "naye orders" ka laal badge (kisi bhi tab se dikhta hai). */
    fun setOrdersBadge(n: Int) {
        val badge = b.nav.getOrCreateBadge(R.id.snav_orders)
        badge.isVisible = n > 0
        badge.number = n
    }

    private fun startBadgePolling() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    apiCall { Net.api.storeOrders("new") }.onSuccess { setOrdersBadge(it.size) }
                    delay(12_000)
                }
            }
        }
    }

    fun refreshHeader() {
        val s = StoreSession.store ?: return
        b.tvShopName.text = s.shopName
        b.swOnline.isEnabled = true
        b.swOnline.isChecked = s.isOpen
        b.tvOnline.text = if (s.isOpen) tr("🟢 Shop ONLINE — customers can order", "🟢 दुकान ऑनलाइन — ग्राहक ऑर्डर कर सकते हैं") else tr("🔴 Shop OFFLINE — no orders right now", "🔴 दुकान ऑफ़लाइन — अभी ऑर्डर नहीं आएँगे")
        OrderWatcherService.sync(this, s.isOpen)      // online = backup listener chalu, offline = band
    }

    private fun toggleOnline() {
        val want = b.swOnline.isChecked
        b.swOnline.isEnabled = false
        lifecycleScope.launch {
            apiCall { Net.api.updateStore(StoreUpdateIn(isOpen = want)) }
                .onSuccess { StoreSession.store = it; if (want) prepareAlerts() }
                .onFailure { fail(it) }
            refreshHeader()   // server ki asli value dikhao (fail hua to switch wapas)
        }
    }

    /** Online hote hi: notification permission + (ek baar) battery setting samjhao, taaki order alert miss na ho. */
    private fun prepareAlerts() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        val sp = getSharedPreferences("mm_prefs", MODE_PRIVATE)
        if (!sp.getBoolean("battery_prompt_shown", false)) {
            sp.edit().putBoolean("battery_prompt_shown", true).apply()
            MaterialAlertDialogBuilder(this)
                .setTitle(tr("Don't miss any order 🔔", "कोई ऑर्डर मिस न हो 🔔"))
                .setMessage(tr("For loud alerts even when the screen is off, allow MohallaMart to run in the background (set Battery → Unrestricted).",
                    "स्क्रीन बंद होने पर भी तेज़ अलर्ट के लिए MohallaMart को बैकग्राउंड में चलने दें (बैटरी → Unrestricted)।"))
                .setPositiveButton(tr("Open settings", "सेटिंग्स खोलें")) { _, _ ->
                    try {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    } catch (e: Exception) {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                    }
                }
                .setNegativeButton(tr("Later", "बाद में"), null)
                .show()
        }
    }
}
