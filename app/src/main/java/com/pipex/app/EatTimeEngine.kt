package com.pipex.app

import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class PipexTimeframe(val label: String, val minutes: Int) {
    M1("M1", 1),
    M2("M2", 2),
    M3("M3", 3),
    M4("M4", 4),
    M5("M5", 5),
    M10("M10", 10),
    M15("M15", 15),
    M30("M30", 30),
    H1("H1", 60),
    H2("H2", 120),
    H4("H4", 240),
    D1("D1", 1440),
    W1("W1", 10080),
    MN("MN", 43200)
}

object EatTimeEngine {
    val eatZone: ZoneId = ZoneId.of("Africa/Nairobi") // UTC+3 year-round

    fun nowEat(): ZonedDateTime = ZonedDateTime.now(eatZone)

    fun formattedEatClock(): String {
        val formatter = DateTimeFormatter.ofPattern("HH:mm:ss 'EAT'")
        return nowEat().format(formatter)
    }

    fun activeSessionLabel(now: ZonedDateTime = nowEat()): String {
        val hour = now.hour
        return when {
            hour in 10..12 -> "London Open / Early Session (EAT)"
            hour in 15..18 -> "NY Overlap / Peak Volatility (EAT)"
            hour in 19..23 -> "NY Afternoon / Late Session (EAT)"
            else -> "Asian / Quiet Consolidation (EAT)"
        }
    }
}
