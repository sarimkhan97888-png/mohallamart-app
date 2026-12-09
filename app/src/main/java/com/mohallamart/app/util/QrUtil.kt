package com.mohallamart.app.util

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import android.net.Uri

object QrUtil {
    fun bitmap(text: String, size: Int = 640): Bitmap {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
        val px = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) px[y * size + x] = if (m.get(x, y)) Color.BLACK else Color.WHITE
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }

    /** upi://pay?pa=...&pn=...&am=123.00&cu=INR&tn=#ORD-1024 */
    fun upiUrl(upiId: String, shopName: String, amount: Int, orderCode: String): String =
        "upi://pay?pa=${Uri.encode(upiId)}&pn=${Uri.encode(shopName)}&am=$amount.00&cu=INR&tn=${Uri.encode(orderCode)}"
}
