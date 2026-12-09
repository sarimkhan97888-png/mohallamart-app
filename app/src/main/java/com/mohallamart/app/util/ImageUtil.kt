package com.mohallamart.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import kotlin.math.max

/** Photo ko chhota JPEG (~30-100KB) banata hai, taaki free database bhare nahi. */
object ImageUtil {
    private const val LIMIT = 140_000

    fun compress(ctx: Context, uri: Uri): ByteArray? {
        for (side in intArrayOf(640, 480, 360)) {
            val out = try { compressOnce(ctx, uri, side) } catch (e: Exception) { null } ?: return null
            if (out.size <= LIMIT) return out
        }
        return null
    }

    private fun compressOnce(ctx: Context, uri: Uri, maxSide: Int): ByteArray? {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val src = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val deg = try { cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0 } catch (e: Exception) { 0 }

        val scale = minOf(1f, maxSide.toFloat() / max(src.width, src.height))
        val m = Matrix().apply { postScale(scale, scale); postRotate(deg.toFloat()) }
        val scaled = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)

        // transparent PNG -> white background (JPEG me black na ho jaye)
        val flat = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(scaled, 0f, 0f, null) }

        var q = 80
        var bytes: ByteArray
        do {
            val bos = ByteArrayOutputStream()
            flat.compress(Bitmap.CompressFormat.JPEG, q, bos)
            bytes = bos.toByteArray()
            q -= 10
        } while (bytes.size > 110_000 && q >= 30)
        return bytes
    }
}
