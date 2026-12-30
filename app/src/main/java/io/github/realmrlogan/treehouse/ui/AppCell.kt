package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.realmrlogan.treehouse.rules.IconShape

/** Something on the home screen that a tap opens. */
class HomeItem(val id: String, val name: String, val icon: Bitmap)

/** An item in the grid or, without a visible name, in the dock. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class AppCell(context: Context, val item: HomeItem, private val iconSize: Int, shape: IconShape) : LinearLayout(context) {
    private val icon = ImageView(context).apply {
        setImageBitmap(item.icon)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val outline = Outline(shape, dp(3).toFloat())

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        contentDescription = item.name
        addView(icon, iconSize, iconSize)
    }

    fun showName(style: TextView.() -> Unit) {
        val name = TextView(context).apply {
            text = item.name
            setTextColor(Color.WHITE)
            // The name may lie on a bright part of the wallpaper.
            setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), Colors.SHADE)
            gravity = Gravity.CENTER
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            style()
        }
        addView(name, LayoutParams(MATCH_PARENT, 0, 1f))
    }

    /** An empty outline marks where a dragged item would land. */
    var isGap = false
        set(value) {
            field = value
            if (value) icon.setImageDrawable(outline) else icon.setImageBitmap(item.icon)
            getChildAt(1)?.alpha = if (value) 0f else 1f
        }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        val scale = if (pressed) .93f else 1f
        icon.animate().scaleX(scale).scaleY(scale).setDuration(90)
    }

    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

    private class Outline(private val shape: IconShape, line: Float) : Drawable() {
        private val dashes = smooth().apply {
            color = 0xB3FFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = line
            pathEffect = DashPathEffect(floatArrayOf(line * 3, line * 2), 0f)
        }

        override fun draw(canvas: Canvas) {
            canvas.save()
            canvas.translate(dashes.strokeWidth / 2, dashes.strokeWidth / 2)
            canvas.drawPath(shape.outline(bounds.width() - dashes.strokeWidth), dashes)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            dashes.alpha = alpha
        }

        override fun setColorFilter(filter: ColorFilter?) {
            dashes.colorFilter = filter
        }

        @Deprecated("Android no longer uses it, but still requires it.")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
