package com.example.barekeys

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.*

class SetupActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        fun header(text: String) = box.addView(TextView(this).apply { this.text = text; textSize = 18f; setPadding(0, 32, 0, 8) })
        fun button(text: String, action: (Button) -> Unit) =
            box.addView(Button(this).apply { this.text = text; setOnClickListener { action(this) } })
        fun toggle(text: String, key: String) = box.addView(Switch(this).apply {
            this.text = text; isChecked = prefs.getBoolean(key, true); setPadding(0, 16, 0, 16)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply() }
        })
        header("Setup")
        button("1. Enable BareKeys") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        button("2. Choose BareKeys") { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
        box.addView(EditText(this).apply { hint = "3. Try typing here" })
        header("Languages")
        toggle("Vietnamese (Telex)", "vietnamese")
        header("Typing")
        toggle("Suggestions", "suggestions")
        toggle("Autocorrect (English)", "autocorrect")
        toggle("Auto-capitalization", "autocap")
        toggle("Double space inserts a period", "period")
        header("Layout and feedback")
        toggle("Number row", "numbers")
        toggle("Vibrate on keypress", "vibrate")
        val label = TextView(this)
        label.text = "Keyboard height"
        box.addView(label)
        box.addView(SeekBar(this).apply {
            max = 120; progress = prefs.getInt("height", 260) - 200
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { prefs.edit().putInt("height", p + 200).apply() }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        })
        header("Theme")
        val names = listOf("Dark", "Light", "Plum")
        button("Theme: " + names[prefs.getInt("theme", 0)]) {
            val next = (prefs.getInt("theme", 0) + 1) % names.size
            prefs.edit().putInt("theme", next).apply()
            it.text = "Theme: " + names[next]
        }
        header("Privacy")
        button("Clear learned words") {
            for (n in listOf("words", "words_vi")) getSharedPreferences(n, MODE_PRIVATE).edit().clear().apply()
            Toast.makeText(this, "Learned words cleared", Toast.LENGTH_SHORT).show()
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(box) })
    }
}
