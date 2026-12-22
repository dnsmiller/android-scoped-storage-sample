package com.sample.scoped_storage.core.ui

import java.util.Locale

private const val BINARY_UNIT_STEP = 1024
private val units = listOf("B", "KiB", "MiB", "GiB", "TiB", "PiB", "EiB")

fun Long.formatFileSize(locale: Locale = Locale.getDefault()): String {
    if (this < BINARY_UNIT_STEP) return "$this B"
    var value = toDouble()
    var unit = 0
    while (value >= BINARY_UNIT_STEP && unit < units.lastIndex) {
        value /= BINARY_UNIT_STEP
        unit++
    }
    return String.format(locale, "%.2f %s", value, units[unit])
}
