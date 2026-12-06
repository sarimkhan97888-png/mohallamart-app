package com.mohallamart.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.Chip
import com.mohallamart.app.R
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.SupportIn
import com.mohallamart.app.data.SupportMsg
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.databinding.ActivitySupportBinding
import com.mohallamart.app.databinding.ItemInfoSectionBinding
import com.mohallamart.app.util.Loading
import com.mohallamart.app.util.MmDialog
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.show
import com.mohallamart.app.util.toast
import com.mohallamart.app.util.tr
import kotlinx.coroutines.launch

/** Support: app ke andar message (save hokar admin ko jata hai) ya seedha email. */
class SupportActivity : BaseActivity() {
    private lateinit var b: ActivitySupportBinding
    private var category = "ORDER"
    private var formOpen = false
    private var sending = false

    private fun mail() = getString(R.string.support_email)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySupportBinding.inflate(layoutInflater)
        setContentView(b.root)

        // back arrow + system back: form khula ho to pehle form band
        b.btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (formOpen && !sending) toggleForm(false) else { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
            }
        })

        b.tvHeader.text = tr("Support", "सहायता")
        b.tvHeroTitle.text = tr("How can we help?", "हम कैसे मदद करें?")
        b.tvHeroSub.text = tr("Problem with an order or a payment? Write to us — we save your message and look into it.",
            "ऑर्डर या पेमेंट में दिक्कत है? हमें लिखें — हम आपका संदेश सुरक्षित रखकर उसे देखेंगे।")
        b.tvOptMsgTitle.text = tr("Send a message here", "यहीं संदेश भेजें")
        b.tvOptMsgSub.text = tr("Saved in the app and sent to our team", "ऐप में सेव होकर हमारी टीम को जाता है")
        b.tvOptMailTitle.text = tr("Email us", "ईमेल करें")
        b.tvOptMailSub.text = tr("Write your problem to ${mail()}", "अपनी समस्या ${mail()} पर लिखें")
        b.optMessage.setOnClickListener { toggleForm(!formOpen) }
        b.optEmail.setOnClickListener { openMail() }

        b.tvTopic.text = tr("What is it about?", "किस बारे में है?")
        setupTopics()
        b.tilOrder.hint = tr("Order number (optional)", "ऑर्डर नंबर (वैकल्पिक)")
        b.tilMsg.hint = tr("Describe your problem", "अपनी समस्या लिखें")
        b.btnSend.text = tr("📨  Send message", "📨  संदेश भेजें")
        b.btnSend.setOnClickListener { send() }
        b.tvHistory.text = tr("📂  My messages", "📂  मेरे संदेश")

        // ek-ek karke aate hain
        listOf(b.hero, b.options).forEachIndexed { i, v ->
            v.alpha = 0f; v.translationY = 40f
            v.animate().alpha(1f).translationY(0f).setStartDelay(100L * i).setDuration(320).start()
        }
        loadRecentOrders()
        loadHistory()
    }

    private fun toggleForm(open: Boolean) {
        formOpen = open
        b.tvOptArrow.animate().rotation(if (open) 180f else 0f).setDuration(200).start()
        if (open) {
            b.form.alpha = 0f; b.form.show(true)
            b.form.animate().alpha(1f).setDuration(250).start()
        } else b.form.show(false)
    }

    private fun setupTopics() {
        val topics = listOf(
            Triple("ORDER", "🛍️", tr("Order", "ऑर्डर")),
            Triple("PAYMENT", "💳", tr("Payment", "पेमेंट")),
            Triple("OTHER", "💬", tr("Other", "अन्य"))
        )
        b.chipTopic.removeAllViews()
        topics.forEach { (code, emoji, label) ->
            b.chipTopic.addView(Chip(this).apply {
                id = View.generateViewId()
                text = "$emoji $label"
                tag = code
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = code == category
            })
        }
        b.chipTopic.setOnCheckedStateChangeListener { g, ids ->
            val id = ids.firstOrNull() ?: return@setOnCheckedStateChangeListener
            category = g.findViewById<Chip>(id).tag as String
        }
    }

    private fun loadRecentOrders() {
        lifecycleScope.launch {
            apiCall { Net.api.myOrders() }.onSuccess { list ->
                val recent = list.take(5)
                if (recent.isEmpty()) return@onSuccess
                b.tvRecent.text = tr("Tap to pick a recent order", "हाल का ऑर्डर चुनने के लिए दबाएँ")
                b.tvRecent.show(true); b.scrollRecent.show(true)
                b.chipRecent.removeAllViews()
                recent.forEach { o ->
                    b.chipRecent.addView(Chip(this@SupportActivity).apply {
                        text = o.orderCode
                        setOnClickListener { b.etOrder.setText(o.orderCode) }
                    })
                }
            }
        }
    }

    private fun send() {
        if (sending) return
        val msg = b.etMsg.text.toString().trim()
        val code = b.etOrder.text.toString().trim().uppercase().ifEmpty { null }
        b.tilMsg.error = null
        if (msg.length < 5) { b.tilMsg.error = tr("Please write at least a few words", "कृपया कुछ शब्द ज़रूर लिखें"); return }
        sending = true
        b.btnSend.isEnabled = false
        val ld = Loading.show(this, tr("Sending…", "भेज रहे हैं…"))
        lifecycleScope.launch {
            val r = apiCall { Net.api.sendSupport(SupportIn(category, code, msg)) }
            ld.dismiss()
            sending = false
            b.btnSend.isEnabled = true
            r.onSuccess {
                b.etMsg.setText(""); b.etOrder.setText("")
                toggleForm(false)
                MmDialog.show(this@SupportActivity, "✅", tr("Message sent", "संदेश भेज दिया"),
                    tr("We have saved your message and our team will look into it.", "हमने आपका संदेश सेव कर लिया है, हमारी टीम उसे देखेगी।"),
                    tr("OK", "ठीक है"))
                loadHistory()
            }.onFailure { fail(it) }
        }
    }

    private fun loadHistory() {
        lifecycleScope.launch {
            apiCall { Net.api.mySupport() }.onSuccess { list -> renderHistory(list) }
        }
    }

    private fun renderHistory(list: List<SupportMsg>) {
        b.history.removeAllViews()
        b.tvHistory.show(list.isNotEmpty())
        val inf = LayoutInflater.from(this)
        list.forEach { m ->
            val v = ItemInfoSectionBinding.inflate(inf, b.history, false)
            val icon = when (m.category) { "PAYMENT" -> "💳"; "ORDER" -> "🛍️"; else -> "💬" }
            v.tvIcon.text = icon
            val topic = when (m.category) { "PAYMENT" -> tr("Payment", "पेमेंट"); "ORDER" -> tr("Order", "ऑर्डर"); else -> tr("Other", "अन्य") }
            val state = if (m.status == "DONE") tr("✅ Resolved", "✅ हल हुआ") else tr("⏳ Open", "⏳ खुला")
            v.tvTitle.text = "$topic • $state"
            v.tvBody.text = (m.orderCode?.let { "#$it\n" } ?: "") + m.message + "\n" + m.createdAt.prettyTime()
            b.history.addView(v.root)
        }
    }

    /** mailto khole; koi mail app na ho to address copy kar do. */
    private fun openMail() {
        val subject = tr("MohallaMart support", "मोहल्लामार्ट सहायता")
        val i = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(mail()))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, "\n\n—\n${Net.prefs.userName} (${Net.prefs.userEmail})")
        }
        try { startActivity(i) } catch (e: Exception) {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("email", mail()))
            toast(tr("No mail app found. Email address copied.", "कोई मेल ऐप नहीं मिला। ईमेल पता कॉपी हो गया।"))
        }
    }
}
