package com.mohallamart.app.ui.customer

import android.os.Bundle
import android.view.LayoutInflater
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.mohallamart.app.R
import com.mohallamart.app.data.MyKhata
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityKhataBinding
import com.mohallamart.app.databinding.DialogKhataDetailBinding
import com.mohallamart.app.databinding.ItemKhataEntryBinding
import com.mohallamart.app.databinding.ItemKhataRowBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.dial
import com.mohallamart.app.util.emptyState
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.tr
import kotlinx.coroutines.launch

/** Customer ka khata: kin dukaanon me kitna udhaar hai (sirf dekhne ke liye). */
class MyKhataActivity : BaseActivity() {
    private lateinit var b: ActivityKhataBinding
    private val adapter = SimpleAdapter<MyKhata, ItemKhataRowBinding>(ItemKhataRowBinding::inflate) { v, k, _ ->
        v.tvName.text = "🏪 ${k.shopName ?: ""}"
        v.tvSub.text = k.storePhone?.let { "📞 $it" } ?: ""
        v.tvBal.text = if (k.balance > 0) rupee(k.balance) else tr("Clear ✅", "साफ़ ✅")
        v.tvBal.setTextColor(getColor(if (k.balance > 0) R.color.mm_red else R.color.mm_primary))
        v.root.setOnClickListener { openDetail(k.id) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityKhataBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.tvTitle.text = "←  " + tr("My Khata", "मेरा खाता")
        b.tvTitle.setOnClickListener { finish() }
        b.tvTotalLbl.text = tr("Total you owe to shops", "दुकानों को कुल देना है")
        b.rv.layoutManager = LinearLayoutManager(this)
        b.rv.adapter = adapter
        load()
    }

    private fun load() {
        b.progress.show(true)
        lifecycleScope.launch {
            try {
                apiCall { Net.api.myKhatas() }.onSuccess { list ->
                    adapter.items = list
                    b.rv.scheduleLayoutAnimation()
                    b.tvTotal.text = rupee(list.sumOf { maxOf(it.balance, 0) })
                    b.tvEmpty.emptyState("📒", tr("No khata yet.\nA shopkeeper can add you using your phone number.",
                        "अभी कोई खाता नहीं।\nदुकानदार आपके फ़ोन नंबर से आपको जोड़ सकते हैं।"))
                    b.tvEmpty.show(list.isEmpty())
                }.onFailure { fail(it) }
            } finally { b.progress.show(false) }
        }
    }

    private fun openDetail(id: Long) {
        val ld = Loading.show(this, "")
        lifecycleScope.launch {
            val r = apiCall { Net.api.myKhataDetail(id) }
            ld.dismiss()
            r.onSuccess { d ->
                val v = DialogKhataDetailBinding.inflate(LayoutInflater.from(this@MyKhataActivity))
                val sheet = BottomSheetDialog(this@MyKhataActivity)
                sheet.setContentView(v.root)
                v.tvName.text = "🏪 ${d.account.shopName ?: ""}"
                v.tvPhone.text = d.account.storePhone?.let { "📞 $it" } ?: ""
                v.tvPhone.setOnClickListener { dial(d.account.storePhone) }
                v.tvBal.text = tr("You owe: ${rupee(d.account.balance)}", "आपको देना है: ${rupee(d.account.balance)}")
                v.tvBal.setTextColor(getColor(if (d.account.balance > 0) R.color.mm_red else R.color.mm_primary))
                v.actions.show(false)
                v.btnRemove.show(false)
                v.tvHistory.text = tr("History", "हिसाब") + if (d.entries.isEmpty()) tr(" — nothing yet", " — अभी कुछ नहीं") else ""
                d.entries.forEach { e ->
                    val row = ItemKhataEntryBinding.inflate(layoutInflater, v.entries, false)
                    val credit = e.kind == "CREDIT"
                    row.tvIcon.text = if (credit) "🛒" else "💵"
                    row.tvTitle.text = if (credit) tr("Credit", "उधार") + (e.note?.let { " • $it" } ?: "") else tr("Paid to shop", "दुकान को चुकाया") + (e.note?.let { " • $it" } ?: "")
                    row.tvSub.text = e.createdAt.prettyTime()
                    row.tvAmt.text = (if (credit) "+" else "−") + rupee(e.amount)
                    row.tvAmt.setTextColor(getColor(if (credit) R.color.mm_red else R.color.mm_primary))
                    v.entries.addView(row.root)
                }
                sheet.show()
            }.onFailure { fail(it) }
        }
    }
}
