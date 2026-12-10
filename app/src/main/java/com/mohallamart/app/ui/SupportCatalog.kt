package com.mohallamart.app.ui

import com.mohallamart.app.util.tr

/** Support chat ke topics aur taiyaar (preset) messages. `en` hi server ko jata hai (team padh sake), `hi` sirf dikhane ke liye. */
data class Topic(val code: String, val emoji: String, val en: String, val hi: String) {
    val label get() = "$emoji " + tr(en, hi)
}

class Preset(
    val id: String, val topic: String, val en: String, val hi: String,
    val tipEn: String, val tipHi: String, val needsOrder: Boolean, val words: String
) {
    val text get() = tr(en, hi)
    val tip get() = tr(tipEn, tipHi)
}

object SupportCatalog {
    val topics = listOf(
        Topic("ORDER", "🛍️", "My order", "मेरा ऑर्डर"),
        Topic("PAYMENT", "💳", "Payment", "भुगतान"),
        Topic("DELIVERY", "🛵", "Delivery", "डिलीवरी"),
        Topic("PRODUCT", "📦", "Products", "सामान"),
        Topic("ACCOUNT", "👤", "My account", "मेरा खाता"),
        Topic("SHOP", "🏪", "My shop (shopkeepers)", "मेरी दुकान (दुकानदार)"),
        Topic("OTHER", "💬", "Something else", "कुछ और")
    )

    private fun p(id: String, topic: String, en: String, hi: String, tipEn: String, tipHi: String, order: Boolean, words: String) =
        Preset(id, topic, en, hi, tipEn, tipHi, order, words)

