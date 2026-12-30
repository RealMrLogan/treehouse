package io.github.realmrlogan.treehouse.ui

import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import io.github.realmrlogan.treehouse.R
import io.github.realmrlogan.treehouse.rules.Font

/** A round search field with a magnifying glass. */
fun View.searchField(hint: Int, background: Int, color: Int, size: Float, changed: () -> Unit) = EditText(context).apply {
    setHint(hint)
    setHintTextColor((color and 0xFFFFFF) or 0xCC000000.toInt())
    setTextColor(color)
    textSize = size
    typeface = context.typeface(Font.CLEAN, 400)
    this.background = rounded(background, dp(28))
    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
    isSingleLine = true
    compoundDrawablePadding = dp(12)
    val glass = resources.getDrawable(R.drawable.search, null).mutate().apply { setTint(color) }
    setCompoundDrawablesRelativeWithIntrinsicBounds(glass, null, null, null)
    setPadding(dp(20), 0, dp(20), 0)
    addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(text: Editable) = changed()
    })
}
