package io.github.realmrlogan.treehouse

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.window.OnBackInvokedDispatcher
import io.github.realmrlogan.treehouse.rules.HomeLayout
import io.github.realmrlogan.treehouse.rules.Look
import io.github.realmrlogan.treehouse.rules.StoreApp
import io.github.realmrlogan.treehouse.rules.StoreShelves
import io.github.realmrlogan.treehouse.rules.mayUpdate
import io.github.realmrlogan.treehouse.ui.AdminTab
import io.github.realmrlogan.treehouse.ui.BrightnessControls
import io.github.realmrlogan.treehouse.ui.Colors
import io.github.realmrlogan.treehouse.ui.ControlColors
import io.github.realmrlogan.treehouse.ui.CustomizeScreen
import io.github.realmrlogan.treehouse.ui.HomeItem
import io.github.realmrlogan.treehouse.ui.HomeScreen
import io.github.realmrlogan.treehouse.ui.IconShaper
import io.github.realmrlogan.treehouse.ui.Icons
import io.github.realmrlogan.treehouse.ui.IdleTimer
import io.github.realmrlogan.treehouse.ui.PinPages
import io.github.realmrlogan.treehouse.ui.StoreDownloads
import io.github.realmrlogan.treehouse.ui.StoreScreen
import io.github.realmrlogan.treehouse.ui.StoreState
import io.github.realmrlogan.treehouse.ui.Wallpaper
import io.github.realmrlogan.treehouse.ui.load
import java.util.concurrent.Executors

