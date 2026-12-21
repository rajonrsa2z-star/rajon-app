package com.example.util

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {

    // API 24-safe ThreadLocal formatters (avoiding ThreadLocal.withInitial which requires API 26)
    private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    }

    private val shortTimeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MM/dd HH:mm:ss", Locale.US)
    }

    private val usd2 = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat = DecimalFormat("#,##0.00")
    }

    fun formatClock(timeMs: Long): String =
        timeFormat.get()?.format(Date(timeMs)) ?: "--:--:--"

    fun formatShortDateTime(timeMs: Long): String =
        shortTimeFormat.get()?.format(Date(timeMs)) ?: ""

    fun formatUsdt(value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        val sign = if (safe < 0) "-" else ""
        return "$sign$${usd2.get()?.format(abs(safe)) ?: "0.00"}"
    }

    fun formatSignedUsdt(value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        val sign = when {
            safe > 0.0001 -> "+"
            safe < -0.0001 -> "-"
            else -> ""
        }
        return "$sign$${usd2.get()?.format(abs(safe)) ?: "0.00"}"
    }

    fun formatPrice(price: Double): String {
        if (!price.isFinite() || price <= 0.0) return "0.00"
        return when {
            price >= 1000.0 -> DecimalFormat("#,##0.0").format(price)
            price >= 10.0 -> DecimalFormat("0.00").format(price)
            price >= 1.0 -> DecimalFormat("0.000").format(price)
            price >= 0.01 -> DecimalFormat("0.0000").format(price)
            price >= 0.0001 -> DecimalFormat("0.00000").format(price)
            else -> DecimalFormat("0.0000000").format(price)
        }
    }

    fun formatPercent(pct: Double): String {
        val safe = if (pct.isFinite()) pct else 0.0
        val sign = if (safe > 0) "+" else ""
        return "$sign${"%.2f".format(Locale.US, safe)}%"
    }

    fun formatCompactVolume(vol: Double): String {
        val safe = if (vol.isFinite() && vol > 0.0) vol else 0.0
        return when {
            safe >= 1_000_000_000 -> "${"%.1f".format(Locale.US, safe / 1_000_000_000)}B"
            safe >= 1_000_000 -> "${"%.1f".format(Locale.US, safe / 1_000_000)}M"
            safe >= 1_000 -> "${"%.0f".format(Locale.US, safe / 1_000)}K"
            else -> "${"%.0f".format(Locale.US, safe)}"
        }
    }

    fun formatMacd(valNum: Double): String {
        val safe = if (valNum.isFinite()) valNum else 0.0
        val sign = if (safe > 0) "+" else ""
        return when {
            abs(safe) >= 10.0 -> "$sign${"%.1f".format(Locale.US, safe)}"
            abs(safe) >= 0.1 -> "$sign${"%.3f".format(Locale.US, safe)}"
            else -> "$sign${"%.5f".format(Locale.US, safe)}"
        }
    }
}
