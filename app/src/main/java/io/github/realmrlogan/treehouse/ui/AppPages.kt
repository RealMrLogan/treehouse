package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.OverScroller
import kotlin.math.abs

/** The app grid, in pages that a swipe turns. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class AppPages(
    context: Context,
    private val columns: Int,
    private val cellHeight: Int,
    private val rowGap: Int,
    private val margin: Int,
    private val fromBottom: Boolean,
    private val turned: (page: Int, pages: Int) -> Unit,
) : ViewGroup(context) {
    private val scroller = OverScroller(context)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val fling = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 4
    private var velocity: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var downScroll = 0
    private var grid = PageGrid(0, columns, 1)

    /** Known cells stay attached, so that they can glide to their new places. */
    var cells = emptyList<View>()
        set(value) {
            (field - value.toSet()).forEach(::removeView)
            (value - field.toSet()).forEach { addView(it) }
            field = value
            requestLayout()
        }

    var page = 0
        private set

    private val cellWidth get() = (width - 2 * margin) / columns
    private val gridTop: Int
        get() {
            val used = (grid.usedRows * (cellHeight + rowGap) - rowGap).coerceAtLeast(0)
            return ((height - used) / if (fromBottom) 1 else 2).coerceAtLeast(0)
        }

    /** The place in the whole grid that is nearest to this point on the current page. */
    fun indexAt(x: Float, y: Float) = grid.index(
        PageGrid.Cell(
            page,
            row = Math.floorDiv((y - gridTop).toInt(), cellHeight + rowGap),
            column = Math.floorDiv((x - margin).toInt(), cellWidth.coerceAtLeast(1)),
        ),
    )

    fun turnTo(target: Int) {
        val next = target.coerceIn(0, grid.pages - 1)
        val changed = next != page
        page = next
        scroller.startScroll(scrollX, 0, page * width - scrollX, 0, 280)
        postInvalidateOnAnimation()
        if (changed) turned(page, grid.pages)
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val cell = MeasureSpec.makeMeasureSpec((width - 2 * margin) / columns, MeasureSpec.EXACTLY)
        cells.forEach { it.measure(cell, MeasureSpec.makeMeasureSpec(cellHeight, MeasureSpec.EXACTLY)) }
        setMeasuredDimension(width, MeasureSpec.getSize(heightSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val pages = grid.pages
        grid = gridFor(height)
        cells.forEachIndexed { i, cell -> place(cell, grid.cell(i)) }
        page = page.coerceIn(0, grid.pages - 1)
        if (changed || pages != grid.pages) {
            scroller.abortAnimation()
            scrollTo(page * width, 0)
            // The dots cannot change their size in the middle of a layout.
            post { turned(page, grid.pages) }
        }
    }

    private fun gridFor(height: Int) = PageGrid(cells.size, columns, PageGrid.rowsIn(height, cellHeight, rowGap))

    private fun place(cell: View, at: PageGrid.Cell) {
        val left = at.page * width + margin + at.column * cellWidth
        val top = gridTop + at.row * (cellHeight + rowGap)
        val moved = cell.isLaidOut && (cell.left != left || cell.top != top)
        if (moved) {
            cell.translationX += (cell.left - left).toFloat()
            cell.translationY += (cell.top - top).toFloat()
            cell.animate().translationX(0f).translationY(0f).setDuration(160)
        }
        cell.layout(left, top, left + cellWidth, top + cellHeight)
    }

    override fun computeScroll() {
        if (!scroller.computeScrollOffset()) return
        scrollTo(scroller.currX, 0)
        postInvalidateOnAnimation()
    }

    override fun shouldDelayChildPressedState() = true

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> begin(event)
            MotionEvent.ACTION_MOVE -> {
                val across = abs(event.x - downX)
                return grid.pages > 1 && across > slop && across > abs(event.y - downY)
            }
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility") // A tap between the apps does nothing.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        velocity?.addMovement(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (velocity == null) begin(event)
            MotionEvent.ACTION_MOVE -> if (grid.pages > 1) {
                val last = (grid.pages - 1) * width
                scrollTo((downScroll + (downX - event.x).toInt()).coerceIn(-width / 6, last + width / 6), 0)
            }
            MotionEvent.ACTION_UP -> finish(event.x)
            MotionEvent.ACTION_CANCEL -> finish(downX)
        }
        return true
    }

    private fun begin(event: MotionEvent) {
        scroller.forceFinished(true)
        velocity?.recycle()
        velocity = VelocityTracker.obtain().apply { addMovement(event) }
        downX = event.x
        downY = event.y
        downScroll = scrollX
    }

    private fun finish(x: Float) {
        val speed = velocity?.run {
            computeCurrentVelocity(1000)
            xVelocity
        } ?: 0f
        velocity?.recycle()
        velocity = null
        val moved = downX - x
        val far = abs(moved) > width / 3 || abs(speed) > fling && abs(moved) > slop
        turnTo(if (far) page + if (moved > 0) 1 else -1 else page)
    }

    /** A keyboard or a screen reader can reach an app on another page. */
    override fun requestChildFocus(child: View, focused: View) {
        super.requestChildFocus(child, focused)
        turnTo(grid.cell(cells.indexOf(child)).page)
    }
}

/** Shows which page is in front. */
class PageDots(context: Context) : View(context) {
    private val paint = smooth().apply { color = Color.WHITE }
    private var page = 0
    private var pages = 1

    fun show(page: Int, pages: Int) {
        this.page = page
        this.pages = pages
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (pages < 2) return
        val step = dp(18)
        for (i in 0 until pages) {
            paint.alpha = if (i == page) 255 else 100
            canvas.drawCircle(width / 2f + (i - (pages - 1) / 2f) * step, height / 2f, dp(4).toFloat(), paint)
        }
    }
}
