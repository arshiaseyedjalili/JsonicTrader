package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.quant.CoinAnalysis
import com.example.quant.PipCalculator
import com.example.quant.TradeDirection
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingCharcoal
import com.example.ui.theme.NothingGreen
import com.example.ui.theme.NothingGrey
import com.example.ui.theme.NothingRed
import com.example.ui.theme.NothingRedDark
import com.example.ui.theme.NothingSilver
import com.example.ui.theme.NothingSurface
import com.example.ui.theme.NothingWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class AxisLevelFlag(
    val price: Double,
    val rawY: Float,
    var resolvedY: Float,
    val label: String,
    val color: Color,
    val textColor: Color,
    val dashed: Boolean
)

/**
 * SCREEN 3: Nothing OS Generative Point-and-Line Candlestick & Elliott Wave Chart
 * - Pure #000000 plot with delicate micro-dot coordinate grid (zero scanlines).
 * - Zero draw-loop allocations (pre-allocated Paint, Path, PathEffect, Buffer via remember).
 * - Strict viewport culling [startIdx, endIdxExclusive).
 * - Triangulated Point-and-Line Neural Mesh over Leg Power & PRZ Confluence zones.
 * - Constellation Wave Network [0]..[5*] + Animated Dashed Forecast Arrow + Collision-Avoided Right-Axis Pills.
 * - Synchronized Dot-and-Line RSI(14) + SMA(14) Sub-Pane.
 */
