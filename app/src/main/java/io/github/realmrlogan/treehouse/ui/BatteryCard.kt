package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import io.github.realmrlogan.treehouse.R

/** The low-battery warning, in the middle of the screen. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class BatteryCard(context: Context, level: Int, accent: Int, close: () -> Unit) : FrameLayout(context) {
    init {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = rounded(Colors.PANEL, dp(28))
            setPadding(dp(40), dp(32), dp(40), dp(28))
            addView(BatteryView(context).apply { this.level = level }, LinearLayout.LayoutParams(dp(102), dp(54)))
            addView(words(R.string.battery_low, 30f, Color.WHITE, 600), below(20))
            val note = resources.getString(R.string.battery_low_note, level)
            addView(words(note, 18f, Colors.QUIET_TEXT), below(6))
            val ok = pill(resources.getText(R.string.ok), 18f, Colors.ON_ACCENT, rounded(accent, dp(26)), close)
            addView(ok, LinearLayout.LayoutParams(dp(160), dp(52)).apply { topMargin = dp(24) })
        }
        addView(card, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
    }

    private fun below(gap: Int) = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(gap) }
}
