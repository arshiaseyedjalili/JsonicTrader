package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.quant.TradeDirection
import com.example.ui.CandleCountdownState
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingBorderBright
import com.example.ui.theme.NothingCharcoal
import com.example.ui.theme.NothingElevated
import com.example.ui.theme.NothingGreen
import com.example.ui.theme.NothingGreenDeep
import com.example.ui.theme.NothingGrey
import com.example.ui.theme.NothingMuted
import com.example.ui.theme.NothingRed
import com.example.ui.theme.NothingRedDark
import com.example.ui.theme.NothingSilver
import com.example.ui.theme.NothingSurface
import com.example.ui.theme.NothingWhite
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class BotMood {
    SCAN, BULL, BEAR
}

/**
 * Pure black generative Nothing OS neural-constellation background:
 * faint interconnected microscopic nodes and 1px threads cached via drawWithCache (zero per-frame allocations).
 */
@Composable
fun PixelAtmosphereBackground(
    modifier: Modifier = Modifier,
    showConstellation: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NothingBlack)
            .drawWithCache {
                val nodes = listOf(
                    Offset(size.width * 0.08f, size.height * 0.08f),
                    Offset(size.width * 0.28f, size.height * 0.05f),
                    Offset(size.width * 0.56f, size.height * 0.09f),
                    Offset(size.width * 0.85f, size.height * 0.06f),
                    Offset(size.width * 0.94f, size.height * 0.20f),
                    Offset(size.width * 0.14f, size.height * 0.24f),
                    Offset(size.width * 0.78f, size.height * 0.27f),
                    Offset(size.width * 0.06f, size.height * 0.44f),
                    Offset(size.width * 0.34f, size.height * 0.40f),
                    Offset(size.width * 0.90f, size.height * 0.46f),
                    Offset(size.width * 0.18f, size.height * 0.66f),
                    Offset(size.width * 0.62f, size.height * 0.62f),
                    Offset(size.width * 0.88f, size.height * 0.74f),
                    Offset(size.width * 0.10f, size.height * 0.88f),
                    Offset(size.width * 0.48f, size.height * 0.90f),
                    Offset(size.width * 0.84f, size.height * 0.93f)
                )
                val edges = listOf(
                    0 to 1, 1 to 2, 2 to 3, 3 to 4, 0 to 5, 1 to 5, 2 to 6, 3 to 6, 4 to 6,
                    5 to 7, 5 to 8, 6 to 9, 7 to 8, 8 to 11, 9 to 12, 7 to 10, 10 to 11,
                    11 to 12, 10 to 13, 11 to 14, 12 to 15, 13 to 14, 14 to 15
                )
                val lineCol = NothingWhite.copy(alpha = 0.06f)
                val dotCol = NothingWhite.copy(alpha = 0.16f)
                onDrawBehind {
                    if (showConstellation) {
                        for ((a, b) in edges) {
                            drawLine(lineCol, nodes[a], nodes[b], strokeWidth = 1f)
                        }
                        for (pt in nodes) {
                            drawCircle(dotCol, radius = 1.8.dp.toPx(), center = pt)
                        }
                    }
                }
            },
        content = content
    )
}

/**
 * Exact Nothing OS generative point-and-line neural-network robot automaton avatar
 * (matching reference archive_40d178_0.jpg): interconnected circular nodes & fine 1px lines
 * forming antenna, head mesh, glowing eyes, waving hand, and geometric torso.
 */
