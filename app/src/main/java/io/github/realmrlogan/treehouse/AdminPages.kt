package io.github.realmrlogan.treehouse

import android.app.Activity
import android.app.AlertDialog
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.Button
import android.widget.ImageView
import io.github.realmrlogan.treehouse.data.SelfUpdate
import io.github.realmrlogan.treehouse.device.App
import io.github.realmrlogan.treehouse.rules.AdminApp
import io.github.realmrlogan.treehouse.rules.AdminFilter
import io.github.realmrlogan.treehouse.rules.Look
import io.github.realmrlogan.treehouse.rules.StoreApp
import io.github.realmrlogan.treehouse.ui.AdminAppsPage
import io.github.realmrlogan.treehouse.ui.AdminDevicePage
import io.github.realmrlogan.treehouse.ui.AdminScreen
import io.github.realmrlogan.treehouse.ui.AdminSoundPage
import io.github.realmrlogan.treehouse.ui.AdminTab
import io.github.realmrlogan.treehouse.ui.IconShaper
import io.github.realmrlogan.treehouse.ui.Icons
import io.github.realmrlogan.treehouse.ui.PinPages
import io.github.realmrlogan.treehouse.ui.dp
import io.github.realmrlogan.treehouse.ui.load
import io.github.realmrlogan.treehouse.ui.whenShown
import java.util.concurrent.Executor

/** Everything behind the admin PIN. [host] shows the pages and leads out of them. */
class AdminPages(
    private val activity: Activity,
    private val treehouse: TreehouseApp,
    private val pin: PinPages,
    private val icons: Icons,
    private val background: Executor,
    private val network: Executor,
    private val host: Host,
) {
    interface Host {
        fun showAdminPage(page: View, tab: AdminTab)
        fun loadStore(page: View, show: (List<StoreApp>?) -> Unit)
        fun enterUserMode()
        fun openWifi()
        fun leave()
    }

    private val settings = treehouse.settings
    private val userMode = treehouse.userMode

    fun show(tab: AdminTab = AdminTab.APPS) {
        val page = when (tab) {
            AdminTab.APPS -> apps()
            AdminTab.SOUND_AND_SCREEN -> soundAndScreen()
            AdminTab.DEVICE -> AdminDevicePage(activity, BuildConfig.VERSION_NAME, deviceActions)
        }
        host.showAdminPage(AdminScreen(activity, tab, page, open = ::show, leave = host::enterUserMode), tab)
    }

    private fun apps(): View {
        val seen = settings.seenApps
        var installed: List<App>? = null
        var installedIcons = emptyMap<String, Drawable>()
        var store = emptyMap<String, StoreApp>()

        fun showIcon(view: ImageView, app: AdminApp) {
            val known = installedIcons[app.packageName]
            val fromStore = store[app.packageName]
            if (known == null && fromStore != null) {
                icons.load(view, fromStore, view::setImageDrawable)
            } else {
                view.tag = null
                view.setImageDrawable(known)
            }
        }

        val page = AdminAppsPage(activity, ::showIcon, settings::approved, userMode::approve)

        // The two lists arrive one after the other. The store's own can take as long as the connection does.
        fun merge() {
            val names = installed?.associate { it.packageName to it.name } ?: return
            page.show(AdminFilter.merge(names, store.values.toList(), seen))
        }

        page.whenShown {
            background.load(page, ::installedWithIcons) { apps ->
                installed = apps.keys.toList()
                installedIcons = apps.mapKeys { it.key.packageName }
                merge()
            }
            host.loadStore(page) { apps ->
                store = apps.orEmpty().associateBy { it.packageName }
                merge()
                // Without the store's list, all of its apps would count as new the next time.
                if (apps != null) {
                    settings.seenApps = seen.orEmpty() + store.keys + installed.orEmpty().map { it.packageName }
                }
            }
        }
        return page
    }

    private fun installedWithIcons(): Map<App, Drawable> {
        val resources = activity.resources
        val shaper = IconShaper(resources, Look(), resources.dp(46))
        return treehouse.apps.installed().associateWith { BitmapDrawable(resources, shaper.app(it.icon)) }
    }

    private fun soundAndScreen() = AdminSoundPage(
        activity,
        volume = AdminSoundPage.Slider(userMode.volumeLimit) { percent, isFinal ->
            if (isFinal) userMode.volumeLimit = percent
        },
        brightness = AdminSoundPage.Slider(treehouse.sound.brightness) { percent, _ ->
            treehouse.sound.brightness = percent
        },
    )

    private val deviceActions = object : AdminDevicePage.Actions {
        override fun openWifi() = host.openWifi()
        override fun changePin() = pin.choose(cancel = ::showDevice, done = ::showDevice)
        override fun update(button: Button) = this@AdminPages.update(button)
        override fun exit() = host.leave()
        override fun stopLocking() = confirmStop()
    }

    private fun showDevice() = show(AdminTab.DEVICE)

    private fun update(button: Button) {
        button.isEnabled = false
        button.setText(R.string.update_checking)
        network.load(button, treehouse.selfUpdate::run) { result ->
            button.isEnabled = result == SelfUpdate.Result.FAILED
            button.setText(
                when (result) {
                    SelfUpdate.Result.LATEST -> R.string.update_latest
                    SelfUpdate.Result.INSTALLING -> R.string.update_running
                    SelfUpdate.Result.FAILED -> R.string.update_no_answer
                },
            )
        }
    }

    private fun confirmStop() {
        AlertDialog.Builder(activity)
            .setTitle(R.string.remove_title)
            .setMessage(R.string.remove_text)
            .setNegativeButton(R.string.remove_cancel, null)
            .setPositiveButton(R.string.admin_stop) { _, _ -> pin.ask(cancel = ::showDevice, correct = ::stopLocking) }
            .show()
    }

    private fun stopLocking() {
        userMode.removeOwner()
        treehouse.gate.clear()
        treehouse.lock.openNormalLauncher()
    }
}
