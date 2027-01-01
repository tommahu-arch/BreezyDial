package dev.tommahu.breezydial.tools

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import dev.tommahu.breezydial.render.DialOptions
import dev.tommahu.breezydial.render.DialRenderer
import dev.tommahu.breezydial.render.DialThemes
import dev.tommahu.breezydial.render.FakeData
import java.io.File
import java.io.FileOutputStream

/**
 * Debug builds only (src/debug, never in release). Renders every theme and option combination to PNG in
 * the app's cache so the dial can be inspected without a screen:
 *   adb shell am broadcast -n dev.tommahu.breezydial/.tools.RenderReceiver
 *   adb exec-out run-as dev.tommahu.breezydial cat cache/render/<theme>_n0_t0.png > out.png
 */
class RenderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val out = File(context.cacheDir, "render").apply { mkdirs() }
        val data = FakeData.sample()
        for (theme in DialThemes.all) for (numerals in listOf(false, true)) for (ticks in listOf(false, true)) {
            val bmp = DialRenderer(theme, DialOptions(numerals, ticks)).render(700, data)
            FileOutputStream(File(out, "${theme.id}_n${if (numerals) 1 else 0}_t${if (ticks) 1 else 0}.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        // Large renders for judging detail (faceting) up close.
        for (theme in DialThemes.all) {
            FileOutputStream(File(out, "big_${theme.id}.png")).use {
                DialRenderer(theme, DialOptions()).render(1800, data).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        // Precipitation histogram on, with the rim options that shrink the centre disc.
        for (theme in DialThemes.all) {
            FileOutputStream(File(out, "precip_${theme.id}.png")).use {
                DialRenderer(theme, DialOptions(showNumerals = true, showTicks = true, showPrecip = true))
                    .render(900, data).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        Log.i("BreezyDial", "RenderReceiver: wrote ${out.list()?.size} PNGs to $out")
    }
}
