package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object FormatUtils {
    private val indonesiaLocale = Locale.forLanguageTag("id-ID")

    fun formatRupiah(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(indonesiaLocale)
        return "Rp ${formatter.format(amount)}"
    }

    fun formatNumber(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(indonesiaLocale)
        return formatter.format(amount)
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
