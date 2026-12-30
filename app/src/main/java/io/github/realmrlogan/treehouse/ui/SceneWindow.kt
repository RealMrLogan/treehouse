package io.github.realmrlogan.treehouse.ui

/**
 * The part of a scene that a screen shows. Scenes are drawn 1280 wide, with the ground at 800 and sky up to -300. Their
 * main figure stands on the right, so a narrow screen keeps that side.
 */
data class SceneWindow(val left: Float, val top: Float, val width: Float, val height: Float) {
    companion object {
        private const val WIDTH = 1280f
        private const val GROUND = 800f
        private const val TALL = 1040f

        /** The most telling part, for a small picture. */
        fun closeUp(width: Int, height: Int) = (720f * height / width).let { SceneWindow(560f, 210 - it / 2, 720f, it) }

        fun of(width: Int, height: Int): SceneWindow {
            val shape = width.toFloat() / height
            return when {
                shape >= WIDTH / GROUND -> (WIDTH / shape).let { SceneWindow(0f, (GROUND - it) / 2, WIDTH, it) }
                shape >= 1 -> (GROUND * shape).let { SceneWindow(WIDTH - it, 0f, it, GROUND) }
                else -> (TALL * shape).let { SceneWindow(WIDTH - it, GROUND - TALL, it, TALL) }
            }
        }
    }
}
