package com.mohallamart.app.ui.customer

import com.mohallamart.app.fcm.OrderWatcherService
import com.mohallamart.app.util.slideShow
import com.mohallamart.app.util.tr
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.mohallamart.app.data.StoreInfo
import com.mohallamart.app.util.MmDialog
import kotlinx.coroutines.delay
import com.mohallamart.app.R
import com.mohallamart.app.data.Cart
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.Push
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.ui.admin.AdminFragment
import kotlinx.coroutines.launch
import com.mohallamart.app.databinding.ActivityMainBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.ui.LoginActivity
import com.mohallamart.app.util.Notifs
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show

class MainActivity : BaseActivity() {

    companion object { const val EXTRA_TAB = "tab" }

    private lateinit var b: ActivityMainBinding
    private val cartListener: () -> Unit = { updateCartBar() }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Net.prefs.loggedIn) {
            startActivity(Intent(this, LoginActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish(); return
        }
        if (!Net.prefs.hasProfile) {
            startActivity(Intent(this, ProfileSetupActivity::class.java))
            finish(); return
        }
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        Notifs.ensureChannels(this)

        b.nav.setOnItemSelectedListener { item ->
            val f: Fragment = when (item.itemId) {
                R.id.nav_stores -> StoresFragment()
                R.id.nav_orders -> OrdersFragment()
                R.id.nav_profile -> ProfileFragment()
                R.id.nav_admin -> AdminFragment()
                else -> HomeFragment()
            }
            supportFragmentManager.beginTransaction().replace(R.id.container, f).commit()
            true
        }
        b.nav.menu.findItem(R.id.nav_admin).isVisible = Net.prefs.isAdmin
        if (savedInstanceState == null) {
            b.nav.selectedItemId = when {
                intent.getStringExtra(EXTRA_TAB) == "profile" -> R.id.nav_profile
                intent.getStringExtra(EXTRA_TAB) == "admin" && Net.prefs.isAdmin -> R.id.nav_admin
                else -> R.id.nav_home
            }
        }
        refreshAdminFlag()
        b.cartBar.setOnClickListener { startActivity(Intent(this, CartActivity::class.java)) }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        Push.sync(lifecycleScope)
        watchApproval()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!::b.isInitialized) return
        when {
            intent.getStringExtra(EXTRA_TAB) == "profile" -> b.nav.selectedItemId = R.id.nav_profile
            intent.getStringExtra(EXTRA_TAB) == "admin" && Net.prefs.isAdmin -> b.nav.selectedItemId = R.id.nav_admin
        }
    }

    override fun onStart() {
        super.onStart()
        if (::b.isInitialized) { Cart.addListener(cartListener); updateCartBar() }
    }

    override fun onStop() {
        super.onStop()
        Cart.removeListener(cartListener)
    }

    /** Admin tab dikhana hai ya nahi: server se pooch ke (email ADMIN_EMAILS me hai ya nahi). */
    private fun refreshAdminFlag() {
        lifecycleScope.launch {
            apiCall { Net.api.me() }.onSuccess { me ->
                Net.prefs.isAdmin = me.isAdmin
                OrderWatcherService.sync(this@MainActivity, me.store?.status == "APPROVED" && me.store.isOpen)
                b.nav.menu.findItem(R.id.nav_admin).isVisible = me.isAdmin
            }
        }
    }

    /**
     * Dukaan ki request PENDING ho to har 10 sec status dekho (app khula ho tab).
     * PENDING -> APPROVED/REJECTED hote hi popup + notification, push/email na bhi aaye to.
     */
    private fun watchApproval() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    val r = apiCall { Net.api.me() }
                    var pending = true      // network fail par bhi polling chalti rahe
                    r.onSuccess { me ->
                        val st = me.store?.status ?: ""
                        pending = st == "PENDING"
                        if (st.isEmpty()) pending = false
                        val prev = Net.prefs.lastStoreStatus
                        Net.prefs.lastStoreStatus = st
                        if (prev == "PENDING" && me.store != null && (st == "APPROVED" || st == "REJECTED")) announceDecision(me.store)
                    }
                    if (!pending) break
                    delay(10_000)
                }
            }
        }
    }

    private fun announceDecision(s: StoreInfo) {
        val ok = s.status == "APPROVED"
        val title = if (ok) tr("🎉 Your shop is approved!", "🎉 आपकी दुकान मंज़ूर हो गई!")
                    else tr("Shop request rejected", "दुकान का अनुरोध अस्वीकार हुआ")
        val body = if (ok) tr("'${s.shopName}' is live. Open your shop panel from Profile.", "'${s.shopName}' शुरू हो गई। प्रोफ़ाइल से अपना दुकान पैनल खोलें।")
                   else tr("Reason: ${s.rejectReason ?: "-"}", "कारण: ${s.rejectReason ?: "-"}")
        Notifs.show(this, 4_000_000, title, body, Notifs.CH_UPDATES,
            Intent(this, MainActivity::class.java).putExtra(EXTRA_TAB, "profile").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        MmDialog.show(this, if (ok) "🎉" else "😕", title.removePrefix("🎉 "), body, tr("OK", "ठीक है"), danger = !ok)
        if (ok) OrderWatcherService.sync(this, s.isOpen)
        // Profile tab khula ho to naya status dikhao
        if (supportFragmentManager.findFragmentById(R.id.container) is ProfileFragment)
            supportFragmentManager.beginTransaction().replace(R.id.container, ProfileFragment()).commitAllowingStateLoss()
    }

    private fun updateCartBar() {
        val n = Cart.count()
        b.cartBar.slideShow(n > 0)
        if (n > 0) b.tvCartInfo.text = tr("🛒 $n item(s) • ${rupee(Cart.subtotal())}  (${Cart.shopName})", "🛒 $n सामान • ${rupee(Cart.subtotal())}  (${Cart.shopName})")
    }
}
