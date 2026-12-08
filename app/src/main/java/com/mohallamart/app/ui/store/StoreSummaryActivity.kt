package com.mohallamart.app.ui.store

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.mohallamart.app.R
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.StoreSummary
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityStoreSummaryBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.dp
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.tr
import kotlinx.coroutines.launch

/** Dukaandaar ka rozana hisaab: bikri, cash / online / khata, top saman, kam stock. */
class StoreSummaryActivity : BaseActivity() {
    private lateinit var b: ActivityStoreSummaryBinding
    private var days = 1
    private var shownSales = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityStoreSummaryBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.tvTitle.text = "←  📊 " + tr("Daily accounts", "रोज़ का हिसाब")
        b.tvTitle.setOnClickListener { finish() }
        b.btnToday.text = tr("Today", "आज")
        b.btn7.text = tr("7 days", "7 दिन")
        b.btn30.text = tr("30 days", "30 दिन")
        b.toggle.check(R.id.btnToday)
        b.toggle.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            days = when (id) { R.id.btn7 -> 7; R.id.btn30 -> 30; else -> 1 }
            load()
        }
        load()
    }

    private fun load() {
        b.progress.show(true)
        lifecycleScope.launch {
            try {
                apiCall { Net.api.storeSummary(days) }.onSuccess { render(it) }.onFailure { fail(it) }
            } finally { b.progress.show(false) }
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_row)
        elevation = dp(2).toFloat()
        setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(10) }
    }

    private fun title(t: String) = TextView(this).apply {
        text = t; textSize = 15f; setTypeface(typeface, android.graphics.Typeface.BOLD); setTextColor(getColor(R.color.mm_text))
    }

    private fun line(left: String, right: String, color: Int = R.color.mm_text, bold: Boolean = false) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(5), 0, dp(5))
            addView(TextView(context).apply {
                text = left; textSize = 14f; setTextColor(getColor(R.color.mm_text))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = right; textSize = 14f; setTextColor(getColor(color))
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
        }

    private fun render(s: StoreSummary) {
        val t = s.totals
        val old = shownSales
        shownSales = t.sales
        ValueAnimator.ofInt(old.toInt(), t.sales.toInt()).apply {
            duration = 700
            addUpdateListener { b.tvSales.text = rupee(it.animatedValue as Int) }
            start()
        }
        b.tvSalesLbl.text = tr("${t.orders} delivered orders", "${t.orders} डिलीवर हुए ऑर्डर") +
            if (s.activeOrders > 0) " • " + tr("${s.activeOrders} in progress", "${s.activeOrders} चल रहे हैं") else ""
        b.body.removeAllViews()

        val pay = card()
        pay.addView(title("💰 " + tr("How customers paid", "ग्राहकों ने कैसे भुगतान किया")))
        pay.addView(line("💵 " + tr("Cash", "कैश") + " (${t.cashOrders})", rupee(t.cash.toInt()), bold = true))
        pay.addView(line("📲 " + tr("Online (UPI)", "ऑनलाइन (UPI)") + " (${t.upiOrders})", rupee(t.upi.toInt()), bold = true))
        pay.addView(line("📒 " + tr("On khata (not yet received)", "खाते में (अभी मिला नहीं)") + " (${t.khataOrders})", rupee(t.khata.toInt()), R.color.mm_red, true))
        b.body.addView(pay)

        val more = card()
        more.addView(title("🧾 " + tr("Overview", "सारांश")))
        more.addView(line(tr("Items sold (value)", "सामान की बिक्री"), rupee(t.itemsSales.toInt())))
        more.addView(line(tr("Delivery charges", "डिलीवरी शुल्क"), rupee(t.delivery.toInt())))
        more.addView(line(tr("Cancelled orders", "रद्द ऑर्डर"), "${s.cancelled}"))
        more.addView(line("📒 " + tr("Total khata due (all time)", "खाते का कुल बकाया (अब तक)"), rupee(s.khataPending.toInt()), R.color.mm_red, true))
        if ((s.ratingCount) > 0) more.addView(line("⭐ " + tr("Rating", "रेटिंग"), "%.1f (${s.ratingCount})".format(java.util.Locale.US, s.ratingAvg ?: 0.0)))
        b.body.addView(more)

        if (s.topProducts.isNotEmpty()) {
            val top = card()
            top.addView(title("🏆 " + tr("Top selling items", "सबसे ज़्यादा बिकने वाला सामान")))
            s.topProducts.forEachIndexed { i, p -> top.addView(line("${i + 1}. ${p.name ?: ""}  ×${p.qty}", rupee(p.amount.toInt()))) }
            b.body.addView(top)
        }
        if (s.daily.size > 1) {
            val d = card()
            d.addView(title("📅 " + tr("Day by day", "दिन-दर-दिन")))
            s.daily.forEach { r -> d.addView(line("${r.day}  (${r.orders})", rupee(r.sales.toInt()))) }
            b.body.addView(d)
        }
        if (s.lowStock.isNotEmpty()) {
            val l = card()
            l.addView(title("📉 " + tr("Low stock (${s.lowStockAt} or less)", "कम स्टॉक (${s.lowStockAt} या कम)")))
            s.lowStock.forEach { r -> l.addView(line(r.name + (r.unit?.let { " ($it)" } ?: ""), "${r.stockQty}", R.color.mm_red, true)) }
            b.body.addView(l)
        }
        // cards ek-ek karke upar aate hain
        for (i in 0 until b.body.childCount) {
            val v: View = b.body.getChildAt(i)
            v.alpha = 0f; v.translationY = 40f
            v.animate().alpha(1f).translationY(0f).setStartDelay(70L * i).setDuration(320).start()
        }
    }
}
