package com.bhojnify.android.utils

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

private val INDIAN = Locale("en", "IN")

/** ₹1,23,456 – Indian digit grouping regardless of device locale, no paise. */
fun formatRupees(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(INDIAN).apply { maximumFractionDigits = 0 }
    val sign = if (amount < 0) "-" else ""
    return "$sign₹${nf.format(abs(amount))}"
}

/** Short form for stat tiles: ₹850, ₹12.4k, ₹3.2L. Small amounts are shown in full instead of "₹0.9k". */
fun formatRupeesCompact(amount: Double): String {
    val a = abs(amount)
    val sign = if (amount < 0) "-" else ""
    return when {
        a < 10_000 -> formatRupees(amount)
        a < 1_00_000 -> "$sign₹${String.format(Locale.US, "%.1f", a / 1_000)}k"
        else -> "$sign₹${String.format(Locale.US, "%.1f", a / 1_00_000)}L"
    }
}
