package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import io.github.realmrlogan.treehouse.rules.Accent
import io.github.realmrlogan.treehouse.rules.Font
import io.github.realmrlogan.treehouse.rules.IconShape
import io.github.realmrlogan.treehouse.rules.Look
import io.github.realmrlogan.treehouse.rules.Mood
import io.github.realmrlogan.treehouse.rules.Scene

/** The button of one option on the Customize screen. A white frame marks the one that is on. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class LookOptionView(
    context: Context,
    private val option: LookOption,
    private val wallpaper: Wallpaper,
    pick: () -> Unit,
) : LinearLayout(context) {
    private val textSize = if (isPhone) 15f else 18f
    private val face: View

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        contentDescription = option.name
        setOnClickListener { pick() }
        when (val kind = option.face) {
            is LookOption.Face.Words -> {
                face = label(textSize).apply {
                    kind.font?.let { typeface = context.typeface(it, 500) }
                    background = rounded(Colors.CONTROL, dp(16))
                }
                addFace(52)
            }
            is LookOption.Face.Shape -> {
                face = ShapeFace(context, kind.shape).apply { background = rounded(Colors.CONTROL, dp(16)) }
                addFace(68)
            }
            is LookOption.Face.ScenePicture -> named(ScenePicture(context, kind.scene, wallpaper), 76).also { face = it }
            is LookOption.Face.MoodColors -> named(MoodFace(context, kind.mood), 48).also { face = it }
            is LookOption.Face.AccentColor -> {
                face = AccentFace(context, kind.accent)
                addView(face, dp(64), dp(64))
                addView(label(textSize - 2))
            }
        }
        if (option.face !is LookOption.Face.AccentColor) face.foreground = frame()
    }

    fun show(look: Look) {
        isSelected = option.isOn(look)
        (face as? Face)?.show(look)
    }

    private fun <T : View> named(view: T, height: Int): T = view.also {
        it.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) =
                outline.setRoundRect(0, 0, view.width, view.height, dp(16).toFloat())
        }
        it.clipToOutline = true
        addView(it, LayoutParams.MATCH_PARENT, dp(height))
        addView(label(textSize - 2).apply { setPadding(0, dp(4), 0, 0) })
    }

    private fun addFace(height: Int) = addView(face, LayoutParams.MATCH_PARENT, dp(height))

    private fun label(size: Float) = TextView(context).apply {
        text = option.name
        textSize = size
        setTextColor(Color.WHITE)
        typeface = context.typeface(Font.CLEAN, 500)
        gravity = Gravity.CENTER
        // Not a "single line", which Android scrolls, together with the frame.
        maxLines = 1
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun frame() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_selected), GradientDrawable().apply {
            setStroke(dp(3), Color.WHITE)
            cornerRadius = dp(16).toFloat()
        })
    }

    override fun getAccessibilityClassName(): CharSequence = RadioButton::class.java.name

    /** A picture of the option that changes with the rest of the look. */
    private abstract class Face(context: Context) : View(context) {
        protected var look = Look()
            private set

        fun show(look: Look) {
            this.look = look
            invalidate()
        }
    }

    private class ScenePicture(context: Context, private val scene: Scene, private val wallpaper: Wallpaper) : Face(context) {
        private var drawnFor: Pair<Mood, Accent>? = null

        override fun onDraw(canvas: Canvas) {
            val now = look.mood to look.accent
            if (drawnFor != now) {
                val window = SceneWindow.closeUp(width, height)
                background = wallpaper.draw(scene, look.mood, look.accent, width, height, window).let {
                    BitmapDrawable(resources, it)
                }
                drawnFor = now
            }
        }
    }

    private class MoodFace(context: Context, private val mood: Mood) : Face(context) {
        private val paint = smooth()

        override fun onDraw(canvas: Canvas) = listOf(0, 2, 3).forEachIndexed { i, band ->
            paint.color = mood.sky[band]
            canvas.drawRect(i * width / 3f, 0f, (i + 1) * width / 3f, height.toFloat(), paint)
        }
    }

    private class AccentFace(context: Context, private val accent: Accent) : Face(context) {
        private val paint = smooth()

        override fun onDraw(canvas: Canvas) {
            val middle = width / 2f
            val circle = { color: Int, radius: Int ->
                paint.color = color
                canvas.drawCircle(middle, middle, dp(radius).toFloat(), paint)
            }
            if (look.accent == accent) {
                circle(Color.WHITE, 31)
                circle(Colors.PANEL, 28)
            }
            circle(accent.color, 24)
        }
    }

    private class ShapeFace(context: Context, private val shape: IconShape) : Face(context) {
        private val paint = smooth()

        override fun onDraw(canvas: Canvas) {
            val size = dp(38).toFloat()
            paint.color = look.accent.color
            // Moves the shape, not the canvas, which the frame is drawn on next.
            val outline = shape.outline(size).apply { offset((width - size) / 2, (height - size) / 2) }
            canvas.drawPath(outline, paint)
        }
    }
}
