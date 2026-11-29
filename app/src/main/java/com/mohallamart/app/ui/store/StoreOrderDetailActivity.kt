package com.mohallamart.app.ui.store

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
            val r = apiCall { block() }
            ld.dismiss()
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
        b.tvDistance.text = o.distanceKm?.let { tr("Distance: ${kmText(it)}", "दूरी: ${kmText(it)}") } ?: ""
        b.tvItems.text = o.items?.joinToString("\n") {
            "• ${it.name} (${it.unit ?: ""}) × ${it.qty} = ${rupee(it.lineTotal)}"
        } ?: ""
        b.tvBill.text = tr("Item total: ${rupee(o.subtotal)}\nDelivery: ${rupee(o.deliveryCharge)}\nTotal: ${rupee(o.totalAmount)}", "सामान का योग: ${rupee(o.subtotal)}\nडिलीवरी: ${rupee(o.deliveryCharge)}\nकुल: ${rupee(o.totalAmount)}")
        b.tvPay.text = when {
            o.orderStatus == "DELIVERED" ->
                tr("✅ Payment received: ${if (o.paymentMethod == "UPI") "UPI" else "Cash"}", "✅ भुगतान मिला: ${if (o.paymentMethod == "UPI") "UPI" else "कैश"}") + (o.utrNumber?.let { tr(" (UTR $it)", " (UTR $it)") } ?: "")
            o.orderStatus == "CANCELLED" -> tr("❌ Cancelled", "❌ रद्द") + (o.cancelReason?.let { ": ${reasonText(it)}" } ?: "")
            o.paymentPref == "UPI" -> tr("Customer wants to pay by UPI", "ग्राहक UPI से भुगतान करना चाहता है")
            o.paymentPref == "COD" -> tr("Customer will pay cash", "ग्राहक कैश देगा")
            else -> tr("Payment will be made on delivery", "भुगतान डिलीवरी पर होगा")
        }

        val p = b.btnPrimary
        val s = b.btnSecondary
        p.show(false); s.show(false)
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
                p.show(true); p.text = tr("💰  Deliver & collect payment", "💰  डिलीवर करें और भुगतान लें")
                p.setOnClickListener { askPaymentMode(o) }
            }
        }
    }

    private fun askReject() {
        val labels = arrayOf(tr("Items out of stock", "सामान खत्म है"), tr("Shop is closing", "दुकान बंद हो रही है"), tr("Too far away", "बहुत दूर है"))
        val reasons = arrayOf(tr("Out of stock", "स्टॉक खत्म"), "Shop closing", "Too far")
        MaterialAlertDialogBuilder(this)
            .setTitle(tr("Reason for rejecting", "अस्वीकार करने का कारण"))
            .setItems(labels) { _, i -> act { Net.api.rejectOrder(orderId, RejectIn(reasons[i])) } }
            .setNegativeButton(tr("Back", "वापस"), null)
            .show()
    }

    // ---------- payment ----------
    private fun askPaymentMode(o: Order) {
        MaterialAlertDialogBuilder(this)
            .setTitle(tr("How was payment received? (${rupee(o.totalAmount)})", "भुगतान कैसे मिला? (${rupee(o.totalAmount)})"))
            .setItems(arrayOf(tr("📲  Online (show UPI QR)", "📲  ऑनलाइन (UPI QR दिखाएँ)"), tr("💵  Cash received", "💵  कैश मिला"))) { _, which ->
                if (which == 0) startQr(o) else confirmCash(o)
            }
            .setNegativeButton(tr("Back", "वापस"), null)
            .show()
    }

    private fun confirmCash(o: Order) {
        MaterialAlertDialogBuilder(this)
            .setTitle(tr("Confirm cash", "कैश की पुष्टि"))
            .setMessage(tr("Confirm ${rupee(o.totalAmount)} cash received?", "क्या ${rupee(o.totalAmount)} कैश मिल गया?"))
            .setPositiveButton(tr("Yes, cash received", "हाँ, कैश मिला")) { _, _ -> act { Net.api.deliverOrder(orderId, DeliverIn("CASH", null)) } }
            .setNegativeButton(tr("No", "नहीं"), null)
            .show()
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
