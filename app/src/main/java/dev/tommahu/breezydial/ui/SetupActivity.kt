package dev.tommahu.breezydial.ui

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.content.Intent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.tommahu.breezydial.data.breezy.BreezyClient
import dev.tommahu.breezydial.data.breezy.BreezyContract
import dev.tommahu.breezydial.data.breezy.BreezyLocationInfo
import dev.tommahu.breezydial.data.breezy.BreezyResult
import kotlin.concurrent.thread

/** Milestone 1: request the permission, list Breezy locations, log one weather payload. */
class SetupActivity : Activity() {

    private val client by lazy { BreezyClient(this) }
    private lateinit var status: TextView
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        status = TextView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(Button(this).apply {
            text = "Settings (theme, hour numerals, ticks)"
            setOnClickListener { startActivity(Intent(this@SetupActivity, SettingsActivity::class.java)) }
        })
        root.addView(Button(this).apply {
            text = "Grant Breezy access"
            setOnClickListener { requestPermissions(arrayOf(BreezyContract.PERMISSION), REQ_PERMISSION) }
        })
        root.addView(Button(this).apply { text = "Reload locations"; setOnClickListener { refresh() } })
        root.addView(status)
        root.addView(list)
        root.addView(Button(this).apply {
            text = "Preview dial (fake data)"
            setOnClickListener { startActivity(Intent(this@SetupActivity, PreviewActivity::class.java)) }
        })
        root.addView(Button(this).apply {
            text = "Preview dial (fake data, gaps)"
            setOnClickListener {
                startActivity(Intent(this@SetupActivity, PreviewActivity::class.java).putExtra(PreviewActivity.EXTRA_GAPS, true))
            }
        })
        val scroll = ScrollView(this).apply { addView(root, MATCH_PARENT, WRAP_CONTENT) }
        applySystemBarPadding(scroll)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        refresh()
    }

    private fun refresh() {
        // Provider queries do IPC and decompression: keep them off the main thread.
        thread {
            val result = client.getLocations()
            runOnUiThread { show(result) }
        }
    }

    private fun show(result: BreezyResult<List<BreezyLocationInfo>>) {
        list.removeAllViews()
        status.text = when (result) {
            is BreezyResult.Ok -> "${result.value.size} location(s). Tap one to log its payload and preview the dial."
            BreezyResult.NotInstalled -> "Breezy Weather (org.breezyweather) is not installed."
            BreezyResult.PermissionDenied -> "Permission not granted. Tap \"Grant Breezy access\"."
            BreezyResult.UnknownLocation -> "Unknown location."
            BreezyResult.SharingDisabled -> "Breezy returned no data. Enable data sharing in Breezy Weather settings."
            is BreezyResult.IncompatibleVersion -> "Breezy contract ${result.major}.${result.minor} is not supported."
            is BreezyResult.Failed -> "Error: ${result.error}"
        }
        if (result !is BreezyResult.Ok) return
        result.value.forEach { loc ->
            list.addView(Button(this).apply {
                text = loc.name + if (loc.isCurrentPosition) " (current position)" else ""
                setOnClickListener {
                    logWeather(loc)
                    startActivity(
                        Intent(this@SetupActivity, PreviewActivity::class.java)
                            .putExtra(PreviewActivity.EXTRA_LOCATION_ID, loc.id)
                            .putExtra(PreviewActivity.EXTRA_LOCATION_NAME, loc.name)
                    )
                }
            })
        }
    }

    private fun logWeather(loc: BreezyLocationInfo) {
        thread {
            val result = client.getWeatherJson(loc.id)
            runOnUiThread {
                status.text = when (result) {
                    is BreezyResult.Ok -> {
                        // Logcat truncates long lines, so log in chunks.
                        Log.i(TAG, "Weather for ${loc.name}: ${result.value.length} chars")
                        result.value.chunked(3000).forEachIndexed { i, s -> Log.i(TAG, "[$i] $s") }
                        "Logged ${result.value.length} chars for ${loc.name} (adb logcat -s BreezyDial)"
                    }
                    else -> "Weather query failed: $result"
                }
            }
        }
    }

    private companion object {
        const val TAG = "BreezyDial"
        const val REQ_PERMISSION = 1
    }
}
