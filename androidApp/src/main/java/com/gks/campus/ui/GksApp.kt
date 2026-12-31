package com.gks.campus.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.app.Activity
import androidx.core.view.WindowCompat
import com.gks.campus.AppUiState
import com.gks.campus.AppViewModel
import com.gks.campus.academic.JwcActions
import com.gks.campus.academic.OperationProposal
import com.gks.campus.ui.components.GksCard
import com.gks.campus.ui.components.BrandMark
import com.gks.campus.ui.components.LiquidGlassBottomBar
import com.gks.campus.ui.components.LiquidGlassBottomTab
import com.gks.campus.ui.components.Pill
import com.gks.campus.ui.components.PrimaryButton
import com.gks.campus.ui.components.SecondaryButton
import com.gks.campus.ui.components.SmallMeta
import com.gks.campus.ui.screens.AcademicScreen
import com.gks.campus.ui.screens.HomeScreen
import com.gks.campus.ui.screens.LoginScreen
import com.gks.campus.ui.screens.OnboardingScreen
import com.gks.campus.ui.screens.ProfileScreen
import com.gks.campus.ui.screens.TimetableScreen
import com.haooz.nexioui.bottombar.BottomBar
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ContactsBook
import com.haooz.nexioui.icon.extended.Home
import com.haooz.nexioui.icon.extended.ListView
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.backdrop.GlassBackdrop
import kotlinx.coroutines.delay

