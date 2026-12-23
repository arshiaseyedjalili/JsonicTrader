package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.TradePositionEntity
import com.example.data.local.TradeStatus
import com.example.quant.PipCalculator
import com.example.quant.Top20Pairs
import com.example.quant.TradeDirection
import com.example.ui.CoinPerformanceRow
import com.example.ui.EfpUiState
import com.example.ui.components.PipEquityCurveChart
import com.example.ui.components.PixelBadge
import com.example.ui.components.PixelButton
import com.example.ui.components.PixelPanel
import com.example.ui.components.TradeTelemetryRail
import com.example.ui.components.WinRatePixelArc
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingBorderBright
import com.example.ui.theme.NothingCharcoal
import com.example.ui.theme.NothingGreen
import com.example.ui.theme.NothingGrey
import com.example.ui.theme.NothingRed
import com.example.ui.theme.NothingSilver
import com.example.ui.theme.NothingSurface
import com.example.ui.theme.NothingWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PositionsScreen(
    uiState: EfpUiState,
    onOpenCoin: (String) -> Unit,
    onClosePosition: (TradePositionEntity, TradeStatus?) -> Unit,
    onDeleteTrade: (Long) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val perf = uiState.performance
    val dateFmt = remember { SimpleDateFormat("MMM dd HH:mm", Locale.US) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("positions_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section E1: Performance Hub
        item(key = "perf_summary") {
            val heroCol = if (perf.netRealizedPips >= 0.0) NothingGreen else NothingRed
            PixelPanel(
                borderColor = NothingBorderBright,
                accentCornerColor = heroCol,
                backgroundColor = NothingCharcoal,
                glowEnabled = perf.totalClosed > 0
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "PERFORMANCE HUB",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NothingWhite
                                )
                                uiState.auth.currentUserEmail?.let { email ->
                                    PixelBadge(text = email.substringBefore("@").uppercase(Locale.US), color = NothingGreen)
                                }
                            }
                            Text(
                                text = PipCalculator.formatPips(perf.netRealizedPips),
                                style = MaterialTheme.typography.displaySmall,
                                color = heroCol
                            )
                            Text(
                                text = "OPEN: ${PipCalculator.formatPips(perf.openUnrealizedPips)}  •  AVG ${String.format(Locale.US, "%+.2fR", perf.avgRR)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NothingSilver
                            )
                        }
                        WinRatePixelArc(
                            winRatePct = perf.winRatePct,
                            wins = perf.wins,
                            losses = perf.losses
                        )
                    }
                    PipEquityCurveChart(curvePoints = perf.cumulativePipCurve)
                }
            }
        }

        // Section E2: Active Open Positions
        item(key = "open_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ACTIVE POSITIONS (${uiState.openPositions.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = NothingWhite
                )
                val resolvedAudits = uiState.predictionAudits.filter { it.outcome.isResolved }
                if (resolvedAudits.isNotEmpty()) {
                    val acc = resolvedAudits.count { it.outcome.isAccurate }
                    PixelBadge(text = "4H AUDIT $acc/${resolvedAudits.size}", color = NothingGreen)
                }
            }
        }

        if (uiState.openPositions.isEmpty()) {
            item(key = "empty_open") {
                PixelPanel(borderColor = NothingBorder) {
                    Text(
                        text = stringResource(id = R.string.empty_positions),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NothingSilver
                    )
                }
            }
        } else {
            items(uiState.openPositions, key = { "open_${it.id}" }) { pos ->
                OpenPositionCard(
                    position = pos,
                    onOpenCoin = { onOpenCoin(pos.symbol) },
                    onCloseMarket = { onClosePosition(pos, null) },
                    onBookTp1 = { onClosePosition(pos, TradeStatus.WIN_TP1) }
                )
            }
        }

        // Section E3: Closed Trade Journal
        item(key = "closed_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TRADE JOURNAL (${uiState.closedPositions.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = NothingWhite
                )
                if (uiState.closedPositions.isNotEmpty()) {
                    Text(
                        text = "CLEAR LOG",
                        style = MaterialTheme.typography.labelLarge,
                        color = NothingRed,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(onClick = onClearHistory)
                            .padding(horizontal = 8.dp, vertical = 14.dp)
                            .testTag("clear_history_button")
                    )
                }
            }
        }

        if (uiState.closedPositions.isEmpty()) {
            item(key = "empty_closed") {
                PixelPanel(borderColor = NothingBorder) {
                    Text(
                        text = stringResource(id = R.string.empty_history),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NothingSilver
                    )
                }
            }
        } else {
            items(uiState.closedPositions, key = { "closed_${it.id}" }) { trade ->
                ClosedTradeCard(
                    trade = trade,
                    dateFmt = dateFmt,
                    onOpenCoin = { onOpenCoin(trade.symbol) },
                    onDelete = { onDeleteTrade(trade.id) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun OpenPositionCard(
    position: TradePositionEntity,
    onOpenCoin: () -> Unit,
    onCloseMarket: () -> Unit,
    onBookTp1: () -> Unit
) {
    val pair = Top20Pairs.bySymbol(position.symbol)
    val isProfit = position.realizedPips >= 0.0
    val pnlCol = if (isProfit) NothingGreen else NothingRed
    val dirCol = if (position.direction == TradeDirection.LONG) NothingGreen else NothingRed

    PixelPanel(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenCoin)
            .testTag("open_pos_${position.id}"),
        borderColor = pnlCol.copy(alpha = 0.7f),
        accentCornerColor = pnlCol,
        backgroundColor = NothingCharcoal,
        signalRailColor = pnlCol,
        glowEnabled = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(text = position.symbol, style = MaterialTheme.typography.headlineSmall, color = NothingWhite)
                    PixelBadge(text = position.direction.name, color = dirCol)
                    PixelBadge(text = "4H", color = NothingWhite)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = PipCalculator.formatPips(position.realizedPips),
                        style = MaterialTheme.typography.headlineSmall,
                        color = pnlCol
                    )
                    Text(
                        text = "${PipCalculator.formatPct(position.realizedPct)}  •  ${String.format(Locale.US, "%+.2fR", position.realizedRR)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = pnlCol
                    )
                }
            }

            if (position.tp1Reached || position.tp2Reached || position.breakevenArmed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (position.breakevenArmed) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(NothingGreen.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Shield, contentDescription = null, tint = NothingGreen, modifier = Modifier.size(12.dp))
                            Text("AUTO-BE SHIELD", style = MaterialTheme.typography.labelSmall, color = NothingGreen)
                        }
                    }
                    if (position.tp1Reached) PixelBadge(text = "TP1 HIT", color = NothingGreen)
                    if (position.tp2Reached) PixelBadge(text = "TP2 HIT", color = NothingWhite)
                }
            }

            TradeTelemetryRail(
                direction = position.direction,
                hardInv = position.hardInvalidationPrice,
                sl1 = position.sl1Price,
                entry = position.entryPrice,
                currentPrice = position.currentOrClosePrice,
                tp1 = position.tp1Price,
                tp2 = position.tp2Price,
                tp3 = position.tp3Price,
                tp1Reached = position.tp1Reached,
                tp2Reached = position.tp2Reached,
                breakevenArmed = position.breakevenArmed
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(NothingBlack)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiniStat("ENTRY", PipCalculator.formatPriceForPair(position.entryPrice, pair), NothingWhite)
                MiniStat("LIVE", PipCalculator.formatPriceForPair(position.currentOrClosePrice, pair), NothingSilver)
                MiniStat(
                    label = if (position.breakevenArmed) "BE STOP" else "SL1",
                    value = PipCalculator.formatPriceForPair(position.effectiveStopPrice, pair),
                    color = if (position.breakevenArmed) NothingGreen else NothingRed
                )
                MiniStat("TP1", PipCalculator.formatPriceForPair(position.tp1Price, pair), NothingGreen)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelButton(
                    text = "CLOSE AT MARKET",
                    onClick = onCloseMarket,
                    accentColor = if (isProfit) NothingGreen else NothingRed,
                    textColor = NothingWhite,
                    modifier = Modifier.weight(1f),
                    tag = "close_market_${position.id}"
                )
                val tp1Hit = (position.direction == TradeDirection.LONG && position.currentOrClosePrice >= position.tp1Price) ||
                    (position.direction == TradeDirection.SHORT && position.currentOrClosePrice <= position.tp1Price)
                if (tp1Hit) {
                    PixelButton(
                        text = "LOCK TP1",
                        onClick = onBookTp1,
                        accentColor = NothingWhite,
                        textColor = NothingBlack,
                        tag = "lock_tp1_${position.id}"
                    )
                }
            }
        }
    }
}

