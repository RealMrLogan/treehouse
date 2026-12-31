package io.github.realmrlogan.treehouse

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.View
import io.github.realmrlogan.treehouse.device.SelfSetup
import io.github.realmrlogan.treehouse.ui.CheckView
import io.github.realmrlogan.treehouse.ui.CommandView
import io.github.realmrlogan.treehouse.ui.Guide
import io.github.realmrlogan.treehouse.ui.GuideScreen
import io.github.realmrlogan.treehouse.ui.SettingsSketch

/**
 * The way to the first PIN: a computer hands the device over to Treehouse, or the device does so itself. [display] puts a
 * page on the screen, together with what its back gesture does, and [ready] goes on once Treehouse is in control.
 */
class SetupPages(
    private val activity: Activity,
    private val treehouse: TreehouseApp,
    private val display: (page: View, back: () -> Unit) -> Unit,
    private val ready: () -> Unit,
) {
    private enum class Page { COMPUTER, CHECKS, DEVELOPER_OPTIONS, CODE }

    private val setup = treehouse.selfSetup
    private var page = Page.COMPUTER

    /** Shows the page that is due. A visit to Android's settings may have moved things along. */
    fun show() {
        if (treehouse.lock.isOwner) return ready()
        setup.onChange = ::show
        when (val state = setup.state) {
            SelfSetup.State.Running -> showRunning()
            is SelfSetup.State.Failed -> if (state.problem == SelfSetup.Problem.ACCOUNTS) showAccounts() else showFailed()
            SelfSetup.State.Idle -> when (page) {
                Page.COMPUTER -> showComputer()
                Page.CHECKS -> showChecks()
                Page.DEVELOPER_OPTIONS -> if (hasDeveloperOptions) go(Page.CODE) else showDeveloperOptions()
                Page.CODE -> showCode()
            }
        }
    }

    /** Android may close Treehouse while an admin is in its settings. */
    fun save(state: Bundle) = state.putString(PAGE, page.name)

    fun restore(state: Bundle) {
        page = Page.entries.firstOrNull { it.name == state.getString(PAGE) } ?: return
    }

    /** Nothing may draw over the screen that comes next. */
    fun stop() {
        setup.onChange = {}
    }

    /** Continues after Android's question for the permissions. */
    fun permissionsAnswered() {
        if (hasPermissions) return go(Page.DEVELOPER_OPTIONS)
        show()
        // After two refusals, Android no longer asks. Then only its settings help.
        if (PERMISSIONS.none(activity::shouldShowRequestPermissionRationale)) {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)))
        }
    }

    private fun go(next: Page) {
        page = next
        show()
    }

    private fun showComputer() {
        lateinit var screen: GuideScreen
        screen = GuideScreen(
            activity,
            Guide(
                R.string.setup_title,
                steps = listOf(
                    R.string.setup_step_accounts,
                    R.string.setup_step_build,
                    R.string.setup_step_usb,
                    R.string.setup_step_allow,
                ),
                aside = CommandView(activity, treehouse.lock.setupCommand),
                actions = listOf(
                    Guide.Action(R.string.setup_done) {
                        if (treehouse.lock.isOwner) ready() else screen.warn(R.string.setup_not_yet)
                    },
                    Guide.Action(R.string.setup_no_computer) { go(Page.CHECKS) },
                ),
            ),
        )
        display(screen, activity::finish)
    }

    private fun showChecks() {
        val checks = CheckView(activity).apply {
            add(hasWifi, R.string.check_wifi, R.string.check_wifi_note)
            add(hasPermissions, R.string.check_permissions, R.string.check_permissions_note)
            // Android does not tell an app about all accounts, so this can only be a reminder.
            add(false, R.string.check_accounts, R.string.check_accounts_note)
        }
        lateinit var screen: GuideScreen
        val start = Guide.Action(R.string.pair_start) {
            when {
                !hasWifi -> screen.warn(R.string.check_wifi_missing)
                !hasPermissions -> activity.requestPermissions(PERMISSIONS, 0)
                else -> go(Page.DEVELOPER_OPTIONS)
            }
        }
        screen = GuideScreen(
            activity,
            Guide(R.string.pair_title, note = R.string.pair_note, aside = checks, actions = listOf(start, back(Page.COMPUTER))),
        )
        display(screen) { go(Page.COMPUTER) }
    }

    private fun showDeveloperOptions() = guide(
        previous = Page.CHECKS,
        Guide(
            R.string.pair_developer,
            progress = progress(1),
            steps = listOf(R.string.pair_developer_1, R.string.pair_developer_2, R.string.pair_come_back),
            aside = SettingsSketch(
                activity, R.string.pair_about, R.string.pair_build, R.string.pair_build_note, R.string.pair_build_tag,
            ),
            actions = listOf(
                Guide.Action(R.string.pair_open) { open(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) },
                back(Page.CHECKS),
            ),
        ),
    )

    private fun showCode() = guide(
        previous = Page.CHECKS,
        Guide(
            R.string.pair_wireless,
            progress = progress(2),
            steps = listOf(R.string.pair_wireless_1, R.string.pair_wireless_2, R.string.pair_wireless_3),
            aside = SettingsSketch(
                activity, R.string.pair_debugging, R.string.pair_device, R.string.pair_device_note, R.string.pair_device_tag,
            ),
            actions = listOf(askCode(R.string.pair_open), back(Page.CHECKS)),
        ),
    )

    private fun showRunning() = guide(
        previous = null,
        Guide(R.string.pair_running, progress = progress(3), note = R.string.pair_running_note),
    )

    private fun showFailed() = guide(
        previous = Page.CODE,
        Guide(
            R.string.pair_failed,
            note = R.string.pair_failed_note,
            steps = listOf(R.string.pair_failed_1, R.string.pair_failed_2, R.string.pair_failed_3),
            actions = listOf(askCode(R.string.pair_again), leadTo(R.string.pair_computer, Page.COMPUTER)),
        ),
    )

    private fun showAccounts() = guide(
        previous = Page.CODE,
        Guide(
            R.string.pair_accounts_title,
            note = R.string.pair_accounts_note,
            actions = listOf(
                Guide.Action(R.string.pair_accounts_open) { open(Intent(Settings.ACTION_SYNC_SETTINGS)) },
                leadTo(R.string.pair_again, Page.CODE),
            ),
        ),
    )

    private fun guide(previous: Page?, guide: Guide) =
        display(GuideScreen(activity, guide)) { if (previous != null) leave(previous) }

    private fun back(to: Page) = leadTo(R.string.back, to)

    private fun leadTo(label: Int, to: Page) = Guide.Action(label) { leave(to) }

    private fun leave(to: Page) {
        SetupService.cancel(activity)
        page = to
        // This shows the page as well.
        setup.state = SelfSetup.State.Idle
    }

    /** The code is typed on top of Android's own page, so the question for it waits in a notification. */
    private fun askCode(label: Int) = Guide.Action(label) {
        page = Page.CODE
        setup.state = SelfSetup.State.Idle
        SetupService.ask(activity)
        // Android scrolls to this row and marks it. A version without it just opens the page.
        val row = "toggle_adb_wireless"
        open(
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .putExtra(":settings:fragment_args_key", row)
                .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", row) }),
        )
    }

    private fun open(settings: Intent) = try {
        activity.startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Log.w("Treehouse", "No such settings", e)
        Unit
    }

    private fun progress(step: Int) = activity.getString(R.string.pair_progress, step, 3)

    private val hasPermissions get() =
        PERMISSIONS.all { activity.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private val hasDeveloperOptions get() =
        Settings.Global.getInt(activity.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1

    private val hasWifi get() = activity.getSystemService(ConnectivityManager::class.java)
        .run { getNetworkCapabilities(activeNetwork) }
        ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

    private companion object {
        const val PAGE = "setup_page"

        /** To show the notification, and to find the port of this device's own wireless debugging. */
        val PERMISSIONS = arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.ACCESS_LOCAL_NETWORK)
    }
}
