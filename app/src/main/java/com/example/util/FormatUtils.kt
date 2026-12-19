package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object FormatUtils {
    private val indonesiaLocale = Locale.forLanguageTag("id-ID")

    fun formatRupiah(amount: Long): String {
        val sb = StringBuilder(18)
        if (amount < 0L) {
            sb.append('-')
        }
        sb.append("Rp ")
        appendGroupedNumber(sb, if (amount < 0L) -amount else amount)
        return sb.toString()
    }

    fun formatRupiahShort(amount: Long): String {
        val abs = if (amount < 0L) -amount else amount
        val sign = if (amount < 0L) "-" else ""
        return when {
            abs >= 1_000_000_000L -> String.format(indonesiaLocale, "%s%.1fM", sign, abs / 1_000_000_000.0)
            abs >= 1_000_000L -> String.format(indonesiaLocale, "%s%.1fjt", sign, abs / 1_000_000.0)
            abs >= 1_000L -> String.format(indonesiaLocale, "%s%drb", sign, abs / 1_000L)
            else -> "$sign$abs"
        }
    }

    fun formatNumber(amount: Long): String {
        val sb = StringBuilder(14)
        if (amount < 0L) {
            sb.append('-')
        }
        appendGroupedNumber(sb, if (amount < 0L) -amount else amount)
        return sb.toString()
    }

    private fun appendGroupedNumber(sb: StringBuilder, value: Long) {
        if (value == Long.MIN_VALUE) {
            sb.append("9.223.372.036.854.775.808")
            return
        }
        val digits = value.toString()
        val len = digits.length
        for (i in 0 until len) {
            sb.append(digits[i])
            val remaining = len - i - 1
            if (remaining > 0 && remaining % 3 == 0) {
                sb.append('.')
            }
        }
    }

    fun todayDateKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    fun dateKeyFromMillis(millis: Long): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
    }

    fun shiftDateKey(dateKey: String, daysDelta: Int): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = parser.parse(dateKey) ?: Date()
        val cal = Calendar.getInstance().apply {
            time = date
            add(Calendar.DAY_OF_MONTH, daysDelta)
        }
        return parser.format(cal.time)
    }

    fun formatDisplayDate(dateKey: String): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val date = parser.parse(dateKey) ?: return dateKey
        val today = todayDateKey()
        val yesterday = shiftDateKey(today, -1)
        val formatted = SimpleDateFormat("EEEE, d MMM yyyy", indonesiaLocale).format(date)
        return when (dateKey) {
            today -> "Hari Ini • $formatted"
            yesterday -> "Kemarin • $formatted"
            else -> formatted
        }
    }

    fun formatDateTime(millis: Long): String {
        return SimpleDateFormat("dd/MM/yyyy HH:mm", indonesiaLocale).format(Date(millis))
    }

    fun formatTimeOnly(millis: Long): String {
        return SimpleDateFormat("HH:mm", indonesiaLocale).format(Date(millis))
    }

    fun currentHourOfDay(millis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.HOUR_OF_DAY)
    }

    fun generateReceiptNumber(dateKey: String, sequenceForDay: Int): String {
        val compactDate = dateKey.replace("-", "")
        val seq = (sequenceForDay + 1).toString().padStart(4, '0')
        return "INV-$compactDate-$seq"
    }
}
