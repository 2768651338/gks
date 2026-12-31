package com.gks.campus

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.browser.customtabs.CustomTabsIntent
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.gks.campus.academic.ConsentDeniedException
import com.gks.campus.academic.GatewayResult
import com.gks.campus.academic.JwcActions
import com.gks.campus.academic.JwcNetworkException
import com.gks.campus.academic.JwcParseException
import com.gks.campus.academic.JwcSessionExpiredException
import com.gks.campus.academic.NotLoggedInException
import com.gks.campus.academic.OperationProposal
import com.gks.campus.core.AuditEntry
import com.gks.campus.core.CalendarSnapshot
import com.gks.campus.core.ExamsSnapshot
import com.gks.campus.core.GradesSnapshot
import com.gks.campus.core.NoticesSnapshot
import com.gks.campus.core.ProfileSnapshot
import com.gks.campus.core.TimetableSnapshot
import com.gks.campus.remote.AnnouncementResponse
import com.gks.campus.remote.ControlPlaneClient
import com.gks.campus.remote.RemoteAnnouncement
import com.gks.campus.remote.RemoteCheckResult
import com.gks.campus.remote.UpdateManifest
import com.gks.campus.remote.UpdateVerification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicBoolean

data class AppUiState(
    val onboardingDone: Boolean = false,
    val selectedTab: Int = 0,
    val academicSub: String = "grades",
    val timetable: TimetableSnapshot? = null,
    val grades: GradesSnapshot? = null,
    val exams: ExamsSnapshot? = null,
    val profile: ProfileSnapshot? = null,
    val notices: NoticesSnapshot? = null,
    val calendar: CalendarSnapshot? = null,
    val sessionPresent: Boolean = false,
    val proposal: OperationProposal? = null,
    val busyActionId: String? = null,
    val message: String? = null,
    val audit: List<AuditEntry> = emptyList(),
    val showLogin: Boolean = false,
    val themeMode: String = "system",
    val materialLevel: String = "liquid",
    val statsEnabled: Boolean = false,
    val announcements: List<RemoteAnnouncement> = emptyList(),
    val remoteReachable: Boolean = false,
    val remoteMessage: String = "",
    val remoteCheckedAt: Long = 0L,
    val update: UpdateManifest? = null,
    val updateBusy: Boolean = false,
    val remoteLoading: Boolean = false,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GksApplication
    private val container = app.app
    private val settings = container.settings
    private val gson = Gson()
    private val statsSending = AtomicBoolean(false)
    private var pendingLoginAccount: String? = null
    private var pendingLoginPassword: String? = null
    @Volatile private var cachedCookie: String? = null
    @Volatile private var verifiedUpdateFile: java.io.File? = null
    private val auditExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    var ui by mutableStateOf(AppUiState())
        private set

    init {
        ui = AppUiState(
            onboardingDone = settings.onboardingDone,
            themeMode = settings.themeMode,
            materialLevel = settings.materialLevel,
            statsEnabled = settings.statsEnabled,
        )
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val cookie = container.sessionCookie()
                val type = object : TypeToken<AnnouncementResponse>() {}.type
                val cachedAnn: List<RemoteAnnouncement> = runCatching {
                    if (settings.announcementsJson.isNullOrBlank()) emptyList()
                    else gson.fromJson<AnnouncementResponse>(settings.announcementsJson, type).items
                }.getOrDefault(emptyList())
                VaultSnapshot(
                    cookie = cookie,
                    timetable = container.timetable(),
                    grades = container.grades(),
                    exams = container.exams(),
                    profile = container.profile(),
                    notices = container.notices(),
                    calendar = container.calendar(),
                    audit = container.auditEntries(),
                    announcements = cachedAnn,
                )
            }
            cachedCookie = loaded.cookie
            val mergedAudit = (ui.audit + loaded.audit).distinctBy { it.at to it.actionTitle + it.result }.take(120)
            ui = ui.copy(
                timetable = loaded.timetable,
                grades = loaded.grades,
                exams = loaded.exams,
                profile = loaded.profile,
                notices = loaded.notices,
                calendar = loaded.calendar,
                sessionPresent = !loaded.cookie.isNullOrBlank(),
                audit = mergedAudit,
                announcements = loaded.announcements,
            )
            if (ui.onboardingDone) {
                queueEvent(appOpen = 1)
                refreshRemote(silent = true)
            }
        }
    }

    private data class VaultSnapshot(
        val cookie: String?,
        val timetable: TimetableSnapshot?,
        val grades: GradesSnapshot?,
        val exams: ExamsSnapshot?,
        val profile: ProfileSnapshot?,
        val notices: NoticesSnapshot?,
        val calendar: CalendarSnapshot?,
        val audit: List<AuditEntry>,
        val announcements: List<RemoteAnnouncement>,
    )

    /** Updates UI audit list synchronously and writes encrypted disk state off the main thread. */
    private fun audit(title: String, decision: String, result: String) {
        val entry = AuditEntry(System.currentTimeMillis(), title, decision, result)
        val snapshot: List<AuditEntry> = (listOf(entry) + ui.audit).take(120)
        ui = ui.copy(audit = snapshot)
        val toPersist = snapshot
        auditExecutor.execute {
            runCatching { container.saveAuditEntries(toPersist) }
        }
    }

    fun dismissMessage() {
        ui = ui.copy(message = null)
    }

    fun selectTab(index: Int) {
        ui = ui.copy(selectedTab = index)
    }

    fun selectAcademicSub(sub: String) {
        if (sub !in listOf("grades", "exams", "profile", "notices", "calendar")) return
        ui = ui.copy(selectedTab = 2, academicSub = sub)
    }

    fun completeOnboarding() {
        settings.onboardingDone = true
        ui = ui.copy(onboardingDone = true)
        queueEvent(appOpen = 1)
        refreshRemote(silent = true)
    }

    fun setThemeMode(mode: String) {
        if (mode !in listOf("system", "light", "dark")) return
        settings.themeMode = mode
        ui = ui.copy(themeMode = mode)
    }

    fun setMaterialLevel(level: String) {
        if (level !in listOf("soft", "liquid", "frosted", "none")) return
        settings.materialLevel = level
        ui = ui.copy(materialLevel = level)
    }

    fun requestAction(actionId: String) {
        if (ui.busyActionId != null) {
            ui = ui.copy(message = "上一个教务操作仍在进行，请稍候")
            return
        }
        val proposal = runCatching { JwcActions.proposal(actionId) }.getOrNull() ?: return
        if (actionId == JwcActions.OPEN_LOGIN) {
            pendingLoginAccount = null
            pendingLoginPassword = null
            ui = ui.copy(showLogin = true, message = null)
            return
        }
        if (proposal.needsSession && cachedCookie.isNullOrBlank()) {
            ui = ui.copy(message = "尚未连接教务，请先点击“连接教务”并授权打开官方登录页")
            return
        }
        ui = ui.copy(proposal = proposal)
    }

    /** Called by the native login form after local validation. No network happens until consent. */
    fun requestLogin(account: String, password: String) {
        if (ui.busyActionId != null) {
            ui = ui.copy(message = "上一个教务操作仍在进行，请稍候")
            return
        }
        if (account.isBlank() || password.isEmpty()) {
            ui = ui.copy(message = "请输入学号和密码")
            return
        }
        pendingLoginAccount = account.trim()
        pendingLoginPassword = password
        ui = ui.copy(proposal = JwcActions.proposal(JwcActions.OPEN_LOGIN))
    }

    fun cancelLoginForm() {
        pendingLoginAccount = null
        pendingLoginPassword = null
        ui = ui.copy(showLogin = false, message = null)
        audit("关闭登录页", "取消", "未发起教务登录网络请求")
    }

    fun denyProposal() {
        val p = ui.proposal ?: return
        if (p.actionId == JwcActions.OPEN_LOGIN) {
            pendingLoginAccount = null
            pendingLoginPassword = null
        }
        ui = ui.copy(proposal = null)
        audit(p.title, "未允许", "未发出教务网络请求")
        ui = ui.copy(message = "已取消，未发出教务网络请求")
    }

    fun approveProposal() {
        val p = ui.proposal ?: return
        if (ui.busyActionId != null) return
        val receipt = container.gate.issue(p)
        ui = ui.copy(proposal = null)
        when (p.actionId) {
            JwcActions.OPEN_LOGIN -> {
                val account = pendingLoginAccount
                val password = pendingLoginPassword
                pendingLoginAccount = null
                pendingLoginPassword = null
                if (account.isNullOrBlank() || password.isNullOrEmpty()) {
                    ui = ui.copy(message = "登录信息已失效，请重新输入后再授权")
                    return
                }
                executeLogin(p, receipt, account, password)
            }
            JwcActions.OPEN_OFFICIAL -> {
                if (!container.gate.consume(p, receipt)) {
                    ui = ui.copy(message = "授权回执已失效，请重新确认")
                    return
                }
                audit(p.title, "已允许", "交给系统浏览器打开官方教务，本应用不代填、不提交")
                openOfficialPortal()
            }
            else -> executeRead(p, receipt)
        }
    }

    private fun executeLogin(
        p: OperationProposal,
        receipt: com.gks.campus.academic.ConsentReceipt,
        account: String,
        password: String,
    ) {
        ui = ui.copy(busyActionId = p.actionId)
        audit(p.title, "已允许", "已发出一次 HTTPS 登录请求，密码仅用于本次请求")
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { container.gateway.executeLogin(p, receipt, account, password) }
            }
            val cookie = outcome.getOrNull()
            val error = outcome.exceptionOrNull()
            if (!cookie.isNullOrBlank()) {
                cachedCookie = cookie
                withContext(Dispatchers.IO) { container.saveSessionCookie(cookie) }
                ui = ui.copy(
                    busyActionId = null,
                    sessionPresent = true,
                    showLogin = false,
                    message = "已连接教务；会话已由 Android Keystore 加密保存，密码未保存",
                )
                audit("登录教务", "已完成", "仅保存学校域加密会话，未保存密码")
            } else {
                val msg = when (error) {
                    is JwcParseException, is JwcNetworkException -> error.message ?: "登录失败"
                    is ConsentDeniedException -> "授权回执无效或已过期，请重新确认"
                    else -> "登录失败（${error?.javaClass?.simpleName ?: "未知错误"}），未保存会话且未自动重试"
                }
                ui = ui.copy(busyActionId = null, showLogin = true, message = msg)
                audit("登录教务", "失败", msg.take(120))
            }
        }
    }

    private fun openOfficialPortal() {
        val context = app
        val uri = Uri.parse(JwcActions.PORTAL_URL)
        try {
            val intent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(false)
                .build()
                .intent
                .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent.setData(uri))
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            try {
                context.startActivity(fallback)
            } catch (_: Exception) {
                ui = ui.copy(message = "未找到可打开官方教务页面的浏览器")
            }
        }
    }

    private fun executeRead(p: OperationProposal, receipt: com.gks.campus.academic.ConsentReceipt) {
        ui = ui.copy(busyActionId = p.actionId)
        audit(p.title, "已允许", "已发出本次只读请求")
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { container.gateway.execute(p, receipt) }
            }
            val result = outcome.getOrNull()
            val error = outcome.exceptionOrNull()
            val now = System.currentTimeMillis()
            if (result != null) {
                withContext(Dispatchers.IO) { applyResultToVault(result) }
                applyResultToUi(result)
                ui = ui.copy(
                    busyActionId = null,
                    message = successMessage(p.actionId, now),
                )
                audit(p.title, "执行结果", "成功：数据已在本机解析并加密保存")
            } else {
                var msg = error?.message ?: "读取失败，已保留旧快照"
                if (error is JwcSessionExpiredException) {
                    withContext(Dispatchers.IO) { container.clearSession() }
                    cachedCookie = null
                    msg = "教务会话已过期，旧数据已保留。请重新授权登录后再查询"
                } else if (error is NotLoggedInException) {
                    msg = "尚未连接教务，请重新授权登录"
                } else if (error is JwcNetworkException) {
                    msg = error.message ?: "连接教务失败，未自动重试"
                } else if (error is JwcParseException) {
                    msg = "页面结构已变化或返回异常，已保留旧快照：${error.message}"
                } else if (error is ConsentDeniedException) {
                    msg = "授权回执无效或已过期，请重新确认"
                }
                ui = ui.copy(
                    busyActionId = null,
                    sessionPresent = !cachedCookie.isNullOrBlank(),
                    message = msg,
                )
                audit(p.title, "执行结果", "失败（${error?.javaClass?.simpleName ?: "未知"}）：${msg.take(100)}")
            }
        }
    }

    private fun applyResultToVault(result: GatewayResult) {
        result.timetable?.let { container.saveTimetable(it) }
        result.grades?.let { container.saveGrades(it) }
        result.exams?.let { container.saveExams(it) }
        result.profile?.let { container.saveProfile(it) }
        result.notices?.let { container.saveNotices(it) }
        result.calendar?.let { container.saveCalendar(it) }
    }

    private fun applyResultToUi(result: GatewayResult) {
        val current = ui
        var next = current
        result.timetable?.let { next = next.copy(timetable = it) }
        result.grades?.let { next = next.copy(grades = it) }
        result.exams?.let { next = next.copy(exams = it) }
        result.profile?.let { next = next.copy(profile = it) }
        result.notices?.let { next = next.copy(notices = it) }
        result.calendar?.let { next = next.copy(calendar = it) }
        ui = next
    }

    private fun successMessage(actionId: String, at: Long): String = when (actionId) {
        JwcActions.READ_TIMETABLE -> "课表已更新并加密保存在本机"
        JwcActions.READ_GRADES -> "成绩已更新并加密保存在本机"
        JwcActions.READ_EXAMS -> "考试安排已更新并加密保存在本机"
        JwcActions.READ_PROFILE -> "学籍信息已更新并加密保存在本机"
        JwcActions.READ_NOTICES -> "公告列表已更新并加密保存在本机"
        JwcActions.READ_CALENDAR -> "教学周历已更新，可在首页查看本周课程"
        else -> "读取完成，本机数据已更新"
    }

    // ── Remote control plane ─────────────────────────────────────────────────

    private fun queueEvent(appOpen: Int = 0, announcementView: Int = 0, updateCheck: Int = 0) {
        if (!settings.statsEnabled) return
        if (appOpen > 0) settings.pendingAppOpen = (settings.pendingAppOpen + appOpen).coerceAtMost(100)
        if (announcementView > 0) settings.pendingAnnouncementView = (settings.pendingAnnouncementView + announcementView).coerceAtMost(100)
        if (updateCheck > 0) settings.pendingUpdateCheck = (settings.pendingUpdateCheck + updateCheck).coerceAtMost(100)
        flushStats()
    }

    fun markAnnouncementViewed() {
        if (settings.statsEnabled) {
            queueEvent(announcementView = 1)
        }
    }

    private fun flushStats() {
        if (!settings.statsEnabled) return
        if (!statsSending.compareAndSet(false, true)) return
        val sentApp = settings.pendingAppOpen
        val sentAnn = settings.pendingAnnouncementView
        val sentUpdate = settings.pendingUpdateCheck
        val events = linkedMapOf<String, Int>()
        if (sentApp > 0) events["app_open"] = sentApp
        if (sentAnn > 0) events["announcement_view"] = sentAnn
        if (sentUpdate > 0) events["update_check"] = sentUpdate
        val payload = ControlPlaneClient.buildStatsPayload(
            versionCode = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME,
            androidApi = android.os.Build.VERSION.SDK_INT,
            installSecret = settings.installSecret,
            events = events,
        )
        if (payload == null) {
            statsSending.set(false)
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { container.remote.sendStats(payload) }.getOrDefault(false)
            }
            if (ok) {
                settings.pendingAppOpen = (settings.pendingAppOpen - sentApp).coerceAtLeast(0)
                settings.pendingAnnouncementView = (settings.pendingAnnouncementView - sentAnn).coerceAtLeast(0)
                settings.pendingUpdateCheck = (settings.pendingUpdateCheck - sentUpdate).coerceAtLeast(0)
            }
            statsSending.set(false)
        }
    }

    fun refreshRemote(silent: Boolean = false) {
        if (ui.remoteLoading) return
        val etag = settings.announcementsEtag
        ui = ui.copy(remoteLoading = true, remoteMessage = if (silent) ui.remoteMessage else "正在检查公告与更新…")
        viewModelScope.launch {
            val result: RemoteCheckResult = withContext(Dispatchers.IO) {
                runCatching { container.remote.checkRemote(BuildConfig.VERSION_CODE, etag) }
                    .getOrElse { RemoteCheckResult(reachable = false, message = "服务暂不可用（${it.javaClass.simpleName}）") }
            }
            if (result.announcements != null) {
                settings.announcementsJson = gson.toJson(AnnouncementResponse(result.announcements))
                ui = ui.copy(announcements = result.announcements)
            }
            if (!result.announcementsEtag.isNullOrBlank()) {
                settings.announcementsEtag = result.announcementsEtag
            }
            val newestUpdate = result.update?.takeIf { it.versionCode > BuildConfig.VERSION_CODE }
            ui = ui.copy(
                remoteLoading = false,
                remoteReachable = result.reachable,
                remoteCheckedAt = System.currentTimeMillis(),
                remoteMessage = when {
                    !result.reachable && !silent -> result.message.ifEmpty { "服务暂不可用；教务本地功能不受影响" }
                    result.reachable && !silent && newestUpdate == null && result.message.isEmpty() -> "公告与更新已是最新"
                    !silent && newestUpdate != null -> "发现新版本 ${newestUpdate.versionName}"
                    else -> result.message
                },
                update = newestUpdate ?: ui.update,
            )
            queueEvent(updateCheck = 1)
        }
    }

    fun downloadUpdate() {
        val manifest = ui.update ?: return
        if (ui.updateBusy) return
        val cachedVerified = verifiedUpdateFile?.takeIf { it.isFile && it.length() == manifest.sizeBytes }
        if (cachedVerified != null) {
            launchVerifiedInstall(cachedVerified)
            return
        }
        ui = ui.copy(updateBusy = true, message = "正在下载并校验更新包，请保持网络连接…")
        viewModelScope.launch {
            val verified = withContext(Dispatchers.IO) { container.remote.downloadAndVerify(manifest) }
            ui = ui.copy(updateBusy = false)
            when (verified) {
                is UpdateVerification.Verified -> {
                    verifiedUpdateFile = verified.file
                    launchVerifiedInstall(verified.file)
                }
                is UpdateVerification.Rejected -> {
                    ui = ui.copy(message = "已拒绝更新：${verified.reason}")
                    Log.w("GksUpdate", "update_rejected reason=${verified.reason}")
                }
            }
        }
    }

    /**
     * Android 8+ requires the user to explicitly allow "Install unknown apps" for this app.
     * Without that app-op, PackageInstaller aborts silently after staging. Guide the user
     * to the exact system settings toggle and reuse the verified file on their return.
     */
    private fun launchVerifiedInstall(file: java.io.File) {
        if (android.os.Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            ui = ui.copy(message = "更新包哈希与签名校验已通过。请先在系统设置中允许“安装未知应用”，完成后回来再点一次即可直接安装（无需重新下载）")
            runCatching {
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${app.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                app.startActivity(intent)
            }.onFailure {
                ui = ui.copy(message = "无法打开系统“安装未知应用”设置页，请手动前往系统设置开启后再试")
            }
            return
        }
        ui = ui.copy(message = "更新包哈希与签名校验通过，请在系统弹窗中确认安装")
        runCatching { container.remote.installVerified(file) }
            .onFailure { ui = ui.copy(message = "无法打开系统安装器：${it.javaClass.simpleName}") }
    }

    // ── Stats / privacy controls ─────────────────────────────────────────────

    fun confirmEnableStats() {
        if (settings.statsEnabled) return
        settings.statsEnabled = true
        settings.statsSentDay = LocalDate.now(ZoneOffset.UTC).toString()
        ui = ui.copy(statsEnabled = true, message = "匿名统计已开启，仅发送版本、事件计数和每日不可关联令牌")
        queueEvent(appOpen = 1)
    }

    fun disableStats() {
        settings.statsEnabled = false
        settings.pendingAppOpen = 0
        settings.pendingAnnouncementView = 0
        settings.pendingUpdateCheck = 0
        ui = ui.copy(statsEnabled = false, message = "匿名统计已关闭，本地待发送计数已清空")
    }

    // ── Session/local data ───────────────────────────────────────────────────

    fun logoutSession() {
        container.gate.revokeAll()
        cachedCookie = null
        viewModelScope.launch(Dispatchers.IO) { container.clearSession() }
        ui = ui.copy(sessionPresent = false, message = "已退出教务会话；本地课表等快照仍保留，可另行清除")
        audit("退出教务会话", "已完成", "删除本机会话密文；未清除课表/成绩缓存")
    }

    fun clearAccountCache() {
        cachedCookie = null
        viewModelScope.launch(Dispatchers.IO) {
            container.clearSession()
            container.clearAllLocalData()
        }
        settings.clearSensitiveAffectingDisplayOnly()
        val cleared = AppUiState(
            onboardingDone = true,
            selectedTab = 0,
            sessionPresent = false,
            audit = emptyList(),
            themeMode = ui.themeMode,
            materialLevel = ui.materialLevel,
            statsEnabled = false,
        )
        ui = cleared
        audit("清除本机数据", "已完成", "清除会话、所有加密快照、授权记录、公告缓存与匿名统计待发送计数")
        ui = ui.copy(message = "已清除本机教务缓存、会话与授权记录")
    }

    fun consumeOfficialPortalForTest() { /* no-op: browser handoff is a real user action */ }
}
