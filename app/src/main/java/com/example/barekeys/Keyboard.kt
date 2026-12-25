package com.example.barekeys

import android.content.ClipboardManager
import android.content.Intent
import android.content.SharedPreferences
import android.view.KeyEvent
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class Keyboard : InputMethodService() {
    private val common = ("the be to of and a in that have i it for not on with he as you do at this but his by from they we say " +
        "her she or an will my one all would there their what so up out if about who get which go me when make can like time " +
        "no just him know take people into year your good some could them see other than then now look only come its over " +
        "think also back after use two how our work first well way even new want because any these give day most us is are " +
        "was am hello thanks please today tomorrow yes okay love need going really here very").split(" ")
    private val commonVi = "không là và của có cho được người trong một những các với này đã để khi đến như nhưng rất tôi bạn anh chị em mình ơi nhé cảm ơn xin chào vâng dạ".split(" ")
    private val settings by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private fun on(key: String, default: Boolean = true) = settings.getBoolean(key, default)
    private val vietnamese get() = on("vietnamese") && settings.getBoolean("viMode", false)
    private lateinit var root: LinearLayout
    private lateinit var panel: ScrollView
    private lateinit var list: LinearLayout
    private lateinit var keys: KeysView
    private lateinit var bar: LinearLayout
    private val slots = mutableListOf<TextView>()
    private var secret = false
    private var lastShift = 0L
    private var address = false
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
        repeat(3) { slots.add(slot(2f) {
            if (query != null) {
                val emoji = it.text.toString()
                if (emoji.isNotEmpty() && !emoji.startsWith("Type")) currentInputConnection?.commitText(emoji, 1)
                query = null; suggest()
                return@slot
            }
            val clip = it.tag as? String
            if (clip != null) { used = clip; currentInputConnection?.commitText(clip, 1); suggest() }
            else pick(it.text.toString())
        }) }
        slots.forEach { it.ellipsize = TextUtils.TruncateAt.END }
        slot(0.6f) { paste() }.text = "📋"
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel = ScrollView(this).apply { addView(list); visibility = View.GONE }
        root = LinearLayout(this).apply {
            clipChildren = false; orientation = LinearLayout.VERTICAL; fitsSystemWindows = true
            addView(bar)
            addView(keys, LinearLayout.LayoutParams(-1, -2))
            addView(panel, LinearLayout.LayoutParams(-1, (260 * resources.displayMetrics.density).toInt()))
        }
        paint()
        return root
    }

    private fun paint() {
        val t = themeFor(this, settings.getInt("theme", 0))
        root.setBackgroundColor(t.back)
        bar.setBackgroundColor(t.back)
        for (i in 0 until bar.childCount) (bar.getChildAt(i) as TextView).setTextColor(t.text)
    }

    private fun apply() {
        keys.configure(settings)
        paint()
        suggest()
    }

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != "viMode" && ::keys.isInitialized) apply()
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(clipListener)
        settings.registerOnSharedPreferenceChangeListener(listener)
    }

    override fun onDestroy() {
        settings.unregisterOnSharedPreferenceChangeListener(listener)
        getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(clipListener)
        super.onDestroy()
    }

    private fun feedback() = keyFeedback(this, settings)

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        val kind = info.inputType and InputType.TYPE_MASK_CLASS
        secret = (kind == InputType.TYPE_CLASS_TEXT && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (kind == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        address = kind == InputType.TYPE_CLASS_TEXT && (variation == InputType.TYPE_TEXT_VARIATION_URI ||
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
        val numeric = kind == InputType.TYPE_CLASS_NUMBER || kind == InputType.TYPE_CLASS_PHONE || kind == InputType.TYPE_CLASS_DATETIME
        keys.page = if (numeric) "num" else "abc"
        keys.kind = when {
            kind == InputType.TYPE_CLASS_PHONE -> "phone"
            kind == InputType.TYPE_CLASS_DATETIME -> "datetime"
            kind == InputType.TYPE_CLASS_NUMBER -> "number"
            address && variation == InputType.TYPE_TEXT_VARIATION_URI -> "url"
            address -> "email"
            else -> "text"
        }
        keys.signed = info.inputType and InputType.TYPE_NUMBER_FLAG_SIGNED != 0
        keys.decimal = info.inputType and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0
        keys.action = if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) "" else
            when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
                EditorInfo.IME_ACTION_GO -> "Go"
                EditorInfo.IME_ACTION_SEARCH -> "Search"
                EditorInfo.IME_ACTION_SEND -> "Send"
                EditorInfo.IME_ACTION_NEXT -> "Next"
                EditorInfo.IME_ACTION_DONE -> "Done"
                else -> ""
            }
        telexUndo = null
        literal = false
        query = null
        showKeys()
        keys.caps = false
        keys.shift = false
        undo = null
        keys.secret = secret
        apply()
        autoCap()
    }

    private fun autoCap() {
        if (!::keys.isInitialized) return
        val before = currentInputConnection?.getTextBeforeCursor(4, 0)?.toString() ?: return
        val end = before.trimEnd(' ')
        val start = before.isEmpty() || end.isEmpty() || end.endsWith("\n") ||
            (end.length < before.length && end.last() in ".!?")
        keys.shift = on("autocap") && !secret && !address && keys.page == "abc" && start
    }

    override fun onUpdateSelection(a: Int, b: Int, c: Int, d: Int, e: Int, f: Int) {
        super.onUpdateSelection(a, b, c, d, e, f)
        autoCap()
    }

    private var telexUndo: Pair<String, String>? = null
    private var literal = false

    private fun current() = currentInputConnection?.getTextBeforeCursor(40, 0)?.toString()
        ?.takeLastWhile { it.isLetter() || it == '\'' } ?: ""

    private fun dictionary() = if (vietnamese) commonVi else common

    private var used: String? = null
    private fun copied(): String? {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return null
        if (clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return null
        return clip.getItemAt(0)?.text?.toString()?.takeIf { it.isNotBlank() }
    }

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        used = null
        if (!secret) copied()?.let { remember(it) }
        if (::keys.isInitialized) suggest()
    }

    private fun suggest() {
        if (query != null) return showResults()
        val w = current().lowercase()
        val off = secret || !on("suggestions")
        val found = if (off || w.isEmpty()) emptyList()
            else dictionary().filter { it.startsWith(w) && it != w }.take(2)
        val shown = if (off || w.isEmpty()) emptyList() else listOf(current()) + found
        val clip = if (secret || w.isNotEmpty()) null else copied()?.takeIf { it != used }
        slots.forEachIndexed { i, v ->
            v.tag = if (i == 1) clip else null
            v.visibility = if (clip != null && i != 1) View.GONE else View.VISIBLE
            v.text = if (clip != null && i == 1) "📋 " + clip.replace('\n', ' ').take(60) else shown.getOrElse(i) { "" }
        }
    }

    private fun pick(w: String) {
        val ic = currentInputConnection ?: return
        if (w.isEmpty()) return
        ic.deleteSurroundingText(current().length, 0)
        ic.commitText("$w ", 1)
        undo = null
        suggest()
    }

    private val history = mutableListOf<String>()
    private val pins by lazy { getSharedPreferences("pins", MODE_PRIVATE) }
    private fun pinned() = pins.getStringSet("items", emptySet())!!

    // the clipboard button opens the history in place of the keys
    private fun paste() {
        if (panel.visibility == View.VISIBLE) return showKeys()
        if (!secret) copied()?.let { remember(it) }
        fillPanel()
        keys.visibility = View.GONE
        panel.visibility = View.VISIBLE
    }

    private fun showKeys() { panel.visibility = View.GONE; keys.visibility = View.VISIBLE }

    private fun remember(text: String) {
        history.remove(text)
        history.add(0, text)
        while (history.size > 10) history.removeAt(history.size - 1)
    }

    private fun fillPanel() {
        list.removeAllViews()
        val color = themeFor(this, settings.getInt("theme", 0)).text
        fun item(text: String) = TextView(this).apply {
            this.text = text; textSize = 16f; maxLines = 2; setTextColor(color); setPadding(40, 30, 40, 30)
            list.addView(this)
        }
        item("Tap to paste · hold to pin or unpin · 📋 to close").textSize = 12f
        val saved = if (secret) emptySet() else pinned()
        for (clip in saved + history.filter { it !in saved && !secret }) {
            item((if (clip in saved) "📌 " else "") + clip).apply {
                setOnClickListener { currentInputConnection?.commitText(clip, 1); showKeys() }
                setOnLongClickListener {
                    val next = pinned().toMutableSet()
                    if (!next.remove(clip)) next.add(clip)
                    pins.edit().putStringSet("items", next).apply()
                    fillPanel()
                    true
                }
            }
        }
    }

    private var query: String? = null
    private val emojiWords = ("love:❤️ heart:❤️ yeu:🥰 kiss:😘 smile:😊 happy:😄 vui:😄 laugh:😂 cuoi:😂 sad:😢 buon:😢 cry:😭 khoc:😭 " +
        "angry:😡 gian:😡 wow:😱 cool:😎 think:🤔 sleep:😴 ngu:😴 sick:😷 party:🥳 like:👍 ok:👌 no:👎 clap:👏 thanks:🙏 " +
        "camon:🙏 hello:👋 chao:👋 strong:💪 fire:🔥 star:⭐ gift:🎁 cake:🎂 birthday:🎂 flower:🌹 hoa:🌸 dog:🐶 cho:🐶 " +
        "cat:🐱 meo:🐱 fish:🐠 sun:☀️ moon:🌙 rain:🌈 food:🍜 pho:🍜 rice:🍚 coffee:☕ cafe:☕ tea:🍵 beer:🍺 pizza:🍕 " +
        "apple:🍎 fruit:🍉 car:🚗 bike:🚲 plane:✈️ home:🏠 nha:🏠 beach:🏖️ phone:📱 music:🎧 game:🎮 ball:⚽ money:💰 " +
        "tien:💰 time:⏰ key:🔑 book:📚 check:✅ wrong:❌").split(" ").map { it.substringBefore(':') to it.substringAfter(':') }

    private fun showResults() {
        val q = query ?: return
        val found = emojiWords.filter { it.first.startsWith(q) }.map { it.second }.distinct()
        slots.forEachIndexed { i, v ->
            v.tag = null
            v.visibility = View.VISIBLE
            v.text = if (q.isEmpty()) (if (i == 1) "Type to find emoji" else "") else found.getOrElse(i) { "" }
        }
    }

    // while searching, letters go to the search box instead of the app
    private fun search(k: String): Boolean {
        val q = query ?: return false
        when {
            k == "⇧" || k == "?123" || k == "abc" || k == "lang" -> return false
            k == "⌫" -> query = q.dropLast(1)
            k.length == 1 && k[0].isLetter() -> query = q + k.lowercase()
            else -> { query = null; suggest(); return true }
        }
        showResults()
        return true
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
        val list = if (secret || address || vietnamese || !on("autocorrect") || typed.length < 3) emptyList() else dictionary()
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
        if (k == "search") { query = ""; showResults(); return }
        if (search(k)) return
        when (k) {
            "⇧" -> {
                val now = SystemClock.uptimeMillis()
                when {
                    keys.caps -> { keys.caps = false; keys.shift = false; lastShift = 0L }
                    now - lastShift < 350 -> { keys.caps = true; lastShift = 0L }
                    else -> { keys.shift = !keys.shift; lastShift = now }
                }
                return
            }
            "?123" -> { keys.page = "sym"; return }
            "abc" -> { keys.page = "abc"; return }
            "←", "→" -> { sendDownUpKeyEvents(if (k == "←") KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT); undo = null }
            "⌫" -> {
                val t = telexUndo
                telexUndo = null
                // first backspace after a Telex change brings back the keys as typed
                if (t != null && ic.getTextBeforeCursor(t.second.length, 0)?.toString() == t.second) {
                    ic.deleteSurroundingText(t.second.length, 0)
                    ic.commitText(t.first, 1)
                    literal = true
                    suggest()
                    return
                }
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
                if (!address && on("period") && before.length == 2 && before[0].isLetterOrDigit() && before[1] == ' ') {
                    ic.deleteSurroundingText(1, 0)
                    ic.commitText(". ", 1)
                    undo = null
                } else {
                    val best = slots[1].text.toString()
                    if (on("quick", false) && current().isNotEmpty() && best.isNotEmpty()) pick(best) else finishWord(" ")
                }
                autoCap()
            }
            ".", "," -> { finishWord(k); if (!address && on("autospace", false)) ic.commitText(" ", 1); autoCap() }
            "⏎" -> { undo = null; if (!sendDefaultEditorAction(true)) ic.commitText("\n", 1) }
            else -> {
                val typed = if (keys.shift) k.uppercase() else k
                val word = current()
                if (word.isEmpty()) literal = false
                telexUndo = null
                if (vietnamese && !secret && !address && !literal && typed[0].isLetter()) {
                    val out = Telex.type(word, typed[0])
                    if (out != word + typed) telexUndo = (word + typed) to out
                    // a repeated key cancelled a mark: keep the rest of this word as typed
                    if (out.length > word.length && out.endsWith(typed) && out != word + typed) literal = true
                    ic.beginBatchEdit()
                    // drop a browser's highlighted autocomplete before rewriting the word
                    if (!ic.getSelectedText(0).isNullOrEmpty()) ic.commitText("", 1)
                    ic.deleteSurroundingText(word.length, 0)
                    ic.commitText(out, 1)
                    ic.endBatchEdit()
                } else ic.commitText(typed, 1)
                keys.shift = false
                undo = null
            }
        }
        suggest()
    }
}
