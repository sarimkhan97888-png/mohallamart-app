package com.mohallamart.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.ImageView
import android.widget.Toast
import com.bumptech.glide.Glide
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mohallamart.app.BuildConfig
import com.mohallamart.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun Context.errorDialog(msg: String, title: String = tr("Problem", "समस्या")) {
    MmDialog.show(this, "⚠️", title, msg, tr("OK", "ठीक है"), danger = true)
}

fun Context.dial(phone: String?) {
    if (phone.isNullOrBlank()) { toast(tr("Number not available", "नंबर उपलब्ध नहीं है")); return }
    try {
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
    } catch (e: Exception) {
        toast(tr("No calling app found", "कॉल ऐप नहीं मिला"))
    }
}

private val PHONE_RE = Regex("^[6-9]\\d{9}$")
private val UPI_RE = Regex("^[a-zA-Z0-9.\\-_]{2,256}@[a-zA-Z]{2,64}$")
private val UTR_RE = Regex("^\\d{12}$")

fun String.isValidPhone() = PHONE_RE.matches(this)
fun String.isValidUpi() = UPI_RE.matches(this)
fun String.isValidUtr() = UTR_RE.matches(this)

fun rupee(n: Int) = "₹$n"

fun kmText(km: Double?): String = when {
    km == null -> ""
    km < 1.0 -> tr("${(km * 1000).roundToInt()} m", "${(km * 1000).roundToInt()} मी")
    else -> String.format(Locale.US, tr("%.1f km", "%.1f किमी"), km)
}

/** Server image paths like "/img/5" ko poora URL banao. */
fun fullUrl(u: String?): String? = when {
    u.isNullOrBlank() -> null
    u.startsWith("http") -> u
    else -> BuildConfig.BASE_URL.trimEnd('/') + "/" + u.trimStart('/')
}

fun ImageView.loadUrl(u: String?) {
    val f = fullUrl(u)
    if (f == null) setImageResource(R.drawable.ic_placeholder)
    else Glide.with(this).load(f).placeholder(R.drawable.ic_placeholder).error(R.drawable.ic_placeholder)
        .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(200))
        .centerCrop().into(this)
}

fun ImageView.loadCircle(u: String?) {
    val f = fullUrl(u)
    Glide.with(this).load(f ?: R.drawable.ic_launcher_foreground).placeholder(R.drawable.ic_placeholder)
        .error(R.drawable.ic_placeholder).circleCrop().into(this)
}

fun View.show(on: Boolean) { visibility = if (on) View.VISIBLE else View.GONE }

/** "2026-11-25T10:30:12.123+00:00" -> "25 Nov, 04:00 PM" (phone ke time me) */
fun String?.prettyTime(): String {
    if (this == null || length < 19) return ""
    return try {
        val inp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val d: Date = inp.parse(substring(0, 19)) ?: return ""
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(d)
    } catch (e: Exception) { "" }
}

fun statusText(s: String?): String = when (s) {
    "PLACED" -> tr("Placed", "ऑर्डर दिया गया")
    "ACCEPTED" -> tr("Accepted", "स्वीकार किया गया")
    "OUT_FOR_DELIVERY" -> tr("Out for Delivery", "डिलीवरी के लिए निकला")
    "DELIVERED" -> tr("Delivered", "डिलीवर हो गया")
    "CANCELLED" -> tr("Cancelled", "रद्द")
    else -> s ?: ""
}

fun statusBg(s: String?): Int = when (s) {
    "DELIVERED" -> R.drawable.bg_badge_open
    "CANCELLED" -> R.drawable.bg_badge_closed
    else -> R.drawable.bg_badge_wait
}

/** Cancel/reject ka karan DB me code ke roop me rehta hai; yahan se user ki bhasha me dikhta hai. */
fun reasonText(code: String?): String = when (code) {
    null -> ""
    "OUT_OF_STOCK", "Out of stock" -> tr("Items out of stock", "सामान खत्म है")
    "SHOP_CLOSING", "Shop closing" -> tr("Shop is closing", "दुकान बंद हो रही है")
    "TOO_FAR", "Too far" -> tr("Too far away", "बहुत दूर है")
    "CUSTOMER_CANCELLED", "Customer ne cancel kiya", "Cancelled by customer" -> tr("Cancelled by customer", "ग्राहक ने रद्द किया")
    else -> code
}
