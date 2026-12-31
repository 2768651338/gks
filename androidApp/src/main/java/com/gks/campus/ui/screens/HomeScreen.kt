package com.gks.campus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gks.campus.AppUiState
import com.gks.campus.academic.JwcActions
import com.gks.campus.core.Formatters
import com.gks.campus.core.TimetableEntry
import com.gks.campus.core.WeekRules
import com.gks.campus.remote.RemoteAnnouncement
import com.gks.campus.remote.UpdateManifest
import com.gks.campus.ui.LocalBottomBarInset
import com.gks.campus.ui.components.BrandMark
import com.gks.campus.ui.components.DataStamp
import com.gks.campus.ui.components.EmptyBlock
import com.gks.campus.ui.components.GksCard
import com.gks.campus.ui.components.Pill
import com.gks.campus.ui.components.PrimaryButton
import com.gks.campus.ui.components.SectionHeader
import com.gks.campus.ui.components.SmallMeta
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.haooz.softglass.shape.continuousSurface
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
fun HomeScreen(
    state: AppUiState,
    onRequestAction: (String) -> Unit,
    onSelectTab: (Int) -> Unit,
    onSelectAcademic: (String) -> Unit,
    onRefreshRemote: () -> Unit,
    onDownloadUpdate: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val week = WeekRules.currentWeek(state.calendar, today)
    val todayWeekday = WeekRules.currentWeekday(today)
    val todayEntries = remember(state.timetable, state.calendar, today) {
        state.timetable?.entries.orEmpty()
            .filter { it.weekday == todayWeekday && WeekRules.isActive(it.timeText, week?.index) }
            .sortedWith(compareBy<TimetableEntry> { it.periodIndex }.thenBy { it.courseName })
    }
    val announcements = state.announcements.sortedWith(compareByDescending<RemoteAnnouncement> { it.pinned }.thenByDescending { it.publishedAt })
    val hour = remember { LocalDateTime.now().hour }
    val greeting = when (hour) {
        in 5..10 -> "早上好"
        in 11..13 -> "中午好"
        in 14..17 -> "下午好"
        else -> "晚上好"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { HomeHero(state, greeting, today, week?.label, onRequestAction) }

        if (state.update != null) {
            item { UpdateBanner(state.update, state.updateBusy, onDownloadUpdate) }
        }

        if (announcements.isNotEmpty()) {
            item { RemoteNoticeCard(announcements.first(), onSelectTab) }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionHeader(
                    title = if (week != null) "今天 · ${week.label}" else "今天 · ${WeekRules.weekdayName(todayWeekday)}",
                    subtitle = when {
                        state.timetable == null -> "尚未授权读取课表"
                        week == null -> "已按星期筛选；同步教学周历后可判断当前周次"
                        else -> "${WeekRules.formatMonthDay(today.toString())} · 仅显示本周有效课程"
                    },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .continuousSurface(NexioTheme.colorScheme.secondaryContainer, 12.dp)
                        .clickable(onClickLabel = "查看全部课表", role = Role.Button) { onSelectTab(1) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    NexioText("全部课表", color = NexioTheme.colorScheme.primary, style = NexioTheme.textStyles.footnote1, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (state.timetable == null) {
            item {
                EmptyBlock(
                    title = "把本学期课表带到本机",
                    body = "点击后先展示将访问的教务地址与数据范围，只有你点“允许本次”才会联网。读取成功后离线也能查看。",
                    actionLabel = if (state.sessionPresent) "授权读取课表" else "先连接教务",
                    onAction = {
                        if (state.sessionPresent) onRequestAction(JwcActions.READ_TIMETABLE)
                        else onRequestAction(JwcActions.OPEN_LOGIN)
                    },
                )
            }
        } else if (todayEntries.isEmpty()) {
            item {
                GksCard {
                    NexioText("今天没有安排课程", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    NexioText(
                        if (week == null) "当前只按星期筛选，未判断周次；同步教学周历后结果会更准确。" else "当前周次范围内没有查到 ${WeekRules.weekdayName(todayWeekday)} 的课程。",
                        color = NexioTheme.colorScheme.onSurfaceSecondary,
                        style = NexioTheme.textStyles.body2,
                    )
                }
            }
        } else {
            items(minOf(todayEntries.size, 4)) { idx ->
                TodayCourseRow(todayEntries[idx])
            }
            if (todayEntries.size > 4) {
                item {
                    SmallMeta("还有 ${todayEntries.size - 4} 条今日课程，可在课表页查看", color = NexioTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
        }

        item {
            SectionHeader(title = "教务数据", subtitle = "缓存来自已授权的读取；其他时间不会后台同步")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickCard(
                    modifier = Modifier.weight(1f),
                    title = "成绩",
                    value = state.grades?.let { "${it.items.size} 门" } ?: "未同步",
                    detail = state.grades?.summary?.averageScore?.let { "官方均分 $it" } ?: "本机尚无缓存",
                    onClick = { onSelectAcademic("grades") },
                )
                QuickCard(
                    modifier = Modifier.weight(1f),
                    title = "考试",
                    value = state.exams?.let { "${it.items.size} 场" } ?: "未同步",
                    detail = state.exams?.term?.takeIf { it.isNotEmpty() } ?: "按官方默认学期",
                    onClick = { onSelectAcademic("exams") },
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickCard(
                    modifier = Modifier.weight(1f),
                    title = "学籍",
                    value = state.profile?.major?.takeIf { it.isNotEmpty() } ?: "未同步",
                    detail = state.profile?.className?.takeIf { it.isNotEmpty() } ?: "学籍卡片摘要",
                    onClick = { onSelectAcademic("profile") },
                )
                QuickCard(
                    modifier = Modifier.weight(1f),
                    title = "教学周历",
                    value = week?.label ?: "未同步",
                    detail = state.calendar?.term?.takeIf { it.isNotEmpty() } ?: "用于判断当前周次",
                    onClick = { onSelectAcademic("calendar") },
                )
            }
        }

        item {
            GksCard(
                onClick = { onRequestAction(JwcActions.OPEN_OFFICIAL) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        NexioText("到官方教务办理", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        NexioText(
                            "选课、退课、评教、报名等写操作只在官方页面由你本人完成；本应用不代填、不提交。",
                            color = NexioTheme.colorScheme.onSurfaceSecondary,
                            style = NexioTheme.textStyles.footnote1,
                            lineHeight = 19.sp,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Pill("仅跳转", NexioTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun HomeHero(
    state: AppUiState,
    greeting: String,
    today: LocalDate,
    weekLabel: String?,
    onRequestAction: (String) -> Unit,
) {
    val gradient = if (NexioTheme.isDark) {
        listOf(Color(0xFF1B3F9C), Color(0xFF3B62E8), Color(0xFF5A46D6), Color(0xFF167795))
    } else {
        listOf(Color(0xFF236CF5), Color(0xFF4C8CFF), Color(0xFF786CF6), Color(0xFF3ED0EA))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .continuousClip(30.dp)
            .background(Brush.linearGradient(gradient)),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                color = Color.White.copy(alpha = 0.16f),
                radius = w * 0.34f,
                center = Offset(w * 0.94f, h * 0.10f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = w * 0.30f,
                center = Offset(w * 0.04f, h * 0.90f),
            )
            drawCircle(
                color = Color(0xFFB9E7FF).copy(alpha = 0.20f),
                radius = w * 0.11f,
                center = Offset(w * 0.84f, h * 0.34f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = w * 0.46f,
                center = Offset(w * 0.78f, h * 0.66f),
                style = Stroke(width = 1.3.dp.toPx()),
            )
        }
        Column(modifier = Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .continuousSurface(Color.White.copy(alpha = 0.16f), 15.dp),
                    contentAlignment = Alignment.Center,
                ) { BrandMarkLight() }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    NexioText("广科师教务", color = Color.White, style = NexioTheme.textStyles.title3, fontWeight = FontWeight.Bold)
                    NexioText("本地优先 · 逐次授权", color = Color.White.copy(alpha = 0.76f), style = NexioTheme.textStyles.footnote2)
                }
                Box(
                    modifier = Modifier
                        .continuousSurface(Color.White.copy(alpha = 0.15f), 10.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    NexioText(if (state.sessionPresent) "已连接" else "未连接", color = Color.White, style = NexioTheme.textStyles.footnote2, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(24.dp))
            NexioText(
                text = "$greeting，今天也要从容一点",
                color = Color.White,
                style = NexioTheme.textStyles.title2,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 31.sp,
            )
            Spacer(Modifier.height(8.dp))
            NexioText(
                text = "${today.year}年${today.monthValue}月${today.dayOfMonth}日 · ${WeekRules.weekdayName(today.dayOfWeek.value)}" + (weekLabel?.let { " · $it" } ?: ""),
                color = Color.White.copy(alpha = 0.78f),
                style = NexioTheme.textStyles.footnote1,
            )
            Spacer(Modifier.height(8.dp))
            NexioText(
                text = if (state.busyActionId != null) "正在等待教务响应，请稍候…" else "课表、成绩和学籍只在本机解析与加密保存；每次访问教务前都会先问你。",
                color = Color.White.copy(alpha = 0.82f),
                style = NexioTheme.textStyles.body2,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.sessionPresent) {
                    HeroButton(
                        text = if (state.busyActionId == JwcActions.READ_TIMETABLE) "正在更新课表…" else "授权更新课表",
                        onClick = { onRequestAction(JwcActions.READ_TIMETABLE) },
                        enabled = state.busyActionId == null,
                    )
                    Box(
                        modifier = Modifier
                            .continuousSurface(Color.White.copy(alpha = 0.14f), 16.dp)
                            .clickable(onClickLabel = "到官方教务办理", role = Role.Button) { onRequestAction(JwcActions.OPEN_OFFICIAL) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                    ) {
                        NexioText("官方办理", color = Color.White, style = NexioTheme.textStyles.body2, fontWeight = FontWeight.Medium)
                    }
                } else {
                    HeroButton(
                        text = "连接教务",
                        onClick = { onRequestAction(JwcActions.OPEN_LOGIN) },
                        enabled = state.busyActionId == null,
                    )
                }
            }
        }
    }
}

@Composable
private fun BrandMarkLight() {
    // Brand mark inside the colored hero. Kept local so the glyph renders light on dark terracotta.
    NexioText("G", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun HeroButton(text: String, onClick: () -> Unit, enabled: Boolean) {
    Box(
        modifier = Modifier
            .continuousSurface(if (enabled) Color.White.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.55f), 16.dp)
            .clickable(enabled = enabled, onClickLabel = text, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        NexioText(
            text,
            color = if (enabled) Color(0xFF1754CF) else Color(0xFF1754CF).copy(alpha = 0.55f),
            style = NexioTheme.textStyles.body2,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun TodayCourseRow(entry: TimetableEntry) {
    GksCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier
                    .width(68.dp)
                    .continuousSurface(NexioTheme.colorScheme.tertiaryContainer, 14.dp)
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NexioText(
                    "第${entry.periodIndex}大节",
                    color = NexioTheme.colorScheme.onTertiaryContainer,
                    style = NexioTheme.textStyles.footnote1,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                NexioText(
                    WeekRules.shortPeriod(entry.periodLabel).substringAfter("  ", "").ifEmpty { entry.timeText.substringBefore("[").ifEmpty { "时间见课表" } },
                    color = NexioTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.72f),
                    style = NexioTheme.textStyles.footnote2,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                NexioText(entry.courseName, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                SmallMeta(entry.room.ifEmpty { "地点以教务为准" }, color = NexioTheme.colorScheme.onSurfaceSecondary)
                if (entry.teacher.isNotEmpty() || entry.timeText.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    SmallMeta(listOf(entry.teacher, entry.timeText.substringBefore("[")).filter { it.isNotBlank() }.joinToString(" · "))
                }
            }
        }
    }
}

@Composable
private fun QuickCard(modifier: Modifier, title: String, value: String, detail: String, onClick: () -> Unit) {
    GksCard(modifier = modifier, onClick = onClick) {
        SmallMeta(title, color = NexioTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        NexioText(value, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.title4, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        SmallMeta(detail, color = NexioTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.height(34.dp))
    }
}

@Composable
private fun UpdateBanner(update: UpdateManifest, busy: Boolean, onDownload: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(18.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.primaryContainer, contentColor = NexioTheme.colorScheme.onPrimaryContainer),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Pill("发现新版本 ${update.versionName}", NexioTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                NexioText(update.notes.ifBlank { "建议更新到最新版本。" }, color = NexioTheme.colorScheme.onPrimaryContainer, style = NexioTheme.textStyles.body2, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onDownload,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    NexioText(if (busy) "正在校验更新包…" else "下载并校验更新", style = NexioTheme.textStyles.body2, color = NexioTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun RemoteNoticeCard(item: RemoteAnnouncement, onMore: (Int) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "查看全部公告", role = Role.Button) { onMore(3) },
        insideMargin = PaddingValues(18.dp),
        colors = CardDefaults.defaultColors(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(
                        when (item.level) { "important" -> "重要公告"; "maintenance" -> "服务通知"; else -> "运营公告" },
                        when (item.level) { "important" -> NexioTheme.colorScheme.error; else -> NexioTheme.colorScheme.primary },
                    )
                    if (item.pinned) {
                        Spacer(Modifier.width(6.dp))
                        SmallMeta("置顶")
                    }
                }
                Spacer(Modifier.height(8.dp))
                NexioText(item.title, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                SmallMeta(item.body.replace('\n', ' ').take(120))
            }
            Spacer(Modifier.width(10.dp))
            NexioText("→", color = NexioTheme.colorScheme.primary, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
    }
}
