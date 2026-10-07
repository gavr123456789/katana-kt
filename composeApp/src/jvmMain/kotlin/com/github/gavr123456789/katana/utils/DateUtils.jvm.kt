package com.github.gavr123456789.katana.utils

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

actual fun getDateGroup(timestamp: Long): String {
    val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()

    return when {
        date.isEqual(today) -> "Today"
        date.isEqual(today.minusDays(1)) -> "Yesterday"
        date.isAfter(today.minusDays(7)) -> "Previous 7 Days"
        date.isAfter(today.minusDays(30)) -> "Previous 30 Days"
        else -> "${date.month.name.lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }} ${date.year}"
    }
}

actual fun getCurrentTimeMillis(): Long = System.currentTimeMillis()
