package com.piccio.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object PiccioColors {
    // Secondary interactive accent (minimal iOS Blue)
    val IosBlue = Color(0xFF0A84FF)
    val IosBlueLight = Color(0xFF5AA9FA)
    // Minimal iOS Chat-Header soft white for action icons (Audio, Video, Verify, Games, Add)
    val SoftActionIcon = Color(0xFFEBEBF5)
    val SubtleTileBg = Color(0xFF23262E)

    // Kept for legacy compatibility in secondary screens
    val Primary = IosBlue
    val PrimaryDark = Color(0xFF0066CC)
    val PrimaryLight = IosBlueLight
    val BlueTick = Color(0xFF4FC3F7)
    val OnlineDot = Color(0xFF30D158)

    // Minimal iOS Dark OLED Neutrals (Primary Surfaces)
    val DarkBg = Color(0xFF000000)
    val DarkSurface = Color(0xFF111113)
    val DarkCard = Color(0xFF1C1C1E)
    val DarkOutgoingBubble = Color(0xFF0B6B5C)
    val DarkIncomingBubble = Color(0xFF363638)
    val DarkTextPrimary = Color(0xFFFFFFFF)
    val DarkTextSecondary = Color(0xFF8E8E93)
    val Danger = Color(0xFFFF453A)

    // Minimal Liquid Glass tokens (neutral smoked glass, blue only as secondary accent)
    val GlassFill = Color(0xCC161618)
    val GlassFillLight = Color(0x9E222226)
    val GlassDockFill = Color(0xE0161619)
    val GlassActiveNeutralFill = Color(0x26FFFFFF)
    val GlassActiveNeutralBorder = Color(0x3DFFFFFF)
    val GlassActiveBlueFill = Color(0x240A84FF)
    val GlassActiveBlueBorder = Color(0x660A84FF)
    val GlassAvatarNeutral = Color(0xFF26262A)
    val GlassSheenTop = Color(0x22FFFFFF)
    val GlassSheenMid = Color(0x08FFFFFF)
    val GlassSheenBottom = Color(0x10FFFFFF)
}

private val PiccioDarkColors = darkColorScheme(
    primary = PiccioColors.IosBlue,
    onPrimary = Color.White,
    secondary = PiccioColors.IosBlueLight,
    background = PiccioColors.DarkBg,
    onBackground = PiccioColors.DarkTextPrimary,
    surface = PiccioColors.DarkSurface,
    onSurface = PiccioColors.DarkTextPrimary,
    surfaceVariant = PiccioColors.DarkCard,
    onSurfaceVariant = PiccioColors.DarkTextSecondary,
    error = PiccioColors.Danger,
)

@Composable
fun PiccioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PiccioDarkColors,
        content = content,
    )
}

/**
 * Minimal iOS OLED backdrop with an ultra-subtle top graphite/blue luminance sheen (cached once on GPU).
 */
@Composable
fun GlassAmbientBackground(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(PiccioColors.DarkBg)
            .drawWithCache {
                val topSubtleGlow = Brush.radialGradient(
                    colors = listOf(Color(0x0BFFFFFF), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.04f),
                    radius = size.width * 0.80f,
                )
                val bottomSubtleGlow = Brush.radialGradient(
                    colors = listOf(Color(0x09FFFFFF), Color.Transparent),
                    center = Offset(size.width * 0.50f, size.height * 0.96f),
                    radius = size.width * 0.85f,
                )
                onDrawBehind {
                    drawRect(topSubtleGlow)
                    drawRect(bottomSubtleGlow)
                }
            },
    )
}

/**
 * Minimal frosted dark glass surface with hairline specular border.
 */
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(18.dp),
    fillColor: Color = PiccioColors.GlassFill,
    borderWidth: Dp = 0.7.dp,
    borderBrush: Brush = Brush.linearGradient(
        colors = listOf(
            PiccioColors.GlassSheenTop,
            PiccioColors.GlassSheenMid,
            PiccioColors.GlassSheenBottom,
        ),
    ),
): Modifier = this
    .clip(shape)
    .background(fillColor)
    .background(
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.045f),
                Color.Transparent,
            ),
        ),
    )
    .border(borderWidth, borderBrush, shape)

/**
 * Tactile iOS-style spring scale bounce on press for glass buttons and pills.
 */
fun Modifier.bouncyClick(
    pressedScale: Float = 0.93f,
    onClick: () -> Unit,
): Modifier = composed {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "bouncyScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    waitForUpOrCancellation()
                    isPressed = false
                }
            }
        }
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        )
}

@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    size: Dp = 34.dp,
    fillColor: Color = PiccioColors.GlassFillLight,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .bouncyClick(onClick = onClick)
            .glassSurface(shape = CircleShape, fillColor = fillColor),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
