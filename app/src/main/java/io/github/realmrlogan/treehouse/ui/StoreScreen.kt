package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.device.Connection
import io.github.realmrlogan.treehouse.rules.Accent
import io.github.realmrlogan.treehouse.rules.Font
import io.github.realmrlogan.treehouse.rules.StoreApp
import io.github.realmrlogan.treehouse.rules.StorePlace
import io.github.realmrlogan.treehouse.rules.StoreShelves

/** Where a user gets the apps that an admin approved, without the PIN. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class StoreScreen(
    context: Context,
    accent: Accent,
    icons: Icons,
    private val state: (StoreApp, isOnline: Boolean) -> StoreState,
    private val act: (StoreApp, StoreState) -> Unit,
    back: () -> Unit,
) : LinearLayout(context) {
    private val accentColor = accent.color
    private val widthDp = resources.configuration.screenWidthDp
    private val hasSideMenu = !isPhone && widthDp >= 720
    private val contentWidthDp = if (hasSideMenu) widthDp - 240 else widthDp
    private val textSize = if (isPhone) 16f else 19f

    private var shelves: StoreShelves? = null
    private var place: StorePlace = StorePlace.Browse
    private var isOnline = true
    private var connection: Connection? = null

    /** Null until the catalog was read, and while there is none. */
    private var message: Int? = R.string.store_loading

    private val menu = LinearLayout(context).apply { orientation = if (hasSideMenu) VERTICAL else HORIZONTAL }
    private val search = searchField(R.string.store_search, Colors.CONTROL, Color.WHITE, textSize + 1) { render() }
    private val offline = text(textSize, 400).apply {
        setText(R.string.store_no_wifi)
        background = rounded(Colors.CONTROL, dp(18))
        setPadding(dp(20), dp(12), dp(20), dp(12))
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val head = text(if (isPhone) 21f else 25f, 600).apply {
        isAccessibilityHeading = true
        minHeight = dp(44)
        gravity = Gravity.CENTER_VERTICAL
    }
    private val headUpdateAll = updateAll()
    private val notice = text(textSize + 1, 400).apply { setTextColor(Colors.QUIET_TEXT) }

    private var browseUpdateAll: View? = null
    private val tiles = mutableListOf<StoreCard>()
    private val newTile = { StoreTile(context, icons, accentColor, act).also(tiles::add) }
    private val browse = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(0, 0, 0, dp(28))
    }
    private val browseScroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        addView(browse)
    }

    private var listed = emptyList<StoreApp>()
    private val rows = object : BaseAdapter() {
        override fun getCount() = listed.size
        override fun getItem(position: Int) = listed[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, old: View?, parent: ViewGroup): View {
            val row = old as? StoreRow ?: StoreRow(context, icons, accentColor, act)
            row.show(listed[position], stateOf(listed[position]))
            return row
        }
    }
    private val list = GridView(context).apply {
        numColumns = (contentWidthDp / 330).coerceAtLeast(1)
        horizontalSpacing = dp(12)
        verticalSpacing = dp(12)
        clipToPadding = false
        isVerticalScrollBarEnabled = false
        selector = rounded(Color.TRANSPARENT, 0)
        setPadding(0, dp(4), 0, dp(28))
        adapter = rows
    }

    init {
        orientation = if (hasSideMenu) HORIZONTAL else VERTICAL
        setBackgroundColor(Colors.BACKGROUND)
        // Otherwise the search takes the focus and opens the keyboard.
        isFocusableInTouchMode = true
        val backButton = ImageButton(context).apply {
            setImageResource(R.drawable.arrow_back)
            background = rounded(Colors.CONTROL, dp(26))
            contentDescription = context.getString(R.string.back)
            setOnClickListener { back() }
        }
        if (hasSideMenu) {
            addView(sideMenu(backButton), dp(240), MATCH_PARENT)
            addView(content(search, side = dp(16), end = dp(32), top = dp(28)), LayoutParams(0, MATCH_PARENT, 1f))
        } else {
            val header = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(backButton, dp(52), dp(52))
                addView(search, LayoutParams(0, dp(56), 1f).apply { marginStart = dp(12) })
            }
            addView(content(header, side = dp(16), end = dp(16), top = dp(16)), LayoutParams(MATCH_PARENT, 0, 1f))
        }
        render()
    }

    private fun sideMenu(backButton: View) = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(24), dp(28), dp(16), dp(20))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(16))
                addView(backButton, dp(52), dp(52))
                addView(text(32f, 600).apply {
                    setText(R.string.store)
                    setPadding(dp(16), 0, 0, 0)
                })
            })
            addView(menu)
        })
    }

    private fun content(header: View, side: Int, end: Int, top: Int) = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(side, top, end, 0)
        clipToPadding = false
        val gap = dp(if (isPhone) 14 else 18)
        addView(header, MATCH_PARENT, dp(56))
        if (!hasSideMenu) {
            addView(HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
                setPadding(side, 0, end, 0)
                addView(menu)
            }, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                // Scrolls all the way to the sides of the screen.
                setMargins(-side, gap, -end, 0)
            })
        }
        addView(offline, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = gap })
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(head, LayoutParams(0, WRAP_CONTENT, 1f))
            addView(headUpdateAll, WRAP_CONTENT, dp(48))
        }, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = gap })
        addView(notice)
        addView(browseScroll, LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = gap })
        addView(list, LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = dp(8) })
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val types = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
        insets.getInsets(types).run { setPadding(left, top, right, bottom) }
        return insets
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        connection = Connection(context) {
            isOnline = it != Connection.State.NONE
            refresh()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        connection?.close()
    }

    /** Null means that there was no answer, now or before. */
    fun show(shelves: StoreShelves?) {
        this.shelves = shelves
        message = when {
            shelves == null -> R.string.store_no_answer
            shelves.isEmpty -> R.string.store_empty
            else -> null
        }
        if (shelves != null && place !in shelves.places + StorePlace.New) place = StorePlace.Browse
        render()
    }

    /** Asks again what can be done with each app. */
    fun refresh() {
        offline.visibility = if (isOnline) GONE else VISIBLE
        tiles.forEach { it.refresh(::stateOf) }
        rows.notifyDataSetChanged()
        val isWaiting = waitingUpdates().isNotEmpty()
        headUpdateAll.visibility = if (isWaiting && head.visibility == VISIBLE && isAtUpdates()) VISIBLE else GONE
        browseUpdateAll?.visibility = if (isWaiting) VISIBLE else GONE
    }

    private fun isAtUpdates() = place == StorePlace.Updates && search.text.isBlank()

    /** Leaves out what is already on its way, and everything while there is no connection. */
    private fun waitingUpdates() = shelves?.updates.orEmpty()
        .map { it to stateOf(it) }
        .filter { (_, state) -> state == StoreState.Update || state == StoreState.Failed }

    private fun updateAll() =
        pill(context.getString(R.string.store_update_all), textSize - 1, Colors.ON_ACCENT, rounded(accentColor, dp(24))) {
            waitingUpdates().forEach { (app, state) -> act(app, state) }
        }

    private fun stateOf(app: StoreApp) = state(app, isOnline)

    private fun go(target: StorePlace) {
        place = target
        search.setText("")
        search.clearFocus()
        render()
        browseScroll.scrollTo(0, 0)
        list.setSelection(0)
    }

    private fun render() {
        val now = shelves
        val words = search.text.trim().toString()
        val isBrowsing = words.isEmpty() && place == StorePlace.Browse
        showMenu(if (words.isEmpty()) place else null)
        fillBrowse(if (isBrowsing) now?.shelves(tilesInRow()).orEmpty() else emptyList())
        listed = when {
            now == null || isBrowsing -> emptyList()
            words.isNotEmpty() -> now.search(words)
            else -> now.at(place)
        }
        head.text = if (words.isEmpty()) title(place) else context.getString(R.string.store_results, words)
        head.visibility = if (isBrowsing || message != null) GONE else VISIBLE
        val text = message ?: if (isBrowsing || listed.isNotEmpty()) null else if (words.isEmpty()) R.string.store_none_here else R.string.store_nothing
        notice.visibility = if (text == null) GONE else VISIBLE
        text?.let(notice::setText)
        browseScroll.visibility = if (isBrowsing && message == null) VISIBLE else GONE
        list.visibility = if (isBrowsing || message != null) GONE else VISIBLE
        refresh()
    }

    private fun tilesInRow() = contentWidthDp / if (isPhone) 115 else 155

    private fun showMenu(current: StorePlace?) {
        menu.removeAllViews()
        val places = shelves?.takeUnless { it.isEmpty }?.places.orEmpty()
        places.forEach { target ->
            menu.addView(Button(context).apply {
                text = title(target)
                isAllCaps = false
                stateListAnimator = null
                isSelected = target == current
                textSize = this@StoreScreen.textSize
                typeface = context.typeface(Font.CLEAN, 500)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(14), 0, dp(14), 0)
                val color = if (isSelected) Colors.QUIET_BUTTON else Color.TRANSPARENT
                background = rounded(color, dp(if (hasSideMenu) 16 else 24))
                setOnClickListener { go(target) }
            }, LayoutParams(if (hasSideMenu) MATCH_PARENT else WRAP_CONTENT, dp(50)).apply {
                if (hasSideMenu) bottomMargin = dp(4) else marginEnd = dp(6)
            })
        }
    }

    private fun fillBrowse(shelves: List<StoreShelves.Shelf>) {
        browse.removeAllViews()
        tiles.clear()
        browseUpdateAll = null
        shelves.forEach { shelf ->
            browse.addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(text(if (isPhone) 21f else 25f, 600).apply {
                    text = title(shelf.place)
                    isAccessibilityHeading = true
                }, LayoutParams(0, WRAP_CONTENT, 1f))
                addView(text(textSize - 1, 600).apply {
                    setText(R.string.store_see_all)
                    setTextColor(accentColor)
                    gravity = Gravity.CENTER
                    contentDescription = context.getString(R.string.store_see_all_in, title(shelf.place))
                    setPadding(dp(8), 0, dp(4), 0)
                    setOnClickListener { go(shelf.place) }
                }, WRAP_CONTENT, dp(48))
                if (shelf.place == StorePlace.Updates) {
                    browseUpdateAll = updateAll().also {
                        addView(it, LayoutParams(WRAP_CONTENT, dp(48)).apply { marginStart = dp(12) })
                    }
                }
            })
            browse.addView(LinearLayout(context).apply {
                setPadding(0, dp(8), 0, dp(if (isPhone) 14 else 20))
                for (i in 0 until tilesInRow()) {
                    val cell = shelf.apps.getOrNull(i)?.let { app -> newTile().also { it.show(app, stateOf(app)) } }
                    addView(cell ?: View(context), LayoutParams(0, WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = dp(14) })
                }
            })
        }
    }

    private fun title(place: StorePlace) = when (place) {
        StorePlace.Browse -> context.getString(R.string.store_browse)
        StorePlace.Updates -> context.getString(R.string.store_updates)
        StorePlace.Mine -> context.getString(R.string.store_mine)
        StorePlace.All -> context.getString(R.string.store_all_apps)
        StorePlace.New -> context.getString(R.string.store_new)
        is StorePlace.Category -> place.name
    }

    private fun text(size: Float, weight: Int) = TextView(context).apply {
        textSize = size
        setTextColor(Color.WHITE)
        typeface = context.typeface(Font.CLEAN, weight)
    }
}
