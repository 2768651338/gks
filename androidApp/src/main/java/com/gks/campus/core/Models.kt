package com.gks.campus.core

data class TimetableEntry(
    val weekday: Int,
    val periodIndex: Int,
    val periodLabel: String,
    val courseName: String,
    val teacher: String,
    val timeText: String,
    val room: String,
    val courseCode: String,
)

data class TimetableSnapshot(
    val term: String = "",
    val entries: List<TimetableEntry> = emptyList(),
    val fetchedAt: Long = 0L,
)

data class GradeSummary(
    val averageScore: String = "",
    val averageGpa: String = "",
    val averageScoreRaw: String = "",
    val totalCredits: String = "",
    val updatedAt: String = "",
)

data class GradeItem(
    val courseName: String,
    val courseCode: String = "",
    val term: String = "",
    val credits: String = "",
    val score: String = "",
    val gradePoint: String = "",
    val examType: String = "",
    val courseType: String = "",
    val courseCategory: String = "",
    val studyHours: String = "",
)

data class GradesSnapshot(
    val terms: List<String> = emptyList(),
    val items: List<GradeItem> = emptyList(),
    val summary: GradeSummary = GradeSummary(),
    val totalCount: Int = 0,
    val fetchedAt: Long = 0L,
)

data class ExamItem(
    val courseName: String,
    val courseCode: String = "",
    val timeText: String = "",
    val room: String = "",
    val campus: String = "",
    val session: String = "",
    val teacher: String = "",
    val sortMillis: Long? = null,
)

data class ExamsSnapshot(
    val term: String = "",
    val items: List<ExamItem> = emptyList(),
    val fetchedAt: Long = 0L,
)

data class ProfileField(
    val label: String,
    val value: String,
)

data class ProfileSnapshot(
    val school: String = "广西科技师范学院",
    val college: String = "",
    val major: String = "",
    val duration: String = "",
    val className: String = "",
    val studentId: String = "",
    val fields: List<ProfileField> = emptyList(),
    val fetchedAt: Long = 0L,
)

data class CalendarDay(
    val dateIso: String,
    val day: Int,
)

data class CalendarWeek(
    val index: Int,
    val label: String,
    val days: List<CalendarDay>,
    val note: String = "",
)

data class CalendarSnapshot(
    val term: String = "",
    val weeks: List<CalendarWeek> = emptyList(),
    val fetchedAt: Long = 0L,
)

data class NoticeItem(
    val id: String = "",
    val title: String,
    val time: String = "",
    val category: String = "",
    val publisher: String = "",
    val pinned: Boolean = false,
    val isNew: Boolean = false,
)

data class NoticesSnapshot(
    val items: List<NoticeItem> = emptyList(),
    val fetchedAt: Long = 0L,
)

data class AuditEntry(
    val at: Long,
    val actionTitle: String,
    val decision: String,
    val result: String,
)

data class AuditLog(
    val entries: List<AuditEntry> = emptyList(),
)
