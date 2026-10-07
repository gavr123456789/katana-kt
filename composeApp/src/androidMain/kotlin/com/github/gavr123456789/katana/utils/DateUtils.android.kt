package com.github.gavr123456789.katana.utils

import java.util.Calendar
import java.util.Date
import java.util.Locale

actual fun getDateGroup(timestamp: Long): String {
    val date = Date(timestamp)
    val today = Calendar.getInstance()
    val itemDate = Calendar.getInstance()
    itemDate.time = date
    
    // Reset time part to compare dates only
    resetTime(today)
    resetTime(itemDate)
    
    val diff = today.timeInMillis - itemDate.timeInMillis
    val daysDiff = diff / (24 * 60 * 60 * 1000)
    
    return when {
        daysDiff == 0L -> "Today"
        daysDiff == 1L -> "Yesterday"
        daysDiff < 7 -> "Previous 7 Days"
        daysDiff < 30 -> "Previous 30 Days"
        else -> {
            val month = itemDate.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.getDefault())
            val year = itemDate.get(Calendar.YEAR)
            "$month $year"
        }
    }
}

private fun resetTime(calendar: Calendar) {
    calendar.set(Calendar.HOUR_OF_DAY, 0)
    calendar.set(Calendar.MINUTE, 0)
    calendar.set(Calendar.SECOND, 0)
    calendar.set(Calendar.MILLISECOND, 0)
}

actual fun getCurrentTimeMillis(): Long = System.currentTimeMillis()
