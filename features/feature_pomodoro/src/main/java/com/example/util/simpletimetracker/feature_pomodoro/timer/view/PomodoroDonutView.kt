package com.example.util.simpletimetracker.feature_pomodoro.timer.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.example.util.simpletimetracker.feature_pomodoro.R
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroInfoState
import com.example.util.simpletimetracker.feature_views.extension.getThemedAttr
import kotlin.math.min

/**
 * Ring divided into segments, clockwise from the top. The rest of the ring is empty.
 */
class PomodoroDonutView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var segments: List<PomodoroInfoState.Segment> = emptyList()
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val density = resources.displayMetrics.density
    private val rect = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = context.getThemedAttr(R.attr.colorOnSurface)
        alpha = TRACK_ALPHA
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stroke = STROKE_DP * density
        val size = min(width, height) - stroke
        if (size <= 0f) return
        trackPaint.strokeWidth = stroke
        fillPaint.strokeWidth = stroke
        rect.set(0f, 0f, size, size)
        rect.offset((width - size) / 2, (height - size) / 2)
        canvas.drawOval(rect, trackPaint)

        val visible = segments.filter { it.fraction > 0f }
        val gap = if (visible.size > 1) {
            Math.toDegrees((GAP_DP * density / (size / 2)).toDouble()).toFloat()
        } else {
            0f
        }
        var startAngle = START_ANGLE
        visible.forEach { segment ->
            val sweep = SWEEP_ANGLE * segment.fraction.coerceAtMost(1f)
            fillPaint.color = segment.color
            canvas.drawArc(rect, startAngle, (sweep - gap).coerceAtLeast(1f), false, fillPaint)
            startAngle += sweep
        }
    }

    companion object {
        private const val STROKE_DP = 9f
        private const val GAP_DP = 2f
        private const val TRACK_ALPHA = 28
        private const val START_ANGLE = -90f
        private const val SWEEP_ANGLE = 360f
    }
}