@Composable
fun NeuralBotConstellationAvatar(
    mood: BotMood = BotMood.SCAN,
    modifier: Modifier = Modifier,
    animated: Boolean = true
) {
    val accent = when (mood) {
        BotMood.BULL -> NothingGreen
        BotMood.BEAR -> NothingRed
        BotMood.SCAN -> NothingWhite
    }
    val pulse = if (animated) {
        val tr = rememberInfiniteTransition(label = "bot_pulse")
        tr.animateFloat(
            initialValue = 0.72f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "node_alpha"
        ).value
    } else 1f

    // Normalized [0..1] constellation vertices of the waving neural robot
    val vertices = remember {
        listOf(
            // Antenna & top of head (0..3)
            Offset(0.36f, 0.09f), Offset(0.45f, 0.17f), Offset(0.56f, 0.17f), Offset(0.64f, 0.10f),
            // Head outer contour (4..9)
            Offset(0.24f, 0.22f), Offset(0.71f, 0.22f), Offset(0.74f, 0.44f),
            Offset(0.67f, 0.56f), Offset(0.28f, 0.56f), Offset(0.21f, 0.44f),
            // Ear nodes (10..11)
            Offset(0.14f, 0.36f), Offset(0.80f, 0.36f),
            // Inner face visor frame (12..15)
            Offset(0.31f, 0.30f), Offset(0.64f, 0.30f), Offset(0.64f, 0.49f), Offset(0.31f, 0.49f),
            // Neck & shoulders (16..19)
            Offset(0.39f, 0.61f), Offset(0.56f, 0.61f), Offset(0.20f, 0.67f), Offset(0.74f, 0.66f),
            // Torso mesh (20..24)
            Offset(0.25f, 0.90f), Offset(0.48f, 0.93f), Offset(0.69f, 0.89f),
            Offset(0.47f, 0.75f), Offset(0.34f, 0.79f),
            // Left arm down (25..26)
            Offset(0.11f, 0.79f), Offset(0.17f, 0.91f),
            // Right waving arm + fingers constellation (27..32)
            Offset(0.84f, 0.54f), Offset(0.89f, 0.37f), Offset(0.85f, 0.20f),
            Offset(0.92f, 0.25f), Offset(0.94f, 0.34f), Offset(0.79f, 0.27f)
        )
    }
    val edges = remember {
        listOf(
            0 to 1, 1 to 2, 2 to 3, 1 to 4, 2 to 5,
            4 to 5, 5 to 6, 6 to 7, 7 to 8, 8 to 9, 9 to 4,
            4 to 10, 9 to 10, 5 to 11, 6 to 11,
            4 to 12, 5 to 13, 6 to 14, 7 to 14, 8 to 15, 9 to 15,
            12 to 13, 13 to 14, 14 to 15, 15 to 12,
            8 to 16, 7 to 17, 16 to 17, 16 to 18, 17 to 19,
            18 to 20, 20 to 21, 21 to 22, 22 to 19,
            16 to 23, 17 to 23, 18 to 24, 24 to 23, 23 to 22, 24 to 20, 24 to 21, 23 to 21, 19 to 23,
            18 to 25, 25 to 26, 26 to 20, 25 to 20,
            19 to 27, 27 to 28, 28 to 29, 28 to 30, 28 to 31, 28 to 32, 32 to 29, 27 to 11
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val lineW = (min(w, h) * 0.011f).coerceIn(0.8f, 1.8f)
        val nodeR = (min(w, h) * 0.018f).coerceIn(1.2f, 2.8f)

        val threadCol = NothingWhite.copy(alpha = 0.55f)
        for ((a, b) in edges) {
            val pa = Offset(vertices[a].x * w, vertices[a].y * h)
            val pb = Offset(vertices[b].x * w, vertices[b].y * h)
            drawLine(threadCol, pa, pb, strokeWidth = lineW)
        }

        // Visor subtle dark interior
        drawRect(
            color = NothingBlack.copy(alpha = 0.78f),
            topLeft = Offset(0.32f * w, 0.31f * h),
            size = Size(0.31f * w, 0.17f * h)
        )

        // Glowing dot-matrix eyes (4 micro-dots per eye)
        val eyeCol = accent.copy(alpha = pulse)
        val eyeCenters = listOf(Offset(0.41f * w, 0.395f * h), Offset(0.54f * w, 0.395f * h))
        val eyeStep = (min(w, h) * 0.022f).coerceAtLeast(1.4f)
        val eyeDotR = (min(w, h) * 0.012f).coerceAtLeast(1.0f)
        for (c in eyeCenters) {
            drawCircle(eyeCol.copy(alpha = 0.22f), radius = eyeStep * 1.9f, center = c)
            drawCircle(eyeCol, radius = eyeDotR, center = Offset(c.x - eyeStep * 0.6f, c.y - eyeStep * 0.6f))
            drawCircle(eyeCol, radius = eyeDotR, center = Offset(c.x + eyeStep * 0.6f, c.y - eyeStep * 0.6f))
            drawCircle(eyeCol, radius = eyeDotR, center = Offset(c.x - eyeStep * 0.6f, c.y + eyeStep * 0.6f))
            drawCircle(eyeCol, radius = eyeDotR, center = Offset(c.x + eyeStep * 0.6f, c.y + eyeStep * 0.6f))
        }

        // Crisp constellation vertices
        for (i in vertices.indices) {
            val pt = Offset(vertices[i].x * w, vertices[i].y * h)
            val isKeyNode = i == 0 || i == 3 || i == 23 || i == 29 || i == 30
            val col = if (isKeyNode) accent.copy(alpha = pulse) else NothingWhite.copy(alpha = 0.92f)
            drawCircle(col, radius = if (isKeyNode) nodeR * 1.25f else nodeR, center = pt)
        }
    }
}

/**
 * Nothing OS Dark Glassmorphic Squircle Container with 1px dotted border,
 * crisp corner crosshair (+) markers, and optional micro-dotted interior texture.
 */
@Composable
fun PixelPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = NothingBorderBright,
    accentCornerColor: Color? = null,
    backgroundColor: Color = NothingCharcoal,
    signalRailColor: Color? = null,
    glowEnabled: Boolean = false,
    cornerRadius: Dp = 14.dp,
    showCrosshairs: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val crosshairCol = accentCornerColor ?: if (glowEnabled) borderColor else NothingGrey

    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                val r = cornerRadius.toPx()
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f)
                val borderStroke = Stroke(width = 1.dp.toPx(), pathEffect = dash)
                val solidHighlight = Stroke(width = 1.dp.toPx())
                val ch = 4.dp.toPx()
                val chInset = 3.dp.toPx()
                val railW = 2.5.dp.toPx()
                val effectiveBorder = if (glowEnabled) borderColor.copy(alpha = 0.85f) else borderColor.copy(alpha = 0.65f)

                onDrawBehind {
                    drawRoundRect(
                        color = backgroundColor,
                        cornerRadius = CornerRadius(r, r)
                    )
                    if (signalRailColor != null) {
                        drawLine(
                            color = signalRailColor,
                            start = Offset(railW * 0.5f, r),
                            end = Offset(railW * 0.5f, size.height - r),
                            strokeWidth = railW,
                            cap = StrokeCap.Round
                        )
                    }
                    // 1px dotted squircle border
                    drawRoundRect(
                        color = effectiveBorder,
                        topLeft = Offset(0.5f, 0.5f),
                        size = Size(size.width - 1f, size.height - 1f),
                        cornerRadius = CornerRadius(r, r),
                        style = borderStroke
                    )
                    if (glowEnabled) {
                        drawRoundRect(
                            color = borderColor.copy(alpha = 0.16f),
                            topLeft = Offset(1.5f, 1.5f),
                            size = Size(size.width - 3f, size.height - 3f),
                            cornerRadius = CornerRadius(r, r),
                            style = solidHighlight
                        )
                    }

                    // 4 Corner Crosshair (+) Node Markers
                    if (showCrosshairs) {
                        val corners = arrayOf(
                            Offset(chInset + ch, chInset + ch),
                            Offset(size.width - chInset - ch, chInset + ch),
                            Offset(chInset + ch, size.height - chInset - ch),
                            Offset(size.width - chInset - ch, size.height - chInset - ch)
                        )
                        for (c in corners) {
                            drawLine(crosshairCol, Offset(c.x - ch * 0.65f, c.y), Offset(c.x + ch * 0.65f, c.y), 1f)
                            drawLine(crosshairCol, Offset(c.x, c.y - ch * 0.65f), Offset(c.x, c.y + ch * 0.65f), 1f)
                        }
                    }
                }
            }
            .padding(start = if (signalRailColor != null) 3.dp else 0.dp)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Nothing OS Pill/Capsule Action Button with dotted rim, glowing constellation edge nodes, and >= 48dp touch height.
 */
