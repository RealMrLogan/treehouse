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
    private val wallpaper: Wallpaper,
    private val background: Executor,
    private val show: (page: View, back: () -> Unit) -> Unit,
) {
    fun ask(cancel: () -> Unit, correct: () -> Unit) =
        page(R.string.pin_enter, R.string.pin_enter_note, cancel, gate::waitLeft) { page, pin ->
            background.execute {
                val matches = gate.tryPin(pin)
                page.ifStillThere { if (matches) correct() else page.reject() }
            }
        }

    /** Without [cancel], there is no way around it. */
    fun choose(cancel: (() -> Unit)? = null, done: () -> Unit) = choose(R.string.pin_choose, cancel, done)

    private fun choose(title: Int, cancel: (() -> Unit)?, done: () -> Unit): Unit =
        page(title, R.string.pin_choose_note, cancel) { _, first ->
            page(R.string.pin_repeat, R.string.pin_repeat_note, cancel) { page, second ->
                if (first != second) return@page choose(R.string.pin_mismatch, cancel, done)
                background.execute {
                    gate.setPin(first)
                    page.ifStillThere(done)
                }
            }
        }

    private fun page(
        title: Int,
        note: Int,
        cancel: (() -> Unit)?,
        wait: () -> Long = { 0 },
        entered: (PinScreen, String) -> Unit,
    ) = show(PinScreen(activity, title, note, wallpaper, wait, cancel, entered), cancel ?: {})

    private fun View.ifStillThere(action: () -> Unit) = activity.runOnUiThread { if (isAttachedToWindow) action() }
}
