package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.Font
import io.github.realmrlogan.treehouse.rules.IconShape
import io.github.realmrlogan.treehouse.rules.StoreApp

/** What a user can do with a store app right now. */
sealed interface StoreState {
    data object Get : StoreState

    /** It is installed, and there is a newer version. */
    data object Update : StoreState
    data object Offline : StoreState
    data object Failed : StoreState

    /** Null while the app waits for others. */
    data class Busy(val percent: Int?) : StoreState
    data object Open : StoreState
}

/** One app in the store: its icon, its name and one button. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
abstract class StoreCard(
    context: Context,
    private val icons: Icons,
    private val accent: Int,
    private val act: (StoreApp, StoreState) -> Unit,
) : LinearLayout(context) {
    protected val icon = ProgressIcon(context, accent)
    protected val name = TextView(context).apply {
        setTextColor(Color.WHITE)
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
    }
    protected val button = Button(context).apply {
        isAllCaps = false
        stateListAnimator = null
        typeface = context.typeface(Font.CLEAN, 600)
        textSize = if (isPhone) 15f else 18f
        minWidth = 0
        minimumWidth = 0
        setPadding(0, 0, 0, 0)
    }
    private var app: StoreApp? = null

    fun show(app: StoreApp, state: StoreState) {
        if (this.app !== app) {
            this.app = app
            name.text = app.name
            details(app)
            icons.load(icon, app, icon::setImageDrawable)
        }
        show(state)
    }

    fun refresh(state: (StoreApp) -> StoreState) = app?.let { show(state(it)) }

    protected open fun details(app: StoreApp) = Unit

    private fun show(state: StoreState) {
        icon.busy = state as? StoreState.Busy
        val label = when (state) {
            StoreState.Get -> context.getString(R.string.store_get)
            StoreState.Update -> context.getString(R.string.store_update)
            StoreState.Offline -> context.getString(R.string.store_offline)
            StoreState.Failed -> context.getString(R.string.store_failed)
            StoreState.Open -> context.getString(R.string.store_open)
            is StoreState.Busy ->
                state.percent?.let { context.getString(R.string.percent, it) } ?: context.getString(R.string.store_waiting)
        }
        button.text = label
        button.setOnClickListener { app?.let { act(it, state) } }
        button.contentDescription = "$label ${name.text}"
        val inviting = state == StoreState.Get || state == StoreState.Update || state == StoreState.Failed
        button.setTextColor(if (inviting) Colors.ON_ACCENT else Color.WHITE)
        val color = if (inviting) accent else if (state is StoreState.Busy) Color.TRANSPARENT else Colors.QUIET_BUTTON
        button.background = rounded(color, dp(24))
        button.isEnabled = inviting || state == StoreState.Open
    }
}

/** In a row of the start page: everything below the icon. */
@SuppressLint("ViewConstructor")
class StoreTile(context: Context, icons: Icons, accent: Int, act: (StoreApp, StoreState) -> Unit) : StoreCard(context, icons, accent, act) {
    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val size = dp(if (isPhone) 84 else 104)
        addView(icon, size, size)
        addView(name.apply {
            textSize = if (isPhone) 14f else 18f
            typeface = context.typeface(Font.CLEAN, 500)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
        }, MATCH_PARENT, WRAP_CONTENT)
        addView(button, dp(100), dp(48))
    }
}

/** In a list: everything beside the icon. */
@SuppressLint("ViewConstructor")
class StoreRow(context: Context, icons: Icons, accent: Int, act: (StoreApp, StoreState) -> Unit) : StoreCard(context, icons, accent, act) {
    private val category = TextView(context).apply {
        setTextColor(Colors.QUIET_TEXT)
        typeface = context.typeface(Font.CLEAN, 400)
        textSize = 15f
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
    }

    init {
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(Colors.PANEL, dp(22))
        setPadding(dp(12), dp(12), dp(12), dp(12))
        addView(icon, dp(60), dp(60))
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(12), 0, dp(12), 0)
            addView(name.apply {
                textSize = if (isPhone) 15f else 18f
                typeface = context.typeface(Font.CLEAN, 600)
            })
            addView(category)
        }, LayoutParams(0, WRAP_CONTENT, 1f))
        addView(button, dp(84), dp(48))
    }

    override fun details(app: StoreApp) {
        category.text = app.category
    }
}

/** An app's icon. A ring on top shows how far its download is. */
@SuppressLint("ViewConstructor")
class ProgressIcon(context: Context, accent: Int) : ImageView(context) {
    private val waiting = smooth().apply { color = Colors.CONTROL }
    private val shade = smooth().apply { color = Colors.SHADE }
    private val track = smooth().apply { color = 0x4DFFFFFF }
    private val done = smooth().apply { color = accent }

    init {
        listOf(track, done).forEach {
            it.style = Paint.Style.STROKE
            it.strokeCap = Paint.Cap.ROUND
        }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    var busy: StoreState.Busy? = null
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val size = width.toFloat()
        if (drawable == null) canvas.drawPath(IconShape.SQUIRCLE.outline(size), waiting)
        super.onDraw(canvas)
        val state = busy ?: return
        canvas.drawPath(IconShape.SQUIRCLE.outline(size), shade)
        listOf(track, done).forEach { it.strokeWidth = size * .07f }
        canvas.drawCircle(size / 2, size / 2, size * .27f, track)
        val edge = size * .23f
        canvas.drawArc(edge, edge, size - edge, size - edge, -90f, 3.6f * (state.percent ?: 0), false, done)
    }
}
