package io.github.realmrlogan.treehouse

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.CheckBox
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import java.io.IOException
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var lock: Lock
    private lateinit var settings: Settings
    private lateinit var gate: PinGate
    private lateinit var store: Store
    private val background = Executors.newSingleThreadExecutor()

    /** Apart from the others, so that a slow connection never holds up the PIN. */
    private val network = Executors.newSingleThreadExecutor()
    private val downloads = Executors.newSingleThreadExecutor()

    /** The apps being downloaded, or whose download failed. Only for the main thread. */
    private val progress = mutableMapOf<String, Progress>()

    private class Progress(val label: String, val busy: Boolean = true)

    /** Shows again what the screen in front says about the store's apps. */
    private var refresh: () -> Unit = {}

    private val installed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val name = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME) ?: return
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            if (status != PackageInstaller.STATUS_SUCCESS) {
                Log.w(TAG, "Not installed: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
            }
            report(name, if (status == PackageInstaller.STATUS_SUCCESS) null else failed())
        }
    }

    /** Runs when the back gesture is used. Each screen sets its own. */
    private var onBack: () -> Unit = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lock = Lock(this)
        settings = Settings(this)
        gate = PinGate(settings, DeviceClock(this))
        store = Store(this)
        registerReceiver(installed, IntentFilter(ACTION_INSTALLED), RECEIVER_NOT_EXPORTED)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { onBack() }
    }

    override fun onStart() {
        super.onStart()
        showFirstScreen()
    }

    /** The Home button brings a child back from any screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        showFirstScreen()
    }

    override fun onResume() {
        super.onResume()
        // Android refuses to lock an activity that is not in front, so this waits until now.
        if (lock.isOwner && settings.kidsMode && gate.hasPin) startKidsMode()
    }

    override fun onStop() {
        super.onStop()
        // Admin mode never stays open behind another app.
        setContentView(View(this))
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(installed)
        listOf(background, network, downloads).forEach { it.shutdown() }
    }

    private fun showFirstScreen(): Unit = when {
        !lock.isOwner -> showSetup()
        // Never lock the tablet before there is a PIN to unlock it.
        !gate.hasPin -> choosePin { enterKidsMode() }
        settings.kidsMode -> showKids()
        // After an exit, the Home button passes through here on its way to the normal launcher.
        intent.hasCategory(Intent.CATEGORY_HOME) -> lock.openNormalLauncher()
        else -> askPin(cancel = ::leave) { showAdmin() }
    }

    private fun enterKidsMode() {
        startKidsMode()
        showKids()
    }

    private fun startKidsMode() {
        lock.turnOn()
        val state = getSystemService(ActivityManager::class.java).lockTaskModeState
        if (state == ActivityManager.LOCK_TASK_MODE_NONE) startLockTask()
    }

    private fun leave() {
        lock.turnOff()
        lock.openNormalLauncher()
    }

    private fun showSetup() = show(onBack = ::finish) {
        title(getString(R.string.setup_title))
        text(getString(R.string.setup_text, lock.setupCommand))
        button(R.string.setup_exit) { lock.openNormalLauncher() }
    }

    private fun showKids() {
        onBack = {}
        val screen = KidsScreen(
            this,
            parents = { askPin(cancel = ::showKids) { showAdmin() } },
            store = ::showStore,
        ) { Apps(this).open(it.packageName) }
        setContentView(screen)
        // Again after every download, to add the new app.
        refresh = { loadApps(screen) { apps -> screen.show(apps.filter { it.packageName in settings.approved }) } }
        refresh()
    }

    private fun showStore() {
        onBack = ::showKids
        val installer = Installer(this)
        val screen = StoreScreen(
            this,
            back = ::showKids,
            status = { app ->
                progress[app.packageName]?.label
                    ?: getString(if (installer.installedVersion(app.packageName) == null) R.string.store_get else R.string.store_open)
            },
        ) { app ->
            when {
                progress[app.packageName]?.busy == true -> Unit
                installer.installedVersion(app.packageName) != null -> Apps(this).open(app.packageName)
                else -> download(app)
            }
        }
        setContentView(screen)
        refresh = screen::refresh
        loadStore(screen, { apps -> screen.show(apps?.filter { it.packageName in settings.approved }) }, screen::setIcon)
    }

    private fun download(app: StoreApp) {
        val name = app.packageName
        report(name, Progress(getString(R.string.store_waiting)))
        downloads.execute {
            try {
                store.install(app, ACTION_INSTALLED) { percent ->
                    val label = if (percent < 100) getString(R.string.store_getting, percent) else getString(R.string.store_installing)
                    runOnUiThread { report(name, Progress(label)) }
                }
            } catch (e: IOException) {
                Log.w(TAG, "Could not get $name", e)
                runOnUiThread { report(name, failed()) }
            }
        }
    }

    private fun failed() = Progress(getString(R.string.store_failed), busy = false)

    private fun report(name: String, state: Progress?) {
        if (state == null) progress -= name else progress[name] = state
        // The kids' own screen only cares about finished downloads.
        if (state == null || contentIsStore()) refresh()
    }

    private fun contentIsStore() = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) is StoreScreen

    /** Reads the catalog, then the icons one by one. Stops when [screen] is gone. */
    private fun loadStore(
        screen: View,
        show: (List<StoreApp>?) -> Unit,
        setIcon: (StoreApp, Drawable) -> Unit,
        wanted: (StoreApp) -> Boolean = { it.packageName in settings.approved },
    ) = network.execute {
        val apps = store.apps()
        runOnUiThread { if (screen.isAttachedToWindow) show(apps) }
        apps.orEmpty().filter(wanted).forEach { app ->
            if (!screen.isAttachedToWindow) return@execute
            val icon = store.icon(app) ?: return@forEach
            runOnUiThread { if (screen.isAttachedToWindow) setIcon(app, BitmapDrawable(resources, icon)) }
        }
    }

    private fun showApps() = show(onBack = ::showAdmin) {
        title(getString(R.string.admin_apps))
        text(getString(R.string.apps_text))
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(list)
        button(R.string.done) { showAdmin() }
        loadApps(list) { apps ->
            apps.forEach { list.addView(approval(it.packageName, it.name).apply { setIcon(it.icon) }) }
            addStore(list, apps.map { it.packageName }.toSet())
        }
    }

    /** Below the installed apps: those a parent can approve before a child downloads them. */
    private fun addStore(list: LinearLayout, installed: Set<String>) {
        val message = TextView(this).apply {
            setText(R.string.store_loading)
            textSize = 20f
            setPadding(0, dp(24), 0, dp(8))
        }
        list.addView(message)
        val boxes = mutableMapOf<String, CheckBox>()
        loadStore(
            list,
            show = { apps ->
                message.setText(if (apps == null) R.string.store_no_answer else R.string.store_section)
                apps.orEmpty().filter { it.packageName !in installed }.forEach {
                    val label = if (it.summary.isEmpty()) it.name else getString(R.string.store_app, it.name, it.summary)
                    boxes[it.packageName] = approval(it.packageName, label).also(list::addView)
                }
            },
            setIcon = { app, icon -> boxes[app.packageName]?.setIcon(icon) },
            wanted = { it.packageName !in installed },
        )
    }

    private fun CheckBox.setIcon(icon: Drawable) {
        icon.setBounds(0, 0, dp(48), dp(48))
        setCompoundDrawablesRelative(icon, null, null, null)
    }

    private fun approval(name: String, label: String) = CheckBox(this).apply {
        text = label
        textSize = 20f
        minWidth = dp(320)
        minHeight = dp(64)
        compoundDrawablePadding = dp(16)
        isChecked = name in settings.approved
        setOnCheckedChangeListener { _, checked ->
            settings.approved = if (checked) settings.approved + name else settings.approved - name
            if (settings.kidsMode) lock.allowApproved()
        }
    }

    /** Reads the installed apps in the background, and drops the result if [screen] is gone by then. */
    private fun loadApps(screen: View, show: (List<App>) -> Unit) = background.execute {
        val apps = Apps(this).installed()
        runOnUiThread { if (screen.isAttachedToWindow) show(apps) }
    }

    private fun showAdmin(): Unit = show(onBack = ::enterKidsMode) {
        title(getString(R.string.admin_title))
        button(R.string.admin_kids) { enterKidsMode() }
        button(R.string.admin_apps) { showApps() }
        button(R.string.admin_pin) { choosePin(cancel = ::showAdmin) { showAdmin() } }
        button(R.string.admin_update) { update(it) }
        button(R.string.admin_exit) { leave() }
        button(R.string.admin_remove) { confirmRemove() }
        text(getString(R.string.version, BuildConfig.VERSION_NAME))
    }

    private fun update(button: Button) {
        button.isEnabled = false
        button.setText(R.string.update_checking)
        network.execute {
            val message = when (SelfUpdate(this).run()) {
                SelfUpdate.Result.LATEST -> R.string.update_latest
                SelfUpdate.Result.INSTALLING -> R.string.update_running
                SelfUpdate.Result.FAILED -> R.string.update_no_answer
            }
            runOnUiThread { button.setText(message) }
        }
    }

    private fun confirmRemove() {
        AlertDialog.Builder(this)
            .setTitle(R.string.remove_title)
            .setMessage(R.string.remove_text)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.remove_confirm) { _, _ ->
                askPin(cancel = ::showAdmin) {
                    lock.removeOwner()
                    gate.clear()
                    lock.openNormalLauncher()
                }
            }
            .show()
    }

    private companion object {
        const val TAG = "Treehouse"
        const val ACTION_INSTALLED = "io.github.realmrlogan.treehouse.STORE_INSTALLED"
    }

    private fun askPin(cancel: () -> Unit, correct: () -> Unit) =
        showPad(getString(R.string.pin_enter), cancel) { pad, pin ->
            background.execute {
                val matches = gate.tryPin(pin)
                runOnUiThread {
                    when {
                        !pad.isAttachedToWindow -> Unit
                        matches -> correct()
                        else -> pad.reject(getString(R.string.pin_wrong))
                    }
                }
            }
        }

    private fun choosePin(
        message: Int = R.string.pin_choose,
        cancel: (() -> Unit)? = null,
        done: () -> Unit,
    ): Unit = showPad(getString(message), cancel, waits = false) { _, first ->
        showPad(getString(R.string.pin_repeat), cancel, waits = false) { pad, second ->
            if (first != second) {
                choosePin(R.string.pin_mismatch, cancel, done)
            } else {
                background.execute {
                    gate.setPin(first)
                    runOnUiThread { if (pad.isAttachedToWindow) done() }
                }
            }
        }
    }

    private fun showPad(
        prompt: String,
        cancel: (() -> Unit)?,
        waits: Boolean = true,
        entered: (PinPad, String) -> Unit,
    ) {
        val pad = PinPad(this, prompt, if (waits) gate::waitLeft else ({ 0L }), cancel, entered)
        onBack = cancel ?: {}
        setContentView(centered(pad))
    }

    private fun show(onBack: () -> Unit, build: LinearLayout.() -> Unit) {
        this.onBack = onBack
        setContentView(centered(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            build()
        }))
    }

    private fun centered(content: View) = ScrollView(this).apply {
        isFillViewport = true
        fitsSystemWindows = true
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            addView(content, WRAP_CONTENT, WRAP_CONTENT)
        })
    }

    private fun LinearLayout.title(value: String) = addView(TextView(context).apply {
        text = value
        textSize = 32f
        gravity = Gravity.CENTER
        setPadding(0, 0, 0, dp(24))
    })

    private fun LinearLayout.text(value: String) = addView(TextView(context).apply {
        text = value
        textSize = 18f
        setTextIsSelectable(true)
        setPadding(dp(24), 0, dp(24), dp(24))
    })

    private fun LinearLayout.button(label: Int, action: (Button) -> Unit) = addView(Button(context).apply {
        setText(label)
        textSize = 18f
        minWidth = dp(320)
        minHeight = dp(64)
        setOnClickListener { action(this) }
    })
}

