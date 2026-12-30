package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.AbsListView
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckedTextView
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.StoreApp

/** A page of store apps with a search and a choice of category. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
abstract class StorePage(context: Context, title: Int, back: () -> Unit) : LinearLayout(context) {
    private var all = emptyList<StoreApp>()
    private var loaded: Int = R.string.store_loading

    /** The apps that match the search and the category. */
    protected var shown = emptyList<StoreApp>()
        private set

    private val message = TextView(context).apply {
        textSize = 20f
        gravity = Gravity.CENTER
        setPadding(dp(24), dp(24), dp(24), dp(24))
    }
    private val search = EditText(context).apply {
        setHint(R.string.store_search)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        isSingleLine = true
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(text: Editable) = filter()
        })
    }
    private val categories = ArrayAdapter<String>(context, android.R.layout.simple_spinner_item).apply {
        setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        add(context.getString(R.string.store_all))
    }
    private val category = Spinner(context).apply {
        adapter = categories
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(list: AdapterView<*>, item: View?, position: Int, id: Long) = filter()
            override fun onNothingSelected(list: AdapterView<*>) = Unit
        }
    }
    private val filters = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), 0, dp(16), 0)
        addView(search, LayoutParams(0, WRAP_CONTENT, 1f))
        addView(category, LayoutParams(0, dp(48), 1f))
        // Otherwise the search takes the focus and opens the keyboard.
        isFocusableInTouchMode = true
    }
    protected abstract val list: AbsListView
    protected abstract val rows: BaseAdapter

    init {
        orientation = VERTICAL
        fitsSystemWindows = true
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addView(TextView(context).apply {
                setText(title)
                textSize = 28f
            }, LayoutParams(0, WRAP_CONTENT, 1f))
            addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
                setText(R.string.back)
                setOnClickListener { back() }
            })
        }, MATCH_PARENT, WRAP_CONTENT)
        addView(filters, MATCH_PARENT, WRAP_CONTENT)
    }

    /** Has to be called once by the page itself, when its list exists. */
    protected fun addList() {
        list.adapter = rows
        addView(message, MATCH_PARENT, WRAP_CONTENT)
        addView(list, LayoutParams(MATCH_PARENT, 0, 1f))
        filter()
    }

    /** Null means that there was no answer, now or before. */
    fun show(apps: List<StoreApp>?) {
        all = apps.orEmpty()
        loaded = if (apps == null) R.string.store_no_answer else R.string.store_empty
        val chosen = category.selectedItem
        val names = listOf(context.getString(R.string.store_all)) + StoreApp.categories(all)
        categories.clear()
        categories.addAll(names)
        category.setSelection(names.indexOf(chosen).coerceAtLeast(0))
        filter()
    }

    private fun filter() {
        val chosen = if (category.selectedItemPosition > 0) category.selectedItem as String else null
        shown = all.filter { it.matches(search.text.toString(), chosen) }
        filters.visibility = if (all.isEmpty()) GONE else VISIBLE
        message.setText(if (all.isEmpty()) loaded else R.string.store_nothing)
        message.visibility = if (shown.isEmpty()) VISIBLE else GONE
        refresh()
    }

    /** Asks again what each app should say. */
    open fun refresh() = rows.notifyDataSetChanged()

    protected abstract inner class Rows : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()
    }
}

/** Where a user gets the apps that an admin approved, without the PIN. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class StoreScreen(
    context: Context,
    icons: Icons,
    back: () -> Unit,
    status: (StoreApp) -> String,
    tap: (StoreApp) -> Unit,
) : StorePage(context, R.string.store, back) {
    override val list = tileGrid(context).apply { setOnItemClickListener { _, _, position, _ -> tap(shown[position]) } }
    override val rows = object : Rows() {
        override fun getView(position: Int, old: View?, parent: ViewGroup): View {
            val app = shown[position]
            val tile = old as? Tile ?: Tile(parent.context)
            icons.load(tile, app) { tile.show(it, app.name, status(app)) }
            return tile
        }
    }

    init {
        addList()
    }
}

/** Where an admin ticks the apps that users may get. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class StoreApprovalScreen(
    context: Context,
    icons: Icons,
    back: () -> Unit,
    private val approved: () -> Set<String>,
    private val approve: (Set<String>, Boolean) -> Unit,
) : StorePage(context, R.string.admin_store, back) {
    /** The approved apps, read once for all rows. */
    private var ticked = approved()

    private val everything = Button(context).apply {
        setOnClickListener { change(shown.map { it.packageName }.toSet(), !allTicked()) }
    }
    override val list = ListView(context).apply {
        setOnItemClickListener { _, _, position, _ ->
            val name = shown[position].packageName
            change(setOf(name), name !in ticked)
        }
    }
    override val rows = object : Rows() {
        override fun getView(position: Int, old: View?, parent: ViewGroup): View {
            val app = shown[position]
            val row = old as? CheckedTextView ?: CheckedTextView(context).apply {
                textSize = 18f
                maxLines = 3
                minHeight = dp(72)
                gravity = Gravity.CENTER_VERTICAL
                compoundDrawablePadding = dp(16)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                val style = context.obtainStyledAttributes(intArrayOf(android.R.attr.listChoiceIndicatorMultiple))
                checkMarkDrawable = style.getDrawable(0)
                style.recycle()
            }
            row.text = if (app.summary.isEmpty()) app.name else "${app.name}\n${app.summary}"
            row.isChecked = app.packageName in ticked
            icons.load(row, app) { icon ->
                icon?.setBounds(0, 0, row.dp(48), row.dp(48))
                row.setCompoundDrawablesRelative(icon, null, null, null)
            }
            return row
        }
    }

    init {
        addView(TextView(context).apply {
            setText(R.string.store_approval_text)
            textSize = 16f
            setPadding(dp(16), dp(4), dp(16), dp(4))
        })
        addView(everything, MATCH_PARENT, WRAP_CONTENT)
        addList()
    }

    private fun allTicked() = shown.all { it.packageName in ticked }

    private fun change(names: Set<String>, on: Boolean) {
        approve(names, on)
        ticked = approved()
        refresh()
    }

    override fun refresh() {
        super.refresh()
        everything.visibility = if (shown.isEmpty()) GONE else VISIBLE
        everything.text =
            context.getString(if (allTicked()) R.string.store_untick_all else R.string.store_tick_all, shown.size)
    }
}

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
