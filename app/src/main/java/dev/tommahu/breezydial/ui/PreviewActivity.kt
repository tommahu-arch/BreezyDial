package dev.tommahu.breezydial.ui

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.tommahu.breezydial.data.breezy.BreezyClient
import dev.tommahu.breezydial.data.breezy.BreezyResult
import dev.tommahu.breezydial.data.breezy.BreezyWeatherParser
import dev.tommahu.breezydial.model.DialData
import dev.tommahu.breezydial.data.SettingsStore
import dev.tommahu.breezydial.render.DialOptions
import dev.tommahu.breezydial.render.DialRenderer
import dev.tommahu.breezydial.render.rendererFor
import dev.tommahu.breezydial.render.FakeData
import java.text.DateFormat
import java.util.Date
import kotlin.concurrent.thread

/**
 * Shows the dial without a widget. Extras: EXTRA_LOCATION_ID + EXTRA_LOCATION_NAME for real data,
 * otherwise fake data (EXTRA_GAPS drops some slots).
 */
class PreviewActivity : Activity() {
    private lateinit var title: TextView
    private lateinit var image: ImageView
    private lateinit var footer: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        title = TextView(this).apply { textSize = 20f; gravity = Gravity.CENTER }
        image = ImageView(this).apply { adjustViewBounds = true }
        footer = TextView(this).apply { gravity = Gravity.CENTER }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title, MATCH_PARENT, WRAP_CONTENT)
            addView(image, MATCH_PARENT, WRAP_CONTENT)
            addView(footer, MATCH_PARENT, WRAP_CONTENT)
        }
        val scroll = ScrollView(this).apply { addView(root, MATCH_PARENT, WRAP_CONTENT) }
        applySystemBarPadding(scroll, extra = (12 * dp).toInt())
        setContentView(scroll)

        val id = intent.getStringExtra(EXTRA_LOCATION_ID)
        val name = intent.getStringExtra(EXTRA_LOCATION_NAME).orEmpty()
        val gaps = intent.getBooleanExtra(EXTRA_GAPS, false)
        val sizePx = minOf(resources.displayMetrics.widthPixels, 1100)
        thread {
            val result: Pair<DialData?, String?> = if (id == null) {
                FakeData.sample(gaps = gaps) to null
            } else when (val r = BreezyClient(this).getWeatherJson(id)) {
                is BreezyResult.Ok -> try {
                    BreezyWeatherParser.parse(r.value, name) to null
                } catch (e: Exception) {
                    null to "Parse error: $e"
                }
                else -> null to "Weather query failed: $r"
            }
            val data = result.first
            val settings = SettingsStore(this).get()
            val bmp: Bitmap? = data?.let {
                rendererFor(settings).render(sizePx, it)
            }
            runOnUiThread {
                if (data == null || bmp == null) {
                    title.text = name
                    footer.text = result.second
                    return@runOnUiThread
                }
                title.text = data.locationName
                image.setImageBitmap(bmp)
                val updated = data.refreshTimeMillis?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) } ?: "--:--"
                footer.text = "updated $updated · ${data.slots.size}/12 slots · ${data.pressure.size} pressure points · ${bmp.byteCount / 1024} KiB bitmap"
            }
        }
    }

    companion object {
        const val EXTRA_LOCATION_ID = "location_id"
        const val EXTRA_LOCATION_NAME = "location_name"
        const val EXTRA_GAPS = "gaps"
    }
}
