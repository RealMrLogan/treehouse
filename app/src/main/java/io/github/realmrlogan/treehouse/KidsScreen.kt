package io.github.realmrlogan.treehouse

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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

/** What a child sees: the time, the battery and the approved apps. Lock mode hides Android's own status bar. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class KidsScreen(context: Context, parents: () -> Unit, private val open: (App) -> Unit) : LinearLayout(context) {
    private val battery = TextView(context).apply { textSize = 20f }
    private val empty = TextView(context).apply {
        setText(R.string.kids_empty)
        textSize = 22f
        gravity = Gravity.CENTER
        visibility = GONE
    }
    private val grid = GridView(context).apply {
        numColumns = GridView.AUTO_FIT
        columnWidth = dp(168)
        stretchMode = GridView.STRETCH_SPACING_UNIFORM
        verticalSpacing = dp(24)
        setPadding(dp(16), dp(24), dp(16), dp(24))
        clipToPadding = false
    }
    private val batteryChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = showBattery(intent)
    }

    init {
        orientation = VERTICAL
        fitsSystemWindows = true
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(12))
            addView(TextClock(context).apply { textSize = 28f }, LayoutParams(0, WRAP_CONTENT, 1f))
            addView(battery)
            addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                setText(R.string.parents)
                setOnClickListener { parents() }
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
            val tile = old as? LinearLayout ?: LinearLayout(parent.context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(8), dp(12), dp(8), dp(12))
                addView(ImageView(context), dp(104), dp(104))
                addView(TextView(context).apply {
                    textSize = 18f
                    maxLines = 2
                    gravity = Gravity.CENTER
                    setPadding(0, dp(8), 0, 0)
                })
            }
            (tile.getChildAt(0) as ImageView).setImageDrawable(apps[position].icon)
            (tile.getChildAt(1) as TextView).text = apps[position].name
            return tile
        }
    }
}