fun View.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

/** A number pad of its own, so that no keyboard app has to be allowed in kids mode. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class PinPad(
    activity: Activity,
    private val prompt: String,
    private val waitLeft: () -> Long,
    cancel: (() -> Unit)?,
    private val entered: (PinPad, String) -> Unit,
) : LinearLayout(activity) {
    private var pin = ""
    private var busy = false
    private val message = TextView(context).apply {
        textSize = 24f
        gravity = Gravity.CENTER
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val dots = TextView(context).apply {
        textSize = 32f
        gravity = Gravity.CENTER
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val keys = GridLayout(context).apply { columnCount = 3 }
    private val tick = Runnable { refresh() }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        // The default width would shrink all of these to the width of the Cancel button.
        listOf(message, dots, keys).forEach { addView(it, WRAP_CONTENT, WRAP_CONTENT) }
        ('1'..'9').forEach(::digit)
        key(context.getString(R.string.delete)) { pin = pin.dropLast(1) }
        digit('0')
        key(context.getString(R.string.ok)) {
            if (PinGate.isValid(pin)) {
                busy = true
                entered(this, pin)
            }
        }
        if (cancel != null) {
            addView(Button(context).apply {
                setText(R.string.cancel)
                setOnClickListener { cancel() }
            }, WRAP_CONTENT, WRAP_CONTENT)
        }
        message.text = prompt
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refresh()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(tick)
    }

    fun reject(reason: String) {
        pin = ""
        busy = false
        message.text = reason
        refresh()
    }

    private fun digit(value: Char) = key(value.toString()) {
        if (pin.length < PinGate.MAX_LENGTH) pin += value
    }

    private fun key(label: String, press: () -> Unit) = keys.addView(Button(context).apply {
        text = label
        textSize = 22f
        setOnClickListener {
            press()
            refresh()
        }
    }, dp(112), dp(72))

    private fun refresh() {
        removeCallbacks(tick)
        val wait = waitLeft()
        val waiting = wait > 0 && !busy
        if (waiting) {
            val seconds = (wait + 999) / 1000
            message.text = context.getString(R.string.pin_wait, "%d:%02d".format(seconds / 60, seconds % 60))
            postDelayed(tick, 500)
        } else if (!keys.isEnabled && !busy) {
            message.text = prompt
        }
        keys.isEnabled = !waiting
        for (i in 0 until keys.childCount) keys.getChildAt(i).isEnabled = !waiting && !busy
        dots.text = "●".repeat(pin.length)
    }
}
