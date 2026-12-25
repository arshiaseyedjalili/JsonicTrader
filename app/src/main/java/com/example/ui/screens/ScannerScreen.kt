package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.quant.CoinAnalysis
import com.example.quant.PipCalculator
import com.example.quant.PredictionTrackStatus
import com.example.quant.SetupGrade
import com.example.quant.TradeDirection
import com.example.quant.WavePositionPhase
import com.example.ui.CandleCountdownState
import com.example.ui.DirectionFilter
import com.example.ui.EfpUiState
import com.example.ui.GradeFilter
import com.example.ui.SortOption
import com.example.ui.components.CyberQuantBotBanner
import com.example.ui.components.DottedActiveArcGraphic
import com.example.ui.components.GreenNodeRingGraphic
import com.example.ui.components.LegPowerDualBar
import com.example.ui.components.PixelBadge
import com.example.ui.components.PixelButton
import com.example.ui.components.PixelChip
import com.example.ui.components.PixelPanel
import com.example.ui.components.PixelScoreBar
import com.example.ui.components.ScannerShimmerSkeleton
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingBorderBright
import com.example.ui.theme.NothingCharcoal
import com.example.ui.theme.NothingElevated
import com.example.ui.theme.NothingGreen
import com.example.ui.theme.NothingGrey
import com.example.ui.theme.NothingMuted
import com.example.ui.theme.NothingRed
import com.example.ui.theme.NothingRedDark
import com.example.ui.theme.NothingSilver
import com.example.ui.theme.NothingSurface
import com.example.ui.theme.NothingWhite
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * SCREEN 2: JsonicTrader Market Scanner (4H Exclusive Neural Engine // Nothing OS Point-and-Line System)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScannerScreen(
    uiState: EfpUiState,
    countdownFlow: StateFlow<CandleCountdownState>,
    onSelectCoin: (String) -> Unit,
    onToggleActivation: (String) -> Unit,
    onRescan: () -> Unit,
    onDirectionFilter: (DirectionFilter) -> Unit,
    onGradeFilter: (GradeFilter) -> Unit,
    onToggleRsiDiv: () -> Unit,
    onToggleActivatedOnly: () -> Unit,
    onCycleSort: (SortOption) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("scanner_list"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Section A1: Nothing OS Neural Bot Banner + Red "BINANCE LIVE" Badge + Dotted 4H Close Countdown
        item(key = "bot_banner") {
            CyberQuantBotBanner(
                mood = uiState.botMood,
                title = uiState.botHeadline,
                message = uiState.botMessage,
                countdownFlow = countdownFlow,
                sourceBadge = uiState.dataSource.uppercase(Locale.US)
            )
        }

        // Section A2: 4 Discrete Squircle KPI Node-Cards + 4H-Exclusive Engine Strip & Rescan
        item(key = "kpi_header") {
            val totalPairs = uiState.analyses.size.coerceAtLeast(20)
            val activeFrac = (uiState.activatedSymbols.size.toFloat() / totalPairs.toFloat()).coerceIn(0f, 1f)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    KpiNodeCard(
                        label = "LONGS",
                        value = uiState.classALongCount.toString(),
                        modifier = Modifier.weight(1f),
                        graphic = {
                            GreenNodeRingGraphic(active = uiState.classALongCount > 0)
                        }
                    )
                    KpiNodeCard(
                        label = "SHORTS",
                        value = uiState.classAShortCount.toString(),
                        modifier = Modifier.weight(1f),
                        graphic = {
                            RedNodeDotGraphic(active = uiState.classAShortCount > 0)
                        }
                    )
                    KpiNodeCard(
                        label = "TOP PAIR",
                        value = uiState.topPair?.pair?.base ?: "--",
                        modifier = Modifier.weight(1f),
                        graphic = null
                    )
                    KpiNodeCard(
                        label = "ACTIVE",
                        value = "${uiState.activatedSymbols.size}/$totalPairs",
                        modifier = Modifier.weight(1f),
                        graphic = {
                            DottedActiveArcGraphic(fraction = activeFrac)
                        }
                    )
                }

                // 4H-Exclusive Status Strip + Point-and-Line RESCAN Button (Zero 1H/15M controls)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(NothingCharcoal)
                            .drawWithCache {
                                val r = size.height / 2f
                                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f)
                                val stroke = Stroke(width = 1.dp.toPx(), pathEffect = dash)
                                onDrawBehind {
                                    drawRoundRect(
                                        color = NothingBorderBright,
                                        topLeft = Offset(0.5f, 0.5f),
                                        size = Size(size.width - 1f, size.height - 1f),
                                        cornerRadius = CornerRadius(r, r),
                                        style = stroke
                                    )
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("tf_4h_locked_badge"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Canvas(modifier = Modifier.size(7.dp)) {
                            drawCircle(NothingGreen, radius = size.minDimension / 2f)
                        }
                        Text(
                            text = "4H ENGINE",
                            style = MaterialTheme.typography.labelLarge,
                            color = NothingWhite
                        )
                        Text(
                            text = "• 1D MACRO",
                            style = MaterialTheme.typography.labelSmall,
                            color = NothingGrey
                        )
                    }

                    val rescanShape = remember { RoundedCornerShape(999.dp) }
                    Box(
                        modifier = Modifier
                            .testTag("rescan_button")
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(enabled = !uiState.isScanning, onClick = onRescan)
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(rescanShape)
                                .background(NothingCharcoal)
                                .drawWithCache {
                                    val r = size.height / 2f
                                    val stroke = Stroke(width = 1.dp.toPx())
                                    onDrawBehind {
                                        drawRoundRect(
                                            color = if (uiState.isScanning) NothingGreen else NothingWhite.copy(alpha = 0.78f),
                                            topLeft = Offset(0.5f, 0.5f),
                                            size = Size(size.width - 1f, size.height - 1f),
                                            cornerRadius = CornerRadius(r, r),
                                            style = stroke
                                        )
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (uiState.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 1.8.dp,
                                    color = NothingGreen
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(id = R.string.cd_rescan),
                                    tint = NothingWhite,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = if (uiState.isScanning) "SYNCING" else "RESCAN",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.isScanning) NothingGreen else NothingWhite
                            )
                        }
                    }
                }
            }
        }

        // Sticky Capsule Filter & Confidence-Sort Bar (ALL solid white, LONG green, SHORT red)
        stickyHeader(key = "filter_bar_sticky") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NothingBlack.copy(alpha = 0.96f))
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DirectionFilter.entries.forEach { dir ->
                    val col = when (dir) {
                        DirectionFilter.LONG -> NothingGreen
                        DirectionFilter.SHORT -> NothingRed
                        DirectionFilter.ALL -> NothingWhite
                    }
                    PixelChip(
                        label = dir.label,
                        selected = uiState.directionFilter == dir,
                        onClick = { onDirectionFilter(dir) },
                        activeColor = col,
                        solidWhenSelected = dir == DirectionFilter.ALL,
                        tag = "filter_dir_${dir.name.lowercase(Locale.US)}"
                    )
                }
                val nextGrade = when (uiState.gradeFilter) {
                    GradeFilter.ALL -> GradeFilter.CLASS_A_AND_B
                    GradeFilter.CLASS_A_AND_B -> GradeFilter.CLASS_A_ONLY
                    GradeFilter.CLASS_A_ONLY -> GradeFilter.ALL
                }
                PixelChip(
                    label = "GRADE: ${uiState.gradeFilter.label}",
                    selected = uiState.gradeFilter != GradeFilter.ALL,
                    onClick = { onGradeFilter(nextGrade) },
                    activeColor = NothingWhite,
                    tag = "filter_grade"
                )
                PixelChip(
                    label = "RSI DIV",
                    selected = uiState.rsiDivOnly,
                    onClick = onToggleRsiDiv,
                    activeColor = NothingGreen,
                    tag = "filter_rsi_div"
                )
                PixelChip(
                    label = "ACTIVE",
                    selected = uiState.activatedOnly,
                    onClick = onToggleActivatedOnly,
                    activeColor = NothingWhite,
                    tag = "filter_active_only"
                )
                val nextSort = SortOption.entries[(uiState.sortOption.ordinal + 1) % SortOption.entries.size]
                PixelChip(
                    label = "SORT: ${uiState.sortOption.label}",
                    selected = true,
                    onClick = { onCycleSort(nextSort) },
                    activeColor = NothingSilver,
                    tag = "sort_cycle"
                )
            }
        }

        // Offline / Simulation Notice Banner
        if (uiState.errorMessage != null) {
            item(key = "error_banner") {
                PixelPanel(
                    borderColor = NothingRed,
                    accentCornerColor = NothingRed,
                    backgroundColor = NothingSurface,
                    glowEnabled = true
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = NothingWhite,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        PixelButton(
                            text = "RETRY",
                            onClick = onRescan,
                            accentColor = NothingWhite,
                            textColor = NothingBlack,
                            tag = "retry_scan_button"
                        )
                    }
                }
            }
        }

        // Loading Skeleton or Empty Filter State
        if (uiState.isScanning && uiState.analyses.isEmpty()) {
            item(key = "loading_skeleton") {
                ScannerShimmerSkeleton()
            }
        } else if (uiState.filteredAnalyses.isEmpty() && !uiState.isScanning) {
            item(key = "empty_filter") {
                PixelPanel(borderColor = NothingBorderBright) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "NO 4H SETUPS MATCH ACTIVE FILTERS",
                            style = MaterialTheme.typography.labelLarge,
                            color = NothingSilver
                        )
                        PixelButton(
                            text = "RESET FILTERS",
                            onClick = {
                                onDirectionFilter(DirectionFilter.ALL)
                                onGradeFilter(GradeFilter.ALL)
                                if (uiState.rsiDivOnly) onToggleRsiDiv()
                                if (uiState.activatedOnly) onToggleActivatedOnly()
                            },
                            accentColor = NothingWhite,
                            textColor = NothingWhite,
                            filled = false,
                            tag = "reset_filters_button"
                        )
                    }
                }
            }
        }

        // Section B: Ranked Confidence-Sorted 4H Market Cards
        itemsIndexed(
            items = uiState.filteredAnalyses,
            key = { _, item -> item.pair.symbol }
        ) { index, analysis ->
            val isActivated = uiState.activatedSymbols.contains(analysis.pair.symbol)
            CoinScannerCard(
                rank = index + 1,
                analysis = analysis,
                isActivated = isActivated,
                onClick = { onSelectCoin(analysis.pair.symbol) },
                onToggleActivate = { onToggleActivation(analysis.pair.symbol) }
            )
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun KpiNodeCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    graphic: (@Composable () -> Unit)? = null
) {
    PixelPanel(
        modifier = modifier,
        borderColor = NothingBorderBright,
        accentCornerColor = NothingMuted,
        backgroundColor = NothingCharcoal,
        cornerRadius = 11.dp,
        showCrosshairs = true,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = NothingGrey,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    color = NothingWhite,
                    maxLines = 1
                )
                if (graphic != null) {
                    graphic()
                }
            }
        }
    }
}

