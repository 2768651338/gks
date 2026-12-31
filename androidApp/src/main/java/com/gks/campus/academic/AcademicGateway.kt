package com.gks.campus.academic

import android.util.Log
import com.google.gson.JsonParser
import com.gks.campus.core.CalendarSnapshot
import com.gks.campus.core.ExamsSnapshot
import com.gks.campus.core.GradesSnapshot
import com.gks.campus.core.NoticesSnapshot
import com.gks.campus.core.ProfileSnapshot
import com.gks.campus.core.TimetableSnapshot
import java.io.IOException
import android.util.Base64
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.jsoup.Jsoup

class ConsentDeniedException : Exception("授权回执无效、已使用或已过期，请重新确认")
class NotLoggedInException : Exception("尚未连接教务，请先授权登录")
class JwcNetworkException(message: String) : Exception(message)

private data class PscjTask(
    val index: Int,
    val xs0101id: String,
    val jx0404id: String,
    val cj0708id: String,
    val zcj: String,
)

data class GatewayResult(
    val timetable: TimetableSnapshot? = null,
    val grades: GradesSnapshot? = null,
    val exams: ExamsSnapshot? = null,
    val profile: ProfileSnapshot? = null,
    val notices: NoticesSnapshot? = null,
    val calendar: CalendarSnapshot? = null,
)

/**
 * The only academic transport in the app. There is no generic URL API and no write route:
 * [execute] accepts only registered read actions and requires a fresh, single-use receipt
 * issued by the consent dialog for the exact same proposal.
 */
