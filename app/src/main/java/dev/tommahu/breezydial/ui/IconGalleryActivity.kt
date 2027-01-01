package dev.tommahu.breezydial.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.tommahu.breezydial.model.Condition
import dev.tommahu.breezydial.data.SettingsStore
import dev.tommahu.breezydial.model.Backdrop
import dev.tommahu.breezydial.render.DialThemes
import dev.tommahu.breezydial.render.IconSet
import dev.tommahu.breezydial.render.IconSets
import dev.tommahu.breezydial.render.WeatherIcons
import kotlin.concurrent.thread

/**
 * Every weather icon of every icon set, each condition by day and by night, on the backdrop colours currently in use.
 * Icons are drawn larger than on the dial so the facets can be inspected. Opened from Settings.
 */
class IconGalleryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(TextView(this).apply { text = "Icon gallery"; textSize = 22f })
        val settings = SettingsStore(this).get()
        val backdrop: Backdrop = settings.backdrop ?: DialThemes.byId(settings.themeId).backdrop
        val images = IconSets.all.map { set ->
            root.addView(TextView(this).apply {
                text = set.name; textSize = 16f
                setPadding(0, (16 * dp).toInt(), 0, (6 * dp).toInt())
            })
            ImageView(this).apply { adjustViewBounds = true }.also { root.addView(it, MATCH_PARENT, WRAP_CONTENT) }
        }
        val scroll = ScrollView(this).apply { addView(root, MATCH_PARENT, WRAP_CONTENT) }
        applySystemBarPadding(scroll, extra = (16 * dp).toInt())
        setContentView(scroll)
        thread {
            IconSets.all.forEachIndexed { i, set ->
                val bmp = sheet(set, backdrop)
                runOnUiThread { images[i].setImageBitmap(bmp) }
            }
        }
    }

    /** 3 conditions per row, each as a day cell and a night cell side by side. */
    private fun sheet(set: IconSet, backdrop: Backdrop): Bitmap {
        val conditions = Condition.entries
        val cell = 200
        val perRow = 3
        val rows = (conditions.size + perRow - 1) / perRow
        val bmp = Bitmap.createBitmap(cell * 2 * perRow, cell * rows, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD }
        val icons = WeatherIcons(set.style, set.palette)
        val face = backdrop.background.fill or 0xFF000000.toInt()
        p.style = Paint.Style.FILL
        p.color = face
        c.drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), p)
        conditions.forEachIndexed { n, cond ->
            val row = n / perRow
            val col = n % perRow
            for (night in 0..1) {
                val x0 = (col * 2 + night) * cell.toFloat()
                val y0 = row * cell.toFloat()
                p.color = backdrop.weather.layer.fill
                c.drawRect(x0 + 2, y0 + 2, x0 + cell - 2, y0 + cell - 2, p)
                if (night == 1) {
                    p.color = backdrop.weather.nightTint
                    c.drawRect(x0 + 2, y0 + 2, x0 + cell - 2, y0 + cell - 2, p)
                }
                val size = cell * 0.5f * set.scale
                val cx = x0 + cell / 2f
                val cy = y0 + cell * 0.46f
                if (set.shadow != 0) {
                    shadow.color = set.shadow
                    shadow.maskFilter = BlurMaskFilter(size * 0.07f + 1f, BlurMaskFilter.Blur.NORMAL)
                    c.drawOval(RectF(cx - size * 0.42f, cy + size * 0.18f, cx + size * 0.46f, cy + size * 0.46f), shadow)
                }
                icons.draw(c, cx, cy, size, cond, daylight = night == 0)
                label.color = backdrop.textDim
                c.drawText("${cond.name.lowercase()} · ${if (night == 1) "night" else "day"}", x0 + 10, y0 + cell - 10, label)
            }
        }
        return bmp
    }
}
