package com.mohallamart.app.ui

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import com.mohallamart.app.databinding.ItemProfileRowBinding
import com.mohallamart.app.util.tr

/** Profile ke "Help" rows: Support, Privacy, Rules, About. Customer aur shopkeeper dono profile me same. */
data class Row(val icon: String, val title: String, val sub: String, val go: () -> Unit)

object HelpRows {
    fun render(box: LinearLayout) {
        val ctx = box.context
        val rows = listOf(
            Row("💬", tr("Support", "सहायता"), tr("Order or payment problem? Tell us", "ऑर्डर या पेमेंट की दिक्कत? हमें बताएँ")) {
                ctx.startActivity(Intent(ctx, SupportActivity::class.java))
            },
            Row("🔒", tr("Privacy Policy", "गोपनीयता नीति"), tr("What data we keep and why", "हम कौन सा डेटा रखते हैं और क्यों")) { info(ctx, InfoActivity.PRIVACY) },
            Row("📜", tr("App Rules", "ऐप के नियम"), tr("Rules for customers and shopkeepers", "ग्राहकों और दुकानदारों के नियम")) { info(ctx, InfoActivity.RULES) },
            Row("ℹ️", tr("About MohallaMart", "मोहल्लामार्ट के बारे में"), tr("What this app is for", "यह ऐप किस काम के लिए है")) { info(ctx, InfoActivity.ABOUT) }
        )
        renderRows(box, rows)
    }

    /** Koi bhi rows (icon + title + sub) ek card me, ek-ek karke animate hote hue. */
    fun renderRows(box: LinearLayout, rows: List<Row>) {
        val ctx = box.context
        box.removeAllViews()
        val inf = LayoutInflater.from(ctx)
        rows.forEachIndexed { i, r ->
            val v = ItemProfileRowBinding.inflate(inf, box, false)
            v.tvIcon.text = r.icon
            v.tvTitle.text = r.title
            v.tvSub.text = r.sub
            v.root.setOnClickListener { r.go() }
            box.addView(v.root)
            if (i < rows.size - 1) box.addView(View(ctx).apply { setBackgroundColor(0xFFEEF1EE.toInt()) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply { marginStart = (68 * ctx.resources.displayMetrics.density).toInt() })
            // ek-ek karke upar aate hain
            v.root.alpha = 0f; v.root.translationY = 30f
            v.root.animate().alpha(1f).translationY(0f).setStartDelay(80L * i).setDuration(300).start()
        }
    }

    private fun info(ctx: Context, page: String) =
        ctx.startActivity(Intent(ctx, InfoActivity::class.java).putExtra(InfoActivity.EXTRA_PAGE, page))
}
