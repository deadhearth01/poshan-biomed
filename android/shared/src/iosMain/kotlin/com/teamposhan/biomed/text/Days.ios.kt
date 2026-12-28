package com.teamposhan.biomed.text

import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.secondsFromGMTForDate
import platform.Foundation.timeZoneForSecondsFromGMT

actual fun localOffsetMillis(atMillis: Long): Long =
    NSTimeZone.localTimeZone.secondsFromGMTForDate(NSDate.dateWithTimeIntervalSince1970(atMillis / 1000.0)) * 1000L

actual fun shortDate(epochDay: Long): String = NSDateFormatter().run {
    locale = NSLocale("${Words.language}_IN@numbers=latn")
    timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
    dateFormat = "d MMM yyyy"
    stringFromDate(NSDate.dateWithTimeIntervalSince1970(epochDay * 86_400.0))
}
