package io.github.realmrlogan.treehouse

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.window.OnBackInvokedDispatcher
import io.github.realmrlogan.treehouse.data.SelfUpdate
import io.github.realmrlogan.treehouse.device.App
import io.github.realmrlogan.treehouse.rules.HomeLayout
import io.github.realmrlogan.treehouse.rules.Look
import io.github.realmrlogan.treehouse.rules.StoreApp
import io.github.realmrlogan.treehouse.rules.StoreShelves
import io.github.realmrlogan.treehouse.ui.CustomizeScreen
import io.github.realmrlogan.treehouse.ui.HomeItem
import io.github.realmrlogan.treehouse.ui.HomeScreen
import io.github.realmrlogan.treehouse.ui.IconShaper
import io.github.realmrlogan.treehouse.ui.Icons
import io.github.realmrlogan.treehouse.ui.PinPages
import io.github.realmrlogan.treehouse.ui.StoreApprovalScreen
import io.github.realmrlogan.treehouse.ui.StoreDownloads
import io.github.realmrlogan.treehouse.ui.StoreScreen
import io.github.realmrlogan.treehouse.ui.StoreState
import io.github.realmrlogan.treehouse.ui.Wallpaper
import io.github.realmrlogan.treehouse.ui.button
import io.github.realmrlogan.treehouse.ui.dp
import io.github.realmrlogan.treehouse.ui.page
import io.github.realmrlogan.treehouse.ui.text
import io.github.realmrlogan.treehouse.ui.title
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** Decides which screen is in front, and starts the lock. The screens themselves know nothing of each other. */
class MainActivity : Activity() {
    private val lock get() = treehouse.lock
    private val settings get() = treehouse.settings
    private val userMode get() = treehouse.userMode

    private val background = Executors.newSingleThreadExecutor()

    /** Apart from the other one, so that a slow connection never holds up the PIN. */
    private val network = Executors.newSingleThreadExecutor()

    private lateinit var icons: Icons
    private lateinit var wallpaper: Wallpaper
    private lateinit var downloads: StoreDownloads
    private val pin by lazy { PinPages(this, treehouse.gate, background, ::show) }

    /** What the home screen showed last. It is there again at once, while the apps are read anew. */
    private var lastHome: Pair<Look, List<HomeItem>>? = null

    /** Runs when the back gesture is used. Each screen brings its own. */
    private var onBack: () -> Unit = {}

    /** Runs when a download got further or an app was installed. */
    private var onStoreChange: () -> Unit = {}

