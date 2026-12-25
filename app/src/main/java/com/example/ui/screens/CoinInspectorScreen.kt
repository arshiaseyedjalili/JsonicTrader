package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PredictionAuditEntity
import com.example.data.remote.ExportAndWebhookHelper
import com.example.quant.CoinAnalysis
import com.example.quant.PipCalculator
import com.example.quant.TradeDirection
import com.example.quant.WavePositionPhase
import com.example.ui.CandleCountdownState
import com.example.ui.components.EfpInteractiveChart
import com.example.ui.components.IsolatedCandleCountdownBar
import com.example.ui.components.PixelBadge
import com.example.ui.components.PixelButton
import com.example.ui.components.PixelChip
import com.example.ui.components.PixelPanel
import com.example.ui.components.PixelScoreBar
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingBorderBright
import com.example.ui.theme.NothingCharcoal
import com.example.ui.theme.NothingElevated
import com.example.ui.theme.NothingGreen
import com.example.ui.theme.NothingGrey
import com.example.ui.theme.NothingRed
import com.example.ui.theme.NothingRedDark
import com.example.ui.theme.NothingSilver
import com.example.ui.theme.NothingSurface
import com.example.ui.theme.NothingWhite
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * SCREEN 3: Advanced Wave Chart & 4H Trade Setup Inspector (Nothing OS Point-and-Line System).
 * Historical Backtest UI has been strictly removed per platform scope.
 */
