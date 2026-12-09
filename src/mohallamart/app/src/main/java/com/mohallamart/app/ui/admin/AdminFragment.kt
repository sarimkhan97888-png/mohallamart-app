package com.mohallamart.app.ui.admin

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.mohallamart.app.R
import com.mohallamart.app.data.AdminOrderRow
import com.mohallamart.app.data.AdminStats
import com.mohallamart.app.data.AdminStoreRow
import com.mohallamart.app.data.AdminUserRow
import com.mohallamart.app.data.BlockIn
import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.MmDialog
import com.mohallamart.app.util.toast
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.SupportRow
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ItemAdminSupportBinding
import com.mohallamart.app.util.dial
import com.mohallamart.app.databinding.FragmentAdminBinding
import com.mohallamart.app.databinding.ItemAdminOrderBinding
import com.mohallamart.app.databinding.ItemAdminStoreBinding
import com.mohallamart.app.databinding.ItemAdminUserBinding
import com.mohallamart.app.databinding.ItemStatBinding
import com.mohallamart.app.ui.fail
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.loadUrl
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.statusBg
import com.mohallamart.app.util.statusText
import com.mohallamart.app.util.tr
import kotlinx.coroutines.launch

/** Admin tab: Dashboard | Requests | Stores | Rejected | Users | Orders. Sirf ADMIN_EMAILS wale ko dikhta hai. */
class AdminFragment : Fragment() {
    private var _b: FragmentAdminBinding? = null
    private val b get() = _b!!

    private val keys = listOf("dash", "pending", "approved", "rejected", "users", "orders", "support")

