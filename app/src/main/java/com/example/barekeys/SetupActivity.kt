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
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; fitsSystemWindows = true; setPadding(48, 48, 48, 48) }
        fun button(text: String, action: () -> Unit) =
            box.addView(Button(this).apply { this.text = text; setOnClickListener { action() } })
        button("1. Enable BareKeys") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        button("2. Choose BareKeys") { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
        box.addView(EditText(this).apply { hint = "3. Try typing here" })
        setContentView(box)
    }
}
