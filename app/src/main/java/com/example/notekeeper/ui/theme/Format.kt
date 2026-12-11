package com.example.notekeeper.ui.theme

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Money {
    private val formatter = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
    private val wholeFormatter = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US))

    const val MASKED = "RM ••••••"

    /** "RM 12,480.50" (sign dropped). */
    fun format(sen: Long): String = "RM " + formatter.format(abs(sen) / 100.0)

    /** "RM 1,500" for round amounts such as limits. */
    fun formatWhole(sen: Long): String = "RM " + wholeFormatter.format(abs(sen) / 100)

    /** "+ RM 250.00" or "- RM 12.90". */
    fun signed(sen: Long): String = (if (sen >= 0) "+ " else "- ") + format(sen)

    /** Parses user input like "1,250.5" into sen; null when invalid or not positive. */
    fun parseToSen(input: CharSequence?): Long? {
        val cleaned = input?.toString()?.replace(",", "")?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return runCatching { BigDecimal(cleaned) }.getOrNull()
            ?.takeIf { it.signum() > 0 && it.scale() <= 2 }
            ?.movePointRight(2)
            ?.toLong()
    }
}

object Dates {
    private val locale = Locale.forLanguageTag("en-MY")
    private val time = SimpleDateFormat("h:mm a", locale)
    private val dayMonth = SimpleDateFormat("d MMM", locale)
    private val full = SimpleDateFormat("d MMM yyyy, h:mm a", locale)
    private val month = SimpleDateFormat("MMMM yyyy", locale)

    fun full(ts: Long): String = full.format(Date(ts))
    fun monthLabel(ts: Long): String = month.format(Date(ts))

    /** "9:41 am" */
    fun clock(ts: Long): String = time.format(Date(ts))

    /** "Today, 9:41 AM", "Yesterday, 8:02 PM" or "18 Nov, 1:15 PM". */
    fun relative(ts: Long, now: Long = System.currentTimeMillis()): String {
        val day = dayIndex(ts)
        val today = dayIndex(now)
        val prefix = when (day) {
            today -> "Today"
            today - 1 -> "Yesterday"
            else -> dayMonth.format(Date(ts))
        }
        return "$prefix, ${time.format(Date(ts))}"
    }

    fun isSameDay(a: Long, b: Long): Boolean = dayIndex(a) == dayIndex(b)

    fun startOfMonth(now: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun dayIndex(ts: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = ts }
        return c.get(Calendar.YEAR) * 400 + c.get(Calendar.DAY_OF_YEAR)
    }
}
