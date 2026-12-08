package com.mohallamart.app.ui.store

import com.mohallamart.app.util.renderOrderItems
import com.mohallamart.app.util.Loading
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior
import android.view.WindowManager
import com.mohallamart.app.util.tr
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.data.DeliverIn
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.Order
import com.mohallamart.app.data.RejectIn
import com.mohallamart.app.data.StoreSession
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityStoreOrderDetailBinding
import com.mohallamart.app.databinding.DialogPaymentQrBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.R
import com.mohallamart.app.util.MmDialog
import com.mohallamart.app.util.QrUtil
import com.mohallamart.app.util.dial
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.isValidUtr
import com.mohallamart.app.util.kmText
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.reasonText
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.statusBg
import com.mohallamart.app.util.statusText
import com.mohallamart.app.util.toast
import kotlinx.coroutines.launch

/** Order ki poori detail + Accept/Reject/Out for delivery/Deliver & payment (QR ya cash). */
class StoreOrderDetailActivity : BaseActivity() {

    companion object { const val EXTRA_ID = "order_id" }

    private lateinit var b: ActivityStoreOrderDetailBinding
    private var orderId = 0L
    private var order: Order? = null
    private var payChoice = "CASH"   // CASH | UPI | KHATA

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityStoreOrderDetailBinding.inflate(layoutInflater)
        setContentView(b.root)
        orderId = intent.getLongExtra(EXTRA_ID, 0L)
        if (orderId == 0L) { finish(); return }
        b.btnCall.setOnClickListener { dial(order?.customerPhone) }
        reload()
    }

    private fun reload() {
        b.progress.show(true)
        lifecycleScope.launch {
            apiCall { Net.api.storeOrder(orderId) }
                .onSuccess { order = it; render(it) }
                .onFailure { fail(it) }
            b.progress.show(false)
        }
    }

    /** Ek action chalao; 409 (status badal chuka) par screen refresh. */
    private fun act(block: suspend () -> Order) {
        val ld = Loading.show(this, tr("Please wait…", "कृपया रुकें…"))
        lifecycleScope.launch {
            val r = try { apiCall { block() } } finally { ld.dismiss() }
            r.onSuccess { order = it; render(it) }.onFailure { fail(it); reload() }
        }
    }

    private fun setBusy(on: Boolean) {
        b.progress.show(on)
        b.btnPrimary.isEnabled = !on
        b.btnSecondary.isEnabled = !on
    }

    private fun render(o: Order) {
        b.tvCode.text = "←  ${o.orderCode}"
        b.tvCode.setOnClickListener { finish() }
        b.tvStatus.text = statusText(o.orderStatus)
        b.tvStatus.setBackgroundResource(statusBg(o.orderStatus))
        b.tvTime.text = "🕒 ${o.createdAt.prettyTime()}"
        b.tvCustomer.text = "👤 ${o.customerName ?: ""}  •  ${o.customerPhone ?: ""}"
        b.tvAddress.text = "📍 ${o.customerAddress ?: ""}"
        b.tvNote.show(!o.note.isNullOrBlank())
        b.tvNote.text = "📝 " + tr("Customer note: ", "ग्राहक का संदेश: ") + (o.note ?: "")
        b.tvDistance.text = o.distanceKm?.let { tr("Distance: ${kmText(it)}", "दूरी: ${kmText(it)}") } ?: ""
        b.itemsBox.renderOrderItems(o.items)
        b.tvBill.text = tr("Item total: ${rupee(o.subtotal)}\nDelivery: ${rupee(o.deliveryCharge)}\nTotal: ${rupee(o.totalAmount)}", "सामान का योग: ${rupee(o.subtotal)}\nडिलीवरी: ${rupee(o.deliveryCharge)}\nकुल: ${rupee(o.totalAmount)}")
        b.tvPay.text = when {
            o.orderStatus == "DELIVERED" ->
                if (o.paymentMethod == "KHATA") tr("📒 Added to the customer's khata (due)", "📒 ग्राहक के खाते में जोड़ा गया (उधार)")
                else tr("✅ Payment received: ${if (o.paymentMethod == "UPI") "UPI" else "Cash"}", "✅ भुगतान मिला: ${if (o.paymentMethod == "UPI") "UPI" else "कैश"}") + (o.utrNumber?.let { tr(" (UTR $it)", " (UTR $it)") } ?: "")
            o.orderStatus == "CANCELLED" -> tr("❌ Cancelled", "❌ रद्द") + (o.cancelReason?.let { ": ${reasonText(it)}" } ?: "")
            o.paymentPref == "KHATA" -> tr("Customer chose Khata (pay later)", "ग्राहक ने खाता (बाद में भुगतान) चुना")
            o.paymentPref == "UPI" -> tr("Customer wants to pay by UPI", "ग्राहक UPI से भुगतान करना चाहता है")
            o.paymentPref == "COD" -> tr("Customer will pay cash", "ग्राहक कैश देगा")
            else -> tr("Payment will be made on delivery", "भुगतान डिलीवरी पर होगा")
        }

        val p = b.btnPrimary
        val s = b.btnSecondary
        p.show(false); s.show(false)
        b.payBox.show(false)
        when (o.orderStatus) {
            "PLACED" -> {
                p.show(true); p.text = tr("✅  Accept Order", "✅  ऑर्डर स्वीकार करें")
                p.setOnClickListener { act { Net.api.acceptOrder(orderId) } }
                s.show(true); s.text = tr("Reject Order", "ऑर्डर अस्वीकार करें")
                s.setOnClickListener { askReject() }
            }
            "ACCEPTED" -> {
                p.show(true); p.text = tr("🛵  Out for Delivery", "🛵  डिलीवरी के लिए निकला")
                p.setOnClickListener { act { Net.api.outForDelivery(orderId) } }
                s.show(true); s.text = tr("Cancel order", "ऑर्डर रद्द करें")
                s.setOnClickListener { askReject() }
            }
            "OUT_FOR_DELIVERY" -> {
                if (!payInit || payOrder != o.id) { payChoice = when (o.paymentPref) { "UPI" -> "UPI"; "KHATA" -> "KHATA"; else -> "CASH" }; payInit = true; payOrder = o.id }
                b.payBox.show(true)
                b.tvPayTitle.text = tr("How did the customer pay? (${rupee(o.totalAmount)})", "ग्राहक ने भुगतान कैसे किया? (${rupee(o.totalAmount)})")
                b.tvCashLbl.text = tr("Cash", "कैश")
                b.tvUpiLbl.text = tr("Online (UPI)", "ऑनलाइन (UPI)")
                b.optCash.setOnClickListener { pickPay("CASH", o) }
                b.optUpi.setOnClickListener { pickPay("UPI", o) }
                b.tvKhataLbl.text = tr("Khata", "खाता")
                b.optKhata.setOnClickListener { pickPay("KHATA", o) }
                applyPay(o, false)
                p.show(true)
                p.setOnClickListener { when (payChoice) { "UPI" -> startQr(o); "KHATA" -> confirmKhata(o); else -> confirmCash(o) } }
            }
        }
    }

    private var payInit = false
    private var payOrder = 0L

    private fun pickPay(choice: String, o: Order) {
        if (payChoice == choice) return
        payChoice = choice
        applyPay(o, true)
    }

    /** Selected card highlight + button text badle. */
    private fun applyPay(o: Order, animate: Boolean) {
        val cash = payChoice == "CASH"
        val khata = payChoice == "KHATA"
        b.optCash.setBackgroundResource(if (cash) R.drawable.bg_tile_selected else R.drawable.bg_tile)
        b.optUpi.setBackgroundResource(if (payChoice == "UPI") R.drawable.bg_tile_selected else R.drawable.bg_tile)
        b.optKhata.setBackgroundResource(if (khata) R.drawable.bg_tile_selected else R.drawable.bg_tile)
        b.btnPrimary.text = when {
            cash -> tr("💵  Cash received — Deliver", "💵  कैश मिला — डिलीवर करें")
            khata -> tr("📒  Put on Khata & Deliver", "📒  खाते में लिखें और डिलीवर करें")
            else -> tr("📲  Show UPI QR & Deliver", "📲  UPI QR दिखाएँ और डिलीवर करें")
        }
        if (animate) (if (cash) b.icCash else if (khata) b.icKhata else b.icUpi).let {
            it.scaleX = 0.7f; it.scaleY = 0.7f
            it.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(android.view.animation.OvershootInterpolator(3f)).start()
        }
    }

    private fun askReject() {
        val labels = arrayOf(tr("Items out of stock", "सामान खत्म है"), tr("Shop is closing", "दुकान बंद हो रही है"), tr("Too far away", "बहुत दूर है"))
        val reasons = arrayOf("OUT_OF_STOCK", "SHOP_CLOSING", "TOO_FAR")
        MaterialAlertDialogBuilder(this)
            .setTitle(tr("Reason for rejecting", "अस्वीकार करने का कारण"))
            .setItems(labels) { _, i -> act { Net.api.rejectOrder(orderId, RejectIn(reasons[i])) } }
            .setNegativeButton(tr("Back", "वापस"), null)
            .show()
    }

    // ---------- payment ----------
    private fun confirmKhata(o: Order) {
        MmDialog.confirm(this, "📒", tr("Add to khata?", "खाते में लिखें?"),
            tr("${rupee(o.totalAmount)} will be added to ${o.customerName ?: ""}'s khata as due.", "${rupee(o.totalAmount)} ${o.customerName ?: ""} के खाते में उधार लिखा जाएगा।"),
            tr("Yes, deliver", "हाँ, डिलीवर करें"), tr("No", "नहीं")) { act { Net.api.deliverOrder(orderId, DeliverIn("KHATA", null)) } }
    }

    private fun confirmCash(o: Order) {
        MmDialog.show(this, "💵", tr("Confirm cash", "कैश की पुष्टि"),
            tr("Confirm ${rupee(o.totalAmount)} cash received?", "क्या ${rupee(o.totalAmount)} कैश मिल गया?"),
            tr("Yes, cash received", "हाँ, कैश मिला"), tr("No", "नहीं")) { act { Net.api.deliverOrder(orderId, DeliverIn("CASH", null)) } }
    }

    private fun startQr(o: Order) {
        val known = StoreSession.store?.upiId
        if (!known.isNullOrBlank()) { showQr(o, known); return }
        lifecycleScope.launch {   // session khaali ho to server se lo
            apiCall { Net.api.myStore() }
                .onSuccess { StoreSession.store = it; if (it.upiId.isNullOrBlank()) noUpi() else showQr(o, it.upiId) }
                .onFailure { fail(it) }
        }
    }

    private fun noUpi() = errorDialog(tr("First enter your UPI ID (name@upi) in Profile, then a QR can be made.", "पहले प्रोफ़ाइल में अपनी UPI आईडी (name@upi) डालें, फिर QR बन सकेगा।"))

    private fun showQr(o: Order, upi: String) {
        val d = DialogPaymentQrBinding.inflate(layoutInflater)
        d.tvAmount.text = rupee(o.totalAmount)
        d.tvUpi.text = "UPI: $upi"
        d.ivQr.setImageBitmap(QrUtil.bitmap(QrUtil.upiUrl(upi, StoreSession.store?.shopName ?: "Shop", o.totalAmount, o.orderCode)))
        d.btnDone.text = tr("✅  Done — Payment received", "✅  हो गया — भुगतान मिल गया")
        d.btnBack.text = tr("Back", "वापस")
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(d.root)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        d.btnBack.setOnClickListener { dialog.dismiss() }
        d.btnClose.setOnClickListener { dialog.dismiss() }          // ✕
        d.btnDone.setOnClickListener {
            val utr = d.etUtr.text.toString().trim()
            d.tilUtr.error = null
            if (utr.isNotEmpty() && !utr.isValidUtr()) { d.tilUtr.error = tr("UTR must be exactly 12 digits", "UTR ठीक 12 अंकों का होना चाहिए"); return@setOnClickListener }
            d.btnDone.isEnabled = false
            lifecycleScope.launch {
                val r = apiCall { Net.api.deliverOrder(orderId, DeliverIn("UPI", utr.ifEmpty { null })) }
                d.btnDone.isEnabled = true
                r.onSuccess { dialog.dismiss(); order = it; render(it); toast(tr("Delivered ✅", "डिलीवर हो गया ✅")) }
                    .onFailure { dialog.dismiss(); fail(it); reload() }
            }
        }
        dialog.show()
    }
}
