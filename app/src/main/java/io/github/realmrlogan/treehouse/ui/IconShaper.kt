package io.github.realmrlogan.treehouse.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.IconShape
import io.github.realmrlogan.treehouse.rules.Look
import io.github.realmrlogan.treehouse.rules.Tone

/** Gives every icon the shape and the colors that the user chose. */
class IconShaper(private val resources: Resources, private val look: Look, private val size: Int) {

    fun app(icon: Drawable) = shaped { canvas ->
        if (icon is AdaptiveIconDrawable) {
            // Android shows the middle 72 of these layers' 108 units, so a quarter of the icon's size sticks out on each side.
            val extra = size / 4
            listOfNotNull(icon.background, icon.foreground).forEach { it.fill(canvas, -extra) }
        } else {
            // An old icon with a shape of its own goes on a plate.
            canvas.drawColor(Color.WHITE)
            icon.fill(canvas, if (icon.fillsItsCorners()) 0 else size / 7)
        }
    }

    fun store() = shaped { canvas ->
        canvas.drawColor(look.accent.color)
        resources.getDrawable(R.drawable.store_bag, null).fill(canvas, 0)
        resources.getDrawable(R.drawable.store_arrow, null).mutate().run {
            setTint(look.accent.color)
            fill(canvas, 0)
        }
    }

    fun customize() = shaped { canvas ->
        canvas.drawColor(PALETTE)
        resources.getDrawable(R.drawable.palette, null).fill(canvas, 0)
    }

    private fun shaped(draw: (Canvas) -> Unit): Bitmap {
        val square = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        draw(Canvas(square))
        val icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = smooth().apply {
            shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            colorFilter = look.tone.filter()
        }
        Canvas(icon).drawPath(look.shape.outline(size.toFloat()), paint)
        return icon
    }

    private fun Drawable.fill(canvas: Canvas, inset: Int) {
        setBounds(inset, inset, size - inset, size - inset)
        draw(canvas)
    }

    private fun Drawable.fillsItsCorners(): Boolean {
        val test = Bitmap.createBitmap(TEST_SIZE, TEST_SIZE, Bitmap.Config.ARGB_8888)
        setBounds(0, 0, TEST_SIZE, TEST_SIZE)
        draw(Canvas(test))
        val edges = listOf(1, TEST_SIZE - 2)
        return edges.all { x -> edges.all { y -> Color.alpha(test.getPixel(x, y)) > 250 } }
    }

    private companion object {
        const val PALETTE = 0xFF3E5C78.toInt()
        const val TEST_SIZE = 48
    }
}

fun IconShape.outline(size: Float) = Path().apply {
    // Every corner has a horizontal and a vertical radius.
    val radii = corners.flatMap { listOf(it * size, it * size) }.toFloatArray()
    addRoundRect(0f, 0f, size, size, radii, Path.Direction.CW)
}

private fun Tone.filter() = when (this) {
    Tone.COLOR -> null
    Tone.GRAY -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    Tone.SOFT -> ColorMatrixColorFilter(ColorMatrix().apply {
        setSaturation(.55f)
        postConcat(ColorMatrix().apply { setScale(1.15f, 1.15f, 1.15f, 1f) })
    })
}