    /** Runs when the device was turned, for a screen that is laid out anew for that. */
    private var onTurn: () -> Unit = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        icons = Icons(treehouse.store, resources)
        wallpaper = Wallpaper(resources)
        downloads = StoreDownloads(this, treehouse.store) { onStoreChange() }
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
        // Android refuses to lock an activity that is not in front, so this waits until now.
        if (userMode.isWanted) startUserMode()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        onTurn()
    }

    override fun onStop() {
        super.onStop()
        // Admin mode never stays open behind another app.
        show(View(this)) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        background.shutdown()
        network.shutdown()
        downloads.close()
        icons.close()
    }

    private fun show(screen: View, back: () -> Unit) {
        onBack = back
        onStoreChange = {}
        onTurn = {}
        setContentView(screen)
    }

    private fun showFirstScreen(): Unit = when {
        !lock.isOwner -> showSetup()
        // Never lock the device before there is a PIN to unlock it.
        !treehouse.gate.hasPin -> pin.choose { enterUserMode() }
        settings.userMode -> showHome()
        // After an exit, the Home button passes through here on its way to the normal launcher.
        intent.hasCategory(Intent.CATEGORY_HOME) -> lock.openNormalLauncher()
        else -> pin.ask(cancel = ::leave) { showAdmin() }
    }

    private fun enterUserMode() {
        startUserMode()
        showHome()
    }

    private fun startUserMode() {
        userMode.turnOn()
        val state = getSystemService(ActivityManager::class.java).lockTaskModeState
        if (state == ActivityManager.LOCK_TASK_MODE_NONE) startLockTask()
    }

    private fun leave() {
        userMode.turnOff()
        lock.openNormalLauncher()
    }

    private fun showSetup() = show(
        page(this) {
            title(getString(R.string.setup_title))
            text(getString(R.string.setup_text, lock.setupCommand))
            button(R.string.setup_exit) { lock.openNormalLauncher() }
        },
        back = ::finish,
    )

    private fun showHome() {
        val screen = HomeScreen(this, settings.look, wallpaper, object : HomeScreen.Actions {
            override fun open(id: String) = when (id) {
                HomeLayout.STORE -> showStore()
                HomeLayout.CUSTOMIZE -> showCustomize()
                else -> treehouse.apps.open(id)
            }

            override fun admin() = pin.ask(cancel = ::showHome) { showAdmin() }

            override fun moved(layout: HomeLayout) {
                settings.layout = layout
            }
        })
        show(screen) {}
        onTurn = ::showHome
        // Lock mode leaves this bar empty.
        window.insetsController?.hide(WindowInsets.Type.statusBars())
        // Again after every download, to add the new app.
        onStoreChange = { fill(screen) }
        fill(screen)
    }

    private fun fill(screen: HomeScreen) {
        val look = screen.look
        val show = { items: List<HomeItem> -> screen.show(items, settings.layout.arranged(items.map { it.id })) }
        lastHome?.let { (known, items) -> if (known == look) show(items) }
        val shaper = IconShaper(resources, look, screen.largestIcon)
        background.load(screen, { homeItems(shaper) }) { items ->
            lastHome = look to items
            show(items)
        }
    }

    private fun homeItems(shaper: IconShaper) =
        treehouse.apps.installed()
            .filter { it.packageName in settings.approved }
            .map { HomeItem(it.packageName, it.name, shaper.app(it.icon)) } +
            HomeItem(HomeLayout.STORE, getString(R.string.store), shaper.store()) +
            HomeItem(HomeLayout.CUSTOMIZE, getString(R.string.customize), shaper.customize())

    private fun showCustomize() {
        lateinit var screen: CustomizeScreen
        screen = CustomizeScreen(this, settings.look, wallpaper, done = ::showHome) { look ->
            settings.look = look
            preview(look, screen)
        }
        show(screen, back = ::showHome)
        onTurn = ::showCustomize
        preview(settings.look, screen)
    }

    private fun preview(look: Look, screen: CustomizeScreen) {
        val home = HomeScreen(this, look, wallpaper)
        screen.preview.show(home)
        fill(home)
    }

    private fun showStore() {
        val screen = StoreScreen(this, settings.look.accent, icons, ::storeState, ::getOrOpen, back = ::showHome)
        show(screen, back = ::showHome)
        onTurn = ::showStore
        onStoreChange = screen::refresh
        loadStore(screen) { apps ->
            screen.show(
                apps?.let { all ->
                    StoreShelves(
                        all.filter { it.packageName in settings.approved },
                        isMine = { isInstalled(it) || downloads.state(it.packageName) != null },
                        isNew = { settings.isNewlyApproved(it.packageName) && !isInstalled(it) },
                    )
                },
            )
        }
    }

    private fun isInstalled(app: StoreApp) = treehouse.installer.installedVersion(app.packageName) != null

    private fun getOrOpen(app: StoreApp) =
        if (isInstalled(app)) treehouse.apps.open(app.packageName) else downloads.start(app)

    private fun storeState(app: StoreApp, isOnline: Boolean) = when (val state = downloads.state(app.packageName)) {
        StoreDownloads.State.Waiting -> StoreState.Busy(null)
        is StoreDownloads.State.Downloading -> StoreState.Busy(state.percent)
        StoreDownloads.State.Installing -> StoreState.Busy(100)
        else -> when {
            isInstalled(app) -> StoreState.Open
            !isOnline -> StoreState.Offline
            state == StoreDownloads.State.Failed -> StoreState.Failed
            else -> StoreState.Get
        }
    }

    /** Shows the last catalog at once, then the current one. Null means that there is neither. */
    private fun loadStore(screen: View, show: (List<StoreApp>?) -> Unit) {
        network.load(screen, treehouse.store::savedApps) { if (it != null) show(it) }
        network.load(screen, treehouse.store::apps, show)
    }

    private fun showStoreApproval() {
        val screen = StoreApprovalScreen(this, icons, back = ::showAdmin, { settings.approved }, userMode::approve)
        show(screen, back = ::showAdmin)
        loadStore(screen, screen::show)
    }

    private fun showApps() {
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val screen = page(this) {
            title(getString(R.string.admin_apps))
            text(getString(R.string.apps_text))
            addView(list)
            button(R.string.done) { showAdmin() }
        }
        show(screen, back = ::showAdmin)
        background.load(screen, treehouse.apps::installed) { apps -> apps.forEach { list.addView(approval(it)) } }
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
        setOnCheckedChangeListener { _, checked -> userMode.approve(setOf(app.packageName), checked) }
    }

    /** Runs [read] on this executor, and drops its result if [screen] is gone by then. */
    private fun <T> Executor.load(screen: View, read: () -> T, show: (T) -> Unit) = execute {
        val result = read()
        runOnUiThread { if (screen.isAttachedToWindow) show(result) }
    }

    private fun showAdmin(): Unit = show(
        page(this) {
            title(getString(R.string.admin_title))
            button(R.string.admin_back) { enterUserMode() }
            button(R.string.admin_apps) { showApps() }
            button(R.string.admin_store) { showStoreApproval() }
            button(R.string.admin_pin) { pin.choose(cancel = ::showAdmin) { showAdmin() } }
            button(R.string.admin_update) { update(it) }
            button(R.string.admin_exit) { leave() }
            button(R.string.admin_remove) { confirmRemove() }
            text(getString(R.string.version, BuildConfig.VERSION_NAME))
        },
        back = ::enterUserMode,
    )

    private fun update(button: Button) {
        button.isEnabled = false
        button.setText(R.string.update_checking)
        network.load(button, treehouse.selfUpdate::run) { result ->
            button.setText(
                when (result) {
                    SelfUpdate.Result.LATEST -> R.string.update_latest
                    SelfUpdate.Result.INSTALLING -> R.string.update_running
                    SelfUpdate.Result.FAILED -> R.string.update_no_answer
                },
            )
        }
    }

    private fun confirmRemove() {
        AlertDialog.Builder(this)
            .setTitle(R.string.remove_title)
            .setMessage(R.string.remove_text)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.remove_confirm) { _, _ ->
                pin.ask(cancel = ::showAdmin) {
                    userMode.removeOwner()
                    treehouse.gate.clear()
                    lock.openNormalLauncher()
                }
            }
            .show()
    }
}
