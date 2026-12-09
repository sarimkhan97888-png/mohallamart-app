package com.mohallamart.app.util

import android.app.Dialog
import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import android.view.animation.OvershootInterpolator
import com.mohallamart.app.databinding.DialogAmountBinding

/** App-themed popup: rupee amount + optional note. Khata ke udhaar / payment ke liye. */
object AmountDialog {
    fun show(ctx: Context, icon: String, title: String, hint: String?, yes: String,
             onOk: (amount: Int, note: String?) -> Unit): Dialog? {
        val v = DialogAmountBinding.inflate(LayoutInflater.from(ctx))
        v.tvIcon.text = icon
        v.tvTitle.text = title
        v.tvHint.text = hint ?: ""
        v.tvHint.show(!hint.isNullOrBlank())
        v.etAmount.hint = tr("Amount", "रकम")
        v.etNote.hint = tr("Note (optional)", "नोट (वैकल्पिक)")
        v.btnYes.text = yes
        v.btnNo.text = tr("Cancel", "रद्द करें")
        val d = Dialog(ctx)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(v.root)
        d.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((ctx.resources.displayMetrics.widthPixels * 0.9f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        v.btnNo.setOnClickListener { d.dismiss() }
        v.btnYes.setOnClickListener {
            val amt = v.etAmount.text.toString().trim().toIntOrNull()
            if (amt == null || amt < 1) { v.etAmount.error = tr("Enter an amount", "रकम डालें"); return@setOnClickListener }
            d.dismiss()
            onOk(amt, v.etNote.text.toString().trim().ifEmpty { null })
        }
        v.card.alpha = 0f; v.card.scaleX = 0.88f; v.card.scaleY = 0.88f
        v.iconWrap.scaleX = 0f; v.iconWrap.scaleY = 0f
        return try {
            d.show()
            v.card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
            v.iconWrap.animate().scaleX(1f).scaleY(1f).setStartDelay(100).setDuration(360)
                .setInterpolator(OvershootInterpolator(3f)).start()
            v.etAmount.requestFocus()
            d
        } catch (e: Exception) { null }
    }
}
