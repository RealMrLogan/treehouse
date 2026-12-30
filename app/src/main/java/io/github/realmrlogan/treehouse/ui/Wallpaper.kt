package io.github.realmrlogan.treehouse.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.Accent
import io.github.realmrlogan.treehouse.rules.Mood
import io.github.realmrlogan.treehouse.rules.Scene
import kotlin.random.Random

/** Draws the scenes. A new picture takes a moment, so the last one is kept. Only for the main thread. */
class Wallpaper(private val resources: Resources) {
    private data class Request(val scene: Scene, val mood: Mood, val accent: Accent, val width: Int, val height: Int)

    private var last: Pair<Request, Bitmap>? = null

    fun get(scene: Scene, mood: Mood, accent: Accent, width: Int, height: Int): Bitmap {
        val request = Request(scene, mood, accent, width, height)
        last?.let { (known, picture) -> if (known == request) return picture }
        return draw(scene, mood, accent, width, height).also { last = request to it }
    }

    fun draw(
        scene: Scene,
        mood: Mood,
        accent: Accent,
        width: Int,
        height: Int,
        window: SceneWindow = SceneWindow.of(width, height),
    ): Bitmap {
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.scale(width / window.width, height / window.height)
        canvas.translate(-window.left, -window.top)
        Painter(resources, canvas, mood, accent.color).draw(scene)
        return picture
    }
}

private const val LEFT = 0f
private const val RIGHT = 1280f
private const val TOP = -300f
private const val GROUND = 800f

