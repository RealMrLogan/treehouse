package io.github.realmrlogan.treehouse.ui

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.realmrlogan.treehouse.R

/** The Wi-Fi, the battery and the way to the admin settings. Lock mode hides Android's own status bar. */
@SuppressLint("ViewConstructor") // Never created from a layout file.
class StatusRow(context: Context, typeface: Typeface, admin: () -> Unit) : LinearLayout(context) {
    private val textSize = if (isPhone) 15f else 20f
    private val wifi = ImageView(context)
    private val battery = BatteryView(context)
    private val percent = TextView(context).apply {
        setTextColor(Color.WHITE)
        textSize = this@StatusRow.textSize
        this.typeface = typeface
    }
    private val connections = context.getSystemService(ConnectivityManager::class.java)

    private val batteryChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = showBattery(intent)
    }
    private val networkChanged = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, now: NetworkCapabilities) =
            showWifi(now.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))

        override fun onLost(network: Network) = showWifi(false)
    }

    init {
        gravity = Gravity.CENTER_VERTICAL
        addView(wifi)
        addView(battery, LayoutParams(dp(34), dp(18)).apply { marginStart = dp(if (isPhone) 14 else 22) })
        addView(percent, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(8) })
        addView(Button(context).apply {
            setText(R.string.admin)
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = this@StatusRow.textSize
            this.typeface = typeface
            background = rounded(Colors.SHADE, dp(24))
            stateListAnimator = null
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(16), 0, dp(20), 0)
            compoundDrawablePadding = dp(10)
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.padlock, 0, 0, 0)
            setOnClickListener { admin() }
        }, LayoutParams(WRAP_CONTENT, dp(48)).apply { marginStart = dp(if (isPhone) 14 else 22) })
        showWifi(false)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        context.registerReceiver(batteryChanged, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::showBattery)
        connections.registerDefaultNetworkCallback(networkChanged, Handler(Looper.getMainLooper()))
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        context.unregisterReceiver(batteryChanged)
        connections.unregisterNetworkCallback(networkChanged)
    }

    private fun showWifi(on: Boolean) {
        wifi.setImageResource(if (on) R.drawable.wifi else R.drawable.wifi_off)
        wifi.contentDescription = context.getString(if (on) R.string.wifi_on else R.string.wifi_off)
    }

    private fun showBattery(state: Intent) {
        val scale = state.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val level = state.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale
        val charging = state.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        battery.level = level
        percent.text = context.getString(if (charging) R.string.battery_charging else R.string.battery, level)
    }
}

private class BatteryView(context: Context) : View(context) {
    private val outline = smooth().apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = dp(2).toFloat()
    }
    private val solid = smooth().apply { color = Color.WHITE }

    /** In percent. */
    var level = 0
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val unit = width / 34f
        canvas.drawRoundRect(unit, unit, unit * 29, unit * 17, unit * 4, unit * 4, outline)
        canvas.drawRoundRect(unit * 4, unit * 4, unit * (4 + 22 * level / 100f), unit * 14, unit * 2, unit * 2, solid)
        canvas.drawRoundRect(unit * 31, unit * 6, unit * 34, unit * 12, unit * 1.5f, unit * 1.5f, solid)
    }
}
