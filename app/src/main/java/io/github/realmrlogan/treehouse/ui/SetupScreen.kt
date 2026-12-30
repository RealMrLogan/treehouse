package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Html
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.realmrlogan.treehouse.R

/** The first screen on a new device: how a computer hands the device over to Treehouse. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class SetupScreen(context: Context, command: String, check: () -> Boolean) : ScrollView(context) {
    private val isWide = resources.configuration.screenWidthDp >= 840
    private val quiet = 0xFFD5DEE8.toInt()
    private val textSize = if (isPhone) 17f else 20f

    private val notYet = words(R.string.setup_not_yet, textSize, Colors.AMBER, 500).apply {
        visibility = GONE
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
        setPadding(0, dp(16), 0, 0)
    }

    init {
        isFillViewport = true
        fitsSystemWindows = true
        setBackgroundColor(Colors.BACKGROUND)
        val steps = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(words(R.string.setup_title, if (isPhone) 34f else 48f, Color.WHITE, 600).apply { isAccessibilityHeading = true })
            listOf(R.string.setup_step_accounts, R.string.setup_step_build, R.string.setup_step_usb, R.string.setup_step_allow)
                .forEachIndexed { i, step -> addView(step(i + 1, step), spaced(16)) }
            if (isWide) addDone(check)
        }
        val instructions = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(words(R.string.setup_run, 18f, Color.WHITE, 500))
            addView(words(command, if (isPhone) 15f else 19f, Color.WHITE).apply {
                typeface = Typeface.MONOSPACE
                setTextIsSelectable(true)
                background = rounded(Colors.CONTROL, dp(24))
                setPadding(dp(24), dp(24), dp(24), dp(24))
            }, spaced(14))
            addView(words(R.string.setup_run_note, 16f, quiet), spaced(14))
            if (!isWide) addDone(check)
        }
        addView(LinearLayout(context).apply {
            orientation = if (isWide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            val side = dp(if (isWide) 72 else if (isPhone) 24 else 64)
            setPadding(side, dp(40), side, dp(28))
            if (isWide) {
                addView(steps, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(instructions, LinearLayout.LayoutParams(dp(460), WRAP_CONTENT).apply { marginStart = dp(64) })
            } else {
                addView(steps)
                addView(instructions, spaced(28))
            }
        })
    }

    private fun LinearLayout.addDone(check: () -> Boolean) {
        val done = pill(context.getString(R.string.setup_done), 20f, Colors.ON_ACCENT, rounded(Colors.AMBER, dp(30))) {
            notYet.visibility = if (check()) GONE else VISIBLE
        }
        addView(done, LinearLayout.LayoutParams(if (isPhone) MATCH_PARENT else WRAP_CONTENT, dp(60)).apply { topMargin = dp(28) })
        addView(notYet)
    }

    private fun step(number: Int, text: Int): View = LinearLayout(context).apply {
        addView(words("$number", 17f, Color.WHITE, 600).apply {
            gravity = Gravity.CENTER
            background = rounded(0x24FFFFFF, dp(15))
        }, dp(30), dp(30))
        addView(
            words(Html.fromHtml(context.getString(text), Html.FROM_HTML_MODE_COMPACT), textSize, Color.WHITE),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(16) },
        )
    }

    private fun spaced(top: Int) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) }
}