@Composable
private fun RedNodeDotGraphic(active: Boolean) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val c = Offset(size.width * 0.65f, size.height * 0.35f)
        val col = if (active) NothingRed else NothingRedDark.copy(alpha = 0.7f)
        drawCircle(col.copy(alpha = 0.25f), radius = 5.dp.toPx(), center = c)
        drawCircle(col, radius = 2.6.dp.toPx(), center = c)
    }
}

@Composable
private fun CoinScannerCard(
    rank: Int,
    analysis: CoinAnalysis,
    isActivated: Boolean,
    onClick: () -> Unit,
    onToggleActivate: () -> Unit
) {
    val direction = analysis.tradeLevels?.direction ?: TradeDirection.NEUTRAL
    val isClassA = analysis.grade == SetupGrade.CLASS_A
    val isInvalidated = analysis.waveContext.phase == WavePositionPhase.INVALIDATED

    val dirColor = when (direction) {
        TradeDirection.LONG -> NothingGreen
        TradeDirection.SHORT -> NothingRed
        TradeDirection.NEUTRAL -> NothingGrey
    }
    val railColor = when {
        isInvalidated -> NothingRedDark
        isClassA && direction == TradeDirection.LONG -> NothingGreen
        isClassA && direction == TradeDirection.SHORT -> NothingRed
        else -> null
    }
    val cardBorder = when {
        isInvalidated -> NothingRedDark
        isClassA -> NothingBorderBright
        else -> NothingBorder
    }

    val changeColor = if (analysis.change24hPct >= 0.0) NothingGreen else NothingRed
    val phaseCol = when (analysis.waveContext.phase) {
        WavePositionPhase.MID_WAVE_TRIGGERED -> NothingGreen
        WavePositionPhase.AT_REVERSAL_PIVOT -> NothingWhite
        WavePositionPhase.APPROACHING_PRZ -> NothingSilver
        WavePositionPhase.MID_WAVE_EXTENDED -> NothingGrey
        WavePositionPhase.INVALIDATED -> NothingRed
    }
    val confCol = when {
        analysis.reliability.confidenceScore >= 75.0 -> NothingWhite
        analysis.reliability.confidenceScore >= 55.0 -> NothingSilver
        else -> NothingGrey
    }

    PixelPanel(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("coin_card_${analysis.pair.base.lowercase(Locale.US)}")
            .clickable(onClick = onClick),
        borderColor = cardBorder,
        accentCornerColor = if (isClassA && !isInvalidated) dirColor else NothingGrey,
        backgroundColor = NothingCharcoal,
        signalRailColor = railColor,
        glowEnabled = isClassA && !isInvalidated,
        cornerRadius = 14.dp,
        showCrosshairs = true,
        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Row 1: #01 + Symbol + Grade/Dir Pills + Live Price/% + 48dp Star
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(NothingSurface)
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "#%02d", rank),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (rank <= 3) NothingWhite else NothingGrey
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = analysis.pair.base,
                            style = MaterialTheme.typography.headlineSmall,
                            color = NothingWhite
                        )
                        Text(
                            text = "/USDT",
                            style = MaterialTheme.typography.bodySmall,
                            color = NothingGrey
                        )
                        PixelBadge(
                            text = analysis.grade.shortLabel,
                            color = if (isClassA) NothingWhite else NothingGrey
                        )
                        if (direction != TradeDirection.NEUTRAL && !isInvalidated) {
                            PixelBadge(text = direction.name, color = dirColor)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        PixelBadge(text = analysis.reliability.badgeText, color = confCol)
                        PixelBadge(text = analysis.waveContext.phase.shortLabel, color = phaseCol)
                        if (analysis.isSignalLocked) {
                            PixelBadge(text = "LOCKED", color = NothingWhite)
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = PipCalculator.formatPriceForPair(analysis.lastPrice, analysis.pair),
                        style = MaterialTheme.typography.titleSmall,
                        color = NothingWhite
                    )
                    Text(
                        text = PipCalculator.formatPct(analysis.change24hPct),
                        style = MaterialTheme.typography.labelMedium,
                        color = changeColor
                    )
                }

                IconButton(
                    onClick = onToggleActivate,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("activate_coin_${analysis.pair.base.lowercase(Locale.US)}")
                ) {
                    Icon(
                        imageVector = if (isActivated) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = stringResource(id = R.string.cd_toggle_active),
                        tint = if (isActivated) NothingGreen else NothingGrey
                    )
                }
            }

            // Row 2: EFP Score + 1D Macro + Structure / Power Alert + Dense Micro-Dot Score Bar
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "EFP ${analysis.score.totalScore.toInt()}/100",
                            style = MaterialTheme.typography.labelMedium,
                            color = NothingWhite
                        )
                        val macroCol = when {
                            analysis.macroDaily.isAlignedWithSetup -> NothingGreen
                            analysis.macroDaily.badgeLabel.contains("COUNTER") -> NothingSilver
                            else -> NothingGrey
                        }
                        Text(
                            text = "• ${analysis.macroDaily.badgeLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = macroCol
                        )
                    }
                    if (analysis.buyAlertCond || analysis.sellAlertCond) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = if (analysis.buyAlertCond) NothingGreen else NothingRed,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = analysis.alertLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (analysis.buyAlertCond) NothingGreen else NothingRed,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        val stCol = when (analysis.waveContext.status) {
                            PredictionTrackStatus.VERIFIED_HIT, PredictionTrackStatus.TRACKING_FAVORABLE -> NothingGreen
                            PredictionTrackStatus.FAILED_INVALIDATED -> NothingRed
                            else -> NothingGrey
                        }
                        Text(
                            text = "${analysis.elliottAudit.structureType.shortLabel} • ${analysis.waveContext.status.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = stCol,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                PixelScoreBar(
                    score = analysis.score.totalScore,
                    height = 6.dp,
                    accentColor = if (direction == TradeDirection.SHORT) NothingRed else NothingGreen
                )
            }

            // Row 3: Recessed Dark Strip with Dense Green/Red Dot Volume Bars + PRZ % + R:R
            val tl = analysis.tradeLevels
            val fib = analysis.fib
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(NothingBlack)
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LegPowerDualBar(
                    buyPrev = analysis.bPrev,
                    buyCurr = analysis.bCurr,
                    sellPrev = analysis.sPrev,
                    sellCurr = analysis.sCurr,
                    modifier = Modifier.weight(1.4f)
                )
                Column(
                    modifier = Modifier.weight(0.68f),
                    horizontalAlignment = Alignment.End
                ) {
                    val przText = fib?.let {
                        if (it.przDistPct <= 2.5) "IN PRZ" else "${String.format(Locale.US, "%.1f", it.przDistPct)}% PRZ"
                    } ?: "--"
                    Text(
                        text = przText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if ((fib?.przDistPct ?: 99.0) <= 2.5) NothingGreen else NothingGrey
                    )
                    Text(
                        text = tl?.let { "R:R 1:${String.format(Locale.US, "%.1f", it.rr1)}" } ?: "--",
                        style = MaterialTheme.typography.labelMedium,
                        color = NothingWhite
                    )
                }
            }
        }
    }
}
