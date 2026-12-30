package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.Switch
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.AdminApp
import io.github.realmrlogan.treehouse.rules.AdminFilter

/** Where an admin switches apps on and off, both the ones on the device and the ones in the store. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class AdminAppsPage(
    context: Context,
    private val icon: (ImageView, AdminApp) -> Unit,
    private val approved: () -> Set<String>,
    private val approve: (Set<String>, Boolean) -> Unit,
) : LinearLayout(context) {
    private val textSize = if (isPhone) 15f else 18f
    private var apps: List<AdminApp>? = null
    private var filter = AdminFilter()
    private var shown = emptyList<AdminApp>()

    private val search = searchField(R.string.admin_search, Color.WHITE, Colors.INK, textSize) { search() }
    private val group = pill("", textSize, Colors.INK, rounded(Color.WHITE, dp(26)), ::chooseGroup).apply {
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.arrow_down, 0)
    }
    private val chips = LinearLayout(context)
    private val everything = pill("", textSize, Colors.BLUE, outlined(dp(2), Colors.BLUE, dp(23)), ::changeAll)
    private val notice = words(R.string.admin_loading, textSize + 1, Colors.QUIET_INK).apply { setPadding(0, dp(12), 0, 0) }

    private val rows = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, old: View?, parent: ViewGroup): View {
            val row = old as? AppSwitch ?: AppSwitch(context)
            val app = shown[position]
            row.show(app, app.packageName in approved(), icon)
            row.setOnClickListener { change(setOf(app.packageName), app.packageName !in approved()) }
            return row
        }
    }

    init {
        orientation = VERTICAL
        padAdminPage()
        addView(adminHeading(R.string.admin_apps, R.string.admin_apps_note))
        val gap = dp(if (isPhone) 10 else 16)
        if (isPhone && !isWide) {
            addView(search, MATCH_PARENT, dp(52))
            addView(group, LayoutParams(MATCH_PARENT, dp(52)).apply { topMargin = gap })
            addView(chips, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = gap })
            addView(everything, LayoutParams(MATCH_PARENT, dp(48)).apply { topMargin = gap })
        } else {
            addView(LinearLayout(context).apply {
                addView(search, LayoutParams(0, dp(52), 1f))
                addView(group, LayoutParams(dp(220), dp(52)).apply { marginStart = dp(12) })
            }, MATCH_PARENT, WRAP_CONTENT)
            addView(LinearLayout(context).apply {
                addView(chips, LayoutParams(0, WRAP_CONTENT, 1f))
                addView(everything, WRAP_CONTENT, dp(48))
            }, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = gap })
        }
        addView(notice)
        addView(GridView(context).apply {
            numColumns = if (resources.configuration.screenWidthDp >= 960) 2 else 1
            horizontalSpacing = dp(10)
            verticalSpacing = dp(10)
            clipToPadding = false
            selector = rounded(Color.TRANSPARENT, 0)
            setPadding(0, dp(12), 0, dp(24))
            adapter = rows
        }, LayoutParams(MATCH_PARENT, 0, 1f))
        render()
    }

    fun show(apps: List<AdminApp>) {
        this.apps = apps
        if (filter.group !in AdminFilter.groups(apps)) filter = filter.copy(group = AdminFilter.Group.Everything)
        render()
    }

    private fun search() {
        filter = filter.copy(search = search.text.toString())
        render()
    }

    private fun chooseGroup() {
        val groups = AdminFilter.groups(apps.orEmpty())
        PopupMenu(ContextThemeWrapper(context, android.R.style.Theme_Material_Light), group).apply {
            groups.forEachIndexed { i, group -> menu.add(0, i, i, title(group)) }
            setOnMenuItemClickListener {
                filter = filter.copy(group = groups[it.itemId])
                render()
                true
            }
        }.show()
    }

    private fun changeAll() = change(shown.map { it.packageName }.toSet(), !allOn())

    private fun allOn() = approved().let { on -> shown.all { it.packageName in on } }

    /** The list stays as it is, so that an app does not vanish under the finger. */
    private fun change(names: Set<String>, on: Boolean) {
        approve(names, on)
        refresh()
    }

    private fun render() {
        shown = filter.apply(apps.orEmpty(), approved())
        group.text = title(filter.group)
        chips.removeAllViews()
        AdminFilter.Show.entries.forEach { show ->
            val isOn = filter.show == show
            val chip = pill(title(show), textSize, if (isOn) Color.WHITE else Colors.INK, rounded(if (isOn) Colors.INK else Color.TRANSPARENT, dp(24))) {
                filter = filter.copy(show = show)
                render()
            }
            chip.isSelected = isOn
            chip.setPadding(dp(if (isPhone) 14 else 18), 0, dp(if (isPhone) 14 else 18), 0)
            chips.addView(chip, WRAP_CONTENT, dp(48))
        }
        notice.setText(if (apps == null) R.string.admin_loading else R.string.admin_nothing)
        notice.visibility = if (shown.isEmpty()) VISIBLE else GONE
        refresh()
    }

    private fun refresh() {
        rows.notifyDataSetChanged()
        everything.visibility = if (filter.isNarrow && shown.isNotEmpty()) VISIBLE else GONE
        val off = approved().let { on -> shown.count { it.packageName !in on } }
        everything.text = if (off == 0) {
            resources.getQuantityString(R.plurals.admin_all_off, shown.size, shown.size)
        } else {
            resources.getQuantityString(R.plurals.admin_all_on, off, off)
        }
    }

    private fun title(group: AdminFilter.Group) = when (group) {
        AdminFilter.Group.Everything -> context.getString(R.string.admin_all_categories)
        AdminFilter.Group.NotFromStore -> context.getString(R.string.admin_not_from_store)
        is AdminFilter.Group.Category -> group.name
    }

    private fun title(show: AdminFilter.Show) = context.getString(
        when (show) {
            AdminFilter.Show.ALL -> R.string.admin_show_all
            AdminFilter.Show.NEW -> R.string.store_new
            AdminFilter.Show.ON -> R.string.on
            AdminFilter.Show.OFF -> R.string.off
        },
    )
}

