package com.gks.campus.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object WeekRules {
    private val weekBlock = Regex("""([0-9]+(?:\s*[-~]\s*[0-9]+)?(?:\s*[,，]\s*[0-9]+(?:\s*[-~]\s*[0-9]+)?)*)\s*周""")

    /**
     * Returns true when the course time text applies to [week]. Unknown formats stay visible
     * instead of silently hiding a course the school may have scheduled.
     */
    fun isActive(timeText: String, week: Int?): Boolean {
        if (week == null) return true
        val block = weekBlock.find(timeText)?.groupValues?.get(1) ?: return true
        val oddOnly = timeText.contains("单周") || timeText.contains("(单)") || timeText.contains("（单）")
        val evenOnly = timeText.contains("双周") || timeText.contains("(双)") || timeText.contains("（双）")
        if (oddOnly && week % 2 == 0) return false
        if (evenOnly && week % 2 == 1) return false
        for (piece in block.split(Regex("[,，]"))) {
            val p = piece.trim()
            val m = Regex("""(\d+)\s*[-~]\s*(\d+)""").matchEntire(p)
            if (m != null) {
                val a = m.groupValues[1].toIntOrNull() ?: continue
                val b = m.groupValues[2].toIntOrNull() ?: continue
                if (week in a..b) return true
            } else {
                p.toIntOrNull()?.let { if (it == week) return true }
            }
        }
        return false
    }

    fun currentWeek(calendar: CalendarSnapshot?, today: LocalDate = LocalDate.now()): CalendarWeek? {
        if (calendar == null) return null
        val iso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        return calendar.weeks.firstOrNull { w -> w.days.any { it.dateIso == iso } }
    }

    fun shortPeriod(label: String): String {
        val name = Regex("""^([^()（]+)""").find(label)?.groupValues?.get(1)?.trim().orEmpty()
        val time = Regex("""(\d{1,2}:\d{2})\s*[~～\-—]\s*(\d{1,2}:\d{2})""").find(label)
        return if (time != null) {
            "${name.ifEmpty { "课程" }}  ${time.groupValues[1]}–${time.groupValues[2]}"
        } else {
            label.take(28)
        }
    }

    fun weekdayName(day: Int): String = when (day) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "星期"
    }

    fun currentWeekday(today: LocalDate = LocalDate.now()): Int {
        // java.time uses Monday=1..Sunday=7.
        return today.dayOfWeek.value
    }

    fun formatMonthDay(dateIso: String): String {
        return runCatching {
            LocalDate.parse(dateIso).format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA))
        }.getOrDefault(dateIso)
    }
}
