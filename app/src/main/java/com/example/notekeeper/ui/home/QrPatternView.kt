package com.example.notekeeper.ui.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.notekeeper.R
import kotlin.random.Random

/**
 * Draws a QR-style matrix (finder patterns plus deterministic modules) for "My QR".
 * It is a visual placeholder and does not encode a scannable payload.
 */
class QrPatternView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val navy = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.brand_navy) }
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.white) }
    private val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.brand_primary) }
    private val letter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.white)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private var modules: Array<BooleanArray> = build(seed = 8812)

    fun setSeed(seed: Int) {
        modules = build(seed)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val size = minOf(measuredWidth, measuredHeight)
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        val cell = width / SIZE.toFloat()
        for (r in 0 until SIZE) for (c in 0 until SIZE) {
            if (modules[r][c]) canvas.drawRect(c * cell, r * cell, (c + 1) * cell, (r + 1) * cell, navy)
        }
        // Brand mark in the centre, like most DuitNow QR codes.
        val mark = cell * 5
        val cx = width / 2f
        val rect = RectF(cx - mark / 2, cx - mark / 2, cx + mark / 2, cx + mark / 2)
        canvas.drawRoundRect(RectF(rect).apply { inset(-cell * 0.6f, -cell * 0.6f) }, cell, cell, white)
        canvas.drawRoundRect(rect, cell, cell, brand)
        letter.textSize = mark * 0.62f
        canvas.drawText("B", cx, cx - (letter.descent() + letter.ascent()) / 2, letter)
    }

    private fun build(seed: Int): Array<BooleanArray> {
        val rnd = Random(seed)
        val grid = Array(SIZE) { BooleanArray(SIZE) { rnd.nextInt(100) < 48 } }
        fun finder(row: Int, col: Int) {
            for (r in -1..7) for (c in -1..7) {
                val rr = row + r
                val cc = col + c
                if (rr !in 0 until SIZE || cc !in 0 until SIZE) continue
                val ring = r in 0..6 && c in 0..6 && (r == 0 || r == 6 || c == 0 || c == 6)
                val core = r in 2..4 && c in 2..4
                grid[rr][cc] = ring || core
            }
        }
        finder(0, 0)
        finder(0, SIZE - 7)
        finder(SIZE - 7, 0)
        return grid
    }

    private companion object {
        const val SIZE = 29
    }
}
