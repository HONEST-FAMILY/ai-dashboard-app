package com.honestfamily.dashboard.watch

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.R

class CodeField @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : AppCompatEditText(context, attrs) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.collector_box) }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val digit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.collector_text)
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val calm = ContextCompat.getColor(context, R.color.collector_border)
    private val accent = ContextCompat.getColor(context, R.color.widget_accent)
    private val alarm = ContextCompat.getColor(context, R.color.widget_rose)
    private val box = RectF()

    var wrong = false
        set(value) {
            field = value
            invalidate()
        }

    init {
        background = null
        isCursorVisible = false
        isLongClickable = false
    }

    override fun onSelectionChanged(start: Int, end: Int) {
        val last = text?.length ?: 0
        if (start != last || end != last) setSelection(last) else super.onSelectionChanged(start, end)
    }

    override fun onDraw(canvas: Canvas) {
        val gap = 8 * density
        val wide = (width - gap * (WatchInstallModel.CODE_SIZE - 1)) / WatchInstallModel.CODE_SIZE
        val now = (text?.length ?: 0).coerceAtMost(WatchInstallModel.CODE_SIZE - 1)
        digit.textSize = height * 0.5f
        for (index in 0 until WatchInstallModel.CODE_SIZE) {
            val left = scrollX + index * (wide + gap)
            val active = isFocused && index == now
            edge.strokeWidth = (if (active || wrong) 2f else 1f) * density
            edge.color = if (wrong) alarm else if (active) accent else calm
            val inside = edge.strokeWidth / 2
            box.set(left + inside, inside, left + wide - inside, height - inside)
            canvas.drawRoundRect(box, 14 * density, 14 * density, fill)
            canvas.drawRoundRect(box, 14 * density, 14 * density, edge)
            text?.getOrNull(index)?.let {
                canvas.drawText(it.toString(), box.centerX(), box.centerY() - (digit.ascent() + digit.descent()) / 2, digit)
            }
        }
    }
}
