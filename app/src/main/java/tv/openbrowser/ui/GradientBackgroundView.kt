package tv.openbrowser.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.core.Palette

/**
 * Static, cheap background: one vertical gradient plus two soft radial glows.
 * It redraws only when the view is invalidated, never on a timer, and avoids
 * blur/render-effect APIs that are expensive on low-end TV GPUs.
 */
class GradientBackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var vertical: Shader? = null
    private var violet: Shader? = null
    private var blue: Shader? = null
    private var palette: Palette = OpenBrowserApp.palette

    init {
        setWillNotDraw(false)
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun applyPalette(newPalette: Palette) {
        palette = newPalette
        rebuild()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuild()
    }

    private fun rebuild() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        vertical = LinearGradient(0f, 0f, 0f, h, palette.bgTop, palette.bgBottom, Shader.TileMode.CLAMP)
        violet = RadialGradient(
            w * 0.88f, h * 0.02f, w * 0.55f,
            palette.glowViolet, palette.glowViolet and 0x00FFFFFF, Shader.TileMode.CLAMP
        )
        blue = RadialGradient(
            w * 0.02f, h * 0.98f, w * 0.5f,
            palette.glowBlue, palette.glowBlue and 0x00FFFFFF, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (vertical == null) rebuild()
        paint.shader = vertical
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        violet?.let {
            paint.shader = it
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        blue?.let {
            paint.shader = it
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        paint.shader = null
        paint.color = Color.TRANSPARENT
    }
}
