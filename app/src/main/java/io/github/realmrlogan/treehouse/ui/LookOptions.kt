package io.github.realmrlogan.treehouse.ui

import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.Accent
import io.github.realmrlogan.treehouse.rules.ClockPlace
import io.github.realmrlogan.treehouse.rules.ClockStyle
import io.github.realmrlogan.treehouse.rules.Columns
import io.github.realmrlogan.treehouse.rules.DockStyle
import io.github.realmrlogan.treehouse.rules.Font
import io.github.realmrlogan.treehouse.rules.IconShape
import io.github.realmrlogan.treehouse.rules.IconSize
import io.github.realmrlogan.treehouse.rules.Look
import io.github.realmrlogan.treehouse.rules.Mood
import io.github.realmrlogan.treehouse.rules.Names
import io.github.realmrlogan.treehouse.rules.Scene
import io.github.realmrlogan.treehouse.rules.Tone

/** One thing a user can pick. [face] is what its button shows. */
class LookOption(val name: String, val face: Face, val pick: (Look) -> Look) {
    sealed interface Face {
        data class Words(val font: Font? = null) : Face
        data class ScenePicture(val scene: Scene) : Face
        data class MoodColors(val mood: Mood) : Face
        data class AccentColor(val accent: Accent) : Face
        data class Shape(val shape: IconShape) : Face
    }

    /** An option is on if picking it would change nothing. */
    fun isOn(look: Look) = pick(look) == look
}

class LookSection(val title: Int, val perRow: Int, val options: List<LookOption>)

class LookTab(val title: Int, val sections: List<LookSection>)

/** Everything on the Customize screen. [text] reads a string resource. */
fun lookTabs(isPhone: Boolean, text: (Int) -> String): List<LookTab> {
    fun <T> section(title: Int, perRow: Int, values: List<T>, name: (T) -> String, face: (T) -> LookOption.Face, pick: Look.(T) -> Look) =
        LookSection(title, perRow, values.map { value -> LookOption(name(value), face(value)) { it.pick(value) } })

    fun <T> words(title: Int, perRow: Int, values: List<T>, name: (T) -> String, pick: Look.(T) -> Look) =
        section(title, perRow, values, name, { LookOption.Face.Words() }, pick)

    return listOf(
        LookTab(
            R.string.look_wallpaper,
            listOf(
                section(R.string.look_scene, 3, Scene.entries, { text(it.title) }, { LookOption.Face.ScenePicture(it) }) { copy(scene = it) },
                section(R.string.look_mood, 4, Mood.entries, { text(it.title) }, { LookOption.Face.MoodColors(it) }) { copy(mood = it) },
            ),
        ),
        LookTab(
            R.string.look_style,
            listOf(
                section(R.string.look_accent, 4, Accent.entries, { text(it.title) }, { LookOption.Face.AccentColor(it) }) { copy(accent = it) },
                section(R.string.look_font, 3, Font.entries, { text(it.title) }, { LookOption.Face.Words(it) }) { copy(font = it) },
            ),
        ),
        LookTab(
            R.string.look_icons,
            listOf(
                section(R.string.look_shape, 5, IconShape.entries, { text(it.title) }, { LookOption.Face.Shape(it) }) { copy(shape = it) },
                words(R.string.look_size, 3, IconSize.entries, { text(it.title) }) { copy(iconSize = it) },
                words(R.string.look_tone, 3, Tone.entries, { text(it.title) }) { copy(tone = it) },
                words(R.string.look_columns, 3, Columns.entries, { "${if (isPhone) it.phone else it.tablet}" }) { copy(columns = it) },
                words(R.string.look_names, 2, Names.entries, { text(it.title) }) { copy(names = it) },
            ),
        ),
        LookTab(
            R.string.look_clock,
            listOf(
                words(R.string.look_clock_style, 2, ClockStyle.entries, { text(it.title) }) { copy(clock = it) },
                words(R.string.look_clock_place, 2, ClockPlace.entries, { text(it.title) }) { copy(clockPlace = it) },
                words(R.string.look_dock, 3, DockStyle.entries, { text(it.title) }) { copy(dock = it) },
            ),
        ),
    )
}

private val Scene.title
    get() = when (this) {
        Scene.TREEHOUSE -> R.string.scene_treehouse
        Scene.PEAKS -> R.string.scene_peaks
        Scene.CITY -> R.string.scene_city
        Scene.SPACE -> R.string.scene_space
        Scene.WAVES -> R.string.scene_waves
    }

private val Mood.title
    get() = when (this) {
        Mood.DUSK -> R.string.mood_dusk
        Mood.NIGHT -> R.string.mood_night
        Mood.DAY -> R.string.mood_day
        Mood.EMBER -> R.string.mood_ember
        Mood.AURORA -> R.string.mood_aurora
        Mood.BERRY -> R.string.mood_berry
        Mood.OCEAN -> R.string.mood_ocean
        Mood.GRAY -> R.string.gray
    }

private val Accent.title
    get() = when (this) {
        Accent.AMBER -> R.string.accent_amber
        Accent.CORAL -> R.string.accent_coral
        Accent.PINK -> R.string.accent_pink
        Accent.VIOLET -> R.string.accent_violet
        Accent.BLUE -> R.string.accent_blue
        Accent.AQUA -> R.string.accent_aqua
        Accent.GREEN -> R.string.accent_green
        Accent.WHITE -> R.string.accent_white
    }

private val Font.title
    get() = when (this) {
        Font.CLEAN -> R.string.font_clean
        Font.ROUND -> R.string.font_round
        Font.PIXEL -> R.string.font_pixel
        Font.CODE -> R.string.font_code
        Font.TALL -> R.string.font_tall
    }

private val IconShape.title
    get() = when (this) {
        IconShape.SQUIRCLE -> R.string.shape_squircle
        IconShape.CIRCLE -> R.string.shape_circle
        IconShape.SQUARE -> R.string.shape_square
        IconShape.DROP -> R.string.shape_drop
        IconShape.LEAF -> R.string.shape_leaf
    }

private val IconSize.title
    get() = when (this) {
        IconSize.SMALL -> R.string.small
        IconSize.MEDIUM -> R.string.medium
        IconSize.LARGE -> R.string.large
    }

private val Tone.title
    get() = when (this) {
        Tone.COLOR -> R.string.tone_color
        Tone.GRAY -> R.string.gray
        Tone.SOFT -> R.string.tone_soft
    }

private val Names.title
    get() = when (this) {
        Names.SHOW -> R.string.names_show
        Names.HIDE -> R.string.names_hide
    }

private val ClockStyle.title
    get() = when (this) {
        ClockStyle.LIGHT -> R.string.clock_light
        ClockStyle.BOLD -> R.string.clock_bold
        ClockStyle.STACKED -> R.string.clock_stacked
        ClockStyle.SMALL -> R.string.small
    }

private val ClockPlace.title
    get() = when (this) {
        ClockPlace.LEFT -> R.string.clock_left
        ClockPlace.CENTER -> R.string.clock_center
    }

private val DockStyle.title
    get() = when (this) {
        DockStyle.PILL -> R.string.dock_pill
        DockStyle.BAR -> R.string.dock_bar
        DockStyle.CLEAR -> R.string.dock_clear
    }
