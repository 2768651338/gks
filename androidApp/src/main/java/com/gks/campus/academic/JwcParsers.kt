package com.gks.campus.academic

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.gks.campus.core.CalendarDay
import com.gks.campus.core.CalendarSnapshot
import com.gks.campus.core.CalendarWeek
import com.gks.campus.core.ExamItem
import com.gks.campus.core.ExamsSnapshot
import com.gks.campus.core.GradeItem
import com.gks.campus.core.GradeSummary
import com.gks.campus.core.GradesSnapshot
import com.gks.campus.core.NoticeItem
import com.gks.campus.core.NoticesSnapshot
import com.gks.campus.core.ProfileField
import com.gks.campus.core.ProfileSnapshot
import com.gks.campus.core.TimetableEntry
import com.gks.campus.core.TimetableSnapshot
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class JwcParseException(message: String) : Exception(message)
class JwcSessionExpiredException : Exception("教务会话已过期，请重新授权登录")

data class PscjDetail(
    val finalExamScore: String = "",
    val finalExamRatio: String = "",
    val regularScore: String = "",
    val regularRatio: String = "",
    val practiceScore: String = "",
    val practiceRatio: String = "",
)

object JwcParsers {
    private val cleanSpace = Regex("\\s+")

    private fun clean(s: String?): String = (s ?: "").replace('\u00a0', ' ').replace(cleanSpace, " ").trim()

    private fun requirePage(doc: Document, expectedTitlePart: String? = null) {
        // Iframe responses in this deployment contain a full document inside an outer body;
        // Jsoup may place the inner <title> outside <head>, so collect all title elements.
        val title = clean((listOf(doc.title()) + doc.select("title").map { it.text() }).joinToString(" "))
        if (doc.selectFirst("form[name=loginForm]") != null || title == "登录" || title.contains("统一身份")) {
            throw JwcSessionExpiredException()
        }
        if (expectedTitlePart != null && !title.contains(expectedTitlePart)) {
            throw JwcParseException("教务返回了非预期页面（标题：${title.ifEmpty { "空" }}）")
        }
    }

    private fun selectedOption(doc: Document, selector: String): String? {
        val select = doc.selectFirst(selector) ?: return null
        val options = select.select("option")
        return (options.firstOrNull { it.hasAttr("selected") } ?: options.firstOrNull())
            ?.attr("value")
            ?.let(::clean)
    }

    // ── 课表 ─────────────────────────────────────────────────────────────────

