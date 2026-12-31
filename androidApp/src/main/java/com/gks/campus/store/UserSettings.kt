package com.gks.campus.store

import android.content.Context
import android.content.SharedPreferences

/** Non-sensitive UI preferences and public control-plane cache only. */
class UserSettings(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("gks_user_settings", Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboarding_done", false)
        set(value) = prefs.edit().putBoolean("onboarding_done", value).apply()

    /** system / light / dark */
    var themeMode: String
        get() = prefs.getString("theme_mode", "system") ?: "system"
        set(value) = prefs.edit().putString("theme_mode", value).apply()

    /** soft / liquid / frosted / none */
    var materialLevel: String
        get() = prefs.getString("material_level_v2", "liquid") ?: "liquid"
        set(value) = prefs.edit().putString("material_level_v2", value).apply()

    var statsEnabled: Boolean
        get() = prefs.getBoolean("stats_enabled", false)
        set(value) = prefs.edit().putBoolean("stats_enabled", value).apply()

    var announcementsEtag: String?
        get() = prefs.getString("announcements_etag", null)
        set(value) = prefs.edit().putString("announcements_etag", value).apply()

    var announcementsJson: String?
        get() = prefs.getString("announcements_json", null)
        set(value) = prefs.edit().putString("announcements_json", value).apply()

    var installSecret: String
        get() = prefs.getString("install_secret", null)
            ?: java.util.UUID.randomUUID().toString().replace("-", "").also {
                prefs.edit().putString("install_secret", it).apply()
            }
        set(value) = prefs.edit().putString("install_secret", value).apply()

    var pendingAppOpen: Int
        get() = prefs.getInt("stats_pending_app_open", 0)
        set(value) = prefs.edit().putInt("stats_pending_app_open", value).apply()

    var pendingAnnouncementView: Int
        get() = prefs.getInt("stats_pending_announcement_view", 0)
        set(value) = prefs.edit().putInt("stats_pending_announcement_view", value).apply()

    var pendingUpdateCheck: Int
        get() = prefs.getInt("stats_pending_update_check", 0)
        set(value) = prefs.edit().putInt("stats_pending_update_check", value).apply()

    var statsSentDay: String
        get() = prefs.getString("stats_sent_day", "") ?: ""
        set(value) = prefs.edit().putString("stats_sent_day", value).apply()

    fun clearSensitiveAffectingDisplayOnly() {
        prefs.edit()
            .putString("announcements_etag", null)
            .putString("announcements_json", null)
            .putBoolean("stats_enabled", false)
            .putInt("stats_pending_app_open", 0)
            .putInt("stats_pending_announcement_view", 0)
            .putInt("stats_pending_update_check", 0)
            .putString("stats_sent_day", "")
            .apply()
    }
}
