package io.github.realmrlogan.treehouse.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import io.github.realmrlogan.treehouse.rules.HomeLayout
import io.github.realmrlogan.treehouse.rules.Look
import io.github.realmrlogan.treehouse.rules.PinGate

/** What Treehouse remembers. Every write reaches the disk before it returns, so pulling the power loses nothing. */
class Settings(context: Context, private val clock: PinGate.Clock) : PinGate.Store {
    private val prefs = context.getSharedPreferences("treehouse", Context.MODE_PRIVATE)

    override var hash: String?
        get() = prefs.getString("pin", null)
        set(value) = save { putString("pin", value) }

    override var wrongTries: Int
        get() = prefs.getInt("wrong_tries", 0)
        set(value) = save { putInt("wrong_tries", value) }

    override var lastWrongTry: Long
        get() = prefs.getLong("last_wrong_try", 0)
        set(value) = save { putLong("last_wrong_try", value) }

    override var lastWrongBoot: Int
        get() = prefs.getInt("last_wrong_boot", 0)
        set(value) = save { putInt("last_wrong_boot", value) }

    /**
     * True while the device should be locked. An admin's exit counts only until the next restart, because it is stored
     * with the number of that boot.
     */
    var userMode: Boolean
        get() = prefs.getInt("exit_boot", NEVER) != clock.bootCount
        set(value) = save { putInt("exit_boot", if (value) NEVER else clock.bootCount) }

    /** Package names of the apps an admin approved. */
    var approved: Set<String>
        get() = prefs.getStringSet("approved", null).orEmpty().toSet()
        set(value) {
            val before = approved
            save {
                (before - value).forEach { remove(APPROVED_AT + it) }
                (value - before).forEach { putLong(APPROVED_AT + it, System.currentTimeMillis()) }
                putStringSet("approved", value)
            }
        }

    /** True for two weeks after an admin approved the app. */
    fun isNewlyApproved(packageName: String) =
        System.currentTimeMillis() - prefs.getLong(APPROVED_AT + packageName, 0) < NEW_FOR

    /** The apps that an admin has already seen in the list, or null before the first look at it. */
    var seenApps: Set<String>?
        get() = prefs.getStringSet("seen_apps", null)?.toSet()
        set(value) = save { putStringSet("seen_apps", value) }

    /** The loudest volume that users can choose, in percent. */
    var volumeLimit: Int
        get() = prefs.getInt("volume_limit", 100)
        set(value) = save { putInt("volume_limit", value) }

    var layout: HomeLayout
        get() = HomeLayout(
            grid = items("home_grid") ?: HomeLayout.FIRST.grid,
            dock = items("home_dock") ?: HomeLayout.FIRST.dock,
        )
        set(value) = save {
            putString("home_grid", value.grid.joinToString(","))
            putString("home_dock", value.dock.joinToString(","))
        }

    private fun items(key: String) = prefs.getString(key, null)?.split(',')?.filter { it.isNotEmpty() }

    var look: Look
        get() {
            val first = Look()
            return Look(
                scene = choice("look_scene", first.scene),
                mood = choice("look_mood", first.mood),
                accent = choice("look_accent", first.accent),
                font = choice("look_font", first.font),
                shape = choice("look_shape", first.shape),
                iconSize = choice("look_icon_size", first.iconSize),
                tone = choice("look_tone", first.tone),
                columns = choice("look_columns", first.columns),
                names = choice("look_names", first.names),
                clock = choice("look_clock", first.clock),
                clockPlace = choice("look_clock_place", first.clockPlace),
                dock = choice("look_dock", first.dock),
            )
        }
        set(value) = save {
            putString("look_scene", value.scene.name)
            putString("look_mood", value.mood.name)
            putString("look_accent", value.accent.name)
            putString("look_font", value.font.name)
            putString("look_shape", value.shape.name)
            putString("look_icon_size", value.iconSize.name)
            putString("look_tone", value.tone.name)
            putString("look_columns", value.columns.name)
            putString("look_names", value.names.name)
            putString("look_clock", value.clock.name)
            putString("look_clock_place", value.clockPlace.name)
            putString("look_dock", value.dock.name)
        }

    /** The stored choice, or [first] if there is none or a newer version of Treehouse removed it. */
    private inline fun <reified T : Enum<T>> choice(key: String, first: T): T {
        val name = prefs.getString(key, null)
        return enumValues<T>().firstOrNull { it.name == name } ?: first
    }

    @SuppressLint("ApplySharedPref") // apply() could lose a counted wrong try when the power goes.
    private fun save(change: SharedPreferences.Editor.() -> SharedPreferences.Editor) {
        val editor = prefs.edit()
        editor.change()
        editor.commit()
    }

    private companion object {
        const val NEVER = -1
        const val APPROVED_AT = "approved_at "
        const val NEW_FOR = 14 * 24 * 3_600_000L
    }
}
