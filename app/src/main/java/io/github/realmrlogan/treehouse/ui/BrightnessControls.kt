package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import android.widget.Switch
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.device.SoundAndScreen
import io.github.realmrlogan.treehouse.rules.Font

/** The brightness and, on a device that can do it, the switch for auto brightness. They follow what Android changes. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class BrightnessControls(context: Context, title: Int, private val screen: SoundAndScreen, colors: ControlColors) :
    LinearLayout(context) {

    private val slider = PercentSlider(context, title, least = 5, screen.brightness, colors) { percent, _ ->
        screen.brightness = percent
    }
    private val auto = Switch(context).apply {
        setText(R.string.brightness_auto)
        textSize = if (isPhone) 17f else 20f
        setTextColor(colors.text)
        typeface = context.typeface(Font.CLEAN, 500)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val tint = ColorStateList(states, intArrayOf(colors.fill, 0xFF7E8C98.toInt()))
        thumbTintList = tint
        trackTintList = tint
        isChecked = screen.isAutoBrightness
        setOnCheckedChangeListener { _, isOn -> if (isOn != screen.isAutoBrightness) screen.isAutoBrightness = isOn }
    }
    private var watch: AutoCloseable? = null

    init {
        orientation = VERTICAL
        addView(slider)
        if (screen.hasAutoBrightness) addView(auto, MATCH_PARENT, dp(56))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        watch = screen.watchBrightness {
            slider.show(screen.brightness)
            auto.isChecked = screen.isAutoBrightness
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        watch?.close()
    }
}