@Composable
fun PixelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = NothingGreen,
    textColor: Color = NothingWhite,
    filled: Boolean = true,
    enabled: Boolean = true,
    tag: String = "pixel_button"
) {
    val shape = remember { RoundedCornerShape(999.dp) }
    val bg = when {
        !enabled -> NothingSurface
        filled -> NothingElevated
        else -> NothingCharcoal
    }
    val borderCol = if (enabled) accentColor else NothingBorder
    val labelCol = when {
        !enabled -> NothingMuted
        filled && accentColor == NothingWhite -> NothingBlack
        else -> textColor
    }
    val finalBg = if (enabled && filled && accentColor == NothingWhite) NothingWhite else bg

    Box(
        modifier = modifier
            .testTag(tag)
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .drawWithCache {
                val r = size.height / 2f
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f)
                val s = Stroke(width = 1.dp.toPx(), pathEffect = dash)
                val dotR = 2.dp.toPx()
                onDrawBehind {
                    drawRoundRect(finalBg, cornerRadius = CornerRadius(r, r))
                    // Subtle node-mesh glow edges on left & right of capsule
                    if (enabled && filled && accentColor != NothingWhite) {
                        val lx = 14.dp.toPx()
                        val rx = size.width - 14.dp.toPx()
                        val cy = size.height / 2f
                        drawCircle(accentColor.copy(alpha = 0.25f), radius = 10.dp.toPx(), center = Offset(lx, cy))
                        drawCircle(accentColor, radius = dotR * 1.3f, center = Offset(lx, cy))
                        drawCircle(accentColor.copy(alpha = 0.20f), radius = 10.dp.toPx(), center = Offset(rx, cy))
                        drawCircle(accentColor, radius = dotR, center = Offset(rx, cy))
                        drawLine(accentColor.copy(alpha = 0.4f), Offset(lx, cy), Offset(lx + 10.dp.toPx(), cy - 7.dp.toPx()), 1f)
                        drawLine(accentColor.copy(alpha = 0.4f), Offset(rx, cy), Offset(rx - 10.dp.toPx(), cy + 7.dp.toPx()), 1f)
                    }
                    drawRoundRect(
                        color = borderCol.copy(alpha = if (enabled) 0.85f else 0.4f),
                        topLeft = Offset(0.5f, 0.5f),
                        size = Size(size.width - 1f, size.height - 1f),
                        cornerRadius = CornerRadius(r, r),
                        style = s
                    )
                }
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = labelCol,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Nothing OS Capsule Filter / Toggle Chip with >= 48dp accessible touch height.
 */
@Composable
fun PixelChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = NothingWhite,
    solidWhenSelected: Boolean = false,
    tag: String = "pixel_chip"
) {
    val shape = remember { RoundedCornerShape(999.dp) }
    val bg = when {
        selected && solidWhenSelected -> activeColor
        selected -> activeColor.copy(alpha = 0.14f)
        else -> NothingCharcoal
    }
    val border = if (selected) activeColor else NothingBorderBright
    val txt = when {
        selected && solidWhenSelected -> NothingBlack
        selected -> activeColor
        else -> NothingSilver
    }

    Box(
        modifier = modifier
            .testTag(tag)
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .clip(shape)
                .drawWithCache {
                    val r = size.height / 2f
                    val s = Stroke(width = 1.dp.toPx())
                    onDrawBehind {
                        drawRoundRect(bg, cornerRadius = CornerRadius(r, r))
                        drawRoundRect(
                            color = border.copy(alpha = if (selected) 0.95f else 0.55f),
                            topLeft = Offset(0.5f, 0.5f),
                            size = Size(size.width - 1f, size.height - 1f),
                            cornerRadius = CornerRadius(r, r),
                            style = s
                        )
                    }
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = txt,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PixelBadge(
    text: String,
    color: Color,
    filled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val shape = remember { RoundedCornerShape(999.dp) }
    val bg = if (filled) color else color.copy(alpha = 0.13f)
    val fg = if (filled) {
        if (color == NothingWhite || color == NothingGreen) NothingBlack else NothingWhite
    } else color

    Box(
        modifier = modifier
            .clip(shape)
            .drawWithCache {
                val r = size.height / 2f
                val s = Stroke(width = 0.9.dp.toPx())
                onDrawBehind {
                    drawRoundRect(bg, cornerRadius = CornerRadius(r, r))
                    if (!filled) {
                        drawRoundRect(
                            color = color.copy(alpha = 0.72f),
                            topLeft = Offset(0.5f, 0.5f),
                            size = Size(size.width - 1f, size.height - 1f),
                            cornerRadius = CornerRadius(r, r),
                            style = s
                        )
                    }
                }
            }
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Dense Nothing OS Micro-Dot Matrix Score Bar (0..100).
 */
@Composable
fun PixelScoreBar(
    score: Double,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    accentColor: Color = NothingGreen
) {
    val frac = (score.coerceIn(0.0, 100.0) / 100.0).toFloat()
    val activeCol = when {
        score >= 80.0 -> accentColor
        score >= 60.0 -> NothingWhite
        else -> NothingGrey
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val dotR = (size.height * 0.36f).coerceIn(1.3f, 2.6f)
        val step = (dotR * 3.4f).coerceAtLeast(5f)
        val count = max(12, (size.width / step).toInt())
        val lit = (count * frac).roundToInt().coerceIn(0, count)
        val cy = size.height / 2f
        val spacing = size.width / count.toFloat()
        for (i in 0 until count) {
            drawCircle(
                color = if (i < lit) activeCol else NothingBorder,
                radius = dotR,
                center = Offset(i * spacing + spacing * 0.5f, cy)
            )
        }
    }
}

/**
 * Nothing OS Dense Green/Red Dot-Matrix Buy vs Sell Leg Power Meter
 * matching Screen 2 cards in archive_40d178_0.jpg.
 */
@Composable
fun LegPowerDualBar(
    buyPrev: Double,
    buyCurr: Double,
    sellPrev: Double,
    sellCurr: Double,
    modifier: Modifier = Modifier
) {
    val maxVal = max(1.0, max(max(buyPrev, buyCurr), max(sellPrev, sellCurr)))
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "BUY ${String.format(Locale.US, "%.0f", buyPrev)}→${String.format(Locale.US, "%.0f", buyCurr)}",
                style = MaterialTheme.typography.bodySmall,
                color = NothingGreen
            )
            Text(
                text = "SELL ${String.format(Locale.US, "%.0f", sellPrev)}→${String.format(Locale.US, "%.0f", sellCurr)}",
                style = MaterialTheme.typography.bodySmall,
                color = NothingRed
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        ) {
            val midGap = 6.dp.toPx()
            val halfW = (size.width - midGap) / 2f
            val buyFrac = (buyCurr / maxVal).toFloat().coerceIn(0.10f, 1f)
            val sellFrac = (sellCurr / maxVal).toFloat().coerceIn(0.10f, 1f)

            val dotR = 1.6.dp.toPx()
            val step = 4.2.dp.toPx()
            val cols = max(6, (halfW / step).toInt())
            val buyLit = (cols * buyFrac).roundToInt().coerceIn(1, cols)
            val sellLit = (cols * sellFrac).roundToInt().coerceIn(1, cols)

            for (row in 0..1) {
                val y = if (row == 0) size.height * 0.28f else size.height * 0.72f
                for (c in 0 until cols) {
                    val xBuy = c * (halfW / cols) + dotR
                    drawCircle(
                        color = if (c < buyLit) NothingGreen else NothingBorder.copy(alpha = 0.55f),
                        radius = dotR,
                        center = Offset(xBuy, y)
                    )
                    val xSell = halfW + midGap + c * (halfW / cols) + dotR
                    drawCircle(
                        color = if (c < sellLit) NothingRed else NothingBorder.copy(alpha = 0.55f),
                        radius = dotR,
                        center = Offset(xSell, y)
                    )
                }
            }
        }
    }
}

/**
 * Isolated 1-second 4H dotted timeline bar ("4H CLOSE ••••••••••••••• 02:02:56").
 * Collects countdownFlow strictly inside this leaf so parent lists & Canvas charts NEVER recompose per second!
 */
@Composable
fun IsolatedCandleCountdownBar(
    countdownFlow: StateFlow<CandleCountdownState>,
    modifier: Modifier = Modifier
) {
    val state by countdownFlow.collectAsStateWithLifecycle()

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "4H CLOSE",
            style = MaterialTheme.typography.labelSmall,
            color = NothingGrey
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
        ) {
            val dotR = 1.3.dp.toPx()
            val step = 5.dp.toPx()
            val count = max(14, (size.width / step).toInt())
            val lit = (count * state.progressFraction).roundToInt().coerceIn(1, count)
            val spacing = size.width / count.toFloat()
            val cy = size.height / 2f
            for (i in 0 until count) {
                drawCircle(
                    color = if (i < lit) NothingWhite else NothingBorder,
                    radius = dotR,
                    center = Offset(i * spacing + spacing * 0.5f, cy)
                )
            }
        }
        Text(
            text = state.formattedHms,
            style = MaterialTheme.typography.labelMedium,
            color = NothingWhite
        )
    }
}

/**
 * Nothing OS Scanner Top HUD Card: small neural-bot avatar + headline + bright RED "BINANCE LIVE" pill + 4H dotted countdown.
 */
@Composable
fun CyberQuantBotBanner(
    mood: BotMood,
    title: String,
    message: String,
    countdownFlow: StateFlow<CandleCountdownState>,
    sourceBadge: String,
    modifier: Modifier = Modifier
) {
    val isLive = !sourceBadge.contains("SIM") && !sourceBadge.contains("OFFLINE")

    PixelPanel(
        modifier = modifier.fillMaxWidth(),
        borderColor = NothingBorderBright,
        accentCornerColor = NothingGrey,
        backgroundColor = NothingCharcoal,
        contentPadding = PaddingValues(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(NothingBlack)
                        .drawWithCache {
                            val r = 10.dp.toPx()
                            val s = Stroke(1.dp.toPx())
                            onDrawBehind {
                                drawRoundRect(NothingBorderBright, cornerRadius = CornerRadius(r, r), style = s)
                            }
                        }
                        .padding(3.dp)
                ) {
                    NeuralBotConstellationAvatar(mood = mood, modifier = Modifier.fillMaxSize())
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = NothingWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        PixelBadge(
                            text = sourceBadge,
                            color = if (isLive) NothingRed else NothingGrey,
                            filled = isLive
                        )
                    }
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = NothingSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IsolatedCandleCountdownBar(countdownFlow = countdownFlow)
        }
    }
}

/**
 * Circular Green Dot-and-Line Node Ring for the "LONGS" KPI squircle card.
 */
@Composable
fun GreenNodeRingGraphic(active: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(26.dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.38f
        val col = if (active) NothingGreen else NothingBorder
        for (i in 0 until 10) {
            val ang = i * (2.0 * PI / 10.0)
            val x = cx + (r * cos(ang)).toFloat()
            val y = cy + (r * sin(ang)).toFloat()
            drawCircle(col, radius = 1.8.dp.toPx(), center = Offset(x, y))
        }
    }
}

/**
 * Green-and-White Dotted Progress Arc for the "ACTIVE: X/20" KPI squircle card.
 */
@Composable
fun DottedActiveArcGraphic(fraction: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(26.dp)) {
        val cx = size.width / 2f
        val cy = size.height * 0.72f
        val r = size.minDimension * 0.42f
        val dots = 7
        val lit = (dots * fraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, dots)
        for (i in 0 until dots) {
            val deg = 195.0 + i * (150.0 / (dots - 1))
            val rad = deg * PI / 180.0
            val x = cx + (r * cos(rad)).toFloat()
            val y = cy + (r * sin(rad)).toFloat()
            drawCircle(
                color = if (i < lit) NothingGreen else NothingSilver.copy(alpha = 0.4f),
                radius = 1.6.dp.toPx(),
                center = Offset(x, y)
            )
        }
    }
}

