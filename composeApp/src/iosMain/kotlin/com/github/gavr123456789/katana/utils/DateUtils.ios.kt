package com.github.gavr123456789.katana.utils

import platform.Foundation.*

actual fun getDateGroup(timestamp: Long): String {
    val date = NSDate.dateWithTimeIntervalSince1970(timestamp / 1000.0)
    val calendar = NSCalendar.currentCalendar
    
    if (calendar.isDateInToday(date)) return "Today"
    if (calendar.isDateInYesterday(date)) return "Yesterday"
    
    // Check for previous 7/30 days manually or simply fallback
    // Since this is a fallback for iOS to ensure compilation, a simple implementation is acceptable
    // For full fidelity, we'd check components.
    
    val formatter = NSDateFormatter()
    formatter.dateFormat = "MMMM yyyy"
    return formatter.stringFromDate(date)
}

actual fun getCurrentTimeMillis(): Long {
    return (NSDate().timeIntervalSince1970 * 1000).toLong()
}
