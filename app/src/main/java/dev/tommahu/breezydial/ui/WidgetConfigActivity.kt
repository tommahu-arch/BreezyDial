package dev.tommahu.breezydial.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.tommahu.breezydial.data.breezy.BreezyClient
import dev.tommahu.breezydial.data.breezy.BreezyContract
import dev.tommahu.breezydial.data.breezy.BreezyLocationInfo
import dev.tommahu.breezydial.data.breezy.BreezyResult
import dev.tommahu.breezydial.widget.WidgetLocation
import dev.tommahu.breezydial.widget.WidgetPrefs
import dev.tommahu.breezydial.widget.WidgetUpdater
import kotlin.concurrent.thread

/** Shown when a widget is added (or reconfigured): pick which Breezy location it displays. */
class WidgetConfigActivity : Activity() {
    private val client by lazy { BreezyClient(this) }
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var status: TextView
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        // Backing out must leave the widget unplaced.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        status = TextView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(TextView(this).apply { text = "Choose a location"; textSize = 20f })
        root.addView(Button(this).apply {
            text = "Grant Breezy access"
            setOnClickListener { requestPermissions(arrayOf(BreezyContract.PERMISSION), 1) }
        })
        // Appearance is global to all widgets, so it is the app's own settings screen.
        root.addView(Button(this).apply {
            text = "Appearance (all widgets)"
            setOnClickListener { startActivity(Intent(context, SettingsActivity::class.java)) }
        })
        root.addView(status)
        root.addView(list)
        val scroll = ScrollView(this).apply { addView(root, MATCH_PARENT, WRAP_CONTENT) }
        applySystemBarPadding(scroll)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) load()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        load()
    }

    private fun load() = thread {
        val result = client.getLocations()
        runOnUiThread { show(result) }
    }

    private fun show(result: BreezyResult<List<BreezyLocationInfo>>) {
        list.removeAllViews()
        status.text = when (result) {
            is BreezyResult.Ok -> if (result.value.isEmpty()) "Breezy has no locations yet." else ""
            BreezyResult.NotInstalled -> "Breezy Weather is not installed."
            BreezyResult.PermissionDenied -> "Grant access to read Breezy Weather data."
            BreezyResult.UnknownLocation -> "Unknown location."
            BreezyResult.SharingDisabled -> "Enable data sharing in Breezy Weather settings."
            is BreezyResult.IncompatibleVersion -> "Breezy contract ${result.major}.${result.minor} is not supported."
            is BreezyResult.Failed -> "Error: ${result.error}"
        }
        if (result !is BreezyResult.Ok) return
        result.value.forEach { loc ->
            list.addView(Button(this).apply {
                text = loc.name + if (loc.isCurrentPosition) " (current position)" else ""
                setOnClickListener { choose(loc) }
            })
        }
    }

    private fun choose(loc: BreezyLocationInfo) {
        WidgetPrefs(this).set(widgetId, WidgetLocation(loc.id, loc.name, loc.latitude, loc.longitude, loc.isCurrentPosition))
        thread {
            WidgetUpdater.update(applicationContext, AppWidgetManager.getInstance(this), widgetId)
            runOnUiThread {
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                finish()
            }
        }
    }
}
