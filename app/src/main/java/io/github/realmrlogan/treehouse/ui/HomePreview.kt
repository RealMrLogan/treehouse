package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets

/** The real home screen, laid out for the whole screen and then made small enough to fit. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class HomePreview(context: Context) : ViewGroup(context) {
    private val shape = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) =
            outline.setRoundRect(0, 0, view.width, view.height, dp(40).toFloat())
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    fun show(home: HomeScreen) {
        removeAllViews()
        home.outlineProvider = shape
        home.clipToOutline = true
        addView(home)
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val screen = parent as View
        for (i in 0 until childCount) getChildAt(i).measure(exactly(screen.measuredWidth), exactly(screen.measuredHeight))
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec))
    }

    private fun exactly(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val home = getChildAt(0) ?: return
        val scale = minOf(width.toFloat() / home.measuredWidth, height.toFloat() / home.measuredHeight)
        home.layout(0, 0, home.measuredWidth, home.measuredHeight)
        home.pivotX = 0f
        home.pivotY = 0f
        home.scaleX = scale
        home.scaleY = scale
        home.translationX = (width - home.measuredWidth * scale) / 2
        home.translationY = (height - home.measuredHeight * scale) / 2
    }

    /** It is only a picture: nothing in it opens or moves. */
    override fun onInterceptTouchEvent(event: MotionEvent) = true

    /** The small screen has no system bars of its own. */
    override fun dispatchApplyWindowInsets(insets: WindowInsets) = insets
}
