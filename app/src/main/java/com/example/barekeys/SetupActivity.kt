package com.example.barekeys

import android.app.Activity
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

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        var section = box
        fun header(text: String) {
            val child = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(64, 0, 0, 24) }
            child.visibility = if (text.endsWith("Setup")) View.VISIBLE else View.GONE
            box.addView(TextView(this).apply {
                this.text = text; textSize = 19f; setPadding(0, 40, 0, 40)
                setOnClickListener { child.visibility = if (child.visibility == View.GONE) View.VISIBLE else View.GONE }
            })
            box.addView(child)
            section = child
        }
        fun button(text: String, action: (Button) -> Unit) =
            section.addView(Button(this).apply { this.text = text; setOnClickListener { action(this) } })
        fun toggle(text: String, key: String, default: Boolean = true) = section.addView(Switch(this).apply {
            this.text = text; isChecked = prefs.getBoolean(key, default); setPadding(0, 16, 0, 16)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply() }
        })
        fun slider(text: String, key: String, min: Int, max: Int, default: Int) {
            val label = TextView(this)
            val value = prefs.getInt(key, default)
            label.text = "$text: $value"
            section.addView(label)
            section.addView(SeekBar(this).apply {
                this.min = min; this.max = max; progress = value
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { prefs.edit().putInt(key, p).apply(); label.text = "$text: $p" }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {}
                })
            })
        }
        header("⚙️  Setup")
        button("1. Enable BareKeys") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        button("2. Choose BareKeys") { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
        section.addView(EditText(this).apply { hint = "3. Try typing here" })
        header("🌐  Languages")
        toggle("Vietnamese (Telex)", "vietnamese")
        header("✍️  Typing and autocorrect")
        toggle("Predictions", "suggestions")
        toggle("Autocorrect (English)", "autocorrect")
        toggle("Backspace undoes autocorrect", "undo")
        toggle("Space inserts prediction", "quick", false)
        toggle("Auto-capitalization", "autocap")
        toggle("Double space inserts a period", "period")
        toggle("Auto space after punctuation", "autospace", false)
        header("⌨️  Keys and layout")
        toggle("Key pop-up", "popup")
        toggle("Key borders", "borders", false)
        toggle("Number row", "numbers")
        toggle("Emoji key", "emojiKey")
        toggle("Long-press for symbols", "holdSymbols")
        slider("Long-press delay (ms)", "holdMs", 150, 600, 300)
        slider("Keyboard height", "height", 200, 320, 260)
        slider("Bottom space", "bottom", 0, 60, 0)
        slider("Spacebar cursor hold (ms)", "cursorMs", 400, 900, 500)
        val sides = listOf("One-handed: off", "One-handed: left", "One-handed: right")
        button(sides[prefs.getInt("onehand", 0)]) {
            val next = (prefs.getInt("onehand", 0) + 1) % 3
            prefs.edit().putInt("onehand", next).apply()
            it.text = sides[next]
        }
        header("🔊  Sound and vibration")
        toggle("Sound on keypress", "sound", false)
        slider("Sound volume", "volume", 0, 100, 50)
        toggle("Vibrate on keypress", "vibrate")
        slider("Vibration length (ms)", "vibration", 1, 60, 20)
        header("🎨  Theme")
        val names = listOf("Auto (follows phone)", "Dark", "Light", "Plum", "Wallpaper colors")
        button(names[prefs.getInt("theme", 0)]) {
            val next = (prefs.getInt("theme", 0) + 1) % names.size
            prefs.edit().putInt("theme", next).apply()
            it.text = names[next]
        }
        for (n in listOf("words", "words_vi")) deleteSharedPreferences(n)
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
}
