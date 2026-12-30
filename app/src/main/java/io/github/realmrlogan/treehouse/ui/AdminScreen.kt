package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.LinearLayout
import io.github.realmrlogan.treehouse.R

enum class AdminTab(val title: Int) {
    APPS(R.string.admin_apps),
    SOUND_AND_SCREEN(R.string.admin_sound),
    DEVICE(R.string.admin_device),
}

/** The frame of the admin settings: the tabs, the way back to user mode, and the page of the open tab. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class AdminScreen(context: Context, tab: AdminTab, page: View, open: (AdminTab) -> Unit, leave: () -> Unit) :
    LinearLayout(context) {

    // A phone on its side has no height to spare for tabs above the page.
    private val hasSideMenu = if (isPhone) isWide else resources.configuration.screenWidthDp >= 720
    private val textSize = if (isPhone) 16f else 20f
    private val menu = LinearLayout(context)

    init {
        orientation = if (hasSideMenu) HORIZONTAL else VERTICAL
        setBackgroundColor(Colors.BACKGROUND)
        // Otherwise the search takes the focus and opens the keyboard.
        isFocusableInTouchMode = true
        val tabs = AdminTab.entries.map { tabButton(it, isOpen = it == tab) { open(it) } }
        val back = pill(context.getString(R.string.admin_back), textSize, Colors.ON_ACCENT, rounded(Colors.AMBER, dp(28)), leave)
        val title = words(if (hasSideMenu) R.string.app_name else R.string.admin, if (isPhone) 26f else 32f, Color.WHITE, 600)
        val paper = LinearLayout(context).apply {
            orientation = VERTICAL
            setBackgroundColor(Colors.PAPER)
            addView(page, LayoutParams(MATCH_PARENT, 0, 1f))
        }
        menu.orientation = VERTICAL
        if (hasSideMenu) {
            val side = dp(if (isPhone) 12 else 20)
            menu.setPadding(side, dp(if (isPhone) 14 else 36), side, dp(if (isPhone) 14 else 28))
            menu.addView(title.apply { setPadding(side, 0, 0, dp(if (isPhone) 8 else 20)) })
            tabs.forEach { menu.addView(it, LayoutParams(MATCH_PARENT, dp(if (isPhone) 48 else 60)).apply { bottomMargin = dp(if (isPhone) 2 else 8) }) }
            menu.addView(View(context), LayoutParams(0, 0, 1f))
            if (isPhone) back.setPadding(0, 0, 0, 0)
            menu.addView(back, MATCH_PARENT, dp(if (isPhone) 50 else 64))
            addView(menu, dp(if (isPhone) 196 else 272), MATCH_PARENT)
            addView(paper, LayoutParams(0, MATCH_PARENT, 1f))
        } else {
            menu.setPadding(dp(14), dp(12), dp(14), dp(12))
            menu.addView(title.apply { setPadding(dp(6), 0, 0, dp(8)) })
            menu.addView(LinearLayout(context).apply { tabs.forEach { addView(it, WRAP_CONTENT, dp(48)) } })
            addView(menu, MATCH_PARENT, WRAP_CONTENT)
            addView(paper, LayoutParams(MATCH_PARENT, 0, 1f))
            paper.addView(back, LayoutParams(MATCH_PARENT, dp(54)).apply { setMargins(dp(16), dp(8), dp(16), dp(16)) })
        }
    }

    private fun tabButton(tab: AdminTab, isOpen: Boolean, open: () -> Unit): View {
        val color = if (isOpen) Color.WHITE else Color.TRANSPARENT
        val textColor = if (isOpen) Colors.INK else Color.WHITE
        return pill(context.getString(tab.title), textSize, textColor, rounded(color, dp(if (hasSideMenu) 18 else 24)), open).apply {
            isSelected = isOpen
            if (hasSideMenu) gravity = Gravity.CENTER_VERTICAL or Gravity.START
            dp(if (hasSideMenu && !isPhone) 20 else 14).let { setPadding(it, 0, it, 0) }
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val types = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
        insets.getInsets(types).run { setPadding(left, top, right, bottom) }
        return insets
    }
}

/** The title of an admin page, with a line on what it is for. */
fun View.adminHeading(title: Int, note: Int?) = LinearLayout(context).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(0, 0, 0, dp(if (isPhone) 0 else 20))
    // The phone's tabs already say it.
    if (!isPhone) {
        addView(words(title, 38f, Colors.INK, 600).apply { isAccessibilityHeading = true })
        note?.let { addView(words(it, 19f, Colors.QUIET_INK)) }
    }
}

/** The space around an admin page. */
fun View.padAdminPage() = if (isPhone) setPadding(dp(16), dp(12), dp(16), 0) else setPadding(dp(40), dp(32), dp(40), 0)
