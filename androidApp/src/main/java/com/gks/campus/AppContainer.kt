package com.gks.campus

import android.content.Context
import com.gks.campus.academic.AcademicGateway
import com.gks.campus.academic.ConsentGate
import com.gks.campus.core.AuditLog
import com.gks.campus.core.CalendarSnapshot
import com.gks.campus.core.ExamsSnapshot
import com.gks.campus.core.GradesSnapshot
import com.gks.campus.core.NoticesSnapshot
import com.gks.campus.core.ProfileSnapshot
import com.gks.campus.core.TimetableSnapshot
import com.gks.campus.remote.ControlPlaneClient
import com.gks.campus.store.SecureStore
import com.gks.campus.store.UserSettings

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val vault = SecureStore(appContext)
    val settings = UserSettings(appContext)
    val gate = ConsentGate()
    val remote = ControlPlaneClient(appContext)

    val gateway = AcademicGateway(
        cookieProvider = { sessionCookie() },
        gate = gate,
    )

    fun sessionCookie(): String? = vault.getText(KEY_SESSION)

    fun hasSession(): Boolean = sessionCookie()?.isNotBlank() == true

    fun saveSessionCookie(cookie: String) {
        vault.putText(KEY_SESSION, cookie.trim())
    }

    fun clearSession() {
        vault.delete(KEY_SESSION)
    }

    fun saveTimetable(value: TimetableSnapshot) = vault.putJson(KEY_TIMETABLE, value, TimetableSnapshot::class.java)
    fun timetable(): TimetableSnapshot? = vault.getJson(KEY_TIMETABLE, TimetableSnapshot::class.java)

    fun saveGrades(value: GradesSnapshot) = vault.putJson(KEY_GRADES, value, GradesSnapshot::class.java)
    fun grades(): GradesSnapshot? = vault.getJson(KEY_GRADES, GradesSnapshot::class.java)

    fun saveExams(value: ExamsSnapshot) = vault.putJson(KEY_EXAMS, value, ExamsSnapshot::class.java)
    fun exams(): ExamsSnapshot? = vault.getJson(KEY_EXAMS, ExamsSnapshot::class.java)

    fun saveProfile(value: ProfileSnapshot) = vault.putJson(KEY_PROFILE, value, ProfileSnapshot::class.java)
    fun profile(): ProfileSnapshot? = vault.getJson(KEY_PROFILE, ProfileSnapshot::class.java)

    fun saveNotices(value: NoticesSnapshot) = vault.putJson(KEY_NOTICES, value, NoticesSnapshot::class.java)
    fun notices(): NoticesSnapshot? = vault.getJson(KEY_NOTICES, NoticesSnapshot::class.java)

    fun saveCalendar(value: CalendarSnapshot) = vault.putJson(KEY_CALENDAR, value, CalendarSnapshot::class.java)
    fun calendar(): CalendarSnapshot? = vault.getJson(KEY_CALENDAR, CalendarSnapshot::class.java)

    fun auditEntries(): List<com.gks.campus.core.AuditEntry> =
        vault.getJson(KEY_AUDIT, AuditLog::class.java)?.entries ?: emptyList()

    fun appendAudit(entry: com.gks.campus.core.AuditEntry) {
        val old = auditEntries()
        val merged = (listOf(entry) + old).take(120)
        vault.putJson(KEY_AUDIT, AuditLog(merged), AuditLog::class.java)
    }

    fun saveAuditEntries(entries: List<com.gks.campus.core.AuditEntry>) {
        vault.putJson(KEY_AUDIT, AuditLog(entries.take(120)), AuditLog::class.java)
    }

    fun clearAllLocalData() {
        gateway // ensure gateway holds no state; consent receipt is revoked separately
        gate.revokeAll()
        vault.clearAll()
        settings.clearSensitiveAffectingDisplayOnly()
    }

    companion object {
        private const val KEY_SESSION = "session.dat"
        private const val KEY_TIMETABLE = "snapshot_timetable.dat"
        private const val KEY_GRADES = "snapshot_grades.dat"
        private const val KEY_EXAMS = "snapshot_exams.dat"
        private const val KEY_PROFILE = "snapshot_profile.dat"
        private const val KEY_NOTICES = "snapshot_notices.dat"
        private const val KEY_CALENDAR = "snapshot_calendar.dat"
        private const val KEY_AUDIT = "audit.dat"
    }
}
