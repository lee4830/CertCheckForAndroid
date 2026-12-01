package com.lee4830.certcheck

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

fun calendarDays(notAfter: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Int =
    ChronoUnit.DAYS.between(Instant.ofEpochMilli(now).atZone(zone).toLocalDate(),
        Instant.ofEpochMilli(notAfter).atZone(zone).toLocalDate()).toInt()

fun alertStage(notAfter: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Int? =
    when (calendarDays(notAfter, now, zone)) {
        in 0..3 -> 3
        in 4..15 -> 15
        in 16..30 -> 30
        else -> null
    }