/**
 * Nothing OS Horizontal Trade Telemetry Rail (INV -> SL1/BE -> ENT -> TP1 -> TP2 -> TP3)
 * rendered purely with dotted tracks and white/green/red node markers.
 */
@Composable
fun TradeTelemetryRail(
    direction: TradeDirection,
    hardInv: Double,
    sl1: Double,
    entry: Double,
    currentPrice: Double,
    tp1: Double,
    tp2: Double,
    tp3: Double,
    tp1Reached: Boolean,
    tp2Reached: Boolean,
    breakevenArmed: Boolean,
    modifier: Modifier = Modifier
) {
    val isLong = direction == TradeDirection.LONG
    val minP = if (isLong) min(hardInv, min(sl1, min(entry, currentPrice))) else min(tp3, min(currentPrice, entry))
    val maxP = if (isLong) max(tp3, max(currentPrice, entry)) else max(hardInv, max(sl1, max(entry, currentPrice)))
    val span = (maxP - minP).coerceAtLeast(1e-9)

    fun frac(price: Double): Float {
        val raw = if (isLong) (price - minP) / span else (maxP - price) / span
        return raw.toFloat().coerceIn(0.02f, 0.98f)
    }

    val invF = frac(hardInv)
    val slF = frac(if (breakevenArmed) entry else sl1)
    val entF = frac(entry)
    val liveF = frac(currentPrice)
    val tp1F = frac(tp1)
    val tp2F = frac(tp2)
    val tp3F = frac(tp3)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val midY = size.height / 2f
            val dots = 36
            val step = size.width / dots
            val fLeft = min(entF, liveF)
            val fRight = max(entF, liveF)
            val fillCol = if (liveF >= entF) NothingGreen else NothingRed

            for (i in 0 until dots) {
                val f = (i + 0.5f) / dots
                val col = when {
                    f in fLeft..fRight -> fillCol
                    f < entF -> NothingRed.copy(alpha = 0.28f)
                    else -> NothingGreen.copy(alpha = 0.25f)
                }
                drawCircle(col, radius = 1.6.dp.toPx(), center = Offset(i * step + step * 0.5f, midY))
            }

            fun nodeTick(f: Float, col: Color, big: Boolean = false) {
                val x = f * size.width
                val h = if (big) 7.dp.toPx() else 5.dp.toPx()
                drawLine(col, Offset(x, midY - h), Offset(x, midY + h), strokeWidth = 1.5.dp.toPx())
                drawCircle(col, radius = if (big) 3.dp.toPx() else 2.dp.toPx(), center = Offset(x, midY))
            }
            nodeTick(invF, NothingRedDark)
            nodeTick(slF, if (breakevenArmed) NothingWhite else NothingRed, big = breakevenArmed)
            nodeTick(entF, NothingWhite, big = true)
            nodeTick(tp1F, if (tp1Reached) NothingGreen else NothingGrey, big = tp1Reached)
            nodeTick(tp2F, if (tp2Reached) NothingGreen else NothingGrey, big = tp2Reached)
            nodeTick(tp3F, NothingWhite.copy(alpha = 0.65f))

            // Glowing live price crosshair node
            val cx = liveF * size.width
            drawCircle(fillCol.copy(alpha = 0.28f), radius = 7.dp.toPx(), center = Offset(cx, midY))
            drawCircle(NothingWhite, radius = 3.2.dp.toPx(), center = Offset(cx, midY))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("INV", style = MaterialTheme.typography.labelSmall, color = NothingRedDark)
            Text(if (breakevenArmed) "BE SHIELD" else "SL1", style = MaterialTheme.typography.labelSmall, color = if (breakevenArmed) NothingWhite else NothingRed)
            Text("ENT", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
            Text("TP1", style = MaterialTheme.typography.labelSmall, color = if (tp1Reached) NothingGreen else NothingGrey)
            Text("TP2", style = MaterialTheme.typography.labelSmall, color = if (tp2Reached) NothingGreen else NothingGrey)
            Text("TP3", style = MaterialTheme.typography.labelSmall, color = NothingSilver)
        }
    }
}

