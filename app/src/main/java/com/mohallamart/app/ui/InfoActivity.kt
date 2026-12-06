package com.mohallamart.app.ui

import android.os.Bundle
import android.view.LayoutInflater
import com.mohallamart.app.databinding.ActivityInfoBinding
import com.mohallamart.app.databinding.ItemInfoSectionBinding
import com.mohallamart.app.util.tr

/** Privacy Policy / App Rules / About — teeno ek hi screen, page extra se chunta hai. */
class InfoActivity : BaseActivity() {
    companion object {
        const val EXTRA_PAGE = "page"
        const val PRIVACY = "privacy"
        const val RULES = "rules"
        const val ABOUT = "about"
    }

    private class Sec(val icon: String, val title: String, val body: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivityInfoBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBack.setOnClickListener { finish() }
        val page = intent.getStringExtra(EXTRA_PAGE) ?: ABOUT
        val (head, secs) = when (page) {
            PRIVACY -> tr("Privacy Policy", "गोपनीयता नीति") to privacy()
            RULES -> tr("App Rules", "ऐप के नियम") to rules()
            else -> tr("About MohallaMart", "मोहल्लामार्ट के बारे में") to about()
        }
        b.tvHeader.text = head
        val inf = LayoutInflater.from(this)
        secs.forEachIndexed { i, s ->
            val v = ItemInfoSectionBinding.inflate(inf, b.box, false)
            v.tvIcon.text = s.icon; v.tvTitle.text = s.title; v.tvBody.text = s.body
            b.box.addView(v.root)
            v.root.alpha = 0f; v.root.translationY = 40f
            v.root.animate().alpha(1f).translationY(0f).setStartDelay(90L * i).setDuration(320).start()
        }
    }

    private fun about() = listOf(
        Sec("🛒", tr("What is MohallaMart?", "मोहल्लामार्ट क्या है?"),
            tr("MohallaMart connects you with kirana and general stores in your own neighbourhood. Pick what you need, place the order, and the shopkeeper delivers it to your door.",
                "मोहल्लामार्ट आपको आपके अपने मोहल्ले की किराना और जनरल स्टोर दुकानों से जोड़ता है। सामान चुनें, ऑर्डर करें और दुकानदार उसे आपके दरवाज़े तक पहुँचाएगा।")),
        Sec("🏪", tr("For shopkeepers", "दुकानदारों के लिए"),
            tr("Shopkeepers can put their products online, receive orders with a sound alert, and collect cash or UPI payment on delivery. No commission app in between — you deal directly with your customer.",
                "दुकानदार अपना सामान ऑनलाइन रख सकते हैं, आवाज़ के साथ ऑर्डर पा सकते हैं और डिलीवरी पर कैश या UPI से पैसे ले सकते हैं। बीच में कोई कमीशन नहीं — आप सीधे अपने ग्राहक से लेन-देन करते हैं।")),
        Sec("📍", tr("Why nearby?", "पास की दुकान क्यों?"),
            tr("Money and time stay in the neighbourhood. Delivery is quick, charges are small, and you support the shop you already know.",
                "पैसा और समय मोहल्ले में ही रहता है। डिलीवरी जल्दी होती है, खर्च कम लगता है और आप उसी दुकान का साथ देते हैं जिसे आप जानते हैं।")),
        Sec("💬", tr("Need help?", "मदद चाहिए?"),
            tr("Open Profile → Support to tell us about any order or payment problem.",
                "प्रोफ़ाइल → सहायता खोलकर किसी भी ऑर्डर या पेमेंट की समस्या हमें बताएँ।"))
    )