    fun parseTimetable(html: String, fetchedAt: Long): TimetableSnapshot {
        val doc = Jsoup.parse(html)
        requirePage(doc, "课表")
        val table = doc.selectFirst("table.qz-weeklyTable")
            ?: throw JwcParseException("课表页缺少周课表结构")
        val termSelect = doc.selectFirst("#xnxq01id")
        val term = termSelect?.select("option")?.firstOrNull { it.hasAttr("selected") }?.attr("value")
            ?.let(::clean)
            ?: termSelect?.select("option")?.firstOrNull()?.attr("value")?.let(::clean)
            ?: ""
        val rows = table.select("tr")
        if (rows.size < 2) throw JwcParseException("课表页没有可识别的周次行")

        val width = 8
        val grid = Array(rows.size) { arrayOfNulls<Element>(width) }
        data class Anchor(val row: Int, val col: Int, val cell: Element)
        val anchors = mutableListOf<Anchor>()

        for ((r, tr) in rows.withIndex()) {
            var col = 0
            val cells = tr.children().filter { it.tagName() == "td" || it.tagName() == "th" }
            for (cell in cells) {
                while (col < width && grid[r][col] != null) col++
                if (col >= width) break
                val rs = cell.attr("rowspan").toIntOrNull()?.coerceIn(1, rows.size - r) ?: 1
                val cs = cell.attr("colspan").toIntOrNull()?.coerceIn(1, width - col) ?: 1
                for (rr in r until (r + rs).coerceAtMost(rows.size)) {
                    for (cc in col until (col + cs).coerceAtMost(width)) grid[rr][cc] = cell
                }
                if (r > 0 && col > 0 && cell.tagName() == "td") anchors += Anchor(r, col, cell)
                col += cs
            }
        }

        val entries = mutableListOf<TimetableEntry>()
        for (anchor in anchors) {
            if (anchor.col > 7) continue
            val labelCell = grid[anchor.row][0] ?: rows[anchor.row].selectFirst("td, th")
            val periodLabel = clean(labelCell?.text())
            if (periodLabel.startsWith("备注")) continue
            val cardItems = anchor.cell.select("li.courselists-item")
            if (cardItems.isEmpty()) continue
            for (li in cardItems) {
                val courseName = clean(
                    li.selectFirst(".qz-hasCourse-title")?.text()
                        ?: li.selectFirst(".qz-title")?.text()
                        ?: "",
                )
                if (courseName.isEmpty()) continue
                val detail = clean(
                    li.selectFirst(".qz-hasCourse-abbrinfo")?.text()
                        ?: li.selectFirst(".qz-hasCourse-detaillists")?.text()
                        ?: li.text(),
                )
                entries += TimetableEntry(
                    weekday = anchor.col,
                    periodIndex = anchor.row,
                    periodLabel = periodLabel,
                    courseName = courseName,
                    teacher = detailField(detail, "老师"),
                    timeText = detailField(detail, "时间"),
                    room = detailField(detail, "地点"),
                    courseCode = detailField(detail, "课程号"),
                )
            }
        }
        if (entries.isEmpty()) throw JwcParseException("课表页未解析到任何课程，保留旧快照")
        return TimetableSnapshot(term = term, entries = entries, fetchedAt = fetchedAt)
    }

    private fun detailField(detail: String, label: String): String {
        val pattern = Regex("""(?:^|[;；])\s*${Regex.escape(label)}\s*[:：]\s*([^;；]+)""")
        return clean(pattern.find(detail)?.groupValues?.get(1))
    }

    // ── 学籍卡片 ─────────────────────────────────────────────────────────────

    fun parseProfile(html: String, fetchedAt: Long): ProfileSnapshot {
        val doc = Jsoup.parse(html)
        requirePage(doc, "学籍卡片")
        val bodyText = clean(doc.body().text())
        fun header(label: String): String {
            val m = Regex("""$label\s*[:：]\s*([^\s]+)""").find(bodyText)
            return clean(m?.groupValues?.get(1))
        }
        val allowed = setOf("姓名", "性别", "出生日期", "政治面貌", "民族", "入学日期", "学习层次")
        val fields = mutableListOf<ProfileField>()
        for (item in doc.select(".layui-form-item")) {
            val label = clean(item.selectFirst(".layui-form-label")?.text())
            if (label !in allowed) continue
            val input = item.selectFirst("input") ?: continue
            val value = clean(input.attr("value"))
            if (value.isNotEmpty()) fields += ProfileField(label, value)
        }
        val name = fields.firstOrNull { it.label == "姓名" }?.value.orEmpty()
        if (name.isEmpty()) throw JwcParseException("学籍卡片缺少姓名等关键结构")
        val snapshot = ProfileSnapshot(
            college = header("院系"),
            major = header("专业"),
            duration = header("学制"),
            className = header("班级"),
            studentId = header("学号"),
            fields = fields,
            fetchedAt = fetchedAt,
        )
        if (snapshot.studentId.isEmpty()) throw JwcParseException("学籍卡片缺少学号")
        return snapshot
    }

    // ── 教学日历 ─────────────────────────────────────────────────────────────

