package io.github.realmrlogan.treehouse.device

import android.content.Context
import android.util.Log
import java.io.IOException
import java.security.GeneralSecurityException

private const val TAG = "Treehouse"

/**
 * Puts Treehouse in control of the device without a computer: it connects to Android's wireless debugging on this same
 * device, and runs the command there that a computer would.
 */
class SelfSetup(context: Context, private val lock: Lock) {
    enum class Problem { WRONG_CODE, NO_CODE_OPEN, NO_CONNECTION, ACCOUNTS, REFUSED }

    sealed interface State {
        data object Idle : State
        data object Running : State
        data class Failed(val problem: Problem) : State
    }

    /** What the setup screens show. Only the main thread uses it. */
    var state: State = State.Idle
        set(value) {
            field = value
            onChange()
        }

    /** Runs after every change of [state]. */
    var onChange: () -> Unit = {}

    private val debugging = WirelessDebugging(context)

    /** Takes a while, so it needs a thread of its own. Returns null once Treehouse is in control. */
    fun run(code: String): Problem? {
        val adb = Adb()
        try {
            val pairing = debugging.pairingPort() ?: return Problem.NO_CODE_OPEN
            if (!pair(adb, pairing, code)) return Problem.WRONG_CODE
            val port = debugging.commandPort() ?: return Problem.NO_CONNECTION
            val answer = adb.run(port, lock.ownerCommand)
            Log.i(TAG, answer)
            if (!lock.isOwner) return if ("account" in answer) Problem.ACCOUNTS else Problem.REFUSED
            stopDebugging(adb, port)
            return null
        } catch (e: IOException) {
            Log.w(TAG, "No connection", e)
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "No connection", e)
        }
        return Problem.NO_CONNECTION
    }

    /** Android does not say that a code was wrong. It just hangs up. */
    private fun pair(adb: Adb, port: Int, code: String) = try {
        adb.pair(port, code)
        true
    } catch (e: IOException) {
        Log.w(TAG, "Not paired", e)
        false
    } catch (e: GeneralSecurityException) {
        Log.w(TAG, "Not paired", e)
        false
    }

    /** From here on, the device does not have to stay open to the network. This also ends the connection. */
    private fun stopDebugging(adb: Adb, port: Int) = try {
        adb.run(port, "settings put global adb_wifi_enabled 0")
        Unit
    } catch (e: IOException) {
        Log.i(TAG, "Wireless debugging is off", e)
        Unit
    }
}
