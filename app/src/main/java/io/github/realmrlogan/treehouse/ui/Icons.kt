package io.github.realmrlogan.treehouse.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import io.github.realmrlogan.treehouse.data.Store
import io.github.realmrlogan.treehouse.rules.Look
import io.github.realmrlogan.treehouse.rules.StoreApp
import java.util.concurrent.Executors

/** Loads the store's icons only as they scroll into view, so that a store of hundreds of apps opens at once. */
class Icons(private val store: Store, private val resources: Resources) {
    private val main = Handler(Looper.getMainLooper())
    private val loader = Executors.newFixedThreadPool(4)
    private val pixels = (104 * resources.displayMetrics.density).toInt()

    private val shaper = IconShaper(resources, Look(), pixels)
    private val unknown by lazy { shaper.app(resources.getDrawable(android.R.drawable.sym_def_app_icon, null)) }

    private val recent = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Calls [set] with nothing or the known icon now, and with the loaded one if [view] still shows [app] by then. */
    fun load(view: View, app: StoreApp, set: (Drawable?) -> Unit) {
        val key = "${app.packageName} ${app.icon}"
        view.tag = key
        val known = if (app.icon == null) unknown else recent[key]
        set(known?.let { BitmapDrawable(resources, it) })
        if (known != null) return
        loader.execute {
            if (view.tag != key) return@execute
            val icon = store.icon(app, pixels)?.let { shaper.app(BitmapDrawable(resources, it)) } ?: return@execute
            main.post {
                recent.put(key, icon)
                if (view.tag == key) set(BitmapDrawable(resources, icon))
            }
        }
    }

    fun close() = loader.shutdownNow()
}
