package com.honestfamily.dashboard.voice

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.R
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sin

class VoiceWave @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    enum class Mode { STILL, HEARING, THINKING, SPEAKING }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val heights = FloatArray(BARS) { 0.12f }

    var mode = Mode.STILL
        set(value) {
            if (field == value) return
            field = value
            postInvalidateOnAnimation()
        }

    override fun onDraw(canvas: Canvas) {
        val gap = width / BARS.toFloat()
        paint.strokeWidth = gap * 0.42f
        paint.color = ContextCompat.getColor(context, if (mode == Mode.STILL) R.color.voice_wave_still else R.color.voice_fill)
        val time = SystemClock.uptimeMillis() / 1000f
        val still = !ValueAnimator.areAnimatorsEnabled()
        if (mode == Mode.THINKING) {
            dots(canvas, time)
            again(still)
            return
        }
        val voice = (ln(1 + VoiceCenter.loudness.toFloat() / 60f) / 4.2f).coerceIn(0f, 1f)
        for (i in 0 until BARS) {
            val shape = sin((i + 0.5f) / BARS * PI).toFloat()
            val wobble = 0.5f + 0.5f * sin(time * 7f + i * 0.9f)
            val target = when (mode) {
                Mode.STILL -> 0.12f
                Mode.HEARING -> 0.12f + voice * shape * (0.45f + 0.55f * wobble)
                Mode.THINKING -> 0.12f
                Mode.SPEAKING -> 0.12f + shape * (0.2f + 0.5f * wobble)
            }
            heights[i] += (target - heights[i]) * if (still) 0.6f else 0.25f
            val x = gap * (i + 0.5f)
            val half = (height - paint.strokeWidth) * heights[i] / 2f
            canvas.drawLine(x, height / 2f - half, x, height / 2f + half, paint)
        }
        if (mode != Mode.STILL || heights.any { it > 0.13f }) again(still)
    }

    private fun again(still: Boolean) = if (still) postInvalidateDelayed(STILL_MS) else postInvalidateOnAnimation()

    private fun dots(canvas: Canvas, time: Float) {
        val unit = resources.displayMetrics.density
        for (i in -1..1) {
            val beat = 0.5f + 0.5f * sin(time * 5f - i * 1.1f)
            paint.alpha = (110 + 145 * beat).toInt()
            canvas.drawCircle(width / 2f + i * DOT_GAP * unit, height / 2f, unit * (4f + 1.5f * beat), paint)
        }
    }

    companion object {
        private const val BARS = 15
        private const val DOT_GAP = 22f
        private const val STILL_MS = 250L
    }
}