private const val ADMIN_MINUTES = 5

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
    private val pin by lazy { PinPages(this, treehouse.gate, wallpaper, background, ::show) }
    private val setup by lazy { SetupPages(this, treehouse, ::showSetupPage, ready = ::startFirstPin) }
    private val admin: AdminPages by lazy { AdminPages(this, treehouse, pin, icons, background, network, adminHost) }

    /** What the home screen showed last. It is there again at once, while the apps are read anew. */
    private var lastHome: Pair<Look, List<HomeItem>>? = null

    /** True while an admin is in Android's settings and will come back. */
    private var isInSettings = false
    private val adminTimer = IdleTimer(ADMIN_MINUTES * 60_000L, ::closeAdmin)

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
        savedInstanceState?.let(setup::restore)
    }

    override fun onSaveInstanceState(state: Bundle) {
        super.onSaveInstanceState(state)
        setup.save(state)
    }

    override fun onStart() {
        super.onStart()
        if (isInSettings) {
            isInSettings = false
            userMode.closeSettings()
            admin.show(AdminTab.DEVICE)
        } else {
            showFirstScreen()
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        adminTimer.restart()
    }

    /** The Home button brings a user back from any screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isInSettings = false
        showFirstScreen()
    }

    override fun onResume() {
        super.onResume()
        // Only now: Android can start with an old press of the Home button before it delivers the tap on Treehouse's icon.
        if (isPassingThrough) return openNormalLauncher()
        // Android refuses to lock an activity that is not in front, so this waits until now.
        if (userMode.isWanted) startUserMode()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        onTurn()
    }

    override fun onStop() {
        super.onStop()
        // Admin mode never stays open behind another app. Only the way back from the settings leads into it again.
        val timer = isInSettings
        show(View(this)) {}
        if (timer) adminTimer.start()
    }

    override fun onDestroy() {
        super.onDestroy()
        adminTimer.stop()
        setup.stop()
        background.shutdown()
        network.shutdown()
        downloads.close()
        icons.close()
    }

    private fun show(screen: View, back: () -> Unit) {
        onBack = back
        onStoreChange = {}
        onTurn = {}
        adminTimer.stop()
        setContentView(screen)
    }

    /** After an exit, the Home button passes through here on its way to the normal launcher. */
    private val isPassingThrough get() =
        lock.isOwner && treehouse.gate.hasPin && !settings.userMode && intent.hasCategory(Intent.CATEGORY_HOME)

    private fun showFirstScreen(): Unit = when {
        !lock.isOwner -> setup.show()
        // Never lock the device before there is a PIN to unlock it.
        !treehouse.gate.hasPin -> pin.choose {
            SetupService.cancel(this)
            enterUserMode()
        }
        settings.userMode -> showHome()
        isPassingThrough -> show(View(this)) {}
        else -> pin.ask(cancel = ::leave) { admin.show() }
    }

    /** Treehouse is in control of the device now. */
    private fun startFirstPin() {
        setup.stop()
        showFirstScreen()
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
        openNormalLauncher()
    }

    private fun openNormalLauncher() {
        // Or the next tap on Treehouse's icon would still look like the Home button, and lead straight back.
        intent = Intent(this, MainActivity::class.java)
        lock.openNormalLauncher()
    }

    private fun showSetupPage(page: View, back: () -> Unit) {
        show(page, back)
        onTurn = setup::show
    }

    override fun onRequestPermissionsResult(request: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(request, permissions, results)
        // Empty when the question was interrupted, such as by turning the device.
        if (results.isNotEmpty()) setup.permissionsAnswered()
    }

    private fun showHome() {
        val screen = HomeScreen(this, settings.look, wallpaper, object : HomeScreen.Actions {
            override fun open(id: String) = when (id) {
                HomeLayout.STORE -> showStore()
                HomeLayout.CUSTOMIZE -> showCustomize()
                else -> treehouse.apps.open(id)
            }

            override fun admin() = pin.ask(cancel = ::showHome) { admin.show() }

            override fun brightness(): View {
                val accent = settings.look.accent.color
                val colors = ControlColors(Color.WHITE, accent, Colors.QUIET_BUTTON)
                return BrightnessControls(this@MainActivity, R.string.brightness, treehouse.sound, colors)
            }

            override fun moved(layout: HomeLayout) {
                settings.layout = layout
            }
        })
        show(screen, back = screen::closeBrightness)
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
        val screen = StoreScreen(this, settings.look.accent, icons, ::storeState, ::act, back = ::showHome)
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
                        hasUpdate = ::hasUpdate,
                    )
                },
            )
        }
    }

    private fun isInstalled(app: StoreApp) = treehouse.installer.installedVersion(app.packageName) != null

    private fun hasUpdate(app: StoreApp) =
        mayUpdate(app.packageName, app.version, treehouse.installer.installedVersion(app.packageName), settings.approved)

    private fun act(app: StoreApp, state: StoreState) =
        if (state == StoreState.Open) treehouse.apps.open(app.packageName) else downloads.start(app)

    private fun storeState(app: StoreApp, isOnline: Boolean) = when (val state = downloads.state(app.packageName)) {
        StoreDownloads.State.Waiting -> StoreState.Busy(null)
        is StoreDownloads.State.Downloading -> StoreState.Busy(state.percent)
        StoreDownloads.State.Installing -> StoreState.Busy(100)
        else -> when {
            isInstalled(app) && !(isOnline && hasUpdate(app)) -> StoreState.Open
            !isOnline -> StoreState.Offline
            state == StoreDownloads.State.Failed -> StoreState.Failed
            isInstalled(app) -> StoreState.Update
            else -> StoreState.Get
        }
    }

    /** Shows the last catalog at once, then the current one. Null means that there is neither. */
    private fun loadStore(screen: View, show: (List<StoreApp>?) -> Unit) {
        network.load(screen, treehouse.store::savedApps) { if (it != null) show(it) }
        network.load(screen, treehouse.store::apps, show)
    }

    private val adminHost: AdminPages.Host = object : AdminPages.Host {
        override fun showAdminPage(page: View, tab: AdminTab) {
            show(page, back = ::enterUserMode)
            onTurn = { admin.show(tab) }
            adminTimer.start()
        }

        override fun loadStore(page: View, show: (List<StoreApp>?) -> Unit) = this@MainActivity.loadStore(page, show)
        override fun enterUserMode() = this@MainActivity.enterUserMode()
        override fun leave() = this@MainActivity.leave()

        override fun openWifi() {
            isInSettings = true
            userMode.allowSettings()
            treehouse.apps.openWifiSettings()
        }
    }

    /** Closes admin mode after a while without a touch, even if the admin left it for Android's settings. */
    private fun closeAdmin() {
        if (!isInSettings) return enterUserMode()
        isInSettings = false
        userMode.closeSettings()
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
