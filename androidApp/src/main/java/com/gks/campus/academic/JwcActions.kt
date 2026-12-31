package com.gks.campus.academic

import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference

data class OperationStep(
    val method: String,
    val host: String,
    val path: String,
    val description: String,
)

data class OperationProposal(
    val actionId: String,
    val title: String,
    val purpose: String,
    val steps: List<OperationStep>,
    val receives: String,
    val storesLocally: String,
    val changesJwc: Boolean = false,
    val needsSession: Boolean = true,
) {
    fun fingerprint(): String {
        val canonical = buildString {
            append(actionId).append('|').append(title).append('|')
            steps.forEach { append(it.method).append(':').append(it.host).append(it.path).append(';') }
            append('|').append(receives).append('|').append(storesLocally).append('|')
            append(changesJwc).append('|').append(needsSession)
        }
        val bytes = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

data class ConsentReceipt(
    val proposalHash: String,
    val actionId: String,
    val issuedAt: Long,
    val expiresAt: Long,
)

/**
 * In-memory, single-use consent. Only AppViewModel calls [issue] after the user taps
 * “允许本次” in the consent dialog. Receipts cannot be loaded from storage, deep links
 * or a remote announcement and are invalidated when the process dies.
 */
class ConsentGate {
    private val active = AtomicReference<ConsentReceipt?>(null)

    fun issue(proposal: OperationProposal): ConsentReceipt {
        val now = System.currentTimeMillis()
        val receipt = ConsentReceipt(
            proposalHash = proposal.fingerprint(),
            actionId = proposal.actionId,
            issuedAt = now,
            expiresAt = now + VALID_FOR_MS,
        )
        active.set(receipt)
        return receipt
    }

    fun consume(proposal: OperationProposal, receipt: ConsentReceipt): Boolean {
        val current = active.get() ?: return false
        if (current !== receipt) return false
        if (current.actionId != proposal.actionId) return false
        if (current.proposalHash != proposal.fingerprint()) return false
        if (System.currentTimeMillis() > current.expiresAt) return false
        return active.compareAndSet(current, null)
    }

    fun revokeAll() {
        active.set(null)
    }

    companion object {
        const val VALID_FOR_MS = 90_000L
    }
}

object JwcActions {
    const val HOST = "jw.gxstnu.edu.cn"
    const val ORIGIN = "https://jw.gxstnu.edu.cn"
    const val PORTAL_URL = "$ORIGIN/jsxsd/"
    const val LOGIN_URL = "$ORIGIN/jsxsd/"

    const val OPEN_LOGIN = "open_login"
    const val OPEN_OFFICIAL = "open_official"
    const val GOTO_LOGIN = "goto_login"
    const val GOTO_PORTAL = "goto_portal"

    const val READ_TIMETABLE = "read_timetable"
    const val READ_GRADES = "read_grades"
    const val READ_EXAMS = "read_exams"
    const val READ_PROFILE = "read_profile"
    const val READ_NOTICES = "read_notices"
    const val READ_CALENDAR = "read_calendar"

    val readActionIds = listOf(READ_TIMETABLE, READ_GRADES, READ_EXAMS, READ_PROFILE, READ_NOTICES, READ_CALENDAR)

    private fun step(method: String, path: String, description: String) =
        OperationStep(method = method, host = HOST, path = path, description = description)

    fun proposal(actionId: String): OperationProposal = when (actionId) {
        READ_TIMETABLE -> OperationProposal(
            actionId = actionId,
            title = "读取学期理论课表",
            purpose = "从教务读取当前学期课表，在本机解析并刷新课表页；不会修改教务数据。",
            steps = listOf(
                step("GET", "/jsxsd/xskb/xskb_list.do?viweType=0", "读取教务默认展示的课表页面"),
            ),
            receives = "课程名称、教师、周次/节次、上课地点、课程号",
            storesLocally = "加密保存课表快照和最后授权更新时间",
        )

        READ_GRADES -> OperationProposal(
            actionId = actionId,
            title = "查询全部学期成绩",
            purpose = "读取课程成绩查询页、全部学期成绩列表，并逐门补查成绩构成明细，在本机解析并刷新学业页。只读，不导出、不打印。",
            steps = listOf(
                step("GET", "/jsxsd/kscj/cjcx_frm", "读取成绩查询页与学期选项"),
                step("POST", "/jsxsd/kscj/cjcx_list", "按全部学期、全部课程读取成绩并勾选返回平时分字段；每页200条，按需续页（最多5次）"),
                step("GET", "/jsxsd/kscj/pscj_list.do", "逐门补查成绩构成（最多8门并发、每门最多等待15秒；缺参数或总成绩为空则跳过）"),
            ),
            receives = "课程名称、课程号、学分、成绩、绩点、考核方式、开课学期、官方汇总，以及各门课的期末/平时/实践成绩与占比",
            storesLocally = "加密保存成绩快照、成绩构成明细和官方汇总",
        )

        READ_EXAMS -> OperationProposal(
            actionId = actionId,
            title = "查询考试安排",
            purpose = "按考试安排页当前默认学期读取考试列表，在本机解析。只读，不使用准考证打印。",
            steps = listOf(
                step("GET", "/jsxsd/xsks/xsksap_query", "读取考试查询页、默认学期与批次"),
                step("POST", "/jsxsd/xsks/xsksap_list", "按页面默认学期与批次读取考试列表；每页100条，按需续页"),
            ),
            receives = "考试课程、时间、考场、校区、场次、教师",
            storesLocally = "加密保存考试快照",
        )

        READ_PROFILE -> OperationProposal(
            actionId = actionId,
            title = "读取学籍卡片",
            purpose = "读取教务学籍卡片，仅保留所需的学籍字段到本机；不会读取或保存家庭住址、电话、身份证号等字段到快照。",
            steps = listOf(
                step("GET", "/jsxsd/grxx/xsxx", "读取学籍卡片页面"),
            ),
            receives = "院系、专业、学制、班级、学号、姓名、性别、出生日期、政治面貌、民族、入学日期、学习层次",
            storesLocally = "加密保存白名单内的学籍字段",
        )

        READ_NOTICES -> OperationProposal(
            actionId = actionId,
            title = "读取教务公告列表",
            purpose = "读取已收公告列表第一页（最多20条），在本机展示标题、时间与类别。不会查看公告详情、删除或回复。",
            steps = listOf(
                step("GET", "/jsxsd/ggly/ysgg_query", "读取已收公告页面"),
                step("POST", "/jsxsd/ggly/ysgg_query?type=list", "读取当前已收公告第一页"),
            ),
            receives = "公告标题、发布时间、类别、发布人、置顶与已读标记",
            storesLocally = "加密保存公告列表快照",
        )

        READ_CALENDAR -> OperationProposal(
            actionId = actionId,
            title = "读取教学周历",
            purpose = "读取当前默认学期的教学周历，在本机计算当前周次并帮助判断本周课程。只读。",
            steps = listOf(
                step("GET", "/jsxsd/jxzl/jxzl_query", "读取教学周历页面"),
            ),
            receives = "当前学期、各教学周日期范围与备注",
            storesLocally = "加密保存教学周历快照",
        )

        OPEN_LOGIN -> OperationProposal(
            actionId = actionId,
            title = "登录教务并取得会话",
            purpose = "由 App 通过 HTTPS 直接访问学校官方教务登录接口。密码仅在本次请求的内存中使用并发送给学校，不写入日志、源码、远端或本机存储；失败不会自动重试。",
            steps = listOf(
                step("GET", "/jsxsd/", "读取官方登录页当前公布的登录编码参数"),
                step("POST", "/jsxsd/xk/LoginToXk", "向学校提交账号、按官方页面规则编码的登录字段与会话音标；仅发往 jw.gxstnu.edu.cn"),
                step("GET", "/jsxsd/framework/xsrkxz.htmlx", "跟随学校登录后的同域跳转，确认会话已建立"),
                step("GET", "/jsxsd/framework/xsMainV.jsp", "初始化教务会话上下文（不保存页面内容）"),
            ),
            receives = "学校域的登录会话 Cookie（视为敏感凭据；密码不保存）",
            storesLocally = "仅把会话 Cookie 用 Android Keystore 支持的 AES-GCM 加密保存；密码只在本次请求的内存中短暂使用",
            changesJwc = false,
            needsSession = false,
        )

        OPEN_OFFICIAL -> OperationProposal(
            actionId = actionId,
            title = "到官方教务页面办理",
            purpose = "用系统浏览器打开学校官方教务首页。选课、退课、评教、报名、申请等写操作只在学校页面由你本人完成；本应用不预填、不代点、不抓取结果。",
            steps = listOf(
                step("BROWSER", "/jsxsd/", "交给系统浏览器打开官方页面；浏览器的请求由你本人在官方页面发起"),
            ),
            receives = "本应用不接收页面内容或写操作结果",
            storesLocally = "仅保存一次授权审计记录",
            changesJwc = false,
            needsSession = false,
        )

        else -> throw IllegalArgumentException("尝试请求未注册的教务能力：$actionId")
    }

    fun isNativeRead(actionId: String): Boolean = actionId in readActionIds
}
