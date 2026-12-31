package com.gks.campus.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gks.campus.AppUiState
import com.gks.campus.academic.JwcActions
import com.gks.campus.core.CalendarWeek
import com.gks.campus.core.ExamItem
import com.gks.campus.core.Formatters
import com.gks.campus.core.GradeItem
import com.gks.campus.core.NoticeItem
import com.gks.campus.core.ProfileField
import com.gks.campus.core.WeekRules
import com.gks.campus.ui.LocalBottomBarInset
import com.gks.campus.ui.components.DataStamp
import com.gks.campus.ui.components.EmptyBlock
import com.gks.campus.ui.components.GksCard
import com.gks.campus.ui.components.Pill
import com.gks.campus.ui.components.SectionHeader
import com.gks.campus.ui.components.SmallMeta
import com.gks.campus.ui.components.SoftDivider
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.softglass.shape.continuousSurface
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val subItems = listOf("grades" to "成绩", "exams" to "考试", "profile" to "学籍", "notices" to "通知", "calendar" to "校历")

private data class GradeBreakdownRow(
    val key: String,
    val label: String,
    val value: String,
    val ratio: String,
)

private fun gradeBreakdownRows(item: GradeItem): List<GradeBreakdownRow> {
    fun row(key: String, label: String, value: String?, ratio: String?): GradeBreakdownRow? {
        val score = value?.trim().orEmpty()
        if (score.isEmpty()) return null
        return GradeBreakdownRow(key, label, score, ratio?.trim().orEmpty())
    }
    return listOfNotNull(
        row("finalExamScore", "期末成绩", item.finalExamScore, item.finalExamRatio),
        row("regularScore", "平时成绩", item.regularScore, item.regularRatio),
        row("practiceScore", "实践成绩", item.practiceScore, item.practiceRatio),
    )
}

