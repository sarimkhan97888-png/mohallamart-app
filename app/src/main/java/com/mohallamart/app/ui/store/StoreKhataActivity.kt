package com.mohallamart.app.ui.store

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.mohallamart.app.data.KhataAccount
import com.mohallamart.app.data.KhataAddIn
import com.mohallamart.app.data.KhataEntryIn
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivityKhataBinding
import com.mohallamart.app.databinding.DialogKhataDetailBinding
import com.mohallamart.app.databinding.ItemKhataEntryBinding
import com.mohallamart.app.databinding.ItemKhataRowBinding
import com.mohallamart.app.ui.BaseActivity
import com.mohallamart.app.util.AmountDialog
import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.MmDialog
import com.mohallamart.app.util.SimpleAdapter
import com.mohallamart.app.util.dial
import com.mohallamart.app.util.emptyState
import com.mohallamart.app.util.errorDialog
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.rupee
import com.mohallamart.app.util.show
import com.mohallamart.app.util.toast
import com.mohallamart.app.util.tr
import kotlinx.coroutines.launch

/** Dukaandaar ki khata-book: customer ko uske number se jodo, udhaar / jama likho. */
class StoreKhataActivity : BaseActivity() {
    private lateinit var b: ActivityKhataBinding
    private val adapter = SimpleAdapter<KhataAccount, ItemKhataRowBinding>(ItemKhataRowBinding::inflate) { v, a, _ ->
        v.tvName.text = a.name ?: a.phone ?: ""
        v.tvSub.text = listOfNotNull(a.phone?.let { "📞 $it" }, a.lastAt?.prettyTime()?.takeIf { it.isNotBlank() }).joinToString(" • ")
        v.tvBal.text = if (a.balance > 0) rupee(a.balance) else tr("Clear ✅", "साफ़ ✅")
        v.tvBal.setTextColor(getColor(if (a.balance > 0) com.mohallamart.app.R.color.mm_red else com.mohallamart.app.R.color.mm_primary))
        v.root.setOnClickListener { openDetail(a.id) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityKhataBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.tvTitle.text = "←  " + tr("Khata Book", "खाता-बुक")
        b.tvTitle.setOnClickListener { finish() }
        b.tvTotalLbl.text = tr("Total to collect from customers", "ग्राहकों से कुल लेना है")
        b.rv.layoutManager = LinearLayoutManager(this)
        b.rv.adapter = adapter
        b.btnAdd.show(true)
        b.btnAdd.text = tr("Add customer", "ग्राहक जोड़ें")
        b.btnAdd.setOnClickListener { askPhone() }
        load()
    }

    private fun load() {
        b.progress.show(adapter.items.isEmpty())
        lifecycleScope.launch {
            try {
                apiCall { Net.api.khataList() }.onSuccess {
                    adapter.items = it.accounts
                    b.rv.scheduleLayoutAnimation()
                    b.tvTotal.text = rupee(it.totalDue)
                    b.tvEmpty.emptyState("📒", tr("No khata yet.\nTap 'Add customer' and enter their phone number.",
                        "अभी कोई खाता नहीं।\n'ग्राहक जोड़ें' दबाकर उनका फ़ोन नंबर डालें।"))
                    b.tvEmpty.show(it.accounts.isEmpty())
                }.onFailure { fail(it) }
            } finally { b.progress.show(false) }
        }
    }

    private fun askPhone() {
        val et = android.widget.EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            hint = tr("Customer's 10-digit mobile number", "ग्राहक का 10 अंकों का मोबाइल नंबर")
            filters = arrayOf(android.text.InputFilter.LengthFilter(14))
            setPadding(40, 30, 40, 30)
            setBackgroundResource(com.mohallamart.app.R.drawable.bg_search_white)
        }
        val box = android.widget.FrameLayout(this).apply { setPadding(48, 8, 48, 0); addView(et) }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("📒 " + tr("Add customer to khata", "खाते में ग्राहक जोड़ें"))
            .setMessage(tr("The customer must already have MohallaMart. They will then see 'Khata' as a payment option in your shop.",
                "ग्राहक के पास मोहल्लामार्ट ऐप होना ज़रूरी है। फिर उन्हें आपकी दुकान में भुगतान का 'खाता' विकल्प दिखेगा।"))
            .setView(box)
            .setPositiveButton(tr("Add", "जोड़ें")) { _, _ ->
                val ph = et.text.toString().filter { it.isDigit() }
                if (ph.length < 10) toast(tr("Enter a valid 10-digit number", "सही 10 अंकों का नंबर डालें")) else add(ph)
            }
            .setNegativeButton(tr("Cancel", "रद्द करें"), null)
            .show()
    }

