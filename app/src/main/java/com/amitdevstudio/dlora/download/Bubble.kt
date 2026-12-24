package com.amitdevstudio.dlora.download

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.amitdevstudio.dlora.MainActivity
import kotlin.math.abs

/**
 * Opt-in floating circle shown over other apps while downloads run: overall progress, drag to move, tap to open
 * Dlora. It needs the "display over other apps" permission and simply stays hidden without it.
 */
class Bubble(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var view: BubbleView? = null

    /** [percent] null = size unknown (spinner-like full ring). */
    fun update(percent: Int?, description: String, speed: String? = null) {
        if (!Settings.canDrawOverlays(context)) return hide()
        val v = view ?: runCatching { create() }.getOrNull()?.also { view = it } ?: return
        v.percent = percent
        v.speed = speed
        v.contentDescription = description
        v.invalidate()
    }

    fun hide() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun create(): BubbleView {
        val d = context.resources.displayMetrics
        val size = (64 * d.density).toInt()
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(size, size, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = d.widthPixels - size - (12 * d.density).toInt()
            y = d.heightPixels / 3
        }
        val v = BubbleView(context)
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var startX = 0f
        var startY = 0f
        var fromX = 0
        var fromY = 0
        var dragged = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { startX = e.rawX; startY = e.rawY; fromX = lp.x; fromY = lp.y; dragged = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - startX
                    val dy = e.rawY - startY
                    if (abs(dx) > slop || abs(dy) > slop) dragged = true
                    if (dragged) {
                        lp.x = (fromX + dx).toInt()
                        lp.y = (fromY + dy).toInt()
                        runCatching { wm.updateViewLayout(v, lp) }
                    }
                }
                MotionEvent.ACTION_UP -> if (!dragged) v.performClick()
            }
            true
        }
        v.setOnClickListener {
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        wm.addView(v, lp)
        return v
    }

    private class BubbleView(context: Context) : View(context) {
        var percent: Int? = null
        var speed: String? = null
        private val density = context.resources.displayMetrics.density
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x03, 0x61, 0x7A) }
        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4 * density; color = Color.argb(70, 255, 255, 255) }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4 * density; strokeCap = Paint.Cap.ROUND; color = Color.WHITE }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 14 * density; typeface = Typeface.DEFAULT_BOLD }
        private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(220, 255, 255, 255); textAlign = Paint.Align.CENTER; textSize = 8.5f * density }
        private val box = RectF()

        override fun onDraw(canvas: Canvas) {
            val r = width / 2f
            canvas.drawCircle(r, r, r, fill)
            val inset = 6 * density
            box.set(inset, inset, width - inset, height - inset)
            canvas.drawOval(box, track)
            canvas.drawArc(box, -90f, 360f * (percent ?: 100) / 100f, false, ring)
            val label = percent?.let { "$it%" } ?: "…"
            val s = speed?.filter { it != '\u2068' && it != '\u2069' }
            if (s == null) canvas.drawText(label, r, r - (text.descent() + text.ascent()) / 2, text)
            else {
                canvas.drawText(label, r, r - 2 * density, text)
                canvas.drawText(s, r, r + 11 * density, small)
            }
        }
    }
}
