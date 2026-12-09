package com.mohallamart.app.ui.store

import android.app.TimePickerDialog
import android.content.Context
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.R
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.StoreSession
import com.mohallamart.app.data.StoreUpdateIn
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.util.dp
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.toast
import com.mohallamart.app.util.tr
import kotlinx.coroutines.launch

/** Dukaan ka khulne/band hone ka time (auto) + saman taiyaar karne ka time (delivery ETA ke liye). */
object ShopHoursDialog {
    private fun hhmm(h: Int, m: Int) = "%02d:%02d".format(h, m)

    fun show(ctx: Context) {
        val s = StoreSession.store ?: return
        var opens: String? = s.opensAt?.take(5)
        var closes: String? = s.closesAt?.take(5)

        val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(22), ctx.dp(8), ctx.dp(22), 0) }
        fun label(t: String) = TextView(ctx).apply { text = t; textSize = 13f; setTextColor(ctx.getColor(R.color.mm_muted)); setPadding(0, ctx.dp(10), 0, ctx.dp(2)) }
        fun timeBtn(initial: String?, onPick: (String) -> Unit): MaterialButton {
            val btn = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
            btn.text = initial ?: tr("Not set", "सेट नहीं")
            btn.setOnClickListener {
                val (h, m) = (initial ?: btn.text.toString()).takeIf { it.length == 5 && it[2] == ':' }
                    ?.let { it.substring(0, 2).toInt() to it.substring(3).toInt() } ?: (9 to 0)
                TimePickerDialog(ctx, { _, hh, mm -> val v = hhmm(hh, mm); btn.text = v; onPick(v) }, h, m, false).show()
            }
            btn.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(52))
            return btn
        }
        root.addView(TextView(ctx).apply {
            text = tr("The shop opens and closes by itself at these times. You can still open/close it manually any time.",
                "दुकान इन समयों पर अपने-आप खुलती और बंद होती है। आप जब चाहें हाथ से भी खोल/बंद कर सकते हैं।")
            textSize = 13f
        })
        root.addView(label("🟢 " + tr("Opens at", "खुलने का समय")))
        root.addView(timeBtn(opens) { opens = it })
        root.addView(label("🔴 " + tr("Closes at", "बंद होने का समय")))
        root.addView(timeBtn(closes) { closes = it })
        root.addView(label("🕒 " + tr("Time to pack an order (minutes)", "ऑर्डर तैयार करने का समय (मिनट)")))
        val prep = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText((s.prepMinutes ?: 15).toString())
            filters = arrayOf(android.text.InputFilter.LengthFilter(3))
        }
        root.addView(prep)
        root.addView(TextView(ctx).apply {
            text = tr("Customers see: preparation time + travel time as 'Estimated delivery'.",
                "ग्राहक को 'अनुमानित डिलीवरी' = तैयारी का समय + रास्ते का समय दिखता है।")
            textSize = 12f; setTextColor(ctx.getColor(R.color.mm_muted)); setPadding(0, ctx.dp(6), 0, 0)
        })

        fun save(body: StoreUpdateIn) {
            val a = ctx as? AppCompatActivity ?: return
            a.lifecycleScope.launch {
                apiCall { Net.api.updateStore(body) }
                    .onSuccess { StoreSession.store = it; ctx.toast(tr("Saved ✅", "सेव हो गया ✅")) }
                    .onFailure { ctx.errorDialog(it.message ?: "") }
            }
        }
        MaterialAlertDialogBuilder(ctx)
            .setTitle("🕘 " + tr("Shop timing", "दुकान का समय"))
            .setView(root)
            .setPositiveButton(tr("Save", "सेव करें")) { _, _ ->
                val p = prep.text.toString().toIntOrNull()?.coerceIn(5, 120)
                val o = opens; val c = closes
                if ((o == null) != (c == null)) { ctx.toast(tr("Set both opening and closing time", "खुलने और बंद होने, दोनों का समय डालें")); return@setPositiveButton }
                if (o != null && c != null && o >= c) { ctx.toast(tr("Opening time must be before closing time", "खुलने का समय बंद होने से पहले होना चाहिए")); return@setPositiveButton }
                save(StoreUpdateIn(opensAt = o, closesAt = c, prepMinutes = p))
            }
            .setNeutralButton(tr("Remove timing", "समय हटाएँ")) { _, _ -> save(StoreUpdateIn(clearHours = true)) }
            .setNegativeButton(tr("Cancel", "रद्द करें"), null)
            .show()
    }
}
