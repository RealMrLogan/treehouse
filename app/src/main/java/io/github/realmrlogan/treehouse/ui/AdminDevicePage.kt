package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.realmrlogan.treehouse.R

/** The Wi-Fi, the PIN, the updates and the ways out. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class AdminDevicePage(context: Context, version: String, private val actions: Actions) : ScrollView(context) {
    interface Actions {
        fun openWifi()
        fun changePin()

        /** Changes the text of [button] to the result. */
        fun update(button: Button)
        fun exit()
        fun stopLocking()
    }

    init {
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            padAdminPage()
            addView(adminHeading(R.string.admin_device, null))
            addView(
                box(
                    row(R.string.wifi, R.string.wifi_note, R.string.wifi_open) { actions.openWifi() },
                    row(R.string.admin_pin, R.string.admin_pin_note, R.string.admin_pin_change) { actions.changePin() },
                    row(R.string.admin_update, R.string.admin_update_note, R.string.admin_update_check) { actions.update(it) },
                ),
                spaced(),
            )
            addView(
                box(
                    row(R.string.admin_launcher, R.string.admin_launcher_note, R.string.admin_exit) { actions.exit() },
                    row(R.string.admin_remove, R.string.admin_remove_note, R.string.admin_stop, Colors.DANGER) { actions.stopLocking() },
                ),
                spaced(),
            )
            addView(words(context.getString(R.string.version, version), 15f, Colors.QUIET_INK), spaced())
        })
    }

    private fun spaced() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(20) }

    /** An upright phone has no room for the buttons beside the texts. */
    private val isStacked get() = isPhone && !isWide

    private fun box(vararg rows: View) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(Color.WHITE, dp(24))
        setPadding(dp(if (isPhone) 18 else 26), dp(6), dp(if (isPhone) 18 else 26), dp(6))
        rows.forEachIndexed { i, row ->
            if (i > 0) addView(View(context).apply { setBackgroundColor(Colors.LINE) }, MATCH_PARENT, dp(2))
            addView(row)
        }
    }

    private fun row(title: Int, note: Int, action: Int, color: Int = Colors.BLUE, act: (Button) -> Unit) =
        LinearLayout(context).apply {
            orientation = if (isStacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(16), 0, dp(16))
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(words(title, if (isPhone) 18f else 21f, Colors.INK, 600))
                addView(words(note, if (isPhone) 16f else 17f, Colors.QUIET_INK))
            }
            lateinit var button: Button
            button = pill(context.getString(action), if (isPhone) 17f else 19f, color, outlined(dp(2), color, dp(18))) { act(button) }
            button.minWidth = dp(176)
            if (isStacked) {
                addView(texts)
                addView(button, LinearLayout.LayoutParams(MATCH_PARENT, dp(52)).apply { topMargin = dp(12) })
            } else {
                addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(button, LinearLayout.LayoutParams(WRAP_CONTENT, dp(56)).apply { marginStart = dp(20) })
            }
        }
}
