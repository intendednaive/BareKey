package com.example.barekeys

import android.animation.ValueAnimator
import android.app.WallpaperManager
import android.graphics.Color
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.media.AudioManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.widget.LinearLayout
import android.view.View

class Theme(val back: Int, val text: Int, val accent: Int)

fun themeFor(context: Context, index: Int): Theme {
    val dark = Theme(0xFF15171C.toInt(), 0xFFF5F5F5.toInt(), 0xFF00C2A8.toInt())
    val light = Theme(0xFFFFFFFF.toInt(), 0xFF202124.toInt(), 0xFF00796B.toInt())
    val plum = Theme(0xFF2B1B3D.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF7A59.toInt())
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    if (index == 4) {
        val colors = WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            ?: return if (night) dark else light
        val hsv = FloatArray(3)
        Color.colorToHSV(colors.primaryColor.toArgb(), hsv)
        val (h, sat) = hsv
        fun color(s: Float, v: Float) = Color.HSVToColor(floatArrayOf(h, s, v))
        return if (night) Theme(color(sat * 0.5f, 0.14f), Color.WHITE, color(minOf(sat, 0.6f), 0.95f))
            else Theme(color(sat * 0.12f, 0.96f), 0xFF202124.toInt(), color(minOf(sat, 0.9f), 0.5f))
    }
    return listOf(if (night) dark else light, dark, light, plum)[index]
}

fun KeysView.configure(p: SharedPreferences) {
    numberRow = p.getBoolean("numbers", true)
    emojiKey = p.getBoolean("emojiKey", true)
    holdSymbols = p.getBoolean("holdSymbols", true)
    holdMs = p.getInt("holdMs", 300)
    heightDp = p.getInt("height", 260)
    bottomDp = p.getInt("bottom", 0)
    cursorMs = p.getInt("cursorMs", 500)
    (layoutParams as? LinearLayout.LayoutParams)?.let {
        val side = p.getInt("onehand", 0)
        it.width = if (side == 0) -1 else (resources.displayMetrics.widthPixels * 0.82f).toInt()
        it.gravity = if (side == 2) Gravity.END else Gravity.START
    }
    showPopup = p.getBoolean("popup", true)
    borders = p.getBoolean("borders", false)
    canSwitch = p.getBoolean("vietnamese", true)
    language = if (canSwitch && p.getBoolean("viMode", false)) "Tiếng Việt" else "English"
    theme = themeFor(context, p.getInt("theme", 0))
    refresh()
}

