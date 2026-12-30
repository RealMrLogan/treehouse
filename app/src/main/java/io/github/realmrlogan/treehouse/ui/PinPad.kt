package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.PinGate

/** A number pad of its own, so that no keyboard app has to be allowed in user mode. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class PinPad(
    activity: Activity,
    private val prompt: String,
    private val waitLeft: () -> Long,
    cancel: (() -> Unit)?,
    private val entered: (PinPad, String) -> Unit,
) : LinearLayout(activity) {
    private var pin = ""
    private var busy = false
    private val message = TextView(context).apply {
        textSize = 24f
        gravity = Gravity.CENTER
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val dots = TextView(context).apply {
        textSize = 32f
        gravity = Gravity.CENTER
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val keys = GridLayout(context).apply { columnCount = 3 }
    private val tick = Runnable { refresh() }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        // The default width would shrink all of these to the width of the Cancel button.
        listOf(message, dots, keys).forEach { addView(it, WRAP_CONTENT, WRAP_CONTENT) }
        ('1'..'9').forEach(::digit)
        key(context.getString(R.string.delete)) { pin = pin.dropLast(1) }
        digit('0')
        key(context.getString(R.string.ok)) {
            if (PinGate.isValid(pin)) {
                busy = true
                entered(this, pin)
            }
        }
        if (cancel != null) {
            addView(Button(context).apply {
                setText(R.string.cancel)
                setOnClickListener { cancel() }
            }, WRAP_CONTENT, WRAP_CONTENT)
        }
        message.text = prompt
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refresh()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(tick)
    }

    fun reject(reason: String) {
        pin = ""
        busy = false
        message.text = reason
        refresh()
    }

    private fun digit(value: Char) = key(value.toString()) {
        if (pin.length < PinGate.MAX_LENGTH) pin += value
    }

    private fun key(label: String, press: () -> Unit) = keys.addView(Button(context).apply {
        text = label
        textSize = 22f
        setOnClickListener {
            press()
            refresh()
        }
    }, dp(112), dp(72))

    private fun refresh() {
        removeCallbacks(tick)
        val wait = waitLeft()
        val waiting = wait > 0 && !busy
        if (waiting) {
            val seconds = (wait + 999) / 1000
            message.text = context.getString(R.string.pin_wait, "%d:%02d".format(seconds / 60, seconds % 60))
            postDelayed(tick, 500)
        } else if (!keys.isEnabled && !busy) {
            message.text = prompt
        }
        keys.isEnabled = !waiting
        for (i in 0 until keys.childCount) keys.getChildAt(i).isEnabled = !waiting && !busy
        dots.text = "●".repeat(pin.length)
    }
}
