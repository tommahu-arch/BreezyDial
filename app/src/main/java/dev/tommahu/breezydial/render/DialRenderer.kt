package dev.tommahu.breezydial.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import dev.tommahu.breezydial.model.Backdrop
import dev.tommahu.breezydial.model.Border
import dev.tommahu.breezydial.model.DialData
import dev.tommahu.breezydial.model.Layer
import dev.tommahu.breezydial.model.HourSlot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure drawing of the radial weather dial. No Android UI, no provider access, so it can be
 * previewed in an activity or rendered to a bitmap for a RemoteViews ImageView.
 * The clock hands are NOT drawn here: a platform AnalogClock sits on top of the bitmap.
 *
 * Geometry is expressed in units of R (dial radius), so any bitmap size works. Hour numerals and tick marks
 * (options) take a band on the rim, which makes the slot ring and the centre disc a little smaller.
 */
class DialRenderer(
    val theme: DialTheme = DialThemes.CLAUDE,
    private val options: DialOptions = DialOptions(),
    private val backdrop: Backdrop = theme.backdrop,
    private val iconSet: IconSet = IconSets.byId(theme.iconSetId),
) {
    private val icons = WeatherIcons(iconSet.style, iconSet.palette)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    /** Pattern facets: not anti-aliased (no seams); SRC_IN keeps them inside the region drawn into the layer first. */
    private val facet = Paint().apply { style = Paint.Style.FILL; isAntiAlias = false; xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = backdrop.text }
    private val path = Path()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val innerRect = RectF()

    /** Radii in units of R, plus how much the ring contents and the centre contents are scaled down to fit. */
    private class Geo(
        val ringInner: Float, val ringOuter: Float, val centreR: Float,
        val ringScale: Float, val centreScale: Float, val numeralBand: Float, val tickBand: Float,
    )

    private fun geometry(): Geo {
        // The slot ring keeps its size. Ticks and numerals live in a ring just inside it, which grows with the
        // options chosen and takes its space from the centre disc.
        val numeralBand = if (options.showNumerals) 0.10f else 0f
        val tickBand = if (options.showTicks) 0.045f else 0f
        val bezel = numeralBand + tickBand
        val ringOuter = FACE_R
        val ringInner = FACE_R - BASE_THICKNESS
        val centreR = BASE_CENTRE - bezel
        return Geo(ringInner, ringOuter, centreR, 1f, centreR / BASE_CENTRE, numeralBand, tickBand)
    }

    /** Renders a square bitmap of [sizePx] x [sizePx] (ARGB_8888: 4 bytes per pixel). */
    fun render(sizePx: Int, data: DialData): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), sizePx.toFloat(), data)
        return bmp
    }

    fun draw(c: Canvas, size: Float, data: DialData) {
        val cx = size / 2f
        val cy = size / 2f
        val r = size / 2f * 0.985f
        val g = geometry()
        val ring = backdrop.weather

        // Background disc under the three rings.
        drawLayer(c, cx, cy, r, backdrop.background, disc(cx, cy, r))

        // Mark ring: the band between the centre disc and the weather ring that holds the ticks and numerals.
        // With neither option on it has no thickness and is not drawn.
        if (g.numeralBand + g.tickBand > 0f) {
            drawLayer(c, cx, cy, r, backdrop.marks, annulus(cx, cy, r * g.ringInner, r * g.centreR))
        }
        drawBezel(c, cx, cy, r, g)

        // Weather ring: one wedge per hour; hour h spans the h o'clock mark to the next (12 at the top).
        val inner = r * g.ringInner
        val outer = r * g.ringOuter
        val gap = if (ring.sliced) ring.gapDeg / 2f else 0f
        val bySlot = data.slots.associateBy { it.clockHour }
        val hours = (0 until 12).map { (data.ringStartHour + it) % 24 }
        val present = hours.filter { it in bySlot }
        val ringRegion = if (ring.sliced) Path().also { u -> present.forEach { u.addPath(wedge(cx, cy, inner, outer, it, gap)) } }
                         else annulus(cx, cy, outer, inner)
        if (ring.layer.fill ushr 24 != 0) {
            p.style = Paint.Style.FILL; p.color = ring.layer.fill
            c.drawPath(ringRegion, p)
        }
        drawPattern(c, cx, cy, r, ring.layer, ringRegion)
        p.style = Paint.Style.FILL
        for (hour in hours) if (hour !in bySlot) { // no data for this hour
            p.color = ring.ghost
            c.drawPath(wedge(cx, cy, inner, outer, hour, gap), p)
        }
        if (ring.nightTint ushr 24 != 0) {
            p.color = ring.nightTint
            present.filter { bySlot.getValue(it).isDaylight.not() }.forEach { c.drawPath(wedge(cx, cy, inner, outer, it, gap), p) }
        }
        if (ring.layer.border.width > 0f && ring.layer.border.color ushr 24 != 0) {
            if (ring.sliced) present.forEach { drawBorder(c, r, ring.layer.border, wedge(cx, cy, inner, outer, it, gap)) }
            else drawBorder(c, r, ring.layer.border, ringRegion)
        }
        if (ring.separatorWidth > 0f && ring.separatorColor ushr 24 != 0) {
            p.style = Paint.Style.STROKE; p.strokeWidth = r * ring.separatorWidth; p.color = ring.separatorColor; p.strokeCap = Paint.Cap.BUTT
            for (m in 0 until 12) {
                val a = Math.toRadians(m * 30.0)
                val sx = Math.sin(a).toFloat(); val sy = -Math.cos(a).toFloat()
                c.drawLine(cx + sx * inner, cy + sy * inner, cx + sx * outer, cy + sy * outer, p)
            }
        }
        data.slots.forEach { drawSlot(c, cx, cy, r, inner, outer, g.ringScale, it) }

        // Centre disc.
        drawLayer(c, cx, cy, r, backdrop.centre, disc(cx, cy, r * g.centreR))

        drawCentre(c, cx, cy, r, g, data)
    }

    private fun disc(cx: Float, cy: Float, radius: Float) = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }

    /** The ring between [inner] and [outer]: the inner circle runs the other way, which cuts the hole. */
    private fun annulus(cx: Float, cy: Float, outer: Float, inner: Float) = Path().apply {
        addCircle(cx, cy, outer, Path.Direction.CW); addCircle(cx, cy, inner, Path.Direction.CCW)
    }

    /** Fill, pattern and border of a layer, in that order. */
    private fun drawLayer(c: Canvas, cx: Float, cy: Float, r: Float, layer: Layer, region: Path) {
        if (layer.fill ushr 24 != 0) {
            p.style = Paint.Style.FILL; p.color = layer.fill
            c.drawPath(region, p)
        }
        drawPattern(c, cx, cy, r, layer, region)
        drawBorder(c, r, layer.border, region)
    }

    private fun drawBorder(c: Canvas, r: Float, border: Border, region: Path) {
        if (border.width <= 0f || border.color ushr 24 == 0) return
        p.style = Paint.Style.STROKE; p.strokeWidth = r * border.width; p.color = border.color; p.strokeJoin = Paint.Join.ROUND
        c.drawPath(region, p)
    }

    /**
     * The dial-wide pattern, cut to [region]: a jittered triangle mesh over the whole dial whose facets are a little
     * darker (black) or lighter (white) than what is under them. One mesh for every layer, so the triangles carry on
     * across ring edges. Drawn in a layer: the region first, then the mesh with SRC_IN, which keeps only the part
     * inside it (an anti-aliased edge, which clipPath on a software canvas would not give).
     */
    private fun drawPattern(c: Canvas, cx: Float, cy: Float, r: Float, layer: Layer, region: Path) {
        val strength = backdrop.pattern.strength
        if (!layer.pattern || strength <= 0f) return
        val n = backdrop.pattern.cells.coerceIn(3, 24)
        val cell = 2f * r / n
        fun h(i: Int, j: Int, k: Int): Float {
            var x = i * 374761393 + j * 668265263 + k * 1274126177
            x = (x xor (x ushr 13)) * 1274126177
            return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
        }
        val vx = FloatArray((n + 1) * (n + 1)); val vy = FloatArray((n + 1) * (n + 1))
        for (j in 0..n) for (i in 0..n) {
            val edge = i == 0 || j == 0 || i == n || j == n
            vx[j * (n + 1) + i] = cx - r + i * cell + if (edge) 0f else (h(i, j, 0) - 0.5f) * cell * 0.8f
            vy[j * (n + 1) + i] = cy - r + j * cell + if (edge) 0f else (h(i, j, 1) - 0.5f) * cell * 0.8f
        }
        val save = c.saveLayer(cx - r - 1f, cy - r - 1f, cx + r + 1f, cy + r + 1f, null)
        p.style = Paint.Style.FILL; p.color = 0xFF000000.toInt()
        c.drawPath(region, p)
        fun tri(x1: Int, x2: Int, x3: Int, i: Int, j: Int, k: Int) {
            val t = (h(i, j, 2 + k) - 0.5f) * 2f // -1 .. 1
            val alpha = (kotlin.math.abs(t) * 0.36f * strength * (if (t < 0f) 1f else 0.6f) * 255f).roundToInt().coerceIn(0, 255)
            facet.color = (alpha shl 24) or (if (t < 0f) 0x000000 else 0xFFFFFF)
            path.reset(); path.moveTo(vx[x1], vy[x1]); path.lineTo(vx[x2], vy[x2]); path.lineTo(vx[x3], vy[x3]); path.close()
            c.drawPath(path, facet)
        }
        for (j in 0 until n) for (i in 0 until n) {
            val a0 = j * (n + 1) + i; val b0 = a0 + 1; val c0 = a0 + n + 1; val d0 = c0 + 1
            if ((i + j) % 2 == 0) { tri(a0, b0, d0, i, j, 0); tri(a0, d0, c0, i, j, 1) } else { tri(a0, b0, c0, i, j, 0); tri(b0, d0, c0, i, j, 1) }
        }
        c.restoreToCount(save)
    }

    /** Tick marks (outer edge of the inner ring) and hour numerals (inside them). They line up with the wedge separators. */
    private fun drawBezel(c: Canvas, cx: Float, cy: Float, r: Float, g: Geo) {
        val edge = r * (g.ringInner - 0.012f)
        if (g.tickBand > 0f) {
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT
            for (i in 0 until 60) {
                val hourMark = i % 5 == 0
                val len = r * if (hourMark) 0.04f else 0.02f
                p.strokeWidth = r * if (hourMark) 0.016f else 0.007f
                p.color = if (hourMark) backdrop.bezel else (backdrop.bezel and 0x00FFFFFF) or 0x99000000.toInt()
                val a = Math.toRadians(i * 6.0)
                val (sx, sy) = Math.sin(a).toFloat() to -Math.cos(a).toFloat()
                c.drawLine(cx + sx * (edge - len), cy + sy * (edge - len), cx + sx * edge, cy + sy * edge, p)
            }
        }
        if (g.numeralBand > 0f) {
            val rad = edge - r * (g.tickBand + g.numeralBand / 2f)
            text.typeface = Typeface.DEFAULT_BOLD
            text.textSize = r * 0.072f
            text.color = backdrop.bezel
            val baseline = -(text.ascent() + text.descent()) / 2f // centres the digits vertically on the mark
            for (m in 1..12) {
                val a = Math.toRadians(m * 30.0)
                c.drawText(m.toString(), cx + (rad * Math.sin(a)).toFloat(), cy - (rad * Math.cos(a)).toFloat() + baseline, text)
            }
        }
    }

    /** Mid angle of [clockHour]'s wedge in Canvas degrees. */
    private fun midAngle(clockHour: Int): Float {
        // Like a watch: the hour marks are the separators. Hour h occupies the 30 degrees from the h o'clock
        // mark to the next one, so its middle is 15 degrees past the mark (the 3 o'clock separator is at
        // 90 degrees, and the hour hand is inside the wedge of the current hour). 12 is at the top; Canvas
        // 0 degrees is 3 o'clock, hence the -90.
        return (clockHour % 12) * 30f + 15f - 90f
    }

    /** Annular wedge for [clockHour], [gap] degrees narrower on each side. */
    private fun wedge(cx: Float, cy: Float, inner: Float, outer: Float, clockHour: Int, gap: Float): Path {
        val mid = midAngle(clockHour)
        val outerRect = RectF(cx - outer, cy - outer, cx + outer, cy + outer)
        val innerRect = RectF(cx - inner, cy - inner, cx + inner, cy + inner)
        return Path().apply {
            arcTo(outerRect, mid - 15f + gap, 30f - 2 * gap)
            arcTo(innerRect, mid + 15f - gap, -(30f - 2 * gap))
            close()
        }
    }

    private fun drawSlot(c: Canvas, cx: Float, cy: Float, r: Float, inner: Float, outer: Float, k: Float, slot: HourSlot) {
        val mid = midAngle(slot.clockHour)
        val a = Math.toRadians(mid.toDouble())
        val rm = (inner + outer) / 2f
        val sx = cx + (rm * Math.cos(a)).toFloat()
        val sy = cy + (rm * Math.sin(a)).toFloat()
        val iconSize = r * 0.2f * k * iconSet.scale
        val iconY = sy - r * 0.075f * k - r * 0.012f * (iconSet.scale - 1f) * 5f
        if (iconSet.shadow != 0) {
            // Soft contact shadow under the icon: a blurred ellipse, drawn before the icon.
            shadowPaint.color = iconSet.shadow
            shadowPaint.maskFilter = android.graphics.BlurMaskFilter(iconSize * 0.07f + 1f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            rect.set(sx - iconSize * 0.42f, iconY + iconSize * 0.18f, sx + iconSize * 0.46f, iconY + iconSize * 0.46f)
            c.drawOval(rect, shadowPaint)
        }
        icons.draw(c, sx, iconY, iconSize, slot.condition, slot.isDaylight)
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = r * 0.115f * k
        text.color = if (slot.isDaylight) backdrop.text else backdrop.textNight
        c.drawText(formatTemp(slot.tempC), sx, sy + r * 0.145f * k, text)
    }

    private fun drawCentre(c: Canvas, cx: Float, cy: Float, r: Float, g: Geo, d: DialData) {
        val u = r * g.centreScale // one centre unit: everything inside the disc scales with the disc
        val maxW = u * BASE_CENTRE * 1.45f
        text.color = backdrop.textDim; text.typeface = Typeface.DEFAULT
        text.textSize = u * 0.075f
        c.drawText(SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(d.nowMillis)), cx, cy - u * 0.39f, text)

        d.nowText?.let {
            text.textSize = u * 0.066f
            c.drawText(fit(it, maxW), cx, cy - u * 0.29f, text)
        }

        text.color = backdrop.text; text.typeface = Typeface.DEFAULT_BOLD
        // Left half of the centre disc: the hands pivot on the exact centre, so this keeps the
        // number clear of the pivot, and the width allows up to "-30°" inside the disc.
        text.textSize = u * 0.21f
        c.drawText(formatTemp(d.nowTempC), cx - u * 0.26f, cy + u * 0.075f, text)

        if (options.showPrecip) drawPrecip(c, cx, cy, u, d)
        drawSparkline(c, cx, cy, u, d)
    }

    /** Columns for the last 12 hours, oldest left, and the 24 h total, in the right half of the disc. */
    private fun drawPrecip(c: Canvas, cx: Float, cy: Float, u: Float, d: DialData) {
        val left = cx + u * 0.08f
        val step = u * 0.40f / 12
        val base = cy + u * 0.045f
        val height = u * 0.19f
        val values = d.pastPrecip.takeLast(12).map { it.mm }
        // Full height is the wettest hour, but at least 0.5 mm so that a trace does not look like a downpour.
        val full = max(0.5, values.maxOfOrNull { it ?: 0.0 } ?: 0.0)

        // A faint column for every hour, so the 12 hours can be counted even when dry; rain fills it from the bottom.
        p.style = Paint.Style.FILL
        values.forEachIndexed { i, mm ->
            val x0 = left + i * step + step * 0.1f
            val x1 = left + (i + 1) * step - step * 0.1f
            p.color = (options.precipColor and 0x00FFFFFF) or 0x38000000
            c.drawRect(x0, base - height, x1, base, p)
            if (mm != null && mm > 0.0) {
                p.color = options.precipColor
                c.drawRect(x0, base - max(height * 0.15f, (height * (mm / full)).toFloat()), x1, base, p)
            }
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.008f; p.strokeCap = Paint.Cap.BUTT
        c.drawLine(left, base, left + 12 * step, base, p)

        val known = d.pastPrecip.mapNotNull { it.mm } // all 24 hours
        text.color = backdrop.textDim; text.typeface = Typeface.DEFAULT
        text.textSize = u * 0.055f
        val total = if (known.isEmpty()) "--" else String.format(Locale.getDefault(), "%.1f", known.sum())
        c.drawText("$total mm / 24 h", left + 6 * step, base + u * 0.065f, text)
    }

    private fun drawSparkline(c: Canvas, cx: Float, cy: Float, u: Float, d: DialData) {
        val pts = d.pressure
        val left = cx - u * 0.36f
        val right = cx + u * 0.36f
        val top = cy + u * 0.15f
        val bottom = cy + u * 0.38f

        if (!options.showPressureCurve) {
            // Only the reading below is shown.
        } else if (pts.size >= 2) {
            val t0 = pts.first().timeMillis
            val span = max(1L, pts.last().timeMillis - t0).toFloat()
            val lo = pts.minOf { it.hpa }
            val hi = pts.maxOf { it.hpa }
            // Keep a floor on the vertical range so flat pressure looks flat, not noisy.
            val mid = (lo + hi) / 2
            val half = max((hi - lo) / 2, 2.0)
            fun x(t: Long) = left + (right - left) * ((t - t0) / span)
            fun y(v: Double) = (bottom - (bottom - top) * ((v - (mid - half)) / (2 * half))).toFloat()

            path.reset()
            pts.forEachIndexed { i, pt -> if (i == 0) path.moveTo(x(pt.timeMillis), y(pt.hpa)) else path.lineTo(x(pt.timeMillis), y(pt.hpa)) }
            p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.025f; p.color = options.sparkColor ?: backdrop.spark
            p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            c.drawPath(path, p)
            p.style = Paint.Style.FILL
            c.drawCircle(x(pts.first().timeMillis), y(pts.first().hpa), u * 0.03f, p)
        } else {
            p.style = Paint.Style.STROKE; p.strokeWidth = u * 0.012f; p.color = (backdrop.textDim and 0xFFFFFF) or 0x66000000
            c.drawLine(left, (top + bottom) / 2, right, (top + bottom) / 2, p)
        }
        text.color = backdrop.textDim; text.typeface = Typeface.DEFAULT
        text.textSize = u * 0.06f
        val now = d.nowPressureHpa ?: pts.firstOrNull()?.hpa
        c.drawText(now?.let { "${it.roundToInt()} hPa" } ?: "-- hPa", cx, cy + u * 0.49f, text)
    }

    private fun fit(s: String, maxW: Float): String {
        if (text.measureText(s) <= maxW) return s
        val n = text.breakText(s, true, maxW - text.measureText("…"), null)
        return s.take(max(1, n)).trimEnd() + "…"
    }

    private fun formatTemp(t: Double?) = if (t == null) "--" else "${t.roundToInt()}°"

    private companion object {
        const val FACE_R = 0.985f
        const val BASE_THICKNESS = 0.365f
        const val BASE_CENTRE = 0.58f
    }
}
