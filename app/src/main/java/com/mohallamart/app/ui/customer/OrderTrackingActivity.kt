package com.mohallamart.app.ui.customer

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.R
import com.mohallamart.app.data.CancelIn
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.Order
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityOrderTrackingBinding
import com.mohallamart.app.databinding.ItemTimelineBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.dial
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.reasonText
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Live tracking: timeline (Placed → Accepted → On the way → Delivered), har 10 sec refresh. */
class OrderTrackingActivity : BaseActivity() {

    companion object { const val EXTRA_ID = "order_id" }

    private lateinit var b: ActivityOrderTrackingBinding
    private var orderId = 0L
    private var order: Order? = null
    private val rows = mutableListOf<ItemTimelineBinding>()
    private var pulse: ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityOrderTrackingBinding.inflate(layoutInflater)
        setContentView(b.root)
        orderId = intent.getLongExtra(EXTRA_ID, 0L)
        if (orderId == 0L) { finish(); return }

        for (i in 0..3) {
            val r = ItemTimelineBinding.inflate(layoutInflater, b.timeline, false)
            if (i == 3) r.line.visibility = View.GONE
            b.timeline.addView(r.root)
            rows += r
        }
        b.btnCall.text = tr("📞  Call Store", "📞  दुकान को कॉल करें")
        b.btnCancel.text = tr("Cancel Order", "ऑर्डर रद्द करें")
        b.btnCall.setOnClickListener { dial(order?.storePhone) }
        b.btnCancel.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(tr("Cancel the order?", "ऑर्डर रद्द करें?"))
                .setMessage(tr("This order will be cancelled.", "यह ऑर्डर रद्द हो जाएगा।"))
                .setPositiveButton(tr("Yes, cancel", "हाँ, रद्द करें")) { _, _ -> cancel() }
                .setNegativeButton(tr("No", "नहीं"), null)
                .show()
        }
        b.tvCode.setOnClickListener { finish() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) { load(); delay(10_000) }
            }
        }
    }

    private suspend fun load() {
        apiCall { Net.api.myOrder(orderId) }
            .onSuccess { order = it; render(it) }
            .onFailure { if (order == null) fail(it) }
    }

    private fun cancel() {
        val ld = Loading.show(this, tr("Cancelling…", "रद्द हो रहा है…"))
        lifecycleScope.launch {
            apiCall { Net.api.cancelOrder(orderId, CancelIn("CUSTOMER_CANCELLED")) }
                .onSuccess { order = it; render(it) }
                .onFailure { fail(it); load() }
            ld.dismiss()
        }
    }

    private fun render(o: Order) {
        b.tvCode.text = "←  ${o.orderCode}"
        b.tvShop.text = "🏪 ${o.shopName ?: ""} • ${o.createdAt.prettyTime()}"
        val titles = listOf(
            tr("Order placed", "ऑर्डर दिया गया"), tr("Shop accepted", "दुकान ने स्वीकार किया"),
            tr("On the way", "रास्ते में है"), tr("Delivered", "डिलीवर हो गया")
        )
        val cur = when (o.orderStatus) { "PLACED" -> 0; "ACCEPTED" -> 1; "OUT_FOR_DELIVERY" -> 2; "DELIVERED" -> 3; else -> -1 }
        val hint = when (o.orderStatus) {
            "PLACED" -> tr("Waiting for the shop to accept", "दुकान के स्वीकार करने का इंतज़ार")
            "ACCEPTED" -> tr("The shop is packing your order", "दुकान आपका ऑर्डर पैक कर रही है")
            "OUT_FOR_DELIVERY" -> tr("Your order will reach you soon", "आपका ऑर्डर जल्द पहुँचेगा")
            "DELIVERED" -> tr("Enjoy! Thank you for shopping 🙏", "धन्यवाद! खरीदारी के लिए आभार 🙏")
            else -> ""
        }
        pulse?.cancel()
        rows.forEachIndexed { i, r ->
            val done = cur >= 0 && i <= cur
            r.dot.setBackgroundResource(if (done) R.drawable.bg_dot_done else R.drawable.bg_dot_todo)
            r.line.setBackgroundColor(getColor(if (cur >= 0 && i < cur) R.color.mm_primary else android.R.color.darker_gray).let { c ->
                if (cur >= 0 && i < cur) c else 0xFFD6DCD6.toInt()
            })
            r.tvStepTitle.text = titles[i]
            r.tvStepTitle.setTextColor(getColor(if (done) R.color.mm_text else R.color.mm_muted))
            r.tvStepTitle.setTypeface(null, if (i == cur) Typeface.BOLD else Typeface.NORMAL)
            r.tvStepSub.text = if (i == cur) hint else ""
            r.tvStepSub.show(i == cur && hint.isNotEmpty())
            r.dot.scaleX = 1f; r.dot.scaleY = 1f
            if (i == cur && o.orderStatus != "DELIVERED") {       // chal rahe step ka dot dhadakta hai
                pulse = ObjectAnimator.ofPropertyValuesHolder(r.dot,
                    PropertyValuesHolder.ofFloat("scaleX", 1f, 1.35f), PropertyValuesHolder.ofFloat("scaleY", 1f, 1.35f)).apply {
                    duration = 700; repeatMode = ObjectAnimator.REVERSE; repeatCount = ObjectAnimator.INFINITE; start()
                }
            }
        }
        val cancelled = o.orderStatus == "CANCELLED"
        b.tvBanner.show(cancelled)
        if (cancelled) b.tvBanner.text = tr("❌ Order cancelled", "❌ ऑर्डर रद्द हुआ") + (o.cancelReason?.let { ": ${reasonText(it)}" } ?: "")

        b.tvItems.text = o.items?.joinToString("\n") { "${it.name} (${it.unit ?: ""}) x${it.qty} = ${rupee(it.lineTotal)}" } ?: ""
        b.tvBill.text = tr("Item total ${rupee(o.subtotal)}\nDelivery ${rupee(o.deliveryCharge)}\nGrand Total ${rupee(o.totalAmount)}",
            "सामान का योग ${rupee(o.subtotal)}\nडिलीवरी ${rupee(o.deliveryCharge)}\nकुल योग ${rupee(o.totalAmount)}")
        b.tvPay.text = when {
            o.orderStatus == "DELIVERED" -> tr("✅ Payment done (${if (o.paymentMethod == "UPI") "UPI" else "Cash"})", "✅ भुगतान हो गया (${if (o.paymentMethod == "UPI") "UPI" else "कैश"})")
            o.paymentPref == "UPI" -> tr("Payment: UPI QR on delivery", "भुगतान: डिलीवरी पर UPI QR से")
            o.paymentPref == "COD" -> tr("Payment: Cash on delivery", "भुगतान: डिलीवरी पर कैश")
            else -> tr("Payment will be made on delivery", "भुगतान डिलीवरी पर होगा")
        }
        b.btnCancel.show(o.orderStatus == "PLACED" || o.orderStatus == "ACCEPTED")
        b.btnCall.show(o.orderStatus != "DELIVERED" && o.orderStatus != "CANCELLED")
    }

    override fun onDestroy() {
        super.onDestroy()
        pulse?.cancel()
    }
}