    val presets: List<Preset> = listOf(
        // ---- ORDER ----
        p("o_wait", "ORDER", "I placed an order but the shop has not accepted it yet.", "मैंने ऑर्डर किया पर दुकान ने अभी स्वीकार नहीं किया।",
            "Shops usually accept within a few minutes. If it is still waiting after 15 minutes, you can cancel it from Orders and order again.",
            "दुकानें आमतौर पर कुछ ही मिनट में स्वीकार कर लेती हैं। 15 मिनट बाद भी इंतज़ार हो तो ऑर्डर्स से रद्द करके दोबारा ऑर्डर करें।", true,
            "accept not accepted wait pending placed accept nhi stuck intezar"),
        p("o_cancel", "ORDER", "I want to cancel my order.", "मैं अपना ऑर्डर रद्द करना चाहता/चाहती हूँ।",
            "Open Orders, tap the order and press Cancel. You can cancel until it is out for delivery.",
            "ऑर्डर्स खोलें, ऑर्डर पर दबाएँ और रद्द करें दबाएँ। डिलीवरी के लिए निकलने से पहले तक रद्द हो सकता है।", true,
            "cancel radd band nhi chahiye cancel karna"),
        p("o_wrong", "ORDER", "I received a wrong or missing item in my order.", "मेरे ऑर्डर में गलत या कम सामान आया।",
            "Sorry about that. We will pass this to the shop. Please keep the item and packaging until it is sorted out.",
            "असुविधा के लिए खेद है। हम यह दुकान तक पहुँचाएँगे। मामला सुलझने तक सामान और पैकिंग संभालकर रखें।", true,
            "wrong missing galat kam item saman less different"),
        p("o_change", "ORDER", "I want to change the items or quantity of my order.", "मैं अपने ऑर्डर का सामान या मात्रा बदलना चाहता/चाहती हूँ।",
            "An order cannot be edited after it is placed. Cancel it (if not out for delivery) and place a new order.",
            "ऑर्डर होने के बाद बदला नहीं जा सकता। (डिलीवरी के लिए निकलने से पहले) उसे रद्द करके नया ऑर्डर करें।", true,
            "change edit quantity badalna add item more less"),
        p("o_status", "ORDER", "My order status is not updating.", "मेरे ऑर्डर का स्टेटस अपडेट नहीं हो रहा।",
            "Pull down on the order screen to refresh. If it is still stuck, send this and we will check.",
            "ऑर्डर स्क्रीन पर नीचे खींचकर रिफ्रेश करें। फिर भी अटका हो तो इसे भेजें, हम जाँचेंगे।", true,
            "status update stuck refresh tracking not updating"),
        p("o_error", "ORDER", "I cannot place an order, the app shows an error.", "मैं ऑर्डर नहीं कर पा रहा/रही, ऐप में एरर आ रहा है।",
            "Check that your internet is on and the shop is open. If the error continues, send this to us.",
            "देखें कि इंटरनेट चालू है और दुकान खुली है। एरर बना रहे तो हमें भेजें।", false,
            "error cannot place order nahi ho raha problem failed"),
        // ---- PAYMENT ----
        p("p_double", "PAYMENT", "I was charged twice for one order.", "एक ऑर्डर के लिए दो बार पैसे कटे।",
            "Payments go directly to the shopkeeper by cash or UPI. Please send the UPI reference (UTR) with your order number so we can check.",
            "भुगतान सीधे दुकानदार को कैश या UPI से होता है। कृपया ऑर्डर नंबर के साथ UPI संदर्भ (UTR) बताएँ ताकि हम जाँच सकें।", true,
            "twice double charged paise kat gaye do baar deducted utr"),
        p("p_notrecv", "PAYMENT", "I paid by UPI but the shop says the payment was not received.", "मैंने UPI से भुगतान किया पर दुकान कहती है पैसे नहीं मिले।",
            "Keep the payment screenshot and the 12-digit UTR. Send this with your order number and we will contact the shop.",
            "भुगतान का स्क्रीनशॉट और 12 अंकों का UTR संभालकर रखें। ऑर्डर नंबर के साथ इसे भेजें, हम दुकान से बात करेंगे।", true,
            "upi paid not received payment nhi mila screenshot utr"),
        p("p_refund", "PAYMENT", "I want a refund for a cancelled order.", "रद्द हुए ऑर्डर का पैसा वापस चाहिए।",
            "If you already paid the shop for a cancelled order, the shop must return it. Send this with the order number and we will follow up.",
            "रद्द ऑर्डर का पैसा आपने दे दिया हो तो दुकान को लौटाना होगा। ऑर्डर नंबर के साथ भेजें, हम पूछताछ करेंगे।", true,
            "refund return wapas paise money back"),
        p("p_over", "PAYMENT", "The shop asked for more money than the price shown in the app.", "दुकान ने ऐप में दिखे दाम से ज़्यादा पैसे माँगे।",
            "Shops must charge only the total shown in the app. Please do not pay extra. Send this with the order number.",
            "दुकान को सिर्फ़ ऐप में दिखा कुल दाम लेना है। ज़्यादा पैसे न दें। ऑर्डर नंबर के साथ भेजें।", true,
            "extra more charged price zyada mehnga overcharge"),
        p("p_deliv", "PAYMENT", "The delivery charge shown is wrong.", "डिलीवरी चार्ज गलत दिख रहा है।",
            "Delivery charge depends on the distance and the shop's rate. Send this with the shop name and your address.",
            "डिलीवरी चार्ज दूरी और दुकान की दर पर निर्भर है। दुकान का नाम और अपना पता बताकर भेजें।", false,
            "delivery charge fee wrong zyada"),
        p("p_qr", "PAYMENT", "The UPI QR is not working.", "UPI QR काम नहीं कर रहा।",
            "You can also pay in cash on delivery if the shop allows it. Send this and we will tell the shopkeeper to check the UPI ID.",
            "दुकान अनुमति दे तो आप डिलीवरी पर कैश भी दे सकते हैं। इसे भेजें, हम दुकानदार से UPI आईडी जाँचने को कहेंगे।", true,
            "qr upi not working scan error"),
        // ---- DELIVERY ----
        p("d_late", "DELIVERY", "My order is very late.", "मेरा ऑर्डर बहुत देर से आ रहा है।",
            "You can call the shop from the order screen. If there is no answer, send this and we will check.",
            "ऑर्डर स्क्रीन से दुकान को कॉल करें। जवाब न मिले तो इसे भेजें, हम जाँचेंगे।", true,
            "late delay der deri not arrived abhi tak"),
        p("d_notrecv", "DELIVERY", "My order is marked delivered but I did not receive it.", "ऑर्डर डिलीवर दिख रहा है पर मुझे मिला नहीं।",
            "We take this seriously. We will contact the shop and get back to you. Please do not pay if you have not received it.",
            "हम इसे गंभीरता से लेते हैं। हम दुकान से बात करके आपको बताएँगे। सामान न मिला हो तो पैसे न दें।", true,
            "delivered not received nhi mila order received nhi hua"),
        p("d_rude", "DELIVERY", "The delivery person behaved badly.", "डिलीवरी करने वाले ने बुरा व्यवहार किया।",
            "Sorry for the experience. Please tell us what happened with the order number and the shop name.",
            "इस अनुभव के लिए खेद है। ऑर्डर नंबर और दुकान का नाम देकर बताएँ क्या हुआ।", true,
            "rude behaviour bad misbehave gaali badtameezi"),
        p("d_addr", "DELIVERY", "I want to change the delivery address of my order.", "मैं अपने ऑर्डर का डिलीवरी पता बदलना चाहता/चाहती हूँ।",
            "Address cannot be changed after ordering. Call the shop from the order screen, or cancel and order again with the right address.",
            "ऑर्डर के बाद पता नहीं बदला जा सकता। ऑर्डर स्क्रीन से दुकान को कॉल करें, या रद्द करके सही पते से दोबारा ऑर्डर करें।", true,
            "address change pata badalna location"),
        p("d_far", "DELIVERY", "The shop says my address is too far or not deliverable.", "दुकान कहती है मेरा पता बहुत दूर है या डिलीवरी नहीं होगी।",
            "Every shop delivers only up to a set distance. Try another nearby shop from the Shops tab.",
            "हर दुकान एक तय दूरी तक ही डिलीवरी करती है। दुकानें टैब से पास की दूसरी दुकान आज़माएँ।", false,
            "far distance door not deliverable area"),
        // ---- PRODUCT ----
        p("pr_price", "PRODUCT", "A product price in the app looks wrong.", "ऐप में किसी सामान का दाम गलत लग रहा है।",
            "Prices are set by each shop. Tell us the product name and the shop so we can check it.",
            "दाम हर दुकान खुद तय करती है। सामान और दुकान का नाम बताएँ, हम जाँचेंगे।", false,
            "price wrong dam galat mrp mehnga"),
        p("pr_stock", "PRODUCT", "An item showed as in stock but the shop said it is unavailable.", "सामान स्टॉक में दिखा पर दुकान ने कहा उपलब्ध नहीं है।",
            "Sorry. Shops update stock themselves. We will remind the shop to keep it correct.",
            "खेद है। स्टॉक दुकान खुद अपडेट करती है। हम दुकान को सही रखने के लिए कहेंगे।", true,
            "stock unavailable out of stock nahi hai khatam"),
        p("pr_quality", "PRODUCT", "A product was expired or of bad quality.", "सामान एक्सपायर्ड था या खराब क्वालिटी का था।",
            "Please do not use it. Send this with the order number, product name and a photo if you can.",
            "कृपया उसका उपयोग न करें। ऑर्डर नंबर, सामान का नाम और हो सके तो फ़ोटो के साथ भेजें।", true,
            "expired bad quality kharab date old"),
        p("pr_photo", "PRODUCT", "A product photo or name in the app is wrong.", "ऐप में किसी सामान की फ़ोटो या नाम गलत है।",
            "Thanks for telling us. Please share the product name and shop so we can fix it.",
            "बताने के लिए धन्यवाद। सामान और दुकान का नाम भेजें, हम सुधार देंगे।", false,
            "photo image name wrong picture galat naam"),
        p("pr_find", "PRODUCT", "I cannot find a product I want.", "मुझे अपना चाहा सामान नहीं मिल रहा।",
            "Try searching with a shorter name, or check other shops. Tell us what you want and we will ask shops to add it.",
            "छोटा नाम डालकर खोजें, या दूसरी दुकानें देखें। बताएँ क्या चाहिए, हम दुकानों से जोड़ने को कहेंगे।", false,
            "find not found search nahi milta available"),
        // ---- ACCOUNT ----
        p("a_login", "ACCOUNT", "I have a problem signing in.", "साइन इन करने में दिक्कत आ रही है।",
            "Make sure you pick the same Google account every time and have an internet connection. If it still fails, send this.",
            "हर बार वही Google खाता चुनें और इंटरनेट चालू रखें। फिर भी न हो तो इसे भेजें।", false,
            "login sign in google account nahi ho raha"),
        p("a_phone", "ACCOUNT", "I want to change my phone number.", "मैं अपना फ़ोन नंबर बदलना चाहता/चाहती हूँ।",
            "Go to Profile > Delivery address to edit your details. If it does not work, send this.",
            "प्रोफ़ाइल > डिलीवरी पता में जाकर अपनी जानकारी बदलें। न बदले तो इसे भेजें।", false,
            "phone number mobile change badalna"),
        p("a_loc", "ACCOUNT", "My address or location is wrong.", "मेरा पता या लोकेशन गलत है।",
            "Go to Profile > Delivery address and set it again using the location button.",
            "प्रोफ़ाइल > डिलीवरी पता में जाकर लोकेशन बटन से दोबारा सेट करें।", false,
            "location address pata galat gps map"),
        p("a_delete", "ACCOUNT", "I want to delete my account and data.", "मैं अपना खाता और डेटा हटाना चाहता/चाहती हूँ।",
            "We will review your request and remove your personal data. Order records may be kept for disputes or legal reasons.",
            "हम आपके अनुरोध की जाँच करके निजी जानकारी हटा देंगे। विवाद या क़ानूनी कारणों से ऑर्डर रिकॉर्ड रखे जा सकते हैं।", false,
            "delete account data hatana remove privacy"),
        p("a_notif", "ACCOUNT", "I am not getting notifications.", "मुझे सूचनाएँ (notification) नहीं मिल रहीं।",
            "Allow notifications for MohallaMart in your phone settings and turn off battery saver for the app.",
            "फ़ोन की सेटिंग में MohallaMart के लिए नोटिफ़िकेशन चालू करें और ऐप के लिए बैटरी सेवर बंद करें।", false,
            "notification alert sound awaaz nahi aa raha"),
        // ---- SHOP ----
        p("s_pending", "SHOP", "My shop request is still pending.", "मेरी दुकान का अनुरोध अभी भी लंबित है।",
            "We review requests as soon as possible. Make sure your photos and address are clear. We will look at it.",
            "हम अनुरोध जल्द से जल्द देखते हैं। देखें कि फ़ोटो और पता साफ़ हों। हम इसे देखेंगे।", false,
            "pending approve approval shop request waiting manzoor"),
        p("s_reject", "SHOP", "My shop was rejected and I want to know why or apply again.", "मेरी दुकान अस्वीकार हुई, कारण जानना है या दोबारा अनुरोध करना है।",
            "The reason is shown in Profile. Fix it and tap Request again. Send this if you need help.",
            "कारण प्रोफ़ाइल में दिखता है। ठीक करके दोबारा अनुरोध दबाएँ। मदद चाहिए तो इसे भेजें।", false,
            "reject rejected apply again reason"),
        p("s_scan", "SHOP", "Barcode scan is not finding my product.", "बारकोड स्कैन करने पर मेरा सामान नहीं मिल रहा।",
            "Use the No barcode button and type the name. Send us the barcode number and we will add it.",
            "बिना बारकोड बटन से नाम लिखकर जोड़ें। बारकोड नंबर भेजें, हम जोड़ देंगे।", false,
            "barcode scan product not found photo"),
        p("s_online", "SHOP", "My shop will not go online.", "मेरी दुकान ऑनलाइन नहीं हो रही।",
            "Check that your shop is approved and your internet is on. Then turn the Online switch in the panel again.",
            "देखें कि दुकान मंज़ूर है और इंटरनेट चालू है। फिर पैनल में ऑनलाइन स्विच दोबारा चालू करें।", false,
            "online offline open close shop switch"),
        p("s_qr", "SHOP", "My UPI QR is not working for customers.", "मेरा UPI QR ग्राहकों के लिए काम नहीं कर रहा।",
            "Check your UPI ID in Profile (name@bank). It must be exactly right.",
            "प्रोफ़ाइल में अपनी UPI आईडी (name@bank) जाँचें। वह बिल्कुल सही होनी चाहिए।", false,
            "upi qr id payment not working"),
        p("s_alert", "SHOP", "I am not getting new order alerts.", "मुझे नए ऑर्डर का अलर्ट नहीं मिल रहा।",
            "Keep the shop Online, allow notifications, and disable battery saver for the app. Use Test alert in your shop profile.",
            "दुकान ऑनलाइन रखें, नोटिफ़िकेशन की अनुमति दें और ऐप के लिए बैटरी सेवर बंद करें। दुकान प्रोफ़ाइल में टेस्ट अलर्ट आज़माएँ।", false,
            "new order alert sound notification nahi aata"),
        // ---- OTHER ----
        p("x_idea", "OTHER", "I have a suggestion for the app.", "मेरे पास ऐप के लिए एक सुझाव है।",
            "We love ideas. Write your suggestion in the box below and send it.",
            "हमें सुझाव पसंद हैं। नीचे के बॉक्स में अपना सुझाव लिखकर भेजें।", false,
            "suggestion idea feature feedback sujhav"),
        p("x_bug", "OTHER", "The app is slow or crashing.", "ऐप धीमा चल रहा है या बंद हो रहा है।",
            "Update to the latest version and restart the app. Tell us your phone model if it continues.",
            "नया वर्ज़न अपडेट करें और ऐप दोबारा खोलें। न सुधरे तो फ़ोन का मॉडल बताएँ।", false,
            "slow crash hang bug band ho jata"),
        p("x_other", "OTHER", "I have another problem.", "मेरी कोई और समस्या है।",
            "Please write your problem in the box below and send it.",
            "कृपया अपनी समस्या नीचे के बॉक्स में लिखकर भेजें।", false,
            "other something else")
    )

