package io.github.realmrlogan.treehouse.rules

/** Decides when to say that the battery is low: once at each step on the way down, until the device was charged. */
class BatteryWarnings {
    /** The lowest step that users already know of. */
    private var known = NONE

    /** True if a warning is due now. While nobody [sees] the screen, it waits. */
    fun isDue(level: Int, isCharging: Boolean, sees: Boolean): Boolean {
        val step = STEPS.firstOrNull { level <= it } ?: NONE
        if (isCharging) {
            // Unplugged again below a step, the device does not repeat it, but the next one down still counts.
            known = step
            return false
        }
        if (!sees || step >= known) return false
        known = step
        return true
    }

    companion object {
        /** In percent, lowest first. */
        val STEPS = listOf(5, 15)
        private const val NONE = 101
    }
}
