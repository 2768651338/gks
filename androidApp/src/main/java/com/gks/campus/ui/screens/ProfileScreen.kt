package com.gks.campus.ui.screens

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gks.campus.AppUiState
import com.gks.campus.BuildConfig
import com.gks.campus.academic.JwcActions
import com.gks.campus.core.AuditEntry
import com.gks.campus.core.Formatters
import com.gks.campus.remote.RemoteAnnouncement
import com.gks.campus.ui.LocalBottomBarInset
import com.gks.campus.ui.components.DataStamp
import com.gks.campus.ui.components.GksCard
import com.gks.campus.ui.components.Pill
import com.gks.campus.ui.components.PrimaryButton
import com.gks.campus.ui.components.SecondaryButton
import com.gks.campus.ui.components.SectionHeader
import com.gks.campus.ui.components.SmallMeta
import com.gks.campus.ui.components.SoftDivider
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.softglass.shape.continuousSurface

@Composable
fun ProfileScreen(
    state: AppUiState,
    onRequestAction: (String) -> Unit,
    onLogout: () -> Unit,
    onClearAll: () -> Unit,
    onSetTheme: (String) -> Unit,
    onSetMaterial: (String) -> Unit,
    onEnableStats: () -> Unit,
    onDisableStats: () -> Unit,
    onRefreshRemote: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onAnnouncementViewed: () -> Unit,
) {
    var statsPrompt by remember { mutableStateOf(false) }
    var clearPrompt by remember { mutableStateOf(false) }
    var expandedAnnouncement by remember { mutableStateOf<Long?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 34.dp + LocalBottomBarInset.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                SmallMeta("本机设置与记录", color = NexioTheme.colorScheme.primary)
                Spacer(Modifier.height(3.dp))
                NexioText("我的", color = NexioTheme.colorScheme.onBackground, style = NexioTheme.textStyles.title2, fontWeight = FontWeight.SemiBold)
            }
        }

        item { SessionCard(state, onRequestAction, onLogout) }

        item { AppearanceCard(state.themeMode, state.materialLevel, onSetTheme, onSetMaterial) }

        item {
            SectionHeader(title = "公告与更新", subtitle = "仅访问你自有服务器上的运营公告与版本清单")
        }
        if (state.update != null) {
            item {
                GksCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            SmallMeta("发现新版本", color = NexioTheme.colorScheme.primary)
                            Spacer(Modifier.height(3.dp))
                            NexioText("${state.update.versionName}（${state.update.versionCode}）", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.title4, fontWeight = FontWeight.SemiBold)
                        }
                        Pill("${state.update.sizeBytes / 1024} KB", NexioTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    NexioText(state.update.notes.ifBlank { "建议更新到最新版本。" }, color = NexioTheme.colorScheme.onSurfaceSecondary, style = NexioTheme.textStyles.body2, lineHeight = 20.sp)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(text = if (state.updateBusy) "正在下载并校验…" else "下载并校验更新", onClick = onDownloadUpdate, enabled = !state.updateBusy)
                    Spacer(Modifier.height(6.dp))
                    SmallMeta("会校验大小、SHA-256 与当前应用的签名证书，再由系统询问是否安装。")
                }
            }
        }
        if (state.announcements.isEmpty()) {
            item {
                GksCard {
                    NexioText("暂无运营公告", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp))
                    SmallMeta(if (state.remoteMessage.isBlank()) "更新检查与公告仅在你打开应用或手动刷新时进行，低流量、不阻塞教务。" else state.remoteMessage)
                }
            }
        } else {
            items(state.announcements.size) { idx ->
                val item = state.announcements[idx]
                val expanded = expandedAnnouncement == item.id
                AnnouncementCard(item, expanded, onClick = {
                    expandedAnnouncement = if (expanded) null else item.id
                    if (!expanded) onAnnouncementViewed()
                })
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(text = if (state.remoteLoading) "正在检查…" else "刷新公告与更新", onClick = onRefreshRemote, enabled = !state.remoteLoading)
                if (state.remoteCheckedAt > 0) SmallMeta("检查于 ${Formatters.timestamp(state.remoteCheckedAt)}", modifier = Modifier.weight(1f))
            }
            if (state.remoteMessage.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                SmallMeta(state.remoteMessage)
            }
        }

        item { StatsCard(state.statsEnabled, onAskEnable = { statsPrompt = true }, onDisable = onDisableStats) }

        item { AuditCard(state.audit) }

        item { DataCard(onAskClear = { clearPrompt = true }) }

        item {
            GksCard {
                NexioText("关于", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                NexioText("广科师教务 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）", color = NexioTheme.colorScheme.onSurfaceSecondary, style = NexioTheme.textStyles.body2)
                Spacer(Modifier.height(8.dp))
                NexioText(
                    "这是非官方学习项目，与广西科技师范学院及教务系统服务商无隶属关系。业务数据只存本机；线上服务只承载运营公告、App 更新和默认关闭的匿名统计。",
                    color = NexioTheme.colorScheme.onSurfaceSecondary,
                    style = NexioTheme.textStyles.footnote1,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(8.dp))
                SmallMeta("界面基于 NexioUI 0.2.4（Apache-2.0）。")
            }
        }
    }

    OverlayDialog(
        show = statsPrompt,
        title = "开启匿名统计？",
        summary = "默认关闭。开启后只发送 App 版本、Android API、应用打开/公告展开/更新检查的计数，以及用本机随机秘密计算的每日 HMAC 令牌；不发送学号、姓名、Cookie、课表、成绩、定位、设备硬件标识或任何教务内容。令牌不可跨日关联，服务端 48 小时内清除明细，只留日聚合。",
        onDismissRequest = { statsPrompt = false },
        content = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("暂不开启", onClick = { statsPrompt = false }, modifier = Modifier.weight(1f))
                PrimaryButton("同意并开启", onClick = {
                    statsPrompt = false
                    onEnableStats()
                }, modifier = Modifier.weight(1f))
            }
        },
    )

    OverlayDialog(
        show = clearPrompt,
        title = "清除全部本机数据？",
        summary = "将删除教务会话密文、课表/成绩/考试/学籍/公告/周历快照、授权记录、公告缓存和待发送统计计数，并关闭匿名统计。操作不可恢复；不会删除学校服务器上的任何数据。",
        onDismissRequest = { clearPrompt = false },
        content = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("取消", onClick = { clearPrompt = false }, modifier = Modifier.weight(1f))
                PrimaryButton("确认清除", onClick = {
                    clearPrompt = false
                    onClearAll()
                }, modifier = Modifier.weight(1f))
            }
        },
    )
}

