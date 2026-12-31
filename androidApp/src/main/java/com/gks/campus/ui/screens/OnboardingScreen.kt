package com.gks.campus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gks.campus.ui.components.BrandMark
import com.gks.campus.ui.components.GksCard
import com.gks.campus.ui.components.Pill
import com.gks.campus.ui.components.PrimaryButton
import com.gks.campus.ui.components.SmallMeta
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousSurface

@Composable
fun OnboardingScreen(onStart: () -> Unit) {
    val c = NexioTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark(44)
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                NexioText("广科师教务", color = c.onBackground, style = NexioTheme.textStyles.title3, fontWeight = FontWeight.Bold)
                NexioText("原生教务 · 本地优先", color = c.onSurfaceVariantSummary, style = NexioTheme.textStyles.footnote2)
            }
            Pill("非官方", c.primary)
        }
        Spacer(Modifier.height(40.dp))
        Box(
            modifier = Modifier
                .size(58.dp)
                .continuousSurface(c.primaryContainer, 19.dp),
            contentAlignment = Alignment.Center,
        ) {
            NexioText("G", color = c.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(18.dp))
        NexioText(
            "把教务信息\n放回自己的手机",
            color = c.onBackground,
            style = NexioTheme.textStyles.title1,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 42.sp,
        )
        Spacer(Modifier.height(12.dp))
        NexioText(
            "课表、成绩、考试与学籍，从学校教务系统按需读取，在本机解析并加密保存。没有多余账号，没有后台自动同步。",
            color = c.onSurfaceSecondary,
            style = NexioTheme.textStyles.body1,
            lineHeight = 25.sp,
        )
        Spacer(Modifier.height(26.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrincipleCard("01", "先问再访问", "每次打开登录页或读取教务数据前，都会先展示访问的教务地址、请求方式与数据范围；只有你点“允许本次”才会联网。")
            PrincipleCard("02", "数据留在本机", "只读结果在这里解析并加密保存，断网可看。密码不保存在应用里，写操作只在官方页面由你本人完成。")
            PrincipleCard("03", "只有低耗服务走网络", "自有服务器只承载运营公告、App 更新与默认关闭的匿名统计；它不接收任何教务账号或业务数据。")
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton("了解并开始使用", onClick = onStart, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        SmallMeta(
            "非官方学习项目，与广西科技师范学院及教务系统服务商无隶属关系。使用前请阅读“我的 → 关于”中的说明。",
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PrincipleCard(number: String, title: String, body: String) {
    val c = NexioTheme.colorScheme
    GksCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .continuousSurface(c.tertiaryContainer, 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                NexioText(number, color = c.onTertiaryContainer, style = NexioTheme.textStyles.footnote1.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                NexioText(title, color = c.onSurfaceContainer, style = NexioTheme.textStyles.headline2, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                NexioText(body, color = c.onSurfaceSecondary, style = NexioTheme.textStyles.body2, lineHeight = 21.sp)
            }
        }
    }
}
