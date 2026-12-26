package com.example.util.simpletimetracker.feature_pomodoro.timer.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.example.util.simpletimetracker.feature_pomodoro.R
import com.example.util.simpletimetracker.feature_views.extension.getThemedAttr

/**
 * Horizontal bar filled from the start.
 */
class PomodoroBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var fraction: Float = 0f

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getThemedAttr(R.attr.colorOnSurface)
        alpha = TRACK_ALPHA
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setData(fraction: Float, color: Int) {
        this.fraction = fraction.coerceIn(0f, 1f)
        fillPaint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = height / 2f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, trackPaint)
        if (fraction <= 0f) return
        // Small values should still be visible.
        val filled = (width * fraction).coerceAtLeast(height.toFloat())
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val left = if (isRtl) width - filled else 0f
        canvas.drawRoundRect(left, 0f, left + filled, height.toFloat(), radius, radius, fillPaint)
    }

    companion object {
        private const val TRACK_ALPHA = 28
    }
}