    fun parseCalendar(html: String, fetchedAt: Long): CalendarSnapshot {
        val doc = Jsoup.parse(html)
        requirePage(doc, "教学周历")
        val term = doc.selectFirst("#xnxq01id")
            ?.select("option")
            ?.firstOrNull { it.hasAttr("selected") }
            ?.attr("value")
            ?.let(::clean)
            ?: throw JwcParseException("教学周历缺少当前学期")
        val table = doc.selectFirst("table#dataTable") ?: doc.selectFirst("table") ?: throw JwcParseException("教学周历缺少表格")
        val startYear = term.substringBefore('-').toIntOrNull()
            ?: throw JwcParseException("教学周历学期格式异常")
        val weeks = mutableListOf<CalendarWeek>()
        val fullDate = Regex("""(\d{1,2})月(\d{1,2})日""")
        for (tr in table.select("tr")) {
            val cells = tr.select("th, td").map { clean(it.text()) }
            if (cells.size < 8) continue
            val wm = Regex("""第(\d+)周""").find(cells[0]) ?: continue
            val weekIndex = wm.groupValues[1].toIntOrNull() ?: continue
            // Column 6/7 usually carry a full month-day date; columns 1..7 are Mon..Sun.
            val dayCells = cells.subList(1, 8)
            var anchorCol = -1
            var anchor: LocalDate? = null
            for ((idx, text) in dayCells.withIndex()) {
                val dm = fullDate.find(text) ?: continue
                val month = dm.groupValues[1].toIntOrNull() ?: continue
                val day = dm.groupValues[2].toIntOrNull() ?: continue
                val year = if (month < 7) startYear + 1 else startYear
                runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let {
                    anchorCol = idx
                    anchor = it
                }
                break
            }
            val base = anchor ?: continue
            val days = mutableListOf<CalendarDay>()
            for (idx in 0 until 7) {
                val text = dayCells[idx]
                val parsedFull = fullDate.find(text)?.let { dm ->
                    val month = dm.groupValues[1].toIntOrNull()
                    val day = dm.groupValues[2].toIntOrNull()
                    if (month != null && day != null) runCatching { LocalDate.of(if (month < 7) startYear + 1 else startYear, month, day) }.getOrNull() else null
                }
                val date = parsedFull ?: if (idx == anchorCol) base else runCatching {
                    if (idx < anchorCol) base.minusDays((anchorCol - idx).toLong()) else base.plusDays((idx - anchorCol).toLong())
                }.getOrNull()
                if (date == null) {
                    break
                }
                days += CalendarDay(dateIso = date.toString(), day = date.dayOfMonth)
            }
            if (days.size != 7) continue
            val note = cells.getOrNull(8).orEmpty()
            weeks += CalendarWeek(index = weekIndex, label = "第${weekIndex}周", days = days, note = note)
        }
        if (weeks.isEmpty()) throw JwcParseException("教学周历没有可解析的教学周")
        return CalendarSnapshot(term = term, weeks = weeks.sortedBy { it.index }, fetchedAt = fetchedAt)
    }

    // ── 成绩 ─────────────────────────────────────────────────────────────────

