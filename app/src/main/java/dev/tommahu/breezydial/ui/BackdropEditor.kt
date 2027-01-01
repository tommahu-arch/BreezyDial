package dev.tommahu.breezydial.ui

import android.app.Activity
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import dev.tommahu.breezydial.model.Backdrop
import dev.tommahu.breezydial.model.Border
import dev.tommahu.breezydial.model.Layer
import kotlin.math.roundToInt

/**
 * Controls for every part of a [Backdrop]: the background disc and the three rings, each with fill, pattern and
 * border, the weather ring's slicing, separators and night tint, and the dial-wide pattern. Built from code, like
 * the rest of Settings. [onChange] gets the whole new backdrop after every edit.
 */
class BackdropEditor(private val a: Activity, initial: Backdrop, private val onChange: (Backdrop) -> Unit) {
    private var b = initial
    private val dp = a.resources.displayMetrics.density

    val view: View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        addView(note("Each part can have a fill (opacity 0 = none), the pattern on top of the fill, and a border."))
        addView(layerSection("Background (under all rings)", { b.background }, { l -> b = b.copy(background = l) }))
        addView(layerSection("Mark ring (numerals and ticks)", { b.marks }, { l -> b = b.copy(marks = l) }))
        addView(weatherSection())
        addView(layerSection("Centre disc", { b.centre }, { l -> b = b.copy(centre = l) }))
        addView(sub("Text colours"))
        addView(colorOpacity("Temperatures", b.text) { update { copy(text = it) } })
        addView(colorOpacity("Temperatures of night hours", b.textNight) { update { copy(textNight = it) } })
        addView(colorOpacity("Date, condition, pressure and rain figures", b.textDim) { update { copy(textDim = it) } })
        addView(colorOpacity("Hour numerals and tick marks", b.bezel) { update { copy(bezel = it) } })
        addView(sub("Pattern (one for the whole dial)"))
        addView(slider("Strength", b.pattern.strength * 100f, 0f, 100f, 5f, { "${it.roundToInt()} %" }) { v -> update { copy(pattern = pattern.copy(strength = v / 100f)) } })
        addView(slider("Triangles across the dial", b.pattern.cells.toFloat(), 4f, 20f, 1f, { "${it.roundToInt()}" }) { v -> update { copy(pattern = pattern.copy(cells = v.roundToInt())) } })
    }

    private fun update(change: Backdrop.() -> Backdrop) { b = b.change(); onChange(b) }

    // --- sections ------------------------------------------------------------------------------------

    private fun layerSection(title: String, get: () -> Layer, set: (Layer) -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        fun edit(f: Layer.() -> Layer) { set(get().f()); onChange(b) }
        addView(sub(title))
        addView(colorOpacity("Fill", get().fill) { edit { copy(fill = it) } })
        addView(toggle("Pattern on this part", get().pattern) { edit { copy(pattern = it) } })
        addView(borderControls(get().border) { nb -> edit { copy(border = nb) } })
    }

    private fun weatherSection(): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        val w = { b.weather }
        fun edit(f: dev.tommahu.breezydial.model.WeatherRing.() -> dev.tommahu.breezydial.model.WeatherRing) { b = b.copy(weather = b.weather.f()); onChange(b) }
        addView(sub("Weather ring"))
        addView(colorOpacity("Fill", w().layer.fill) { edit { copy(layer = layer.copy(fill = it)) } })
        addView(toggle("Pattern on this part", w().layer.pattern) { edit { copy(layer = layer.copy(pattern = it)) } })
        addView(toggle("Sliced (one wedge per hour)", w().sliced) { edit { copy(sliced = it) } })
        addView(slider("Gap between slices", w().gapDeg, 0f, 8f, 0.5f, { "%.1f°".format(it) }) { edit { copy(gapDeg = it) } })
        addView(slider("Separator thickness (0 = none)", w().separatorWidth * 1000f, 0f, 20f, 1f, { "%.1f %%".format(it / 10f) }) { edit { copy(separatorWidth = it / 1000f) } })
        addView(colorOpacity("Separator colour", w().separatorColor) { edit { copy(separatorColor = it) } })
        addView(colorOpacity("Night tint (over night slices)", w().nightTint) { edit { copy(nightTint = it) } })
        addView(colorOpacity("Hours without data", w().ghost) { edit { copy(ghost = it) } })
        addView(borderControls(w().layer.border) { nb -> edit { copy(layer = layer.copy(border = nb)) } })
    }

    private fun borderControls(border: Border, set: (Border) -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        var cur = border
        addView(slider("Border thickness (0 = none)", cur.width * 1000f, 0f, 30f, 1f, { "%.1f %%".format(it / 10f) }) { cur = cur.copy(width = it / 1000f); set(cur) })
        addView(colorOpacity("Border colour", cur.color) { cur = cur.copy(color = it); set(cur) })
    }

    // --- controls ------------------------------------------------------------------------------------

    private fun note(t: String) = TextView(a).apply { text = t; setPadding(0, 0, 0, (8 * dp).toInt()) }

    private fun sub(t: String) = TextView(a).apply {
        text = t; textSize = 15f; setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, (18 * dp).toInt(), 0, (4 * dp).toInt())
    }

    private fun toggle(label: String, on: Boolean, f: (Boolean) -> Unit) = Switch(a).apply {
        text = label; isChecked = on
        setOnCheckedChangeListener { _, v -> f(v) }
    }

    /** A labelled slider over [min]..[max] in steps of [step]; [f] gets the value. */
    private fun slider(label: String, value: Float, min: Float, max: Float, step: Float, fmt: (Float) -> String, f: (Float) -> Unit): View =
        LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            val caption = TextView(a).apply { text = "$label: ${fmt(value)}" }
            addView(caption)
            addView(SeekBar(a).apply {
                this.max = ((max - min) / step).roundToInt()
                progress = ((value - min) / step).roundToInt().coerceIn(0, this.max)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, p: Int, fromUser: Boolean) {
                        val v = min + p * step
                        caption.text = "$label: ${fmt(v)}"
                        if (fromUser) f(v)
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
            })
        }

    /** Hex colour (RRGGBB) and an opacity slider; the result is ARGB. */
    private fun colorOpacity(label: String, initial: Int, f: (Int) -> Unit): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        var rgb = initial and 0xFFFFFF
        var opacity = ((initial ushr 24) / 2.55f).roundToInt()
        fun emit() = f(((opacity * 2.55f).roundToInt().coerceIn(0, 255) shl 24) or rgb)
        val field = EditText(a).apply {
            setText("%06X".format(rgb))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            filters = arrayOf(InputFilter.LengthFilter(6))
            setSingleLine()
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) {
                    val hex = e?.toString().orEmpty()
                    if (hex.length == 6 && hex.all { it in "0123456789abcdefABCDEF" }) { rgb = hex.toInt(16); emit() }
                }
                override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) = Unit
                override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) = Unit
            })
        }
        addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(a).apply { text = label }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(TextView(a).apply { text = "#" })
            addView(field, (110 * dp).toInt(), WRAP_CONTENT)
        }, MATCH_PARENT, WRAP_CONTENT)
        addView(slider("   Opacity", opacity.toFloat(), 0f, 100f, 1f, { "${it.roundToInt()} %" }) { opacity = it.roundToInt(); emit() })
    }
}
