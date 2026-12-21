package com.dganialrp.launcher

import android.inputmethodservice.InputMethodService
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class DganialImeService : InputMethodService() {
    private var russian = true
    private var shifted = false
    private var symbols = false
    private val purple = Color.rgb(180, 76, 255)
    private val cyan = Color.rgb(53, 231, 255)

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
    }

    private fun buildKeyboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(7), dp(5), dp(7), dp(5))
            setBackgroundColor(Color.rgb(12, 17, 30))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "DGANIAL KEYBOARD"
            setTextColor(cyan)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(30), 1f))
        header.addView(keyButton(if (russian) "🇷🇺" else "🇬🇧", true) {
            russian = !russian
            refreshKeyboard()
        }, LinearLayout.LayoutParams(dp(48), dp(30)))
        header.addView(keyButton("⌄", true) { requestHideSelf(0) }, LinearLayout.LayoutParams(dp(42), dp(30)))
        root.addView(header)
        val rows = if (symbols) listOf("1234567890", "@#$%&*-+()", "/:;!?.,'\"")
            else if (russian) listOf("йцукенгшщзх", "фывапролджэ", "ячсмитьбю")
            else listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        rows.forEachIndexed { index, row ->
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            if (index == 2 && !symbols) line.addView(keyButton(if (shifted) "⇧" else "↑", true) {
                shifted = !shifted
                refreshKeyboard()
            }, weighted(1.15f))
            row.forEach { ch ->
                val key = if (shifted && !symbols) ch.uppercaseChar().toString() else ch.toString()
                line.addView(keyButton(key, false) { commit(key); if (shifted) { shifted = false; refreshKeyboard() } }, weighted(1f))
            }
            if (index == 2) line.addView(keyButton("⌫", true) { backspace() }, weighted(1.25f))
            root.addView(line, LinearLayout.LayoutParams(-1, dp(39)).apply { topMargin = dp(2) })
        }
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        bottom.addView(keyButton(if (symbols) "АБВ" else "?123", true) {
            symbols = !symbols
            refreshKeyboard()
        }, weighted(1.25f))
        bottom.addView(keyButton("ПРОБЕЛ", false) { commit(" ") }, weighted(4f))
        bottom.addView(keyButton("↵", true) { enter() }, weighted(1.25f))
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(2) })
        return root
    }

    private fun weighted(weight: Float) = LinearLayout.LayoutParams(0, dp(38), weight).apply {
        marginStart = dp(2); marginEnd = dp(2)
    }

    private fun keyButton(label: String, accent: Boolean, action: () -> Unit): View {
        return Button(this).apply {
            text = label
            isAllCaps = false
            textSize = if (label.length > 1) 11f else 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (accent) cyan else Color.WHITE)
            background = GradientDrawable().apply {
                setColor(if (accent) Color.rgb(53, 39, 82) else Color.rgb(32, 43, 64))
                cornerRadius = dp(7).toFloat()
                setStroke(dp(1), if (accent) purple else Color.rgb(54, 69, 94))
            }
            minHeight = 0
            minimumHeight = 0
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(1), 0, dp(1), 0)
            setOnClickListener { action() }
        }
    }

    private fun commit(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    private fun backspace() {
        val connection = currentInputConnection ?: return
        val selected = connection.getSelectedText(0)
        if (!selected.isNullOrEmpty()) connection.commitText("", 1)
        else connection.deleteSurroundingText(1, 0)
    }

    private fun enter() {
        val connection = currentInputConnection ?: return
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            connection.performEditorAction(action)
        } else {
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun refreshKeyboard() {
        setInputView(buildKeyboard())
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
