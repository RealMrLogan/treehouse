package io.github.realmrlogan.treehouse.ui

import android.os.Handler
import android.os.Looper

/** Runs [action] on the main thread once nobody has called [restart] for [delay] milliseconds. */
class IdleTimer(private val delay: Long, private val action: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private val run = Runnable {
        isRunning = false
        action()
    }
    private var isRunning = false

    fun start() {
        stop()
        isRunning = true
        handler.postDelayed(run, delay)
    }

    /** Does nothing while the timer is stopped. */
    fun restart() {
        if (isRunning) start()
    }

    fun stop() {
        isRunning = false
        handler.removeCallbacks(run)
    }
}