class AcademicGateway(
    private val cookieProvider: () -> String?,
    private val gate: ConsentGate,
) {
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val pscjClient = client.newBuilder()
        .callTimeout(PSCJ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .connectTimeout(PSCJ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(PSCJ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(PSCJ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    fun execute(proposal: OperationProposal, receipt: ConsentReceipt): GatewayResult {
        if (!gate.consume(proposal, receipt)) throw ConsentDeniedException()
        if (!JwcActions.isNativeRead(proposal.actionId)) throw ConsentDeniedException()
        val cookie = cookieProvider()?.takeIf { it.isNotBlank() } ?: throw NotLoggedInException()
        Log.i(TAG, "authorized_read_start action=${proposal.actionId}")
        val result = try {
            when (proposal.actionId) {
                JwcActions.READ_TIMETABLE -> GatewayResult(timetable = readTimetable(cookie))
                JwcActions.READ_GRADES -> GatewayResult(grades = readGrades(cookie, proposal))
                JwcActions.READ_EXAMS -> GatewayResult(exams = readExams(cookie, proposal))
                JwcActions.READ_PROFILE -> GatewayResult(profile = readProfile(cookie))
                JwcActions.READ_NOTICES -> GatewayResult(notices = readNotices(cookie, proposal))
                JwcActions.READ_CALENDAR -> GatewayResult(calendar = readCalendar(cookie))
                else -> throw ConsentDeniedException()
            }
        } catch (e: Exception) {
            val detail = if (e is JwcParseException || e is JwcNetworkException) e.message?.take(140).orEmpty() else ""
            Log.w(TAG, "authorized_read_failed action=${proposal.actionId} type=${e.javaClass.simpleName} detail=$detail")
            throw e
        }
        Log.i(TAG, "authorized_read_done action=${proposal.actionId}")
        return result
    }

    /**
     * Performs the official jiaowu login flow after a fresh consent receipt was issued for
     * the OPEN_LOGIN proposal. Credentials live only in local variables for this one request
     * and are never logged or persisted. Any unexpected login form or redirect shape fails closed.
     */
    fun executeLogin(
        proposal: OperationProposal,
        receipt: ConsentReceipt,
        account: String,
        password: String,
    ): String {
        if (!gate.consume(proposal, receipt)) throw ConsentDeniedException()
        if (proposal.actionId != JwcActions.OPEN_LOGIN) throw ConsentDeniedException()
        if (account.isBlank() || password.isEmpty()) throw JwcParseException("学号或密码为空")
        Log.i(TAG, "authorized_login_start")
        val jar = SessionCookieJar()
        val transientClient = OkHttpClient.Builder()
            .cookieJar(jar)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
        try {
            val getRequest = Request.Builder()
                .url(JwcActions.ORIGIN + "/jsxsd/")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .get().build()
            val loginHtml = transientClient.newCall(getRequest).execute().use { response ->
                if (response.code != 200 || response.request.url.host != JwcActions.HOST) {
                    throw JwcParseException("无法读取官方登录页（HTTP ${response.code}）")
                }
                response.body.string()
            }
            val scode = Regex("""var\s+scode\s*=\s*"([^"]+)"""").find(loginHtml)?.groupValues?.get(1)
                ?: throw JwcParseException("官方登录页编码参数已变化，已停止且未提交密码")
            val sxh = Regex("""var\s+sxh\s*=\s*"([^"]+)"""").find(loginHtml)?.groupValues?.get(1)
                ?: throw JwcParseException("官方登录页编码步长已变化，已停止且未提交密码")
            if (sxh.length < 55 || scode.isEmpty()) {
                throw JwcParseException("官方登录页编码参数不完整，已停止且未提交密码")
            }
            fun b64(value: String): String = Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val triplet = b64(account) + "%%%" + b64(password) + "%%%" + b64(" ")
            var rest = scode
            val encoded = StringBuilder()
            for (i in triplet.indices) {
                if (i < 55) {
                    val n = sxh[i].digitToIntOrNull()
                        ?: throw JwcParseException("官方登录页编码步长非法，已停止且未提交密码")
                    if (n !in 1..3 || rest.length < n) throw JwcParseException("官方登录页编码参数不匹配，已停止且未提交密码")
                    encoded.append(triplet[i]).append(rest, 0, n)
                    rest = rest.substring(n)
                } else {
                    encoded.append(triplet.substring(i))
                    break
                }
            }
            val form = FormBody.Builder()
                .add("userAccount", account)
                .add("userPassword", "")
                .add("encoded", encoded.toString())
                .add("loginMethod", "LoginToXk")
                .add("userlanguage", "0")
                .build()
            val post = Request.Builder()
                .url(JwcActions.ORIGIN + "/jsxsd/xk/LoginToXk")
                .header("User-Agent", USER_AGENT)
                .header("Referer", JwcActions.ORIGIN + "/jsxsd/")
                .header("Accept", "text/html,application/xhtml+xml")
                .post(form)
                .build()
            val result = executeLoginRedirects(transientClient, post)
            // The portal main page establishes server-side session context (role, term, menus).
            // Without this step the role-selection landing state rejects iframe queries.
            val mainUrl = if (result.contains("xsrkxz")) JwcActions.ORIGIN + "/jsxsd/framework/xsMainV.jsp" else result
            if (mainUrl != result) {
                val initReq = Request.Builder()
                    .url(mainUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", result)
                    .get().build()
                transientClient.newCall(initReq).execute().use { initResp ->
                    val initBody = initResp.body.string()
                    if (initResp.code != 200 || initBody.contains("name=\"loginForm\"")) {
                        throw JwcParseException("教务主页面会话初始化未成功（HTTP ${initResp.code}），未保存会话")
                    }
                }
            }
            val cookie = jar.cookies.joinToString("; ") { "${it.name}=${it.value}" }
            if (cookie.isBlank()) throw JwcParseException("登录已返回，但未获得学校域会话 Cookie")
            Log.i(TAG, "authorized_login_done landed=${result.substringAfter(JwcActions.ORIGIN)}")
            return cookie
        } catch (e: Exception) {
            Log.w(TAG, "authorized_login_failed type=${e.javaClass.simpleName}")
            throw e
        }
    }

    private class SessionCookieJar : CookieJar {
        val cookies = mutableListOf<Cookie>()
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            for (cookie in cookies) {
                this.cookies.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
                this.cookies += cookie
            }
        }
        override fun loadForRequest(url: HttpUrl): List<Cookie> = cookies.filter { it.matches(url) }
    }

    /** Follows at most 4 redirects, refusing any host/scheme/path outside https://jw.gxstnu.edu.cn/jsxsd/. */
    private fun executeLoginRedirects(client: OkHttpClient, initial: Request): String {
        var request = initial
        repeat(5) { hop ->
            val url = request.url
            if (url.scheme != "https" || url.host != JwcActions.HOST || !url.encodedPath.startsWith("/jsxsd/")) {
                throw JwcParseException("登录跳转到未声明的地址，已停止且未保存会话")
            }
            val response = client.newCall(request).execute()
            response.use {
                if (it.code in 300..399) {
                    if (hop == 4) throw JwcParseException("登录跳转次数过多，已停止")
                    val loc = it.header("Location") ?: throw JwcParseException("登录跳转缺少目标地址")
                    val next = url.resolve(loc) ?: throw JwcParseException("登录跳转地址无效")
                    val nextMethod = if (it.code == 307 || it.code == 308) request.method else "GET"
                    val nextBody = if (nextMethod == "GET") null else request.body
                    request = Request.Builder()
                        .url(next)
                        .header("User-Agent", USER_AGENT)
                        .header("Referer", url.toString())
                        .header("Accept", "text/html,application/xhtml+xml")
                        .method(nextMethod, nextBody)
                        .build()
                    return@repeat
                }
                val text = it.body.string()
                if (!it.isSuccessful) throw JwcParseException("登录请求失败（HTTP ${it.code}）")
                val stillLogin = text.contains("name=\"loginForm\"", ignoreCase = true) ||
                    text.contains("id=\"userPassword\"", ignoreCase = true) ||
                    url.encodedPath.endsWith("/jsxsd/")
                if (stillLogin) {
                    throw JwcParseException("登录未成功，请检查学号、密码或学校要求的验证步骤；未自动重试，也未保存会话")
                }
                return url.toString()
            }
        }
        throw JwcParseException("登录未返回可确认的结果")
    }

    private fun readTimetable(cookie: String): TimetableSnapshot {
        val html = get(cookie, "/jsxsd/xskb/xskb_list.do?viweType=0", "/jsxsd/xskb/xskb_list.do")
        if (!html.contains("qz-weeklyTable")) {
            val prefix = html.replace(Regex("\\s+"), " ").take(180)
            Log.w(TAG, "timetable_shape len=${html.length} prefix=$prefix")
        }
        return JwcParsers.parseTimetable(html, System.currentTimeMillis())
    }

    private fun readProfile(cookie: String): ProfileSnapshot {
        val html = get(cookie, "/jsxsd/grxx/xsxx")
        return JwcParsers.parseProfile(html, System.currentTimeMillis())
    }

    private fun readCalendar(cookie: String): CalendarSnapshot {
        val html = get(cookie, "/jsxsd/jxzl/jxzl_query")
        return JwcParsers.parseCalendar(html, System.currentTimeMillis())
    }

    private fun readGrades(cookie: String, proposal: OperationProposal): GradesSnapshot {
        val form = get(cookie, "/jsxsd/kscj/cjcx_frm")
        JwcParsers.parseGradeTerms(form) // validates page structure / session early
        val pages = mutableListOf<String>()
        var page = 1
        var total = 0
        while (page <= MAX_PAGES) {
            val payload = post(
                cookie,
                "/jsxsd/kscj/cjcx_list",
                linkedMapOf(
                    "kksj" to "",
                    "kcmc" to "",
                    "kcxz" to "",
                    "kcsx" to "",
                    "xsfs" to "all",
                    "sfxsbcxq" to "1",
                    "isXsckpscj" to "1",
                    "pageNum" to page.toString(),
                    "pageSize" to GRADE_PAGE_SIZE.toString(),
                ),
                referer = "/jsxsd/kscj/cjcx_frm",
            )
            pages += payload
            val counts = pageCounts(payload, proposal)
            total = counts.first
            if (counts.second == 0 || pages.sumOf { rowCount(it) } >= total) break
            page++
        }
        val snapshot = JwcParsers.parseGrades(form, pages, System.currentTimeMillis())
        return enrichGradeDetails(cookie, snapshot)
    }

    /** 逐门补查成绩构成：最多 8 并发，每批共享 15 秒截止，单门缺失/超时不影响整份成绩列表。 */
    private fun enrichGradeDetails(cookie: String, snapshot: GradesSnapshot): GradesSnapshot {
        val tasks = snapshot.items.mapIndexedNotNull { index, item ->
            val xs0101id = item.xs0101id?.trim().orEmpty()
            val jx0404id = item.jx0404id?.trim().orEmpty()
            val cj0708id = item.cj0708id?.trim().orEmpty()
            val zcj = item.zcjRaw?.trim().orEmpty()
            if (xs0101id.isEmpty() || jx0404id.isEmpty() || cj0708id.isEmpty() || zcj.isEmpty()) {
                null
            } else {
                PscjTask(index, xs0101id, jx0404id, cj0708id, zcj)
            }
        }
        if (tasks.isEmpty()) {
            Log.i(TAG, "pscj_detail_done eligible=0 skipped=${snapshot.items.size} success=0 failed=0 timedOut=0")
            return snapshot
        }
        val updated = snapshot.items.toMutableList()
        val skipped = snapshot.items.size - tasks.size
        val startedAt = System.currentTimeMillis()
        val startedNanos = System.nanoTime()
        var success = 0
        var failed = 0
        var timedOut = 0
        val poolSize = minOf(PSCJ_MAX_CONCURRENCY, tasks.size)
        val executor = Executors.newFixedThreadPool(poolSize) { runnable ->
            Thread(runnable, "gks-pscj-detail").apply { isDaemon = true }
        }
        try {
            var offset = 0
            while (offset < tasks.size) {
                val batch = tasks.subList(offset, minOf(offset + PSCJ_MAX_CONCURRENCY, tasks.size))
                val futures = batch.map { task ->
                    executor.submit(Callable { fetchPscjDetail(cookie, task) })
                }
                val deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(PSCJ_TIMEOUT_SECONDS)
                for ((batchIndex, future) in futures.withIndex()) {
                    val task = batch[batchIndex]
                    try {
                        val remainingNanos = maxOf(0L, deadlineNanos - System.nanoTime())
                        val detail = future.get(remainingNanos, TimeUnit.NANOSECONDS)
                        if (detail != null) {
                            updated[task.index] = JwcParsers.mergePscjDetail(updated[task.index], detail)
                            success++
                        } else {
                            failed++
                            Log.w(TAG, "pscj_detail_missing index=${task.index}")
                        }
                    } catch (_: TimeoutException) {
                        future.cancel(true)
                        failed++
                        timedOut++
                        Log.w(TAG, "pscj_detail_timeout index=${task.index} timeoutSeconds=$PSCJ_TIMEOUT_SECONDS")
                    } catch (e: ExecutionException) {
                        failed++
                        Log.w(TAG, "pscj_detail_failed index=${task.index} type=${e.cause?.javaClass?.simpleName ?: e.javaClass.simpleName}")
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        futures.forEach { it.cancel(true) }
                        val remainingCount = tasks.size - (offset + batchIndex)
                        failed += remainingCount
                        Log.w(TAG, "pscj_detail_interrupted remaining=$remainingCount")
                        return snapshot.copy(items = updated)
                    }
                }
                offset += batch.size
            }
        } finally {
            executor.shutdownNow()
        }
        Log.i(
            TAG,
            "pscj_detail_done eligible=${tasks.size} skipped=$skipped success=$success failed=$failed " +
                "timedOut=$timedOut elapsedMs=${(System.nanoTime() - startedNanos) / 1_000_000} startedAt=$startedAt",
        )
        return snapshot.copy(items = updated)
    }

    private fun fetchPscjDetail(cookie: String, task: PscjTask): PscjDetail? {
        return try {
            validatePath(PSCJ_PATH)
            val url = (JwcActions.ORIGIN + PSCJ_PATH).toHttpUrl().newBuilder()
                .addQueryParameter("xs0101id", task.xs0101id)
                .addQueryParameter("jx0404id", task.jx0404id)
                .addQueryParameter("cj0708id", task.cj0708id)
                .addQueryParameter("zcj", task.zcj)
                .build()
            val request = Request.Builder()
                .url(url)
                .header("Cookie", cookie)
                .header("User-Agent", READ_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Referer", JwcActions.ORIGIN + "/jsxsd/kscj/cjcx_list")
                .get()
                .build()
            val html = executeRequest(request, PSCJ_PATH, pscjClient)
            JwcParsers.parsePscjDetail(html)
        } catch (_: Exception) {
            // 单门课程超时、网络错误或解析失败都只记为该门明细缺失，不影响成绩列表返回。
            null
        }
    }

    private fun readExams(cookie: String, proposal: OperationProposal): ExamsSnapshot {
        val form = get(cookie, "/jsxsd/xsks/xsksap_query")
        val info = JwcParsers.parseExamForm(form)
        val pages = mutableListOf<String>()
        var page = 1
        while (page <= MAX_PAGES) {
            val payload = post(
                cookie,
                "/jsxsd/xsks/xsksap_list",
                linkedMapOf(
                    "xnxqid" to info.selectedTerm,
                    "xqlb" to info.xqlb,
                    "pageNum" to page.toString(),
                    "pageSize" to EXAM_PAGE_SIZE.toString(),
                ),
                referer = "/jsxsd/xsks/xsksap_query",
            )
            pages += payload
            val counts = pageCounts(payload, proposal)
            if (counts.second == 0 || pages.sumOf { rowCount(it) } >= counts.first) break
            page++
        }
        return JwcParsers.parseExams(form, pages, System.currentTimeMillis())
    }

    private fun readNotices(cookie: String, proposal: OperationProposal): NoticesSnapshot {
        val wrapper = get(cookie, "/jsxsd/ggly/ysgg_query")
        verifyHtmlPage(wrapper)
        val payload = post(
            cookie,
            "/jsxsd/ggly/ysgg_query?type=list",
            linkedMapOf(
                "pageNum" to "1",
                "pageSize" to "20",
                "ggbt" to "",
                "start-date" to "",
                "end-date" to "",
            ),
            referer = "/jsxsd/ggly/ysgg_query",
        )
        return JwcParsers.parseNotices(payload, System.currentTimeMillis())
    }

    private fun rowCount(payload: String): Int {
        return runCatching {
            JsonParser.parseString(payload).asJsonObject.getAsJsonArray("data")?.size() ?: 0
        }.getOrDefault(0)
    }

    private fun pageCounts(payload: String, proposal: OperationProposal): Pair<Int, Int> {
        val root = runCatching { JsonParser.parseString(payload).asJsonObject }.getOrNull()
            ?: throw JwcParseException("第 ${proposal.title} 页返回非 JSON 内容")
        val code = root.get("code")?.takeIf { !it.isJsonNull }?.asString ?: ""
        val msg = root.get("msg")?.takeIf { !it.isJsonNull }?.asString ?: ""
        if (code.isNotEmpty() && code != "0" && code != "200") {
            throw JwcParseException("教务拒绝查询（${code.ifEmpty { "未知" }}）：${msg.take(80)}")
        }
        if (msg.contains("重新登录") || msg.contains("登录失效") || msg.contains("session", ignoreCase = true)) {
            throw JwcSessionExpiredException()
        }
        val count = root.get("count")?.takeIf { !it.isJsonNull }?.asInt ?: 0
        val rows = root.getAsJsonArray("data")?.size() ?: 0
        return count to rows
    }

    private fun get(cookie: String, path: String, refererPath: String = "/jsxsd/"): String {
        validatePath(path)
        val request = Request.Builder()
            .url(JwcActions.ORIGIN + path)
            .header("Cookie", cookie)
            .header("User-Agent", READ_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Referer", JwcActions.ORIGIN + refererPath)
            .get()
            .build()
        return executeRequest(request, path)
    }

    private fun post(
        cookie: String,
        path: String,
        fields: Map<String, String>,
        referer: String,
    ): String {
        validatePath(path)
        val body = FormBody.Builder().apply {
            fields.forEach { (k, v) -> add(k, v) }
        }.build()
        val request = Request.Builder()
            .url(JwcActions.ORIGIN + path)
            .header("Cookie", cookie)
            .header("User-Agent", READ_USER_AGENT)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", JwcActions.ORIGIN + referer)
            .post(body)
            .build()
        return executeRequest(request, path)
    }

    private fun executeRequest(request: Request, path: String, httpClient: OkHttpClient = client): String {
        if (request.url.host != JwcActions.HOST || request.url.scheme != "https") {
            throw JwcParseException("拒绝非教务 HTTPS 目标")
        }
        val response = try {
            httpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw JwcNetworkException("连接教务失败，请检查网络后重新授权。未自动重试。")
        }
        response.use {
            val code = it.code
            if (code in 300..399) {
                val location = it.header("Location").orEmpty()
                if (location.contains("LoginToXk", ignoreCase = true) || location.contains("xsrkxz", ignoreCase = true)) {
                    throw JwcSessionExpiredException()
                }
                throw JwcParseException("教务返回了未声明的跳转（HTTP $code），已停止且未跟随")
            }
            if (code == 401 || code == 403) throw JwcSessionExpiredException()
            if (code != 200) throw JwcParseException("教务请求失败（HTTP $code）")
            val text = it.body?.string() ?: throw JwcParseException("教务返回空响应")
            if (isLoginDocument(text)) throw JwcSessionExpiredException()
            return text
        }
    }

    private fun verifyHtmlPage(html: String) {
        val doc = Jsoup.parse(html)
        val title = doc.title().trim()
        if (doc.selectFirst("form[name=loginForm]") != null || title == "登录") {
            throw JwcSessionExpiredException()
        }
    }

    private fun isLoginDocument(text: String): Boolean {
        if (text.length > 200_000) return false
        if (!text.contains("<form", ignoreCase = true)) return false
        return text.contains("name=\"loginForm\"", ignoreCase = true) || text.contains("id=\"userPassword\"", ignoreCase = true)
    }

    private fun validatePath(path: String) {
        if (!path.startsWith("/jsxsd/")) throw JwcParseException("拒绝未注册的教务路径")
        if (path.contains("..") || path.contains("://") || path.contains("\r") || path.contains("\n")) {
            throw JwcParseException("教务路径非法")
        }
    }

    companion object {
        private const val TAG = "GksGateway"
        private const val GRADE_PAGE_SIZE = 200
        private const val EXAM_PAGE_SIZE = 100
        private const val MAX_PAGES = 5
        private const val PSCJ_PATH = "/jsxsd/kscj/pscj_list.do"
        private const val PSCJ_MAX_CONCURRENCY = 8
        private const val PSCJ_TIMEOUT_SECONDS = 15L
        // The jsxsd desktop table templates are only returned to the desktop UA. Login has
        // already been verified with its mobile UA and keeps USER_AGENT below.
        private const val READ_USER_AGENT = "Mozilla/5.0"
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
    }
}
