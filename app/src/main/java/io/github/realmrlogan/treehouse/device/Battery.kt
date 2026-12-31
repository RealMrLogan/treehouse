package io.github.realmrlogan.treehouse.device

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/** What Android says about the battery in [state], its ACTION_BATTERY_CHANGED. */
class Battery(state: Intent) {
    /** In percent. */
    val level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 /
        state.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val isCharging = state.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0

    companion object {
        /** Android keeps the last state for everyone who asks. */
        fun now(context: Context) =
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::Battery)
    }
}