@Composable
private fun ClosedTradeCard(
    trade: TradePositionEntity,
    dateFmt: SimpleDateFormat,
    onOpenCoin: () -> Unit,
    onDelete: () -> Unit
) {
    val pair = Top20Pairs.bySymbol(trade.symbol)
    val col = if (trade.status.isWin) NothingGreen else NothingRed

    PixelPanel(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenCoin),
        borderColor = NothingBorder,
        accentCornerColor = col,
        backgroundColor = NothingCharcoal,
        signalRailColor = col,
        contentPadding = PaddingValues(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(text = trade.symbol, style = MaterialTheme.typography.titleSmall, color = NothingWhite)
                    PixelBadge(text = trade.direction.name, color = if (trade.direction == TradeDirection.LONG) NothingGreen else NothingRed)
                    PixelBadge(text = trade.status.label, color = col)
                }
                Text(
                    text = "IN ${PipCalculator.formatPriceForPair(trade.entryPrice, pair)} → OUT ${PipCalculator.formatPriceForPair(trade.currentOrClosePrice, pair)} • ${dateFmt.format(Date(trade.closedAtMs ?: trade.openedAtMs))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NothingSilver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = PipCalculator.formatPips(trade.realizedPips),
                    style = MaterialTheme.typography.titleSmall,
                    color = col
                )
                Text(
                    text = "${PipCalculator.formatPct(trade.realizedPct)} (${String.format(Locale.US, "%+.2fR", trade.realizedRR)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = col
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete trade log",
                    tint = NothingGrey
                )
            }
        }
    }
}

