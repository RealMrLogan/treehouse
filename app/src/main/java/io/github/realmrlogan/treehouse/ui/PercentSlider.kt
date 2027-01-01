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
import android.widget.SeekBar
import io.github.realmrlogan.treehouse.R
import kotlin.math.roundToInt

/** [fill] is the part of the track that counts, [track] the rest of it. */
class ControlColors(val text: Int, val fill: Int, val track: Int) {
    companion object {
        /** For the cards on the admin pages. */
        val ADMIN = ControlColors(Colors.INK, Colors.BLUE, 0xFFCFD8DF.toInt())
    }
}

/** A title, a value in percent and its slider. [set] runs on every move, and again with isFinal when the finger lifts. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class PercentSlider(
    context: Context,
    title: Int,
    least: Int,
    start: Int,
    colors: ControlColors,
    private val set: (percent: Int, isFinal: Boolean) -> Unit,
) : LinearLayout(context) {
    private val number = words("", if (isPhone) 26f else 32f, colors.text, 600)
    private val bar = SeekBar(context)

    /** True while a finger is on the slider. */
    private var isHeld = false

    init {
        orientation = VERTICAL
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(words(title, if (isPhone) 20f else 25f, colors.text, 600), LayoutParams(0, WRAP_CONTENT, 1f))
            addView(number)
        })
        bar.apply {
            min = least / STEP
            max = 100 / STEP
            contentDescription = context.getString(title)
            progressDrawable = track(colors)
            thumb = rounded(Color.WHITE, dp(20)).apply {
                setStroke(dp(6), colors.fill)
                setSize(dp(40), dp(40))
            }
            maxHeight = dp(16)
            minHeight = dp(16)
            splitTrack = false
            setPadding(dp(20), dp(12), dp(20), dp(12))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, position: Int, fromUser: Boolean) {
                    showNumber()
                    if (fromUser) set(position * STEP, false)
                }

                override fun onStartTrackingTouch(bar: SeekBar) {
                    isHeld = true
                }

                override fun onStopTrackingTouch(bar: SeekBar) {
                    isHeld = false
                    set(bar.progress * STEP, true)
                }
            })
        }
        addView(bar, MATCH_PARENT, dp(72))
        show(start)
    }

    /** Moves the slider to [percent], unless a finger is on it. */
    fun show(percent: Int) {
        if (isHeld) return
        bar.progress = (percent.toFloat() / STEP).roundToInt()
        showNumber()
    }

    private fun showNumber() {
        number.text = context.getString(R.string.percent, bar.progress * STEP)
    }

    private fun track(colors: ControlColors) = LayerDrawable(
        arrayOf(
            rounded(colors.track, dp(8)),
            ClipDrawable(rounded(colors.fill, dp(8)), Gravity.START, ClipDrawable.HORIZONTAL),
        ),
    ).apply {
        setId(0, android.R.id.background)
        setId(1, android.R.id.progress)
    }

    private companion object {
        const val STEP = 5
    }
}
