package dev.tommahu.breezydial.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.tommahu.breezydial.model.HandOptions
import kotlin.math.roundToInt

enum class HandKind { HOUR, MINUTE, SECOND }

/**
 * Draws one "modern" clock hand as a narrow bitmap whose centre is the pivot (the platform AnalogClock rotates
 * a hand drawable about its own centre). The bitmap is [sidePx] tall, so the hand has the same scale as a dial
 * of that size. Geometry is in the same 200-unit space as the classic vector hands.
 */
object HandRenderer {
    fun render(kind: HandKind, sidePx: Int, o: HandOptions, density: Float): Bitmap {
        val h = sidePx + sidePx % 2
        val w = (sidePx * 0.08f).roundToInt().let { it + it % 2 }.coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = sidePx / 200f
        val cx = w / 2f
        val cy = h / 2f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when (kind) { HandKind.HOUR -> o.hourColor; HandKind.MINUTE -> o.minuteColor; HandKind.SECOND -> o.secondColor }
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = o.outlineDp * density
            strokeJoin = Paint.Join.ROUND
            color = o.outlineColor
        }
        val path = Path()
        fun draw() {
            c.drawPath(path, fill)
            if (o.outlineDp > 0f) c.drawPath(path, line)
        }
        fun kite(tip: Float, halfW: Float, tail: Float) {
            path.reset()
            path.moveTo(cx, cy - tip * s); path.lineTo(cx + halfW * s, cy); path.lineTo(cx, cy + tail * s); path.lineTo(cx - halfW * s, cy)
            path.close(); draw()
        }
        fun disc(r: Float) { path.reset(); path.addCircle(cx, cy, r * s, Path.Direction.CW); draw() }
        when (kind) {
            HandKind.HOUR -> kite(tip = 38f, halfW = 3.8f, tail = 8f)
            HandKind.MINUTE -> { kite(tip = 50f, halfW = 2.8f, tail = 12f); disc(4.5f) }
            HandKind.SECOND -> {
                path.reset(); path.addRect(cx - 0.9f * s, cy - 52f * s, cx + 0.9f * s, cy + 14f * s, Path.Direction.CW); draw()
                disc(3f)
            }
        }
        return bmp
    }

    /** A 1x1 transparent bitmap: AnalogClock needs a dial, and a tiny one means the hands are never scaled. */
    fun blankDial(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
}
