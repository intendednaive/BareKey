package com.example.barekeys

import android.content.ClipboardManager
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView

class Keyboard : InputMethodService() {
    private val themes = listOf(
        Theme(0xFF15171C.toInt(), 0xFFF5F5F5.toInt(), 0xFF00C2A8.toInt()),
        Theme(0xFFFFFFFF.toInt(), 0xFF202124.toInt(), 0xFF5B4BE1.toInt()),
        Theme(0xFF2B1B3D.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF7A59.toInt()))
    private val common = ("the be to of and a in that have i it for not on with he as you do at this but his by from they we say " +
        "her she or an will my one all would there their what so up out if about who get which go me when make can like time " +
        "no just him know take people into year your good some could them see other than then now look only come its over " +
        "think also back after use two how our work first well way even new want because any these give day most us is are " +
        "was am hello thanks please today tomorrow yes okay love need going really here very").split(" ")
    private val words by lazy { getSharedPreferences("words", MODE_PRIVATE) }
    private val settings by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private lateinit var keys: KeysView
    private lateinit var bar: LinearLayout
    private val slots = mutableListOf<TextView>()
    private var secret = false
    private var undo: Pair<String, String>? = null

    override fun onCreateInputView(): View {
        slots.clear()
        keys = KeysView(this, ::press)
        bar = LinearLayout(this)
        fun slot(weight: Float, action: (TextView) -> Unit) = TextView(this).apply {
            gravity = Gravity.CENTER; textSize = 17f; maxLines = 1
            setOnClickListener { action(this) }
            bar.addView(this, LinearLayout.LayoutParams(0, (44 * resources.displayMetrics.density).toInt(), weight))
        }
        slot(0.6f) { settings.edit().putInt("theme", (settings.getInt("theme", 0) + 1) % themes.size).apply(); paint() }.text = "🎨"
        repeat(3) { slots.add(slot(2f) { pick(it.text.toString()) }) }
        slot(0.6f) { paste() }.text = "📋"
        paint()
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; fitsSystemWindows = true; addView(bar); addView(keys) }
    }

    private fun paint() {
        val t = themes[settings.getInt("theme", 0)]
        keys.theme = t
        bar.setBackgroundColor(t.back)
        for (i in 0 until bar.childCount) (bar.getChildAt(i) as TextView).setTextColor(t.text)
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        secret = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD ||
            info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        keys.symbols = false
        keys.shift = false
        undo = null
        suggest()
    }

    private fun current() = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString()
        ?.takeLastWhile { it.isLetter() || it == '\'' } ?: ""

    private fun dictionary() = (words.all.keys + common).distinct()
        .sortedByDescending { words.getInt(it, 0) }

    private fun suggest() {
        val w = current().lowercase()
        val found = if (secret || w.isEmpty()) emptyList()
            else dictionary().filter { it.startsWith(w) && it != w }.take(2)
        val shown = if (secret || w.isEmpty()) emptyList() else listOf(current()) + found
        slots.forEachIndexed { i, v -> v.text = shown.getOrElse(i) { "" } }
    }

    private fun learn(w: String) {
        if (!secret && w.length > 1) words.edit().putInt(w.lowercase(), words.getInt(w.lowercase(), 0) + 1).apply()
    }

    private fun pick(w: String) {
        val ic = currentInputConnection ?: return
        if (w.isEmpty()) return
        ic.deleteSurroundingText(current().length, 0)
        ic.commitText("$w ", 1)
        learn(w)
        undo = null
        suggest()
    }

    private fun paste() {
        val text = getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)
        if (text != null) currentInputConnection?.commitText(text, 1)
    }

    // true if a and b differ by one insert, delete, change or swap
    private fun close(a: String, b: String): Boolean {
        if (a == b || Math.abs(a.length - b.length) > 1) return false
        var i = 0
        while (i < minOf(a.length, b.length) && a[i] == b[i]) i++
        return if (a.length == b.length) a.drop(i + 1) == b.drop(i + 1) ||
                (i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.drop(i + 2) == b.drop(i + 2))
            else if (a.length > b.length) a.drop(i + 1) == b.drop(i) else a.drop(i) == b.drop(i + 1)
    }

    private fun finishWord(separator: String) {
        val ic = currentInputConnection ?: return
        val typed = current()
        val low = typed.lowercase()
        val list = if (secret || typed.length < 3) emptyList() else dictionary()
        val fix = if (low in list) null else list.find { close(low, it) }
        if (fix != null) {
            val out = if (typed[0].isUpperCase()) fix.replaceFirstChar { it.uppercase() } else fix
            ic.deleteSurroundingText(typed.length, 0)
            ic.commitText(out + separator, 1)
            undo = typed to out + separator
        } else {
            ic.commitText(separator, 1)
            learn(typed)
            undo = null
        }
    }

    private fun press(k: String) {
        val ic = currentInputConnection ?: return
        when (k) {
            "⇧" -> { keys.shift = !keys.shift; return }
            "?123", "abc" -> { keys.symbols = !keys.symbols; return }
            "⌫" -> {
                val u = undo
                if (u != null && ic.getTextBeforeCursor(u.second.length, 0)?.toString() == u.second) {
                    ic.deleteSurroundingText(u.second.length, 0)
                    ic.commitText(u.first, 1)
                    learn(u.first)
                } else sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL)
                undo = null
            }
            "space" -> finishWord(" ")
            ".", "," -> finishWord(k)
            "⏎" -> { undo = null; if (!sendDefaultEditorAction(true)) ic.commitText("\n", 1) }
            else -> {
                ic.commitText(if (keys.shift) k.uppercase() else k, 1)
                keys.shift = false
                undo = null
            }
        }
        suggest()
    }
}
