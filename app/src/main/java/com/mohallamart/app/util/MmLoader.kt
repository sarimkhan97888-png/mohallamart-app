package com.mohallamart.app.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.Choreographer
import android.widget.FrameLayout
import android.widget.ImageView
import com.mohallamart.app.R
import kotlin.math.cos
import kotlin.math.sin

/**
 * App ka apna loader (poore app me ProgressBar ki jagah):
 *  - beech me app icon: dhadakta + halka jhoolta
 *  - icon ke peeche phailti hui 2 lehrein (ripple)
 *  - ghoomta hua "comet" ring (hari poonchh wala)
 *  - ulti disha me ghoomte 3 narangi moti (orbit)
 * Layout me: <com.mohallamart.app.util.MmLoader android:layout_width="wrap_content" .../>
 */
class MmLoader @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null, private val sizeDp: Int = 56) : FrameLayout(ctx, attrs) {
    private val green = ctx.getColor(R.color.mm_primary)
    private val orange = ctx.getColor(R.color.mm_accent)
    private val track = ctx.getColor(R.color.mm_green_light)

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = track }
    private val cometPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = green }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = orange }
    private val oval = RectF()

    private var t = 0f                       // 0..1 baar-baar
    private val logoWrap = FrameLayout(ctx)

    init {
        setWillNotDraw(false)
        val size = ctx.dp(sizeDp)
        val inner = (size * 0.56f).toInt()
        logoWrap.setBackgroundResource(R.drawable.bg_logo_circle)
        logoWrap.elevation = ctx.dp(2).toFloat()
        val logo = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            scaleX = 1.45f; scaleY = 1.45f      // adaptive-icon me bag chhota hota hai, isliye thoda bada
        }
        logoWrap.addView(logo, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(logoWrap, LayoutParams(inner, inner, Gravity.CENTER))
        minimumWidth = size; minimumHeight = size
        contentDescription = "Loading"
    }

    override fun onMeasure(w: Int, h: Int) {
        val s = context.dp(sizeDp)
        super.onMeasure(MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY))
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val stroke = (w * 0.07f).coerceAtLeast(context.dp(2).toFloat())
        trackPaint.strokeWidth = stroke
        cometPaint.strokeWidth = stroke
        ripplePaint.strokeWidth = stroke * 0.5f
        val pad = stroke / 2f + w * 0.05f
        oval.set(pad, pad, w - pad, h - pad)
        cometPaint.shader = SweepGradient(w / 2f, h / 2f, intArrayOf(green and 0x00FFFFFF, green, green), floatArrayOf(0f, 0.85f, 1f))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val ringR = oval.width() / 2f
        val innerR = logoWrap.width / 2f

        canvas.drawOval(oval, trackPaint)                             // halki patri

        for (i in 0..1) {                                            // phailti lehrein
            val p = (t + i * 0.5f) % 1f
            ripplePaint.alpha = ((1f - p) * 90).toInt()
            canvas.drawCircle(cx, cy, innerR + p * (ringR - innerR) * 0.9f, ripplePaint)
        }

        canvas.save()                                                // ghoomta comet ring
        canvas.rotate(t * 360f * 1.0f, cx, cy)
        canvas.drawArc(oval, 0f, 300f, false, cometPaint)
        canvas.restore()

        val dotR = width * 0.045f                                    // ulti disha me 3 moti
        for (k in 0..2) {
            val ang = Math.toRadians((-t * 360.0 * 1.6) + k * 120.0)
            dotPaint.alpha = (150 + 105 * sin(t * 6.2831853f + k)).toInt().coerceIn(90, 255)
            canvas.drawCircle(cx + (ringR * cos(ang)).toFloat(), cy + (ringR * sin(ang)).toFloat(), dotR, dotPaint)
        }
    }

    // Apna frame-loop: Choreographer + System.nanoTime. ValueAnimator ki "animator duration scale"
    // (battery saver / developer option = 0) par depend nahi, isliye hamesha ghoomta hai.
    private var running = false
    private var startNs = 0L
    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val ms = (System.nanoTime() - startNs) / 1_000_000L
            t = (ms % 1500L) / 1500f
            val b = (ms % 1240L) / 620f                 // 0..2 : aage-peeche (ping-pong)
            val k = if (b <= 1f) b else 2f - b
            val sc = 0.9f + 0.2f * k
            logoWrap.scaleX = sc; logoWrap.scaleY = sc
            logoWrap.rotation = -7f + 14f * k
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun start() {
        if (running) return
        running = true
        startNs = System.nanoTime()
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frame)
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); start() }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) start() else stop()
    }
}
