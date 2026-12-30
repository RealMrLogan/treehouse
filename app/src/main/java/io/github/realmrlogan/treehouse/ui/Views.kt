package io.github.realmrlogan.treehouse.ui

import android.content.Context
import android.content.res.Resources
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.Font

fun Resources.dp(value: Int) = (value * displayMetrics.density).toInt()

fun View.dp(value: Int) = resources.dp(value)

/** Android's own border between a phone and a tablet. */
val Resources.isPhone get() = configuration.smallestScreenWidthDp < 600

val View.isPhone get() = resources.isPhone

fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radius.toFloat()
}

fun Context.typeface(font: Font, weight: Int): Typeface {
    val family = when (font) {
        Font.CLEAN -> R.font.outfit
        Font.ROUND -> R.font.fredoka
        Font.PIXEL -> R.font.pixelify_sans
        Font.CODE -> R.font.space_mono
        Font.TALL -> R.font.barlow_condensed
    }
    return Typeface.create(resources.getFont(family), weight, false)
}

fun smooth() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

object Colors {
    const val BACKGROUND = 0xFF0E1A26.toInt()
    const val PANEL = 0xFF172635.toInt()
    const val CONTROL = 0xFF22313F.toInt()
    const val CHOSEN_TAB = 0xFF3A5068.toInt()
    const val QUIET_BUTTON = 0xFF2B4155.toInt()
    const val QUIET_TEXT = 0xFFC3D0DC.toInt()

    /** Behind text on a wallpaper. */
    const val SHADE = 0x9E080E1A.toInt()
    const val ON_ACCENT = 0xFF1B1204.toInt()
}
