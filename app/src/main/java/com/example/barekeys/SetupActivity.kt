package com.example.barekeys

import android.app.Activity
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
    private class Section(val header: TextView, val body: LinearLayout, var open: Boolean)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 16, 48, 48) }
        val sections = mutableListOf<Section>()
        var query = ""
        fun update() {
            for (sec in sections) {
                var found = false
                for (i in 0 until sec.body.childCount) {
                    val v = sec.body.getChildAt(i)
                    val hit = query.isEmpty() || (v.tag as String).contains(query, true)
                    v.visibility = if (hit) View.VISIBLE else View.GONE
                    if (hit) found = true
                }
                sec.header.visibility = if (query.isEmpty() || found) View.VISIBLE else View.GONE
                sec.body.visibility = if (if (query.isEmpty()) sec.open else found) View.VISIBLE else View.GONE
            }
        }
        fun header(text: String, open: Boolean = false) {
            val view = TextView(this).apply { this.text = text; textSize = 19f; setPadding(0, 36, 0, 36) }
            val sec = Section(view, LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(64, 0, 0, 16) }, open)
            view.setOnClickListener { sec.open = !sec.open; update() }
            sections.add(sec); box.addView(view); box.addView(sec.body)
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

        header("⚙️  General", true)
        button("1. Enable BareKeys") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        button("2. Choose BareKeys") { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
        item("Try typing", "", EditText(this).apply { hint = "3. Try typing here" })
        header("🌐  Languages")
        toggle("Vietnamese (Telex)", "vietnamese", help = "Swipe the spacebar to switch. Backspace right after an accent restores the typed letters.")
        header("✍️  Typing")
        toggle("Predictions", "suggestions")
        toggle("Autocorrect (English)", "autocorrect")
        toggle("Backspace undoes autocorrect", "undo")
        toggle("Space inserts prediction", "quick", false)
        toggle("Auto-capitalization", "autocap", help = "Capital letter at the start of each sentence.")
        toggle("Double space inserts a period", "period")
        toggle("Auto space after punctuation", "autospace", false)
        header("⌨️  Keyboard layout")
        toggle("Number row", "numbers")
        toggle("Emoji key", "emojiKey")
        toggle("Long-press for symbols", "holdSymbols")
        slider("Long-press delay (ms)", "holdMs", 150, 600, 300, "How long to hold a letter for its symbol.")
        slider("Spacebar cursor hold (ms)", "cursorMs", 400, 900, 500, "Hold this long, then slide to move the cursor.")
        slider("Keyboard height", "height", 200, 320, 260)
        slider("Bottom space", "bottom", 0, 60, 0, "Lifts the keys away from the screen edge.")
        choice("onehand", listOf("One-handed: off", "One-handed: left", "One-handed: right"))
        header("🎨  Appearance")
        choice("theme", listOf("Auto (follows phone)", "Dark", "Light", "Plum", "Wallpaper colors"), "Tap to change the theme.")
        toggle("Key borders", "borders", false)
        toggle("Key pop-up", "popup", help = "Also shows in password fields, where others may see it.")
        header("🔊  Sound & vibration")
        toggle("Sound on keypress", "sound", false)
        slider("Sound volume", "volume", 0, 100, 50)
        toggle("Vibrate on keypress", "vibrate")
        slider("Vibration length (ms)", "vibration", 1, 60, 20)
        header("🔒  Privacy")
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
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            clipChildren = false
            addView(search)
            addView(ScrollView(context).apply { addView(box) }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(preview, LinearLayout.LayoutParams(-1, -2))
            preview.configure(prefs)
        }
        setContentView(root)
        // hide the preview while the real keyboard is open
        root.viewTreeObserver.addOnGlobalLayoutListener {
            if (Build.VERSION.SDK_INT >= 30) preview.visibility =
                if (root.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true) View.GONE else View.VISIBLE
        }
    }

    override fun onDestroy() {
        listener?.let { getSharedPreferences("settings", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(it) }
        listener = null
        super.onDestroy()
    }
}
