package io.github.realmrlogan.treehouse.rules

/** How a user made the home screen look. */
data class Look(
    val scene: Scene = Scene.TREEHOUSE,
    val mood: Mood = Mood.DUSK,
    val accent: Accent = Accent.AMBER,
    val font: Font = Font.CLEAN,
    val shape: IconShape = IconShape.SQUIRCLE,
    val iconSize: IconSize = IconSize.MEDIUM,
    val tone: Tone = Tone.COLOR,
    val columns: Columns = Columns.MEDIUM,
    val names: Names = Names.SHOW,
    val clock: ClockStyle = ClockStyle.LIGHT,
    val clockPlace: ClockPlace = ClockPlace.LEFT,
    val dock: DockStyle = DockStyle.PILL,
)

enum class Scene { TREEHOUSE, PEAKS, CITY, SPACE, WAVES }

/** The colors of a scene. [sky] goes from the top down, and [hills] from the back to the front. */
enum class Mood(val sky: List<Int>, val orb: Int, val hills: List<Int>, val silhouette: Int, val stars: Float) {
    DUSK(rgb(0x2B3A67, 0x4A4A7D, 0x80577F, 0xB86B70), rgb(0xFFD9A0), rgb(0x4B3F68, 0x2C2D4F, 0x161D35), rgb(0x0C1224), .5f),
    NIGHT(rgb(0x0D1730, 0x13213F, 0x1A2D50, 0x223A60), rgb(0xE6EBF2), rgb(0x1A2C48, 0x122037, 0x0B1526), rgb(0x060C18), .9f),
    DAY(rgb(0x1F6583, 0x2B7590, 0x3C879D, 0x549AA9), rgb(0xF4F0DC), rgb(0x2F7278, 0x1D555C, 0x123B42), rgb(0x0B282E), 0f),
    EMBER(rgb(0x3A1420, 0x5C1E26, 0x8A2E2A, 0xBC4A2C), rgb(0xFFC27A), rgb(0x5A2026, 0x3A151C, 0x210B11), rgb(0x150609), .3f),
    AURORA(rgb(0x0B1E33, 0x0F3A4A, 0x12605A, 0x1F8468), rgb(0xCFF5DC), rgb(0x14504F, 0x0E3440, 0x081F2C), rgb(0x05131D), .9f),
    BERRY(rgb(0x2F1246, 0x51196A, 0x7D2580, 0xA83A88), rgb(0xFFC4DF), rgb(0x55205F, 0x371544, 0x200B2B), rgb(0x14061C), .6f),
    OCEAN(rgb(0x0C2250, 0x12397A, 0x1A549C, 0x2C72B8), rgb(0xD8EBFF), rgb(0x173F78, 0x102B58, 0x0A1B3B), rgb(0x061126), .6f),
    GRAY(rgb(0x22262C, 0x30363E, 0x424A54, 0x5A636E), rgb(0xE4E7EB), rgb(0x3A414A, 0x282D34, 0x181B20), rgb(0x0E1013), .4f),
}

enum class Accent(val color: Int) {
    AMBER(rgb(0xFFB84D)),
    CORAL(rgb(0xFF8F7A)),
    PINK(rgb(0xFF9BCB)),
    VIOLET(rgb(0xBBA4FF)),
    BLUE(rgb(0x7FBEFF)),
    AQUA(rgb(0x5FDDD3)),
    GREEN(rgb(0x8EDB7C)),
    WHITE(rgb(0xF2F5F8)),
}

enum class Font { CLEAN, ROUND, PIXEL, CODE, TALL }

/** [corners] are parts of the icon's width, clockwise from the top left. */
enum class IconShape(val corners: List<Float>) {
    SQUIRCLE(listOf(.28f, .28f, .28f, .28f)),
    CIRCLE(listOf(.5f, .5f, .5f, .5f)),
    SQUARE(listOf(.1f, .1f, .1f, .1f)),
    DROP(listOf(.5f, .5f, .1f, .5f)),
    LEAF(listOf(.5f, .14f, .5f, .14f)),
}

/** Sizes in dp, on a phone and on anything bigger. */
enum class IconSize(val phone: Int, val tablet: Int) { SMALL(50, 84), MEDIUM(60, 100), LARGE(70, 116) }

enum class Tone { COLOR, GRAY, SOFT }

enum class Columns(val phone: Int, val tablet: Int) { FEW(3, 5), MEDIUM(4, 6), MANY(5, 7) }

enum class Names { SHOW, HIDE }

enum class ClockStyle { LIGHT, BOLD, STACKED, SMALL }

enum class ClockPlace { LEFT, CENTER }

enum class DockStyle { PILL, BAR, CLEAR }

private fun rgb(color: Int) = color or (0xFF shl 24)

private fun rgb(vararg colors: Int) = colors.map { rgb(it) }
