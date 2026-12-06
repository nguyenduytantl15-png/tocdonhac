package com.tan.tocdonhac

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Khung tua dạng sóng nhạc (giống Music Speed Changer):
 * vạch giữa là vị trí đang nghe, kéo sóng sang trái/phải để tua,
 * chạm 1 lần để nhảy tới chỗ chạm, chạm 2 lần để đổi độ rộng khung.
 */
class WaveSeekView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    interface Listener {
        fun onScrub(ms: Long)
        fun onSeek(ms: Long)
        fun onZoomChanged(windowMs: Long)
    }

    var listener: Listener? = null
    var data: ByteArray? = null
        set(v) { field = v; invalidate() }

    val zoomLevels = longArrayOf(10_000, 30_000, 60_000, 180_000, 600_000)
    var windowMs = 30_000L
        set(v) { field = v; invalidate() }

    private var durationMs = 0L
    private var positionMs = 0L
    private var scrubMs = 0L
    private var dragging = false
    private var moved = false
    private var downX = 0f
    private var downPos = 0L
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    private val dp = resources.displayMetrics.density
    private val barW = 3f * dp
    private val gap = 2f * dp
    private val rect = RectF()

    private val pPlayed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF5E9C.toInt() }
    private val pRest = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt() }
    private val pEmpty = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40FFFFFF }
    private val pCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val pLoop = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x339D86FF }
    private val pMark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9D86FF.toInt(); strokeWidth = 2f * dp }
    private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textSize = 12f * dp; textAlign = Paint.Align.CENTER
    }
    private val pSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xB3FFFFFF.toInt(); textSize = 11f * dp; textAlign = Paint.Align.RIGHT
    }
    private val pBubble = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FF5E9C.toInt() }

    init {
        Fonts.load(context)
        Fonts.semi?.let { pText.typeface = it }
        Fonts.medium?.let { pSmall.typeface = it }
    }

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (durationMs <= 0 || width == 0) return false
            val msPerPx = windowMs.toFloat() / width
            val t = (positionMs + (e.x - width / 2f) * msPerPx).toLong().coerceIn(0L, durationMs)
            positionMs = t
            listener?.onSeek(t)
            invalidate()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            val i = zoomLevels.indexOf(windowMs)
            windowMs = zoomLevels[(if (i < 0) 1 else i + 1) % zoomLevels.size]
            listener?.onZoomChanged(windowMs)
            return true
        }
    })

    fun setPlayback(pos: Long, dur: Long) {
        durationMs = max(0L, dur)
        if (!dragging) positionMs = pos.coerceIn(0L, max(0L, durationMs))
        invalidate()
    }

    private fun ampAt(t: Float, span: Float): Float {
        val d = data ?: return -1f
        val i0 = (t / Waveform.STEP_MS).toInt()
        val i1 = ((t + span) / Waveform.STEP_MS).toInt()
        var m = 0
        var i = max(0, i0)
        val end = min(d.size - 1, max(i0, i1))
        while (i <= end) {
            val v = d[i].toInt() and 0xFF
            if (v > m) m = v
            i++
        }
        return sqrt(m / 255f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val pos = if (dragging) scrubMs else positionMs
        val msPerPx = windowMs.toFloat() / w

        // Vùng lặp A-B
        val a = Shared.abA
        val b = Shared.abB
        if (a >= 0) {
            val xa = cx + (a - pos) / msPerPx
            if (b > a) {
                val xb = cx + (b - pos) / msPerPx
                canvas.drawRect(max(0f, xa), 0f, min(w, xb), h, pLoop)
                canvas.drawLine(xb, 0f, xb, h, pMark)
                canvas.drawText("B", xb, 14f * dp, pText)
            }
            canvas.drawLine(xa, 0f, xa, h, pMark)
            canvas.drawText("A", xa, 14f * dp, pText)
        }

        // Các vạch sóng
        if (durationMs > 0) {
            val step = barW + gap
            val msPerBar = step * msPerPx
            val startT = pos - cx * msPerPx
            var t = floor(startT / msPerBar) * msPerBar
            val maxH = h * 0.40f
            while (true) {
                val x = cx + (t - pos) / msPerPx
                if (x > w) break
                if (t >= 0f && t <= durationMs && x + barW >= 0f) {
                    val amp = ampAt(t, msPerBar)
                    val paint: Paint
                    val bh: Float
                    if (amp < 0f) {
                        paint = pEmpty; bh = 2f * dp
                    } else {
                        paint = if (t < pos) pPlayed else pRest
                        bh = max(2f * dp, amp * maxH)
                    }
                    rect.set(x, cy - bh, x + barW, cy + bh)
                    canvas.drawRoundRect(rect, barW / 2f, barW / 2f, paint)
                }
                t += msPerBar
            }
        } else {
            canvas.drawText("Chưa có bài đang phát", cx, cy, pText)
        }

        // Vạch vị trí hiện tại
        rect.set(cx - 1.5f * dp, 4f * dp, cx + 1.5f * dp, h - 4f * dp)
        canvas.drawRoundRect(rect, 2f * dp, 2f * dp, pCenter)

        // Độ rộng khung
        val zoomText = if (windowMs >= 60_000) "${windowMs / 60_000} phút" else "${windowMs / 1000} giây"
        canvas.drawText(zoomText, w - 6f * dp, h - 6f * dp, pSmall)

        // Bong bóng thời gian khi đang kéo
        if (dragging && moved) {
            val label = fmt(pos)
            val tw = pText.measureText(label) + 16f * dp
            rect.set(cx - tw / 2f, 2f * dp, cx + tw / 2f, 22f * dp)
            canvas.drawRoundRect(rect, 10f * dp, 10f * dp, pBubble)
            canvas.drawText(label, cx, 16f * dp, pText)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        gestures.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                downX = e.x
                downPos = positionMs
                scrubMs = positionMs
                moved = false
                dragging = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!moved && abs(e.x - downX) > slop) moved = true
                if (moved && width > 0 && durationMs > 0) {
                    val msPerPx = windowMs.toFloat() / width
                    scrubMs = (downPos - (e.x - downX) * msPerPx).toLong().coerceIn(0L, durationMs)
                    listener?.onScrub(scrubMs)
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                if (moved) {
                    positionMs = scrubMs
                    listener?.onSeek(scrubMs)
                }
                dragging = false
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                invalidate()
            }
        }
        return true
    }

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, (s % 3600) / 60, s % 60)
        else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }
}
