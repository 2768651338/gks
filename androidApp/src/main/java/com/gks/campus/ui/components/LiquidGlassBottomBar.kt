package com.gks.campus.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.haooz.nexioui.dropdown.GlassDragPressScale
import com.haooz.nexioui.interaction.DampedDragAnimation
import com.haooz.nexioui.interaction.InteractiveHighlight
import com.haooz.nexioui.interaction.ProvideGlassPressLight
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberCombinedBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.backdrop.shadow.Shadow
import com.haooz.softglass.glass.BarFill
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlassLive
import com.haooz.softglass.platform.isRenderEffectSupported
import com.haooz.softglass.platform.isSoftGlassShaderAvailable
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.G2CapsuleField
import com.haooz.softglass.shape.G2CapsuleGeometry
import com.haooz.softglass.shape.G2SdfCommon
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * 液态玻璃胶囊底栏：可见栏与选中滑块各录制一次背景，长按或拖动时滑块放大并做透镜位移与 R/G/B 色散。
 * [selectedTabIndex] 返回 null 时代表焦点在栏外的独立按钮上，选中滑块暂时收起，页面与底栏仍保持可交互。
 */
@Composable
fun LiquidGlassBottomBar(
    selectedTabIndex: () -> Int?,
    onTabSelected: (Int) -> Unit,
    backdrop: GlassBackdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    barHeight: Dp = 56.dp,
    sliderHeight: Dp = 48.dp,
    content: @Composable RowScope.() -> Unit,
) {
    if (tabsCount <= 0) return
    val dark = NexioTheme.isDark
    val isLightTheme = !dark
    val liveGlassSupported = remember { isRenderEffectSupported() && isSoftGlassShaderAvailable() }
    val glassEffectsOn = liveGlassSupported && NexioMaterial.glassEffectsEnabled()
    val containerColor = when {
        !liveGlassSupported -> if (isLightTheme) Color(0xFFF2F6FC) else Color(0xFF141D2C)
        isLightTheme -> Color(0xFFFAFAFA).copy(alpha = 0.4f)
        else -> Color(0xFF121212).copy(alpha = 0.4f)
    }
    val tabsBackdrop = rememberLayerBackdrop()
    val sliderBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
    val shape: () -> Shape = remember { { ContinuousCapsule() } }

    val glassBlur = NexioMaterial.glassBlurDp()
    val barGlassStyle = NexioMaterial.chromeGlassStyle(
        base = NexioGlassStyle,
        isDark = dark,
        fill = BarFill,
        tone = BrightLargeTone,
    )
    val barEffects: GlassEffectScope.() -> Unit =
        remember(glassBlur, glassEffectsOn, barGlassStyle) {
            {
                if (glassEffectsOn) {
                    blur(glassBlur.dp.toPx())
                    runtimeShaderEffect(
                        // 可见栏与录制副本尺寸不同，key 带尺寸，避免两边的 uniform 互相覆盖。
                        key = "${LIQUID_BAR_GLASS_KEY}_${size.width.toInt()}x${size.height.toInt()}_p${padding.toInt()}",
                        shaderString = SOFT_GLASS_LIVE_SHADER,
                        uniformShaderName = "content",
                    ) {
                        applySoftGlassLive(
                            style = barGlassStyle,
                            panelWidth = size.width,
                            panelHeight = size.height,
                            padding = padding,
                        )
                    }
                }
            }
        }
    val surface: DrawScope.() -> Unit = remember(containerColor) { { drawRect(containerColor) } }
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val densityScale = density.density
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }
        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val maxTabIndex = (tabsCount - 1).coerceAtLeast(0)
        val latestSelectedIndex by rememberUpdatedState(selectedTabIndex)
        val latestOnTabSelected by rememberUpdatedState(onTabSelected)
        val initialSelected = latestSelectedIndex()?.coerceIn(0, maxTabIndex)
        var currentIndex by remember(tabsCount) {
            mutableIntStateOf(initialSelected ?: 0)
        }
        var sliderVisible by remember(tabsCount) { mutableStateOf(initialSelected != null) }
        val sliderAlpha = remember { Animatable(if (initialSelected != null) 1f else 0f) }
        val dampedDragAnimation = remember(animationScope, tabsCount) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = (initialSelected ?: 0).toFloat(),
                valueRange = 0f..maxTabIndex.toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    if (latestSelectedIndex() != null) {
                        val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, maxTabIndex)
                        currentIndex = targetIndex
                        animateToValue(targetIndex.toFloat())
                    }
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, maxTabIndex.toFloat()),
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                },
            )
        }
        LaunchedEffect(tabsCount) {
            snapshotFlow { latestSelectedIndex() }.collectLatest { index ->
                if (index == null) {
                    sliderVisible = false
                } else {
                    sliderVisible = true
                    currentIndex = index.coerceIn(0, maxTabIndex)
                }
            }
        }
        LaunchedEffect(sliderVisible) {
            if (sliderVisible) {
                sliderAlpha.animateTo(1f, tween(180))
            } else {
                sliderAlpha.animateTo(0f, tween(140))
                dampedDragAnimation.release()
                offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
            }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    if (latestSelectedIndex() != null) latestOnTabSelected(index)
                }
        }
        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) {
                            (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        } else {
                            size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        },
                        size.height / 2f,
                    )
                },
                isDark = { dark },
                useGlassLight = { glassEffectsOn },
            )
        }

        val recordKey = remember(currentIndex, isLightTheme, glassBlur, glassEffectsOn) {
            listOf(currentIndex, isLightTheme, glassBlur, glassEffectsOn)
        }
        // 页面内容现在会从玻璃下方滚过：采样源内容版本变化时，底栏录制副本和选中滑块也必须同步重录，静止时保持不重录。
        val recordProbe = remember { FloatArray(5) }
        val mustRecord: () -> Boolean = {
            val p = recordProbe
            val value = dampedDragAnimation.value
            val press = dampedDragAnimation.pressProgress
            val highlight = interactiveHighlight.pressProgress
            val offset = panelOffset
            val sourceVersion = backdrop.contentVersion
            val changed = value != p[0] || press != p[1] || highlight != p[2] || offset != p[3] || sourceVersion != p[4].toInt()
            p[0] = value
            p[1] = press
            p[2] = highlight
            p[3] = offset
            p[4] = sourceVersion.toFloat()
            changed
        }

        // 录制副本必须真实绘制，玻璃才会采到本栏的图标与选中块；只内缩玻璃轮廓，图标几何保持原尺寸。
        Box(
            Modifier
                .clearAndSetSemantics {}
                .graphicsLayer { translationX = panelOffset }
                .layerBackdrop(tabsBackdrop, recordKey, mustRecord)
                .height(barHeight)
                .fillMaxWidth(),
        ) {
            ProvideGlassPressLight(interactiveHighlight) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = CAPTURE_GLASS_INSET_X,
                            vertical = CAPTURE_GLASS_INSET_Y,
                        )
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = shape,
                            effects = barEffects,
                            onDrawSurface = if (glassEffectsOn) null else surface,
                        )
                        .then(interactiveHighlight.modifier),
                )
            }
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(
                    LocalLiquidBottomTabScale provides {
                        lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
                    },
                ) {
                    content()
                }
            }
        }

        ProvideGlassPressLight(interactiveHighlight) {
            Row(
                Modifier
                    .graphicsLayer { translationX = panelOffset }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = shape,
                        effects = barEffects,
                        shadow = null,
                        layerBlock = {
                            val progress = dampedDragAnimation.pressProgress
                            val scale = 1f + GlassDragPressScale * progress
                            scaleX = scale
                            scaleY = scale
                        },
                        onDrawSurface = if (glassEffectsOn) null else surface,
                        melt = glassEffectsOn,
                    )
                    .then(interactiveHighlight.modifier)
                    .height(barHeight)
                    .fillMaxWidth()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }

        val sliderEffects: GlassEffectScope.() -> Unit = remember(glassEffectsOn, densityScale) {
            {
                if (glassEffectsOn) {
                    val progress = dampedDragAnimation.pressProgress
                    liquidLens(
                        key = LIQUID_SLIDER_LENS_KEY,
                        heightPx = 10f * densityScale * progress,
                        amountPx = 14f * densityScale * progress,
                        dispersion = progress,
                    )
                }
            }
        }
        val sliderModifier = Modifier
            .padding(horizontal = 4.dp)
            .graphicsLayer {
                alpha = sliderAlpha.value
                translationX = if (isLtr) {
                    dampedDragAnimation.value * tabWidth + panelOffset
                } else {
                    size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                }
            }
            .then(
                if (sliderVisible) {
                    Modifier.then(interactiveHighlight.gestureModifier).then(dampedDragAnimation.modifier)
                } else {
                    Modifier
                },
            )
            .drawBackdrop(
                backdrop = sliderBackdrop,
                shape = shape,
                effects = sliderEffects,
                shadow = {
                    val progress = dampedDragAnimation.pressProgress
                    if (progress > 0.001f) {
                        Shadow(
                            radius = 24.dp,
                            offset = androidx.compose.ui.unit.DpOffset.Zero,
                            color = Color.Black.copy(alpha = 0.1f),
                            alpha = progress,
                        )
                    } else {
                        null
                    }
                },
                layerBlock = {
                    scaleX = dampedDragAnimation.scaleX
                    scaleY = dampedDragAnimation.scaleY
                    val velocity = dampedDragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                },
                onDrawSurface = {
                    val progress = dampedDragAnimation.pressProgress
                    drawRect(
                        if (isLightTheme) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.1f),
                        alpha = 1f - progress,
                    )
                    drawRect(Color.Black.copy(alpha = 0.03f * progress))
                },
            )
            .sliderBorder(
                width = 1.2.dp,
                color = if (isLightTheme) Color.White else Color.Gray,
                progress = { dampedDragAnimation.pressProgress },
                shape = ContinuousCapsule(),
            )
            .height(sliderHeight)
            .fillMaxWidth(1f / tabsCount)
        Box(sliderModifier)
    }
}