    /** Ek preset se text kitna milta hai (poore shabd). */
    fun score(text: String, p: Preset): Int {
        val toks = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }.toSet()
        val hay = (p.words + " " + p.en + " " + p.hi).lowercase().split(Regex("[^\\p{L}\\p{N}]+")).toSet()
        return toks.count { it in hay }
    }

    fun forTopic(code: String) = presets.filter { it.topic == code }

    /** Likhe hue text se milte-julte presets (bahut simple keyword score). Hindi/English/Hinglish teeno chalte hain. */
    fun match(text: String, limit: Int = 3): List<Preset> {
        val stop = setOf("the", "and", "for", "with", "that", "this", "have", "has", "was", "not", "are", "you", "but", "app",
            "mera", "meri", "mere", "hai", "hain", "nahi", "nhi", "kya", "aur", "ko", "se", "me", "mai", "main", "the", "tha")
        val toks = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 && it !in stop }.toSet()
        if (toks.isEmpty()) return emptyList()
        return presets.map { pr ->
            val hay = (pr.words + " " + pr.en + " " + pr.hi).lowercase().split(Regex("[^\\p{L}\\p{N}]+")).toSet()
            pr to toks.count { it in hay }                 // poore shabd ka match (substring nahi)
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(limit).map { it.first }
    }
}
