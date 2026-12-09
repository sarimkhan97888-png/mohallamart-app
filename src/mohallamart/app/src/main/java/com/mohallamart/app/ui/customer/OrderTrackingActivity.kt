package com.mohallamart.app.ui.customer

import com.mohallamart.app.util.MmDialog
import com.mohallamart.app.util.renderOrderItems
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
import com.mohallamart.app.data.ReviewIn
import android.widget.TextView
import android.view.animation.OvershootInterpolator
import com.mohallamart.app.util.toast
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityOrderTrackingBinding
import com.mohallamart.app.databinding.ItemTimelineBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.dial
import com.mohallamart.app.util.dp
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
    private var stars = 0
    private val starViews = mutableListOf<TextView>()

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
            MmDialog.show(this, "❌", tr("Cancel the order?", "ऑर्डर रद्द करें?"),
                tr("This order will be cancelled.", "यह ऑर्डर रद्द हो जाएगा।"),
                tr("Yes, cancel", "हाँ, रद्द करें"), tr("No", "नहीं"), danger = true) { cancel() }
        }
        b.tvCode.setOnClickListener { finish() }
        setupStars()
        b.btnReview.text = tr("Submit review", "रिव्यू भेजें")
        b.etReview.hint = tr("Write a few words (optional)", "कुछ शब्द लिखें (वैकल्पिक)")
        b.btnReview.setOnClickListener { submitReview() }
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

    private fun setupStars() {
        for (i in 1..5) {
            val t = TextView(this).apply {
                text = "★"; textSize = 38f; setTextColor(0xFFBDBDBD.toInt())
                setPadding(dp(6), 0, dp(6), 0)
                contentDescription = tr("$i star", "$i स्टार")
                setOnClickListener { setStars(i, animate = true) }
            }
            starViews += t
            b.starsRow.addView(t)
        }
    }

    /** n tak ke sitare sunehri ho jate hain, ek ek karke uchhalte hue. */
    private fun setStars(n: Int, animate: Boolean) {
        stars = n
        starViews.forEachIndexed { idx, t ->
            val on = idx < n
            t.setTextColor(if (on) 0xFFFFB300.toInt() else 0xFFBDBDBD.toInt())
            if (animate && on) {
                t.scaleX = 0.4f; t.scaleY = 0.4f
                t.animate().scaleX(1f).scaleY(1f).setStartDelay(idx * 60L).setDuration(300)
                    .setInterpolator(OvershootInterpolator(3f)).start()
            } else { t.animate().cancel(); t.scaleX = 1f; t.scaleY = 1f }
        }
    }

    private fun renderReview(o: Order) {
        val delivered = o.orderStatus == "DELIVERED"
        b.reviewBox.show(delivered)
        if (!delivered) return
        val done = (o.myRating ?: 0) > 0
        b.tvReviewTitle.text = if (done) tr("Thanks for your review! 🙏", "आपके रिव्यू के लिए धन्यवाद! 🙏")
            else tr("How was your order? ⭐", "ऑर्डर कैसा लगा? ⭐")
        b.etReview.show(!done)
        b.btnReview.show(!done)
        starViews.forEach { it.isClickable = !done; it.isEnabled = !done }
        if (done) { if (stars != o.myRating) setStars(o.myRating ?: 0, animate = false) }
    }

    private fun submitReview() {
        if (stars < 1) { toast(tr("Tap the stars to rate", "रेटिंग के लिए सितारे दबाएँ")); return }
        val ld = Loading.show(this, tr("Sending…", "भेज रहे हैं…"))
        val comment = b.etReview.text.toString().trim().ifEmpty { null }
        lifecycleScope.launch {
            try {
                apiCall { Net.api.reviewOrder(orderId, ReviewIn(stars, comment)) }
                    .onSuccess { toast(tr("Thank you! ⭐", "धन्यवाद! ⭐")); load() }
                    .onFailure { fail(it); load() }
            } finally { ld.dismiss() }
        }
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

        b.itemsBox.renderOrderItems(o.items)
        b.tvBill.text = tr("Item total ${rupee(o.subtotal)}\nDelivery ${rupee(o.deliveryCharge)}\nGrand Total ${rupee(o.totalAmount)}",
            "सामान का योग ${rupee(o.subtotal)}\nडिलीवरी ${rupee(o.deliveryCharge)}\nकुल योग ${rupee(o.totalAmount)}")
        b.tvPay.text = when {
            o.orderStatus == "DELIVERED" && o.paymentMethod == "KHATA" -> tr("📒 Added to your khata (pay the shop later)", "📒 आपके खाते में जोड़ा गया (दुकान को बाद में चुकाएँ)")
            o.orderStatus == "DELIVERED" -> tr("✅ Payment done (${if (o.paymentMethod == "UPI") "UPI" else "Cash"})", "✅ भुगतान हो गया (${if (o.paymentMethod == "UPI") "UPI" else "कैश"})")
            o.paymentPref == "KHATA" -> tr("Payment: on your khata (pay later)", "भुगतान: आपके खाते में (बाद में)")
            o.paymentPref == "UPI" -> tr("Payment: UPI QR on delivery", "भुगतान: डिलीवरी पर UPI QR से")
            o.paymentPref == "COD" -> tr("Payment: Cash on delivery", "भुगतान: डिलीवरी पर कैश")
            else -> tr("Payment will be made on delivery", "भुगतान डिलीवरी पर होगा")
        }
        b.tvNote.show(!o.note.isNullOrBlank())
        b.tvNote.text = "📝 " + tr("Your note: ", "आपका संदेश: ") + (o.note ?: "")
        renderReview(o)
        b.btnCancel.show(o.orderStatus == "PLACED" || o.orderStatus == "ACCEPTED")
        b.btnCall.show(o.orderStatus != "DELIVERED" && o.orderStatus != "CANCELLED")
    }

    override fun onDestroy() {
        super.onDestroy()
        pulse?.cancel()
    }
}