@Composable
fun CoinInspectorScreen(
    analysis: CoinAnalysis,
    isActivated: Boolean,
    openPositionCountForCoin: Int,
    activeBreakevenStop: Double?,
    autoBreakevenOnTp1: Boolean,
    countdownFlow: StateFlow<CandleCountdownState>,
    coinAudits: List<PredictionAuditEntity>,
    isSendingWebhook: Boolean,
    onBack: () -> Unit,
    onToggleActivate: () -> Unit,
    onConfirmPosition: (CoinAnalysis) -> Unit,
    onSendWebhook: (CoinAnalysis) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var showConfirmDialog by remember { mutableStateOf(false) }

    val tl = analysis.tradeLevels
    val dir = tl?.direction ?: TradeDirection.NEUTRAL
    val dirColor = when (dir) {
        TradeDirection.LONG -> NothingGreen
        TradeDirection.SHORT -> NothingRed
        TradeDirection.NEUTRAL -> NothingWhite
    }
    val changeColor = if (analysis.change24hPct >= 0.0) NothingGreen else NothingRed

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("coin_inspector_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Header + Isolated Dotted 4H Close Countdown
        item(key = "inspector_header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("inspector_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(id = R.string.cd_back),
                            tint = NothingWhite
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = analysis.pair.symbol,
                                style = MaterialTheme.typography.headlineSmall,
                                color = NothingWhite
                            )
                            PixelBadge(text = "4H", color = NothingWhite)
                            PixelBadge(
                                text = analysis.macroDaily.badgeLabel,
                                color = if (analysis.macroDaily.isAlignedWithSetup) NothingGreen else NothingSilver
                            )
                            if (analysis.isSignalLocked) {
                                PixelBadge(text = "LOCKED", color = NothingGreen)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = PipCalculator.formatPriceForPair(analysis.lastPrice, analysis.pair),
                                style = MaterialTheme.typography.labelMedium,
                                color = NothingWhite
                            )
                            Text(
                                text = PipCalculator.formatPct(analysis.change24hPct),
                                style = MaterialTheme.typography.labelMedium,
                                color = changeColor
                            )
                            Text(
                                text = "• Scale ${String.format(Locale.US, "%.2f", analysis.effectiveSlopeScale)} • ${analysis.reliability.badgeText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NothingGrey,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleActivate,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("inspector_activate_button")
                    ) {
                        Icon(
                            imageVector = if (isActivated) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = stringResource(id = R.string.cd_toggle_active),
                            tint = if (isActivated) NothingGreen else NothingGrey
                        )
                    }
                }
                IsolatedCandleCountdownBar(
                    countdownFlow = countdownFlow,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        // 2. Point-and-Line Generative Candlestick + Wave Constellation + Neural PRZ Mesh + RSI(14)
        item(key = "interactive_chart") {
            EfpInteractiveChart(
                analysis = analysis,
                activeBreakevenStop = activeBreakevenStop
            )
        }

        // 3. Mid-Wave Trigger & Verification Squircle Card
        item(key = "mid_wave_tracker") {
            val wc = analysis.waveContext
            val rel = analysis.reliability
            val phaseColor = when (wc.phase) {
                WavePositionPhase.MID_WAVE_TRIGGERED -> NothingGreen
                WavePositionPhase.AT_REVERSAL_PIVOT -> NothingWhite
                WavePositionPhase.APPROACHING_PRZ -> NothingSilver
                WavePositionPhase.MID_WAVE_EXTENDED -> NothingGrey
                WavePositionPhase.INVALIDATED -> NothingRed
            }
            PixelPanel(
                borderColor = NothingBorderBright,
                accentCornerColor = phaseColor,
                backgroundColor = NothingCharcoal,
                glowEnabled = wc.phase == WavePositionPhase.MID_WAVE_TRIGGERED
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MID-WAVE TRIGGER & VERIFICATION",
                            style = MaterialTheme.typography.labelLarge,
                            color = NothingWhite
                        )
                        PixelBadge(text = rel.badgeText, color = NothingWhite)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${wc.phase.shortLabel} • ${wc.status.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = phaseColor
                        )
                        Text(
                            text = "TRIG: ${PipCalculator.formatPriceForPair(wc.triggerPrice, analysis.pair)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NothingSilver
                        )
                    }

                    // Micro-Dot Wave Progress Track (P5 0% -> TP2 100%)
                    val progressFrac = (wc.waveProgressPct / 100.0).toFloat().coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("P5 PIVOT (0%)", style = MaterialTheme.typography.labelSmall, color = NothingGrey)
                            Text(
                                "WAVE PROGRESS: ${String.format(Locale.US, "%.0f", wc.waveProgressPct)}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = phaseColor
                            )
                            Text("TP2 (100%)", style = MaterialTheme.typography.labelSmall, color = NothingGrey)
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        ) {
                            val dotR = 1.6.dp.toPx()
                            val step = 5.dp.toPx()
                            val count = max(18, (size.width / step).toInt())
                            val lit = (count * progressFrac).roundToInt().coerceIn(0, count)
                            val spacing = size.width / count.toFloat()
                            val cy = size.height / 2f
                            for (i in 0 until count) {
                                drawCircle(
                                    color = if (i < lit) phaseColor else NothingBorder,
                                    radius = dotR,
                                    center = Offset(i * spacing + spacing * 0.5f, cy)
                                )
                            }
                            // 62% chase boundary tick
                            val extX = size.width * 0.62f
                            drawLine(NothingSilver, Offset(extX, 0f), Offset(extX, size.height), strokeWidth = 1.5f)
                        }
                    }

                    Text(
                        text = wc.phase.description +
                            if (rel.historicalTotalCount > 0) " (${rel.historicalVerifiedCount}/${rel.historicalTotalCount} verified hits on ${analysis.pair.base} 4H)." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = NothingSilver
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PixelBadge(
                            text = analysis.elliottAudit.structureType.shortLabel,
                            color = if (analysis.validElliott) NothingGreen else NothingSilver
                        )
                        coinAudits.take(3).forEach { audit ->
                            val col = when {
                                !audit.outcome.isResolved -> NothingSilver
                                audit.outcome.isAccurate -> NothingGreen
                                else -> NothingRed
                            }
                            PixelBadge(text = "${audit.direction.name.first()} ${audit.outcome.label}", color = col)
                        }
                    }
                }
            }
        }

        // 4. Primary Confirm Trade Pill CTA (matches Screen 3 bottom CTA)
        if (tl != null && analysis.waveContext.phase != WavePositionPhase.INVALIDATED) {
            item(key = "confirm_cta") {
                PixelPanel(
                    borderColor = dirColor.copy(alpha = 0.7f),
                    accentCornerColor = dirColor,
                    backgroundColor = NothingCharcoal,
                    glowEnabled = analysis.score.totalScore >= 80.0
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = analysis.nextWave.headline,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = NothingWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "1 Pip=${analysis.pair.pipSize} • TP2 +${PipCalculator.formatPips(tl.tp2Pips, false)} (1:${String.format(Locale.US, "%.2f", tl.rr2)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NothingSilver
                                )
                            }
                            if (openPositionCountForCoin > 0) {
                                PixelBadge(text = "$openPositionCountForCoin OPEN", color = NothingWhite)
                            }
                        }
                        PixelButton(
                            text = "CONFIRM ${dir.name} POSITION (LIVE PIP TRACKER)",
                            onClick = { showConfirmDialog = true },
                            accentColor = dirColor,
                            textColor = NothingWhite,
                            filled = true,
                            modifier = Modifier.fillMaxWidth(),
                            tag = "confirm_position_button"
                        )
                    }
                }
            }
        }

        // 5. 2-Column Modular Quant Reasoning Bento Grid (Canonical Elliott Audit + Leg Power)
        item(key = "bento_row_1") {
            val audit = analysis.elliottAudit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelPanel(
                    modifier = Modifier.weight(1f),
                    borderColor = NothingBorderBright,
                    accentCornerColor = NothingWhite,
                    backgroundColor = NothingCharcoal,
                    contentPadding = PaddingValues(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "ELLIOTT AUDIT",
                            style = MaterialTheme.typography.labelLarge,
                            color = NothingWhite
                        )
                        Text(
                            text = analysis.patternName,
                            style = MaterialTheme.typography.bodySmall,
                            color = NothingSilver,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        ChecklistNodeRow("W2 Respects P0", audit.rule1W2RespectsP0)
                        ChecklistNodeRow("W3 Not Shortest", audit.rule2W3NotShortest)
                        ChecklistNodeRow("W3 Breaks W1", audit.rule2bW3BreaksW1)
                        ChecklistNodeRow(
                            label = if (analysis.isOverlap) "Ending Diagonal" else "Non-Overlap W4",
                            passed = audit.rule3NonOverlapImpulse || analysis.isOverlap
                        )
                        ChecklistNodeRow("W2/W4 Alternation", audit.guidelineAlternation)
                        ChecklistNodeRow("Channel / W5 Fib", audit.guidelineChannelTouch || audit.guidelineW5FibHarmony)
                        Text(
                            text = audit.alternationSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = NothingGrey,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                PixelPanel(
                    modifier = Modifier.weight(1f),
                    borderColor = NothingBorderBright,
                    accentCornerColor = NothingSilver,
                    backgroundColor = NothingCharcoal,
                    contentPadding = PaddingValues(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            text = "LEG POWER X=D×S",
                            style = MaterialTheme.typography.labelLarge,
                            color = NothingWhite
                        )
                        OpposingDottedBar(
                            label = "BUY X",
                            prevVal = analysis.bPrev,
                            currVal = analysis.bCurr,
                            deltaPct = analysis.buyPowerDeltaPct,
                            positiveIsGood = dir == TradeDirection.LONG,
                            barColor = NothingGreen
                        )
                        OpposingDottedBar(
                            label = "SELL X",
                            prevVal = analysis.sPrev,
                            currVal = analysis.sCurr,
                            deltaPct = analysis.sellPowerDeltaPct,
                            positiveIsGood = dir == TradeDirection.SHORT,
                            barColor = NothingRed
                        )
                        if (analysis.legs.isNotEmpty()) {
                            val w5 = analysis.legs.last()
                            Text(
                                text = "W5: D=${w5.barsD.toInt()} • S=${String.format(Locale.US, "%.1f", w5.slopeDeg)}°\nX=${String.format(Locale.US, "%.0f", w5.xPower)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NothingSilver
                            )
                        }
                        ChecklistNodeRow("W4→W5 Break", analysis.hasTrendlineBreak)
                        ChecklistNodeRow("1D ${analysis.macroDaily.trend.label}", analysis.macroDaily.isAlignedWithSetup)
                    }
                }
            }
        }

        // 6. Dual-Scale Fib Table (with W5/(P0->P3) ratio) + Score Breakdown
        item(key = "bento_row_2") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelPanel(
                    modifier = Modifier.weight(1.18f),
                    borderColor = NothingBorderBright,
                    accentCornerColor = NothingSilver,
                    backgroundColor = NothingCharcoal,
                    contentPadding = PaddingValues(10.dp)
                ) {
                    val fib = analysis.fib
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("FIB LIN / LOG", style = MaterialTheme.typography.labelLarge, color = NothingWhite)
                            if (fib != null) {
                                Text(
                                    text = if (fib.przConfluence) "${fib.confluenceCount}x PRZ" else "PARTIAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (fib.przConfluence) NothingGreen else NothingGrey
                                )
                            }
                        }
                        if (fib != null) {
                            FibCompactRow("0.382", fib.lin382, fib.log382, fib.activePrzRatioLabel == "0.382", analysis)
                            FibCompactRow("0.500", fib.lin500, fib.log500, fib.activePrzRatioLabel == "0.500", analysis)
                            FibCompactRow("0.618", fib.lin618, fib.log618, fib.activePrzRatioLabel == "0.618", analysis)
                            FibCompactRow("0.786", fib.lin786, fib.log786, fib.activePrzRatioLabel == "0.786", analysis)
                            FibCompactRow("0.886", fib.lin886, fib.log886, fib.activePrzRatioLabel == "0.886", analysis)
                            Text(
                                text = "W5/W4=${String.format(Locale.US, "%.2f", fib.r54)} • W5/W1=${String.format(Locale.US, "%.2f", fib.r51)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NothingGrey
                            )
                            Text(
                                text = "W5/(0→3)=${String.format(Locale.US, "%.3f", fib.r5_13)} (ideal 0.618)",
                                style = MaterialTheme.typography.labelSmall,
                                color = NothingSilver
                            )
                        } else {
                            Text("Pending 6 pivots", style = MaterialTheme.typography.bodySmall, color = NothingGrey)
                        }
                    }
                }

                PixelPanel(
                    modifier = Modifier.weight(0.82f),
                    borderColor = NothingBorderBright,
                    accentCornerColor = NothingGreen,
                    backgroundColor = NothingCharcoal,
                    contentPadding = PaddingValues(10.dp)
                ) {
                    val sc = analysis.score
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("SCORE", style = MaterialTheme.typography.labelLarge, color = NothingWhite)
                            Text("${sc.totalScore.toInt()}/100", style = MaterialTheme.typography.titleSmall, color = NothingGreen)
                        }
                        PixelScoreBar(score = sc.totalScore, height = 6.dp)
                        CategoryDotRow("ELLIOTT", sc.elliottScore, sc.elliottMax, NothingWhite)
                        CategoryDotRow("FIB PRZ", sc.fibPrzScore, sc.fibPrzMax, NothingSilver)
                        CategoryDotRow("POWER X", sc.legPowerScore, sc.legPowerMax, NothingGreen)
                        CategoryDotRow("RSI MOM", sc.momentumScore, sc.momentumMax, NothingGreen)
                    }
                }
            }
        }

        // 7. Structural S/R & Risk-Reward Matrix
        item(key = "technical_levels") {
            PixelPanel(borderColor = NothingBorderBright, accentCornerColor = NothingWhite) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "STRUCTURAL S/R & RISK-REWARD MATRIX",
                        style = MaterialTheme.typography.titleLarge,
                        color = NothingWhite
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LevelBox("KEY HIGH", PipCalculator.formatPriceForPair(analysis.keyLevels.majorResistance, analysis.pair), NothingRed, Modifier.weight(1f))
                        LevelBox("KEY LOW", PipCalculator.formatPriceForPair(analysis.keyLevels.majorSupport, analysis.pair), NothingGreen, Modifier.weight(1f))
                    }
                    if (tl != null) {
                        LevelRow("ENTRY", PipCalculator.formatPriceForPair(tl.entryPrice, analysis.pair), "4H MARKET", NothingWhite)
                        LevelRow("SL1 STRUCT", PipCalculator.formatPriceForPair(tl.sl1Price, analysis.pair), "-${PipCalculator.formatPips(tl.riskPips, false)} (-${String.format(Locale.US, "%.2f", tl.riskPct)}%)", NothingRed)
                        LevelRow("HARD INV", PipCalculator.formatPriceForPair(tl.hardInvalidation, analysis.pair), "P5 ± ATR", NothingRedDark)
                        LevelRow("TP1 (BE)", PipCalculator.formatPriceForPair(tl.tp1Price, analysis.pair), "+${PipCalculator.formatPips(tl.tp1Pips, false)} • 1:${String.format(Locale.US, "%.2f", tl.rr1)}", NothingGreen)
                        LevelRow("TP2 (0.618)", PipCalculator.formatPriceForPair(tl.tp2Price, analysis.pair), "+${PipCalculator.formatPips(tl.tp2Pips, false)} • 1:${String.format(Locale.US, "%.2f", tl.rr2)}", NothingGreen)
                        LevelRow("TP3 (W2)", PipCalculator.formatPriceForPair(tl.tp3Price, analysis.pair), "+${PipCalculator.formatPips(tl.tp3Pips, false)} • 1:${String.format(Locale.US, "%.2f", tl.rr3)}", NothingRed)
                    }
                }
            }
        }

        // 8. Export JSON / CSV & Webhook Alerting
        item(key = "export_and_webhook") {
            PixelPanel(borderColor = NothingBorderBright, accentCornerColor = NothingGrey) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "EXPORT & WEBHOOK ALERTING",
                        style = MaterialTheme.typography.titleLarge,
                        color = NothingWhite
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PixelChip(
                            label = "COPY JSON",
                            selected = false,
                            onClick = {
                                val json = ExportAndWebhookHelper.analysisToJson(analysis)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("JsonicTrader JSON", json))
                                onNotify("Copied ${analysis.pair.base} 4H JSON payload to clipboard")
                            },
                            activeColor = NothingWhite,
                            modifier = Modifier.weight(1f),
                            tag = "export_json_btn"
                        )
                        PixelChip(
                            label = "SHARE CSV",
                            selected = false,
                            onClick = {
                                val csv = ExportAndWebhookHelper.analysisToCsv(listOf(analysis))
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "JsonicTrader ${analysis.pair.symbol} 4H CSV")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                runCatching { context.startActivity(Intent.createChooser(intent, "Share JsonicTrader CSV")) }
                                    .onFailure { onNotify("CSV ready") }
                            },
                            activeColor = NothingGreen,
                            modifier = Modifier.weight(1f),
                            tag = "export_csv_btn"
                        )
                        PixelChip(
                            label = if (isSendingWebhook) "SENDING..." else "WEBHOOK",
                            selected = isSendingWebhook,
                            onClick = { if (!isSendingWebhook) onSendWebhook(analysis) },
                            activeColor = NothingSilver,
                            modifier = Modifier.weight(1f),
                            tag = "test_webhook_btn"
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showConfirmDialog && tl != null) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = NothingSurface,
            titleContentColor = NothingWhite,
            textContentColor = NothingSilver,
            title = {
                Text(
                    text = "CONFIRM ${dir.name} // ${analysis.pair.symbol}",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Saved directly to your profile. Tracks live pip PnL and replays candles on resume. " +
                            if (autoBreakevenOnTp1) "TP1 Auto-Breakeven is ON." else "TP1 Auto-Breakeven is OFF.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NothingSilver
                    )
                    LevelRow("ENTRY", PipCalculator.formatPriceForPair(tl.entryPrice, analysis.pair), "4H", NothingWhite)
                    LevelRow("SL1", PipCalculator.formatPriceForPair(tl.sl1Price, analysis.pair), "-${PipCalculator.formatPips(tl.riskPips, false)}", NothingRed)
                    LevelRow("TP1", PipCalculator.formatPriceForPair(tl.tp1Price, analysis.pair), "+${PipCalculator.formatPips(tl.tp1Pips, false)}", NothingGreen)
                    LevelRow("TP2", PipCalculator.formatPriceForPair(tl.tp2Price, analysis.pair), "+${PipCalculator.formatPips(tl.tp2Pips, false)}", NothingGreen)
                    LevelRow("TP3", PipCalculator.formatPriceForPair(tl.tp3Price, analysis.pair), "+${PipCalculator.formatPips(tl.tp3Pips, false)}", NothingSilver)
                }
            },
            confirmButton = {
                PixelButton(
                    text = "EXECUTE & TRACK",
                    onClick = {
                        showConfirmDialog = false
                        onConfirmPosition(analysis)
                    },
                    accentColor = dirColor,
                    textColor = NothingWhite,
                    tag = "dialog_confirm_execute"
                )
            },
            dismissButton = {
                PixelButton(
                    text = "CANCEL",
                    onClick = { showConfirmDialog = false },
                    accentColor = NothingGrey,
                    textColor = NothingSilver,
                    filled = false,
                    tag = "dialog_cancel"
                )
            }
        )
    }
}

