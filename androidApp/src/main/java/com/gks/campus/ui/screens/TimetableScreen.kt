package com.gks.campus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gks.campus.AppUiState
import com.gks.campus.academic.JwcActions
import com.gks.campus.core.WeekRules
import com.gks.campus.ui.LocalBottomBarInset
import com.gks.campus.ui.components.DataStamp
import com.gks.campus.ui.components.EmptyBlock
import com.gks.campus.ui.components.GksCard
import com.gks.campus.ui.components.Pill
import com.gks.campus.ui.components.SectionHeader
import com.gks.campus.ui.components.SmallMeta
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousSurface
import com.haooz.softglass.shape.continuousClip

@Composable
fun TimetableScreen(
    state: AppUiState,
    backdrop: GlassBackdrop,
    onRequestAction: (String) -> Unit,
) {
    val today = remember { java.time.LocalDate.now() }
    val week = WeekRules.currentWeek(state.calendar, today)
    var mode by remember { mutableIntStateOf(0) }
    var selectedDay by remember { mutableIntStateOf(WeekRules.currentWeekday(today)) }
    var onlyThisWeek by remember(week?.index) { mutableStateOfTrue(week != null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        SmallMeta("学期理论课表", color = NexioTheme.colorScheme.primary)
                        Spacer(Modifier.height(3.dp))
                        NexioText("课表", color = NexioTheme.colorScheme.onBackground, style = NexioTheme.textStyles.title2, fontWeight = FontWeight.SemiBold)
                    }
                    ActionPill(
                        text = if (state.busyActionId == JwcActions.READ_TIMETABLE) "正在读取…" else "授权更新",
                        enabled = state.busyActionId == null,
                        onClick = {
                            if (state.sessionPresent) onRequestAction(JwcActions.READ_TIMETABLE)
                            else onRequestAction(JwcActions.OPEN_LOGIN)
                        },
                    )
                }
                Spacer(Modifier.height(6.dp))
                SmallMeta("每次更新都先说明访问的教务地址；之后才联网读取并保存到本机。")
            }
        }

        val snapshot = state.timetable
        if (snapshot == null) {
            item {
                EmptyBlock(
                    title = "还没有课表快照",
                    body = "教务系统不会在后台自动同步。授权读取后，课表会加密保存在本机，断网时也能查看。",
                    actionLabel = if (state.sessionPresent) "授权读取课表" else "先连接教务",
                    onAction = {
                        if (state.sessionPresent) onRequestAction(JwcActions.READ_TIMETABLE)
                        else onRequestAction(JwcActions.OPEN_LOGIN)
                    },
                )
            }
            return@LazyColumn
        }

        item {
            GksCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        SmallMeta("已加载学期", color = NexioTheme.colorScheme.primary)
                        Spacer(Modifier.height(3.dp))
                        NexioText(snapshot.term.ifEmpty { "教务未返回学期" }, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.title3, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        DataStamp(snapshot.fetchedAt)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Pill(week?.label ?: "周次未判断", NexioTheme.colorScheme.primary)
                        Spacer(Modifier.height(5.dp))
                        Pill("${snapshot.entries.size} 条排课", NexioTheme.colorScheme.onSurfaceSecondary)
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (week == null) {
                    SmallMeta("同步教学周历后，可以自动只显示本周有效课程。")
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NexioText(
                            if (onlyThisWeek) "仅显示 ${week.label} 的有效课程" else "显示全部周次（不按周次过滤）",
                            color = NexioTheme.colorScheme.onSurfaceSecondary,
                            style = NexioTheme.textStyles.footnote1,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .continuousSurface(NexioTheme.colorScheme.secondaryContainer, 12.dp)
                                .clickable(onClickLabel = if (onlyThisWeek) "显示全部周次" else "仅看本周", role = Role.Button) { onlyThisWeek = !onlyThisWeek }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            NexioText(if (onlyThisWeek) "看全部周次" else "只看本周", color = NexioTheme.colorScheme.primary, style = NexioTheme.textStyles.footnote1, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        item {
            SegmentedControl(
                options = listOf("按天查看", "整周课表"),
                selectedIndex = mode,
                onSelect = { mode = it },
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        val weekFilter = if (onlyThisWeek) week?.index else null
        val visible = snapshot.entries.filter { WeekRules.isActive(it.timeText, weekFilter) }

        if (mode == 0) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (day in 1..7) {
                        val selected = day == selectedDay
                        val count = visible.count { it.weekday == day }
                        Box(
                            modifier = Modifier
                                .continuousSurface(
                                    if (selected) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.surfaceContainer,
                                    14.dp,
                                )
                                .clickable(onClickLabel = "${WeekRules.weekdayName(day)}，$count 门课", role = Role.Button) { selectedDay = day }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                NexioText(
                                    WeekRules.weekdayName(day),
                                    color = if (selected) NexioTheme.colorScheme.onPrimary else NexioTheme.colorScheme.onSurfaceContainer,
                                    style = NexioTheme.textStyles.body2,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                NexioText(
                                    if (count == 0) "无课" else "$count 门",
                                    color = if (selected) NexioTheme.colorScheme.onPrimary.copy(alpha = 0.75f) else NexioTheme.colorScheme.onSurfaceVariantSummary,
                                    style = NexioTheme.textStyles.footnote2,
                                )
                            }
                        }
                    }
                }
            }
            val dayEntries = visible.filter { it.weekday == selectedDay }
                .sortedWith(compareBy({ it.periodIndex }, { it.courseName }))
            if (dayEntries.isEmpty()) {
                item {
                    EmptyBlock(
                        title = "${WeekRules.weekdayName(selectedDay)}暂无课程",
                        body = if (onlyThisWeek && week != null) "当前筛选为 ${week.label}；可以切换为“看全部周次”查看其他周次的排课。" else "当前快照中没有这一天的排课。",
                    )
                }
            } else {
                items(dayEntries.size) { index ->
                    val entry = dayEntries[index]
                    GksCard {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Pill(WeekRules.shortPeriod(entry.periodLabel).substringBefore("  "), NexioTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                SmallMeta(WeekRules.shortPeriod(entry.periodLabel).substringAfter("  ", ""), color = NexioTheme.colorScheme.onSurfaceSecondary)
                            }
                            Spacer(Modifier.height(9.dp))
                            NexioText(entry.courseName, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline1, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(5.dp))
                            if (entry.room.isNotBlank()) SmallMeta("地点  ${entry.room}", color = NexioTheme.colorScheme.onSurfaceSecondary)
                            if (entry.teacher.isNotBlank()) SmallMeta("教师  ${entry.teacher}")
                            if (entry.timeText.isNotBlank()) SmallMeta("周次与节次  ${entry.timeText}")
                            if (entry.courseCode.isNotBlank()) SmallMeta("课程号  ${entry.courseCode}")
                        }
                    }
                }
            }
        } else {
            item {
                WeeklyGrid(snapshot.entries, weekFilter, selectedDay, today)
            }
        }

        item {
            SmallMeta(
                "周次、节次与地点以教务返回内容为准。这里仅按官方课表展示，不计算调停课。",
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

private fun mutableStateOfTrue(value: Boolean) = androidx.compose.runtime.mutableStateOf(value)

@Composable
private fun ActionPill(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .continuousSurface(if (enabled) NexioTheme.colorScheme.primaryContainer else NexioTheme.colorScheme.secondaryContainer, 14.dp)
            .clickable(enabled = enabled, onClickLabel = text, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        NexioText(
            text,
            color = if (enabled) NexioTheme.colorScheme.onPrimaryContainer else NexioTheme.colorScheme.disabledOnSecondaryVariant,
            style = NexioTheme.textStyles.body2,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun WeeklyGrid(
    all: List<com.gks.campus.core.TimetableEntry>,
    weekFilter: Int?,
    selectedDay: Int,
    today: java.time.LocalDate,
) {
    val visible = all.filter { WeekRules.isActive(it.timeText, weekFilter) }
    val periods = visible.map { it.periodIndex to it.periodLabel.substringBefore("(") }.distinctBy { it.first }.sortedBy { it.first }
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .continuousSurface(NexioTheme.colorScheme.surfaceContainer, 22.dp)
            .horizontalScroll(scroll)
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(60.dp)) {
                SmallMeta("节次", color = NexioTheme.colorScheme.onSurfaceVariantSummary)
            }
            for (day in 1..7) {
                Column(
                    modifier = Modifier.width(116.dp).padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    NexioText(
                        WeekRules.weekdayName(day),
                        color = if (day == today.dayOfWeek.value) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceContainer,
                        style = NexioTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (periods.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                SmallMeta("当前筛选下没有课程")
            }
        }
        for ((periodIndex, periodName) in periods) {
            val sample = visible.firstOrNull { it.periodIndex == periodIndex }
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                Column(
                    modifier = Modifier.width(60.dp).fillMaxHeight().padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    SmallMeta(periodName.ifEmpty { "第${periodIndex}节" }, color = NexioTheme.colorScheme.onSurfaceSecondary)
                    sample?.let { SmallMeta(WeekRules.shortPeriod(it.periodLabel).substringAfter("  ", ""), color = NexioTheme.colorScheme.onSurfaceVariantSummary) }
                }
                for (day in 1..7) {
                    val entries = visible.filter { it.weekday == day && it.periodIndex == periodIndex }
                    Box(
                        modifier = Modifier
                            .width(116.dp)
                            .fillMaxHeight()
                            .padding(3.dp)
                            .continuousSurface(
                                if (entries.isEmpty()) NexioTheme.colorScheme.background.copy(alpha = 0.45f) else NexioTheme.colorScheme.tertiaryContainer,
                                12.dp,
                            )
                            .padding(8.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (entries.isEmpty()) {
                                SmallMeta("—", color = NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.45f))
                            } else {
                                entries.forEach { e ->
                                    Column {
                                        NexioText(e.courseName, color = NexioTheme.colorScheme.onTertiaryContainer, style = NexioTheme.textStyles.footnote1, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
                                        if (e.room.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            NexioText(e.room.substringBefore("(").take(14), color = NexioTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f), style = NexioTheme.textStyles.footnote2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
