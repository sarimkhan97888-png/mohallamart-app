package com.mohallamart.app.ui.admin

import com.mohallamart.app.util.Loading
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.R
import com.mohallamart.app.data.AdminRejectIn
import com.mohallamart.app.data.AdminStoreDetail
import com.mohallamart.app.data.BlockIn
import com.mohallamart.app.util.MmDialog
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityAdminStoreBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.Categories
import com.mohallamart.app.util.loadUrl
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.statusText
import com.mohallamart.app.util.toast
import com.mohallamart.app.util.tr
import kotlinx.coroutines.launch

/** Ek dukaan ki poori jaankari + products + out-of-stock + Approve / Reject. */
class AdminStoreDetailActivity : BaseActivity() {

    companion object { const val EXTRA_ID = "store_id" }

    private lateinit var b: ActivityAdminStoreBinding
    private var storeId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityAdminStoreBinding.inflate(layoutInflater)
        setContentView(b.root)
        storeId = intent.getLongExtra(EXTRA_ID, 0L)
        if (storeId == 0L) { finish(); return }
        load()
    }

    private fun load() {
        b.progress.show(true)
        lifecycleScope.launch {
            apiCall { Net.api.adminStore(storeId) }.onSuccess { render(it) }.onFailure { fail(it) }
            b.progress.show(false)
        }
    }

    private fun render(d: AdminStoreDetail) {
        val s = d.store
        b.ivShop.loadUrl(s.shopPhotoUrl)
        b.ivOwner.loadUrl(s.ownerPhotoUrl)
        b.tvTitle.text = s.shopName
        val (txt, bg) = when (s.status) {
            "APPROVED" -> tr("Approved", "मंज़ूर") to R.drawable.bg_badge_open
            "REJECTED" -> tr("Rejected", "अस्वीकृत") to R.drawable.bg_badge_closed
            else -> tr("Pending", "लंबित") to R.drawable.bg_badge_wait
        }
        b.tvBadge.text = if (s.suspended == true) tr("Suspended", "निलंबित") else txt
        b.tvBadge.setBackgroundResource(if (s.suspended == true) R.drawable.bg_badge_closed else bg)

        val lines = mutableListOf<String>()
        lines += "👤 ${tr("Owner", "मालिक")}: ${s.ownerName ?: ""} (${s.ownerEmail ?: ""})"
        s.ownerPhone?.let { lines += "📞 ${tr("Owner phone", "मालिक का फ़ोन")}: $it" }
        lines += "📞 ${tr("Shop phone", "दुकान का फ़ोन")}: ${s.phone ?: ""}"
        lines += "📍 ${s.address ?: ""}" + (s.famousPlace?.let { " • ⭐ $it" } ?: "")
        lines += "💳 UPI: ${s.upiId ?: tr("— not set yet", "— अभी नहीं डाली")}"
        lines += "🛵 ${tr("Delivery", "डिलीवरी")}: ₹${s.deliveryBaseCharge} + " +
            tr("₹${s.deliveryStepCharge} per ${s.deliveryStepKm} km (max ${s.maxDeliveryKm} km)",
                "हर ${s.deliveryStepKm} किमी का ₹${s.deliveryStepCharge} (अधिकतम ${s.maxDeliveryKm} किमी)")
        lines += "🧾 ${tr("Minimum order", "न्यूनतम ऑर्डर")}: " + (if (s.minOrderAmount > 0) rupee(s.minOrderAmount) else tr("None", "कोई नहीं"))
        lines += "💰 ${tr("Payment", "भुगतान")}: " + listOfNotNull(
            if (s.codEnabled) tr("Cash", "कैश") else null, if (s.onlineQrEnabled) "UPI QR" else null).joinToString(" + ")
        if (s.status == "APPROVED") lines += if (s.isOpen) tr("🟢 Online", "🟢 ऑनलाइन") else tr("🔴 Offline", "🔴 ऑफ़लाइन")
        s.rejectReason?.let { lines += "❌ ${tr("Reason", "कारण")}: $it" }
        if ((s.ratingCount ?: 0) > 0) lines += "⭐ ${"%.1f".format(java.util.Locale.US, s.ratingAvg ?: 0.0)} (${s.ratingCount} ${tr("reviews", "रिव्यू")})"
        if (s.suspended == true) lines += "🚫 ${tr("Suspended by admin", "एडमिन ने निलंबित किया")}" + (s.suspendedReason?.let { ": $it" } ?: "")
        b.tvInfo.text = lines.joinToString("\n")

        b.btnMap.text = tr("📍 View on map", "📍 नक्शे पर देखें")
        b.btnMap.setOnClickListener {
            val la = s.latitude; val ln = s.longitude
            if (la == null || ln == null) return@setOnClickListener
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$la,$ln?q=$la,$ln(${Uri.encode(s.shopName ?: "")})")))
            } catch (e: Exception) {
                toast(tr("No map app found", "कोई मैप ऐप नहीं मिला"))
            }
        }

        b.tvOrders.text = "🧾 " + tr("Orders", "ऑर्डर") + ": " +
            (d.orderStats.joinToString(" • ") { "${statusText(it.orderStatus)}: ${it.n} (₹${it.amount})" }
                .ifEmpty { tr("No orders yet", "अभी कोई ऑर्डर नहीं") })

        val outCount = d.products.count { !it.inStock }
        b.tvProductsTitle.text = "${tr("Products", "प्रोडक्ट")} (${d.products.size})" +
            if (outCount > 0) " • $outCount ${tr("out of stock", "स्टॉक खत्म")}" else ""
        b.productsBox.removeAllViews()
        if (d.products.isEmpty()) {
            b.productsBox.addView(TextView(this).apply { text = tr("No products", "कोई प्रोडक्ट नहीं"); setPadding(0, 8, 0, 8) })
        }
        d.products.forEach { p ->
            b.productsBox.addView(TextView(this).apply {
                text = "• ${p.name} (${p.unit ?: ""}, ${Categories.label(p.category)}) — ${rupee(p.price)} — " +
                    if (p.inStock) tr("In stock", "स्टॉक में") else tr("OUT OF STOCK", "स्टॉक खत्म")
                if (!p.inStock) setTextColor(getColor(R.color.mm_red))
                setPadding(0, 6, 0, 6)
            })
        }

        // buttons
        b.btnApprove.show(s.status != "APPROVED")
        b.btnApprove.text = if (s.status == "REJECTED") tr("✅ Approve again", "✅ फिर से मंज़ूर करें") else tr("✅ Approve", "✅ मंज़ूर करें")
        b.btnApprove.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setMessage(tr("Approve this shop?", "इस दुकान को मंज़ूर करें?"))
                .setPositiveButton(tr("Yes, approve", "हाँ, मंज़ूर करें")) { _, _ -> act { Net.api.adminApprove(storeId) } }
                .setNegativeButton(tr("No", "नहीं"), null)
                .show()
        }
        b.btnReject.show(s.status != "REJECTED")
        b.btnReject.text = if (s.status == "APPROVED") tr("Stop / Reject shop", "दुकान बंद / अस्वीकार करें") else tr("❌ Reject", "❌ अस्वीकार करें")
        b.btnReject.setOnClickListener { askReason() }

        val susp = s.suspended == true
        b.btnSuspend.show(s.status == "APPROVED")
        b.btnSuspend.text = if (susp) tr("Unsuspend shop", "निलंबन हटाएँ") else tr("Suspend shop", "दुकान निलंबित करें")
        b.btnSuspend.setOnClickListener {
            MmDialog.show(this, if (susp) "✅" else "🚫",
                if (susp) tr("Unsuspend this shop?", "निलंबन हटाएँ?") else tr("Suspend this shop?", "दुकान निलंबित करें?"),
                if (susp) tr("The shop can reopen. The owner must switch it Open again.", "दुकान फिर खुल सकेगी। मालिक को इसे दोबारा 'खुली' करना होगा।")
                else tr("It will be hidden from customers and closed immediately.", "यह ग्राहकों को दिखनी बंद हो जाएगी और तुरंत बंद हो जाएगी।"),
                tr("Yes", "हाँ"), tr("No", "नहीं"), danger = !susp) {
                act { if (susp) Net.api.adminUnsuspendStore(storeId) else Net.api.adminSuspendStore(storeId, BlockIn()) }
            }
        }
    }

    private fun askReason() {
        val et = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            hint = tr("Reason (the shopkeeper will see it)", "कारण (दुकानदार को दिखेगा)")
            maxLines = 3
        }
        val box = FrameLayout(this).apply { setPadding(56, 24, 56, 0); addView(et) }
        MaterialAlertDialogBuilder(this)
            .setTitle(tr("Reason for rejecting", "अस्वीकार करने का कारण"))
            .setView(box)
            .setPositiveButton(tr("Reject", "अस्वीकार करें")) { _, _ ->
                val r = et.text.toString().trim()
                if (r.length < 3) toast(tr("Write a reason (at least 3 characters)", "कारण लिखें (कम से कम 3 अक्षर)"))
                else act { Net.api.adminReject(storeId, AdminRejectIn(r)) }
            }
            .setNegativeButton(tr("Cancel", "रद्द करें"), null)
            .show()
    }

    private fun act(block: suspend () -> Any) {
        val ld = Loading.show(this, tr("Please wait…", "कृपया रुकें…"))
        lifecycleScope.launch {
            val r = apiCall { block() }
            ld.dismiss()
            r.onSuccess { toast(tr("Done ✅", "हो गया ✅")); load() }.onFailure { fail(it); load() }
        }
    }
}
