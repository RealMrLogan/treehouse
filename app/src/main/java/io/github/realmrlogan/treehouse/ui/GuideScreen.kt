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

private val SOFT = 0xFFD5DEE8.toInt()

/** What a page of the first setup says. The first of the [actions] stands out. */
class Guide(
    val title: Int,
    val progress: String? = null,
    val note: Int? = null,
    val steps: List<Int> = emptyList(),
    val aside: View? = null,
    val actions: List<Action> = emptyList(),
) {
    class Action(val label: Int, val run: () -> Unit)
}

/** A page of the first setup: what to do on the left, and an example or a command on the right, or below on a narrow screen. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class GuideScreen(context: Context, guide: Guide) : ScrollView(context) {
    private val isRoomy = isWide && resources.configuration.screenWidthDp >= 840
    private val textSize = if (isPhone) 17f else 20f

    private val warning = words("", textSize, Colors.AMBER, 500).apply {
        visibility = GONE
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
        setPadding(0, dp(16), 0, 0)
    }

    init {
        isFillViewport = true
        fitsSystemWindows = true
        setBackgroundColor(Colors.BACKGROUND)
        val main = column()
        guide.progress?.let { main.addView(words(it, 18f, Colors.AMBER, 500), spaced(0)) }
        main.addView(words(guide.title, if (isPhone) 34f else 48f, Color.WHITE, 600).apply { isAccessibilityHeading = true })
        guide.note?.let { main.addView(words(it, textSize, SOFT), spaced(16)) }
        guide.steps.forEachIndexed { i, step -> main.addView(step(i + 1, step), spaced(16)) }
        val page = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val side = dp(if (isRoomy) 72 else if (isPhone) 24 else 64)
        page.setPadding(side, dp(40), side, dp(28))
        if (isRoomy) {
            main.addActions(guide.actions)
            page.addView(main, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            guide.aside?.let { page.addView(it, LinearLayout.LayoutParams(dp(460), WRAP_CONTENT).apply { marginStart = dp(64) }) }
        } else {
            page.orientation = LinearLayout.VERTICAL
            page.addView(main)
            guide.aside?.let { page.addView(it, spaced(28)) }
            page.addView(column().apply { addActions(guide.actions) }, spaced(0))
        }
        addView(page)
    }

    fun warn(text: Int) {
        warning.setText(text)
        warning.visibility = VISIBLE
    }

    private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    private fun LinearLayout.addActions(actions: List<Guide.Action>) {
        val row = LinearLayout(context).apply { orientation = if (isPhone) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        actions.forEachIndexed { i, action ->
            val color = if (i == 0) Colors.ON_ACCENT else Color.WHITE
            val shape = rounded(if (i == 0) Colors.AMBER else Colors.QUIET_BUTTON, dp(30))
            val button = pill(context.getString(action.label), if (isPhone) 18f else 20f, color, shape, action.run)
            row.addView(button, LinearLayout.LayoutParams(if (isPhone) MATCH_PARENT else WRAP_CONTENT, dp(60)).apply {
                if (i > 0 && isPhone) topMargin = dp(12) else if (i > 0) marginStart = dp(16)
            })
        }
        addView(row, spaced(28))
        addView(warning)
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
}

/** The command for the computer. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class CommandView(context: Context, command: String) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        addView(words(R.string.setup_run, 18f, Color.WHITE, 500))
        addView(words(command, if (isPhone) 15f else 19f, Color.WHITE).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            background = rounded(Colors.CONTROL, dp(24))
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }, spaced(14))
        addView(words(R.string.setup_run_note, 16f, SOFT), spaced(14))
    }
}

/** What the setup needs before it can start. */
class CheckView(context: Context) : LinearLayout(context) {
    init {
        orientation = VERTICAL
    }

    fun add(isReady: Boolean, title: Int, note: Int) {
        val texts = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(words(title, 19f, Color.WHITE, 500))
            addView(words(note, 16f, SOFT))
        }
        val mark = words(if (isReady) "✓" else "!", 17f, if (isReady) Colors.ON_ACCENT else Color.WHITE, 600).apply {
            gravity = Gravity.CENTER
            contentDescription = context.getString(if (isReady) R.string.check_ready else R.string.check_missing)
            background = if (isReady) rounded(Colors.AMBER, dp(14)) else outlined(dp(3), Color.WHITE, dp(14))
        }
        addView(LinearLayout(context).apply {
            background = rounded(0x14FFFFFF, dp(22))
            setPadding(dp(20), dp(18), dp(20), dp(18))
            addView(mark, dp(28), dp(28))
            addView(texts, LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(18) })
        }, spaced(if (childCount == 0) 0 else 12))
    }
}

/** A sketch of a page in Android's settings, with the row to look for. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class SettingsSketch(context: Context, title: Int, row: Int, note: Int, tag: Int) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        background = rounded(0xFFE8EDF1.toInt(), dp(32))
        setPadding(dp(16), dp(24), dp(16), dp(24))
        addView(words(title, 23f, Colors.INK, 500).apply { setPadding(dp(20), 0, dp(20), dp(14)) })
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.WHITE, dp(18)).apply { setStroke(dp(3), Colors.BLUE) }
            setPadding(dp(20), dp(12), dp(16), dp(12))
            addView(LinearLayout(context).apply {
                orientation = VERTICAL
                addView(words(row, 18f, Colors.INK, 500))
                addView(words(note, 16f, Colors.QUIET_INK))
            }, LayoutParams(0, WRAP_CONTENT, 1f))
            addView(words(tag, 15f, Color.WHITE, 600).apply {
                background = rounded(Colors.BLUE, dp(16))
                setPadding(dp(14), dp(6), dp(14), dp(6))
            }, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(12) })
        })
    }
}

private fun View.spaced(top: Int) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) }
