package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.device.SoundAndScreen

/** The loudest volume that users can choose, and the brightness. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class AdminSoundPage(context: Context, volume: Int, setVolume: (Int) -> Unit, screen: SoundAndScreen) : ScrollView(context) {
    init {
        val loudest = PercentSlider(context, R.string.admin_volume, least = 0, volume, ControlColors.ADMIN) { percent, isFinal ->
            if (isFinal) setVolume(percent)
        }
        val brightness = BrightnessControls(context, R.string.admin_brightness, screen, ControlColors.ADMIN)
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            padAdminPage()
            addView(adminHeading(R.string.admin_sound, null))
            addView(card(loudest, R.string.admin_volume_note), spaced())
            addView(card(brightness, R.string.admin_brightness_note), spaced())
        })
    }

    private fun spaced() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(20) }

    private fun card(control: View, note: Int) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(Color.WHITE, dp(24))
        val side = dp(if (isPhone) 20 else 32)
        setPadding(side, dp(24), side, dp(24))
        addView(control, MATCH_PARENT, WRAP_CONTENT)
        addView(words(note, if (isPhone) 16f else 18f, Colors.QUIET_INK))
    }
}