@Composable
fun ActiveLabScreen(
    uiState: EfpUiState,
    onToggleActivate: (String) -> Unit,
    onOpenCoin: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = uiState.performance.perCoinRows
    val activeRows = rows.filter { it.isActivated }
    val activeNetPips = activeRows.sumOf { it.netPips }
    val activeTrades = activeRows.sumOf { it.closedTrades }
    val activeWins = activeRows.sumOf { it.wins }
    val activeWinRate = if (activeTrades > 0) activeWins * 100.0 / activeTrades else 0.0

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("active_lab_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "active_summary") {
            PixelPanel(
                borderColor = NothingBorderBright,
                accentCornerColor = NothingGreen,
                backgroundColor = NothingCharcoal,
                glowEnabled = true
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ACTIVE LAB // 4H PRIORITY ROSTER",
                        style = MaterialTheme.typography.titleLarge,
                        color = NothingWhite
                    )
                    Text(
                        text = "Pin priority 4H coins to your profile for focused scanning, background Class A notifications, and aggregated pip telemetry.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NothingSilver
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PerfMetricBox(
                            label = "ACTIVATED",
                            value = "${activeRows.size}/${rows.size}",
                            color = NothingWhite,
                            modifier = Modifier.weight(1f)
                        )
                        PerfMetricBox(
                            label = "NET PIPS",
                            value = PipCalculator.formatPips(activeNetPips),
                            color = if (activeNetPips >= 0.0) NothingGreen else NothingRed,
                            modifier = Modifier.weight(1f)
                        )
                        PerfMetricBox(
                            label = "WIN RATE",
                            value = "${String.format(Locale.US, "%.0f", activeWinRate)}%",
                            color = NothingGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (activeRows.isNotEmpty()) {
            item(key = "active_roster_header") {
                Text(
                    text = "MONITORED ACTIVE COINS (${activeRows.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = NothingGreen
                )
            }
            items(activeRows, key = { "active_card_${it.symbol}" }) { row ->
                CoinLabRowCard(
                    row = row,
                    onToggle = { onToggleActivate(row.symbol) },
                    onOpenChart = { onOpenCoin(row.symbol) }
                )
            }
        } else {
            item(key = "active_empty") {
                PixelPanel(borderColor = NothingBorder) {
                    Text(
                        text = stringResource(id = R.string.empty_active_coins),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NothingSilver
                    )
                }
            }
        }

        item(key = "all_20_selector_header") {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "4H WATCHLIST ROSTER (${rows.size} PAIRS)",
                style = MaterialTheme.typography.labelLarge,
                color = NothingSilver
            )
        }

        items(rows, key = { "roster_${it.symbol}" }) { row ->
            CoinLabRowCard(
                row = row,
                onToggle = { onToggleActivate(row.symbol) },
                onOpenChart = { onOpenCoin(row.symbol) }
            )
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}

@Composable
private fun CoinLabRowCard(
    row: CoinPerformanceRow,
    onToggle: () -> Unit,
    onOpenChart: () -> Unit
) {
    val pair = Top20Pairs.bySymbol(row.symbol)
    val pipCol = if (row.netPips >= 0.0) NothingGreen else NothingRed
    val dirCol = when (row.latestDirection) {
        TradeDirection.LONG -> NothingGreen
        TradeDirection.SHORT -> NothingRed
        TradeDirection.NEUTRAL -> NothingGrey
    }

    PixelPanel(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenChart),
        borderColor = if (row.isActivated) NothingGreen.copy(alpha = 0.6f) else NothingBorder,
        accentCornerColor = if (row.isActivated) NothingGreen else NothingGrey,
        backgroundColor = NothingCharcoal,
        cornerRadius = 12.dp,
        showCrosshairs = false,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (row.isActivated) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = null,
                tint = if (row.isActivated) NothingGreen else NothingGrey,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(text = row.symbol, style = MaterialTheme.typography.titleSmall, color = NothingWhite)
                    if (row.latestConfidence > 0.0) {
                        PixelBadge(text = "CONF ${row.latestConfidence.toInt()}%", color = NothingWhite)
                    }
                    if (row.latestDirection != TradeDirection.NEUTRAL) {
                        PixelBadge(text = "${row.latestDirection.name} ${row.latestScore.toInt()}", color = dirCol)
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Trades: ${row.closedTrades} closed / ${row.openTrades} open  •  Net: ${PipCalculator.formatPips(row.netPips)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.closedTrades > 0 || row.openTrades > 0) pipCol else NothingSilver
                )
            }
            Switch(
                checked = row.isActivated,
                onCheckedChange = { onToggle() },
                modifier = Modifier.testTag("lab_switch_${pair.base.lowercase(Locale.US)}"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = NothingBlack,
                    checkedTrackColor = NothingGreen,
                    uncheckedThumbColor = NothingGrey,
                    uncheckedTrackColor = NothingSurface
                )
            )
        }
    }
}

@Composable
private fun PerfMetricBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(NothingBlack)
            .padding(9.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = NothingGrey)
        Spacer(modifier = Modifier.height(3.dp))
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = color)
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = NothingGrey)
        Text(text = value, style = MaterialTheme.typography.bodySmall, color = color)
    }
}
