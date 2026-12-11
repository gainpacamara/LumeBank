package com.example.notekeeper.ui.theme

import android.content.Context
import android.util.TypedValue
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Pads this view by the system bar insets on top of its XML padding (target SDK 37 is always
 * edge-to-edge). With [includeIme] the bottom padding grows to clear the on-screen keyboard.
 */
fun View.applySystemBarsPadding(top: Boolean = true, bottom: Boolean = true, includeIme: Boolean = false) {
    val start = paddingLeft
    val initialTop = paddingTop
    val end = paddingRight
    val initialBottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val ime = if (includeIme) insets.getInsets(WindowInsetsCompat.Type.ime()).bottom else 0
        v.setPadding(
            start + bars.left,
            initialTop + if (top) bars.top else 0,
            end + bars.right,
            initialBottom + maxOf(if (bottom) bars.bottom else 0, ime),
        )
        insets
    }
}

fun Context.dp(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

fun Context.dpInt(value: Int): Int = dp(value.toFloat()).toInt()
