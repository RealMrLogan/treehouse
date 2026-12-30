package io.github.realmrlogan.treehouse

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

/** What a user sees: the time, the battery and the approved apps. Lock mode hides Android's own status bar. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class HomeScreen(
    context: Context,
    admin: () -> Unit,
    store: () -> Unit,
    private val open: (App) -> Unit,
) : LinearLayout(context) {
    private val battery = TextView(context).apply { textSize = 16f }
    private val empty = TextView(context).apply {
        setText(R.string.home_empty)
        textSize = 22f
        gravity = Gravity.CENTER
        visibility = GONE
    }
    private val grid = tileGrid(context)
    private val batteryChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = showBattery(intent)
    }

    init {
        orientation = VERTICAL
        fitsSystemWindows = true
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(8), dp(12))
            addView(TextClock(context).apply {
                textSize = 28f
                isSingleLine = true
            }, LayoutParams(0, WRAP_CONTENT, 1f))
            addView(battery)
            addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                setText(R.string.store)
                minWidth = 0
                minimumWidth = 0
                setOnClickListener { store() }
            })
            addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                setText(R.string.admin)
                minWidth = 0
                minimumWidth = 0
                setOnClickListener { admin() }
            })
        }, MATCH_PARENT, WRAP_CONTENT)
        addView(empty, LayoutParams(MATCH_PARENT, 0, 1f))
        addView(grid, LayoutParams(MATCH_PARENT, 0, 1f))
    }

    fun show(apps: List<App>) {
        empty.visibility = if (apps.isEmpty()) VISIBLE else GONE
        grid.visibility = if (apps.isEmpty()) GONE else VISIBLE
        grid.adapter = Tiles(apps)
        grid.setOnItemClickListener { _, _, position, _ -> open(apps[position]) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.registerReceiver(batteryChanged, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::showBattery)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        context.unregisterReceiver(batteryChanged)
    }

    private fun showBattery(state: Intent) {
        val scale = state.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = state.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale
        val charging = state.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        battery.text = context.getString(if (charging) R.string.battery_charging else R.string.battery, percent)
    }

    private class Tiles(private val apps: List<App>) : BaseAdapter() {
        override fun getCount() = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, old: View?, parent: ViewGroup): View {
            val tile = old as? Tile ?: Tile(parent.context)
            tile.show(apps[position].icon, apps[position].name)
            return tile
        }
    }
}

/** Android's own border between a phone and a tablet. */
val View.isPhone get() = resources.configuration.smallestScreenWidthDp < 600

fun tileGrid(context: Context) = GridView(context).apply {
    numColumns = GridView.AUTO_FIT
    columnWidth = dp(if (isPhone) 104 else 168)
    stretchMode = GridView.STRETCH_COLUMN_WIDTH
    verticalSpacing = dp(24)
    setPadding(dp(8), dp(24), dp(8), dp(24))
    clipToPadding = false
}

/** An app in a grid: its icon, its name and, in the store, what tapping it does. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class Tile(context: Context) : LinearLayout(context) {
    private val icon = ImageView(context)
    private val name = label(if (isPhone) 14f else 18f)
    private val status = label(if (isPhone) 12f else 16f)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(8), dp(12), dp(8), dp(12))
        val size = dp(if (isPhone) 64 else 104)
        addView(icon, size, size)
        addView(name)
        addView(status)
    }

    fun show(picture: Drawable?, title: String, state: String? = null) {
        icon.setImageDrawable(picture)
        name.text = title
        status.text = state
        status.visibility = if (state == null) GONE else VISIBLE
    }

    private fun label(size: Float) = TextView(context).apply {
        textSize = size
        maxLines = 2
        gravity = Gravity.CENTER
        setPadding(0, dp(8), 0, 0)
    }
}