internal val LocalLiquidBottomTabScale = staticCompositionLocalOf { { 1f } }

@Composable
fun RowScope.LiquidGlassBottomTab(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scale = LocalLiquidBottomTabScale.current
    Column(
        modifier
            .clip(ContinuousCapsule())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val current = scale()
                scaleX = current
                scaleY = current
            },
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

private fun Modifier.sliderBorder(
    width: Dp,
    color: Color,
    progress: () -> Float,
    shape: Shape,
): Modifier = drawWithContent {
    drawContent()
    val alpha = 0.5f * progress()
    if (alpha <= 0.001f) return@drawWithContent
    val path = when (val outline = shape.createOutline(size, layoutDirection, this)) {
        is Outline.Generic -> outline.path
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    }
    drawPath(path, color = color, alpha = alpha, style = Stroke(width.toPx()))
}

private const val LIQUID_BAR_GLASS_KEY = "GksLiquidBottomBarGlass"
private const val LIQUID_SLIDER_LENS_KEY = "GksLiquidBottomBarSliderLens"

private val CAPTURE_GLASS_INSET_X = 2.5.dp
private val CAPTURE_GLASS_INSET_Y = 2.5.dp

private object LensCapCache {
    private const val MAX_ENTRIES = 4
    private val widths = FloatArray(MAX_ENTRIES)
    private val heights = FloatArray(MAX_ENTRIES)
    private val values = arrayOfNulls<G2CapsuleGeometry>(MAX_ENTRIES)
    private var count = 0
    private var cursor = 0
    private var hint = -1

    fun of(width: Float, height: Float): G2CapsuleGeometry {
        val last = hint
        if (last >= 0 && widths[last] == width && heights[last] == height) {
            return values[last]!!
        }
        for (i in 0 until count) {
            if (widths[i] == width && heights[i] == height) {
                hint = i
                return values[i]!!
            }
        }
        val geometry = G2CapsuleField.of(width, height)
        val slot = if (count < MAX_ENTRIES) count++ else (cursor++ % MAX_ENTRIES)
        widths[slot] = width
        heights[slot] = height
        values[slot] = geometry
        hint = slot
        return geometry
    }
}

private fun GlassEffectScope.liquidLens(
    key: String,
    heightPx: Float,
    amountPx: Float,
    dispersion: Float,
) {
    runtimeShaderEffect(
        key = key,
        shaderString = LIQUID_LENS_SHADER,
        uniformShaderName = "content",
    ) {
        val cap = LensCapCache.of(size.width, size.height)
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("uCapEdge", cap.edgeUniform)
        setFloatUniform("uCapR", cap.radiusUniform)
        setFloatUniform("uCapBez", cap.bezierUniform)
        setFloatUniform("uCapA", cap.arcStartUniform)
        setFloatUniform("refractionHeight", heightPx)
        setFloatUniform("refractionAmount", -amountPx)
        setFloatUniform("depthEffect", 1f)
        setFloatUniform("dispersion", dispersion)
    }
}

private val LIQUID_LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float dispersion;
uniform float uCapEdge;
uniform float4 uCapBez;
uniform float2 uCapA;
uniform float uCapR;
""" + G2SdfCommon.HELPERS_GLSL + G2CapsuleField.SDF_GLSL + """
float lensSd(float2 p, float2 halfSize, out float2 nrm) {
    float2 q = float2(halfSize.x - uCapR - abs(p.x), abs(p.y));
    float2 ln;
    float sd = capsuleEndSd(q, ln);
    nrm = float2(p.x < 0.0 ? ln.x : -ln.x, p.y < 0.0 ? -ln.y : ln.y);
    return sd;
}

float circleMap(float x) {
    return 1.0 - sqrt(max(1.0 - x * x, 0.0));
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centered = coord - halfSize;
    float h = max(refractionHeight, 1e-3);

    float2 nrm;
    float sd = lensSd(centered, halfSize, nrm);
    if (-sd >= h) {
        return content.eval(coord);
    }

    float ramp = circleMap(clamp(1.0 + sd / h, 0.0, 1.0));
    float d = ramp * refractionAmount;
    float2 dir = nrm + depthEffect * centered / max(length(centered), 1e-4);
    dir = dir / max(length(dir), 1e-4);
    float2 uv = coord + d * dir;

    if (dispersion <= 0.0) {
        return content.eval(uv);
    }

    float2 spread = d * dir * (dispersion * centered.x * centered.y /
        max(halfSize.x * halfSize.y, 1e-3));
    half4 color = half4(0.0);
    half4 s0 = content.eval(uv + spread);
    color.r += s0.r / 3.5; color.a += s0.a / 7.0;
    half4 s1 = content.eval(uv + spread * (2.0 / 3.0));
    color.r += s1.r / 3.5; color.g += s1.g / 7.0; color.a += s1.a / 7.0;
    half4 s2 = content.eval(uv + spread * (1.0 / 3.0));
    color.r += s2.r / 3.5; color.g += s2.g / 3.5; color.a += s2.a / 7.0;
    half4 s3 = content.eval(uv);
    color.g += s3.g / 3.5; color.a += s3.a / 7.0;
    half4 s4 = content.eval(uv - spread * (1.0 / 3.0));
    color.g += s4.g / 3.5; color.b += s4.b / 3.0; color.a += s4.a / 7.0;
    half4 s5 = content.eval(uv - spread * (2.0 / 3.0));
    color.b += s5.b / 3.0; color.a += s5.a / 7.0;
    half4 s6 = content.eval(uv - spread);
    color.r += s6.r / 7.0; color.b += s6.b / 3.0; color.a += s6.a / 7.0;
    return color;
}
"""
