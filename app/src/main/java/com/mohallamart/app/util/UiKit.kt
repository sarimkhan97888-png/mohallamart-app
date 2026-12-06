package com.mohallamart.app.util

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.animation.PropertyValuesHolder
import android.app.Dialog
import android.content.Context
import android.graphics.Typeface
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.mohallamart.app.R
import com.mohallamart.app.databinding.DialogLoadingBinding
import com.mohallamart.app.databinding.ItemSkeletonGridBinding
import com.mohallamart.app.databinding.ItemSkeletonRowBinding

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

/** Add/+ dabane par chhota "pop" bounce. */
fun View.pop() {
    animate().cancel()
    scaleX = 0.82f; scaleY = 0.82f
    animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(OvershootInterpolator(3f)).start()
}

/** Pull-to-refresh spinner ka rang app ke rang me. */
fun SwipeRefreshLayout.brand() = setColorSchemeResources(R.color.mm_primary, R.color.mm_accent)

/** Cart bar jaisi cheez neeche se slide hoke aaye / chali jaye. */
fun View.slideShow(on: Boolean) {
    val dist = height.toFloat().coerceAtLeast(160f)
    if (on) {
        if (visibility != View.VISIBLE) {
            visibility = View.VISIBLE; translationY = dist; alpha = 0f
            animate().translationY(0f).alpha(1f).setDuration(280).setInterpolator(DecelerateInterpolator()).start()
        }
    } else if (visibility == View.VISIBLE) {
        animate().translationY(dist).alpha(0f).setDuration(200).withEndAction {
            visibility = View.GONE; translationY = 0f; alpha = 1f
        }.start()
    }
}

/** Khaali screen: bada emoji + text. */
fun TextView.emptyState(emoji: String, text: String) {
    val sp = SpannableString("$emoji\n$text")
    sp.setSpan(RelativeSizeSpan(3.2f), 0, emoji.length, 0)
    this.text = sp
}

// ---------------- skeleton (shimmer) loading ----------------
fun skeletonGrid(count: Int = 6): RecyclerView.Adapter<*> =
    SimpleAdapter<Int, ItemSkeletonGridBinding>(ItemSkeletonGridBinding::inflate) { _, _, _ -> }.apply { items = List(count) { it } }

fun skeletonRow(count: Int = 4): RecyclerView.Adapter<*> =
    SimpleAdapter<Int, ItemSkeletonRowBinding>(ItemSkeletonRowBinding::inflate) { _, _, _ -> }.apply { items = List(count) { it } }

// ---------------- branded loading popup ----------------
object Loading {
    /** Ghoomta ring + dhadakta logo + "..." wala popup. Kaam khatam hone par .dismiss() karo. */
    fun show(ctx: Context, text: String): Dialog {
        val v = DialogLoadingBinding.inflate(LayoutInflater.from(ctx))
        v.tvLoadingText.text = text.trimEnd('…', '.', ' ')
        val d = Dialog(ctx)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(v.root)
        d.setCancelable(false)
        d.window?.setBackgroundDrawableResource(android.R.color.transparent)
        val pulse = ObjectAnimator.ofPropertyValuesHolder(
            v.logoWrap,
            PropertyValuesHolder.ofFloat("scaleX", 0.9f, 1.08f),
            PropertyValuesHolder.ofFloat("scaleY", 0.9f, 1.08f)
        ).apply { duration = 700; repeatMode = ObjectAnimator.REVERSE; repeatCount = ObjectAnimator.INFINITE }
        val dots = ValueAnimator.ofInt(0, 3).apply {
            duration = 1200; repeatCount = ValueAnimator.INFINITE
            addUpdateListener { v.tvDots.text = ".".repeat(it.animatedValue as Int) }
        }
        d.setOnDismissListener { pulse.cancel(); dots.cancel() }
        try { d.show() } catch (e: Exception) { return d }
        pulse.start(); dots.start()
        return d
    }
}

// ---------------- category tiles (Zomato/Blinkit style) ----------------
fun categoryEmoji(code: String?): String = when (code) {
    null -> "🏷️"
    "Atta-Dal-Chawal" -> "🌾"
    "Masale" -> "🌶️"
    "Tel-Ghee" -> "🛢️"
    "Biscuit-Snacks" -> "🍪"
    "Chai-Coffee" -> "☕"
    "Cold Drink" -> "🥤"
    "Doodh-Dairy" -> "🥛"
    "Sabun-Safai" -> "🧼"
    "Personal Care" -> "🧴"
    else -> "🛍️"
}

