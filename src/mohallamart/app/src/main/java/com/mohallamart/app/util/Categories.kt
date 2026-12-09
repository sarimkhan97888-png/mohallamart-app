package com.mohallamart.app.util

/** DB me ye "codes" save hote hain (badalna mat). Screen par label() se English/Hindi dikhta hai. */
object Categories {
    val all = listOf(
        "Atta-Dal-Chawal", "Masale", "Tel-Ghee", "Biscuit-Snacks", "Chai-Coffee",
        "Cold Drink", "Doodh-Dairy", "Sabun-Safai", "Personal Care", "Anya"
    )

    fun label(code: String?): String = when (code) {
        "Atta-Dal-Chawal" -> tr("Flour, Pulses & Rice", "आटा-दाल-चावल")
        "Masale" -> tr("Spices", "मसाले")
        "Tel-Ghee" -> tr("Oil & Ghee", "तेल-घी")
        "Biscuit-Snacks" -> tr("Biscuits & Snacks", "बिस्कुट-नमकीन")
        "Chai-Coffee" -> tr("Tea & Coffee", "चाय-कॉफ़ी")
        "Cold Drink" -> tr("Cold Drinks", "कोल्ड ड्रिंक")
        "Doodh-Dairy" -> tr("Milk & Dairy", "दूध-डेयरी")
        "Sabun-Safai" -> tr("Soap & Cleaning", "साबुन-सफ़ाई")
        "Personal Care" -> tr("Personal Care", "पर्सनल केयर")
        "Anya" -> tr("Other", "अन्य")
        else -> code ?: ""
    }
}
