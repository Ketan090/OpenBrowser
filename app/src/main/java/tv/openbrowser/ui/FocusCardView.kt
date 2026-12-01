package tv.openbrowser.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.core.Palette

/**
 * The core focusable surface used across Openbrowser.
 *
 * Draws its own rounded surface and gradient focus ring so no drawable states,
 * layer lists or elevation shadows are needed. Focus animation is a single
 * ValueAnimator (alpha/scale only) and lasts 140 ms.
 */
class FocusCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private var palette: Palette = OpenBrowserApp.palette
    private var focusAmount = 0f
    private var animator: ValueAnimator? = null

    var cornerRadiusPx: Float = context.dpf(18f)
        set(value) { field = value; invalidate() }

    var fillColor: Int = palette.surface
        set(value) { field = value; invalidate() }

    var focusedFillColor: Int = palette.surfaceFocused
        set(value) { field = value; invalidate() }

    var strokeColor: Int = palette.stroke
        set(value) { field = value; invalidate() }

    var showBorder: Boolean = true
        set(value) { field = value; invalidate() }

    var borderWidthPx: Float = context.dpf(1.2f)
        set(value) { field = value; invalidate() }

    /** Scales up slightly on focus. Disable for full-width rows if desired. */
    var animateScale: Boolean = true

    init {
        setWillNotDraw(false)
        isFocusable = true
        // TV apps must keep focus even if the device reports touch mode (e.g.
        // emulators or TVs with a touch panel). Without this, requestFocus()
        // silently fails and the first D-pad press lands on the sidebar.
        isFocusableInTouchMode = true
        isClickable = true
        clipToPadding = false
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            defaultFocusHighlightEnabled = false
        }
    }

    fun applyPalette(newPalette: Palette) {
        palette = newPalette
        fillColor = newPalette.surface
        focusedFillColor = newPalette.surfaceFocused
        strokeColor = newPalette.stroke
        invalidate()
    }

    override fun onFocusChanged(gainedFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainedFocus, direction, previouslyFocusedRect)
        animateFocus(if (gainedFocus) 1f else 0f)
    }

    private fun animateFocus(target: Float) {
        animator?.cancel()
        if (isInEditMode) {
            focusAmount = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(focusAmount, target).apply {
            duration = if (target > 0f) 140L else 100L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                focusAmount = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        if (animateScale) {
            animate()
                .scaleX(if (target > 0f) 1.03f else 1f)
                .scaleY(if (target > 0f) 1.03f else 1f)
                .setDuration(140L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    fun setFocusedImmediately(focused: Boolean) {
        animator?.cancel()
        focusAmount = if (focused) 1f else 0f
        if (animateScale) {
            scaleX = if (focused) 1.03f else 1f
            scaleY = if (focused) 1.03f else 1f
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        animate().cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val inset = borderWidthPx + context.dpf(1f)
        rect.set(inset, inset, width - inset, height - inset)
        val radius = cornerRadiusPx

        fillPaint.style = Paint.Style.FILL
        fillPaint.color = blend(fillColor, focusedFillColor, focusAmount)
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        if (showBorder) {
            if (focusAmount > 0.02f) {
                val shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    palette.accent, palette.accent2, Shader.TileMode.CLAMP
                )
                strokePaint.shader = shader
                strokePaint.style = Paint.Style.STROKE
                strokePaint.strokeWidth = borderWidthPx + context.dpf(1.2f) * focusAmount
                strokePaint.alpha = (150 + 105 * focusAmount).toInt()
                canvas.drawRoundRect(rect, radius, radius, strokePaint)
                strokePaint.shader = null
                strokePaint.alpha = 255
            } else {
                strokePaint.shader = null
                strokePaint.style = Paint.Style.STROKE
                strokePaint.strokeWidth = borderWidthPx
                strokePaint.color = strokeColor
                canvas.drawRoundRect(rect, radius, radius, strokePaint)
            }
        }
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        val target = if (pressed) 0.985f else 1f
        animate().scaleX(target).scaleY(target).setDuration(70L).start()
        if (!pressed && isFocused && animateScale) {
            animate().scaleX(1.03f).scaleY(1.03f).setDuration(90L).start()
        }
    }

    /** Convenience for cards whose content should ignore touch but keep focus. */
    fun makeContentNonFocusable() {
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
    }

    companion object {
        const val TRANSPARENT = Color.TRANSPARENT
    }
}
