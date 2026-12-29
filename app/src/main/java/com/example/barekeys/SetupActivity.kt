package com.example.barekeys

import android.app.Activity
import android.view.Gravity
import android.graphics.drawable.GradientDrawable
import android.text.TextWatcher
import android.text.Editable
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.*

class SetupActivity : Activity() {
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private class Section(val header: View, val body: LinearLayout)
    private var back: (() -> Boolean)? = null
    private fun rounded(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = 48f }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 16, 48, 48) }
        val sections = mutableListOf<Section>()
        var query = ""
        var current: Section? = null
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(0xFF22252C.toInt()); setPadding(32, 8, 32, 8) }
        val backRow = TextView(this).apply { textSize = 18f; setPadding(0, 24, 0, 24); setTextColor(0xFF00C2A8.toInt()) }
        box.addView(backRow)
        box.addView(card)
        fun update() {
            val list = current == null && query.isEmpty()
            backRow.visibility = if (current != null && query.isEmpty()) View.VISIBLE else View.GONE
            backRow.text = "‹  All settings"
            card.visibility = if (list) View.VISIBLE else View.GONE
            for (sec in sections) {
                var found = false
                for (i in 0 until sec.body.childCount) {
                    val v = sec.body.getChildAt(i)
                    val hit = query.isEmpty() || (v.tag as String).contains(query, true)
                    v.visibility = if (hit) View.VISIBLE else View.GONE
                    if (hit) found = true
                }
                sec.body.visibility = if (if (query.isEmpty()) current === sec else found) View.VISIBLE else View.GONE
            }
        }
        backRow.setOnClickListener { current = null; update() }
        back = { if (current != null) { current = null; update(); true } else false }
        // a category row in the grouped list: icon, name and a short summary
        fun header(icon: String, name: String, summary: String) {
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 28, 0, 28) }
            row.addView(TextView(this).apply {
                text = icon; textSize = 18f; gravity = Gravity.CENTER
                background = rounded(0xFF00C2A8.toInt())
            }, LinearLayout.LayoutParams(112, 112).apply { marginEnd = 36 })
            row.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(context).apply { text = name; textSize = 17f })
                addView(TextView(context).apply { text = summary; textSize = 13f; alpha = 0.7f })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(TextView(this).apply { text = "›"; textSize = 22f })
            val sec = Section(row, LinearLayout(this).apply { orientation = LinearLayout.VERTICAL })
            row.setOnClickListener { current = sec; update() }
            sections.add(sec); card.addView(row); box.addView(sec.body)
        }
        fun item(title: String, help: String, control: View) {
            sections.last().body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; tag = "$title $help"; setPadding(0, 12, 0, 12)
                addView(control)
                if (help.isNotEmpty()) addView(TextView(context).apply { text = help; textSize = 12f; alpha = 0.65f })
            })
        }
        fun button(text: String, help: String = "", action: (Button) -> Unit) =
            item(text, help, Button(this).apply { this.text = text; setOnClickListener { action(this) } })
        fun toggle(text: String, key: String, default: Boolean = true, help: String = "") =
            item(text, help, Switch(this).apply {
                this.text = text; textSize = 16f; isChecked = prefs.getBoolean(key, default)
                setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply() }
            })
        fun slider(text: String, key: String, low: Int, high: Int, default: Int, help: String = "") {
            val label = TextView(this).apply { textSize = 16f; this.text = "$text: ${prefs.getInt(key, default)}" }
            val bar = SeekBar(this).apply { min = low; max = high; progress = prefs.getInt(key, default) }
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { prefs.edit().putInt(key, p).apply(); label.text = "$text: $p" }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
            item(text, help, LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(label); addView(bar) })
        }
        fun choice(key: String, names: List<String>, help: String = "") =
            button(names[prefs.getInt(key, 0)], help) {
                val next = (prefs.getInt(key, 0) + 1) % names.size
                prefs.edit().putInt(key, next).apply()
                it.text = names[next]
            }

        header("⚙️", "General", "Setup and test")
        button("1. Enable BareKeys") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        button("2. Choose BareKeys") { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
        item("Try typing", "", EditText(this).apply { hint = "3. Try typing here" })
        header("🌐", "Languages", "English, Tiếng Việt")
        toggle("Vietnamese (Telex)", "vietnamese", help = "Swipe the spacebar to switch.")
        header("✍️", "Typing", "Predictions, autocorrect, capitals")
        toggle("Predictions", "suggestions")
        toggle("Autocorrect (English)", "autocorrect")
        toggle("Backspace undoes autocorrect", "undo")
        toggle("Space inserts prediction", "quick", false)
        toggle("Auto-capitalization", "autocap", help = "Capital letter at the start of each sentence.")
        toggle("Double space inserts a period", "period")
        toggle("Auto space after punctuation", "autospace", false)
        header("⌨️", "Keyboard layout", "Number row, height, one-handed")
        toggle("Number row", "numbers")
        toggle("Emoji key", "emojiKey")
        toggle("Long-press for symbols", "holdSymbols")
        slider("Long-press delay (ms)", "holdMs", 150, 600, 300, "How long to hold a letter for its symbol.")
        slider("Spacebar cursor hold (ms)", "cursorMs", 400, 900, 500, "Hold this long, then slide to move the cursor.")
        slider("Keyboard height", "height", 200, 320, 260)
        slider("Bottom space", "bottom", 0, 60, 0, "Lifts the keys away from the screen edge.")
        choice("onehand", listOf("One-handed: off", "One-handed: left", "One-handed: right"))
        header("🎨", "Appearance", "Theme, borders, pop-up")
        choice("theme", listOf("Auto (follows phone)", "Dark", "Light", "Plum", "Wallpaper colors"), "Tap to change the theme.")
        toggle("Key borders", "borders", false)
        toggle("Key pop-up", "popup", help = "Also shows in password fields, where others may see it.")
        header("🔊", "Sound & vibration", "Feedback on keys")
        toggle("Sound on keypress", "sound", false)
        slider("Sound volume", "volume", 0, 100, 50)
        toggle("Vibrate on keypress", "vibrate")
        slider("Vibration length (ms)", "vibration", 1, 60, 20)
        header("🔒", "Privacy", "Clipboard and your data")
        button("Delete pinned clipboard items", "BareKeys has no Internet permission and does not learn your words.") {
            getSharedPreferences("pins", MODE_PRIVATE).edit().clear().apply()
            Toast.makeText(this, "Pinned items deleted", Toast.LENGTH_SHORT).show()
        }
        update()

        val search = EditText(this).apply { hint = "🔍  Search settings"; setSingleLine() }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { query = s.toString().trim(); update() }
            override fun afterTextChanged(s: Editable?) {}
        })
        lateinit var preview: KeysView
        preview = KeysView(this, { k ->
            when (k) {
                "?123" -> preview.page = "sym"
                "abc" -> preview.page = "abc"
                "lang" -> prefs.edit().putBoolean("viMode", !prefs.getBoolean("viMode", false)).apply()
            }
        }, { keyFeedback(this, prefs) })
        preview.configure(prefs)
        listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> preview.configure(prefs) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        var showPreview = false
        preview.visibility = View.GONE
        // the button floats over the settings, just above the keyboard preview
        val fab = Button(this).apply {
            text = "⌨  Preview"; isAllCaps = false; setTextColor(0xFF06201C.toInt())
            background = rounded(0xFF00C2A8.toInt()); setPadding(48, 0, 48, 0); elevation = 12f
        }
        val area = FrameLayout(this).apply {
            addView(ScrollView(context).apply { addView(box); clipToPadding = false; setPadding(0, 0, 0, 200) })
            addView(fab, FrameLayout.LayoutParams(-2, 144, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, 40, 40) })
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(0xFF15171C.toInt())
            addView(search)
            addView(area, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(preview, LinearLayout.LayoutParams(-1, -2))
        }
        preview.configure(prefs)
        fun showOrHide() {
            val typing = Build.VERSION.SDK_INT >= 30 && root.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
            val wanted = if (showPreview && !typing) View.VISIBLE else View.GONE
            if (preview.visibility != wanted) preview.visibility = wanted
        }
        fab.setOnClickListener {
            showPreview = !showPreview
            fab.text = if (showPreview) "✕  Close preview" else "⌨  Preview"
            showOrHide()
        }
        setContentView(root)
        root.viewTreeObserver.addOnGlobalLayoutListener { showOrHide() }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (back?.invoke() != true) super.onBackPressed()
    }

    override fun onDestroy() {
        listener?.let { getSharedPreferences("settings", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(it) }
        listener = null
        super.onDestroy()
    }
}
