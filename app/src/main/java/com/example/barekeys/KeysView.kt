package com.example.barekeys

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View

class Theme(val back: Int, val text: Int, val accent: Int)

class KeysView(context: Context, val onKey: (String) -> Unit, val feedback: () -> Unit) : View(context) {
    var theme = Theme(0, -1, -1)
    var page = "abc"
        set(v) { field = v; refresh() }
    var shift = false
        set(v) { field = v; invalidate() }
    var numberRow = true
    var emojiKey = true
    var holdSymbols = true
    var holdMs = 300
    var heightDp = 260
    var language = "English"

    private val emoji = listOf(
        "😀" to "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 😉 😊 😇 🥰 😍 😘 😋 😜 🤪 🤗 🤔 😐 😏 😴 😷 🥳 😎 😢 😭 😡 😱 🥺 🙄",
        "👍" to "👍 👎 👌 ✌️ 🤞 🤟 🤘 👋 👏 🙌 🙏 💪 👀 ❤️ 🧡 💛 💚 💙 💜 🖤 💔 💕 💯 🔥 ✨ ⭐ 🎉 🎁 🎂 🌹 ✅ ❌",
        "🐶" to "🐶 🐱 🐭 🐰 🦊 🐻 🐼 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🦄 🐝 🦋 🐢 🐍 🐙 🐠 🐬 🌸 🌻 🌲 🌴 🍀 🌈 ☀️ 🌙",
        "🍜" to "🍎 🍌 🍉 🍇 🍓 🥭 🍍 🥥 🥑 🌽 🥕 🍞 🧀 🍗 🍔 🍟 🍕 🥪 🌮 🍜 🍲 🍣 🍚 🍦 🍩 🍰 🍫 ☕ 🍵 🧋 🍺 🥂",
        "🚗" to "⚽ 🏀 🏐 🎾 🏸 🏊 🚴 🎮 🎲 🎤 🎧 🎸 🚗 🚕 🚌 🏍️ 🚲 ✈️ 🚀 🚢 🏠 🏢 🏖️ ⛰️ 📱 💻 📷 💡 📚 💰 ⏰ 🔑")
    private var category = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val keys = mutableListOf<Pair<String, RectF>>()
    private val dp = resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())
    private var pressed: String? = null
    private var done = false
    private var cursor = false
    private var downAt = 0L
    private var lastX = 0f
    private val hints = "qwertyuiopasdfghjklzxcvbnm".zip("%^~|[]<>{}@#&*-+=()_\$\"':;!?").toMap()

    private val repeat = object : Runnable {
        override fun run() { onKey("⌫"); handler.postDelayed(this, 60) }
    }
    private val hold = Runnable {
        val k = pressed
        if (k == "space") { cursor = true; done = true; feedback(); invalidate() }
        else if (k != null && k.length == 1 && holdSymbols && page == "abc") hints[k[0]]?.let { done = true; feedback(); onKey(it.toString()) }
    }

    fun refresh() { layoutKeys(); requestLayout(); invalidate() }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (heightDp * dp).toInt())
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = layoutKeys()

    private fun row(items: List<Pair<String, Float>>, top: Float, h: Float) {
        val unit = width / maxOf(10f, items.map { it.second }.sum())
        var x = (width - unit * items.map { it.second }.sum()) / 2
        for ((k, u) in items) { keys.add(k to RectF(x, top, x + unit * u, top + h)); x += unit * u }
    }

    private fun layoutKeys() {
        keys.clear()
        val full = (heightDp * dp)
        if (page == "emoji") {
            val h = full / 5
            emoji[category].second.split(" ").chunked(8).forEachIndexed { r, line -> row(line.map { it to 1.25f }, r * h, h) }
            row(listOf("abc" to 2f) + emoji.map { it.first + "#" to 1.2f } + ("⌫" to 2f), 4 * h, h)
            return
        }
        val rows = if (page == "sym") listOf("1234567890", "@#$%&-+()/", "*\"':;!?_=", "~^|\\<>[]⌫")
            else listOfNotNull(if (numberRow) "1234567890" else null, "qwertyuiop", "asdfghjkl", "⇧zxcvbnm⌫")
        val h = full / (rows.size + 1)
        rows.forEachIndexed { i, r -> row(r.map { it.toString() to 1f }, i * h, h) }
        row(listOfNotNull((if (page == "sym") "abc" else "?123") to 1.5f, if (emojiKey) "☺" to 1f else null,
            "," to 1f, "space" to if (emojiKey) 4f else 5f, "." to 1f, "⏎" to 1.5f), rows.size * h, h)
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(theme.back)
        for ((k, r) in keys) {
            if (k == pressed) { paint.color = theme.accent and 0x55FFFFFF; c.drawRoundRect(r, 12 * dp, 12 * dp, paint) }
            paint.color = if (k in listOf("⇧", "⌫", "⏎", "?123", "abc", "☺", "space")) theme.accent else theme.text
            if (k == "space") {
                paint.textSize = 13 * dp
                c.drawText(if (cursor) "◀  cursor  ▶" else language, r.centerX(), r.centerY(), paint)
                c.drawRoundRect(r.left + 16 * dp, r.centerY() + 8 * dp, r.right - 16 * dp, r.centerY() + 11 * dp, 4f, 4f, paint)
                continue
            }
            val label = if (k.length > 1) k.removeSuffix("#") else k
            paint.textSize = (if (k == "?123" || k == "abc") 16 else 24) * dp
            c.drawText(if (shift && label.length == 1) label.uppercase() else label, r.centerX(), r.centerY() + 8 * dp, paint)
            if (holdSymbols && page == "abc" && k.length == 1) hints[k[0]]?.let {
                paint.textSize = 10 * dp; paint.color = theme.accent
                c.drawText(it.toString(), r.right - 8 * dp, r.top + 14 * dp, paint)
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                finish()
                val i = e.actionIndex
                pressed = keys.find { it.second.contains(e.getX(i), e.getY(i)) }?.first
                done = false; downAt = e.eventTime; lastX = e.getX(i)
                feedback()
                if (pressed == "⌫") { done = true; onKey("⌫"); handler.postDelayed(repeat, 400) }
                else handler.postDelayed(hold, if (pressed == "space") 500L else holdMs.toLong())
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (cursor) {
                val step = 14 * dp
                while (e.x - lastX > step) { onKey("→"); lastX += step }
                while (lastX - e.x > step) { onKey("←"); lastX -= step }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> finish(e.eventTime - downAt)
            MotionEvent.ACTION_CANCEL -> { done = true; finish() }
        }
        return true
    }

    private fun finish(held: Long = 0) {
        handler.removeCallbacks(repeat); handler.removeCallbacks(hold)
        val k = pressed
        pressed = null
        cursor = false
        if (k != null && !done) when {
            k == "space" && held >= 300 -> onKey("lang")
            k == "☺" -> page = "emoji"
            k.length > 1 && k.endsWith("#") -> { category = emoji.indexOfFirst { it.first + "#" == k }; refresh() }
            else -> onKey(k)
        }
        invalidate()
    }
}
