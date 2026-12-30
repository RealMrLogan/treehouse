package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import io.github.realmrlogan.treehouse.R

/** The loudest volume that users can choose, and the brightness. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class AdminSoundPage(context: Context, volume: Slider, brightness: Slider) : ScrollView(context) {
    /** A value in percent. [set] runs on every move, and again with isFinal when the finger lifts. */
    class Slider(val value: Int, val set: (percent: Int, isFinal: Boolean) -> Unit)

    init {
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            padAdminPage()
            addView(adminHeading(R.string.admin_sound, null))
            addView(card(R.string.admin_volume, R.string.admin_volume_note, least = 0, volume), spaced())
            addView(card(R.string.admin_brightness, R.string.admin_brightness_note, least = 5, brightness), spaced())
        })
    }

    private fun spaced() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(20) }

    private fun card(title: Int, note: Int, least: Int, slider: Slider) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(Color.WHITE, dp(24))
        val side = dp(if (isPhone) 20 else 32)
        setPadding(side, dp(24), side, dp(24))
        val start = slider.value / STEP * STEP
        val number = words(percent(start), if (isPhone) 26f else 32f, Colors.INK, 600)
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(words(title, if (isPhone) 20f else 25f, Colors.INK, 600), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(number)
        })
        addView(SeekBar(context).apply {
            min = least / STEP
            max = 100 / STEP
            contentDescription = context.getString(title)
            progressDrawable = track()
            progress = start / STEP
            thumb = rounded(Color.WHITE, dp(20)).apply {
                setStroke(dp(6), Colors.BLUE)
                setSize(dp(40), dp(40))
            }
            maxHeight = dp(16)
            minHeight = dp(16)
            splitTrack = false
            setPadding(dp(20), dp(12), dp(20), dp(12))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, position: Int, fromUser: Boolean) {
                    number.text = percent(position * STEP)
                    if (fromUser) slider.set(position * STEP, false)
                }

                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = slider.set(bar.progress * STEP, true)
            })
        }, MATCH_PARENT, dp(72))
        addView(words(note, if (isPhone) 16f else 18f, Colors.QUIET_INK))
    }

    private fun track() = LayerDrawable(
        arrayOf(
            rounded(0xFFCFD8DF.toInt(), dp(8)),
            ClipDrawable(rounded(Colors.BLUE, dp(8)), Gravity.START, ClipDrawable.HORIZONTAL),
        ),
    ).apply {
        setId(0, android.R.id.background)
        setId(1, android.R.id.progress)
    }

    private fun percent(value: Int) = context.getString(R.string.percent, value)

    private companion object {
        const val STEP = 5
    }
}
