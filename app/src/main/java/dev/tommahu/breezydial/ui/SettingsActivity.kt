package dev.tommahu.breezydial.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.content.Intent
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import dev.tommahu.breezydial.data.SettingsStore
import dev.tommahu.breezydial.model.DialSettings
import dev.tommahu.breezydial.model.HandOptions
import dev.tommahu.breezydial.render.HandKind
import dev.tommahu.breezydial.render.HandRenderer
import dev.tommahu.breezydial.render.HandSet
import dev.tommahu.breezydial.render.resolveHands
import dev.tommahu.breezydial.render.rendererFor
import dev.tommahu.breezydial.render.DialThemes
import dev.tommahu.breezydial.render.IconSets
import dev.tommahu.breezydial.render.FakeData
import dev.tommahu.breezydial.widget.WidgetUpdater
import java.util.Calendar
import kotlin.concurrent.thread

/** Theme and rim options, global to all widgets. Every change is saved at once and applied to placed widgets. */
class SettingsActivity : Activity() {
    private val store by lazy { SettingsStore(this) }
    private lateinit var settings: DialSettings
    private lateinit var preview: ImageView
    private var renderToken = 0
    private lateinit var presetStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = store.get()
        val dp = resources.displayMetrics.density
        val pad = (16 * dp).toInt()

        preview = ImageView(this).apply { adjustViewBounds = true }
        val themes = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        DialThemes.all.forEachIndexed { i, theme ->
            themes.addView(RadioButton(this).apply {
                id = i + 1
                text = theme.name
                isChecked = theme.id == settings.themeId
            })
        }
        themes.setOnCheckedChangeListener { _, checkedId ->
            // A preset replaces the whole look: backdrop, icon set, hand style and graph colour go back to its own.
            changed(withPreset(DialThemes.all[checkedId - 1].id))
            recreate()
        }
        // Icon set: the theme's own or any other, independent of the backdrop.
        val iconSets = listOf("auto" to "Theme default") + IconSets.all.map { it.id to it.name }
        val iconGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        iconSets.forEachIndexed { i, (id, label) ->
            iconGroup.addView(RadioButton(this).apply { this.id = i + 1; text = label; isChecked = id == settings.iconSetId })
        }
        iconGroup.setOnCheckedChangeListener { _, checkedId -> changed(settings.copy(iconSetId = iconSets[checkedId - 1].first)) }
        val theme = DialThemes.byId(settings.themeId)
        val editor = BackdropEditor(this, settings.backdrop ?: theme.backdrop) { nb -> changed(settings.copy(backdrop = nb)) }
        presetStatus = TextView(this)
        showPresetStatus()
        val resetBackdrop = Button(this).apply {
            text = "Reset everything to the preset"
            setOnClickListener { changed(withPreset(settings.themeId)); recreate() }
        }
        val numerals = Switch(this).apply {
            text = "Hour numerals on the rim"
            isChecked = settings.showNumerals
            setOnCheckedChangeListener { _, on -> changed(settings.copy(showNumerals = on)) }
        }
        val ticks = Switch(this).apply {
            text = "Tick marks on the rim"
            isChecked = settings.showTicks
            setOnCheckedChangeListener { _, on -> changed(settings.copy(showTicks = on)) }
        }