    private fun add(phone: String) {
        val ld = Loading.show(this, tr("Please wait…", "कृपया रुकें…"))
        lifecycleScope.launch {
            val r = apiCall { Net.api.khataAdd(KhataAddIn(phone)) }
            ld.dismiss()
            r.onSuccess { a ->
                toast(tr("${a.name ?: "Customer"} added ✅", "${a.name ?: "ग्राहक"} जुड़ गया ✅"))
                load()
            }.onFailure { errorDialog(it.message ?: "") }
        }
    }

    private fun openDetail(id: Long) {
        val ld = Loading.show(this, "")
        lifecycleScope.launch {
            val r = apiCall { Net.api.khataDetail(id) }
            ld.dismiss()
            r.onSuccess { d -> showDetail(d.account, d.entries) }.onFailure { fail(it) }
        }
    }

    private fun showDetail(a: KhataAccount, entries: List<com.mohallamart.app.data.KhataEntry>) {
        val v = DialogKhataDetailBinding.inflate(LayoutInflater.from(this))
        val sheet = BottomSheetDialog(this)
        sheet.setContentView(v.root)
        v.tvName.text = a.name ?: ""
        v.tvPhone.text = a.phone?.let { "📞 $it" } ?: ""
        v.tvPhone.setOnClickListener { dial(a.phone) }
        v.tvBal.text = tr("Due: ${rupee(a.balance)}", "बकाया: ${rupee(a.balance)}")
        v.tvBal.setTextColor(getColor(if (a.balance > 0) com.mohallamart.app.R.color.mm_red else com.mohallamart.app.R.color.mm_primary))
        v.btnCredit.text = "➕ " + tr("Gave on credit", "उधार दिया")
        v.btnPay.text = "💵 " + tr("Got payment", "पैसे मिले")
        v.tvHistory.text = tr("History", "हिसाब")
        entries.forEach { e ->
            val row = ItemKhataEntryBinding.inflate(layoutInflater, v.entries, false)
            val credit = e.kind == "CREDIT"
            row.tvIcon.text = if (credit) "🛒" else "💵"
            row.tvTitle.text = if (credit) (if (e.orderId != null) tr("Order ${e.note ?: ""}", "ऑर्डर ${e.note ?: ""}") else tr("Credit", "उधार") + (e.note?.let { " • $it" } ?: ""))
                               else tr("Payment received", "भुगतान मिला") + (e.note?.let { " • $it" } ?: "")
            row.tvSub.text = e.createdAt.prettyTime()
            row.tvAmt.text = (if (credit) "+" else "−") + rupee(e.amount)
            row.tvAmt.setTextColor(getColor(if (credit) com.mohallamart.app.R.color.mm_red else com.mohallamart.app.R.color.mm_primary))
            v.entries.addView(row.root)
        }
        if (entries.isEmpty()) v.tvHistory.text = tr("History — nothing yet", "हिसाब — अभी कुछ नहीं")
        v.btnCredit.setOnClickListener {
            AmountDialog.show(this, "➕", tr("Gave on credit", "उधार दिया"), a.name, tr("Save", "सेव करें")) { amt, note ->
                sheet.dismiss(); entry(a.id, "CREDIT", amt, note)
            }
        }
        v.btnPay.setOnClickListener {
            AmountDialog.show(this, "💵", tr("Got payment", "पैसे मिले"), tr("Due now ${rupee(a.balance)}", "अभी बकाया ${rupee(a.balance)}"), tr("Save", "सेव करें")) { amt, note ->
                sheet.dismiss(); entry(a.id, "PAYMENT", amt, note)
            }
        }
        v.btnRemove.text = "🗑 " + tr("Remove from khata (only when due is ₹0)", "खाते से हटाएँ (सिर्फ़ जब बकाया ₹0 हो)")
        v.btnRemove.setOnClickListener {
            MmDialog.confirm(this, "🗑", tr("Remove this khata?", "यह खाता हटाएँ?"), a.name, tr("Yes, remove", "हाँ, हटाएँ"), tr("No", "नहीं"), danger = true) {
                sheet.dismiss()
                val ld = Loading.show(this, "")
                lifecycleScope.launch {
                    val r = apiCall { Net.api.khataRemove(a.id) }
                    ld.dismiss()
                    r.onSuccess { load() }.onFailure { errorDialog(it.message ?: "") }
                }
            }
        }
        sheet.show()
    }

    private fun entry(id: Long, kind: String, amount: Int, note: String?) {
        val ld = Loading.show(this, tr("Saving…", "सेव हो रहा है…"))
        lifecycleScope.launch {
            val r = apiCall { Net.api.khataEntry(id, KhataEntryIn(kind, amount, note)) }
            ld.dismiss()
            r.onSuccess { toast(tr("Saved ✅", "सेव हो गया ✅")); load() }.onFailure { errorDialog(it.message ?: "") }
        }
    }
}
