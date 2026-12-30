package io.github.realmrlogan.treehouse.ui

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button
import android.widget.TextView
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.Font
import java.util.concurrent.Executor

fun Resources.dp(value: Int) = (value * displayMetrics.density).toInt()

fun View.dp(value: Int) = resources.dp(value)

/** Runs [action] once this view is on the screen. */
fun View.whenShown(action: () -> Unit) = addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
    override fun onViewAttachedToWindow(view: View) {
        removeOnAttachStateChangeListener(this)
        action()
    }

    override fun onViewDetachedFromWindow(view: View) = Unit
})

/** Android's own border between a phone and a tablet. */
val Resources.isPhone get() = configuration.smallestScreenWidthDp < 600

val View.isPhone get() = resources.isPhone

val View.isWide get() = resources.configuration.run { screenWidthDp > screenHeightDp }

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

/** Text in Treehouse's own font. */
fun View.words(value: CharSequence, size: Float, color: Int, weight: Int = 400) = TextView(context).apply {
    text = value
    textSize = size
    setTextColor(color)
    typeface = context.typeface(Font.CLEAN, weight)
}

fun View.words(value: Int, size: Float, color: Int, weight: Int = 400) = words(resources.getText(value), size, color, weight)

/** A button without Android's own shape, capitals and shadow. */
fun View.pill(label: CharSequence, size: Float, color: Int, background: Drawable, action: () -> Unit) = Button(context).apply {
    text = label
    textSize = size
    isAllCaps = false
    stateListAnimator = null
    minWidth = 0
    minimumWidth = 0
    setTextColor(color)
    typeface = context.typeface(Font.CLEAN, 600)
    this.background = background
    setPadding(dp(24), 0, dp(24), 0)
    setOnClickListener { action() }
}

fun outlined(line: Int, color: Int, radius: Int) = rounded(Color.TRANSPARENT, radius).apply { setStroke(line, color) }

object Colors {
    const val BACKGROUND = 0xFF0E1A26.toInt()
    const val PANEL = 0xFF172635.toInt()
    const val CONTROL = 0xFF22313F.toInt()
    const val CHOSEN_TAB = 0xFF3A5068.toInt()
    const val QUIET_BUTTON = 0xFF2B4155.toInt()
    const val QUIET_TEXT = 0xFFC3D0DC.toInt()
    const val AMBER = 0xFFFFB84D.toInt()

    /** On a dark picture or panel. */
    const val GLASS = 0x2EFFFFFF

    // The admin pages are light.
    const val PAPER = 0xFFEEF2F5.toInt()
    const val INK = 0xFF0E1A26.toInt()
    const val QUIET_INK = 0xFF42525F.toInt()
    const val BLUE = 0xFF1C5A78.toInt()
    const val LINE = 0xFFDFE6EB.toInt()
    const val DANGER = 0xFFA5281B.toInt()

    /** Behind text on a wallpaper. */
    const val SHADE = 0x9E080E1A.toInt()
    const val ON_ACCENT = 0xFF1B1204.toInt()
}

/** Runs [read] on this executor, and drops its result if [screen] is gone by then. */
fun <T> Executor.load(screen: View, read: () -> T, show: (T) -> Unit) = execute {
    val result = read()
    screen.context.mainExecutor.execute { if (screen.isAttachedToWindow) show(result) }
}
