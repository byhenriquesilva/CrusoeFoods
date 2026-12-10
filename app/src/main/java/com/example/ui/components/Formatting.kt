package com.example.ui.components

import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val ptBrLocale = Locale.forLanguageTag("pt-BR")

fun todayIsoDate(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return sdf.format(Date())
}

fun formatIsoDateToBr(isoDate: String): String {
    if (isoDate.isBlank()) return "--/--/----"
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }
        val date = parser.parse(isoDate) ?: return isoDate
        SimpleDateFormat("dd/MM/yyyy", ptBrLocale).format(date)
    } catch (_: Exception) {
        isoDate
    }
}

fun utcMillisToIsoDate(utcMillis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date(utcMillis))
}

fun isoDateToUtcMillis(isoDate: String): Long {
    val trimmed = isoDate.trim()
    if (trimmed.length != 10) return System.currentTimeMillis()
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        val parsed = parser.parse(trimmed) ?: return System.currentTimeMillis()
        if (parser.format(parsed) == trimmed) parsed.time else System.currentTimeMillis()
    } catch (_: Exception) {
        System.currentTimeMillis()
    }
}

fun formatTimestampFull(timestamp: Timestamp?): String {
    val ts = timestamp ?: return "Sincronizando..."
    val sdf = SimpleDateFormat("dd/MM/yyyy • HH:mm:ss", ptBrLocale)
    return sdf.format(ts.toDate())
}

fun formatTimestampShort(timestamp: Timestamp?): String {
    val ts = timestamp ?: return "Agora"
    val sdf = SimpleDateFormat("dd/MM HH:mm", ptBrLocale)
    return sdf.format(ts.toDate())
}

fun formatCount(value: Long): String {
    return NumberFormat.getIntegerInstance(ptBrLocale).format(value)
}
