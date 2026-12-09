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

    /** Shop panel ke tools: 2-2 ke tiles (bada icon + naam), upar hi dikhte hain, bounce-in animation ke saath. */
    fun renderGrid(box: LinearLayout, rows: List<Row>) {
        val ctx = box.context
        val d = ctx.resources.displayMetrics.density
        fun dp(x: Int) = (x * d).toInt()
        box.removeAllViews()
        box.orientation = LinearLayout.VERTICAL
        rows.chunked(2).forEachIndexed { ri, pair ->
            val line = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { ci, r ->
                val tile = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                    setPadding(dp(10), dp(14), dp(10), dp(14))
                    setBackgroundResource(com.mohallamart.app.R.drawable.bg_row)
                    elevation = dp(2).toFloat()
                    isClickable = true; isFocusable = true
                    setOnClickListener { v ->
                        v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(70).withEndAction {
                            v.animate().scaleX(1f).scaleY(1f).setDuration(110).start(); r.go()
                        }.start()
                    }
                }
                tile.addView(android.widget.TextView(ctx).apply { text = r.icon; textSize = 30f; gravity = android.view.Gravity.CENTER })
                tile.addView(android.widget.TextView(ctx).apply {
                    text = r.title; textSize = 14f; setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setTextColor(ctx.getColor(com.mohallamart.app.R.color.mm_text)); gravity = android.view.Gravity.CENTER
                    setPadding(0, dp(6), 0, 0)
                })
                tile.addView(android.widget.TextView(ctx).apply {
                    text = r.sub; textSize = 11f; maxLines = 2; gravity = android.view.Gravity.CENTER
                    setTextColor(ctx.getColor(com.mohallamart.app.R.color.mm_muted))
                })
                line.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = if (ci == 1) dp(5) else 0; marginEnd = if (ci == 0) dp(5) else 0
                })
                tile.alpha = 0f; tile.scaleX = 0.8f; tile.scaleY = 0.8f
                tile.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(70L * (ri * 2 + ci)).setDuration(280)
                    .setInterpolator(android.view.animation.OvershootInterpolator()).start()
            }
            if (pair.size == 1) line.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(5) })
            box.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }
    }

    private fun info(ctx: Context, page: String) =
        ctx.startActivity(Intent(ctx, InfoActivity::class.java).putExtra(InfoActivity.EXTRA_PAGE, page))
}
