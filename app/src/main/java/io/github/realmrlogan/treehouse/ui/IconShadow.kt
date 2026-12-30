package io.github.realmrlogan.treehouse.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Point
import android.graphics.RectF
import android.view.View

/** The icon that follows the finger while an item is moved, a little larger than at rest. */
class IconShadow(private val resources: Resources, private val icon: Bitmap, size: Int) : View.DragShadowBuilder() {
    private val large = size * 116 / 100

    override fun onProvideShadowMetrics(size: Point, touch: Point) {
        size.set(large, large)
        // Above the finger, so that it stays visible.
        touch.set(large / 2, large / 2 + resources.dp(16))
    }

    override fun onDrawShadow(canvas: Canvas) =
        canvas.drawBitmap(icon, null, RectF(0f, 0f, large.toFloat(), large.toFloat()), smooth())
}
