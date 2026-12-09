package com.mohallamart.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.mohallamart.app.R
import com.mohallamart.app.data.Net
import com.mohallamart.app.data.StoreSession
import com.mohallamart.app.data.SupportIn
import com.mohallamart.app.data.apiCall
import com.mohallamart.app.data.userMessage
import com.mohallamart.app.databinding.ActivitySupportBinding
import com.mohallamart.app.databinding.ItemChatBotBinding
import com.mohallamart.app.databinding.ItemChatNoteBinding
import com.mohallamart.app.databinding.ItemChatUserBinding
import com.mohallamart.app.util.dp
import com.mohallamart.app.util.prettyTime
import com.mohallamart.app.util.show
import com.mohallamart.app.util.toast
import com.mohallamart.app.util.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Support = chat jaisa. Bot topic puchta hai -> taiyaar messages (36) me se sahi wala chuno -> team ko jata hai.
 * Khud likhne par bhi milta-julta message dhoondh ke category aur madad-tip de deta hai.
 * Neeche hamesha email option.
 */
class SupportActivity : BaseActivity() {
    private lateinit var b: ActivitySupportBinding
    private val chat = ChatAdapter()
    private var recentOrders: List<String> = emptyList()
    private var level = 0                     // 0 = topics, 1 = us topic ke messages
    private var sending = false
    private var lastPanel: (() -> Unit)? = null
    private var showingSuggestions = false
    private var writeMode = false
    private var writeCategory = "OTHER"

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.hideSoftInputFromWindow(b.etInput.windowToken, 0)
    }

    private class Pending(val category: String, val message: String, val orderCode: String?, val tip: String?)

    private fun mail() = getString(R.string.support_email)
    private val isShopkeeper get() = StoreSession.store?.status == "APPROVED"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySupportBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.btnBack.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    sending -> {}
                    level > 0 -> { level = 0; showTopics() }
                    else -> { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
                }
            }
        })

        b.tvHeader.text = tr("Support", "सहायता")
        b.tvSub.text = tr("We reply to your message soon", "हम जल्द आपके संदेश का जवाब देंगे")
        b.etInput.hint = tr("Type your problem here…", "अपनी समस्या यहाँ लिखें…")
        b.tvHelpMail.text = tr("📧 For more help, email us at ${mail()}", "📧 और मदद के लिए हमें ${mail()} पर ईमेल करें")
        b.tvHelpMail.setOnClickListener { openMail() }

        b.rvChat.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = false }
        b.rvChat.adapter = chat
        b.rvChat.itemAnimator = androidx.recyclerview.widget.DefaultItemAnimator()

        b.btnSend.setOnClickListener { onTyped() }

        lifecycleScope.launch {
            // purane messages + recent orders (chat ke upar)
            apiCall { Net.api.myOrders() }.onSuccess { l -> recentOrders = l.take(5).map { it.orderCode } }
            apiCall { Net.api.mySupport() }.onSuccess { list ->
                val old = list.take(8).reversed()
                if (old.isNotEmpty()) {
                    chat.add(Msg.Note(tr("Your earlier messages", "आपके पिछले संदेश")))
                    old.forEach { m ->
                        val st = if (m.status == "DONE") tr("✅ Resolved", "✅ हल हुआ") else tr("⏳ Open", "⏳ खुला")
                        chat.add(Msg.User(m.message + "\n\n" + st + " • " + m.createdAt.prettyTime()))
                        if (!m.adminReply.isNullOrBlank()) chat.add(Msg.Bot("💬 " + tr("Reply from our team:", "हमारी टीम का जवाब:") + "\n" + m.adminReply))
                    }
                    chat.add(Msg.Note(tr("— new chat —", "— नई चैट —")))
                }
            }
            val name = Net.prefs.userName.substringBefore(' ').ifBlank { tr("there", "जी") }
            botSay(tr("Hi $name! 👋 I'm your MohallaMart helper. What do you need help with?",
                "नमस्ते $name! 👋 मैं आपका मोहल्लामार्ट सहायक हूँ। आपको किस बारे में मदद चाहिए?"))
            showTopics()
        }
    }

    // ---------------- chat helpers ----------------
    private suspend fun botSay(text: String) {
        delay(280)
        chat.add(Msg.Bot(text)); scrollDown()
    }

    private fun userSay(text: String) { chat.add(Msg.User(text)); scrollDown() }
    private fun scrollDown() = b.rvChat.post { if (chat.itemCount > 0) b.rvChat.smoothScrollToPosition(chat.itemCount - 1) }

    /** Neeche ke "reply" buttons (quick replies). */
    private fun showReplies(items: List<Pair<String, () -> Unit>>, primaryFirst: Boolean = false) {
        if (items.isNotEmpty()) { /* nayi list: suggestions flag wahi rahe jo caller ne set kiya */ } else showingSuggestions = false
        val box = b.replies
        box.removeAllViews()
        if (items.isEmpty()) { b.svReplies.show(false); return }
        items.forEachIndexed { i, (label, action) ->
            val btn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = label
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                cornerRadius = dp(22)
                minimumHeight = dp(48)
                textSize = 14f
                if (primaryFirst && i == 0) {
                    backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.mm_primary)); setTextColor(getColor(android.R.color.white))
                } else setTextColor(getColor(R.color.mm_text))
                setOnClickListener { if (!sending) action() }
            }
            box.addView(btn, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4); bottomMargin = dp(2) })
            btn.alpha = 0f; btn.translationY = dp(14).toFloat()
            btn.animate().alpha(1f).translationY(0f).setStartDelay(35L * i.coerceAtMost(10)).setDuration(220).start()
        }
        b.svReplies.show(true)
        b.svReplies.post {   // bahut options ho to ek limit tak hi unchi (scroll hoga)
            val maxH = (resources.displayMetrics.heightPixels * 0.42f).toInt()
            val lp = b.svReplies.layoutParams
            lp.height = if (box.height > maxH) maxH else ViewGroup.LayoutParams.WRAP_CONTENT
            b.svReplies.layoutParams = lp
        }
    }

    // ---------------- flow ----------------
    private fun showTopics() {
        level = 0
        writeMode = false
        b.inputBar.show(false)
        hideKeyboard()
        val list = SupportCatalog.topics.filter { it.code != "OTHER" && (it.code != "SHOP" || isShopkeeper) }
        val panel = {
            showReplies(list.map { t -> t.label to { onTopic(t) } } +
                (tr("✍️  My problem is not listed — message us", "✍️  मेरी समस्या यहाँ नहीं है — हमें लिखें") to { startWrite("OTHER") }))
        }
        lastPanel = panel; panel()
    }

    private fun onTopic(t: Topic) {
        level = 1
        showReplies(emptyList())
        userSay(t.label)
        lifecycleScope.launch {
            botSay(tr("Tap the one that matches your problem — you'll get the answer right here:", "जो आपकी समस्या से मेल खाए उस पर दबाएँ — जवाब यहीं मिल जाएगा:"))
            val items = SupportCatalog.forTopic(t.code).map { p -> p.text to { onPreset(p) } } +
                (tr("✍️  Not listed — message us", "✍️  यहाँ नहीं है — हमें लिखें") to { startWrite(t.code) }) +
                (tr("⬅️  Back to topics", "⬅️  वापस विषयों पर") to { level = 0; showTopics() })
            lastPanel = { showReplies(items) }; showReplies(items)
        }
    }

    /** Taiyaar msg dabane par seedha jawab (team ko kuch nahi jata). */
    private fun onPreset(p: Preset) {
        showReplies(emptyList())
        userSay(p.text)
        lifecycleScope.launch {
            botSay("💡 " + p.tip)
            val again = lastPanel
            showReplies(listOf(
                tr("✅  Got it, thanks", "✅  समझ गया, धन्यवाद") to { level = 0; showTopics() },
                tr("↩️  See other problems of this topic", "↩️  इसी विषय की और समस्याएँ") to { again?.invoke() ?: showTopics() },
                tr("✍️  Still need help — message us", "✍️  फिर भी मदद चाहिए — हमें लिखें") to { startWrite(p.topic) }
            ), primaryFirst = true)
        }
    }

    /** Apna message likho -> team ko jata hai, jawab yahin + notification me aata hai. */
    private fun startWrite(category: String) {
        level = 1
        writeMode = true
        writeCategory = category
        showReplies(emptyList())
        userSay(tr("✍️ I want to message the team", "✍️ मैं टीम को संदेश लिखना चाहता/चाहती हूँ"))
        lifecycleScope.launch {
            botSay(tr("Write your problem below and tap send. Mention your order number if it is about an order. Our team will reply here and send you a notification.",
                "अपनी समस्या नीचे लिखकर भेजें। ऑर्डर से जुड़ी हो तो ऑर्डर नंबर लिखें। हमारी टीम यहीं जवाब देगी और आपको नोटिफ़िकेशन आएगा।"))
            b.inputBar.show(true)
            b.etInput.requestFocus()
            showReplies(listOf(tr("⬅️  Back to topics", "⬅️  वापस विषयों पर") to { level = 0; showTopics() }))
        }
    }

    private fun confirm(pd: Pending) {
        showReplies(emptyList())
        if (pd.message.isNotBlank() && writeMode) { send(pd); return }
        lifecycleScope.launch {
            if (pd.orderCode != null) userSay("🧾 ${pd.orderCode}")
            val tip = pd.tip?.let { "💡 $it\n\n" } ?: ""
            botSay(tip + tr("Shall I send this to our team?", "क्या मैं इसे हमारी टीम को भेज दूँ?"))
            showReplies(listOf(
                tr("📨  Yes, send to team", "📨  हाँ, टीम को भेजें") to { send(pd) },
                tr("↩️  No, choose another", "↩️  नहीं, कुछ और चुनें") to { level = 0; showTopics() }
            ), primaryFirst = true)
        }
    }

    private fun send(pd: Pending) {
        if (sending) return
        sending = true
        showReplies(emptyList())
        lifecycleScope.launch {
            val ld = com.mohallamart.app.util.Loading.show(this@SupportActivity, tr("Sending…", "भेज रहे हैं…"))
            val r = try { apiCall { Net.api.sendSupport(SupportIn(pd.category, pd.orderCode, pd.message)) } } finally { ld.dismiss(); sending = false }
            r.onSuccess {
                writeMode = false; b.inputBar.show(false); hideKeyboard()
                botSay(tr("✅ Sent! Our team will read it and reply here — you'll also get a notification.",
                    "✅ भेज दिया! हमारी टीम पढ़कर यहीं जवाब देगी — आपको नोटिफ़िकेशन भी आएगा।"))
                showReplies(listOf(
                    tr("💬  Another problem", "💬  कोई और समस्या") to { showTopics() },
                    tr("📧  Email us too", "📧  ईमेल भी करें") to { openMail() }
                ))
            }.onFailure {
                botSay("⚠️ " + it.userMessage())
                showReplies(listOf(
                    tr("🔁  Try again", "🔁  फिर कोशिश करें") to { send(pd) },
                    tr("📧  Email instead", "📧  ईमेल करें") to { openMail() }
                ), primaryFirst = true)
            }
        }
    }

    // ---------------- khud likhna ----------------
    private fun suggestFor(text: String) {
        if (sending) return
        val t = text.trim()
        if (t.length < 3) { if (showingSuggestions) { showingSuggestions = false; lastPanel?.invoke() }; return }
        val m = SupportCatalog.match(t)
        if (m.isEmpty()) { if (showingSuggestions) { showingSuggestions = false; lastPanel?.invoke() }; return }
        showingSuggestions = true
        showReplies(m.map { p -> "💡 ${p.text}" to { b.etInput.setText(""); onPreset(p) } })
    }

    private fun onTyped() {
        val txt = b.etInput.text.toString().trim()
        if (sending) return
        if (!writeMode) { startWrite("OTHER"); return }
        if (txt.length < 5) { toast(tr("Please write at least 5 characters", "कृपया कम से कम 5 अक्षर लिखें")); return }
        b.etInput.setText("")
        val code = Regex("ORD-\\d{3,10}", RegexOption.IGNORE_CASE).find(txt)?.value?.uppercase()
        showReplies(emptyList())
        userSay(txt)
        send(Pending(writeCategory, txt, code, null))
    }

    /** mailto khole; mail app na ho to address copy. */
    private fun openMail() {
        val i = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(mail()))
            putExtra(Intent.EXTRA_SUBJECT, tr("MohallaMart support", "मोहल्लामार्ट सहायता"))
            putExtra(Intent.EXTRA_TEXT, "\n\n—\n${Net.prefs.userName} (${Net.prefs.userEmail})")
        }
        try { startActivity(i) } catch (e: Exception) {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("email", mail()))
            toast(tr("No mail app found. Email address copied.", "कोई मेल ऐप नहीं मिला। ईमेल पता कॉपी हो गया।"))
        }
    }

    // ---------------- adapter ----------------
    private sealed class Msg {
        class Bot(val text: String) : Msg()
        class User(val text: String) : Msg()
        class Note(val text: String) : Msg()
    }

    private class ChatAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private val items = mutableListOf<Msg>()
        private var lastAnimated = -1

        fun add(m: Msg) { items.add(m); notifyItemInserted(items.size - 1) }
        override fun getItemCount() = items.size
        override fun getItemViewType(p: Int) = when (items[p]) { is Msg.Bot -> 0; is Msg.User -> 1; is Msg.Note -> 2 }

        class VH(v: View, val tv: TextView) : RecyclerView.ViewHolder(v)

        override fun onCreateViewHolder(parent: ViewGroup, t: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return when (t) {
                0 -> ItemChatBotBinding.inflate(inf, parent, false).let { VH(it.root, it.tvMsg) }
                1 -> ItemChatUserBinding.inflate(inf, parent, false).let { VH(it.root, it.tvMsg) }
                else -> ItemChatNoteBinding.inflate(inf, parent, false).let { VH(it.root, it.tvMsg) }
            }
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, p: Int) {
            val vh = h as VH
            vh.tv.text = when (val m = items[p]) { is Msg.Bot -> m.text; is Msg.User -> m.text; is Msg.Note -> m.text }
            if (p > lastAnimated) {   // nayi bubble: neeche se slide + fade
                lastAnimated = p
                vh.itemView.alpha = 0f
                vh.itemView.translationY = 40f
                vh.itemView.animate().alpha(1f).translationY(0f).setDuration(260).start()
            } else { vh.itemView.alpha = 1f; vh.itemView.translationY = 0f }
        }
    }
}
