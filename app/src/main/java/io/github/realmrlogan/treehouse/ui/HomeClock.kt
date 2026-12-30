package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextClock
import io.github.realmrlogan.treehouse.rules.ClockPlace
import io.github.realmrlogan.treehouse.rules.ClockStyle
import io.github.realmrlogan.treehouse.rules.Font
import io.github.realmrlogan.treehouse.rules.Look
import java.util.Locale

/** The time in the user's style, above the date. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class HomeClock(context: Context, look: Look, scale: Float) : LinearLayout(context) {

    /** Sizes in dp, on a phone and on anything bigger. [line] is the height of a line as a part of its size. */
    private class Style(val phone: Int, val tablet: Int, val line: Float, val weight: Int)

    init {
        orientation = VERTICAL
        gravity = if (look.clockPlace == ClockPlace.CENTER) Gravity.CENTER_HORIZONTAL else Gravity.START
        val style = when (look.clock) {
            ClockStyle.LIGHT -> Style(88, 150, 1f, 300)
            ClockStyle.BOLD -> Style(88, 150, 1f, 700)
            ClockStyle.STACKED -> Style(92, 132, .9f, 600)
            ClockStyle.SMALL -> Style(44, 64, 1.1f, 500)
        }
        val stacked = look.clock == ClockStyle.STACKED
        val size = (if (isPhone) style.phone else style.tablet) * scale
        text(look.font, style.weight, size, style.line).apply {
            format12Hour = if (stacked) "hh\nmm" else "h:mm"
            format24Hour = if (stacked) "HH\nmm" else "H:mm"
            letterSpacing = -.02f
        }
        val date = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd")
        text(look.font, 400, if (isPhone) 17f else 28f, if (isPhone) 24 / 17f else 36 / 28f).apply {
            format12Hour = date
            format24Hour = date
            setPadding(0, dp(if (isPhone) 4 else 6), 0, 0)
        }
    }

    private fun text(font: Font, weight: Int, size: Float, line: Float) = TextClock(context).also {
        it.setTextColor(Color.WHITE)
        it.typeface = context.typeface(font, weight)
        it.gravity = gravity
        it.includeFontPadding = false
        it.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
        it.setLineHeight(TypedValue.COMPLEX_UNIT_DIP, size * line)
        addView(it)
    }
}
