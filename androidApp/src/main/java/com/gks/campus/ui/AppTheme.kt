package com.gks.campus.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.nexioui.theme.NexioDarkColorScheme
import com.haooz.nexioui.theme.NexioLightColorScheme
import com.haooz.nexioui.theme.NexioTheme

/**
 * HyperOS / COUI 风格的冷调语义色板：清透蓝作主色，中性面为冷白与墨蓝，
 * 与极光壁纸、NexioUI 液态玻璃填充共同形成通透的光学层次。
 */
private val LightColors = NexioLightColorScheme.copy(
    primary = Color(0xFF1D6BF3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9FF),
    onPrimaryContainer = Color(0xFF082F66),
    background = Color(0xFFEEF3FB),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFF2F6FC),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF6B7A90),
    outline = Color(0xFFC8D5E6),
    dividerLine = Color(0x1A1B2632),
    secondary = Color(0xFFE8F0FA),
    onSecondary = Color(0xFF111827),
    onSecondaryVariant = Color(0xFF24364D),
    secondaryVariant = Color(0xFFE4ECF7),
    secondaryContainer = Color(0xFFE7EEF8),
    onSecondaryContainer = Color(0xFF5E7188),
    tertiaryContainer = Color(0xFFE3F2FF),
    onTertiaryContainer = Color(0xFF0D5BA8),
    onSurfaceSecondary = Color(0xFF43546A),
    onSurfaceVariantSummary = Color(0xFF68788D),
    onSurfaceVariantActions = Color(0xFF8A99AD),
    surfaceContainer = Color(0xFFFFFFFF),
    onSurfaceContainer = Color(0xFF172033),
    onSurfaceContainerHigh = Color(0xFF7B8BA1),
    onSurfaceContainerHighest = Color(0xFF172033),
    surfaceContainerHigh = Color(0xFFEAF0F9),
    surfaceContainerHighest = Color(0xFFDDE7F5),
    error = Color(0xFFD03050),
    disabledSecondaryVariant = Color(0xFFE1E8F2),
    disabledSecondary = Color(0xFFE1E8F2),
    disabledOnSecondaryVariant = Color(0xFFA6B4C8),
    disabledOnPrimaryButton = Color(0xFFDCE9FF),
    sliderBackground = Color(0x14000000),
    sliderKeyPoint = Color(0x4D1D6BF3),
    sliderKeyPointForeground = Color(0xFFAFCBFF),
)

private val DarkColors = NexioDarkColorScheme.copy(
    primary = Color(0xFF7AB4FF),
    onPrimary = Color(0xFF062A5E),
    primaryContainer = Color(0xFF1B3E72),
    onPrimaryContainer = Color(0xFFD9E9FF),
    background = Color(0xFF0C111A),
    onBackground = Color(0xFFEAF1FB),
    surface = Color(0xFF0C111A),
    onSurface = Color(0xFFEAF1FB),
    surfaceVariant = Color(0xFF121B29),
    onSurfaceVariant = Color(0xFF91A4BD),
    outline = Color(0xFF2B3A50),
    dividerLine = Color(0x22FFFFFF),
    secondary = Color(0xFF1A2638),
    onSecondary = Color(0xFFEAF1FB),
    onSecondaryVariant = Color(0xFFD8E3F3),
    secondaryVariant = Color(0xFF1C293C),
    secondaryContainer = Color(0xFF1D2A3E),
    onSecondaryContainer = Color(0xFFA7B8CE),
    tertiaryContainer = Color(0xFF143B52),
    onTertiaryContainer = Color(0xFFA8E1FF),
    onSurfaceSecondary = Color(0xFFC8D5E7),
    onSurfaceVariantSummary = Color(0xFF9FB0C6),
    onSurfaceVariantActions = Color(0xFF8496AF),
    surfaceContainer = Color(0xFF141D2C),
    onSurfaceContainer = Color(0xFFECF3FD),
    onSurfaceContainerHigh = Color(0xFF8FA3BC),
    onSurfaceContainerHighest = Color(0xFFECF3FD),
    surfaceContainerHigh = Color(0xFF1B2739),
    surfaceContainerHighest = Color(0xFF24324A),
    error = Color(0xFFFF8A8A),
    disabledSecondaryVariant = Color(0xFF1A2638),
    disabledSecondary = Color(0xFF1A2638),
    disabledOnSecondaryVariant = Color(0xFF63768E),
    disabledOnPrimaryButton = Color(0xFF4B6488),
    sliderBackground = Color(0x26FFFFFF),
    sliderKeyPoint = Color(0x667AB4FF),
    sliderKeyPointForeground = Color(0xFF234B7E),
)

@Composable
fun GksTheme(
    dark: Boolean,
    materialLevel: String,
    content: @Composable () -> Unit,
) {
    NexioMaterial.level = when (materialLevel) {
        "soft" -> NexioMaterialLevel.Soft
        "frosted" -> NexioMaterialLevel.Frosted
        "none" -> NexioMaterialLevel.None
        else -> NexioMaterialLevel.Liquid
    }
    NexioTheme(
        isDark = dark,
        colorScheme = if (dark) DarkColors else LightColors,
    ) {
        content()
    }
}
