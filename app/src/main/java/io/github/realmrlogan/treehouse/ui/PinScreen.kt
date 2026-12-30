package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.Accent
import io.github.realmrlogan.treehouse.rules.Font
import io.github.realmrlogan.treehouse.rules.Mood
import io.github.realmrlogan.treehouse.rules.PinGate
import io.github.realmrlogan.treehouse.rules.Scene

/** Asks for a PIN with a pad of its own, so that no keyboard app has to be allowed in user mode. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class PinScreen(
    context: Context,
    private val title: Int,
    private val note: Int,
    private val wallpaper: Wallpaper,
    private val waitLeft: () -> Long,
    cancel: (() -> Unit)?,
    private val entered: (PinScreen, String) -> Unit,
) : FrameLayout(context) {
    private var pin = ""
    private var isChecking = false
    private var isWaiting = false

    private val config = resources.configuration
    private val isShort = config.screenHeightDp < 600 && config.screenWidthDp > config.screenHeightDp
    private val keySize = dp(
        if (isShort) ((config.screenHeightDp - 40) / 4 - 12).coerceAtMost(96)
        else minOf(96, (config.screenHeightDp - 330) / 4 - 16, (config.screenWidthDp - 96) / 3),
    )

    private val heading = words(title, if (isPhone) 32f else 40f, Color.WHITE, 500).apply {
        gravity = Gravity.CENTER
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val explanation = words(note, if (isPhone) 18f else 21f, 0xFFD5DEE8.toInt()).apply {
        gravity = Gravity.CENTER
        setPadding(0, dp(6), 0, 0)
    }
    private val dots = LinearLayout(context).apply {
        gravity = Gravity.CENTER
        minimumHeight = dp(18)
    }
    private val keys = GridLayout(context).apply { columnCount = 3 }
    private val tick = Runnable { refresh() }
    private val ok = key(context.getString(R.string.ok)) {
        isChecking = true
        entered(this, pin)
    }

    init {
        ('1'..'9').forEach(::digit)
        place(ImageButton(context).apply {
            setImageResource(R.drawable.delete)
            contentDescription = context.getString(R.string.delete)
            setOnClickListener {
                pin = pin.dropLast(1)
                refresh()
            }
        })
        digit('0')
        place(ok)

        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(heading, MATCH_PARENT, WRAP_CONTENT)
            addView(explanation, MATCH_PARENT, WRAP_CONTENT)
            addView(dots, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(24) })
        }
        val leave = cancel?.let { pill(context.getString(R.string.cancel), 20f, Color.WHITE, rounded(Colors.GLASS, dp(26)), it) }
        val pad = LinearLayout(context).apply {
            orientation = if (isShort) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(12))
            if (isShort) {
                leave?.let { texts.addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, dp(52)).apply { topMargin = dp(24) }) }
                addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(keys, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(24) })
            } else {
                addView(texts, MATCH_PARENT, WRAP_CONTENT)
                addView(keys, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { setMargins(0, dp(20), 0, dp(20)) })
                leave?.let { addView(it, WRAP_CONTENT, dp(52)) }
            }
        }
        // Darkens the wallpaper.
        pad.setBackgroundColor(0xCC080E1A.toInt())
        addView(pad, MATCH_PARENT, MATCH_PARENT)
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        background = BitmapDrawable(resources, wallpaper.get(Scene.WAVES, Mood.DUSK, Accent.AMBER, width, height))
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        getChildAt(0).setPadding(dp(20) + bars.left, dp(12) + bars.top, dp(20) + bars.right, dp(12) + bars.bottom)
        return insets
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refresh()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(tick)
    }

    /** The PIN was wrong: clears it and asks again. */
    fun reject() {
        pin = ""
        isChecking = false
        heading.setText(R.string.pin_wrong)
        explanation.setText(R.string.pin_wrong_note)
        refresh()
    }

    private fun digit(value: Char) = place(key(value.toString()) {
        if (pin.length < PinGate.MAX_LENGTH) pin += value
        refresh()
    })

    private fun key(label: String, press: () -> Unit) =
        pill(label, if (label.length > 1) 26f else 36f, Color.WHITE, rounded(Colors.GLASS, keySize / 2), press).apply {
            if (label.length == 1) typeface = context.typeface(Font.CLEAN, 400)
            setPadding(0, 0, 0, 0)
        }

    private fun place(key: View) = keys.addView(key, GridLayout.LayoutParams().apply {
        width = keySize
        height = keySize
        // Otherwise the texts are lined up instead of the circles.
        rowSpec = GridLayout.spec(GridLayout.UNDEFINED, GridLayout.TOP)
        val across = dp(if (isShort) 8 else 14)
        val down = dp(if (isShort) 4 else 8)
        setMargins(across, down, across, down)
        key.background = rounded(Colors.GLASS, keySize / 2)
    })

    private fun refresh() {
        removeCallbacks(tick)
        val wait = waitLeft()
        val mustWait = wait > 0 && !isChecking
        if (mustWait) {
            val seconds = (wait + 999) / 1000
            heading.text = context.getString(R.string.pin_wait, "%d:%02d".format(seconds / 60, seconds % 60))
            explanation.setText(R.string.pin_wait_note)
            postDelayed(tick, 500)
        } else if (isWaiting) {
            heading.setText(title)
            explanation.setText(note)
        }
        isWaiting = mustWait
        val enabled = !mustWait && !isChecking
        for (i in 0 until keys.childCount) keys.getChildAt(i).run {
            isEnabled = enabled
            alpha = if (enabled) 1f else .5f
        }
        val ready = enabled && PinGate.isValid(pin)
        ok.isEnabled = ready
        ok.background = rounded(if (ready) Colors.AMBER else 0x12FFFFFF, keySize / 2)
        ok.setTextColor(if (ready) Colors.ON_ACCENT else 0xFFA9B8C6.toInt())
        showDots()
    }

    private fun showDots() {
        dots.removeAllViews()
        repeat(maxOf(PinGate.MIN_LENGTH, pin.length)) { i ->
            val dot = if (i < pin.length) rounded(Color.WHITE, dp(9)) else outlined(dp(2), Color.WHITE, dp(9))
            dots.addView(View(context).apply { background = dot }, LinearLayout.LayoutParams(dp(18), dp(18)).apply {
                setMargins(dp(8), 0, dp(8), 0)
            })
        }
        dots.visibility = if (isWaiting) INVISIBLE else VISIBLE
        dots.contentDescription = context.getString(R.string.pin_digits, pin.length)
    }
}
