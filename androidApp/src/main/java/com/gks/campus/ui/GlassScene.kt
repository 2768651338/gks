package com.gks.campus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop

/**
 * 页面级玻璃采样源：由 [GlassStage] 或 [MainShell] 的极光壁纸层提供。
 * 没有采样源（如独立预览）时，[GksCard] 会退化为普通表面。
 */
val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

/**
 * 悬浮底栏叠在内容之上时，滚动容器需要追加的底部 contentPadding（底栏槽位实际高度）。
 * 它只让列表末端能滚出底栏，不裁掉滚动视口，页面内容才能从玻璃下方穿过并被底栏采样。
 */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/**
 * 极光流体壁纸：冷蓝、青绿、紫罗兰与暖杏光斑叠在冷白/墨蓝底上，作为全应用液态玻璃的采样背景。
 * 所有控件采样这层壁纸后产生折射、模糊与边缘高光，而不是只给实色卡片换透明度。
 */
@Composable
fun GksAuroraBackground(modifier: Modifier = Modifier) {
    val dark = NexioTheme.isDark
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.verticalGradient(
                if (dark) listOf(Color(0xFF0A0F1A), Color(0xFF14152B), Color(0xFF0A1620))
                else listOf(Color(0xFFF8FBFF), Color(0xFFEAF3FF), Color(0xFFF5EDFF)),
            ),
        )

        fun orb(cx: Float, cy: Float, r: Float, color: Color, alpha: Float) {
            val center = Offset(w * cx, h * cy)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to color.copy(alpha = alpha),
                        0.48f to color.copy(alpha = alpha * 0.55f),
                        1f to color.copy(alpha = 0f),
                    ),
                    center = center,
                    radius = w * r,
                ),
                radius = w * r,
                center = center,
            )
        }

        if (dark) {
            orb(0.10f, 0.08f, 0.95f, Color(0xFF2857F2), 0.62f)
            orb(0.95f, 0.14f, 0.82f, Color(0xFF0FA7D1), 0.48f)
            orb(0.08f, 0.54f, 0.82f, Color(0xFF8B4DFF), 0.44f)
            orb(0.94f, 0.70f, 0.88f, Color(0xFF00B6A3), 0.36f)
            orb(0.46f, 0.98f, 0.78f, Color(0xFFF07A45), 0.34f)
        } else {
            orb(0.04f, 0.05f, 0.86f, Color(0xFF8EC1FF), 0.95f)
            orb(0.98f, 0.12f, 0.78f, Color(0xFFC7B4FF), 0.78f)
            orb(0.02f, 0.56f, 0.80f, Color(0xFFFFC9B2), 0.86f)
            orb(0.96f, 0.72f, 0.88f, Color(0xFFA7E9F6), 0.82f)
            orb(0.46f, 1.00f, 0.78f, Color(0xFFFFE2A6), 0.82f)
        }

        val ringColor = if (dark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.42f)
        drawCircle(ringColor, radius = w * 0.44f, center = Offset(w * 0.88f, h * 0.20f), style = Stroke(width = 1.4.dp.toPx()))
        drawCircle(ringColor.copy(alpha = ringColor.alpha * 0.6f), radius = w * 0.60f, center = Offset(w * 0.04f, h * 0.76f), style = Stroke(width = 1.dp.toPx()))
        drawCircle(ringColor.copy(alpha = ringColor.alpha * 0.7f), radius = w * 0.30f, center = Offset(w * 0.68f, h * 0.90f), style = Stroke(width = 1.1.dp.toPx()))

        val speck = if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.55f)
        drawCircle(speck, radius = 3.5.dp.toPx(), center = Offset(w * 0.78f, h * 0.065f))
        drawCircle(speck.copy(alpha = speck.alpha * 0.7f), radius = 2.3.dp.toPx(), center = Offset(w * 0.16f, h * 0.30f))
        drawCircle(speck.copy(alpha = speck.alpha * 0.6f), radius = 4.2.dp.toPx(), center = Offset(w * 0.86f, h * 0.52f))
        drawCircle(speck.copy(alpha = speck.alpha * 0.7f), radius = 2.dp.toPx(), center = Offset(w * 0.30f, h * 0.84f))
    }
}

/**
 * 全屏极光场景：壁纸先录进独立的玻璃采样层，再把采样源下发给页面内的液态玻璃卡片。
 * 页面内容不进入采样层，避免玻璃卡片采样到上一帧的自己而产生自反馈。
 */
@Composable
fun GlassStage(content: @Composable () -> Unit) {
    val backdrop = rememberLayerBackdrop()
    Box(
        modifier = Modifier.fillMaxSize().background(NexioTheme.colorScheme.background),
    ) {
        Box(modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            GksAuroraBackground()
        }
        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
            content()
        }
    }
}