/** One app with its switch. The whole row flips it. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
private class AppSwitch(context: Context) : LinearLayout(context) {
    private val icon = ImageView(context)
    private val name = words("", if (isPhone) 16f else 19f, Colors.INK, 600).apply {
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
    }
    private val badge = words(R.string.store_new, 14f, Colors.ON_ACCENT, 600).apply {
        background = rounded(Colors.AMBER, dp(8))
        setPadding(dp(8), dp(1), dp(8), dp(1))
    }
    private val origin = words("", 15f, Colors.QUIET_INK).apply { isSingleLine = true }
    private val switch = adminSwitch(context)

    init {
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(Color.WHITE, dp(18))
        minimumHeight = dp(if (isPhone) 66 else 72)
        setPadding(dp(12), 0, dp(14), 0)
        addView(icon, dp(46), dp(46))
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(name, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, 0f))
                addView(badge, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(8) })
            })
            addView(origin)
        }, LayoutParams(0, WRAP_CONTENT, 1f))
        addView(switch)
    }

    fun show(app: AdminApp, isOn: Boolean, loadIcon: (ImageView, AdminApp) -> Unit) {
        name.text = app.name
        badge.visibility = if (app.isNew) VISIBLE else GONE
        origin.text = when {
            app.category == null -> context.getString(R.string.admin_not_from_store)
            app.isInstalled -> context.getString(R.string.admin_on_device, app.category)
            else -> app.category
        }
        switch.isChecked = isOn
        contentDescription = "${app.name}, ${origin.text}"
        stateDescription = context.getString(if (isOn) R.string.on else R.string.off)
        loadIcon(icon, app)
    }

    override fun getAccessibilityClassName(): CharSequence = Switch::class.java.name
}

/** Only shows the state: the row around it takes the taps. */
private fun adminSwitch(context: Context) = Switch(context).apply {
    val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
    thumbTintList = ColorStateList(states, intArrayOf(Colors.BLUE, 0xFF7E8C98.toInt()))
    trackTintList = ColorStateList(states, intArrayOf(Colors.BLUE, 0xFF566572.toInt()))
    isClickable = false
    isFocusable = false
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    scaleX = 1.25f
    scaleY = 1.25f
}