    private val storeAdapter = SimpleAdapter<AdminStoreRow, ItemAdminStoreBinding>(ItemAdminStoreBinding::inflate) { v, s, _ -> bindStore(v, s) }
    private val userAdapter = SimpleAdapter<AdminUserRow, ItemAdminUserBinding>(ItemAdminUserBinding::inflate) { v, u, _ -> bindUser(v, u) }
    private val supportAdapter = SimpleAdapter<SupportRow, ItemAdminSupportBinding>(ItemAdminSupportBinding::inflate) { v, m, _ -> bindSupport(v, m) }
    private val orderAdapter = SimpleAdapter<AdminOrderRow, ItemAdminOrderBinding>(ItemAdminOrderBinding::inflate) { v, o, _ -> bindOrder(v, o) }

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        _b = FragmentAdminBinding.inflate(i, c, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        b.tvHeader.text = tr("Admin panel", "एडमिन पैनल")
        if (arguments?.getBoolean("embedded") == true) b.tvHeader.show(false)   // Admin screen ka apna header hai
        listOf(
            tr("📊 Dashboard", "📊 डैशबोर्ड"), tr("🆕 Requests", "🆕 अनुरोध"), tr("🏪 Shops", "🏪 दुकानें"),
            tr("❌ Rejected", "❌ अस्वीकृत"), tr("👥 Users", "👥 उपयोगकर्ता"), tr("🧾 Orders", "🧾 ऑर्डर"), tr("💬 Support", "💬 सहायता")
        ).forEach { b.tabs.addTab(b.tabs.newTab().setText(it)) }
        b.rv.layoutManager = LinearLayoutManager(requireContext())
        // pull-to-refresh tabhi jab list/scroll sabse upar ho
        b.swipe.setOnChildScrollUpCallback { _, _ ->
            if (b.statsScroll.visibility == View.VISIBLE) b.statsScroll.canScrollVertically(-1) else b.rv.canScrollVertically(-1)
        }
        b.swipe.setOnRefreshListener { load() }
        b.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) { switchTab() }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) { load() }
        })
        switchTab()
    }

    override fun onResume() {
        super.onResume()
        if (_b != null) load()      // detail screen se wapas aane par naya data
    }

    private fun key() = keys[b.tabs.selectedTabPosition.coerceAtLeast(0)]

    private fun switchTab() {
        val dash = key() == "dash"
        b.statsScroll.show(dash)
        b.rv.show(!dash)
        b.tvEmpty.show(false)
        when (key()) {
            "pending", "approved", "rejected" -> b.rv.adapter = storeAdapter
            "users" -> b.rv.adapter = userAdapter
            "orders" -> b.rv.adapter = orderAdapter
            "support" -> b.rv.adapter = supportAdapter
        }
        load()
    }

    private fun load() {
        if (_b == null) return
        val k = key()
        b.swipe.isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            when (k) {
                "dash" -> apiCall { Net.api.adminStats() }.onSuccess { showStats(it) }.onFailure { if (_b != null) fail(it) }
                "pending", "approved", "rejected" -> {
                    val st = k.uppercase()
                    apiCall { Net.api.adminStores(st) }.onSuccess { storeAdapter.items = it; empty(it.isEmpty(), tr("No shops here.", "यहाँ कोई दुकान नहीं।")) }
                        .onFailure { if (_b != null) fail(it) }
                }
                "users" -> apiCall { Net.api.adminUsers() }.onSuccess { userAdapter.items = it; empty(it.isEmpty(), tr("No users yet.", "अभी कोई उपयोगकर्ता नहीं।")) }
                    .onFailure { if (_b != null) fail(it) }
                "support" -> apiCall { Net.api.adminSupport("OPEN") }.onSuccess { supportAdapter.items = it; empty(it.isEmpty(), tr("No open messages 🎉", "कोई खुला संदेश नहीं 🎉")) }
                    .onFailure { if (_b != null) fail(it) }
                "orders" -> apiCall { Net.api.adminOrders() }.onSuccess { orderAdapter.items = it; empty(it.isEmpty(), tr("No orders yet.", "अभी कोई ऑर्डर नहीं।")) }
                    .onFailure { if (_b != null) fail(it) }
            }
            if (_b != null) b.swipe.isRefreshing = false
        }
    }

    private fun empty(isEmpty: Boolean, text: String) {
        if (_b == null) return
        b.tvEmpty.text = text
        b.tvEmpty.show(isEmpty)
    }

    // ---------------- dashboard ----------------
    private fun showStats(s: AdminStats) {
        if (_b == null) return
        val box = b.statsBox
        box.removeAllViews()
        fun section(title: String) {
            box.addView(TextView(requireContext()).apply {
                text = title; textSize = 16f; setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(10, 22, 10, 6)
            })
        }
        fun card(parent: LinearLayout, label: String, value: String) {
            val v = ItemStatBinding.inflate(layoutInflater, parent, false)
            v.tvValue.text = value
            v.tvLabel.text = label
            parent.addView(v.root)
        }
        fun row(l1: String, v1: String, l2: String? = null, v2: String? = null) {
            val r = LinearLayout(requireContext()).apply { orientation = LinearLayout.HORIZONTAL }
            card(r, l1, v1)
            if (l2 != null && v2 != null) card(r, l2, v2)
            else r.addView(View(requireContext()), LinearLayout.LayoutParams(0, 1, 1f))
            box.addView(r)
        }
        section(tr("Users", "उपयोगकर्ता"))
        row(tr("Total users", "कुल उपयोगकर्ता"), "${s.users}", tr("Joined today", "आज जुड़े"), "${s.usersToday}")
        section(tr("Shops", "दुकानें"))
        row(tr("Pending requests", "लंबित अनुरोध"), "${s.storesPending}", tr("Approved shops", "मंज़ूर दुकानें"), "${s.storesApproved}")
        row(tr("Online now", "अभी ऑनलाइन"), "${s.storesOnline}", tr("Rejected", "अस्वीकृत"), "${s.storesRejected}")
        section(tr("Products", "प्रोडक्ट"))
        row(tr("Total products", "कुल प्रोडक्ट"), "${s.products}", tr("Out of stock", "स्टॉक खत्म"), "${s.outOfStock}")
        section(tr("Orders", "ऑर्डर"))
        row(tr("Total orders", "कुल ऑर्डर"), "${s.orders}", tr("Today", "आज"), "${s.ordersToday}")
        row(tr("In progress", "चालू"), "${s.ordersActive}", tr("Delivered", "डिलीवर हुए"), "${s.ordersDelivered}")
        row(tr("Cancelled", "रद्द"), "${s.ordersCancelled}")
        section(tr("Sales (delivered orders)", "बिक्री (डिलीवर हुए ऑर्डर)"))
        row(tr("Total sales", "कुल बिक्री"), rupee(s.revenue.toInt()), tr("Today's sales", "आज की बिक्री"), rupee(s.revenueToday.toInt()))
    }

    // ---------------- rows ----------------
    private fun storeBadge(status: String?): Pair<String, Int> = when (status) {
        "APPROVED" -> tr("Approved", "मंज़ूर") to R.drawable.bg_badge_open
        "REJECTED" -> tr("Rejected", "अस्वीकृत") to R.drawable.bg_badge_closed
        else -> tr("Pending", "लंबित") to R.drawable.bg_badge_wait
    }

    private fun bindStore(v: ItemAdminStoreBinding, s: AdminStoreRow) {
        v.img.loadUrl(s.shopPhotoUrl)
        v.tvName.text = s.shopName
        v.tvOwner.text = "👤 ${s.ownerName ?: ""} • ${s.ownerEmail ?: ""}"
        v.tvInfo.text = "📞 ${s.phone ?: ""} • 📍 ${s.address ?: ""}"
        val (txt, bg) = storeBadge(s.status)
        v.tvBadge.text = txt
        v.tvBadge.setBackgroundResource(bg)
        v.tvCounts.show(s.status == "APPROVED")
        v.tvCounts.text = (if (s.isOpen) tr("🟢 Online", "🟢 ऑनलाइन") else tr("🔴 Offline", "🔴 ऑफ़लाइन")) +
            " • ${s.productCount} " + tr("products", "प्रोडक्ट") +
            " • ${s.outOfStock} " + tr("out of stock", "स्टॉक खत्म") +
            " • ${s.orderCount} " + tr("orders", "ऑर्डर")
        v.root.setOnClickListener {
            startActivity(Intent(requireContext(), AdminStoreDetailActivity::class.java)
                .putExtra(AdminStoreDetailActivity.EXTRA_ID, s.id))
        }
    }

    private fun bindUser(v: ItemAdminUserBinding, u: AdminUserRow) {
        v.tvName.text = u.name ?: tr("(no name)", "(नाम नहीं)")
        v.tvEmail.text = u.email ?: ""
        v.tvInfo.text = listOf(
            u.phone?.let { "📞 $it" }, u.areaName?.takeIf { it.isNotBlank() }?.let { "📍 $it" },
            tr("Joined", "जुड़े") + " " + u.createdAt.prettyTime()
        ).filterNotNull().joinToString(" • ")
        v.tvOrders.text = "🧾 ${u.orderCount} " + tr("orders", "ऑर्डर")
        val blocked = u.blocked == true
        v.tvBadge.show(blocked || u.storeStatus != null)
        if (blocked) {
            v.tvBadge.text = tr("🚫 Blocked", "🚫 ब्लॉक")
            v.tvBadge.setBackgroundResource(R.drawable.bg_badge_closed)
        } else if (u.storeStatus != null) {
            val (txt, bg) = storeBadge(u.storeStatus)
            v.tvBadge.text = "🏪 $txt"
            v.tvBadge.setBackgroundResource(bg)
        }
        v.btnBlock.text = if (blocked) tr("Unblock user", "ब्लॉक हटाएँ") else tr("Block user", "यूज़र ब्लॉक करें")
        v.btnBlock.setTextColor(requireContext().getColor(if (blocked) R.color.mm_primary else R.color.mm_red))
        v.btnBlock.iconTint = android.content.res.ColorStateList.valueOf(requireContext().getColor(if (blocked) R.color.mm_primary else R.color.mm_red))
        v.btnBlock.setOnClickListener {
            MmDialog.show(requireContext(), if (blocked) "✅" else "🚫",
                if (blocked) tr("Unblock this user?", "इस यूज़र का ब्लॉक हटाएँ?") else tr("Block this user?", "इस यूज़र को ब्लॉक करें?"),
                (u.name ?: u.email ?: "") + "\n" + if (blocked) tr("They will be able to use the app again.", "वह फिर से ऐप इस्तेमाल कर सकेगा।")
                else tr("They won't be able to use the app until you unblock them.", "आपके अनब्लॉक करने तक वह ऐप इस्तेमाल नहीं कर सकेगा।"),
                if (blocked) tr("Yes, unblock", "हाँ, अनब्लॉक करें") else tr("Yes, block", "हाँ, ब्लॉक करें"),
                tr("No", "नहीं"), danger = !blocked) { setBlocked(u, !blocked) }
        }
    }

    private fun setBlocked(u: AdminUserRow, block: Boolean) {
        val ld = Loading.show(requireContext(), tr("Please wait…", "कृपया रुकें…"))
        viewLifecycleOwner.lifecycleScope.launch {
            val r = apiCall { if (block) Net.api.adminBlockUser(u.id, BlockIn()) else Net.api.adminUnblockUser(u.id) }
            ld.dismiss()
            if (_b == null) return@launch
            r.onSuccess { requireContext().toast(tr("Done ✅", "हो गया ✅")); load() }.onFailure { fail(it) }
        }
    }

    private fun bindOrder(v: ItemAdminOrderBinding, o: AdminOrderRow) {
        v.tvCode.text = o.orderCode
        v.tvStatus.text = statusText(o.orderStatus)
        v.tvStatus.setBackgroundResource(statusBg(o.orderStatus))
        v.tvInfo.text = "🏪 ${o.shopName ?: ""} • 👤 ${o.customerName ?: ""}"
        val pay = when (o.paymentMethod) { "UPI" -> " • UPI"; "CASH" -> " • " + tr("Cash", "कैश"); else -> "" }
        v.tvTotal.text = "${rupee(o.totalAmount)}$pay • ${o.createdAt.prettyTime()}"
    }

    private fun bindSupport(v: ItemAdminSupportBinding, m: SupportRow) {
        val icon = when (m.category) { "PAYMENT" -> "💳"; "ORDER" -> "🛍️"; else -> "💬" }
        v.tvWho.text = m.userName ?: tr("(no name)", "(नाम नहीं)")
        v.tvTopic.text = "$icon ${m.category}"
        v.tvContact.text = listOfNotNull(m.userEmail, m.userPhone?.let { "📞 $it" }, m.orderCode?.let { "#$it" }, m.createdAt.prettyTime()).joinToString(" • ")
        v.tvMsg.text = m.message
        v.btnCall.text = tr("📞 Call", "📞 कॉल")
        v.btnCall.show(!m.userPhone.isNullOrBlank())
        v.btnCall.setOnClickListener { requireContext().dial(m.userPhone) }
        v.btnReply.text = "✉️ " + tr("Reply to user", "यूज़र को जवाब दें")
        v.btnReply.setOnClickListener { replyDialog(m) }
        v.btnDone.text = tr("✅ Mark done", "✅ हल हुआ")
        v.btnDone.setOnClickListener {
            v.btnDone.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                apiCall { Net.api.adminSupportDone(m.id) }
                    .onSuccess { if (_b != null) { supportAdapter.items = supportAdapter.items.filter { x -> x.id != m.id }; empty(supportAdapter.items.isEmpty(), tr("No open messages 🎉", "कोई खुला संदेश नहीं 🎉")) } }
                    .onFailure { v.btnDone.isEnabled = true; if (_b != null) fail(it) }
            }
        }
    }

    /** Admin jawab likhe -> user ko push + uske support chat me dikhta hai. */
    private fun replyDialog(m: SupportRow) {
        val ctx = requireContext()
        val et = android.widget.EditText(ctx).apply {
            hint = tr("Write your reply…", "अपना जवाब लिखें…")
            minLines = 3; maxLines = 6
            filters = arrayOf(android.text.InputFilter.LengthFilter(1000))
            setPadding(40, 30, 40, 30)
            setBackgroundResource(com.mohallamart.app.R.drawable.bg_search_white)
        }
        val box = android.widget.FrameLayout(ctx).apply { setPadding(48, 8, 48, 0); addView(et) }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
            .setTitle("✉️ " + (m.userName ?: ""))
            .setMessage(m.message)
            .setView(box)
            .setPositiveButton(tr("Send reply", "जवाब भेजें")) { _, _ ->
                val t = et.text.toString().trim()
                if (t.length < 2) { ctx.toast(tr("Write a reply first", "पहले जवाब लिखें")); return@setPositiveButton }
                viewLifecycleOwner.lifecycleScope.launch {
                    apiCall { Net.api.adminSupportReply(m.id, com.mohallamart.app.data.SupportReplyIn(t)) }
                        .onSuccess {
                            if (_b != null) {
                                ctx.toast(tr("Reply sent ✅", "जवाब भेज दिया ✅"))
                                supportAdapter.items = supportAdapter.items.filter { x -> x.id != m.id }
                                empty(supportAdapter.items.isEmpty(), tr("No open messages 🎉", "कोई खुला संदेश नहीं 🎉"))
                            }
                        }
                        .onFailure { if (_b != null) fail(it) }
                }
            }
            .setNegativeButton(tr("Cancel", "रद्द करें"), null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