    fun parseGradeTerms(formHtml: String): List<String> {
        val doc = Jsoup.parse(formHtml)
        requirePage(doc)
        if (!formHtml.contains("cjcx_list") && !formHtml.contains("cjcx_table")) {
            throw JwcParseException("成绩页结构异常")
        }
        return doc.select("#kksj option")
            .map { clean(it.attr("value")) }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun parseGrades(
        formHtml: String,
        payloads: List<String>,
        fetchedAt: Long,
    ): GradesSnapshot {
        if (payloads.isEmpty()) throw JwcParseException("没有成绩数据")
        val terms = parseGradeTerms(formHtml)
        val items = mutableListOf<GradeItem>()
        var summary = GradeSummary()
        var totalCount = 0
        for ((page, payload) in payloads.withIndex()) {
            val root = parseJson(payload)
            validateListPayload(root)
            if (page == 0) {
                totalCount = root.get("count")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                summary = GradeSummary(
                    averageScore = jstr(root, "pjcj"),
                    averageGpa = jstr(root, "pjxfjd"),
                    averageScoreRaw = jstr(root, "pjxfj"),
                    totalCredits = jstr(root, "sxzxf"),
                    updatedAt = jstr(root, "tjsj"),
                )
            }
            val data = root.getAsJsonArray("data") ?: throw JwcParseException("成绩响应缺少 data")
            for (el in data) {
                if (!el.isJsonObject) continue
                val row = el.asJsonObject
                val course = jstr(row, "kc_mc")
                if (course.isEmpty()) continue
                items += GradeItem(
                    courseName = course,
                    courseCode = jstr(row, "kch"),
                    term = jstr(row, "xnxqid").ifEmpty { jstr(row, "xqmc") },
                    credits = jstr(row, "xf"),
                    score = jstr(row, "zcjstr").ifEmpty { jstr(row, "zcj") },
                    gradePoint = jstr(row, "jd"),
                    examType = jstr(row, "ksfs"),
                    courseType = jstr(row, "kcsx"),
                    courseCategory = jstr(row, "kcxzmc"),
                    studyHours = jstr(row, "zxs"),
                    xs0101id = jstr(row, "xs0101id").ifEmpty { null },
                    jx0404id = jstr(row, "jx0404id").ifEmpty { null },
                    cj0708id = jstr(row, "cj0708id").ifEmpty { null },
                    zcjRaw = jstr(row, "zcj").ifEmpty { null },
                )
            }
        }
        if (totalCount > 0 && items.isEmpty()) throw JwcParseException("成绩列表为空但官方计数非零")
        return GradesSnapshot(
            terms = if (terms.isNotEmpty()) terms else items.map { it.term }.filter { it.isNotEmpty() }.distinct(),
            items = items,
            summary = summary,
            totalCount = totalCount.coerceAtLeast(items.size),
            fetchedAt = fetchedAt,
        )
    }

    /** 解析 pscj_list.do 返回的 HTML：取 let arr = [...] 的第一个对象，cjxm1/2/3 依次为期末/平时/实践。 */
    fun parsePscjDetail(html: String): PscjDetail? {
        val literal = extractPscjArrayLiteral(html) ?: return null
        val parsed = runCatching { JsonParser.parseString(literal) }.getOrNull() ?: return null
        if (!parsed.isJsonArray) return null
        val arr = parsed.asJsonArray
        if (arr.size() == 0 || !arr.get(0).isJsonObject) return null
        val row = arr.get(0).asJsonObject
        return PscjDetail(
            finalExamScore = jstr(row, "cjxm1"),
            finalExamRatio = jstr(row, "cjxm1bl"),
            regularScore = jstr(row, "cjxm2"),
            regularRatio = jstr(row, "cjxm2bl"),
            practiceScore = jstr(row, "cjxm3"),
            practiceRatio = jstr(row, "cjxm3bl"),
        )
    }

    fun mergePscjDetail(item: GradeItem, detail: PscjDetail): GradeItem = item.copy(
        finalExamScore = detail.finalExamScore.ifBlank { item.finalExamScore },
        finalExamRatio = detail.finalExamRatio.ifBlank { item.finalExamRatio },
        regularScore = detail.regularScore.ifBlank { item.regularScore },
        regularRatio = detail.regularRatio.ifBlank { item.regularRatio },
        practiceScore = detail.practiceScore.ifBlank { item.practiceScore },
        practiceRatio = detail.practiceRatio.ifBlank { item.practiceRatio },
    )

    private fun extractPscjArrayLiteral(html: String): String? {
        val match = Regex("""\blet\s+arr\s*=\s*""").find(html) ?: return null
        val begin = match.range.last + 1
        if (begin >= html.length || html[begin] != '[') return null
        var depth = 0
        var quote: Char? = null
        var escaped = false
        for (i in begin until html.length) {
            val ch = html[i]
            if (quote != null) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == quote -> quote = null
                }
                continue
            }
            when (ch) {
                '"', '\'' -> quote = ch
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) return html.substring(begin, i + 1)
                    if (depth < 0) return null
                }
            }
        }
        return null
    }

    // ── 考试 ─────────────────────────────────────────────────────────────────

    data class ExamFormInfo(val terms: List<String>, val selectedTerm: String, val xqlb: String)

    fun parseExamForm(formHtml: String): ExamFormInfo {
        val doc = Jsoup.parse(formHtml)
        requirePage(doc)
        val termOptions = doc.select("#xnxqid option").map { clean(it.attr("value")) }.filter { it.isNotEmpty() }
        val selected = selectedOption(doc, "#xnxqid")
            ?: throw JwcParseException("考试页缺少默认学期")
        val xqlb = selectedOption(doc, "#xqlb") ?: ""
        if (!formHtml.contains("xsksap_list") && !formHtml.contains("dataTable")) {
            throw JwcParseException("考试页结构异常")
        }
        return ExamFormInfo(termOptions, selected, xqlb)
    }

    fun parseExams(
        formHtml: String,
        payloads: List<String>,
        fetchedAt: Long,
    ): ExamsSnapshot {
        val form = parseExamForm(formHtml)
        val items = mutableListOf<ExamItem>()
        for (payload in payloads) {
            val root = parseJson(payload)
            validateListPayload(root)
            val data = root.getAsJsonArray("data") ?: continue
            for (el in data) {
                if (!el.isJsonObject) continue
                val row = el.asJsonObject
                val course = jstr(row, "kskcmc")
                if (course.isEmpty()) continue
                val timeText = jstr(row, "kssj")
                items += ExamItem(
                    courseName = course,
                    courseCode = jstr(row, "kch"),
                    timeText = timeText,
                    room = jstr(row, "js_mc"),
                    campus = jstr(row, "ksxq").ifEmpty { jstr(row, "xqmc") },
                    session = jstr(row, "ksccmc"),
                    teacher = jstr(row, "jsxm"),
                    sortMillis = examMillis(timeText),
                )
            }
        }
        return ExamsSnapshot(term = form.selectedTerm, items = items, fetchedAt = fetchedAt)
    }

    private fun examMillis(text: String): Long? {
        val head = text.substringBefore("~").trim()
        return runCatching {
            LocalDateTime.parse(head, java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
    }

    // ── 已收公告 ─────────────────────────────────────────────────────────────

    fun parseNotices(payload: String, fetchedAt: Long): NoticesSnapshot {
        val root = parseJson(payload)
        validateListPayload(root)
        val data = root.getAsJsonArray("data") ?: return NoticesSnapshot(emptyList(), fetchedAt)
        val items = data.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val row = el.asJsonObject
            val rawTitle = jstr(row, "title")
            val title = if (rawTitle.contains("<")) Jsoup.parse(rawTitle).text() else rawTitle
            if (title.isBlank()) return@mapNotNull null
            NoticeItem(
                id = jstr(row, "ggid"),
                title = clean(title),
                time = jstr(row, "time"),
                category = jstr(row, "gglbname"),
                publisher = jstr(row, "cjr"),
                pinned = jstr(row, "istop") == "true",
                isNew = jstr(row, "isnew") == "true",
            )
        }
        return NoticesSnapshot(items = items, fetchedAt = fetchedAt)
    }

    // ── JSON 公共校验 ────────────────────────────────────────────────────────

    private fun parseJson(payload: String): JsonObject {
        if (payload.contains("form name=\"loginForm\"") || payload.contains("name=\"loginForm\"")) {
            throw JwcSessionExpiredException()
        }
        val el = runCatching { JsonParser.parseString(payload) }.getOrNull()
            ?: throw JwcParseException("教务返回了非 JSON 内容")
        if (!el.isJsonObject) throw JwcParseException("教务响应结构异常")
        return el.asJsonObject
    }

    private fun validateListPayload(root: JsonObject) {
        val code = jstr(root, "code")
        val msg = jstr(root, "msg")
        if (code.isNotEmpty() && code != "0" && code != "200") {
            throw JwcParseException("教务返回错误（${code.ifEmpty { "未知" }}）：${msg.take(80)}")
        }
        if (msg.contains("重新登录") || msg.contains("登录失效") || msg.contains("session", ignoreCase = true)) {
            throw JwcSessionExpiredException()
        }
    }

    private fun jstr(obj: JsonObject, key: String): String {
        val el = obj.get(key) ?: return ""
        if (el.isJsonNull) return ""
        return runCatching { el.asString.trim() }.getOrDefault("")
    }
}