        // Hands: style, then the options that only the modern hands use.
        val styles = listOf("auto" to "Theme default", "classic" to "Classic", "modern" to "Modern")
        val styleGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        styles.forEachIndexed { i, (id, label) ->
            styleGroup.addView(RadioButton(this).apply { this.id = i + 1; text = label; isChecked = id == settings.hands.style })
        }
        styleGroup.setOnCheckedChangeListener { _, checkedId -> hands { copy(style = styles[checkedId - 1].first) } }
        val outlineLabel = TextView(this)
        fun outlineText(v: Float) { outlineLabel.text = "Outline width: ${if (v == 0f) "none" else "%.1f dp".format(v)}" }
        outlineText(settings.hands.outlineDp)
        val outline = SeekBar(this).apply {
            max = 8 // 0 .. 4 dp in steps of 0.5
            progress = (settings.hands.outlineDp * 2).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    outlineText(value / 2f)
                    if (fromUser) hands { copy(outlineDp = value / 2f) }
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        fun colorRow(label: String, initial: Int, set: HandOptions.(Int) -> HandOptions): LinearLayout {
            val field = EditText(this).apply {
                setText("%06X".format(initial and 0xFFFFFF))
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                filters = arrayOf(android.text.InputFilter.LengthFilter(6))
                setSingleLine()
                addTextChangedListener(object : TextWatcher {
                    override fun afterTextChanged(e: Editable?) {
                        val hex = e?.toString().orEmpty()
                        if (hex.length == 6 && hex.all { it in "0123456789abcdefABCDEF" }) {
                            hands { set(0xFF000000.toInt() or hex.toInt(16)) }
                        }
                    }
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                })
            }
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                addView(TextView(context).apply { text = label }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(TextView(context).apply { text = "#" })
                addView(field, (110 * dp).toInt(), WRAP_CONTENT)
            }
        }
        val sparkField = EditText(this).apply {
            hint = "theme"
            setText(settings.sparkColor?.let { "%06X".format(it and 0xFFFFFF) } ?: "")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            filters = arrayOf(android.text.InputFilter.LengthFilter(6))
            setSingleLine()
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) {
                    val hex = e?.toString().orEmpty()
                    if (hex.isEmpty()) changed(settings.copy(sparkColor = null))
                    else if (hex.length == 6 && hex.all { it in "0123456789abcdefABCDEF" }) {
                        changed(settings.copy(sparkColor = 0xFF000000.toInt() or hex.toInt(16)))
                    }
                }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            })
        }
        val sparkRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            addView(TextView(context).apply { text = "Pressure graph colour (empty = theme)" }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(TextView(context).apply { text = "#" })
            addView(sparkField, (110 * dp).toInt(), WRAP_CONTENT)
        }
        val secondSwitch = Switch(this).apply {
            text = "Second hand (redraws every second, uses more battery)"
            isChecked = settings.hands.showSecond
            setOnCheckedChangeListener { _, on -> hands { copy(showSecond = on) } }
        }

        fun heading(s: String) = TextView(this).apply { text = s; textSize = 16f; setPadding(0, pad, 0, pad / 2) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply { text = "Settings"; textSize = 22f })
            addView(heading("Preview (sample data)"))
            addView(preview, MATCH_PARENT, WRAP_CONTENT)
            addView(heading("Preset"))
            addView(themes)
            addView(presetStatus)
            addView(heading("Icon set"))
            addView(iconGroup)
            addView(heading("Backdrop"))
            addView(editor.view)
            addView(resetBackdrop, WRAP_CONTENT, WRAP_CONTENT)
            addView(heading("Rim"))
            addView(numerals, MATCH_PARENT, WRAP_CONTENT)
            addView(ticks, MATCH_PARENT, WRAP_CONTENT)
            addView(heading("Pressure graph"))
            addView(sparkRow)
            addView(heading("Hands"))
            addView(styleGroup)
            addView(TextView(context).apply { text = "Modern hands only:"; setPadding(0, pad / 2, 0, 0) })
            addView(outlineLabel, MATCH_PARENT, WRAP_CONTENT)
            addView(outline, MATCH_PARENT, WRAP_CONTENT)
            addView(colorRow("Outline colour", settings.hands.outlineColor) { copy(outlineColor = it) })
            addView(colorRow("Hour hand colour", settings.hands.hourColor) { copy(hourColor = it) })
            addView(colorRow("Minute hand colour", settings.hands.minuteColor) { copy(minuteColor = it) })
            addView(colorRow("Second hand colour", settings.hands.secondColor) { copy(secondColor = it) })
            addView(secondSwitch, MATCH_PARENT, WRAP_CONTENT)
            addView(heading("Icons"))
            addView(Button(context).apply {
                text = "Icon gallery"
                setOnClickListener { startActivity(Intent(context, IconGalleryActivity::class.java)) }
            }, WRAP_CONTENT, WRAP_CONTENT)
        }
        val scroll = ScrollView(this).apply { addView(root, MATCH_PARENT, WRAP_CONTENT) }
        applySystemBarPadding(scroll, extra = pad)
        setContentView(scroll)
        render()
    }

    private fun hands(change: HandOptions.() -> HandOptions) = changed(settings.copy(hands = settings.hands.change()))

    /** [id] as the preset, with every override of its parts cleared. Hand colours and the second hand are kept. */
    private fun withPreset(id: String) = settings.copy(
        themeId = id, backdrop = null, iconSetId = "auto", sparkColor = null, hands = settings.hands.copy(style = "auto"),
    )

    private fun isCustomised() =
        settings.backdrop != null || settings.iconSetId != "auto" || settings.sparkColor != null || settings.hands.style != "auto"

    private fun showPresetStatus() {
        presetStatus.text = if (isCustomised()) "Customised: no longer exactly this preset. Picking a preset (or the reset button) restores it."
                            else "Exactly as the preset."
    }

    /**
     * Not saving the view state is deliberate: every control is rebuilt from the saved settings. Restoring it would
     * apply one radio button's state to the others (the groups share ids 1, 2, 3...) and flip settings back.
     */
    override fun onSaveInstanceState(outState: Bundle) = Unit

    private fun changed(new: DialSettings) {
        if (new == settings) return
        settings = new
        store.set(new)
        showPresetStatus()
        render()
        // Placed widgets pick the change up right away. Data is unchanged, so the cached copy is reused.
        val app = applicationContext
        thread { WidgetUpdater.updateAll(app, allowCache = true) }
    }

    private fun render() {
        val token = ++renderToken
        val sizePx = minOf(resources.displayMetrics.widthPixels, 900)
        val theme = DialThemes.byId(settings.themeId)
        val snapshot = settings
        val hands = settings.hands
        val density = resources.displayMetrics.density
        thread {
            val bmp: Bitmap = rendererFor(snapshot).render(sizePx, FakeData.sample())
            if (resolveHands(hands.style, theme) == HandSet.MODERN) drawHands(Canvas(bmp), sizePx, hands, density)
            runOnUiThread { if (token == renderToken) preview.setImageBitmap(bmp) }
        }
    }

    /** Modern hands at the current time, for the preview (the widget has the platform AnalogClock do this). */
    private fun drawHands(c: Canvas, sizePx: Int, hands: HandOptions, density: Float) {
        val now = Calendar.getInstance()
        val min = now.get(Calendar.MINUTE) + now.get(Calendar.SECOND) / 60f
        val hour = now.get(Calendar.HOUR) + min / 60f
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        fun hand(kind: HandKind, degrees: Float) {
            val b = HandRenderer.render(kind, sizePx, hands, density)
            val m = Matrix()
            m.postTranslate((sizePx - b.width) / 2f, (sizePx - b.height) / 2f)
            m.postRotate(degrees, sizePx / 2f, sizePx / 2f)
            c.drawBitmap(b, m, paint)
        }
        hand(HandKind.HOUR, hour * 30f)
        hand(HandKind.MINUTE, min * 6f)
        if (hands.showSecond) hand(HandKind.SECOND, now.get(Calendar.SECOND) * 6f)
    }
}
