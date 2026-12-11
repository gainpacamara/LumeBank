package com.example.notekeeper.ui.insights

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.provider.Settings
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.example.notekeeper.R
import com.example.notekeeper.ui.theme.dp
import kotlin.math.atan2
import kotlin.math.hypot

/** Donut chart with tappable slices. The selected slice thickens; the others fade back. */
class DonutChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    data class Slice(val label: String, val value: Long, val color: Int)

    var onSliceSelected: ((Int?) -> Unit)? = null

    var selectedIndex: Int? = null
        set(value) {
            field = value
            invalidate()
        }

    private var slices: List<Slice> = emptyList()
    private var centerPrimary = ""
    private var centerSecondary = ""
    private var sweepProgress = 1f

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.brand_surface)
    }
    private val primaryText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_navy)
        textAlign = Paint.Align.CENTER
        textSize = context.dp(22f)
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    private val secondaryText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.brand_muted)
        textAlign = Paint.Align.CENTER
        textSize = context.dp(12f)
    }
    private val rect = RectF()

    fun setData(data: List<Slice>, animate: Boolean) {
        slices = data
        if (animate && animationsEnabled()) {
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 700
                interpolator = DecelerateInterpolator()
                addUpdateListener { sweepProgress = it.animatedValue as Float; invalidate() }
            }.start()
        } else {
            sweepProgress = 1f
            invalidate()
        }
    }

    fun setCenterText(primary: String, secondary: String) {
        centerPrimary = primary
        centerSecondary = secondary
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val size = minOf(measuredWidth, measuredHeight)
        setMeasuredDimension(size, size)
    }

    private val baseStroke get() = width * 0.11f
    private val selectedStroke get() = width * 0.15f

    override fun onDraw(canvas: Canvas) {
        val pad = selectedStroke / 2 + context.dp(2f)
        rect.set(pad, pad, width - pad, height - pad)

        trackPaint.strokeWidth = baseStroke
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        val total = slices.sumOf { it.value }.toFloat()
        if (total > 0f) {
            val visible = slices.count { it.value > 0 }
            val gap = if (visible > 1) GAP_DEGREES else 0f
            var start = -90f
            slices.forEachIndexed { i, slice ->
                if (slice.value <= 0) return@forEachIndexed
                val sweep = slice.value / total * 360f
                val selected = selectedIndex == i
                arcPaint.color = slice.color
                arcPaint.strokeWidth = if (selected) selectedStroke else baseStroke
                arcPaint.alpha = if (selectedIndex == null || selected) 255 else 70
                canvas.drawArc(rect, start + gap / 2, ((sweep - gap) * sweepProgress).coerceAtLeast(0.5f), false, arcPaint)
                start += sweep
            }
        }

        val cx = width / 2f
        val cy = height / 2f
        canvas.drawText(centerPrimary, cx, cy + primaryText.textSize * 0.15f, primaryText)
        canvas.drawText(centerSecondary, cx, cy + primaryText.textSize * 0.15f + secondaryText.textSize * 1.6f, secondaryText)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val dx = event.x - width / 2f
                val dy = event.y - height / 2f
                val radius = hypot(dx, dy)
                val ringOuter = rect.width() / 2 + selectedStroke
                val ringInner = rect.width() / 2 - selectedStroke
                val hit = if (radius in ringInner..ringOuter) indexAtAngle(dx, dy) else null
                val newSelection = if (hit == null || hit == selectedIndex) null else hit
                selectedIndex = newSelection
                onSliceSelected?.invoke(newSelection)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun indexAtAngle(dx: Float, dy: Float): Int? {
        val total = slices.sumOf { it.value }.toFloat()
        if (total <= 0f) return null
        // 0° at 12 o'clock, increasing clockwise, matching the draw order.
        val angle = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 90 + 360) % 360).toFloat()
        var acc = 0f
        slices.forEachIndexed { i, s ->
            acc += s.value / total * 360f
            if (angle <= acc && s.value > 0) return i
        }
        return null
    }

    private fun animationsEnabled() =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

    private companion object {
        const val GAP_DEGREES = 2.5f
    }
}