/** The random numbers have fixed seeds, so that a scene looks the same every time. */
private class Painter(
    private val resources: Resources,
    private val canvas: Canvas,
    private val mood: Mood,
    private val accent: Int,
) {
    fun draw(scene: Scene) = when (scene) {
        Scene.TREEHOUSE -> treeHouse()
        Scene.PEAKS -> peaks()
        Scene.CITY -> city()
        Scene.SPACE -> space()
        Scene.WAVES -> waves()
    }

    private fun treeHouse() {
        sky()
        fill(mood.hills[0], pines(seed = 3, base = 470, heights = 70..150, step = 46))
        fill(mood.hills[1], pines(seed = 8, base = 570, heights = 110..210, step = 70))
        fill(mood.hills[2], pines(seed = 12, base = 700, heights = 140..260, step = 104))
        picture(R.drawable.tree_house, mood.silhouette)
        picture(R.drawable.tree_house_light, accent)
        picture(R.drawable.tree_house_window_bars, mood.silhouette)
    }

    private fun picture(id: Int, color: Int) = resources.getDrawable(id, null).mutate().run {
        setTint(color)
        setBounds(936, 120, 936 + 308, 120 + 680)
        draw(canvas)
    }

    private fun peaks() {
        sky()
        fill(mood.hills[0], ridge(seed = 5, base = 480, height = 230, step = 190))
        fill(mood.hills[1], ridge(seed = 9, base = 590, height = 220, step = 230))
        fill(mood.hills[2], ridge(seed = 2, base = 700, height = 170, step = 260))
    }

    private fun city() {
        sky()
        val random = Random(7)
        listOf(Triple(420, 190, false), Triple(540, 230, true), Triple(660, 240, true))
            .forEachIndexed { i, (base, tallest, lit) ->
                val houses = Path()
                val windows = Path()
                var x = -10
                while (x < RIGHT) {
                    val width = random.nextInt(56, 121)
                    val roof = base - random.nextInt(60, tallest + 1)
                    houses.box(x, roof, width, GROUND.toInt() - roof)
                    if (lit) windows.windows(random, x + 14 until x + width - 18, roof + 22 until minOf(roof + 190, base + 40))
                    x += width + random.nextInt(0, 17)
                }
                fill(mood.hills[i], houses)
                fill(faded(accent, .75f), windows)
            }
    }

    private fun Path.windows(random: Random, across: IntRange, down: IntRange) {
        for (y in down step 30) for (x in across step 24) if (random.nextFloat() < .22f) box(x, y, 9, 13)
    }

    private fun space() {
        fill(mood.hills[2], Path().apply { addRect(LEFT, TOP, RIGHT, GROUND, Path.Direction.CW) })
        fill(mood.hills[1], Path().apply {
            moveTo(LEFT, GROUND)
            cubicTo(300f, 420f, 800f, 700f, RIGHT, 200f)
            lineTo(RIGHT, GROUND)
        })
        fill(mood.hills[0], Path().apply {
            moveTo(LEFT, GROUND)
            cubicTo(420f, 620f, 860f, 800f, RIGHT, 480f)
            lineTo(RIGHT, GROUND)
        })
        stars(count = 90, lowest = 560, opacity = 1f)
        planet()
        circle(700f, 150f, 26f, mood.orb)
    }

    private fun planet() {
        val x = 1060f
        val y = 220f
        val radius = 118f
        circle(x, y, radius, mood.sky[3])
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(x, y, radius, Path.Direction.CW) })
        fill(mood.sky[2], Path().apply {
            addRect(x - radius, y - radius, x + radius, y - 36, Path.Direction.CW)
            addRect(x - radius, y + 54, x + radius, y + radius, Path.Direction.CW)
        })
        canvas.restore()

        // The ring goes behind the upper half of the planet.
        canvas.save()
        canvas.rotate(-14f, x, y + 4)
        val ring = Path().apply { addOval(x - 196, y - 30, x + 196, y + 38, Path.Direction.CW) }
        canvas.drawPath(ring, smooth().apply {
            color = accent
            style = Paint.Style.STROKE
            strokeWidth = 10f
        })
        canvas.clipRect(x - radius, y - radius, x + radius, y)
        circle(x, y, radius, mood.sky[3])
        canvas.restore()
    }

    private fun waves() {
        fill(mood.sky[0], Path().apply { addRect(LEFT, TOP, RIGHT, GROUND, Path.Direction.CW) })
        listOf(
            Triple(230f, 90f, mood.sky[1]),
            Triple(320f, -80f, mood.sky[2]),
            Triple(410f, 90f, mood.sky[3]),
            Triple(500f, -80f, mood.hills[0]),
            Triple(590f, 80f, mood.hills[1]),
            Triple(690f, -60f, mood.hills[2]),
        ).forEach { (y, swing, color) ->
            fill(color, Path().apply {
                moveTo(LEFT, y)
                cubicTo(220f, y - swing, 420f, y + swing, 640f, y)
                cubicTo(860f, y - swing, 1060f, y - swing, RIGHT, y)
                lineTo(RIGHT, GROUND)
                lineTo(LEFT, GROUND)
            })
        }
    }

    private fun sky() {
        fill(mood.sky[3], Path().apply { addRect(LEFT, TOP, RIGHT, GROUND, Path.Direction.CW) })
        // Each band ends 130 above the one behind it.
        for (band in 2 downTo 0) {
            val edge = 130f + band * 135f
            fill(mood.sky[band], Path().apply {
                moveTo(LEFT, TOP)
                lineTo(RIGHT, TOP)
                lineTo(RIGHT, edge)
                cubicTo(880f, edge + 60, 400f, edge - 45, LEFT, edge + 30)
            })
        }
        stars(count = 44, lowest = 250, opacity = mood.stars)
        circle(700f, 230f, 66f, mood.orb)
    }

    private fun stars(count: Int, lowest: Int, opacity: Float) {
        val random = Random(4)
        val stars = Path()
        repeat(count) {
            val x = random.nextInt(20, RIGHT.toInt() - 10).toFloat()
            val y = random.nextInt(-220, lowest).toFloat()
            stars.addCircle(x, y, 1.5f + random.nextInt(3) * .5f, Path.Direction.CW)
        }
        fill(faded(0xFFFFFFFF.toInt(), opacity), stars)
    }

    private fun pines(seed: Int, base: Int, heights: IntRange, step: Int) = Path().apply {
        val random = Random(seed)
        var x = -20f
        while (x < RIGHT + 20) {
            val height = random.nextInt(heights.first, heights.last + 1).toFloat()
            pine(x, base + random.nextInt(-8, 15) - height, height)
            x += random.nextInt(step * 6 / 10, step * 14 / 10 + 1)
        }
        addRect(LEFT, base - 44f, RIGHT, GROUND, Path.Direction.CW)
    }

    /** Three layers of branches, each wider than the one above. */
    private fun Path.pine(x: Float, top: Float, height: Float) {
        val width = height * .36f
        moveTo(x, top)
        rLineTo(width * .5f, height * .42f)
        rLineTo(-width * .2f, 0f)
        rLineTo(width * .4f, height * .32f)
        rLineTo(-width * .22f, 0f)
        rLineTo(width * .42f, height * .36f)
        rLineTo(-width * 1.8f, 0f)
        rLineTo(width * .42f, -height * .36f)
        rLineTo(-width * .22f, 0f)
        rLineTo(width * .4f, -height * .32f)
        rLineTo(-width * .2f, 0f)
        close()
    }

    private fun ridge(seed: Int, base: Int, height: Int, step: Int) = Path().apply {
        val random = Random(seed)
        var x = -60
        var peak = true
        moveTo(x.toFloat(), GROUND)
        while (x < RIGHT + 80) {
            val rise = if (peak) random.nextInt(height / 2, height + 1) else random.nextInt(-20, 31)
            lineTo(x.toFloat(), (base - rise).toFloat())
            x += random.nextInt(step / 2, step + 1)
            peak = !peak
        }
        lineTo(x.toFloat(), GROUND)
        close()
    }

    private fun Path.box(x: Int, y: Int, width: Int, height: Int) =
        addRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat(), Path.Direction.CW)

    private fun fill(color: Int, path: Path) = canvas.drawPath(path, smooth().also { it.color = color })

    private fun circle(x: Float, y: Float, radius: Float, color: Int) =
        canvas.drawCircle(x, y, radius, smooth().also { it.color = color })

    private fun faded(color: Int, opacity: Float) = (color and 0xFFFFFF) or ((opacity * 255).toInt() shl 24)
}
