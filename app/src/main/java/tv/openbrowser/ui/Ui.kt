package tv.openbrowser.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import kotlin.math.roundToInt
import tv.openbrowser.core.Palette

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
fun Context.dpf(value: Float): Float = value * resources.displayMetrics.density
fun View.dp(value: Int): Int = context.dp(value)

fun View.setVisible(visible: Boolean) {
    visibility = if (visible) View.VISIBLE else View.GONE
}

fun ViewGroup.MarginLayoutParams.setMarginsDp(context: Context, left: Int, top: Int, right: Int, bottom: Int) {
    setMargins(context.dp(left), context.dp(top), context.dp(right), context.dp(bottom))
}

fun TextView.setTextIfChanged(value: CharSequence?) {
    if (text != value) text = value
}

fun roundedBackground(
    color: Int,
    radiusDp: Int,
    strokeColor: Int? = null,
    strokeWidthDp: Int = 1
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = radiusDp * 1f
    setColor(color)
    if (strokeColor != null) setStroke(strokeWidthDp, strokeColor)
}

fun gradientBackground(start: Int, end: Int, radiusDp: Int, angle: GradientDrawable.Orientation = GradientDrawable.Orientation.LEFT_RIGHT): GradientDrawable =
    GradientDrawable(angle, intArrayOf(start, end)).apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusDp * 1f
    }

fun blend(from: Int, to: Int, fraction: Float): Int {
    val f = fraction.coerceIn(0f, 1f)
    val a = (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * f).roundToInt()
    val r = (Color.red(from) + (Color.red(to) - Color.red(from)) * f).roundToInt()
    val g = (Color.green(from) + (Color.green(to) - Color.green(from)) * f).roundToInt()
    val b = (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).roundToInt()
    return Color.argb(a, r, g, b)
}

fun Palette.isDark(): Boolean = true
