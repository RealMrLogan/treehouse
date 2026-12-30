package io.github.realmrlogan.treehouse.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** A plain page in the middle of the screen, which scrolls if it does not fit. */
fun page(context: Context, build: LinearLayout.() -> Unit) = centered(
    LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        build()
    },
)

fun centered(content: View) = ScrollView(content.context).apply {
    isFillViewport = true
    fitsSystemWindows = true
    addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER
        addView(content, WRAP_CONTENT, WRAP_CONTENT)
    })
}

fun LinearLayout.title(value: String) = addView(TextView(context).apply {
    text = value
    textSize = 32f
    gravity = Gravity.CENTER
    setPadding(0, 0, 0, dp(24))
})

fun LinearLayout.text(value: String) = addView(TextView(context).apply {
    text = value
    textSize = 18f
    setTextIsSelectable(true)
    setPadding(dp(24), 0, dp(24), dp(24))
})

fun LinearLayout.button(label: Int, action: (Button) -> Unit) = addView(Button(context).apply {
    setText(label)
    textSize = 18f
    minWidth = dp(320)
    minHeight = dp(64)
    setOnClickListener { action(this) }
})
