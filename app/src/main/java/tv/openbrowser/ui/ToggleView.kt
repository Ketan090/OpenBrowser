package tv.openbrowser.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.core.Palette

/** Lightweight animated switch used in settings. */
class ToggleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var fraction = 0f
    private var animator: ValueAnimator? = null
    private var palette: Palette = OpenBrowserApp.palette

    var checked: Boolean = false
        private set

    init {
        setWillNotDraw(false)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun applyPalette(newPalette: Palette) {
        palette = newPalette
        invalidate()
    }

    fun setChecked(value: Boolean, animate: Boolean = false) {
        checked = value
        val target = if (value) 1f else 0f
        animator?.cancel()
        if (!animate || isInEditMode) {
            fraction = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(fraction, target).apply {
            duration = 130L
            addUpdateListener {
                fraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = resolveSize(context.dp(46), widthMeasureSpec)
        val h = resolveSize(context.dp(26), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = h / 2f
        rect.set(0f, 0f, w, h)
        paint.style = Paint.Style.FILL
        paint.color = blend(palette.stroke, palette.accent, fraction)
        canvas.drawRoundRect(rect, radius, radius, paint)

        val knobRadius = h / 2f - context.dpf(3f)
        val left = h / 2f
        val right = w - h / 2f
        val cx = left + (right - left) * fraction
        paint.color = if (fraction > 0.5f) Color.WHITE else palette.muted
        canvas.drawCircle(cx, h / 2f, knobRadius, paint)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
