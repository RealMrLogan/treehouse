package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ShapeDrawable
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.DockStyle
import io.github.realmrlogan.treehouse.rules.HomeLayout
import io.github.realmrlogan.treehouse.rules.HomeLayout.Area
import io.github.realmrlogan.treehouse.rules.HomeLayout.Spot
import io.github.realmrlogan.treehouse.rules.Look
import io.github.realmrlogan.treehouse.rules.Names

/** What a user sees: the time, the approved apps in pages, and the dock. Holding an app moves it. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class HomeScreen(
    context: Context,
    val look: Look,
    private val wallpaper: Wallpaper,
    private val actions: Actions = NoActions,
) : FrameLayout(context) {

    interface Actions {
        fun open(id: String)
        fun admin()

        /** The controls to show above the home screen. */
        fun brightness(): View?
        fun moved(layout: HomeLayout)
    }

    /** For a picture of the home screen. */
    private object NoActions : Actions {
        override fun open(id: String) = Unit
        override fun admin() = Unit
        override fun brightness() = null
        override fun moved(layout: HomeLayout) = Unit
    }

    private val isShort = isPhone && isWide
    private val iconSize = dp(if (isPhone) look.iconSize.phone else look.iconSize.tablet)
    private val dockIconSize = dp(if (isPhone) 54 else 88)
    /** In pixels. An item can move between the grid and the dock. */
    val largestIcon = maxOf(iconSize, dockIconSize)
    private val gridMargin = dp(if (isPhone) 10 else 40)
    private val nameSpace = if (look.names == Names.HIDE) 0 else dp(if (isPhone) 24 else 38)

    private var items = emptyMap<String, HomeItem>()
    private var layout = HomeLayout(emptyList(), emptyList())

    /** The layout while an item is held, as it would be after letting go. */
    private var preview: HomeLayout? = null
    private var cells = emptyMap<String, AppCell>()

    private val dots = PageDots(context)
    private val pages = AppPages(
        context,
        columns = columns(),
        cellHeight = iconSize + nameSpace,
        rowGap = dp(if (isPhone) 18 else 14),
        margin = gridMargin,
        fromBottom = !isWide,
        turned = dots::show,
    )
    private val empty = TextView(context).apply {
        setText(R.string.home_empty)
        setTextColor(Color.WHITE)
        textSize = if (isPhone) 17f else 22f
        typeface = context.typeface(look.font, 400)
        gravity = Gravity.CENTER
        visibility = GONE
    }
    private val dock = LinearLayout(context).apply {
        gravity = Gravity.CENTER
        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        dividerDrawable = ShapeDrawable().apply {
            intrinsicWidth = dp(if (isPhone) 20 else 26)
            paint.color = Color.TRANSPARENT
        }
        val side = dp(if (isPhone) 16 else 22)
        val top = dp(if (isPhone) 12 else 16)
        setPadding(side, top, side, top)
        background = when (look.dock) {
            DockStyle.PILL -> rounded(Colors.SHADE, dp(if (isPhone) 26 else 40))
            DockStyle.BAR -> rounded(Colors.SHADE, 0)
            DockStyle.CLEAR -> null
        }
        visibility = INVISIBLE
    }
    private val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val status = StatusRow(context, context.typeface(look.font, 500), ::toggleBrightness, actions::admin)

    /** Above everything else, and under a finger that taps beside the controls. */
    private var brightness: View? = null

    init {
        val clock = HomeClock(context, look, if (isShort) .7f else 1f)
        val side = dp(if (isPhone) 24 else 72)
        clock.setPadding(side, dp(if (isShort) 14 else if (isPhone) 78 else 56), side, dp(12))
        content.addView(clock, MATCH_PARENT, WRAP_CONTENT)
        content.addView(FrameLayout(context).apply {
            addView(pages)
            addView(empty, MATCH_PARENT, MATCH_PARENT)
        }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        content.addView(dots, MATCH_PARENT, dp(24))
        val isBar = look.dock == DockStyle.BAR
        content.addView(
            dock,
            LinearLayout.LayoutParams(if (isBar) MATCH_PARENT else WRAP_CONTENT, WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = if (isBar) 0 else dp(if (isPhone) 16 else 24)
            },
        )
        addView(content, MATCH_PARENT, MATCH_PARENT)
        addView(status, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(if (isPhone) 14 else 24)
            marginEnd = dp(if (isPhone) 14 else 32)
        })
    }

    private fun toggleBrightness() {
        if (brightness != null) return closeBrightness()
        val controls = actions.brightness() ?: return
        val panel = FrameLayout(context).apply {
            background = rounded(Colors.PANEL, dp(28))
            val side = dp(if (isPhone) 20 else 28)
            setPadding(side, dp(20), side, dp(16))
            // Taps between the controls stay here.
            isClickable = true
            addView(controls, MATCH_PARENT, WRAP_CONTENT)
        }
        val margin = dp(if (isPhone) 14 else 32)
        val room = resources.displayMetrics.widthPixels - 2 * margin
        brightness = FrameLayout(context).apply {
            setOnClickListener { closeBrightness() }
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            addView(panel, LayoutParams(dp(420).coerceAtMost(room), WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
                topMargin = status.bottom + status.translationY.toInt() + dp(12)
                marginEnd = margin - status.translationX.toInt()
            })
        }.also { addView(it, MATCH_PARENT, MATCH_PARENT) }
    }

    fun closeBrightness() {
        brightness?.let(::removeView)
        brightness = null
    }

    /** What the user chose, as far as the icons fit. A phone on its side has room for two more. */
    private fun columns(): Int {
        val chosen = if (!isPhone) look.columns.tablet else if (isWide) look.columns.phone + 2 else look.columns.phone
        val room = resources.displayMetrics.widthPixels - 2 * gridMargin
        return chosen.coerceAtMost(room / iconSize)
    }

    fun show(items: List<HomeItem>, layout: HomeLayout) {
        this.items = items.associateBy { it.id }
        this.layout = layout
        cells = emptyMap()
        arrange()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        background = BitmapDrawable(resources, wallpaper.get(look.scene, look.mood, look.accent, width, height))
    }

    /** The wallpaper reaches behind the system's bars. Nothing else does. */
    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        (content.layoutParams as LayoutParams).setMargins(bars.left, bars.top, bars.right, bars.bottom)
        status.translationX = -bars.right.toFloat()
        status.translationY = bars.top.toFloat()
        content.requestLayout()
        return insets
    }

    private fun arrange(held: String? = null) {
        val now = preview ?: layout
        val old = cells
        val grid = now.grid.mapNotNull(items::get).map { old[it.id]?.takeIf { cell -> cell.parent === pages } ?: gridCell(it) }
        val docked = now.dock.mapNotNull(items::get).map { old[it.id]?.takeIf { cell -> cell.parent === dock } ?: dockCell(it) }
        pages.cells = grid
        if (docked != dock.children()) {
            dock.removeAllViews()
            docked.forEach { dock.addView(it) }
        }
        cells = (grid + docked).associateBy { it.item.id }
        cells.forEach { (id, cell) -> if (cell.isGap != (id == held)) cell.isGap = id == held }
        empty.visibility = if (grid.isEmpty() && held == null) VISIBLE else GONE
        dock.visibility = if (docked.isEmpty()) INVISIBLE else VISIBLE
    }

    private fun LinearLayout.children() = (0 until childCount).map(::getChildAt)

    private fun gridCell(item: HomeItem) = cell(item, iconSize).apply {
        if (look.names == Names.SHOW) {
            showName {
                textSize = if (isPhone) 13f else 20f
                typeface = context.typeface(look.font, 500)
                includeFontPadding = false
                setPadding(dp(4), dp(if (isPhone) 4 else 8), dp(4), 0)
            }
        }
    }

    private fun dockCell(item: HomeItem) = cell(item, dockIconSize)

    private fun cell(item: HomeItem, size: Int) = AppCell(context, item, size, look.shape).apply {
        setOnClickListener { actions.open(item.id) }
        setOnLongClickListener { startDragAndDrop(null, IconShadow(resources, item.icon, size), item.id, DRAG_FLAG_OPAQUE) }
    }

    override fun onDragEvent(event: DragEvent): Boolean {
        val item = event.localState as? String ?: return false
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> {
                preview = layout
                arrange(held = item)
            }
            DragEvent.ACTION_DRAG_LOCATION -> hold(item, event.x, event.y)
            DragEvent.ACTION_DROP -> preview?.let {
                layout = it
                actions.moved(it)
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                stopTurning()
                preview = null
                arrange()
            }
        }
        return true
    }

    private fun hold(item: String, x: Float, y: Float) {
        val now = preview ?: return
        val dockTop = content.top + dock.top
        val spot = if (y >= dockTop) {
            val across = x - content.left - dock.left - dock.paddingLeft
            Spot(Area.DOCK, (across / (dockIconSize + dp(if (isPhone) 20 else 26))).toInt().coerceIn(0, dock.childCount))
        } else {
            val place = pages.parent as View
            turnAtEdge(x)
            Spot(Area.GRID, pages.indexAt(x - content.left, y - content.top - place.top))
        }
        val next = now.move(item, spot, dockLimit = if (isPhone) 4 else 6)
        if (next == now) return
        preview = next
        arrange(held = item)
    }

    private var turning: Runnable? = null

    /** Holding an app at the side for a moment turns the page. */
    private fun turnAtEdge(x: Float) {
        val edge = dp(if (isPhone) 28 else 48)
        val step = if (x < edge) -1 else if (x > width - edge) 1 else 0
        if (step == 0) return stopTurning()
        if (turning != null) return
        turning = Runnable {
            turning = null
            pages.turnTo(pages.page + step)
        }.also { postDelayed(it, 600) }
    }

    private fun stopTurning() {
        turning?.let(::removeCallbacks)
        turning = null
    }
}