@Composable
fun GksApp(vm: AppViewModel) {
    val state = vm.ui
    val systemDark = isSystemInDarkTheme()
    val dark = when (state.themeMode) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }
    GksTheme(dark = dark, materialLevel = state.materialLevel) {
        var lastContentTab by remember {
            mutableIntStateOf(state.selectedTab.takeIf { it in 0 until CONTENT_TAB_COUNT } ?: 0)
        }
        LaunchedEffect(state.selectedTab) {
            if (state.selectedTab in 0 until CONTENT_TAB_COUNT) lastContentTab = state.selectedTab
        }
        val context = LocalContext.current
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                (context as? Activity)?.let { activity ->
                    val window = activity.window
                    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
                    WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !dark
                    window.statusBarColor = android.graphics.Color.TRANSPARENT
                    window.navigationBarColor = android.graphics.Color.TRANSPARENT
                }
            }
        }
        Box(modifier = Modifier.fillMaxSize().background(NexioTheme.colorScheme.background)) {
            when {
                !state.onboardingDone -> GlassStage { OnboardingScreen(onStart = vm::completeOnboarding) }
                state.showLogin -> GlassStage {
                    LoginScreen(
                        state = state,
                        onRequestLogin = vm::requestLogin,
                        onCancel = vm::cancelLoginForm,
                    )
                }
                else -> key(dark, state.materialLevel) { MainShell(state, vm, lastContentTab) }
            }

            ConsentDialog(
                proposal = state.proposal,
                onAllow = vm::approveProposal,
                onDeny = vm::denyProposal,
            )

            state.message?.let { text ->
                LaunchedEffect(text) {
                    delay(6500L)
                    if (vm.ui.message == text) vm.dismissMessage()
                }
                Box(
                    modifier = Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, bottom = 104.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Card(
                        onClick = vm::dismissMessage,
                        colors = CardDefaults.defaultColors(
                            color = NexioTheme.colorScheme.primaryContainer,
                            contentColor = NexioTheme.colorScheme.onPrimaryContainer,
                        ),
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        NexioText(text, color = NexioTheme.colorScheme.onPrimaryContainer, style = NexioTheme.textStyles.body2, lineHeight = 20.sp)
                    }
                }
            }

            if (state.busyActionId != null && state.proposal == null) {
                Box(
                    modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 92.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Card(
                        colors = CardDefaults.defaultColors(),
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = NexioTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            NexioText("正在等待教务响应，未自动重试", color = NexioTheme.colorScheme.onSurfaceSecondary, style = NexioTheme.textStyles.footnote1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainShell(state: AppUiState, vm: AppViewModel, lastContentTab: Int) {
    val chromeBackdrop = rememberLayerBackdrop()
    val auroraBackdrop = rememberLayerBackdrop()
    val layoutDirection = LocalLayoutDirection.current
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            GksGlassTopBar(
                backdrop = chromeBackdrop,
                waiting = state.busyActionId != null,
                onOpenSettings = { vm.selectTab(3) },
            )
        },
        bottomBar = {
            GksBottomNavigation(
                selectedTab = state.selectedTab,
                lastContentTab = lastContentTab,
                onSelect = vm::selectTab,
                backdrop = chromeBackdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(chromeBackdrop),
        ) {
            // 独立录制的极光壁纸层：玻璃卡片只采样壁纸，绝不采样自己，避免自反馈糊团。
            Box(modifier = Modifier.fillMaxSize().layerBackdrop(auroraBackdrop)) {
                GksAuroraBackground()
            }
            // 底栏悬浮在内容之上：内容不让出底部，由滚动容器追加 LocalBottomBarInset，滚动时才能从玻璃下方穿过。
            CompositionLocalProvider(
                LocalGlassBackdrop provides auroraBackdrop,
                LocalBottomBarInset provides padding.calculateBottomPadding(),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(
                        start = padding.calculateStartPadding(layoutDirection),
                        top = padding.calculateTopPadding(),
                        end = padding.calculateEndPadding(layoutDirection),
                    ),
                ) {
                    when (state.selectedTab) {
                        0 -> HomeScreen(
                            state = state,
                            onRequestAction = vm::requestAction,
                            onSelectTab = vm::selectTab,
                            onSelectAcademic = vm::selectAcademicSub,
                            onRefreshRemote = { vm.refreshRemote(silent = false) },
                            onDownloadUpdate = vm::downloadUpdate,
                        )
                        1 -> TimetableScreen(state = state, backdrop = auroraBackdrop, onRequestAction = vm::requestAction)
                        2 -> AcademicScreen(
                            state = state,
                            onSelectSub = vm::selectAcademicSub,
                            onRequestAction = vm::requestAction,
                        )
                        else -> ProfileScreen(
                            state = state,
                            onRequestAction = vm::requestAction,
                            onLogout = vm::logoutSession,
                            onClearAll = vm::clearAccountCache,
                            onSetTheme = vm::setThemeMode,
                            onSetMaterial = vm::setMaterialLevel,
                            onEnableStats = vm::confirmEnableStats,
                            onDisableStats = vm::disableStats,
                            onRefreshRemote = { vm.refreshRemote(silent = false) },
                            onDownloadUpdate = vm::downloadUpdate,
                            onAnnouncementViewed = vm::markAnnouncementViewed,
                        )
                    }
                }
            }
        }
    }
}

private const val CONTENT_TAB_COUNT = 3
private const val BOTTOM_TAB_WIDTH_FRACTION = 0.21f
private val BOTTOM_BAR_HEIGHT = 56.dp
private val BOTTOM_BAR_GAP = 10.dp

@Composable
private fun GksBottomNavigation(
    selectedTab: Int,
    lastContentTab: Int,
    onSelect: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    val c = NexioTheme.colorScheme
    val iconTint = c.onSurfaceContainer.copy(alpha = 0.8f)
    val profileSelected = selectedTab == CONTENT_TAB_COUNT
    val profileTint = if (profileSelected) c.primary else iconTint
    val tabItems = remember {
        listOf(
            BottomBarItem(icon = NexioIcons.Home, label = "首页"),
            BottomBarItem(icon = NexioIcons.ListView, label = "课表"),
            BottomBarItem(icon = NexioIcons.ContactsBook, label = "学业"),
        )
    }
    BoxWithConstraints(modifier.height(BOTTOM_BAR_HEIGHT)) {
        val pillWidth = maxWidth * BOTTOM_TAB_WIDTH_FRACTION * CONTENT_TAB_COUNT
        val blockWidth = pillWidth + BOTTOM_BAR_GAP + BOTTOM_BAR_HEIGHT
        val nodeLeft = (maxWidth - blockWidth) / 2

        if (NexioMaterial.isLiquid()) {
            LiquidGlassBottomBar(
                selectedTabIndex = { selectedTab.takeIf { it in 0 until CONTENT_TAB_COUNT } },
                onTabSelected = onSelect,
                backdrop = backdrop,
                tabsCount = CONTENT_TAB_COUNT,
                barHeight = BOTTOM_BAR_HEIGHT,
                sliderHeight = BOTTOM_BAR_HEIGHT - 8.dp,
                modifier = Modifier
                    .offset(x = nodeLeft)
                    .width(pillWidth)
                    .height(BOTTOM_BAR_HEIGHT)
                    .zIndex(1f),
            ) {
                GksBottomTab(
                    icon = NexioIcons.Home,
                    label = "首页",
                    selected = selectedTab == 0,
                    tint = iconTint,
                    onClick = { onSelect(0) },
                )
                GksBottomTab(
                    icon = NexioIcons.ListView,
                    label = "课表",
                    selected = selectedTab == 1,
                    tint = iconTint,
                    onClick = { onSelect(1) },
                )
                GksBottomTab(
                    icon = NexioIcons.ContactsBook,
                    label = "学业",
                    selected = selectedTab == 2,
                    tint = iconTint,
                    onClick = { onSelect(2) },
                )
            }
        } else {
            BottomBar(
                items = tabItems,
                selectedIndex = selectedTab.takeIf { it in 0 until CONTENT_TAB_COUNT } ?: lastContentTab,
                onSelect = onSelect,
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(x = -(BOTTOM_BAR_GAP + BOTTOM_BAR_HEIGHT) / 2)
                    .height(BOTTOM_BAR_HEIGHT),
                height = BOTTOM_BAR_HEIGHT,
            )
        }

        Box(
            modifier = Modifier
                .offset(x = nodeLeft + pillWidth + BOTTOM_BAR_GAP)
                .size(BOTTOM_BAR_HEIGHT),
        ) {
            IconButton(
                onClick = { onSelect(CONTENT_TAB_COUNT) },
                backdrop = backdrop,
                icon = NexioIcons.Settings,
                contentDescription = if (profileSelected) "我的，当前页面" else "我的",
                modifier = Modifier.size(BOTTOM_BAR_HEIGHT),
                iconSize = 28.dp,
                iconTint = profileTint,
                buttonHeight = BOTTOM_BAR_HEIGHT,
            )
            if (profileSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 7.dp)
                        .size(4.dp)
                        .background(c.primary, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun RowScope.GksBottomTab(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    LiquidGlassBottomTab(selected = selected, onClick = onClick) {
        Image(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(tint),
        )
        NexioText(label, color = tint, fontSize = 11.sp)
    }
}

/**
 * HyperOS / COUI 风格浮空顶栏：渐进模糊采样 + 品牌字标 + 玻璃胶囊状态 + NexioUI 液态玻璃图标按钮。
 */
@Composable
private fun GksGlassTopBar(
    backdrop: GlassBackdrop,
    waiting: Boolean,
    onOpenSettings: () -> Unit,
) {
    val c = NexioTheme.colorScheme
    ProgressiveBlurTopBar(
        backdrop = backdrop,
        tintColor = if (NexioTheme.isDark) Color(0xFF0C111A) else Color(0xFFF6FAFF),
        tintIntensity = if (NexioTheme.isDark) 0.46f else 0.36f,
        edgeFadeStart = 0.86f,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(52.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandMark(30)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                NexioText(
                    "广科师教务",
                    color = c.onBackground,
                    style = NexioTheme.textStyles.title4,
                    fontWeight = FontWeight.SemiBold,
                )
                NexioText(
                    "Liquid Glass · 本地优先",
                    color = c.onSurfaceVariantSummary,
                    style = NexioTheme.textStyles.footnote2,
                )
            }
            Pill(if (waiting) "等待教务" else "逐次授权", c.primary)
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = onOpenSettings,
                backdrop = backdrop,
                icon = NexioIcons.Settings,
                contentDescription = "打开我的",
            )
        }
    }
}

@Composable
private fun ConsentDialog(
    proposal: OperationProposal?,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
) {
    var expanded by remember(proposal?.actionId) { mutableStateOf(false) }
    OverlayDialog(
        show = proposal != null,
        title = proposal?.title ?: "",
        summary = proposal?.purpose,
        onDismissRequest = onDeny,
        content = {
            if (proposal != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 330.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmallMeta("目标主机", color = NexioTheme.colorScheme.primary)
                    NexioText(JwcActions.HOST, color = NexioTheme.colorScheme.onBackground, style = NexioTheme.textStyles.body2, fontWeight = FontWeight.SemiBold)
                    for (step in proposal.steps) {
                        Row(verticalAlignment = Alignment.Top) {
                            Pill(step.method, NexioTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                NexioText(step.path, color = NexioTheme.colorScheme.onBackground, style = NexioTheme.textStyles.footnote1, fontWeight = FontWeight.Medium)
                                SmallMeta(step.description, maxLines = 3)
                            }
                        }
                    }
                    SmallMeta("将读取的内容", color = NexioTheme.colorScheme.primary)
                    NexioText(proposal.receives, color = NexioTheme.colorScheme.onSurfaceSecondary, style = NexioTheme.textStyles.footnote1, lineHeight = 19.sp)
                    SmallMeta("本机如何处理", color = NexioTheme.colorScheme.primary)
                    NexioText(proposal.storesLocally, color = NexioTheme.colorScheme.onSurfaceSecondary, style = NexioTheme.textStyles.footnote1, lineHeight = 19.sp)
                    SmallMeta(
                        if (proposal.actionId == JwcActions.OPEN_LOGIN) "这次只执行教务登录并保存加密会话；密码不保存，任何课表、成绩读取都会另行询问。"
                        else if (proposal.actionId == JwcActions.OPEN_OFFICIAL) "打开的是系统浏览器中的官方页面；之后在页面内的点击由你本人发起。"
                        else "这是只读提案，不会修改教务数据；只有你点“允许本次”后才会发出一次已声明范围内的请求，失败不自动重试。",
                        color = NexioTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("不允许", onClick = onDeny, modifier = Modifier.weight(1f))
                    PrimaryButton("允许本次", onClick = onAllow, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(4.dp))
                SmallMeta("不允许不会发出任何教务网络请求。")
            }
        },
    )
}
