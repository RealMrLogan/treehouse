package io.github.realmrlogan.treehouse

import android.app.Application
import android.content.ComponentName
import android.content.Context
import io.github.realmrlogan.treehouse.data.SelfUpdate
import io.github.realmrlogan.treehouse.data.Settings
import io.github.realmrlogan.treehouse.data.Store
import io.github.realmrlogan.treehouse.device.Apps
import io.github.realmrlogan.treehouse.device.DeviceClock
import io.github.realmrlogan.treehouse.device.Installer
import io.github.realmrlogan.treehouse.device.Lock
import io.github.realmrlogan.treehouse.device.SelfSetup
import io.github.realmrlogan.treehouse.device.SoundAndScreen
import io.github.realmrlogan.treehouse.rules.PinGate

/** Creates the parts of Treehouse and connects them, once for all of its screens, receivers and jobs. */
class TreehouseApp : Application() {
    private val clock by lazy { DeviceClock(this) }
    val settings by lazy { Settings(this, clock) }
    val gate by lazy { PinGate(settings, clock) }
    private val admin by lazy { ComponentName(this, AdminReceiver::class.java) }
    val lock by lazy {
        Lock(
            this,
            admin,
            home = ComponentName(this, MainActivity::class.java),
            updates = ComponentName(this, UpdateActivity::class.java),
            apps,
        )
    }
    val selfSetup by lazy { SelfSetup(this, lock) }
    val sound by lazy { SoundAndScreen(this, admin) }
    val userMode by lazy { UserMode(settings, lock, sound) { SelfUpdateJob.schedule(this) } }
    val apps by lazy { Apps(this) }
    val installer by lazy { Installer(this) }
    val store by lazy { Store(this, installer) }
    val selfUpdate by lazy { SelfUpdate(this, installer) }
}

val Context.treehouse get() = applicationContext as TreehouseApp
