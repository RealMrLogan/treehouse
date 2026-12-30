package io.github.realmrlogan.treehouse

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Where a child gets the apps that a parent approved, without the PIN. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class StoreScreen(
    context: Context,
    back: () -> Unit,
    private val status: (StoreApp) -> String,
    tap: (StoreApp) -> Unit,
) : LinearLayout(context) {
    private var apps = emptyList<StoreApp>()
    private val icons = mutableMapOf<String, Drawable>()
    private val message = TextView(context).apply {
        setText(R.string.store_loading)
        textSize = 22f
        gravity = Gravity.CENTER
    }
    private val tiles = object : BaseAdapter() {
        override fun getCount() = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, old: View?, parent: ViewGroup): View {
            val app = apps[position]
            val tile = old as? Tile ?: Tile(parent.context)
            tile.show(icons[app.packageName], app.name, status(app))
            return tile
        }
    }
    private val grid = tileGrid(context).apply {
        adapter = tiles
        visibility = GONE
        setOnItemClickListener { _, _, position, _ -> tap(apps[position]) }
    }

    init {
        orientation = VERTICAL
        fitsSystemWindows = true
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(12))
            addView(TextView(context).apply {
                setText(R.string.store)
                textSize = 28f
            }, LayoutParams(0, WRAP_CONTENT, 1f))
            addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                setText(R.string.back)
                setOnClickListener { back() }
            })
        }, MATCH_PARENT, WRAP_CONTENT)
        addView(message, LayoutParams(MATCH_PARENT, 0, 1f))
        addView(grid, LayoutParams(MATCH_PARENT, 0, 1f))
    }

    /** Null means that there was no answer, now or before. */
    fun show(offered: List<StoreApp>?) {
        apps = offered.orEmpty()
        message.setText(if (offered == null) R.string.store_no_answer else R.string.store_empty)
        message.visibility = if (apps.isEmpty()) VISIBLE else GONE
        grid.visibility = if (apps.isEmpty()) GONE else VISIBLE
        refresh()
    }

    fun setIcon(app: StoreApp, icon: Drawable) {
        icons[app.packageName] = icon
        refresh()
    }

    /** Asks again what each tile should say. */
    fun refresh() = tiles.notifyDataSetChanged()
}
