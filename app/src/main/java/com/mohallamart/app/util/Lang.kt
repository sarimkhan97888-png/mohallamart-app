package com.mohallamart.app.util

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * App ki bhasha: sirf do - English ("en") aur Hindi ("hi").
 * Layout/menu ka text res/values (en) aur res/values-hi (hi) se aata hai,
 * Kotlin ke andar ka text tr("English", "हिन्दी") se.
 */
object Lang {
    @Volatile var code: String = "en"
        private set

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("mm_prefs", Context.MODE_PRIVATE)

    /** Process start par ek baar: chuni hui bhasha, warna phone ki bhasha (hindi ho to hindi, warna english). */
    fun init(ctx: Context) {
        code = sp(ctx).getString("lang", null)
            ?: if (Locale.getDefault().language == "hi") "hi" else "en"
    }

    fun hasChosen(ctx: Context) = sp(ctx).contains("lang")

    /** Bhasha badlo: save + saari screens apne aap dobara ban jati hain. */
    fun set(ctx: Context, newCode: String) {
        code = newCode
        sp(ctx).edit().putString("lang", newCode).apply()
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(newCode))
    }

    val isHi: Boolean get() = code == "hi"
}

/** Kotlin ke andar ka text: tr("English text", "हिन्दी पाठ") */
fun tr(en: String, hi: String): String = if (Lang.isHi) hi else en
