package com.honestfamily.dashboard.watch

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import com.honestfamily.dashboard.R
import kotlin.math.min

class WatchPicture @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val words = Paint(Paint.ANTI_ALIAS_FLAG)
    private val plain = Typeface.create("sans-serif", Typeface.NORMAL)
    private val strong = Typeface.create("sans-serif", Typeface.BOLD)
    private val glass = Path().apply { addCircle(MIDDLE, MIDDLE, MIDDLE, Path.Direction.CW) }
    private val box = RectF()
    private val mark = ContextCompat.getDrawable(context, R.drawable.ic_watch_workout)?.mutate()
    private val tallest = resources.getDimension(R.dimen.watch_install_picture_most)
    private val smallest = 120 * resources.displayMetrics.density
    private var before: WatchFrame? = null
    private var since = 0L

    var frame: WatchFrame = WatchFrame.APP
        set(value) {
            if (field === value) return
            before = field
            field = value
            since = SystemClock.uptimeMillis()
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val room = height.toFloat() - paddingTop
        if (room < smallest) return
        val still = !ValueAnimator.areAnimatorsEnabled()
        val time = if (still) END else SystemClock.uptimeMillis() - since
        val size = min(min(room, tallest) / TALL, width / WIDE)
        val across = width / 2f
        val down = paddingTop + room / 2
        canvas.withSave {
            translate(across, down)
            scale(size, size)
            translate(-MIDDLE, -MIDDLE)
            body(this)
            withClip(glass) {
                drawColor(Color.BLACK)
                val old = before
                if (old != null && time < FADE) {
                    screen(this, old, END)
                    saveLayerAlpha(0f, 0f, SCREEN, SCREEN, (255 * time / FADE).toInt())
                    drawColor(Color.BLACK)
                    screen(this, frame, time)
                    restore()
                } else {
                    screen(this, frame, time)
                }
            }
        }
        if (time < frame.length) postInvalidateOnAnimation() else before = null
    }

    private fun body(canvas: Canvas) {
        fill.color = STRAP
        for (side in intArrayOf(-1, 1)) {
            val edge = MIDDLE + side * (MIDDLE + 96f)
            val strap = Path().apply {
                moveTo(MIDDLE - 118f, edge)
                lineTo(MIDDLE + 118f, edge)
                lineTo(MIDDLE + 168f, MIDDLE + side * 120f)
                lineTo(MIDDLE - 168f, MIDDLE + side * 120f)
                close()
            }
            canvas.drawPath(strap, fill)
        }
        fill.color = KEYS
        for (side in intArrayOf(-1, 1)) {
            canvas.withSave {
                rotate(side * 24f, MIDDLE, MIDDLE)
                box.set(MIDDLE + 238f, MIDDLE - 34f, MIDDLE + 266f, MIDDLE + 34f)
                drawRoundRect(box, 12f, 12f, fill)
            }
        }
        fill.color = CASE
        canvas.drawCircle(MIDDLE, MIDDLE, MIDDLE + 32f, fill)
        fill.color = RIM
        canvas.drawCircle(MIDDLE, MIDDLE, MIDDLE + 20f, fill)
    }

    private fun screen(canvas: Canvas, what: WatchFrame, time: Long) {
        when (what.kind) {
            WatchFrame.Kind.LIST -> list(canvas, what, time)
            WatchFrame.Kind.ALLOW -> allow(canvas, time)
            WatchFrame.Kind.CODE -> pairing(canvas, true)
            WatchFrame.Kind.ADDRESS -> pairing(canvas, false)
            WatchFrame.Kind.APP -> app(canvas, false)
            WatchFrame.Kind.READY -> app(canvas, true)
        }
    }

    private fun list(canvas: Canvas, what: WatchFrame, time: Long) {
        what.title?.let { write(canvas, it, MIDDLE, 82f, 33f, strong, WHITE, Paint.Align.CENTER) }
        var y = what.top
        for (card in what.cards) {
            fill.color = CARD
            box.set(EDGE, y, SCREEN - EDGE, y + ROW * card.size)
            canvas.drawRoundRect(box, 54f, 54f, fill)
            card.forEachIndexed { index, row ->
                row(canvas, row, y + ROW * index, time)
                val next = card.getOrNull(index + 1)
                if (next != null && !row.aim && !next.aim) {
                    fill.color = LINE
                    canvas.drawRect(34f, y + ROW * (index + 1) - 1f, SCREEN - 34f, y + ROW * (index + 1) + 1f, fill)
                }
            }
            y += ROW * card.size + 22f
        }
        what.footer?.let { write(canvas, it, MIDDLE, y + 34f, 27f, plain, GREY, Paint.Align.CENTER) }
        val shown = what.toast?.takeIf { time > TAP + TAP_GAP * 7 }
        if (shown != null) {
            fill.color = TOAST
            box.set(52f, 296f, SCREEN - 52f, 368f)
            canvas.drawRoundRect(box, 36f, 36f, fill)
            write(canvas, shown, MIDDLE, 342f, 28f, strong, WHITE, Paint.Align.CENTER, 300f)
        }
    }

    private fun row(canvas: Canvas, row: WatchRow, top: Float, time: Long) {
        val middle = top + ROW / 2
        if (row.aim) aim(canvas, top + 7f, top + ROW - 7f, 46f)
        val left = if (row.icon == null) 46f else 132f
        val right = if (row.on == null) SCREEN - 40f else SCREEN - 148f
        row.icon?.let { icon(canvas, it, 82f, middle) }
        if (row.text == null) {
            fill.color = QUIET
            box.set(left, middle - 11f, left + if (row.on == null) 210f else 170f, middle + 11f)
            canvas.drawRoundRect(box, 11f, 11f, fill)
        } else if (row.below == null) {
            write(canvas, row.text, left, middle + 13f, 36f, plain, WHITE, Paint.Align.LEFT, right - left)
        } else {
            write(canvas, row.text, left, middle - 4f, 34f, plain, WHITE, Paint.Align.LEFT, right - left)
            write(canvas, row.below, left, middle + 34f, 27f, plain, GREY, Paint.Align.LEFT, right - left)
        }
        val pressed = time - TAP
        row.on?.let { on ->
            val part = if (row.aim) ((pressed - 120) / 160f).coerceIn(0f, 1f) else 1f
            switch(canvas, SCREEN - 92f, middle, if (on) part else 0f)
            if (row.aim) press(canvas, SCREEN - 92f, middle, pressed)
        }
        if (row.on == null && row.aim) {
            if (row.taps > 1) {
                val count = (pressed / TAP_GAP + 1).coerceIn(0, row.taps.toLong()).toInt()
                if (count < row.taps || pressed < row.taps * TAP_GAP) press(canvas, SCREEN - 84f, middle, pressed.mod(TAP_GAP))
                count(canvas, SCREEN - 78f, middle, if (count == 0) row.taps else count)
            } else {
                press(canvas, SCREEN - 110f, middle, pressed)
            }
        }
    }

    private fun aim(canvas: Canvas, top: Float, bottom: Float, round: Float) {
        box.set(EDGE + 7f, top, SCREEN - EDGE - 7f, bottom)
        fill.color = AIM_SOFT
        canvas.drawRoundRect(box, round, round, fill)
        stroke.color = AIM
        stroke.strokeWidth = 6f
        canvas.drawRoundRect(box, round, round, stroke)
    }

    private fun press(canvas: Canvas, x: Float, y: Float, time: Long) {
        if (time !in 0 until PRESS) return
        val part = time / PRESS.toFloat()
        fill.color = Color.argb(((1 - part) * 150).toInt(), 255, 255, 255)
        canvas.drawCircle(x, y, 18f + 44f * part, fill)
    }

    private fun count(canvas: Canvas, x: Float, y: Float, number: Int) {
        fill.color = AIM
        canvas.drawCircle(x, y, 33f, fill)
        write(canvas, "$number", x, y + 15f, 42f, strong, Color.BLACK, Paint.Align.CENTER)
    }

    private fun switch(canvas: Canvas, x: Float, y: Float, part: Float) {
        fill.color = if (part > 0.5f) ON else OFF
        box.set(x - 44f, y - 24f, x + 44f, y + 24f)
        canvas.drawRoundRect(box, 24f, 24f, fill)
        fill.color = WHITE
        canvas.drawCircle(x - 20f + 40f * part, y, 25f, fill)
    }

    private fun icon(canvas: Canvas, icon: WatchRow.Icon, x: Float, y: Float) {
        if (icon == WatchRow.Icon.PLUS) {
            line(canvas, WHITE, 5f, x - 16f, y, x + 16f, y)
            line(canvas, WHITE, 5f, x, y - 16f, x, y + 16f)
            return
        }
        if (icon == WatchRow.Icon.WIFI) {
            stroke.color = ON
            stroke.strokeWidth = 6f
            for (radius in floatArrayOf(14f, 27f, 40f)) {
                box.set(x - radius, y + 18f - radius, x + radius, y + 18f + radius)
                canvas.drawArc(box, 225f, 90f, false, stroke)
            }
            fill.color = ON
            canvas.drawCircle(x, y + 18f, 5f, fill)
            return
        }
        fill.color = if (icon == WatchRow.Icon.TIP) YELLOW else PURPLE
        canvas.drawCircle(x, y, 34f, fill)
        val sign = when (icon) {
            WatchRow.Icon.TIP -> "?"
            WatchRow.Icon.INFO -> "i"
            else -> "{ }"
        }
        write(canvas, sign, x, y + 13f, if (icon == WatchRow.Icon.CODE) 30f else 38f, strong, WHITE, Paint.Align.CENTER)
    }

    private fun allow(canvas: Canvas, time: Long) {
        val chosen = time > TAP
        stroke.color = if (chosen) ON else GREY
        stroke.strokeWidth = 5f
        box.set(66f, 74f, 100f, 108f)
        fill.color = if (chosen) ON else Color.TRANSPARENT
        canvas.drawRoundRect(box, 8f, 8f, fill)
        canvas.drawRoundRect(box, 8f, 8f, stroke)
        if (chosen) tick(canvas, 83f, 91f, 0.5f)
        write(canvas, "Always allow on", 118f, 88f, 30f, plain, WHITE, Paint.Align.LEFT)
        write(canvas, "this network", 118f, 124f, 30f, plain, WHITE, Paint.Align.LEFT)
        press(canvas, 83f, 91f, time - TAP)
        aim(canvas, 158f, 276f, 56f)
        fill.color = ALLOWED
        canvas.drawCircle(98f, 217f, 42f, fill)
        tick(canvas, 98f, 217f, 1f)
        write(canvas, "Allow", 166f, 229f, 36f, plain, WHITE, Paint.Align.LEFT)
        press(canvas, 98f, 217f, time - TAP - 800)
        fill.color = CARD
        canvas.drawCircle(98f, 335f, 42f, fill)
        stroke.color = WHITE
        canvas.drawCircle(98f, 335f, 17f, stroke)
        line(canvas, WHITE, 5f, 86f, 323f, 110f, 347f)
        write(canvas, "Cancel", 166f, 347f, 36f, plain, WHITE, Paint.Align.LEFT)
    }

    private fun pairing(canvas: Canvas, code: Boolean) {
        if (code) aim(canvas, 108f, 236f, 34f) else aim(canvas, 238f, 336f, 34f)
        write(canvas, "Pair with device", MIDDLE, 88f, 33f, strong, WHITE, Paint.Align.CENTER)
        write(canvas, "Wi-Fi 페어링 코드", 78f, 148f, 27f, plain, GREY, Paint.Align.LEFT)
        write(canvas, "833757", 78f, 212f, 60f, plain, if (code) AIM else WHITE, Paint.Align.LEFT)
        write(canvas, "IP 주소 및 포트", 78f, 274f, 27f, plain, GREY, Paint.Align.LEFT)
        write(canvas, "192.168.0.12:37413", 78f, 316f, 32f, plain, if (code) WHITE else AIM, Paint.Align.LEFT, 300f)
        fill.color = CARD
        canvas.drawCircle(MIDDLE, 388f, 38f, fill)
        line(canvas, WHITE, 6f, MIDDLE - 13f, 375f, MIDDLE + 13f, 401f)
        line(canvas, WHITE, 6f, MIDDLE - 13f, 401f, MIDDLE + 13f, 375f)
    }

    private fun app(canvas: Canvas, ready: Boolean) {
        fill.color = BLUE
        canvas.drawCircle(MIDDLE, 178f, 92f, fill)
        mark?.setBounds((MIDDLE - 150f).toInt(), 28, (MIDDLE + 150f).toInt(), 328)
        mark?.draw(canvas)
        write(canvas, "체력훈련", MIDDLE, 338f, 44f, strong, WHITE, Paint.Align.CENTER)
        if (ready) {
            fill.color = Color.BLACK
            canvas.drawCircle(MIDDLE + 70f, 244f, 40f, fill)
            fill.color = AIM
            canvas.drawCircle(MIDDLE + 70f, 244f, 32f, fill)
            tick(canvas, MIDDLE + 70f, 244f, 0.8f, Color.BLACK)
        }
    }

    private fun tick(canvas: Canvas, x: Float, y: Float, size: Float, color: Int = WHITE) {
        line(canvas, color, 7f * size + 1f, x - 15f * size, y + 1f * size, x - 4f * size, y + 12f * size)
        line(canvas, color, 7f * size + 1f, x - 4f * size, y + 12f * size, x + 16f * size, y - 11f * size)
    }

    private fun line(canvas: Canvas, color: Int, width: Float, x1: Float, y1: Float, x2: Float, y2: Float) {
        stroke.color = color
        stroke.strokeWidth = width
        canvas.drawLine(x1, y1, x2, y2, stroke)
    }

    private fun write(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        face: Typeface,
        color: Int,
        align: Paint.Align,
        room: Float = SCREEN
    ) {
        words.typeface = face
        words.color = color
        words.textAlign = align
        words.textSize = size
        val wide = words.measureText(text)
        if (wide > room) words.textSize = size * room / wide
        canvas.drawText(text, x, y, words)
    }

    companion object {
        private const val SCREEN = 440f
        private const val MIDDLE = 220f
        private const val TALL = 632f
        private const val WIDE = 540f
        private const val EDGE = 13f
        private const val ROW = 118f
        private const val FADE = 220L
        private const val TAP = 900L
        private const val TAP_GAP = 330L
        private const val PRESS = 420L
        private const val END = 1_000_000L
        private const val WHITE = 0xFFFAFAFA.toInt()
        private const val GREY = 0xFFA6A8AB.toInt()
        private const val CARD = 0xFF252525.toInt()
        private const val LINE = 0xFF474747.toInt()
        private const val QUIET = 0xFF3D3D3F.toInt()
        private const val TOAST = 0xFF4A4A4C.toInt()
        private const val ON = 0xFF0381FE.toInt()
        private const val OFF = 0xFF5F5F61.toInt()
        private const val AIM = 0xFF33D69F.toInt()
        private const val AIM_SOFT = 0x2933D69F
        private const val ALLOWED = 0xFF2C9BD6.toInt()
        private const val PURPLE = 0xFF6B66AE.toInt()
        private const val YELLOW = 0xFFD9962B.toInt()
        private const val BLUE = 0xFF3182F6.toInt()
        private const val STRAP = 0xFF8D9399.toInt()
        private const val KEYS = 0xFF5B6066.toInt()
        private const val CASE = 0xFF3C4045.toInt()
        private const val RIM = 0xFF17181A.toInt()
    }
}