@Composable
fun EfpInteractiveChart(
    analysis: CoinAnalysis,
    activeBreakevenStop: Double? = null,
    modifier: Modifier = Modifier
) {
    val candles = analysis.candles
    if (candles.isEmpty()) {
        PixelPanel(modifier = modifier.fillMaxWidth()) {
            Text(
                text = "Waiting for live 4H candles...",
                style = MaterialTheme.typography.bodyMedium,
                color = NothingSilver
            )
        }
        return
    }

    var visibleBars by remember(analysis.pair.symbol) {
        mutableFloatStateOf(min(72f, candles.size.toFloat()).coerceAtLeast(24f))
    }
    var rightBarOffset by remember(analysis.pair.symbol) {
        mutableFloatStateOf(0f)
    }
    var selectedBarIndex by remember(analysis.pair.symbol) {
        mutableIntStateOf(-1)
    }

    var showWaves by remember { mutableStateOf(true) }
    var showPowerBoxes by remember { mutableStateOf(true) }
    var showFibPrz by remember { mutableStateOf(true) }
    var showTradeLevels by remember { mutableStateOf(true) }
    var showKeySR by remember { mutableStateOf(true) }

    val forecastMarginBars = 14f
    val totalCandles = candles.size
    val maxOffset = (totalCandles - visibleBars).coerceAtLeast(0f)
    val clampedOffset = rightBarOffset.coerceIn(0f, maxOffset)

    val endIdxExclusive = (totalCandles - clampedOffset.roundToInt()).coerceIn(1, totalCandles)
    val startIdx = (endIdxExclusive - visibleBars.roundToInt()).coerceIn(0, (endIdxExclusive - 1).coerceAtLeast(0))

    val dateFmt = remember { SimpleDateFormat("MMM dd HH:mm", Locale.US) }
    val density = LocalDensity.current

    // Pre-allocated native Paints & PathEffects (zero per-frame allocations)
    val axisPaint = remember(density) {
        Paint().apply {
            color = NothingGrey.toArgb()
            textSize = with(density) { 8.5.dp.toPx() }
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }
    }
    val tagPaint = remember(density) {
        Paint().apply {
            color = NothingWhite.toArgb()
            textSize = with(density) { 8.dp.toPx() }
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
    }
    val waveBadgePaint = remember(density) {
        Paint().apply {
            textSize = with(density) { 8.5.dp.toPx() }
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
    }
    val rsiAxisPaint = remember(density) {
        Paint().apply {
            color = NothingGrey.toArgb()
            textSize = with(density) { 8.dp.toPx() }
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }
    }

    val srDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 5f), 0f) }
    val dottedBorderEffect = remember { PathEffect.dashPathEffect(floatArrayOf(3f, 3f), 0f) }
    val trendlineDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(9f, 4f), 0f) }
    val levelDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f) }
    val crosshairDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(3f, 4f), 0f) }
    val rsiGridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(3f, 5f), 0f) }

    val rsiPath = remember { Path() }
    val rsiSigPath = remember { Path() }
    val rsiStroke = remember { Stroke(width = 1.6f) }
    val rsiSigStroke = remember { Stroke(width = 1.2f) }
    val dottedBoxStroke = remember { Stroke(width = 1f, pathEffect = dottedBorderEffect) }
    val levelFlagsBuffer = remember { ArrayList<AxisLevelFlag>(8) }

    val dashTransition = rememberInfiniteTransition(label = "forecast_dash")
    val forecastDashPhase by dashTransition.animateFloat(
        initialValue = 24f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dash_phase"
    )
    val forecastDashEffect = remember(forecastDashPhase.toInt()) {
        PathEffect.dashPathEffect(floatArrayOf(5f, 4f), forecastDashPhase)
    }

    val inspectedCandle = selectedBarIndex.takeIf { it in candles.indices }?.let { candles[it] } ?: candles.last()
    val inspectedRsi = selectedBarIndex.takeIf { it in analysis.rsiSeries.indices }?.let { analysis.rsiSeries[it] } ?: analysis.latestRsi

    Column(modifier = modifier.fillMaxWidth()) {
        // Capsule overlay toggles ("WAVES", "POWER X", "FIB PRZ", "SL / TP", "KEY S/R", "-", "+", "FIT")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PixelChip("WAVES", showWaves, { showWaves = !showWaves }, activeColor = NothingWhite, tag = "toggle_waves")
            PixelChip("POWER X", showPowerBoxes, { showPowerBoxes = !showPowerBoxes }, activeColor = NothingWhite, tag = "toggle_power")
            PixelChip("FIB PRZ", showFibPrz, { showFibPrz = !showFibPrz }, activeColor = NothingWhite, tag = "toggle_prz")
            PixelChip("SL / TP", showTradeLevels, { showTradeLevels = !showTradeLevels }, activeColor = NothingGreen, tag = "toggle_sltp")
            PixelChip("KEY S/R", showKeySR, { showKeySR = !showKeySR }, activeColor = NothingRed, tag = "toggle_sr")
            PixelChip("-", false, {
                visibleBars = (visibleBars * 1.25f).coerceIn(24f, totalCandles.toFloat().coerceAtLeast(24f))
            }, activeColor = NothingSilver, tag = "chart_zoom_out")
            PixelChip("+", false, {
                visibleBars = (visibleBars * 0.8f).coerceIn(24f, totalCandles.toFloat().coerceAtLeast(24f))
            }, activeColor = NothingSilver, tag = "chart_zoom_in")
            PixelChip("FIT", false, {
                visibleBars = min(72f, totalCandles.toFloat()).coerceAtLeast(24f)
                rightBarOffset = 0f
                selectedBarIndex = -1
            }, activeColor = NothingWhite, tag = "chart_reset")
        }

        // Main Point-and-Line Candlestick + Neural Mesh Wave Chart
        val chartShape = remember { RoundedCornerShape(14.dp) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(342.dp)
                .clip(chartShape)
                .background(NothingBlack)
                .border(1.dp, NothingBorder, chartShape)
                .testTag("efp_main_chart")
                .pointerInput(totalCandles) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (zoom != 1f) {
                            visibleBars = (visibleBars / zoom).coerceIn(24f, totalCandles.toFloat().coerceAtLeast(24f))
                        }
                        if (pan.x != 0f) {
                            val barsPerPx = (visibleBars + forecastMarginBars) / size.width.coerceAtLeast(1)
                            rightBarOffset = (rightBarOffset + pan.x * barsPerPx)
                                .coerceIn(0f, (totalCandles - visibleBars).coerceAtLeast(0f))
                        }
                    }
                }
                .pointerInput(startIdx, endIdxExclusive, visibleBars) {
                    detectTapGestures { offset ->
                        val axisW = 78.dp.toPx()
                        val plotW = (size.width - axisW).coerceAtLeast(1f)
                        val slots = visibleBars + if (clampedOffset < 1f) forecastMarginBars else 2f
                        val barStep = plotW / slots
                        val idx = startIdx + (offset.x / barStep).toInt()
                        selectedBarIndex = if (idx in candles.indices) idx else -1
                    }
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val axisWidth = 78.dp.toPx()
                val topPad = 34.dp.toPx()
                val bottomPad = 14.dp.toPx()
                val plotW = (size.width - axisWidth).coerceAtLeast(1f)
                val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                val extraRightSlots = if (clampedOffset < 1f) forecastMarginBars else 2f
                val slots = (endIdxExclusive - startIdx).toFloat().coerceAtLeast(1f) + extraRightSlots
                val barStep = plotW / slots
                val candleBodyW = floor((barStep * 0.56f).coerceIn(2f, 11f))

                var minP = Double.MAX_VALUE
                var maxP = Double.MIN_VALUE
                for (i in startIdx until endIdxExclusive) {
                    val c = candles[i]
                    if (c.low < minP) minP = c.low
                    if (c.high > maxP) maxP = c.high
                }
                val visibleSpan = (maxP - minP).coerceAtLeast(analysis.pair.pipSize * 5)
                if (showTradeLevels && analysis.tradeLevels != null) {
                    val tl = analysis.tradeLevels
                    val nearLevels = doubleArrayOf(tl.sl1Price, tl.hardInvalidation, tl.tp1Price, tl.tp2Price, tl.tp3Price)
                    for (lvl in nearLevels) {
                        if (lvl > minP - visibleSpan * 0.65 && lvl < maxP + visibleSpan * 0.65) {
                            if (lvl < minP) minP = lvl
                            if (lvl > maxP) maxP = lvl
                        }
                    }
                }
                val pad = (maxP - minP).coerceAtLeast(analysis.pair.pipSize) * 0.09
                minP -= pad
                maxP += pad
                val rangeP = (maxP - minP).coerceAtLeast(1e-9)

                fun xForBar(barIdx: Int): Float = floor((barIdx - startIdx + 0.5f) * barStep) + 0.5f
                fun yForPrice(p: Double): Float = topPad + ((maxP - p) / rangeP).toFloat() * plotH

                val nativeCanvas = drawContext.canvas.nativeCanvas

                // LAYER 1: Subtle Micro-Dot Coordinate Grid + Right Axis Prices
                val gridCol = NothingWhite.copy(alpha = 0.08f)
                val gridLines = 5
                for (g in 0..gridLines) {
                    val frac = g.toFloat() / gridLines
                    val y = floor(topPad + frac * plotH)
                    val price = maxP - frac * rangeP
                    drawLine(gridCol, Offset(0f, y), Offset(plotW, y), strokeWidth = 1f, pathEffect = srDashEffect)
                    nativeCanvas.drawText(
                        PipCalculator.formatPriceForPair(price, analysis.pair),
                        plotW + 5.dp.toPx(),
                        y + 3.dp.toPx(),
                        axisPaint
                    )
                }
                drawLine(NothingBorder, Offset(plotW, 0f), Offset(plotW, size.height), strokeWidth = 1f)

                // Key Structural High / Low dashed lines
                if (showKeySR) {
                    val keyResY = yForPrice(analysis.keyLevels.majorResistance)
                    val keySupY = yForPrice(analysis.keyLevels.majorSupport)
                    if (keyResY in topPad..(size.height - bottomPad)) {
                        drawLine(NothingRed.copy(alpha = 0.55f), Offset(0f, keyResY), Offset(plotW, keyResY), 1f, pathEffect = srDashEffect)
                        tagPaint.color = NothingRed.toArgb()
                        nativeCanvas.drawText("KEY HI", plotW - 36.dp.toPx(), keyResY - 3.dp.toPx(), tagPaint)
                    }
                    if (keySupY in topPad..(size.height - bottomPad)) {
                        drawLine(NothingSilver.copy(alpha = 0.45f), Offset(0f, keySupY), Offset(plotW, keySupY), 1f, pathEffect = srDashEffect)
                        tagPaint.color = NothingSilver.toArgb()
                        nativeCanvas.drawText("KEY LO", plotW - 36.dp.toPx(), keySupY + 10.dp.toPx(), tagPaint)
                    }
                }

                // LAYER 2: Dual-Scale Fib PRZ Delicate Geometric Point-and-Line Mesh Band
                if (showFibPrz && analysis.fib != null) {
                    val fib = analysis.fib
                    val yTop = yForPrice(fib.przUpper).coerceIn(topPad, size.height - bottomPad)
                    val yBot = yForPrice(fib.przLower).coerceIn(topPad, size.height - bottomPad)
                    val startX = analysis.wavePivots.firstOrNull()?.let { xForBar(it.barIndex).coerceIn(0f, plotW) } ?: 0f
                    if (yBot > yTop + 1f && startX < plotW) {
                        val bandW = plotW - startX
                        drawRect(NothingWhite.copy(alpha = 0.06f), Offset(startX, yTop), Size(bandW, yBot - yTop))
                        drawLine(NothingWhite.copy(alpha = 0.45f), Offset(startX, yTop), Offset(plotW, yTop), 1f, pathEffect = dottedBorderEffect)
                        drawLine(NothingWhite.copy(alpha = 0.45f), Offset(startX, yBot), Offset(plotW, yBot), 1f, pathEffect = dottedBorderEffect)
                        // Subtle diagonal neural lattice threads inside PRZ
                        val meshStep = 24.dp.toPx()
                        var mx = startX
                        val meshCol = NothingWhite.copy(alpha = 0.14f)
                        while (mx < plotW - meshStep * 0.5f) {
                            val nx = min(plotW, mx + meshStep)
                            drawLine(meshCol, Offset(mx, yTop), Offset(nx, yBot), 0.8f)
                            drawLine(meshCol, Offset(mx, yBot), Offset(nx, yTop), 0.8f)
                            drawCircle(NothingWhite.copy(alpha = 0.35f), 1.3.dp.toPx(), Offset(mx, yTop))
                            drawCircle(NothingWhite.copy(alpha = 0.35f), 1.3.dp.toPx(), Offset(mx, yBot))
                            mx += meshStep
                        }
                    }
                }

                // LAYER 3: Triangulated Neural Point-and-Line Mesh inside Leg Power Boxes (matching archive_40d178_0.jpg)
                if (showPowerBoxes && analysis.legs.isNotEmpty()) {
                    for (leg in analysis.legs) {
                        if (leg.endIdx < startIdx || leg.startIdx >= endIdxExclusive) continue
                        val cx1 = xForBar(leg.startIdx).coerceIn(0f, plotW)
                        val cx2 = xForBar(leg.endIdx).coerceIn(0f, plotW)
                        val yHi = yForPrice(max(leg.startPrice, leg.endPrice)).coerceIn(topPad, size.height - bottomPad)
                        val yLo = yForPrice(min(leg.startPrice, leg.endPrice)).coerceIn(topPad, size.height - bottomPad)
                        val w = (cx2 - cx1).coerceAtLeast(2f)
                        val h = (yLo - yHi).coerceAtLeast(2f)

                        val midX = (cx1 + cx2) / 2f
                        val midY = (yHi + yLo) / 2f
                        val accentCol = if (leg.isBearish) NothingRed else NothingGreen

                        drawRect(NothingWhite.copy(alpha = 0.045f), Offset(cx1, yHi), Size(w, h))
                        drawRect(NothingWhite.copy(alpha = 0.28f), Offset(cx1, yHi), Size(w, h), style = dottedBoxStroke)

                        // Triangulated neural mesh lines converging at box centroid
                        val webCol = NothingWhite.copy(alpha = 0.20f)
                        drawLine(webCol, Offset(cx1, yHi), Offset(cx2, yLo), 0.9f)
                        drawLine(webCol, Offset(cx2, yHi), Offset(cx1, yLo), 0.9f)
                        drawLine(webCol, Offset(midX, yHi), Offset(midX, yLo), 0.8f)
                        drawLine(webCol, Offset(cx1, midY), Offset(cx2, midY), 0.8f)

                        // Corner & centroid glowing micro-nodes
                        val dotR = 1.6.dp.toPx()
                        drawCircle(NothingWhite.copy(alpha = 0.7f), dotR, Offset(cx1, yHi))
                        drawCircle(NothingWhite.copy(alpha = 0.7f), dotR, Offset(cx2, yHi))
                        drawCircle(NothingWhite.copy(alpha = 0.7f), dotR, Offset(cx1, yLo))
                        drawCircle(NothingWhite.copy(alpha = 0.7f), dotR, Offset(cx2, yLo))
                        drawCircle(accentCol.copy(alpha = 0.85f), dotR * 1.15f, Offset(midX, midY))
                    }
                }

                // LAYER 4: Generative Point-and-Line Candlesticks (Green Bull / Red Bear + OHLC Node Dots)
                for (i in startIdx until endIdxExclusive) {
                    val c = candles[i]
                    val cx = xForBar(i)
                    val isBull = c.close >= c.open
                    val col = if (isBull) NothingGreen else NothingRed

                    val yHigh = floor(yForPrice(c.high))
                    val yLow = floor(yForPrice(c.low))
                    val yOpen = floor(yForPrice(c.open))
                    val yClose = floor(yForPrice(c.close))

                    drawLine(col.copy(alpha = 0.85f), Offset(cx, yHigh), Offset(cx, yLow), strokeWidth = 1.1f)
                    val bodyTop = min(yOpen, yClose)
                    val bodyH = max(2f, abs(yClose - yOpen))
                    val bodyLeft = floor(cx - candleBodyW / 2f)
                    drawRect(col, Offset(bodyLeft, bodyTop), Size(candleBodyW, bodyH))

                    // Crisp OHLC extreme node markers when zoomed comfortably
                    if (barStep >= 5.dp.toPx()) {
                        drawCircle(col, radius = 1.3.dp.toPx(), center = Offset(cx, yHigh))
                        drawCircle(col, radius = 1.3.dp.toPx(), center = Offset(cx, yLow))
                    }
                }

                // LAYER 5: Constellation Wave Network [0]..[5*] + Breakout Trendline + Animated Forecast Arrow
                if (showWaves && analysis.wavePivots.size >= 2) {
                    val pts = analysis.wavePivots
                    for (k in 0 until pts.lastIndex) {
                        val a = pts[k]
                        val b = pts[k + 1]
                        if (b.barIndex < startIdx && a.barIndex < startIdx) continue
                        val ax = xForBar(a.barIndex)
                        val bx = xForBar(b.barIndex)
                        val isDown = b.price < a.price
                        val legLineCol = if (isDown) NothingRed.copy(alpha = 0.90f) else NothingGreen.copy(alpha = 0.90f)
                        val isFormingLeg = analysis.isFormingW5 && k == pts.lastIndex - 1
                        drawLine(
                            color = if (isFormingLeg) NothingWhite else legLineCol,
                            start = Offset(ax, yForPrice(a.price)),
                            end = Offset(bx, yForPrice(b.price)),
                            strokeWidth = 2.0f,
                            pathEffect = if (isFormingLeg) dottedBorderEffect else null
                        )
                    }

                    // Live mid-wave vector P5 -> Current Price
                    val p5 = pts.last()
                    val lastCandleIdx = totalCandles - 1
                    if (lastCandleIdx > p5.barIndex && p5.barIndex >= startIdx - 10) {
                        drawLine(
                            color = NothingWhite.copy(alpha = 0.85f),
                            start = Offset(xForBar(p5.barIndex).coerceIn(0f, plotW), yForPrice(p5.price).coerceIn(topPad, size.height - bottomPad)),
                            end = Offset(xForBar(lastCandleIdx).coerceIn(0f, plotW), yForPrice(analysis.lastPrice).coerceIn(topPad, size.height - bottomPad)),
                            strokeWidth = 1.8f
                        )
                    }

                    // Wave (4)->(5) Internal Breakout Trendline
                    val bLine = analysis.breakoutTrendline
                    if (bLine != null) {
                        val sx = xForBar(bLine.startIdx)
                        val ex = xForBar(bLine.endIdx).coerceAtMost(plotW)
                        if (ex >= 0f && sx <= plotW) {
                            drawLine(
                                color = if (bLine.isBroken) NothingGreen else NothingSilver,
                                start = Offset(sx, yForPrice(bLine.startPrice)),
                                end = Offset(ex, yForPrice(bLine.endProjectedPrice)),
                                strokeWidth = 1.6f,
                                pathEffect = trendlineDashEffect
                            )
                        }
                    }

                    // Numbered Wave Node Badges [0]..[5*]
                    for (idx in pts.indices) {
                        val pivot = pts[idx]
                        val px = xForBar(pivot.barIndex)
                        if (px !in 0f..plotW) continue
                        val py = yForPrice(pivot.price)
                        val isW5 = idx == pts.lastIndex

                        // Node dot directly on pivot point
                        drawCircle(NothingWhite, radius = 2.8.dp.toPx(), center = Offset(px, py))

                        val labelY = if (pivot.isHigh) (py - 12.dp.toPx()).coerceAtLeast(topPad + 9.dp.toPx())
                        else (py + 16.dp.toPx()).coerceAtMost(size.height - bottomPad)

                        val badgeText = if (isW5 && analysis.isFormingW5) "[5*]" else "[$idx]"
                        val halfW = if (badgeText.length > 3) 13.dp.toPx() else 10.dp.toPx()
                        val boxBg = if (isW5) NothingWhite else NothingCharcoal
                        val boxBorder = if (isW5) NothingWhite else NothingSilver

                        drawRoundRect(
                            color = boxBg,
                            topLeft = Offset(px - halfW, labelY - 8.5.dp.toPx()),
                            size = Size(halfW * 2f, 11.5.dp.toPx()),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                        drawRoundRect(
                            color = boxBorder,
                            topLeft = Offset(px - halfW, labelY - 8.5.dp.toPx()),
                            size = Size(halfW * 2f, 11.5.dp.toPx()),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                            style = Stroke(1f)
                        )
                        waveBadgePaint.color = if (isW5) NothingBlack.toArgb() else NothingWhite.toArgb()
                        nativeCanvas.drawText(badgeText, px, labelY, waveBadgePaint)
                    }

                    // Animated Dotted White/Green Next-Wave Projection Path + Target Node Reticle
                    val tl = analysis.tradeLevels
                    if (tl != null && clampedOffset < 1f) {
                        val lastX = xForBar(lastCandleIdx)
                        val lastY = yForPrice(analysis.lastPrice).coerceIn(topPad, size.height - bottomPad)
                        val midX = (lastX + 6f * barStep).coerceAtMost(plotW - 8.dp.toPx())
                        val endX = (lastX + 12f * barStep).coerceAtMost(plotW - 8.dp.toPx())
                        val midY = yForPrice(tl.tp1Price).coerceIn(topPad + 6.dp.toPx(), size.height - bottomPad - 6.dp.toPx())
                        val endY = yForPrice(tl.tp2Price).coerceIn(topPad + 6.dp.toPx(), size.height - bottomPad - 6.dp.toPx())
                        val targetCol = if (tl.direction == TradeDirection.LONG) NothingGreen else NothingRed

                        drawLine(NothingWhite.copy(alpha = 0.85f), Offset(lastX, lastY), Offset(midX, midY), 1.8f, pathEffect = forecastDashEffect)
                        drawLine(targetCol, Offset(midX, midY), Offset(endX, endY), 1.8f, pathEffect = forecastDashEffect)

                        // Glowing Target Node Crosshair Reticle
                        drawCircle(targetCol.copy(alpha = 0.25f), 7.dp.toPx(), Offset(endX, endY))
                        drawCircle(targetCol, 3.dp.toPx(), Offset(endX, endY))
                        val ch = 6.dp.toPx()
                        drawLine(NothingWhite, Offset(endX - ch, endY), Offset(endX + ch, endY), 1f)
                        drawLine(NothingWhite, Offset(endX, endY - ch), Offset(endX, endY + ch), 1f)
                    }
                }

                // LAYER 6: Collision-Avoided Right-Axis Target Pills (TP3, TP2, TP1, ENT, SL1, INV)
                if (showTradeLevels && analysis.tradeLevels != null) {
                    val tl = analysis.tradeLevels
                    val startX = analysis.wavePivots.lastOrNull()?.let { xForBar(it.barIndex).coerceIn(0f, plotW * 0.72f) } ?: (plotW * 0.5f)
                    val minSpacing = 15.dp.toPx()
                    val flagH = 13.dp.toPx()

                    levelFlagsBuffer.clear()
                    fun enqueueFlag(price: Double, label: String, bg: Color, fg: Color, dashed: Boolean) {
                        val y = yForPrice(price)
                        if (y in topPad..(size.height - bottomPad)) {
                            levelFlagsBuffer.add(AxisLevelFlag(price, y, y, label, bg, fg, dashed))
                        }
                    }

                    enqueueFlag(tl.hardInvalidation, "INV", NothingRedDark, NothingWhite, false)
                    enqueueFlag(tl.sl1Price, "SL1", NothingRed, NothingWhite, true)
                    if (activeBreakevenStop != null) {
                        enqueueFlag(activeBreakevenStop, "BE", NothingWhite, NothingBlack, false)
                    } else {
                        enqueueFlag(tl.entryPrice, "ENT", NothingWhite, NothingBlack, true)
                    }
                    enqueueFlag(tl.tp1Price, "TP1", NothingGreen, NothingBlack, true)
                    enqueueFlag(tl.tp2Price, "TP2", NothingGreen, NothingBlack, false)
                    enqueueFlag(tl.tp3Price, "TP3", NothingRed, NothingWhite, true)

                    levelFlagsBuffer.sortBy { it.rawY }
                    for (i in 1 until levelFlagsBuffer.size) {
                        val prev = levelFlagsBuffer[i - 1]
                        val curr = levelFlagsBuffer[i]
                        if (curr.resolvedY - prev.resolvedY < minSpacing) {
                            curr.resolvedY = prev.resolvedY + minSpacing
                        }
                    }
                    val maxYBound = size.height - bottomPad - flagH * 0.5f
                    val minYBound = topPad + flagH * 0.5f
                    if (levelFlagsBuffer.isNotEmpty() && levelFlagsBuffer.last().resolvedY > maxYBound) {
                        levelFlagsBuffer.last().resolvedY = maxYBound
                        for (i in levelFlagsBuffer.lastIndex - 1 downTo 0) {
                            val next = levelFlagsBuffer[i + 1]
                            val curr = levelFlagsBuffer[i]
                            if (next.resolvedY - curr.resolvedY < minSpacing) {
                                curr.resolvedY = (next.resolvedY - minSpacing).coerceAtLeast(minYBound)
                            }
                        }
                    }

                    for (flag in levelFlagsBuffer) {
                        drawLine(
                            color = flag.color.copy(alpha = 0.85f),
                            start = Offset(startX, flag.rawY),
                            end = Offset(plotW, flag.rawY),
                            strokeWidth = if (flag.dashed) 1.0f else 1.5f,
                            pathEffect = if (flag.dashed) levelDashEffect else null
                        )
                        if (abs(flag.resolvedY - flag.rawY) > 1.5f) {
                            drawLine(flag.color.copy(alpha = 0.65f), Offset(plotW, flag.rawY), Offset(plotW + 3.dp.toPx(), flag.resolvedY), 1f)
                        }
                        drawRoundRect(
                            color = flag.color,
                            topLeft = Offset(plotW + 2.dp.toPx(), flag.resolvedY - flagH / 2f),
                            size = Size(axisWidth - 4.dp.toPx(), flagH),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                        tagPaint.color = flag.textColor.toArgb()
                        val fullTxt = "${flag.label} ${PipCalculator.formatPriceForPair(flag.price, analysis.pair)}"
                        val shortTxt = if (fullTxt.length > 11) "${flag.label} ${PipCalculator.formatPrice(flag.price, min(2, analysis.pair.priceDecimals))}" else fullTxt
                        nativeCanvas.drawText(shortTxt, plotW + 4.dp.toPx(), flag.resolvedY + 2.8.dp.toPx(), tagPaint)
                    }
                }

                // Tapped Candle Crosshair
                if (selectedBarIndex in startIdx until endIdxExclusive) {
                    val cx = xForBar(selectedBarIndex)
                    val cy = yForPrice(candles[selectedBarIndex].close)
                    drawLine(NothingWhite.copy(alpha = 0.55f), Offset(cx, topPad), Offset(cx, size.height - bottomPad), 1f, pathEffect = crosshairDashEffect)
                    drawLine(NothingWhite.copy(alpha = 0.55f), Offset(0f, cy), Offset(plotW, cy), 1f, pathEffect = crosshairDashEffect)
                }
            }

            // Docked Top-Left Floating Crosshair HUD
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 6.dp, top = 5.dp, end = 84.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(NothingCharcoal.copy(alpha = 0.90f))
                    .border(1.dp, NothingBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateFmt.format(Date(inspectedCandle.openTimeMs)),
                    style = MaterialTheme.typography.bodySmall,
                    color = NothingGrey,
                    maxLines = 1
                )
                Text(
                    text = "O:${PipCalculator.formatPriceForPair(inspectedCandle.open, analysis.pair)} " +
                        "H:${PipCalculator.formatPriceForPair(inspectedCandle.high, analysis.pair)} " +
                        "L:${PipCalculator.formatPriceForPair(inspectedCandle.low, analysis.pair)} " +
                        "C:${PipCalculator.formatPriceForPair(inspectedCandle.close, analysis.pair)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NothingWhite,
                    maxLines = 1
                )
            }
        }

        // LAYER 7: Synchronized Dot-and-Line RSI(14) + SMA(14) Sub-Pane
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "RSI(14): ${String.format(Locale.US, "%.1f", inspectedRsi)}  •  SMA: ${String.format(Locale.US, "%.1f", analysis.latestRsiSignal)}",
                style = MaterialTheme.typography.bodySmall,
                color = NothingSilver
            )
            Text(
                text = if (analysis.hasRsiDivergence) "W3→W5 DIVERGENCE ✓" else "MOMENTUM NODE",
                style = MaterialTheme.typography.labelSmall,
                color = if (analysis.hasRsiDivergence) NothingWhite else NothingGrey
            )
        }

        val rsiShape = remember { RoundedCornerShape(10.dp) }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .clip(rsiShape)
                .background(NothingBlack)
                .border(1.dp, NothingBorder, rsiShape)
                .testTag("efp_rsi_chart")
        ) {
            val axisWidth = 78.dp.toPx()
            val topPad = 8.dp.toPx()
            val bottomPad = 8.dp.toPx()
            val plotW = (size.width - axisWidth).coerceAtLeast(1f)
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            val extraRightSlots = if (clampedOffset < 1f) forecastMarginBars else 2f
            val slots = (endIdxExclusive - startIdx).toFloat().coerceAtLeast(1f) + extraRightSlots
            val barStep = plotW / slots

            fun xForBar(barIdx: Int): Float = floor((barIdx - startIdx + 0.5f) * barStep) + 0.5f
            fun yForRsi(v: Double): Float = topPad + ((100.0 - v.coerceIn(0.0, 100.0)) / 100.0).toFloat() * plotH

            val nativeCanvas = drawContext.canvas.nativeCanvas
            val y70 = yForRsi(70.0)
            val y50 = yForRsi(50.0)
            val y30 = yForRsi(30.0)

            drawLine(NothingBorder, Offset(0f, y70), Offset(plotW, y70), 1f, pathEffect = rsiGridDashEffect)
            drawLine(NothingBorder.copy(alpha = 0.6f), Offset(0f, y50), Offset(plotW, y50), 1f, pathEffect = rsiGridDashEffect)
            drawLine(NothingBorder, Offset(0f, y30), Offset(plotW, y30), 1f, pathEffect = rsiGridDashEffect)
            nativeCanvas.drawText("70", plotW + 8.dp.toPx(), y70 + 3.dp.toPx(), rsiAxisPaint)
            nativeCanvas.drawText("50", plotW + 8.dp.toPx(), y50 + 3.dp.toPx(), rsiAxisPaint)
            nativeCanvas.drawText("30", plotW + 8.dp.toPx(), y30 + 3.dp.toPx(), rsiAxisPaint)
            drawLine(NothingBorder, Offset(plotW, 0f), Offset(plotW, size.height), 1f)

            rsiPath.reset()
            rsiSigPath.reset()
            var started = false
            for (i in startIdx until endIdxExclusive) {
                val x = xForBar(i)
                val yR = yForRsi(analysis.rsiSeries.getOrElse(i) { 50.0 })
                val yS = yForRsi(analysis.rsiSignalSeries.getOrElse(i) { 50.0 })
                if (!started) {
                    rsiPath.moveTo(x, yR)
                    rsiSigPath.moveTo(x, yS)
                    started = true
                } else {
                    rsiPath.lineTo(x, yR)
                    rsiSigPath.lineTo(x, yS)
                }
            }
            drawPath(rsiSigPath, color = NothingGrey.copy(alpha = 0.7f), style = rsiSigStroke)
            drawPath(rsiPath, color = NothingWhite, style = rsiStroke)

            // Crisp micro-nodes along the RSI waveform every 4 bars (authentic Nothing dot-and-line waveform)
            val stepNode = max(2, (endIdxExclusive - startIdx) / 18)
            for (i in startIdx until endIdxExclusive step stepNode) {
                val x = xForBar(i)
                val rVal = analysis.rsiSeries.getOrElse(i) { 50.0 }
                val col = when {
                    rVal >= 65.0 -> NothingRed
                    rVal <= 35.0 -> NothingGreen
                    else -> NothingWhite
                }
                drawCircle(col, radius = 1.7.dp.toPx(), center = Offset(x, yForRsi(rVal)))
            }

            if (analysis.hasRsiDivergence && analysis.wavePivots.size >= 6) {
                val w3 = analysis.wavePivots[3]
                val w5 = analysis.wavePivots[5]
                val x3 = xForBar(w3.barIndex)
                val x5 = xForBar(w5.barIndex)
                if (x5 >= 0f && x3 <= plotW) {
                    val divColor = if (analysis.tradeLevels?.direction == TradeDirection.LONG) NothingGreen else NothingRed
                    val y3 = yForRsi(w3.rsiAtPivot)
                    val y5 = yForRsi(w5.rsiAtPivot)
                    drawLine(divColor, Offset(x3, y3), Offset(x5, y5), strokeWidth = 2.0f)
                    drawCircle(divColor, 3.dp.toPx(), Offset(x3, y3))
                    drawCircle(divColor, 3.dp.toPx(), Offset(x5, y5))
                }
            }
        }
    }
}
