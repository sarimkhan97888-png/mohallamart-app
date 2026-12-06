package com.mohallamart.app.util

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import android.view.animation.OvershootInterpolator
import com.mohallamart.app.R
import com.mohallamart.app.databinding.DialogMmBinding

/**
 * App ka apna sundar popup (icon + animation). Purane lavender wale system dialog ki jagah.
 * no = null do to sirf ek button (OK) dikhta hai.
 */
object MmDialog {
    fun show(
        ctx: Context, icon: String, title: String, message: String?, yes: String, no: String? = null,
        danger: Boolean = false, onNo: () -> Unit = {}, onYes: () -> Unit = {}
    ): Dialog? {
        val v = DialogMmBinding.inflate(LayoutInflater.from(ctx))
        v.tvIcon.text = icon
        v.tvTitle.text = title
        v.tvMsg.text = message ?: ""
        v.tvMsg.show(!message.isNullOrBlank())
        v.btnYes.text = yes
        v.btnNo.show(no != null)
        if (no != null) v.btnNo.text = no
        if (danger) {
            v.iconWrap.setBackgroundResource(R.drawable.bg_icon_circle_red)
            v.btnYes.backgroundTintList = ColorStateList.valueOf(ctx.getColor(R.color.mm_red))
            v.btnNo.setTextColor(ctx.getColor(R.color.mm_text))
        }
        val d = Dialog(ctx)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(v.root)
        d.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout((ctx.resources.displayMetrics.widthPixels * 0.88f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        v.btnYes.setOnClickListener { d.dismiss(); onYes() }
        v.btnNo.setOnClickListener { d.dismiss(); onNo() }
        // card neeche se upar "pop", icon bounce
        v.card.alpha = 0f; v.card.scaleX = 0.85f; v.card.scaleY = 0.85f
        v.iconWrap.scaleX = 0f; v.iconWrap.scaleY = 0f
        return try {
            d.show()
            v.card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
            v.iconWrap.animate().scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(380)
                .setInterpolator(OvershootInterpolator(3f)).start()
            d
        } catch (e: Exception) { null }       // activity band ho chuki ho to crash nahi
    }

    fun confirm(ctx: Context, icon: String, title: String, message: String?, yes: String, no: String,
                danger: Boolean = false, onYes: () -> Unit) =
        show(ctx, icon, title, message, yes, no, danger, onYes = onYes)
}
