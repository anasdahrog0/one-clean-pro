package io.github.anasdahrog0.onecleanpro

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/**
 * One ring, one figure. The used part of the phone's storage is drawn as a single arc
 * starting at the top and running clockwise. It is centred and symmetric on purpose:
 * nothing about it can mirror wrongly in Arabic.
 */
class StorageRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.outline)
        strokeCap = Paint.Cap.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.accent)
        strokeCap = Paint.Cap.ROUND
    }
    private val cache = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.dot_used)
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()

    /** 0..1 of the ring that is used. */
    var fraction: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    /** 0..1 of the ring that is cache, drawn in red from the top like 1Tap does. */
    var cacheFraction: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val stroke = resources.displayMetrics.density * 10f
        track.strokeWidth = stroke
        fill.strokeWidth = stroke
        cache.strokeWidth = stroke
        val inset = stroke / 2f + resources.displayMetrics.density * 2f
        rect.set(inset, inset, width - inset, height - inset)
        canvas.drawArc(rect, 0f, 360f, false, track)
        if (fraction > 0f) {
            // -90 starts the arc at twelve o'clock; a full ring would look like a track.
            canvas.drawArc(rect, -90f, 360f * fraction, false, fill)
        }
        if (cacheFraction > 0f) {
            canvas.drawArc(rect, -90f, 360f * cacheFraction.coerceAtMost(fraction), false, cache)
        }
    }
}