@Composable
private fun ChecklistNodeRow(label: String, passed: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (passed) NothingGreen else NothingBorderBright)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (passed) NothingWhite else NothingGrey,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OpposingDottedBar(
    label: String,
    prevVal: Double,
    currVal: Double,
    deltaPct: Double,
    positiveIsGood: Boolean,
    barColor: Color
) {
    val maxV = max(1.0, max(prevVal, currVal))
    val prevF = (prevVal / maxV).toFloat().coerceIn(0.10f, 1f)
    val currF = (currVal / maxV).toFloat().coerceIn(0.10f, 1f)
    val sign = if (currVal >= prevVal) "+" else "-"
    val absPct = abs(deltaPct)

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = barColor)
            Text(
                text = "$sign${String.format(Locale.US, "%.0f", absPct)}%",
                style = MaterialTheme.typography.labelMedium,
                color = if ((currVal >= prevVal) == positiveIsGood) NothingGreen else NothingSilver
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
        ) {
            val dotR = 1.5.dp.toPx()
            val step = 4.6.dp.toPx()
            val cols = max(8, (size.width / step).toInt())
            val prevLit = (cols * prevF).roundToInt().coerceIn(1, cols)
            val currLit = (cols * currF).roundToInt().coerceIn(1, cols)
            val spacing = size.width / cols.toFloat()

            for (c in 0 until cols) {
                val x = c * spacing + spacing * 0.5f
                drawCircle(
                    color = if (c < prevLit) barColor.copy(alpha = 0.45f) else NothingBorder,
                    radius = dotR,
                    center = Offset(x, size.height * 0.25f)
                )
                drawCircle(
                    color = if (c < currLit) barColor else NothingBorder,
                    radius = dotR,
                    center = Offset(x, size.height * 0.75f)
                )
            }
        }
    }
}

