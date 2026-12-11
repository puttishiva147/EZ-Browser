package com.ezflexz.browser

import android.graphics.Color

/**
 * Shared native colour tokens for the EZ Browser visual refresh.
 * The HTML reference is a visual specification only; this object is used by Android Views.
 */
internal object EzBrowserTheme {
    fun background(dark: Boolean, amoled: Boolean = false): Int = when {
        dark && amoled -> Color.BLACK
        dark -> Color.parseColor("#0A1F4D")
        else -> Color.parseColor("#E6F0FF")
    }

    fun surface(dark: Boolean, amoled: Boolean = false): Int = when {
        dark && amoled -> Color.parseColor("#101010")
        dark -> Color.parseColor("#12306E")
        else -> Color.WHITE
    }

    fun elevatedSurface(dark: Boolean): Int =
        Color.parseColor(if (dark) "#0F2E76" else "#D2E3FF")

    fun text(dark: Boolean): Int =
        Color.parseColor(if (dark) "#EAF3FF" else "#0A1F4D")

    fun muted(dark: Boolean): Int =
        Color.parseColor(if (dark) "#A9C3EA" else "#46608F")

    fun accent(dark: Boolean): Int =
        Color.parseColor(if (dark) "#BFD9FF" else "#0F2E76")

    fun outline(dark: Boolean): Int =
        Color.parseColor(if (dark) "#405B88" else "#B7CBEA")
}
