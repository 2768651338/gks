package com.gks.campus.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gks.campus.ui.LocalGlassBackdrop
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.ThemeFill
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousSurface

@Composable
fun BrandMark(size: Int = 38) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .continuousBackground(NexioTheme.colorScheme.primary, (size * 0.34f).dp),
        contentAlignment = Alignment.Center,
    ) {
        NexioText(
            text = "G",
            color = NexioTheme.colorScheme.onPrimary,
            fontSize = (size * 0.52f).sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun GksCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NexioTheme.colorScheme
    val dark = NexioTheme.isDark
    val backdrop = LocalGlassBackdrop.current
    val level = NexioMaterial.level
    val glassActive = backdrop != null && NexioMaterial.glassEffectsEnabled()
    val radius = 26.dp
    val shapeBlock: () -> Shape = remember(radius) { { ContinuousRoundedRectangle(radius) } }
    val blurDp = NexioMaterial.glassPanelBlurDp()
    val glassStyle = remember(dark, level, glassActive) {
        NexioMaterial.chromeGlassStyle(
            base = NexioGlassStyle.copy(cornerRadius = radius),
            isDark = dark,
            fill = ThemeFill,
            tone = BrightTone,
        )
    }
    val glassEffects: GlassEffectScope.() -> Unit = remember(blurDp, glassActive, glassStyle) {
        {
            if (glassActive) {
                blur(blurDp.dp.toPx())
                runtimeShaderEffect(
                    key = GKS_CARD_GLASS_KEY,
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(
                        style = glassStyle,
                        width = size.width,
                        height = size.height,
                        radiusPx = radius.toPx(),
                    )
                }
            }
        }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "glassCardPressScale",
    )
    val surfaceModifier = if (glassActive) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = shapeBlock,
            effects = glassEffects,
            shadow = { null },
        )
    } else {
        Modifier.continuousSurface(
            colors.surfaceContainer.copy(alpha = if (NexioMaterial.isNone()) 1f else 0.84f),
            radius,
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(surfaceModifier)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(18.dp),
        propagateMinConstraints = true,
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            NexioText(
                text = title,
                color = NexioTheme.colorScheme.onBackground,
                style = NexioTheme.textStyles.title4,
                fontWeight = FontWeight.SemiBold,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                NexioText(
                    text = subtitle,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    style = NexioTheme.textStyles.footnote1,
                )
            }
        }
        if (action != null && onAction != null) {
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .continuousSurface(NexioTheme.colorScheme.primary.copy(alpha = 0.14f), 14.dp)
                    .clickable(onClickLabel = action, role = Role.Button, onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                NexioText(
                    text = action,
                    color = NexioTheme.colorScheme.primary,
                    style = NexioTheme.textStyles.footnote1,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        cornerRadius = 24.dp,
        colors = ButtonDefaults.buttonColorsPrimary(),
        insideMargin = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
    ) {
        NexioText(
            text = text,
            style = NexioTheme.textStyles.button,
            color = if (enabled) NexioTheme.colorScheme.onPrimary else NexioTheme.colorScheme.disabledOnPrimaryButton,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        cornerRadius = 24.dp,
        colors = ButtonDefaults.buttonColors(),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        NexioText(
            text = text,
            style = NexioTheme.textStyles.body2,
            color = if (enabled) NexioTheme.colorScheme.onSecondaryVariant else NexioTheme.colorScheme.disabledOnSecondaryVariant,
            fontWeight = FontWeight.Medium,
        )
    }
}

private const val GKS_CARD_GLASS_KEY = "GksGlassCard_R26"

@Composable
fun Pill(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.continuousSurface(tint.copy(alpha = 0.14f), 10.dp)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        NexioText(
            text = text,
            color = tint,
            style = NexioTheme.textStyles.footnote2,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun SmallMeta(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = NexioTheme.colorScheme.onSurfaceVariantSummary,
    maxLines: Int = 2,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    NexioText(
        text = text,
        modifier = modifier,
        color = color,
        style = NexioTheme.textStyles.footnote1,
        maxLines = maxLines,
        overflow = overflow,
    )
}

@Composable
fun EmptyBlock(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    GksCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier.size(38.dp).continuousSurface(NexioTheme.colorScheme.secondaryContainer, 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                NexioText(
                    text = "·",
                    color = NexioTheme.colorScheme.primary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            NexioText(
                text = title,
                color = NexioTheme.colorScheme.onSurfaceContainer,
                style = NexioTheme.textStyles.headline2,
                fontWeight = FontWeight.SemiBold,
            )
            NexioText(
                text = body,
                color = NexioTheme.colorScheme.onSurfaceSecondary,
                style = NexioTheme.textStyles.body2,
                lineHeight = 20.sp,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(2.dp))
                SecondaryButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun DataStamp(fetchedAt: Long, prefix: String = "最后授权更新") {
    val fmt = com.gks.campus.core.Formatters
    SmallMeta(
        text = if (fetchedAt > 0) "$prefix ${fmt.timestamp(fetchedAt)} · ${fmt.durationSince(fetchedAt)}" else "$prefix -- · 尚无本机缓存",
        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
    )
}

@Composable
fun SoftDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(NexioTheme.colorScheme.dividerLine),
    )
}