@Composable
private fun FibCompactRow(
    ratio: String,
    lin: Double,
    log: Double,
    isActivePrzRow: Boolean,
    analysis: CoinAnalysis
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (isActivePrzRow) NothingGreen.copy(alpha = 0.14f) else NothingBlack)
            .padding(horizontal = 6.dp, vertical = 3.5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(ratio, style = MaterialTheme.typography.labelSmall, color = if (isActivePrzRow) NothingGreen else NothingGrey)
        Text(PipCalculator.formatPriceForPair(lin, analysis.pair), style = MaterialTheme.typography.bodySmall, color = NothingWhite)
        Text(PipCalculator.formatPriceForPair(log, analysis.pair), style = MaterialTheme.typography.bodySmall, color = NothingSilver)
    }
}

@Composable
private fun CategoryDotRow(label: String, value: Double, maxVal: Double, color: Color) {
    val frac = (value / maxVal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = NothingGrey)
            Text("${value.toInt()}/${maxVal.toInt()}", style = MaterialTheme.typography.bodySmall, color = color)
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
        ) {
            val dotR = 1.3.dp.toPx()
            val cols = 12
            val lit = (cols * frac).roundToInt().coerceIn(0, cols)
            val spacing = size.width / cols.toFloat()
            val cy = size.height / 2f
            for (i in 0 until cols) {
                drawCircle(
                    color = if (i < lit) color else NothingBorder,
                    radius = dotR,
                    center = Offset(i * spacing + spacing * 0.5f, cy)
                )
            }
        }
    }
}

@Composable
private fun LevelBox(title: String, price: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(NothingBlack)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(text = title, style = MaterialTheme.typography.labelSmall, color = NothingGrey)
        Text(text = price, style = MaterialTheme.typography.titleSmall, color = color)
    }
}

@Composable
private fun LevelRow(name: String, price: String, detail: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(NothingBlack)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = name, style = MaterialTheme.typography.labelMedium, color = color, modifier = Modifier.weight(0.95f))
        Text(text = price, style = MaterialTheme.typography.titleSmall, color = NothingWhite, modifier = Modifier.weight(1.05f))
        Text(text = detail, style = MaterialTheme.typography.bodySmall, color = color)
    }
}