/**
 * Nothing OS Dot-Arc Win Rate Gauge for Performance Hub (pure green/red/white dots).
 */
@Composable
fun WinRatePixelArc(
    winRatePct: Double,
    wins: Int,
    losses: Int,
    modifier: Modifier = Modifier
) {
    val litCount = ((winRatePct.coerceIn(0.0, 100.0) / 100.0) * 14.0).roundToInt().coerceIn(0, 14)
    val activeCol = when {
        winRatePct >= 50.0 -> NothingGreen
        winRatePct >= 35.0 -> NothingWhite
        else -> NothingRed
    }
    Box(
        modifier = modifier.size(104.dp, 68.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val segments = 14
            val cx = size.width / 2f
            val cy = size.height - 6.dp.toPx()
            val radius = min(size.width * 0.44f, size.height * 0.82f)
            for (i in 0 until segments) {
                val deg = 185.0 + i * (170.0 / (segments - 1))
                val rad = deg * PI / 180.0
                val x = cx + (radius * cos(rad)).toFloat()
                val y = cy + (radius * sin(rad)).toFloat()
                drawCircle(
                    color = if (i < litCount) activeCol else NothingBorder,
                    radius = 2.6.dp.toPx(),
                    center = Offset(x, y)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${String.format(Locale.US, "%.0f", winRatePct)}%",
                style = MaterialTheme.typography.titleSmall,
                color = activeCol
            )
            Text(
                text = "${wins}W/${losses}L",
                style = MaterialTheme.typography.labelSmall,
                color = NothingGrey
            )
        }
    }
}

@Composable
fun ScannerShimmerSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmer_alpha"
    )
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(4) {
            PixelPanel(
                borderColor = NothingBorder,
                backgroundColor = NothingCharcoal,
                contentPadding = PaddingValues(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(118.dp, 16.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(NothingElevated.copy(alpha = alpha))
                        )
                        Box(
                            modifier = Modifier
                                .size(74.dp, 16.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(NothingGreenDeep.copy(alpha = alpha))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(NothingElevated.copy(alpha = alpha))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(18.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(NothingSurface.copy(alpha = alpha))
                    )
                }
            }
        }
    }
}
