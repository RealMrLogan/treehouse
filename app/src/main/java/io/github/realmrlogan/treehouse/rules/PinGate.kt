package io.github.realmrlogan.treehouse.rules

/**
 * Checks the admin PIN and makes repeated wrong tries wait.
 *
 * The wait is measured with the clock that starts at zero on every boot, because the date can be wrong until the device
 * is online. After a reboot, the whole wait starts again.
 */
class PinGate(private val store: Store, private val clock: Clock) {

    interface Store {
        var hash: String?
        var wrongTries: Int
        var lastWrongTry: Long
        var lastWrongBoot: Int
    }

    interface Clock {
        val sinceBoot: Long
        val bootCount: Int
    }

    val hasPin get() = store.hash != null

    /** Milliseconds until the next try is allowed, or 0. */
    fun waitLeft(): Long {
        val start = if (clock.bootCount == store.lastWrongBoot) store.lastWrongTry else 0
        return (waitAfter(store.wrongTries) - (clock.sinceBoot - start)).coerceAtLeast(0)
    }

    /** Slow on purpose: call it off the main thread. */
    @Synchronized
    fun tryPin(pin: String): Boolean {
        val hash = store.hash ?: return false
        if (waitLeft() > 0) return false
        // Counted before the check, so that switching the device off during the check does not give a free try.
        store.wrongTries += 1
        store.lastWrongTry = clock.sinceBoot
        store.lastWrongBoot = clock.bootCount
        if (!PinHash.matches(pin, hash)) {
            // The check takes a moment, and the wait should not run out during it.
            store.lastWrongTry = clock.sinceBoot
            return false
        }
        store.wrongTries = 0
        return true
    }

    @Synchronized
    fun setPin(pin: String) {
        require(isValid(pin))
        store.hash = PinHash.create(pin)
        store.wrongTries = 0
    }

    @Synchronized
    fun clear() {
        store.hash = null
        store.wrongTries = 0
    }

    companion object {
        const val MAX_LENGTH = 8
        private const val MIN_LENGTH = 4
        private const val FREE_TRIES = 5
        private const val FIRST_WAIT = 30_000L
        private const val LONGEST_WAIT = 15 * 60_000L

        fun isValid(pin: String) = pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }

        /** 30 seconds after the fifth wrong try, then twice as long each time, up to 15 minutes. */
        fun waitAfter(wrongTries: Int): Long {
            if (wrongTries < FREE_TRIES) return 0
            val doublings = (wrongTries - FREE_TRIES).coerceAtMost(10)
            return (FIRST_WAIT shl doublings).coerceAtMost(LONGEST_WAIT)
        }
    }
}
