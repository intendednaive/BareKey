package com.example.barekeys

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView

class Keyboard : InputMethodService() {
    private val dark = Theme(0xFF15171C.toInt(), 0xFFF5F5F5.toInt(), 0xFF00C2A8.toInt())
    private val light = Theme(0xFFFFFFFF.toInt(), 0xFF202124.toInt(), 0xFF00796B.toInt())
    private val plum = Theme(0xFF2B1B3D.toInt(), 0xFFFFFFFF.toInt(), 0xFFFF7A59.toInt())
    private val common = ("the be to of and a in that have i it for not on with he as you do at this but his by from they we say " +
        "her she or an will my one all would there their what so up out if about who get which go me when make can like time " +
        "no just him know take people into year your good some could them see other than then now look only come its over " +
        "think also back after use two how our work first well way even new want because any these give day most us is are " +
        "was am hello thanks please today tomorrow yes okay love need going really here very").split(" ")
    private val commonVi = "không là và của có cho được người trong một những các với này đã để khi đến như nhưng rất tôi bạn anh chị em mình ơi nhé cảm ơn xin chào vâng dạ".split(" ")
    private val settings by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private fun on(key: String, default: Boolean = true) = settings.getBoolean(key, default)
    private val vietnamese get() = on("vietnamese") && settings.getBoolean("viMode", false)
    private lateinit var keys: KeysView
    private lateinit var bar: LinearLayout
    private val slots = mutableListOf<TextView>()
    private var secret = false
    private var undo: Pair<String, String>? = null

    override fun onCreateInputView(): View {
        slots.clear()
        keys = KeysView(this, ::press, ::feedback)
        bar = LinearLayout(this)
        fun slot(weight: Float, action: (TextView) -> Unit) = TextView(this).apply {
            gravity = Gravity.CENTER; textSize = 17f; maxLines = 1
            setOnClickListener { action(this) }
            bar.addView(this, LinearLayout.LayoutParams(0, (44 * resources.displayMetrics.density).toInt(), weight))
        }
        slot(0.6f) { startActivity(Intent(this, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.text = "⚙️"
        repeat(3) { slots.add(slot(2f) { pick(it.text.toString()) }) }
        slot(0.6f) { paste() }.text = "📋"
        paint()
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; fitsSystemWindows = true; addView(bar); addView(keys) }
    }

    private fun paint() {
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val t = listOf(if (night) dark else light, dark, light, plum)[settings.getInt("theme", 0)]
        keys.theme = t
        keys.invalidate()
        bar.setBackgroundColor(t.back)
        for (i in 0 until bar.childCount) (bar.getChildAt(i) as TextView).setTextColor(t.text)
    }

    private fun feedback() {
        if (on("sound", false)) getSystemService(AudioManager::class.java)
            .playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, settings.getInt("volume", 50) / 100f)
        if (on("vibrate")) getSystemService(Vibrator::class.java)
            .vibrate(VibrationEffect.createOneShot(maxOf(1, settings.getInt("vibration", 20)).toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        secret = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD ||
            info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        keys.page = "abc"
        keys.shift = false
        undo = null
        keys.numberRow = on("numbers")
        keys.emojiKey = on("emojiKey")
        keys.holdSymbols = on("holdSymbols")
        keys.holdMs = settings.getInt("holdMs", 300)
        keys.heightDp = settings.getInt("height", 260)
        keys.language = if (vietnamese) "Tiếng Việt" else "English"
        keys.refresh()
        paint()
        autoCap()
        suggest()
    }

    private fun autoCap() {
        val type = currentInputEditorInfo?.inputType ?: return
        keys.shift = on("autocap") && !secret && (currentInputConnection?.getCursorCapsMode(type) ?: 0) != 0
    }

    private fun current() = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString()
        ?.takeLastWhile { it.isLetter() || it == '\'' } ?: ""

    private fun dictionary() = if (vietnamese) commonVi else common

    private fun suggest() {
        val w = current().lowercase()
        val off = secret || !on("suggestions")
        val found = if (off || w.isEmpty()) emptyList()
            else dictionary().filter { it.startsWith(w) && it != w }.take(2)
        val shown = if (off || w.isEmpty()) emptyList() else listOf(current()) + found
        slots.forEachIndexed { i, v -> v.text = shown.getOrElse(i) { "" } }
    }

    private fun pick(w: String) {
        val ic = currentInputConnection ?: return
        if (w.isEmpty()) return
        ic.deleteSurroundingText(current().length, 0)
        ic.commitText("$w ", 1)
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
        val list = if (secret || vietnamese || !on("autocorrect") || typed.length < 3) emptyList() else dictionary()
        val fix = if (low in list) null else list.find { close(low, it) }
        if (fix != null) {
            val out = if (typed[0].isUpperCase()) fix.replaceFirstChar { it.uppercase() } else fix
            ic.deleteSurroundingText(typed.length, 0)
            ic.commitText(out + separator, 1)
            undo = typed to out + separator
        } else {
            ic.commitText(separator, 1)
            undo = null
        }
    }

    private fun press(k: String) {
        val ic = currentInputConnection ?: return
        when (k) {
            "⇧" -> { keys.shift = !keys.shift; return }
            "?123" -> { keys.page = "sym"; return }
            "abc" -> { keys.page = "abc"; return }
            "←", "→" -> { sendDownUpKeyEvents(if (k == "←") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT); undo = null }
            "⌫" -> {
                val u = undo
                if (u != null && on("undo") && ic.getTextBeforeCursor(u.second.length, 0)?.toString() == u.second) {
                    ic.deleteSurroundingText(u.second.length, 0)
                    ic.commitText(u.first, 1)
                } else sendDownUpKeyEvents(android.view.KeyEvent.KEYCODE_DEL)
                undo = null
            }
            "lang" -> {
                if (on("vietnamese")) {
                    settings.edit().putBoolean("viMode", !vietnamese).apply()
                    keys.language = if (vietnamese) "Tiếng Việt" else "English"
                    keys.invalidate()
                }
                undo = null
            }
            "space" -> {
                val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
                if (on("period") && before.length == 2 && before[0].isLetterOrDigit() && before[1] == ' ') {
                    ic.deleteSurroundingText(1, 0)
                    ic.commitText(". ", 1)
                    undo = null
                } else {
                    val best = slots[1].text.toString()
                    if (on("quick", false) && current().isNotEmpty() && best.isNotEmpty()) pick(best) else finishWord(" ")
                }
                autoCap()
            }
            ".", "," -> { finishWord(k); if (on("autospace", false)) ic.commitText(" ", 1); autoCap() }
            "⏎" -> { undo = null; if (!sendDefaultEditorAction(true)) ic.commitText("\n", 1) }
            else -> {
                val typed = if (keys.shift) k.uppercase() else k
                val word = current()
                if (vietnamese && !secret && typed[0].isLetter()) {
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(word.length, 0)
                    ic.commitText(Telex.type(word, typed[0]), 1)
                    ic.endBatchEdit()
                } else ic.commitText(typed, 1)
                keys.shift = false
                undo = null
            }
        }
        suggest()
    }
}
