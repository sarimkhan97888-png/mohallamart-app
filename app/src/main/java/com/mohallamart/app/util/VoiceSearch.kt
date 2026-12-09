package com.mohallamart.app.util

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.view.MotionEvent
import android.widget.EditText
import androidx.activity.result.ActivityResult
import androidx.core.content.ContextCompat
import com.mohallamart.app.R

/**
 * Awaaz se khoj (Hindi / English). Search box ke andar mic dikhta hai; dabao -> Google ka bolne wala box khulta hai.
 * Jo bola jaye wo search box me aa jata hai aur search apne aap chal jati hai.
 */
object VoiceSearch {
    private fun intent(): Intent {
        val lang = if (Lang.isHi) "hi-IN" else "en-IN"
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, tr("Say what you need…", "क्या चाहिए, बोलिए…"))
    }

    /** Mic icon search box ke end me lagao. `launch` = host ka ActivityResultLauncher.launch. */
    @SuppressLint("ClickableViewAccessibility")
    fun attach(et: EditText, launch: (Intent) -> Unit) {
        val ctx = et.context
        val mic = ContextCompat.getDrawable(ctx, R.drawable.ic_mic)
        et.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, mic, null)
        et.compoundDrawablePadding = ctx.dp(8)
        et.setOnTouchListener { v, ev ->
            if (ev.action == MotionEvent.ACTION_UP) {
                val w = mic?.intrinsicWidth ?: 0
                val hit = if (et.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL)
                    ev.x <= et.paddingStart + w + ctx.dp(12)
                else ev.x >= et.width - et.paddingEnd - w - ctx.dp(12)
                if (hit) {
                    v.performClick()
                    try { launch(intent()) } catch (e: ActivityNotFoundException) { notAvailable(ctx) }
                    return@setOnTouchListener true
                }
            }
            false
        }
    }

    fun resultText(r: ActivityResult): String? {
        if (r.resultCode != android.app.Activity.RESULT_OK) return null
        return r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()?.take(60)
    }

    /** Result ko search box me daalo (cursor end me). */
    fun apply(et: EditText, r: ActivityResult) {
        val t = resultText(r) ?: return
        et.setText(t)
        et.setSelection(et.text.length)
    }

    fun notAvailable(ctx: Context) =
        ctx.toast(tr("Voice search isn't available on this phone.", "इस फ़ोन पर आवाज़ से खोज उपलब्ध नहीं है।"))
}
