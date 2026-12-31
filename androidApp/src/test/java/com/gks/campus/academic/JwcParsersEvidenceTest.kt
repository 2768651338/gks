package com.gks.campus.academic

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Runs the production parsers against real, previously authorised response structures stored
 * only in the temporary E: evidence directory. No fabricated fixtures are kept in the repo.
 */
class JwcParsersEvidenceTest {
    private val dir: File? = System.getenv("GKS_EVIDENCE_DIR")?.let(::File)?.takeIf { it.isDirectory }

    private fun read(name: String): String = File(dir, name).readText(Charsets.UTF_8)

    @Test
    fun timetableFromRealResponse() {
        assumeTrue("GKS_EVIDENCE_DIR not provided", dir != null)
        val snap = JwcParsers.parseTimetable(read("timetable_data.html"), 123L)
        assertTrue(snap.entries.size >= 30)
        assertTrue(snap.term.isNotBlank())
        assertTrue(snap.entries.all { it.weekday in 1..7 && it.periodIndex >= 1 && it.courseName.isNotBlank() })
        assertTrue(snap.entries.any { it.teacher.isNotBlank() && it.room.isNotBlank() && it.timeText.contains("周") })
        assertEquals(123L, snap.fetchedAt)
    }

    @Test
    fun gradesFromRealResponse() {
        assumeTrue("GKS_EVIDENCE_DIR not provided", dir != null)
        val form = read("grades.html")
        val payload = read("grades_list.json")
        val snap = JwcParsers.parseGrades(form, listOf(payload), 456L)
        assertEquals(59, snap.totalCount)
        // The saved evidence file is page 1 requested with pageSize=20; parser must report
        // exact parsed row count and keep the school's totalCount=59 without fabricating rows.
        assertEquals(20, snap.items.size)
        assertTrue(snap.totalCount > snap.items.size)
        assertTrue(snap.summary.averageScore.isNotBlank() && snap.summary.averageGpa.isNotBlank())
        assertTrue(snap.terms.isNotEmpty())
        assertTrue(snap.items.all { it.courseName.isNotBlank() && it.term.isNotBlank() && it.score.isNotBlank() })
        assertTrue(snap.items.any { it.credits.isNotBlank() && it.gradePoint.isNotBlank() })
    }

    @Test
    fun examsFromRealResponse() {
        assumeTrue("GKS_EVIDENCE_DIR not provided", dir != null)
        val snap = JwcParsers.parseExams(read("exams.html"), listOf(read("exams_list.json")), 789L)
        assertEquals(2, snap.items.size)
        assertTrue(snap.term.isNotBlank())
        assertTrue(snap.items.all { it.courseName.isNotBlank() && it.timeText.isNotBlank() && it.room.isNotBlank() })
        assertTrue(snap.items.any { it.sortMillis != null })
    }

    @Test
    fun profileFromRealResponse() {
        assumeTrue("GKS_EVIDENCE_DIR not provided", dir != null)
        val snap = JwcParsers.parseProfile(read("profile.html"), 11L)
        assertTrue(snap.studentId.isNotBlank())
        assertTrue(snap.college.isNotBlank() && snap.major.isNotBlank() && snap.className.isNotBlank())
        assertTrue(snap.fields.any { it.label == "姓名" && it.value.isNotBlank() })
        // Data minimisation: restricted fields must not enter the snapshot.
        assertFalse(snap.fields.any { it.label in setOf("联系电话", "本人电话", "家庭现住址", "身份证编号", "入学考号") })
    }

    @Test
    fun calendarFromRealResponse() {
        assumeTrue("GKS_EVIDENCE_DIR not provided", dir != null)
        val snap = JwcParsers.parseCalendar(read("calendar.html"), 22L)
        assertEquals(19, snap.weeks.size)
        assertTrue(snap.term.isNotBlank())
        assertTrue(snap.weeks.all { it.days.size == 7 && it.days.all { d -> d.dateIso.length == 10 } })
        // Consecutive teaching weeks must have contiguous dates.
        val first = snap.weeks.first().days.first().dateIso
        assertTrue(first.endsWith("-09-07"))
        val week17 = snap.weeks.first { it.index == 17 }
        assertEquals("2026-12-30", week17.days[2].dateIso)
    }

    @Test
    fun emptyNoticesFromRealResponseIsValid() {
        assumeTrue("GKS_EVIDENCE_DIR not provided", dir != null)
        val snap = JwcParsers.parseNotices(read("notices_list.json"), 33L)
        assertEquals(0, snap.items.size)
    }
}
