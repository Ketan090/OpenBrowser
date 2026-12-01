package tv.openbrowser.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.core.Palette

/**
 * Draws a website's favicon when one was captured by the WebView, otherwise a
 * deterministic letter tile. No network requests and no image library.
 */
class FaviconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
    }
    private val clip = Path()
    private val dst = RectF()
    private val src = Rect()

    private var bitmap: Bitmap? = null
    private var letter: String = "?"
    private var colorStart: Int = Color.rgb(124, 92, 255)
    private var colorEnd: Int = Color.rgb(59, 130, 246)
    private var palette: Palette = OpenBrowserApp.palette

    var cornerRadiusPx: Float = context.dpf(12f)
        set(value) { field = value; invalidate() }

    init {
        setWillNotDraw(false)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun applyPalette(newPalette: Palette) {
        palette = newPalette
        invalidate()
    }

    fun setSite(host: String?, favicon: Bitmap?, accent: Int? = null) {
        bitmap = favicon
        val cleanHost = host?.removePrefix("www.")?.removePrefix("m.")?.trim().orEmpty()
        letter = cleanHost.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
        val base = accent ?: run {
            val choices = intArrayOf(
                palette.accent,
                palette.accent2,
                Color.rgb(34, 211, 238),
                Color.rgb(236, 72, 153),
                Color.rgb(245, 158, 11),
                Color.rgb(74, 222, 128)
            )
            choices[(cleanHost.hashCode() and Int.MAX_VALUE) % choices.size]
        }
        colorStart = base
        colorEnd = blend(base, Color.BLACK, 0.35f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = minOf(cornerRadiusPx, w / 2f, h / 2f)

        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, 0f, w, h, colorStart, colorEnd, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, w, h, r, r, paint)
        paint.shader = null

        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            clip.reset()
            clip.addRoundRect(0f, 0f, w, h, r, r, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            // Center-crop the favicon so it fills the tile without distortion.
            val scale = maxOf(w / bmp.width, h / bmp.height)
            val dw = bmp.width * scale
            val dh = bmp.height * scale
            dst.set((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f)
            src.set(0, 0, bmp.width, bmp.height)
            canvas.drawBitmap(bmp, src, dst, paint)
            canvas.restore()
            return
        }

        textPaint.textSize = h * 0.42f
        val baseline = h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(letter, w / 2f, baseline, textPaint)
    }
}