fun keyFeedback(context: Context, p: SharedPreferences) {
    if (p.getBoolean("sound", false)) context.getSystemService(AudioManager::class.java)
        .playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, p.getInt("volume", 50) / 100f)
    if (p.getBoolean("vibrate", true)) context.getSystemService(Vibrator::class.java)
        .vibrate(VibrationEffect.createOneShot(maxOf(1, p.getInt("vibration", 20)).toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
}

class KeysView(context: Context, val onKey: (String) -> Unit, val feedback: () -> Unit) : View(context) {
    var theme = Theme(0, -1, -1)
    var page = "abc"
        set(v) { if (field != v) { field = v; refresh(); animatePage() } }
    var caps = false
        set(v) { field = v; invalidate() }
    var shift = false
        get() = field || caps
        set(v) { field = v; invalidate() }
    var borders = false
    var kind = "text"
    var signed = false
    var decimal = false
    var action = ""
    private var pop = 0f
    private var popAnimator: ValueAnimator? = null
    var numberRow = true
    var emojiKey = true
    var holdSymbols = true
    var holdMs = 300
    var heightDp = 260
    var bottomDp = 0
    var cursorMs = 500
    private val recentStore = context.getSharedPreferences("recent", Context.MODE_PRIVATE)
    private fun recent() = recentStore.getString("emoji", "")!!.split(" ").filter { it.isNotEmpty() }
    var language = "English"
    var canSwitch = true
    var showPopup = true
    var secret = false
    private var bubble: Pair<String, RectF>? = null
    private val hideBubble = Runnable { popTo(0f, 110) }

    private fun popTo(target: Float, time: Long) {
        popAnimator?.cancel()
        popAnimator = ValueAnimator.ofFloat(pop, target).apply {
            duration = time
            addUpdateListener { pop = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    private var anim = 1f
    private var slide = 0f
    private var dx = 0f
    private var downX = 0f
    private var pointer = 0
    private var swiping = false
    private var armed = false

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
    private val arm = Runnable { armed = true; invalidate() }

    private fun animate(from: Float, to: Float, update: (Float) -> Unit) {
        ValueAnimator.ofFloat(from, to).apply {
            duration = 180
            addUpdateListener { update(it.animatedValue as Float); invalidate() }
            start()
        }
    }
    private fun animatePage() = animate(0f, 1f) { anim = it }
    private fun switchLanguage(direction: Float) {
        onKey("lang")
        animate(-direction * width * 0.2f, 0f) { slide = it }
    }

    private val hold = Runnable {
        val k = pressed
        if (k == "space") { cursor = true; done = true; armed = false; feedback(); invalidate() }
        else if (k != null && k.length == 1 && holdSymbols && page == "abc") hints[k[0]]?.let {
            done = true; feedback()
            bubble = bubble?.let { b -> it.toString() to b.second }; pop = 0.4f; popTo(1.25f, 140)
            invalidate(); onKey(it.toString())
        }
    }

    fun refresh() { layoutKeys(); requestLayout(); invalidate() }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), ((heightDp + bottomDp) * dp).toInt())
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
            (if (category < 0) recent() else emoji[category].second.split(" ")).chunked(8).forEachIndexed { r, line -> row(line.map { it to 1.25f }, r * h, h) }
            row(listOf("abc" to 2f, "🕘#" to 1.2f) + emoji.map { it.first + "#" to 1.2f } + ("🔍" to 1.2f) + ("⌫" to 2f), 4 * h, h)
            return
        }
        if (page == "num") {
            val h = full / 5
            val date = kind == "datetime"
            val grid = if (kind == "phone") listOf(listOf("1","2","3","-"), listOf("4","5","6","+"), listOf("7","8","9","⌫"), listOf("*","0","#","⏎"))
                else listOf(listOf("1","2","3","⌫"), listOf("4","5","6", if (signed || date) "-" else ""),
                    listOf("7","8","9", if (date) "/" else if (decimal) "." else ""),
                    listOf(if (date) ":" else if (decimal) "," else "", "0", "", "⏎"))
            grid.forEachIndexed { i, r -> row(r.map { it to 2.5f }, i * h, h) }
            row(if (kind == "phone") listOf("abc" to 4f, "(" to 2f, ")" to 2f, "." to 2f) else listOf("abc" to 10f), 4 * h, h)
            return
        }
        val rows = if (page == "sym") listOf("1234567890", "@#$%&-+()/", "*\"':;!?_=", "~^|\\<>[]⌫")
            else listOfNotNull(if (numberRow) "1234567890" else null, "qwertyuiop", "asdfghjkl", "⇧zxcvbnm⌫")
        val h = full / (rows.size + 1)
        rows.forEachIndexed { i, r -> row(r.map { it.toString() to 1f }, i * h, h) }
        val left = if (kind == "url") listOf("/", ":") else if (kind == "email") listOf("@") else
            listOfNotNull(if (emojiKey) "☺" else null, ",")
        row(listOf((if (page == "sym") "abc" else "?123") to 1.5f) + left.map { it to 1f } +
            listOf("space" to 6f - left.size, "." to 1f, "⏎" to 1.5f), rows.size * h, h)
    }

    override fun onDraw(c: Canvas) {
        paint.color = theme.back
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        val layer = c.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (255 * anim).toInt())
        c.translate(0f, (1 - anim) * 24 * dp)
        for ((k, r) in keys) {
            if (k.isEmpty()) continue
            val special = k in listOf("⇧", "⌫", "⏎", "?123", "abc", "☺")
            val on = k == "⇧" && shift
            if (special) {
                paint.color = if (on) theme.accent else (theme.text and 0x00FFFFFF) or 0x1C000000
                if (on && !caps) paint.alpha = 90
                c.drawRoundRect(r.left + 3 * dp, r.top + 4 * dp, r.right - 3 * dp, r.bottom - 4 * dp, 10 * dp, 10 * dp, paint)
            }
            if (borders) {
                paint.color = (theme.text and 0x00FFFFFF) or 0x24000000
                c.drawRoundRect(r.left + 3 * dp, r.top + 4 * dp, r.right - 3 * dp, r.bottom - 4 * dp, 8 * dp, 8 * dp, paint)
            }
            if (k == pressed) { paint.color = theme.accent and 0x55FFFFFF; c.drawRoundRect(r, 12 * dp, 12 * dp, paint) }
            paint.color = if (k in listOf("⇧", "⌫", "⏎", "?123", "abc", "☺", "space")) theme.accent else theme.text
            if (k == "space") {
                paint.textSize = 13 * dp
                val shift = if (swiping) dx else slide
                c.save()
                c.clipRect(r.left + 14 * dp, r.top, r.right - 14 * dp, r.bottom)
                c.drawText(if (canSwitch) "🌐 $language" else language, r.centerX() + shift, r.centerY(), paint)
                if (swiping) c.drawText(if (language == "English") "Tiếng Việt" else "English",
                    r.centerX() + shift - Math.signum(shift) * r.width(), r.centerY(), paint)
                c.restore()
                if ((armed || swiping) && canSwitch) {
                    c.drawText("‹", r.left + 8 * dp, r.centerY(), paint)
                    c.drawText("›", r.right - 8 * dp, r.centerY(), paint)
                }
                c.drawRoundRect(r.left + 16 * dp, r.centerY() + 8 * dp, r.right - 16 * dp, r.centerY() + 11 * dp, 4f, 4f, paint)
                continue
            }
            if (on && caps) paint.color = theme.back
            if (k == "⏎" && action.isNotEmpty()) {
                paint.textSize = 16 * dp
                c.drawText(action, r.centerX(), r.centerY() + 6 * dp, paint)
                continue
            }
            if (k == "⇧" || k == "⌫" || k == "⏎") { drawSymbol(c, k, r.centerX(), r.centerY()); continue }
            val label = if (k.length > 1) k.removeSuffix("#") else k
            paint.textSize = (if (k == "?123" || k == "abc") 16 else 24) * dp * (if (k == pressed) 0.85f else 1f)
            c.drawText(if (shift && label.length == 1) label.uppercase() else label, r.centerX(), r.centerY() + 8 * dp, paint)
        }
        c.restoreToCount(layer)
        bubble?.let { (k, r) ->
            val box = RectF(r.centerX() - 26 * dp, r.top - 46 * dp, r.centerX() + 26 * dp, r.top + 8 * dp)
            box.offset(maxOf(0f, -box.left) - maxOf(0f, box.right - width), 0f)
            c.save()
            val grow = 0.7f + 0.3f * pop
            c.scale(grow, grow, r.centerX(), r.top)
            paint.color = theme.accent
            paint.alpha = (255 * pop).toInt()
            c.drawRoundRect(box, 14 * dp, 14 * dp, paint)
            paint.color = theme.back
            paint.alpha = (255 * pop).toInt()
            paint.textSize = 32 * dp
            c.drawText(if (shift) k.uppercase() else k, box.centerX(), box.centerY() + 11 * dp, paint)
            c.restore()
        }
    }

    private fun drawSymbol(c: Canvas, key: String, x: Float, y: Float) {
        val path = Path()
        fun move(a: Float, b: Float) = path.moveTo(x + a * 0.9f * dp, y + b * 0.9f * dp)
        fun line(a: Float, b: Float) = path.lineTo(x + a * 0.9f * dp, y + b * 0.9f * dp)
        when (key) {
            "⇧" -> { move(0f, -13f); line(13f, 1f); line(6f, 1f); line(6f, 11f); line(-6f, 11f); line(-6f, 1f); line(-13f, 1f); path.close() }
            "⌫" -> {
                move(-15f, 0f); line(-6f, -11f); line(15f, -11f); line(15f, 11f); line(-6f, 11f); path.close()
                move(-1f, -5f); line(9f, 5f); move(9f, -5f); line(-1f, 5f)
            }
            else -> { move(13f, -11f); line(13f, 3f); line(-13f, 3f); move(-6f, -4f); line(-13f, 3f); line(-6f, 10f) }
        }
        paint.style = if (key == "⇧" && shift) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        paint.strokeWidth = 2.7f * dp
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        if (key == "⇧" && caps) { move(-9f, 16f); line(9f, 16f) }
        c.drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                finish()
                val i = e.actionIndex
                pressed = keys.find { it.second.contains(e.getX(i), e.getY(i)) }?.first
                done = false; downAt = e.eventTime; lastX = e.getX(i)
                downX = lastX; dx = 0f; pointer = e.getPointerId(i)
                feedback()
                handler.removeCallbacks(hideBubble)
                bubble = keys.find { it.first == pressed }
                    ?.takeIf { (name, _) -> showPopup && name !in listOf("⇧", "⌫", "☺", "⏎", "🔍", "?123", "abc", "space") &&
                        (name.length == 1 || (page == "emoji" && !name.endsWith("#"))) }
                if (pressed == "⌫") { done = true; onKey("⌫"); handler.postDelayed(repeat, 400) }
                else handler.postDelayed(hold, if (pressed == "space") cursorMs.toLong() else holdMs.toLong())
                if (pressed == "space") handler.postDelayed(arm, 300)
                if (bubble != null) { pop = 0.3f; popTo(1f, 90) } else pop = 0f
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val i = e.findPointerIndex(pointer)
                if (i < 0) return true
                val x = e.getX(i)
                if (cursor) {
                    val step = 14 * dp
                    while (x - lastX > step) { onKey("→"); lastX += step }
                    while (lastX - x > step) { onKey("←"); lastX -= step }
                } else if (pressed == "space" && canSwitch) {
                    dx = x - downX
                    if (!swiping && Math.abs(dx) > 24 * dp) { swiping = true; done = true; handler.removeCallbacks(hold) }
                    if (swiping) invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                if (e.getPointerId(e.actionIndex) == pointer) finish(e.eventTime - downAt)
            MotionEvent.ACTION_CANCEL -> { done = true; swiping = false; finish() }
        }
        return true
    }

    private fun finish(held: Long = 0) {
        handler.removeCallbacks(repeat); handler.removeCallbacks(hold); handler.removeCallbacks(arm)
        if (swiping && Math.abs(dx) > 40 * dp) switchLanguage(Math.signum(dx))
        swiping = false; armed = false
        handler.postDelayed(hideBubble, 80)
        val k = pressed
        pressed = null
        cursor = false
        if (k != null && !done) when {
            k == "space" && held >= 300 && canSwitch -> switchLanguage(1f)
            k == "☺" -> { category = if (recent().isEmpty()) 0 else -1; page = "emoji" }
            k == "🔍" -> { page = "abc"; onKey("search") }
            k.length > 1 && k.endsWith("#") -> { category = emoji.indexOfFirst { it.first + "#" == k }; refresh(); animatePage() }
            else -> {
                if (page == "emoji" && k != "abc" && k != "⌫")
                    recentStore.edit().putString("emoji", (listOf(k) + (recent() - k)).take(32).joinToString(" ")).apply()
                onKey(k)
            }
        }
        invalidate()
    }
}
