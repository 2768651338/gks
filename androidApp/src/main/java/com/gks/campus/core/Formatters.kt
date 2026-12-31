package com.gks.campus.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    fun timestamp(millis: Long): String {
        if (millis <= 0L) return "尚未授权更新"
        return SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(millis))
    }

    fun dateTime(millis: Long): String {
        if (millis <= 0L) return "--"
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(millis))
    }

    fun durationSince(millis: Long): String {
        if (millis <= 0L) return "无缓存"
        val diff = System.currentTimeMillis() - millis
        return when {
            diff < 60_000 -> "刚刚"
            diff < 3_600_000 -> "${diff / 60_000} 分钟前"
            diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
            else -> "${diff / 86_400_000} 天前"
        }
    }

    fun examDate(timeText: String): String {
        val first = timeText.substringBefore("~").trim()
        return first.ifEmpty { timeText }
    }

    fun examEnd(timeText: String): String = timeText.substringAfter("~", "").trim()

    fun gradeTone(score: String): Int = when (score.toDoubleOrNull()) {
        null -> 0
        in 90.0..100.0 -> 3
        in 80.0..89.99 -> 2
        in 60.0..79.99 -> 1
        else -> 0
    }
}
