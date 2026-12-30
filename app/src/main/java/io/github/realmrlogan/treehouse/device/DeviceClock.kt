package io.github.realmrlogan.treehouse.device

import android.content.Context
import android.os.SystemClock
import android.provider.Settings.Global
import io.github.realmrlogan.treehouse.rules.PinGate

class DeviceClock(private val context: Context) : PinGate.Clock {
    override val sinceBoot get() = SystemClock.elapsedRealtime()
    override val bootCount get() = Global.getInt(context.contentResolver, Global.BOOT_COUNT, 0)
}