/** Jin categories ka emoji galat lagta hai unka apna vector icon. */
fun categoryIconRes(code: String?): Int? = when (code) {
    "Tel-Ghee" -> R.drawable.ic_cat_oil
    else -> null
}

/** Horizontal category tiles. onSelect(null) = sabhi. */
fun LinearLayout.setupCategoryTiles(onSelect: (String?) -> Unit) {
    removeAllViews()
    val ctx = context
    val icons = mutableListOf<View>()
    val labels = mutableListOf<TextView>()
    fun select(idx: Int) {
        icons.forEachIndexed { i, t -> t.setBackgroundResource(if (i == idx) R.drawable.bg_tile_selected else R.drawable.bg_tile) }
        labels.forEachIndexed { i, t ->
            t.setTypeface(null, if (i == idx) Typeface.BOLD else Typeface.NORMAL)
            t.setTextColor(ctx.getColor(if (i == idx) R.color.mm_primary_dark else R.color.mm_muted))
        }
    }
    listOf<String?>(null).plus(Categories.all).forEachIndexed { i, code ->
        val iconRes = categoryIconRes(code)
        val icon: View = if (iconRes != null) {
            ImageView(ctx).apply {          // khane wale tel ka asli bottle icon (emoji nahi)
                setImageResource(iconRes); scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(ctx.dp(11), ctx.dp(9), ctx.dp(11), ctx.dp(9))
                layoutParams = LinearLayout.LayoutParams(ctx.dp(58), ctx.dp(58))
            }
        } else TextView(ctx).apply {
            text = categoryEmoji(code); textSize = 26f; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ctx.dp(58), ctx.dp(58))
        }
        val label = TextView(ctx).apply {
            text = if (code == null) tr("All", "सभी") else Categories.label(code)
            textSize = 11f; gravity = Gravity.CENTER; maxLines = 2
            setPadding(0, ctx.dp(4), 0, 0)
            layoutParams = LinearLayout.LayoutParams(ctx.dp(70), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        icons += icon; labels += label
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ctx.dp(74), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = ctx.dp(6) }
            addView(icon); addView(label)
            setOnClickListener { select(i); icon.pop(); onSelect(code) }
        }
        addView(col)
    }
    select(0)
}


// ---------------- order items with photo + brand ----------------
/** Order ke har item ki photo, naam, brand, unit, qty aur total dikhao. */
fun LinearLayout.renderOrderItems(items: List<com.mohallamart.app.data.OrderItem>?) {
    removeAllViews()
    val inf = LayoutInflater.from(context)
    items.orEmpty().forEach { it0 ->
        val v = com.mohallamart.app.databinding.ItemOrderLineBinding.inflate(inf, this, false)
        v.img.loadUrl(it0.imageUrl)
        v.tvName.text = it0.name
        val meta = listOfNotNull(it0.brand?.takeIf { x -> x.isNotBlank() }, it0.unit?.takeIf { x -> x.isNotBlank() }).joinToString(" • ")
        v.tvMeta.text = meta
        v.tvMeta.show(meta.isNotEmpty())
        v.tvQty.text = "${rupee(it0.price)} × ${it0.qty}"
        v.tvTotal.text = rupee(it0.lineTotal)
        addView(v.root)
    }
}

/** List card me chhoti photos ki patti (max tak), baaki "+N". */
fun LinearLayout.renderThumbs(items: List<com.mohallamart.app.data.OrderItem>?, max: Int = 4) {
    removeAllViews()
    val list = items.orEmpty()
    val size = context.dp(44)
    list.take(max).forEach { it0 ->
        val iv = ImageView(context)
        iv.scaleType = ImageView.ScaleType.CENTER_CROP
        iv.setBackgroundResource(R.drawable.bg_thumb)
        iv.clipToOutline = true
        iv.loadUrl(it0.imageUrl)
        addView(iv, LinearLayout.LayoutParams(size, size).apply { marginEnd = context.dp(6) })
    }
    if (list.size > max) {
        addView(TextView(context).apply {
            text = "+${list.size - max}"
            setTextColor(context.getColor(R.color.mm_muted))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
        })
    }
    show(list.isNotEmpty())
}
