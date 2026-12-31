package com.gks.campus.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gks.campus.AppUiState
import com.gks.campus.academic.JwcActions
import com.gks.campus.ui.components.GksCard
import com.gks.campus.ui.components.Pill
import com.gks.campus.ui.components.PrimaryButton
import com.gks.campus.ui.components.SecondaryButton
import com.gks.campus.ui.components.SmallMeta
import com.haooz.nexioui.nativetextfield.NativeTextField
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousSurface

@Composable
fun LoginScreen(
    state: AppUiState,
    onRequestLogin: (String, String) -> Unit,
    onCancel: () -> Unit,
) {
    val c = NexioTheme.colorScheme
    val busy = state.busyActionId == JwcActions.OPEN_LOGIN
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf("") }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    // Clear password only after leaving the login screen or after login completes; never
    // clear a focused NativeTextField in the same frame that opens a glass OverlayDialog.
    LaunchedEffect(state.sessionPresent) {
        if (state.sessionPresent) {
            password = ""
        }
    }

    BackHandler(enabled = !busy) { onCancel() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .continuousSurface(c.secondaryContainer, 12.dp)
                    .clickable(enabled = !busy, onClickLabel = "取消登录", role = Role.Button, onClick = onCancel)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                NexioText("取消", color = c.onSecondaryVariant, style = NexioTheme.textStyles.body2, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.weight(1f))
            Pill("本地直连 · HTTPS", c.primary)
        }
        Spacer(Modifier.height(26.dp))
        SmallMeta("连接教务", color = c.primary)
        Spacer(Modifier.height(4.dp))
        NexioText("先授权，再登录", color = c.onBackground, style = NexioTheme.textStyles.title1, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        NexioText(
            "学号与密码只在本机内存中用于本次登录请求，由 App 通过 HTTPS 直接提交给学校官方教务接口；不写入本机存储、日志或自有服务器，登录失败不会自动重试。",
            color = c.onSurfaceSecondary,
            style = NexioTheme.textStyles.body2,
            lineHeight = 22.sp,
        )
        Spacer(Modifier.height(20.dp))
        GksCard(modifier = Modifier.fillMaxWidth()) {
            SmallMeta("学号", color = c.onSurfaceVariantSummary)
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .continuousSurface(c.onSurfaceContainer.copy(alpha = 0.055f), 16.dp)
                    .padding(horizontal = 14.dp, vertical = 2.dp),
            ) {
                NativeTextField(
                    value = account,
                    onValueChange = { account = it.filter { ch -> !ch.isWhitespace() }.take(32) },
                    modifier = Modifier.fillMaxWidth(),
                    hint = "请输入教务学号",
                    singleLine = true,
                    enabled = !busy,
                    maxLength = 32,
                    textStyle = NexioTheme.textStyles.body1.copy(color = c.onSurfaceContainer),
                )
            }
            Spacer(Modifier.height(18.dp))
            SmallMeta("密码", color = c.onSurfaceVariantSummary)
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .continuousSurface(c.onSurfaceContainer.copy(alpha = 0.055f), 16.dp)
                    .padding(horizontal = 14.dp, vertical = 2.dp),
            ) {
                NativeTextField(
                    value = password,
                    onValueChange = { password = it.take(128) },
                    modifier = Modifier.fillMaxWidth(),
                    hint = "请输入教务密码",
                    singleLine = true,
                    enabled = !busy,
                    maxLength = 128,
                    password = true,
                    textStyle = NexioTheme.textStyles.body1.copy(color = c.onSurfaceContainer),
                )
            }
            Spacer(Modifier.height(8.dp))
            SmallMeta("密码框关闭页面或提交授权后即清空；若在授权弹窗中取消，需要重新输入。", maxLines = 3)
        }
        if (localError.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            NexioText(localError, color = c.error, style = NexioTheme.textStyles.footnote1)
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = if (busy) "正在向学校登录…" else "授权并登录",
            onClick = {
                localError = when {
                    account.isBlank() -> "请输入学号"
                    password.isEmpty() -> "请输入密码"
                    else -> ""
                }
                if (localError.isBlank()) {
                    val submittedPassword = password
                    focusManager.clearFocus(force = true)
                    onRequestLogin(account.trim(), submittedPassword)
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        SecondaryButton(
            text = "了解后再决定",
            onClick = onCancel,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        SmallMeta(
            "点击“授权并登录”只弹出授权提案，尚未联网。你点“允许本次”后才会发出登录请求；本应用不保存密码，也不绕过验证码、学校风控或登录限制。",
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3,
        )
        Spacer(Modifier.height(20.dp))
    }
}