@Composable
private fun SessionCard(state: AppUiState, onRequestAction: (String) -> Unit, onLogout: () -> Unit) {
    GksCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                SmallMeta("教务会话", color = NexioTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                NexioText(if (state.sessionPresent) "已连接 · 会话仅加密保存在本机" else "未连接教务", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.title4, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(5.dp))
                SmallMeta("密码不保存；登录信息经本次 HTTPS 提交给学校，过期需重新授权。")
            }
            Spacer(Modifier.width(10.dp))
            Pill(if (state.sessionPresent) "在线会话" else "本地模式", if (state.sessionPresent) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceSecondary)
        }
        Spacer(Modifier.height(12.dp))
        if (state.sessionPresent) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("重新授权登录", onClick = { onRequestAction(JwcActions.OPEN_LOGIN) }, modifier = Modifier.weight(1f))
                SecondaryButton("退出教务会话", onClick = onLogout, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallMeta("退出会话后课表等缓存仍在；如要全部删除请用下方“清除本机数据”。", modifier = Modifier.weight(1f))
            }
        } else {
            PrimaryButton("连接教务（需授权）", onClick = { onRequestAction(JwcActions.OPEN_LOGIN) }, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(8.dp))
        SecondaryButton("到官方教务办理", onClick = { onRequestAction(JwcActions.OPEN_OFFICIAL) }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun AppearanceCard(themeMode: String, materialLevel: String, onSetTheme: (String) -> Unit, onSetMaterial: (String) -> Unit) {
    GksCard {
        NexioText("外观", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        SmallMeta("主题")
        Spacer(Modifier.height(6.dp))
        ChoiceRow(listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色"), selected = themeMode, onSelect = onSetTheme)
        Spacer(Modifier.height(12.dp))
        SmallMeta("Nexio 材质（默认液态）")
        Spacer(Modifier.height(6.dp))
        ChoiceRow(listOf("liquid" to "液态", "soft" to "柔光", "frosted" to "磨砂", "none" to "无材质"), selected = materialLevel, onSelect = onSetMaterial)
        Spacer(Modifier.height(8.dp))
        SmallMeta("液态实时采样壁纸；无材质关闭模糊与折射，适合低性能设备。")
    }
}

@Composable
private fun ChoiceRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        for ((key, label) in options) {
            val active = key == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .continuousSurface(
                        if (active) NexioTheme.colorScheme.primary
                        else if (NexioMaterial.isNone()) NexioTheme.colorScheme.secondaryVariant
                        else NexioTheme.colorScheme.surfaceContainer.copy(alpha = 0.56f),
                        12.dp,
                    )
                    .clickable(onClickLabel = label, role = Role.RadioButton) { onSelect(key) }
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                NexioText(
                    label,
                    color = if (active) NexioTheme.colorScheme.onPrimary else NexioTheme.colorScheme.onSurfaceSecondary,
                    style = NexioTheme.textStyles.footnote1,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AnnouncementCard(item: RemoteAnnouncement, expanded: Boolean, onClick: () -> Unit) {
    GksCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(
                when (item.level) { "important" -> "重要"; "maintenance" -> "服务"; else -> "公告" },
                if (item.level == "important") NexioTheme.colorScheme.error else NexioTheme.colorScheme.primary,
            )
            if (item.pinned) {
                Spacer(Modifier.width(6.dp))
                Pill("置顶", NexioTheme.colorScheme.onSurfaceSecondary)
            }
            Spacer(Modifier.weight(1f))
            SmallMeta(item.publishedAt.take(10))
        }
        Spacer(Modifier.height(8.dp))
        NexioText(item.title, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(5.dp))
        NexioText(
            item.body.ifBlank { "（无正文）" },
            color = NexioTheme.colorScheme.onSurfaceSecondary,
            style = NexioTheme.textStyles.body2,
            lineHeight = 20.sp,
            maxLines = if (expanded) 30 else 4,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(5.dp))
        SmallMeta(if (expanded) "点击收起" else "点击展开全文", color = NexioTheme.colorScheme.primary)
    }
}

@Composable
private fun StatsCard(enabled: Boolean, onAskEnable: () -> Unit, onDisable: () -> Unit) {
    GksCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                SmallMeta("匿名统计", color = NexioTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                NexioText(if (enabled) "已开启" else "默认关闭", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.title4, fontWeight = FontWeight.SemiBold)
            }
            Pill(if (enabled) "每日低流量" else "不发送", if (enabled) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceSecondary)
        }
        Spacer(Modifier.height(6.dp))
        SmallMeta("不包含任何学号、账号、Cookie、课表、成绩、定位或硬件标识；只用于了解版本分布与基本使用情况。关闭会清空尚未发送的计数。")
        Spacer(Modifier.height(10.dp))
        if (enabled) {
            SecondaryButton("关闭匿名统计", onClick = onDisable)
        } else {
            SecondaryButton("查看将发送的内容并开启…", onClick = onAskEnable)
        }
    }
}

@Composable
private fun AuditCard(audit: List<AuditEntry>) {
    GksCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                NexioText("授权与操作记录", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                SmallMeta("仅本机加密保存，不记录密码、Cookie、成绩或响应正文。保留最近 120 条。")
            }
            if (audit.isNotEmpty()) Pill("最近 ${minOf(audit.size, 8)} 条", NexioTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(10.dp))
        if (audit.isEmpty()) {
            SmallMeta("还没有记录。每次允许或拒绝教务操作后，这里会出现对应条目。")
        } else {
            for ((index, entry) in audit.take(8).withIndex()) {
                if (index > 0) {
                    Spacer(Modifier.height(10.dp))
                    SoftDivider()
                    Spacer(Modifier.height(10.dp))
                }
                AuditRow(entry)
            }
        }
    }
}

@Composable
private fun AuditRow(entry: AuditEntry) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NexioText(entry.actionTitle, color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.body2, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            Pill(entry.decision, when (entry.decision) {
                "未允许", "失败" -> NexioTheme.colorScheme.error
                "已允许", "成功", "已完成" -> NexioTheme.colorScheme.primary
                else -> NexioTheme.colorScheme.onSurfaceSecondary
            })
        }
        Spacer(Modifier.height(3.dp))
        SmallMeta(entry.result, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        SmallMeta(Formatters.dateTime(entry.at))
    }
}

@Composable
private fun DataCard(onAskClear: () -> Unit) {
    GksCard {
        NexioText("本机数据", color = NexioTheme.colorScheme.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(5.dp))
        SmallMeta("快照、会话和授权记录均使用 Android Keystore 支持的加密存储。系统云备份与设备迁移已关闭，配置变化时旧密文会失效并回到空状态。")
        Spacer(Modifier.height(10.dp))
        SecondaryButton("清除本机数据…", onClick = onAskClear)
    }
}
