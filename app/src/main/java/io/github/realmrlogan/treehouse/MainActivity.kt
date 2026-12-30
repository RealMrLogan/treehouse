package io.github.realmrlogan.treehouse

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
import android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS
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
    private lateinit var icons: Icons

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
        icons = Icons(store, resources)
        registerReceiver(installed, IntentFilter(ACTION_INSTALLED), RECEIVER_NOT_EXPORTED)
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { onBack() }
    }

    override fun onStart() {
        super.onStart()
        showFirstScreen()
    }

    /** The Home button brings a user back from any screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        showFirstScreen()
    }

    override fun onResume() {
        super.onResume()
        if (lock.isOwner) SetupService.cancel(this)
        // Android refuses to lock an activity that is not in front, so this waits until now.
        if (lock.isOwner && settings.userMode && gate.hasPin) startUserMode()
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
        icons.close()
    }

    private fun showFirstScreen(): Unit = when {
        !lock.isOwner -> showSetup()
        // Never lock the device before there is a PIN to unlock it.
        !gate.hasPin -> choosePin { enterUserMode() }
        settings.userMode -> showHome()
        // After an exit, the Home button passes through here on its way to the normal launcher.
        intent.hasCategory(Intent.CATEGORY_HOME) -> lock.openNormalLauncher()
        else -> askPin(cancel = ::leave) { showAdmin() }
    }

    private fun enterUserMode() {
        startUserMode()
        showHome()
    }

    private fun startUserMode() {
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
        button(R.string.setup_no_computer) { showPairing() }
        button(R.string.setup_exit) { lock.openNormalLauncher() }
    }

    private fun showPairing(note: Int = R.string.pair_text): Unit = show(onBack = ::showSetup) {
        title(getString(R.string.pair_title))
        text(getString(note))
        button(R.string.pair_about) { openSettings(ACTION_DEVICE_INFO_SETTINGS) }
        button(R.string.pair_developer) {
            if (mayPair()) askCode() else requestPermissions(SetupService.PERMISSIONS, 0)
        }
        button(R.string.back) { showSetup() }
    }

    private fun mayPair() =
        SetupService.PERMISSIONS.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun askCode() {
        SetupService.ask(this)
        openSettings(ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
    }

    private fun openSettings(action: String) = try {
        startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No such settings", e)
    }

    override fun onRequestPermissionsResult(request: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(request, permissions, results)
        if (results.isEmpty()) return
        if (mayPair()) askCode() else showPairing(R.string.pair_permission)
    }

    private fun showHome() {
        onBack = {}
        val screen = HomeScreen(
            this,
            admin = { askPin(cancel = ::showHome) { showAdmin() } },
            store = ::showStore,
        ) { Apps(this).open(it.packageName) }
        setContentView(screen)
        // Again after every download, to add the new app.
        refresh = { loadApps(screen) { apps -> screen.show(apps.filter { it.packageName in settings.approved }) } }
        refresh()
    }

    private fun showStore() {
        onBack = ::showHome
        val installer = Installer(this)
        val screen = StoreScreen(
            this,
            icons,
            back = ::showHome,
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
        loadStore(screen) { apps -> screen.show(apps?.filter { it.packageName in settings.approved }) }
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
        // The home screen only cares about finished downloads.
        if (state == null || contentIsStore()) refresh()
    }

    private fun contentIsStore() = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) is StoreScreen

    /** Shows the last catalog at once, then the current one. Null means that there is neither. */
    private fun loadStore(screen: View, show: (List<StoreApp>?) -> Unit) = network.execute {
        fun send(apps: List<StoreApp>?) = runOnUiThread { if (screen.isAttachedToWindow) show(apps) }
        store.savedApps()?.let(::send)
        send(store.apps())
    }

    private fun showStoreApproval() {
        onBack = ::showAdmin
        val screen = StoreApprovalScreen(this, icons, back = ::showAdmin, approved = { settings.approved }) { names, approve ->
            approve(names, approve)
        }
        setContentView(screen)
        loadStore(screen, screen::show)
    }

    private fun approve(names: Set<String>, approve: Boolean) {
        settings.approved = if (approve) settings.approved + names else settings.approved - names
        if (settings.userMode) lock.allowApproved()
    }

    private fun showApps() = show(onBack = ::showAdmin) {
        title(getString(R.string.admin_apps))
        text(getString(R.string.apps_text))
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(list)
        button(R.string.done) { showAdmin() }
        loadApps(list) { apps ->
            apps.forEach { list.addView(approval(it)) }
        }
    }

    private fun approval(app: App) = CheckBox(this).apply {
        text = app.name
        textSize = 20f
        minWidth = dp(320)
        minHeight = dp(64)
        compoundDrawablePadding = dp(16)
        app.icon.setBounds(0, 0, dp(48), dp(48))
        setCompoundDrawablesRelative(app.icon, null, null, null)
        isChecked = app.packageName in settings.approved
        setOnCheckedChangeListener { _, checked -> approve(setOf(app.packageName), checked) }
    }

    /** Reads the installed apps in the background, and drops the result if [screen] is gone by then. */
    private fun loadApps(screen: View, show: (List<App>) -> Unit) = background.execute {
        val apps = Apps(this).installed()
        runOnUiThread { if (screen.isAttachedToWindow) show(apps) }
    }

    private fun showAdmin(): Unit = show(onBack = ::enterUserMode) {
        title(getString(R.string.admin_title))
        button(R.string.admin_back) { enterUserMode() }
        button(R.string.admin_apps) { showApps() }
        button(R.string.admin_store) { showStoreApproval() }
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

/** A number pad of its own, so that no keyboard app has to be allowed in user mode. */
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
