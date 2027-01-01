package dev.tommahu.breezydial.ui

import android.view.View
import android.view.WindowInsets

/** targetSdk 36 is edge-to-edge: pad [view] by the system bars and display cutout. */
internal fun applySystemBarPadding(view: View, extra: Int = 0) {
    view.setOnApplyWindowInsetsListener { v, insets ->
        val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        v.setPadding(b.left + extra, b.top + extra, b.right + extra, b.bottom + extra)
        insets
    }
}
