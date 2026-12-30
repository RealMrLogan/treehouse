package io.github.realmrlogan.treehouse.ui

import android.app.Activity
import android.view.View
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.PinGate
import java.util.concurrent.Executor

/** Asks for the admin PIN, or for a new one. [show] puts a page on the screen, together with what its back gesture does. */
class PinPages(
    private val activity: Activity,
    private val gate: PinGate,
    private val background: Executor,
    private val show: (page: View, back: () -> Unit) -> Unit,
) {
    fun ask(cancel: () -> Unit, correct: () -> Unit) =
        pad(R.string.pin_enter, cancel, gate::waitLeft) { pad, pin ->
            background.execute {
                val matches = gate.tryPin(pin)
                pad.ifStillThere { if (matches) correct() else pad.reject(activity.getString(R.string.pin_wrong)) }
            }
        }

    /** Without [cancel], there is no way around it. */
    fun choose(cancel: (() -> Unit)? = null, done: () -> Unit) = choose(R.string.pin_choose, cancel, done)

    private fun choose(prompt: Int, cancel: (() -> Unit)?, done: () -> Unit): Unit =
        pad(prompt, cancel) { _, first ->
            pad(R.string.pin_repeat, cancel) { pad, second ->
                if (first != second) return@pad choose(R.string.pin_mismatch, cancel, done)
                background.execute {
                    gate.setPin(first)
                    pad.ifStillThere(done)
                }
            }
        }

    private fun pad(prompt: Int, cancel: (() -> Unit)?, wait: () -> Long = { 0 }, entered: (PinPad, String) -> Unit) =
        show(centered(PinPad(activity, activity.getString(prompt), wait, cancel, entered)), cancel ?: {})

    private fun View.ifStillThere(action: () -> Unit) = activity.runOnUiThread { if (isAttachedToWindow) action() }
}
