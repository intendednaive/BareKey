package com.example.barekeys

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

class Theme(val back: Int, val text: Int, val accent: Int)

class KeysView(context: Context, val onKey: (String) -> Unit) : View(context) {
    var theme = Theme(0xFF15171C.toInt(), 0xFFF5F5F5.toInt(), 0xFF00C2A8.toInt())
        set(v) { field = v; invalidate() }
    var symbols = false
        set(v) { field = v; layoutKeys(); invalidate() }
    var shift = false
        set(v) { field = v; invalidate() }

    var numberRow = true
    var vibrate = true
    var heightDp = 260
    var language = "EN"

    fun refresh() { layoutKeys(); requestLayout(); invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val keys = mutableListOf<Pair<String, RectF>>()
    private var pressed: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private val repeat = object : Runnable {
        override fun run() { onKey("⌫"); handler.postDelayed(this, 60) }
    }
    private val dp = resources.displayMetrics.density

    override fun onMeasure(w: Int, h: Int) =
        setMeasuredDimension(MeasureSpec.getSize(w), (heightDp * dp).toInt())

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = layoutKeys()

    private fun layoutKeys() {
        keys.clear()
        val rows = if (symbols) listOf("1234567890", "@#$%&-+()/", "*\"':;!?_=", "~^|\\<>[]⌫")
            else listOfNotNull(if (numberRow) "1234567890" else null, "qwertyuiop", "asdfghjkl", "⇧zxcvbnm⌫")
        val h = height / (rows.size + 1f)
        rows.forEachIndexed { r, row ->
            val w = width / maxOf(10f, row.length.toFloat())
            var x = (width - w * row.length) / 2
            for (c in row) { keys.add(c.toString() to RectF(x, r * h, x + w, (r + 1) * h)); x += w }
        }
        var x = 0f
        for ((name, units) in listOf((if (symbols) "abc" else "?123") to 1.5f, "," to 1f, "space" to 4f, language to 1f, "." to 1f, "⏎" to 1.5f)) {
            val w = width * units / 10
            keys.add(name to RectF(x, rows.size * h, x + w, (rows.size + 1) * h)); x += w
        }
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(theme.back)
        for ((k, r) in keys) {
            if (k == pressed) {
                paint.color = theme.accent and 0x55FFFFFF
                c.drawRoundRect(r, 12 * dp, 12 * dp, paint)
            }
            paint.color = if (k in listOf("⇧", "⌫", "⏎", "?123", "abc") || k == "space") theme.accent else theme.text
            if (k == "space") c.drawRoundRect(r.left + 16 * dp, r.centerY() - 2 * dp, r.right - 16 * dp, r.centerY() + 2 * dp, 4f, 4f, paint)
            else {
                paint.textSize = (if (k.length > 1) 16 else 24) * dp
                c.drawText(if (shift && k.length == 1) k.uppercase() else k, r.centerX(), r.centerY() + 8 * dp, paint)
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                release()
                val i = e.actionIndex
                pressed = keys.find { it.second.contains(e.getX(i), e.getY(i)) }?.first
                if (vibrate) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                pressed?.let(onKey)
                if (pressed == "⌫") handler.postDelayed(repeat, 400)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release()
        }
        return true
    }

    private fun release() { handler.removeCallbacks(repeat); pressed = null; invalidate() }
}