    private fun privacy() = listOf(
        Sec("📥", tr("What we collect", "हम क्या जानकारी लेते हैं"),
            tr("Your Google name, email and photo; your phone number and delivery address; your approximate location to find nearby shops; and your orders. Shopkeepers also give shop details and a UPI ID.",
                "आपका Google नाम, ईमेल और फ़ोटो; फ़ोन नंबर और डिलीवरी पता; पास की दुकानें दिखाने के लिए आपकी लोकेशन; और आपके ऑर्डर। दुकानदार दुकान की जानकारी और UPI आईडी भी देते हैं।")),
        Sec("🎯", tr("How we use it", "हम इसका उपयोग कैसे करते हैं"),
            tr("Only to run the app: show shops near you, deliver your order, send order notifications, and answer your support messages.",
                "सिर्फ़ ऐप चलाने के लिए: आपके पास की दुकानें दिखाना, ऑर्डर पहुँचाना, ऑर्डर की सूचनाएँ भेजना और आपके सहायता संदेशों का जवाब देना।")),
        Sec("🤝", tr("Who sees it", "इसे कौन देखता है"),
            tr("When you order, that shop sees your name, phone number and address so it can deliver. We do not sell your data and we do not show ads.",
                "ऑर्डर करने पर वह दुकान आपका नाम, फ़ोन नंबर और पता देखती है ताकि डिलीवरी कर सके। हम आपका डेटा बेचते नहीं हैं और विज्ञापन नहीं दिखाते।")),
        Sec("📍", tr("Location", "लोकेशन"),
            tr("Location is used only while you use the app to find nearby shops and calculate delivery distance. You can deny permission and still pick your area by hand.",
                "लोकेशन सिर्फ़ ऐप चलाते समय पास की दुकानें खोजने और डिलीवरी की दूरी निकालने के लिए इस्तेमाल होती है। आप अनुमति न देकर भी अपना इलाका हाथ से चुन सकते हैं।")),
        Sec("🔐", tr("Safety & your choices", "सुरक्षा और आपके विकल्प"),
            tr("Data travels over secure connections. You can edit your address and phone any time in Profile. To delete your account and data, write to us from Profile → Support.",
                "डेटा सुरक्षित कनेक्शन से भेजा जाता है। आप प्रोफ़ाइल में कभी भी अपना पता और फ़ोन बदल सकते हैं। खाता और डेटा हटवाने के लिए प्रोफ़ाइल → सहायता से हमें लिखें।"))
    )

    private fun rules() = listOf(
        Sec("🛍️", tr("For customers", "ग्राहकों के लिए"),
            tr("Give a correct phone number and address. Keep your phone reachable during delivery. Pay the shopkeeper by cash or UPI when the order arrives. Do not place fake or prank orders.",
                "सही फ़ोन नंबर और पता दें। डिलीवरी के समय फ़ोन चालू रखें। ऑर्डर पहुँचने पर दुकानदार को कैश या UPI से भुगतान करें। नकली या मज़ाक के ऑर्डर न करें।")),
        Sec("🏪", tr("For shopkeepers", "दुकानदारों के लिए"),
            tr("Keep stock and prices up to date. Accept only what you can deliver. Never charge more than the price shown in the app. Treat customers politely and keep their details private.",
                "स्टॉक और दाम अपडेट रखें। सिर्फ़ वही ऑर्डर स्वीकार करें जो आप पहुँचा सकें। ऐप में दिखे दाम से ज़्यादा न लें। ग्राहकों से विनम्रता से पेश आएँ और उनकी जानकारी गोपनीय रखें।")),
        Sec("❌", tr("Cancelling", "ऑर्डर रद्द करना"),
            tr("A customer can cancel before the shopkeeper accepts the order. A shopkeeper may reject or cancel with a reason such as out of stock or too far.",
                "ग्राहक दुकानदार के स्वीकार करने से पहले ऑर्डर रद्द कर सकता है। दुकानदार स्टॉक खत्म या बहुत दूर जैसे कारण के साथ ऑर्डर अस्वीकार या रद्द कर सकता है।")),
        Sec("🚫", tr("Not allowed", "मना है"),
            tr("Illegal or banned items, abusive behaviour, fake reviews or details, and misuse of the app. Accounts that break these rules can be blocked.",
                "गैर-क़ानूनी या प्रतिबंधित सामान, गाली-गलौज, नकली जानकारी और ऐप का दुरुपयोग। इन नियमों को तोड़ने वाले खाते बंद किए जा सकते हैं।")),
        Sec("⚖️", tr("Disputes", "विवाद"),
            tr("If something goes wrong with an order or payment, send us a message from Profile → Support with the order number. We will look into it.",
                "ऑर्डर या पेमेंट में कुछ गड़बड़ हो तो प्रोफ़ाइल → सहायता से ऑर्डर नंबर के साथ हमें संदेश भेजें। हम उसे देखेंगे।"))
    )
}
