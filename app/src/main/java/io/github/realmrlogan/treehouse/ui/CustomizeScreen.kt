package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.Font
import io.github.realmrlogan.treehouse.rules.Look

/** Where a user changes the look of the home screen and sees it change. Every pick counts at once. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class CustomizeScreen(
    context: Context,
    private var look: Look,
    private val wallpaper: Wallpaper,
    done: () -> Unit,
    private val changed: (Look) -> Unit,
) : LinearLayout(context) {
    private val isWide = resources.configuration.run { screenWidthDp > screenHeightDp }
    private val tabs = lookTabs(isPhone, context::getString)
    private val textSize = if (isPhone) 15f else 18f
    private val space = dp(if (isPhone) 16 else 28)

    val preview = HomePreview(context)
    private val doneButton = button(R.string.done, 600, done).apply {
        setTextColor(Colors.ON_ACCENT)
        setPadding(dp(24), 0, dp(24), 0)
    }
    private val tabButtons = tabs.map { tab ->
        button(tab.title, 500) { open(tab) }.apply {
            setPadding(dp(if (isPhone) 12 else 14), 0, dp(if (isPhone) 12 else 14), 0)
        }
    }
    private val options = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(0, 0, 0, dp(24))
    }
    private val optionViews = mutableListOf<LookOptionView>()
    private val scroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        addView(options)
    }
    private val panel = LinearLayout(context).apply {
        orientation = VERTICAL
        background = GradientDrawable().apply {
            setColor(Colors.PANEL)
            val round = dp(28).toFloat()
            if (!isWide) cornerRadii = floatArrayOf(round, round, round, round, 0f, 0f, 0f, 0f)
        }
        // Taps between the options stay here.
        isClickable = true
    }

    init {
        orientation = if (isWide) HORIZONTAL else VERTICAL
        setBackgroundColor(Colors.BACKGROUND)
        val margin = dp(if (isPhone) 14 else 28)
        addView(preview, side(1f).apply { setMargins(margin, margin, margin, margin) })
        addView(panel, if (isWide && !isPhone) LayoutParams(dp(456), MATCH_PARENT) else side(1.1f))

        panel.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(text(R.string.customize, if (isPhone) 24f else 32f, 600), LayoutParams(0, WRAP_CONTENT, 1f))
            addView(doneButton, WRAP_CONTENT, dp(48))
        })
        panel.addView(LinearLayout(context).apply {
            setPadding(0, dp(if (isPhone) 8 else 18), 0, dp(if (isPhone) 12 else 18))
            tabButtons.forEachIndexed { i, tab ->
                if (i > 0) addView(View(context), LayoutParams(0, 1, 1f))
                addView(tab, WRAP_CONTENT, dp(48))
            }
        })
        panel.addView(scroll, LayoutParams(MATCH_PARENT, 0, 1f))
        pad(0, 0)
        open(tabs.first())
    }

    private fun side(weight: Float) = if (isWide) LayoutParams(0, MATCH_PARENT, weight) else LayoutParams(MATCH_PARENT, 0, weight)

    private fun pad(right: Int, bottom: Int) =
        panel.setPadding(space, dp(if (isPhone) 16 else 24), space + right, bottom)

    /** The panel's color reaches behind the system's bars, but its buttons do not. */
    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        setPadding(bars.left, bars.top, 0, 0)
        pad(bars.right, bars.bottom)
        return insets
    }

    private fun open(tab: LookTab) {
        tabs.zip(tabButtons).forEach { (other, button) ->
            button.isSelected = other === tab
            button.background = rounded(if (other === tab) Colors.CHOSEN_TAB else Color.TRANSPARENT, dp(24))
        }
        options.removeAllViews()
        optionViews.clear()
        tab.sections.forEachIndexed { i, section -> options.addView(sectionView(section, isFirst = i == 0)) }
        scroll.scrollTo(0, 0)
        refresh()
    }

    private fun sectionView(section: LookSection, isFirst: Boolean) = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(0, dp(if (isFirst) 0 else if (isPhone) 16 else 24), 0, 0)
        addView(text(section.title, textSize, 600).apply {
            setTextColor(Colors.QUIET_TEXT)
            isAccessibilityHeading = true
        })
        section.options.chunked(section.perRow).forEach { row ->
            addView(LinearLayout(context).apply {
                setPadding(0, dp(10), 0, 0)
                for (column in 0 until section.perRow) {
                    val cell = row.getOrNull(column)?.let { option ->
                        LookOptionView(context, option, wallpaper) { pick(option) }.also(optionViews::add)
                    } ?: View(context)
                    addView(cell, LayoutParams(0, WRAP_CONTENT, 1f).apply { if (column > 0) marginStart = dp(10) })
                }
            })
        }
    }

    private fun pick(option: LookOption) {
        if (option.isOn(look)) return
        look = option.pick(look)
        refresh()
        changed(look)
    }

    private fun refresh() {
        doneButton.background = rounded(look.accent.color, dp(24))
        optionViews.forEach { it.show(look) }
    }

    private fun text(value: Int, size: Float, weight: Int) = TextView(context).apply {
        setText(value)
        textSize = size
        setTextColor(Color.WHITE)
        typeface = context.typeface(Font.CLEAN, weight)
    }

    private fun button(label: Int, weight: Int, action: () -> Unit) = Button(context).apply {
        setText(label)
        isAllCaps = false
        stateListAnimator = null
        minWidth = 0
        minimumWidth = 0
        textSize = if (isPhone) 15f else 18f
        setTextColor(Color.WHITE)
        typeface = context.typeface(Font.CLEAN, weight)
        setOnClickListener { action() }
    }
}
