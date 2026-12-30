package io.github.realmrlogan.treehouse

import io.github.realmrlogan.treehouse.data.Settings
import io.github.realmrlogan.treehouse.device.Lock
import io.github.realmrlogan.treehouse.device.SoundAndScreen

/** Keeps what Treehouse remembers about user mode and the lock on the device in step. */
class UserMode(
    private val settings: Settings,
    private val lock: Lock,
    private val sound: SoundAndScreen,
    private val scheduleUpdates: () -> Unit,
) {
    /** True while the device should be locked. Without a PIN, nobody could unlock it again. */
    val isWanted get() = lock.isOwner && settings.userMode && settings.hash != null

    /** Prepares the device. The activity in front then starts the lock itself. */
    fun turnOn() {
        lock.turnOn(settings.approved)
        sound.limitVolume(settings.volumeLimit)
        scheduleUpdates()
        settings.userMode = true
    }

    /** Ends it until the next restart, or for good without a PIN. */
    fun turnOff() {
        settings.userMode = false
        sound.limitVolume(100)
        lock.turnOff(returning = settings.hash != null)
    }

    fun approve(apps: Set<String>, approved: Boolean) {
        settings.approved = if (approved) settings.approved + apps else settings.approved - apps
        if (settings.userMode && lock.isOwner) lock.allow(settings.approved)
    }

    /** Lets an admin use Android's own settings, until user mode is turned on again. */
    fun allowSettings() {
        if (lock.isOwner) lock.allow(settings.approved, withSettings = true)
    }

    fun closeSettings() {
        if (lock.isOwner && settings.userMode) lock.allow(settings.approved)
    }

    var volumeLimit
        get() = settings.volumeLimit
        set(value) {
            settings.volumeLimit = value
            sound.limitVolume(value)
        }

    /** Gives up control of the device. Only a new setup brings it back. */
    fun removeOwner() {
        settings.userMode = false
        sound.limitVolume(100)
        lock.removeOwner()
    }
}