@Composable
fun AcademicScreen(
    state: AppUiState,
    onSelectSub: (String) -> Unit,
    onRequestAction: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)) {
            SmallMeta("学业与事务", color = NexioTheme.colorScheme.primary)
            Spacer(Modifier.height(3.dp))
            NexioText("学业", color = NexioTheme.colorScheme.onBackground, style = NexioTheme.textStyles.title2, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for ((key, label) in subItems) {
                    val selected = state.academicSub == key
                    Box(
                        modifier = Modifier
                            .continuousSurface(
                                if (selected) NexioTheme.colorScheme.primary
                                else if (NexioMaterial.isNone()) NexioTheme.colorScheme.surfaceContainer
                                else NexioTheme.colorScheme.surfaceContainer.copy(alpha = 0.56f),
                                14.dp,
                            )
                            .clickable(onClickLabel = label, role = Role.Tab) { onSelectSub(key) }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        NexioText(
                            label,
                            color = if (selected) NexioTheme.colorScheme.onPrimary else NexioTheme.colorScheme.onSurfaceContainer,
                            style = NexioTheme.textStyles.body2,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (state.academicSub) {
                "exams" -> ExamsView(state, onRequestAction)
                "profile" -> ProfileView(state, onRequestAction)
                "notices" -> NoticesView(state, onRequestAction)
                "calendar" -> CalendarView(state, onRequestAction)
                else -> GradesView(state, onRequestAction)
            }
        }
    }
}

@Composable
private fun SubHeader(title: String, busy: Boolean, actionLabel: String = "授权更新", onUpdate: () -> Unit) {
    SectionHeader(
        title = title,
        subtitle = if (busy) "正在读取教务，请稍候…" else "每次联网前都会确认；只用已授权的只读会话",
        action = actionLabel,
        onAction = onUpdate,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun GradesView(state: AppUiState, onRequestAction: (String) -> Unit) {
    val snapshot = state.grades
    val busy = state.busyActionId == JwcActions.READ_GRADES
    var selectedTerm by rememberSaveable(snapshot?.fetchedAt) { mutableStateOf("全部学期") }
    val terms = snapshot?.terms?.filter { it.isNotBlank() } ?: emptyList()
    val filtered = remember(snapshot, selectedTerm) {
        snapshot?.items.orEmpty()
            .filter { selectedTerm == "全部学期" || it.term == selectedTerm }
            .sortedWith(compareByDescending<GradeItem> { it.term }.thenBy { it.courseName })
    }
    val update = {
        if (state.sessionPresent) onRequestAction(JwcActions.READ_GRADES) else onRequestAction(JwcActions.OPEN_LOGIN)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 30.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SubHeader(if (busy) "正在读取成绩…" else "课程成绩", busy) { update() }
        }
        if (snapshot == null) {
            item {
                EmptyBlock(
                    title = "还没有成绩快照",
                    body = "成绩默认覆盖全部学期。只有你授权后，才会向教务发送只读查询，并在本机解析、加密保存。",
                    actionLabel = if (state.sessionPresent) "授权查询全部成绩" else "先连接教务",
                    onAction = update,
                )
            }
            return@LazyColumn
        }
        item {
            GksCard {
                Row(verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f)) {
                        SmallMeta("官方统计 · 全部学期", color = NexioTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            StatBlock("平均成绩", snapshot.summary.averageScore.ifEmpty { "--" }, Modifier.weight(1f))
                            StatBlock("平均绩点", snapshot.summary.averageGpa.ifEmpty { "--" }, Modifier.weight(1f))
                            StatBlock("已获学分", snapshot.summary.totalCredits.ifEmpty { "--" }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(10.dp))
                        DataStamp(snapshot.fetchedAt)
                        if (snapshot.summary.updatedAt.isNotBlank()) {
                            SmallMeta("官方统计时间 ${snapshot.summary.updatedAt}")
                        }
                        if (snapshot.totalCount > snapshot.items.size) {
                            Spacer(Modifier.height(4.dp))
                            SmallMeta("官方计数 ${snapshot.totalCount} 条，本机已加载 ${snapshot.items.size} 条；重新授权可继续读取。", color = NexioTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        if (terms.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (term in listOf("全部学期") + terms) {
                        val selected = term == selectedTerm
                        Box(
                            modifier = Modifier
                                .continuousSurface(if (selected) NexioTheme.colorScheme.primaryContainer else NexioTheme.colorScheme.surfaceContainer, 13.dp)
                                .clickable(onClickLabel = "按学期筛选：$term", role = Role.Tab) { selectedTerm = term }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                        ) {
                            NexioText(
                                term,
                                color = if (selected) NexioTheme.colorScheme.onPrimaryContainer else NexioTheme.colorScheme.onSurfaceSecondary,
                                style = NexioTheme.textStyles.footnote1,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
        item {
            SmallMeta(
                "显示 ${filtered.size} 门课程（官方共 ${snapshot.items.size} 条，含补考、重修等原始记录）。点击课程卡片可展开期末、平时、实践成绩及占比；成绩以教务原始记录为准。",
                maxLines = 4,
            )
        }
        if (filtered.isEmpty()) {
            item {
                EmptyBlock(title = "这个筛选下没有成绩记录", body = "可以切换到“全部学期”，或授权更新成绩。", actionLabel = "切换到全部学期", onAction = { selectedTerm = "全部学期" })
            }
        } else {
            items(filtered.size) { index ->
                val item = filtered[index]
                GradeCard(item)
            }
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        NexioText(
            value,
            color = NexioTheme.colorScheme.onSurfaceContainer,
            style = NexioTheme.textStyles.title3.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(2.dp))
        SmallMeta(label, color = NexioTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun GradeCard(item: GradeItem) {
    var expanded by rememberSaveable(
        item.term,
        item.courseName,
        item.score,
        item.examType,
        item.finalExamScore,
        item.regularScore,
        item.practiceScore,
    ) { mutableStateOf(false) }
    val breakdown = remember(
        item.finalExamScore,
        item.finalExamRatio,
        item.regularScore,
        item.regularRatio,
        item.practiceScore,
        item.practiceRatio,
    ) { gradeBreakdownRows(item) }
    val scoreColor = when (Formatters.gradeTone(item.score)) {
        3 -> NexioTheme.colorScheme.primary
        2 -> NexioTheme.colorScheme.primary
        1 -> NexioTheme.colorScheme.onTertiaryContainer
        else -> if (item.score.toDoubleOrNull() != null) NexioTheme.colorScheme.error else NexioTheme.colorScheme.onSurfaceSecondary
    }
    GksCard(
        modifier = Modifier.semantics { stateDescription = if (expanded) "成绩构成已展开" else "成绩构成已收起" },
        onClick = { expanded = !expanded },
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(item.term.ifEmpty { "学期未知" }, NexioTheme.colorScheme.onSurfaceSecondary)
                    if (item.examType.isNotBlank() && item.examType != "正常考试") {
                        Spacer(Modifier.width(6.dp))
                        val tone = if (item.examType.contains("补考") || item.examType.contains("重修")) NexioTheme.colorScheme.error else NexioTheme.colorScheme.onSurfaceSecondary
                        Pill(item.examType, tone)
                    }
                }
                Spacer(Modifier.height(8.dp))
                NexioText(item.courseName, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                val meta = listOf(
                    item.credits.takeIf { it.isNotBlank() }?.let { "$it 学分" },
                    item.gradePoint.takeIf { it.isNotBlank() }?.let { "绩点 $it" },
                    item.courseType.takeIf { it.isNotBlank() },
                    item.courseCategory.takeIf { it.isNotBlank() && it != item.courseType },
                ).filterNotNull()
                if (meta.isNotEmpty()) SmallMeta(meta.joinToString(" · "))
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                NexioText(
                    item.score.ifEmpty { "--" },
                    color = scoreColor,
                    style = NexioTheme.textStyles.title2.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                )
                SmallMeta(if (item.score.toDoubleOrNull() != null) "成绩" else "官方成绩", color = NexioTheme.colorScheme.onSurfaceVariantSummary)
                Spacer(Modifier.height(5.dp))
                SmallMeta(
                    if (expanded) "收起明细" else if (breakdown.isEmpty()) "暂无明细" else "查看明细",
                    color = if (breakdown.isEmpty()) NexioTheme.colorScheme.onSurfaceVariantSummary else NexioTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
        if (expanded) {
            Spacer(Modifier.height(12.dp))
            SoftDivider()
            Spacer(Modifier.height(12.dp))
            if (breakdown.isEmpty()) {
                SmallMeta(
                    "暂未获取到成绩构成明细；该课程可能缺少必要查询参数、总成绩为空，或本次补查超时/解析失败。",
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 4,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (detail in breakdown) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            SmallMeta(detail.label, modifier = Modifier.weight(1f), maxLines = 1)
                            NexioText(
                                text = if (detail.ratio.isEmpty()) detail.value else "${detail.value}（${detail.ratio}）",
                                color = NexioTheme.colorScheme.onSurfaceContainer,
                                style = NexioTheme.textStyles.body2.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamsView(state: AppUiState, onRequestAction: (String) -> Unit) {
    val snapshot = state.exams
    val busy = state.busyActionId == JwcActions.READ_EXAMS
    val update = {
        if (state.sessionPresent) onRequestAction(JwcActions.READ_EXAMS) else onRequestAction(JwcActions.OPEN_LOGIN)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 30.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SubHeader(if (busy) "正在查询考试…" else "考试安排", busy) { update() } }
        if (snapshot == null) {
            item {
                EmptyBlock(
                    title = "还没有考试快照",
                    body = "按考试安排页当前默认学期读取。不会自动打印准考证，也不会修改考试报名信息。",
                    actionLabel = if (state.sessionPresent) "授权查询考试" else "先连接教务",
                    onAction = update,
                )
            }
            return@LazyColumn
        }
        item {
            GksCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        SmallMeta("默认查询学期", color = NexioTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        NexioText(snapshot.term.ifEmpty { "学期未知" }, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.title3, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(5.dp))
                        DataStamp(snapshot.fetchedAt)
                    }
                    Pill("${snapshot.items.size} 场", NexioTheme.colorScheme.primary)
                }
            }
        }
        if (snapshot.items.isEmpty()) {
            item {
                EmptyBlock(
                    title = "这个学期暂无考试安排",
                    body = "教务查询已成功返回空列表。若学校尚未发布考试，请稍后再授权更新。",
                )
            }
        } else {
            val sorted = snapshot.items.sortedWith(compareBy<ExamItem> { it.sortMillis ?: Long.MAX_VALUE }.thenBy { it.courseName })
            items(sorted.size) { index -> ExamCard(sorted[index]) }
        }
    }
}

@Composable
private fun ExamCard(item: ExamItem) {
    GksCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier
                    .width(86.dp)
                    .continuousSurface(NexioTheme.colorScheme.tertiaryContainer, 14.dp)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NexioText(
                    if (item.sortMillis != null) java.time.Instant.ofEpochMilli(item.sortMillis).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)) else "时间",
                    color = NexioTheme.colorScheme.onTertiaryContainer,
                    style = NexioTheme.textStyles.body2,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(3.dp))
                NexioText(
                    if (item.sortMillis != null) java.time.Instant.ofEpochMilli(item.sortMillis).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)) else Formatters.examDate(item.timeText),
                    color = NexioTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f),
                    style = NexioTheme.textStyles.footnote1.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                NexioText(item.courseName, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline1, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(5.dp))
                if (item.room.isNotBlank()) SmallMeta("考场  ${item.room}", color = NexioTheme.colorScheme.onSurfaceSecondary)
                if (item.campus.isNotBlank()) SmallMeta("校区  ${item.campus}")
                val extras = listOf(item.session, item.teacher).filter { it.isNotBlank() }
                if (extras.isNotEmpty()) SmallMeta(extras.joinToString(" · "))
                if (item.timeText.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Pill(item.timeText, NexioTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun ProfileView(state: AppUiState, onRequestAction: (String) -> Unit) {
    val snapshot = state.profile
    val busy = state.busyActionId == JwcActions.READ_PROFILE
    val update = {
        if (state.sessionPresent) onRequestAction(JwcActions.READ_PROFILE) else onRequestAction(JwcActions.OPEN_LOGIN)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 30.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SubHeader(if (busy) "正在读取学籍…" else "学籍信息", busy) { update() } }
        if (snapshot == null) {
            item {
                EmptyBlock(
                    title = "还没有学籍快照",
                    body = "仅保存院系、专业、班级、学号和必要的基本字段；不会把家庭住址、电话、身份证号等字段写入本机快照。",
                    actionLabel = if (state.sessionPresent) "授权读取学籍" else "先连接教务",
                    onAction = update,
                )
            }
            return@LazyColumn
        }
        val name = snapshot.fields.firstOrNull { it.label == "姓名" }?.value.orEmpty()
        val gender = snapshot.fields.firstOrNull { it.label == "性别" }?.value.orEmpty()
        item {
            GksCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(54.dp)
                            .continuousSurface(NexioTheme.colorScheme.primaryContainer, 16.dp)
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        NexioText(name.take(1).ifEmpty { "学" }, color = NexioTheme.colorScheme.onPrimaryContainer, style = NexioTheme.textStyles.title3, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NexioText(name.ifEmpty { "学籍卡片" }, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.title3, fontWeight = FontWeight.SemiBold)
                            if (gender.isNotBlank()) {
                                Spacer(Modifier.width(8.dp))
                                Pill(gender, NexioTheme.colorScheme.primary)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        SmallMeta(listOf(snapshot.major, snapshot.className).filter { it.isNotBlank() }.joinToString(" · "))
                        SmallMeta("学号 ${snapshot.studentId.ifEmpty { "--" }}")
                    }
                }
                Spacer(Modifier.height(14.dp))
                SoftDivider()
                Spacer(Modifier.height(12.dp))
                SmallMeta("${snapshot.school} · ${snapshot.college.ifEmpty { "院系未返回" }}")
                Spacer(Modifier.height(4.dp))
                SmallMeta("学制 ${snapshot.duration.ifEmpty { "--" }} 年")
                Spacer(Modifier.height(8.dp))
                DataStamp(snapshot.fetchedAt)
            }
        }
        item {
            GksCard {
                NexioText("已保存的学籍字段", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                val fields = snapshot.fields.filter { it.label != "姓名" && it.label != "性别" }
                for (chunk in fields.chunked(2)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (field in chunk) ProfileFieldCell(field, Modifier.weight(1f))
                        if (chunk.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            SmallMeta("学籍数据由教务“学籍卡片”页面返回，若有变更以学校正式记录为准。", color = NexioTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

@Composable
private fun ProfileFieldCell(field: ProfileField, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        SmallMeta(field.label, color = NexioTheme.colorScheme.onSurfaceVariantSummary)
        Spacer(Modifier.height(3.dp))
        NexioText(field.value, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.body2, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun NoticesView(state: AppUiState, onRequestAction: (String) -> Unit) {
    val snapshot = state.notices
    val busy = state.busyActionId == JwcActions.READ_NOTICES
    val update = {
        if (state.sessionPresent) onRequestAction(JwcActions.READ_NOTICES) else onRequestAction(JwcActions.OPEN_LOGIN)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 30.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SubHeader(if (busy) "正在读取公告…" else "已收公告", busy) { update() } }
        if (snapshot == null) {
            item {
                EmptyBlock(
                    title = "还没有公告快照",
                    body = "读取教务“已收公告”第一页（最多 20 条），只展示标题、时间与类别；公告正文请到官方教务查看。",
                    actionLabel = if (state.sessionPresent) "授权读取公告" else "先连接教务",
                    onAction = update,
                )
            }
            return@LazyColumn
        }
        item { SmallMeta("最后授权读取列表 · ${Formatters.timestamp(snapshot.fetchedAt)} · 共 ${snapshot.items.size} 条") }
        if (snapshot.items.isEmpty()) {
            item {
                EmptyBlock(
                    title = "当前没有已收公告",
                    body = "教务查询成功，但公告列表为空。这不是网络失败，也不会用运营公告冒充学校教务通知。",
                )
            }
        } else {
            items(snapshot.items.size) { index -> NoticeCard(snapshot.items[index]) }
        }
        item {
            GksCard(onClick = { onRequestAction(JwcActions.OPEN_OFFICIAL) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        NexioText("查看完整公告正文", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        SmallMeta("本应用不自动请求公告详情；可授权后到官方教务查看。")
                    }
                    Spacer(Modifier.width(10.dp))
                    Pill("官方页面", NexioTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(item: NoticeItem) {
    GksCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.pinned) {
                        Pill("置顶", NexioTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                    }
                    if (item.isNew) {
                        Pill("新", NexioTheme.colorScheme.error)
                        Spacer(Modifier.width(6.dp))
                    }
                    if (item.category.isNotBlank()) Pill(item.category, NexioTheme.colorScheme.onSurfaceSecondary)
                }
                Spacer(Modifier.height(8.dp))
                NexioText(item.title, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.Medium, maxLines = 5, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                SmallMeta(listOf(item.time, item.publisher).filter { it.isNotBlank() }.joinToString(" · "))
            }
        }
    }
}

@Composable
private fun CalendarView(state: AppUiState, onRequestAction: (String) -> Unit) {
    val snapshot = state.calendar
    val busy = state.busyActionId == JwcActions.READ_CALENDAR
    val update = {
        if (state.sessionPresent) onRequestAction(JwcActions.READ_CALENDAR) else onRequestAction(JwcActions.OPEN_LOGIN)
    }
    val today = remember { LocalDate.now() }
    val current = remember(snapshot, today) { WeekRules.currentWeek(snapshot, today) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 30.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SubHeader(if (busy) "正在读取教学周历…" else "教学周历", busy) { update() } }
        if (snapshot == null) {
            item {
                EmptyBlock(
                    title = "还没有教学周历",
                    body = "同步当前学期教学周历后，首页可以判断当前是第几周，并在课表页只显示本周有效的课程。",
                    actionLabel = if (state.sessionPresent) "授权读取周历" else "先连接教务",
                    onAction = update,
                )
            }
            return@LazyColumn
        }
        item {
            GksCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        SmallMeta(snapshot.term.ifEmpty { "学期未知" }, color = NexioTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        NexioText(current?.label ?: "今天不在教学周历范围内", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.title3, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        SmallMeta("今天 ${WeekRules.formatMonthDay(today.toString())} ${WeekRules.weekdayName(today.dayOfWeek.value)}")
                        Spacer(Modifier.height(4.dp))
                        DataStamp(snapshot.fetchedAt)
                    }
                    Pill("${snapshot.weeks.size} 个教学周", NexioTheme.colorScheme.primary)
                }
                if (current != null) {
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for ((idx, day) in current.days.withIndex()) {
                            val isToday = day.dateIso == today.toString()
                            Column(
                                modifier = Modifier.weight(1f).continuousSurface(
                                    if (isToday) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.tertiaryContainer,
                                    11.dp,
                                ).padding(vertical = 9.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                SmallMeta(WeekRules.weekdayName(idx + 1).removePrefix("周"), color = if (isToday) NexioTheme.colorScheme.onPrimary.copy(alpha = 0.78f) else NexioTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f))
                                Spacer(Modifier.height(2.dp))
                                NexioText(
                                    day.day.toString(),
                                    color = if (isToday) NexioTheme.colorScheme.onPrimary else NexioTheme.colorScheme.onTertiaryContainer,
                                    style = NexioTheme.textStyles.body2.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
        items(snapshot.weeks.size) { index -> CalendarWeekCard(snapshot.weeks[index], current?.index, today) }
    }
}

@Composable
private fun CalendarWeekCard(week: CalendarWeek, currentIndex: Int?, today: LocalDate) {
    GksCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NexioText(week.label, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(64.dp))
                    Column {
                        SmallMeta("${WeekRules.formatMonthDay(week.days.first().dateIso)} — ${WeekRules.formatMonthDay(week.days.last().dateIso)}", color = NexioTheme.colorScheme.onSurfaceSecondary)
                        if (week.note.isNotBlank()) SmallMeta("备注  ${week.note}")
                    }
                }
            }
            if (week.index == currentIndex) Pill("本周", NexioTheme.colorScheme.primary)
        }
    }
}
