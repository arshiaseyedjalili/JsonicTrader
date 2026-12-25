package com.example.quant

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Institutional-grade 6-Stage EFP Quant Engine (4H Primary + 1D Macro Context):
 * 1. ATR-Prominence Alternating Swing Pivots (eliminates micro-noise sub-swings) + Early Forming / Mid-W5 detector
 * 2. Optimal 6-Pivot Elliott Hypothesis Search enforcing:
 *    - Law 1 (W2 never exceeds P0)
 *    - Law 2 (W3 never shortest AND strictly breaks beyond W1)
 *    - Law 3 (Clean Non-Overlap Impulse vs Converging Ending Diagonal vs Corrective Zigzag/Flat/Triangle discrimination)
 *    - Guidelines: W2/W4 Alternation (Depth & Duration), W3 Extension (1.618-2.618), W5 = 0.618*(P0->P3) / W1 Equality, Elliott Channel Touch
 * 3. Dual-Scale Fibonacci PRZ Cluster (Linear & Logarithmic across W5/W4, W5/W1, W5/(W1+W3), and Outer Macro levels)
 * 4. Zoom-Independent Leg Power (X = D * S) calibrated for 4H (default slopeScale = 2.20)
 * 5. RSI(14) + SMA(14) Divergence & Wave (4)->(5) Internal Breakout Trendline
 * 6. Mid-Wave Live Trigger Tracking, Self-Verifying Prediction Confidence & Confidence-First Ranking
 */
object EfpQuantEngine {

    fun analyze(
        pair: CryptoPair,
        timeframe: Timeframe = Timeframe.H4,
        candles: List<Candle>,
        change24hPct: Double,
        volume24hUsd: Double,
        config: EfpConfig = EfpConfig(),
        dailyCandles: List<Candle> = emptyList(),
        dataSource: String = "Binance",
        nowMs: Long = System.currentTimeMillis(),
        externalVerifiedHits: Int = 0,
        externalTotalAudits: Int = 0,
        includeHistoricalAudit: Boolean = true
    ): CoinAnalysis {
        val sortedCandles = candles.sortedBy { it.openTimeMs }
        val lastCandle = sortedCandles.lastOrNull()
        val lastPrice = lastCandle?.close ?: 0.0
        val effPip = pair.effectivePipSize(lastPrice)
        val effectiveSlopeScale = config.slopeScaleFor(timeframe)
        val htf = timeframe.higherTimeframe()
        val weights = config.normalizedWeights()

        // Non-Repainting Closed-Bar Structural Lock:
        // Extract swing pivots strictly on CLOSED 4H candles when the trailing bar is still open,
        // preventing mid-candle wick flickering from shifting P0..P5 or repainting signals.
        val hasOpenTrailingBar = sortedCandles.size > 14 && (lastCandle?.closeTimeMs ?: 0L) > nowMs
        val structuralCandles = if (hasOpenTrailingBar) sortedCandles.dropLast(1) else sortedCandles

        val rsiSeries = computeRsi(sortedCandles, config.rsiLen)
        val rsiSignalSeries = computeSma(rsiSeries, config.rsiSigLen)
        val atrSeries = computeAtr(sortedCandles, config.atrLen)

        val latestRsi = rsiSeries.lastOrNull() ?: 50.0
        val latestRsiSig = rsiSignalSeries.lastOrNull() ?: 50.0
        val latestAtr = atrSeries.lastOrNull()?.coerceAtLeast(effPip)
            ?: (lastPrice * 0.015).coerceAtLeast(effPip)

        val structuralRsi = if (hasOpenTrailingBar) rsiSeries.dropLast(1) else rsiSeries
        val structuralAtr = if (hasOpenTrailingBar) atrSeries.dropLast(1) else atrSeries

        val pivotExtraction = when (config.pivotMode) {
            PivotMode.SWING_BARS -> {
                val rawConfirmed = extractAlternatingPivots(
                    candles = structuralCandles,
                    rsiSeries = structuralRsi,
                    left = config.pivotLeft,
                    right = config.pivotRight,
                    maxSwings = 28
                )
                val cleanPivots = filterPivotsByAtrProminence(
                    rawPivots = rawConfirmed,
                    atrSeries = structuralAtr,
                    minAtrMultiple = 1.05,
                    maxSwings = 16
                )
                attachFormingOrMidWaveW5(
                    confirmedPivots = cleanPivots,
                    candles = structuralCandles,
                    rsiSeries = structuralRsi,
                    latestAtr = latestAtr,
                    minRightBars = config.formingW5MinRight.coerceIn(2, config.pivotRight)
                )
            }
            PivotMode.ATR_ZIGZAG -> {
                val zz = extractAtrZigZagPivots(
                    candles = structuralCandles,
                    rsiSeries = structuralRsi,
                    atrSeries = structuralAtr,
                    atrMultiplier = config.atrZigZagMultiplier.coerceIn(0.8, 6.0),
                    maxSwings = 16
                )
                val lastIdxDist = zz.lastOrNull()?.let { structuralCandles.lastIndex - it.barIndex } ?: 99
                PivotDetectionResult(
                    pivots = zz,
                    isFormingW5 = lastIdxDist in 1..4,
                    isMidWaveApproaching = lastIdxDist <= 1
                )
            }
        }

        val effectivePivots = pivotExtraction.pivots
        val isFormingW5 = pivotExtraction.isFormingW5
        val isMidWaveApproaching = pivotExtraction.isMidWaveApproaching

        val keyLevels = computeKeyStructureLevels(sortedCandles, effectivePivots)
        val effectiveHtfCandles = if (dailyCandles.size >= 15) {
            dailyCandles.sortedBy { it.openTimeMs }
        } else {
            aggregateToHigherTimeframe(sortedCandles, htf)
        }

        if (effectivePivots.size < 6 || sortedCandles.isEmpty() || lastPrice <= 0.0) {
            val neutralHtf = computeMacroHtfAlignment(effectiveHtfCandles, TradeDirection.NEUTRAL, htf.label)
            val emptyAudit = ElliottQualityAudit(
                structureType = WaveStructureType.DEVELOPING,
                rule1W2RespectsP0 = false,
                rule2W3NotShortest = false,
                rule2bW3BreaksW1 = false,
                rule3NonOverlapImpulse = false,
                guidelineAlternation = false,
                guidelineW3Extended = false,
                guidelineW5FibHarmony = false,
                guidelineChannelTouch = false,
                alternationSummary = "Collecting significant 4H pivots (${effectivePivots.size}/6)"
            )
            val fallbackWaveCtx = LiveWaveContext(
                phase = WavePositionPhase.APPROACHING_PRZ,
                status = PredictionTrackStatus.AWAITING_TRIGGER,
                waveProgressPct = 0.0,
                triggerPrice = lastPrice,
                isTriggerActivated = false,
                barsSinceP5 = 0,
                remainingToTp1Pct = 0.0
            )
            val fallbackReliability = PredictionReliability(
                confidenceScore = 0.0,
                historicalVerifiedCount = externalVerifiedHits,
                historicalTotalCount = externalTotalAudits,
                empiricalHitRatePct = if (externalTotalAudits > 0) externalVerifiedHits * 100.0 / externalTotalAudits else 50.0,
                timingQualityScore = 0.0,
                badgeText = "CONF --"
            )
            val fallbackForecast = NextWaveForecast(
                headline = "Building ${timeframe.label} Swing Structure",
                projectedDirection = TradeDirection.NEUTRAL,
                projectedTargetPrice = lastPrice,
                projectedMidPrice = lastPrice,
                waveStageLabel = "Pivots ${effectivePivots.size}/6",
                reasoningSteps = listOf(
                    "Detected ${effectivePivots.size} ATR-prominence pivots (6 required for 5-wave Elliott validation).",
                    "Macro ${htf.label} bias: ${neutralHtf.badgeLabel}.",
                    "Key High ${PipCalculator.formatPriceForPair(keyLevels.majorResistance, pair)} / Key Low ${PipCalculator.formatPriceForPair(keyLevels.majorSupport, pair)}."
                )
            )
            return CoinAnalysis(
                pair = pair,
                timeframe = timeframe,
                effectiveSlopeScale = effectiveSlopeScale,
                lastPrice = lastPrice,
                change24hPct = change24hPct,
                volume24hUsd = volume24hUsd,
                candles = sortedCandles,
                allPivots = effectivePivots,
                wavePivots = effectivePivots,
                elliottAudit = emptyAudit,
                isFormingW5 = false,
                breakoutTrendline = null,
                macroDaily = neutralHtf,
                legs = emptyList(),
                bPrev = 0.0, bCurr = 0.0, sPrev = 0.0, sCurr = 0.0,
                buyPowerDeltaPct = 0.0, sellPowerDeltaPct = 0.0,
                buyAlertCond = false, sellAlertCond = false,
                validElliott = false, isOverlap = false, isTruncated = false,
                patternName = "Scanning Pivots...",
                alertLabel = "Neutral",
                fib = null,
                keyLevels = keyLevels,
                tradeLevels = null,
                rsiSeries = rsiSeries,
                rsiSignalSeries = rsiSignalSeries,
                latestRsi = latestRsi,
                latestRsiSignal = latestRsiSig,
                latestAtr = latestAtr,
                hasRsiDivergence = false,
                rsiConfirm = false,
                hasTrendlineBreak = false,
                score = ScoreBreakdown(0.0, 0.0, 0.0, 0.0, weights.elliott, weights.fibPrz, weights.legPower, weights.momentum),
                grade = SetupGrade.NO_TRADE,
                signalState = SignalState.SCANNING,
                waveContext = fallbackWaveCtx,
                reliability = fallbackReliability,
                nextWave = fallbackForecast,
                dataSource = dataSource,
                analyzedAtMs = nowMs
            )
        }

        // Optimal 6-Pivot Elliott Wave Hypothesis Selection (degree-aware, avoids micro-noise shift)
        val bestHypothesis = selectOptimalElliottSixPivots(effectivePivots, latestAtr)
        val wavePivots = bestHypothesis.sixPivots
        val pPrevOuter = bestHypothesis.outerPredecessor
        val p0 = wavePivots[0]
        val p1 = wavePivots[1]
        val p2 = wavePivots[2]
        val p3 = wavePivots[3]
        val p4 = wavePivots[4]
        val p5 = wavePivots[5]
        val elliottAudit = bestHypothesis.audit

        val leg1 = computeLegPower(1, p0.barIndex, p0.price, p1.barIndex, p1.price, effectiveSlopeScale)
        val leg2 = computeLegPower(2, p1.barIndex, p1.price, p2.barIndex, p2.price, effectiveSlopeScale)
        val leg3 = computeLegPower(3, p2.barIndex, p2.price, p3.barIndex, p3.price, effectiveSlopeScale)
        val leg4 = computeLegPower(4, p3.barIndex, p3.price, p4.barIndex, p4.price, effectiveSlopeScale)
        val leg5 = computeLegPower(5, p4.barIndex, p4.price, p5.barIndex, p5.price, effectiveSlopeScale)
        val legs = listOf(leg1, leg2, leg3, leg4, leg5)

        val w1 = abs(p1.price - p0.price)
        val w2 = abs(p2.price - p1.price)
        val w3 = abs(p3.price - p2.price)
        val w4 = abs(p4.price - p3.price)
        val w5 = abs(p5.price - p4.price)
        val netW13 = abs(p3.price - p0.price)

        val r21 = if (w1 > 0.0) w2 / w1 else 0.0
        val r31 = if (w1 > 0.0) w3 / w1 else 0.0
        val r43 = if (w3 > 0.0) w4 / w3 else 0.0
        val r54 = if (w4 > 0.0) w5 / w4 else 0.0
        val r51 = if (w1 > 0.0) w5 / w1 else 0.0
        val r5_13 = if (netW13 > 0.0) w5 / netW13 else 0.0

        val isCaseALong = p0.isHigh // Bearish 5-wave -> Probable Bottom / Long Reversal
        val setupDir = if (isCaseALong) TradeDirection.LONG else TradeDirection.SHORT
        val macroDaily = computeMacroHtfAlignment(effectiveHtfCandles, setupDir, htf.label)

        val validElliott: Boolean = elliottAudit.structureType == WaveStructureType.CLEAN_IMPULSE ||
            elliottAudit.structureType == WaveStructureType.ENDING_DIAGONAL ||
            elliottAudit.structureType == WaveStructureType.TRUNCATED_FIFTH

        val isOverlap: Boolean = if (isCaseALong) p4.price > p1.price else p4.price < p1.price
        val isTruncated: Boolean = if (isCaseALong) p5.price > p3.price else p5.price < p3.price

        val bPrev: Double
        val bCurr: Double
        val sPrev: Double
        val sCurr: Double
        val buyAlertCond: Boolean
        val sellAlertCond: Boolean
        val buyPowerDeltaPct: Double
        val sellPowerDeltaPct: Double
        val fib: DualScaleFib
        val hasRsiDiv: Boolean
        val rsiConfirm: Boolean
        val breakoutLine: BreakoutTrendline?
        val hasTrendlineBreak: Boolean
        val score: ScoreBreakdown
        val patternName: String
        val alertLabel: String
        val tradeLevels: TradeLevels

        // Canonical Elliott Score (0..25 raw):
        // - Core indestructible laws (W2<P0, W3 not shortest, W3 breaks W1, non-triangle/flat): 14 pts
        // - Clean Non-Overlap Impulse OR Converging Ending Diagonal: +4 pts
        // - Alternation Guideline (W2 vs W4 depth/time) OR Truncated 5th exhaustion: +4 pts
        // - W3 Extension (>=1.272*W1) or Channel Touch: +3 pts
        val rawElliott = if (validElliott) {
            var pts = 14.0
            if (elliottAudit.rule3NonOverlapImpulse || elliottAudit.structureType == WaveStructureType.ENDING_DIAGONAL) pts += 4.0
            if (elliottAudit.guidelineAlternation || isTruncated) pts += 4.0
            if (elliottAudit.guidelineW3Extended || elliottAudit.guidelineChannelTouch) pts += 3.0
            pts.coerceAtMost(25.0)
        } else if (elliottAudit.structureType == WaveStructureType.CORRECTIVE_ZIGZAG) {
            8.0 // Valid ABC Zigzag still provides moderate structural reference
        } else {
            0.0
        }

        val microHit = nearRatio(r54, 0.382, 0.08) || nearRatio(r54, 0.50, 0.08) ||
            nearRatio(r54, 0.618, 0.08) || nearRatio(r54, 1.00, 0.10) ||
            nearRatio(r54, 1.272, 0.12) || nearRatio(r54, 1.618, 0.15)
        val w51Hit = nearRatio(r51, 0.618, 0.10) || nearRatio(r51, 1.00, 0.12) ||
            nearRatio(r51, 1.618, 0.15) || nearRatio(r5_13, 0.382, 0.08) ||
            nearRatio(r5_13, 0.618, 0.09)

        if (isCaseALong) {
            bPrev = leg2.xPower
            bCurr = leg4.xPower
            sPrev = leg3.xPower
            sCurr = leg5.xPower
            buyAlertCond = (bPrev < bCurr) && (sPrev > sCurr)
            sellAlertCond = false

            buyPowerDeltaPct = if (bPrev > 0.0) (bCurr - bPrev) / bPrev * 100.0 else 0.0
            sellPowerDeltaPct = if (sPrev > 0.0) (sPrev - sCurr) / sPrev * 100.0 else 0.0

            val macLo = min(p3.price, p5.price)
            val macHi = p0.price
            val lin236 = fibLin(macLo, macHi, 0.236)
            val lin382 = fibLin(macLo, macHi, 0.382)
            val lin500 = fibLin(macLo, macHi, 0.500)
            val lin618 = fibLin(macLo, macHi, 0.618)
            val lin786 = fibLin(macLo, macHi, 0.786)
            val lin886 = fibLin(macLo, macHi, 0.886)
            val log236 = fibLog(macLo, macHi, 0.236)
            val log382 = fibLog(macLo, macHi, 0.382)
            val log500 = fibLog(macLo, macHi, 0.500)
            val log618 = fibLog(macLo, macHi, 0.618)
            val log786 = fibLog(macLo, macHi, 0.786)
            val log886 = fibLog(macLo, macHi, 0.886)

            val przCluster = computeTightPrzCluster(
                isLong = true,
                pPrevOuter = pPrevOuter,
                p0 = p0, p1 = p1, p3 = p3, p4 = p4, p5 = p5,
                w1 = w1, w4 = w4, netW13 = netW13,
                lastPrice = lastPrice,
                przTolPct = config.przTolPct,
                macroLevels = listOf(
                    "0.236" to lin236, "0.236" to log236,
                    "0.382" to lin382, "0.382" to log382,
                    "0.500" to lin500, "0.500" to log500,
                    "0.618" to lin618, "0.618" to log618,
                    "0.786" to lin786, "0.786" to log786,
                    "0.886" to lin886, "0.886" to log886
                )
            )
            val przConfluence = (microHit && w51Hit) ||
                (przCluster.confluenceCount >= 2 && przCluster.p5DistPct <= config.przTolPct) ||
                (microHit && przCluster.p5DistPct <= config.przTolPct)

            fib = DualScaleFib(
                macroLow = macLo, macroHigh = macHi, isLong = true,
                lin236 = lin236, lin382 = lin382, lin500 = lin500, lin618 = lin618, lin786 = lin786, lin886 = lin886,
                log236 = log236, log382 = log382, log500 = log500, log618 = log618, log786 = log786, log886 = log886,
                przLower = przCluster.lower,
                przUpper = przCluster.upper,
                przCenter = przCluster.center,
                przDistPct = przCluster.liveDistPct,
                p5PrzDistPct = przCluster.p5DistPct,
                confluenceCount = przCluster.confluenceCount,
                activePrzRatioLabel = przCluster.activeMacroRatioLabel,
                r21 = r21, r31 = r31, r43 = r43, r54 = r54, r51 = r51, r5_13 = r5_13,
                microHit = microHit, w51Hit = w51Hit, przConfluence = przConfluence
            )

            hasRsiDiv = (p5.rsiAtPivot > p3.rsiAtPivot) && (p5.price <= p3.price || isTruncated)
            rsiConfirm = hasRsiDiv && (latestRsi > latestRsiSig) && (latestRsi >= 48.0)
            breakoutLine = computeWave45BreakoutTrendline(sortedCandles, p4, p5, isLong = true)
            hasTrendlineBreak = breakoutLine?.isBroken == true

            val rawFib = (if (microHit || elliottAudit.guidelineW5FibHarmony) 15.0 else 0.0) +
                (if (w51Hit || przCluster.confluenceCount >= 2 || przCluster.p5DistPct <= config.przTolPct) 10.0 else 0.0)
            val rawPower = when {
                buyAlertCond && buyPowerDeltaPct >= config.minPowerDiffPct && sellPowerDeltaPct >= config.minPowerDiffPct -> 30.0
                buyAlertCond -> 22.0
                (bPrev < bCurr) || (sPrev > sCurr) -> 10.0
                else -> 0.0
            }
            val rawMom = (if (hasRsiDiv) 10.0 else 0.0) + when {
                (latestRsi > latestRsiSig && latestRsi > 50.0) || hasTrendlineBreak -> 10.0
                latestRsi > latestRsiSig -> 5.0
                else -> 0.0
            }
            score = ScoreBreakdown(
                elliottScore = (rawElliott / 25.0) * weights.elliott,
                fibPrzScore = (rawFib / 25.0) * weights.fibPrz,
                legPowerScore = (rawPower / 30.0) * weights.legPower,
                momentumScore = (rawMom / 20.0) * weights.momentum,
                elliottMax = weights.elliott,
                fibPrzMax = weights.fibPrz,
                legPowerMax = weights.legPower,
                momentumMax = weights.momentum
            )

            val basePattern = when (elliottAudit.structureType) {
                WaveStructureType.CLEAN_IMPULSE -> "Clean 5-Wave Impulse (Bottom)"
                WaveStructureType.ENDING_DIAGONAL -> if (isTruncated) "Ending Diag + Trunc W5 (Bottom)" else "Ending Diagonal (Bottom)"
                WaveStructureType.TRUNCATED_FIFTH -> "Truncated W5 Exhaustion (Bottom)"
                WaveStructureType.CORRECTIVE_ZIGZAG -> "ABC Zigzag 5-3-5 (Bottom)"
                WaveStructureType.CORRECTIVE_FLAT -> "ABC Flat 3-3-5 (Consolidation)"
                WaveStructureType.CONTRACTING_TRIANGLE -> "Contracting Triangle (A-B-C-D-E)"
                WaveStructureType.DEVELOPING -> "Developing Bearish Count"
            }
            patternName = when {
                isMidWaveApproaching -> "Mid-W5 • $basePattern"
                isFormingW5 -> "Forming W5 • $basePattern"
                else -> basePattern
            }
            alertLabel = when {
                buyAlertCond && hasTrendlineBreak -> "BREAKOUT + BUY POWER"
                buyAlertCond -> "BUYING POWER ALERT"
                isMidWaveApproaching -> "MID-W5 APPROACHING PRZ"
                isFormingW5 && fib.przConfluence -> "FORMING W5 IN PRZ"
                else -> "Watching Bottom"
            }

            // Structural SL1 anchored beyond P5, bounded tightly by 4H ATR and 0.8%–6.5% sanity envelope
            val minSlDist = max(latestAtr * 1.25, max(lastPrice * 0.008, effPip * 3.0))
            val maxSlDist = max(minSlDist * 1.15, min(latestAtr * 3.20, lastPrice * 0.065))
            val rawStructuralDist = (lastPrice - (p5.price - latestAtr * 0.35)).coerceIn(minSlDist, maxSlDist)
            val sl1Px = (lastPrice - rawStructuralDist).coerceAtLeast(effPip * 2.0)
            val invBuffer = max(latestAtr * 0.45, lastPrice * 0.005)
            val invPx = min(p5.price - latestAtr * 0.70, sl1Px - invBuffer)
                .coerceAtMost(sl1Px - effPip)
                .coerceAtLeast(effPip)

            val risk = max(lastPrice - sl1Px, effPip)
            val tp1Px = max(lastPrice + max(latestAtr * 1.45, risk * 1.35), min(p1.price, lastPrice + risk * 1.85))
            val tp2Px = max(tp1Px + max(latestAtr * 0.95, risk * 0.85), max(p4.price, (lin618 + log618) / 2.0))
            val tp3Px = max(tp2Px + max(latestAtr * 0.95, risk * 0.95), max(p2.price, min(p0.price, (lin786 + lin886) / 2.0)))

            tradeLevels = TradeLevels(
                direction = TradeDirection.LONG,
                entryPrice = lastPrice,
                sl1Price = sl1Px,
                hardInvalidation = invPx,
                tp1Price = tp1Px,
                tp2Price = tp2Px,
                tp3Price = tp3Px,
                rr1 = (tp1Px - lastPrice) / risk,
                rr2 = (tp2Px - lastPrice) / risk,
                rr3 = (tp3Px - lastPrice) / risk,
                riskPips = abs(lastPrice - sl1Px) / effPip,
                tp1Pips = abs(tp1Px - lastPrice) / effPip,
                tp2Pips = abs(tp2Px - lastPrice) / effPip,
                tp3Pips = abs(tp3Px - lastPrice) / effPip,
                riskPct = abs(lastPrice - sl1Px) / lastPrice * 100.0,
                tp1Pct = abs(tp1Px - lastPrice) / lastPrice * 100.0,
                tp2Pct = abs(tp2Px - lastPrice) / lastPrice * 100.0,
                tp3Pct = abs(tp3Px - lastPrice) / lastPrice * 100.0
            )
        } else {
            bPrev = leg3.xPower
            bCurr = leg5.xPower
            sPrev = leg2.xPower
            sCurr = leg4.xPower
            buyAlertCond = false
            sellAlertCond = (bPrev > bCurr) && (sPrev < sCurr)

            sellPowerDeltaPct = if (sPrev > 0.0) (sCurr - sPrev) / sPrev * 100.0 else 0.0
            buyPowerDeltaPct = if (bPrev > 0.0) (bPrev - bCurr) / bPrev * 100.0 else 0.0

            val macLo = p0.price
            val macHi = max(p3.price, p5.price)
            val lin236 = fibLin(macLo, macHi, 0.236)
            val lin382 = fibLin(macLo, macHi, 0.382)
            val lin500 = fibLin(macLo, macHi, 0.500)
            val lin618 = fibLin(macLo, macHi, 0.618)
            val lin786 = fibLin(macLo, macHi, 0.786)
            val lin886 = fibLin(macLo, macHi, 0.886)
            val log236 = fibLog(macLo, macHi, 0.236)
            val log382 = fibLog(macLo, macHi, 0.382)
            val log500 = fibLog(macLo, macHi, 0.500)
            val log618 = fibLog(macLo, macHi, 0.618)
            val log786 = fibLog(macLo, macHi, 0.786)
            val log886 = fibLog(macLo, macHi, 0.886)
            val lin114 = fibLin(macLo, macHi, 0.114)
            val lin214 = fibLin(macLo, macHi, 0.214)

            val przCluster = computeTightPrzCluster(
                isLong = false,
                pPrevOuter = pPrevOuter,
                p0 = p0, p1 = p1, p3 = p3, p4 = p4, p5 = p5,
                w1 = w1, w4 = w4, netW13 = netW13,
                lastPrice = lastPrice,
                przTolPct = config.przTolPct,
                macroLevels = listOf(
                    "0.236" to lin236, "0.236" to log236,
                    "0.382" to lin382, "0.382" to log382,
                    "0.500" to lin500, "0.500" to log500,
                    "0.618" to lin618, "0.618" to log618,
                    "0.786" to lin786, "0.786" to log786,
                    "0.886" to lin886, "0.886" to log886
                )
            )
            val przConfluence = (microHit && w51Hit) ||
                (przCluster.confluenceCount >= 2 && przCluster.p5DistPct <= config.przTolPct) ||
                (microHit && przCluster.p5DistPct <= config.przTolPct)

            fib = DualScaleFib(
                macroLow = macLo, macroHigh = macHi, isLong = false,
                lin236 = lin236, lin382 = lin382, lin500 = lin500, lin618 = lin618, lin786 = lin786, lin886 = lin886,
                log236 = log236, log382 = log382, log500 = log500, log618 = log618, log786 = log786, log886 = log886,
                przLower = przCluster.lower,
                przUpper = przCluster.upper,
                przCenter = przCluster.center,
                przDistPct = przCluster.liveDistPct,
                p5PrzDistPct = przCluster.p5DistPct,
                confluenceCount = przCluster.confluenceCount,
                activePrzRatioLabel = przCluster.activeMacroRatioLabel,
                r21 = r21, r31 = r31, r43 = r43, r54 = r54, r51 = r51, r5_13 = r5_13,
                microHit = microHit, w51Hit = w51Hit, przConfluence = przConfluence
            )

            hasRsiDiv = (p5.rsiAtPivot < p3.rsiAtPivot) && (p5.price >= p3.price || isTruncated)
            rsiConfirm = hasRsiDiv && (latestRsi < latestRsiSig) && (latestRsi <= 52.0)
            breakoutLine = computeWave45BreakoutTrendline(sortedCandles, p4, p5, isLong = false)
            hasTrendlineBreak = breakoutLine?.isBroken == true

            val rawFib = (if (microHit || elliottAudit.guidelineW5FibHarmony) 15.0 else 0.0) +
                (if (w51Hit || przCluster.confluenceCount >= 2 || przCluster.p5DistPct <= config.przTolPct) 10.0 else 0.0)
            val rawPower = when {
                sellAlertCond && sellPowerDeltaPct >= config.minPowerDiffPct && buyPowerDeltaPct >= config.minPowerDiffPct -> 30.0
                sellAlertCond -> 22.0
                (bPrev > bCurr) || (sPrev < sCurr) -> 10.0
                else -> 0.0
            }
            val rawMom = (if (hasRsiDiv) 10.0 else 0.0) + when {
                (latestRsi < latestRsiSig && latestRsi < 50.0) || hasTrendlineBreak -> 10.0
                latestRsi < latestRsiSig -> 5.0
                else -> 0.0
            }
            score = ScoreBreakdown(
                elliottScore = (rawElliott / 25.0) * weights.elliott,
                fibPrzScore = (rawFib / 25.0) * weights.fibPrz,
                legPowerScore = (rawPower / 30.0) * weights.legPower,
                momentumScore = (rawMom / 20.0) * weights.momentum,
                elliottMax = weights.elliott,
                fibPrzMax = weights.fibPrz,
                legPowerMax = weights.legPower,
                momentumMax = weights.momentum
            )

            val basePattern = when (elliottAudit.structureType) {
                WaveStructureType.CLEAN_IMPULSE -> "Clean 5-Wave Impulse (Top)"
                WaveStructureType.ENDING_DIAGONAL -> if (isTruncated) "Ending Diag + Trunc W5 (Top)" else "Ending Diagonal (Top)"
                WaveStructureType.TRUNCATED_FIFTH -> "Truncated W5 Exhaustion (Top)"
                WaveStructureType.CORRECTIVE_ZIGZAG -> "ABC Zigzag 5-3-5 (Top)"
                WaveStructureType.CORRECTIVE_FLAT -> "ABC Flat 3-3-5 (Consolidation)"
                WaveStructureType.CONTRACTING_TRIANGLE -> "Contracting Triangle (A-B-C-D-E)"
                WaveStructureType.DEVELOPING -> "Developing Bullish Count"
            }
            patternName = when {
                isMidWaveApproaching -> "Mid-W5 • $basePattern"
                isFormingW5 -> "Forming W5 • $basePattern"
                else -> basePattern
            }
            alertLabel = when {
                sellAlertCond && hasTrendlineBreak -> "BREAKDOWN + SELL POWER"
                sellAlertCond -> "SELLING POWER ALERT"
                isMidWaveApproaching -> "MID-W5 APPROACHING PRZ"
                isFormingW5 && fib.przConfluence -> "FORMING W5 IN PRZ"
                else -> "Watching Top"
            }

            // Structural SL1 anchored above P5, bounded tightly by 4H ATR and 0.8%–6.5% sanity envelope
            val minSlDist = max(latestAtr * 1.25, max(lastPrice * 0.008, effPip * 3.0))
            val maxSlDist = max(minSlDist * 1.15, min(latestAtr * 3.20, lastPrice * 0.065))
            val rawStructuralDist = ((p5.price + latestAtr * 0.35) - lastPrice).coerceIn(minSlDist, maxSlDist)
            val sl1Px = lastPrice + rawStructuralDist
            val invBuffer = max(latestAtr * 0.45, lastPrice * 0.005)
            val invPx = max(p5.price + latestAtr * 0.70, sl1Px + invBuffer)
                .coerceAtLeast(sl1Px + effPip)

            val risk = max(sl1Px - lastPrice, effPip)
            val tp1Px = min(lastPrice - max(latestAtr * 1.45, risk * 1.35), max(p1.price, lastPrice - risk * 1.85))
                .coerceAtLeast(effPip * 3.0)
            val tp2Px = min(tp1Px - max(latestAtr * 0.95, risk * 0.85), min(p4.price, (lin382 + log382) / 2.0))
                .coerceAtLeast(effPip * 2.0)
            val tp3Px = min(tp2Px - max(latestAtr * 0.95, risk * 0.95), min(p2.price, max(p0.price, (lin214 + lin114) / 2.0)))
                .coerceAtLeast(effPip)

            tradeLevels = TradeLevels(
                direction = TradeDirection.SHORT,
                entryPrice = lastPrice,
                sl1Price = sl1Px,
                hardInvalidation = invPx,
                tp1Price = tp1Px,
                tp2Price = tp2Px,
                tp3Price = tp3Px,
                rr1 = (lastPrice - tp1Px) / risk,
                rr2 = (lastPrice - tp2Px) / risk,
                rr3 = (lastPrice - tp3Px) / risk,
                riskPips = abs(sl1Px - lastPrice) / effPip,
                tp1Pips = abs(lastPrice - tp1Px) / effPip,
                tp2Pips = abs(lastPrice - tp2Px) / effPip,
                tp3Pips = abs(lastPrice - tp3Px) / effPip,
                riskPct = abs(sl1Px - lastPrice) / lastPrice * 100.0,
                tp1Pct = abs(lastPrice - tp1Px) / lastPrice * 100.0,
                tp2Pct = abs(lastPrice - tp2Px) / lastPrice * 100.0,
                tp3Pct = abs(lastPrice - tp3Px) / lastPrice * 100.0
            )
        }

        val waveContext = computeLiveWaveContext(
            candles = sortedCandles,
            p5 = p5,
            isMidWaveApproaching = isMidWaveApproaching,
            tradeLevels = tradeLevels,
            breakoutLine = breakoutLine,
            latestAtr = latestAtr,
            przTolPct = config.przTolPct
        )

        val (histHits, histTotal) = if (includeHistoricalAudit && sortedCandles.size >= 110) {
            auditRecentPredictions(
                pair = pair,
                timeframe = timeframe,
                candles = sortedCandles,
                config = config
            )
        } else {
            0 to 0
        }
        val combinedHits = histHits + externalVerifiedHits
        val combinedTotal = histTotal + externalTotalAudits

        val reliability = computePredictionReliability(
            efpScore = score.totalScore,
            validElliott = validElliott,
            elliottAudit = elliottAudit,
            waveContext = waveContext,
            macroDaily = macroDaily,
            rr1 = tradeLevels.rr1,
            verifiedHits = combinedHits,
            totalAudits = combinedTotal
        )

        // Institutional Signal Decision Gating:
        // - 1D counter-trend setups incur a 7-pt discipline penalty unless triple-confirmed (RSI Div + Breakout + Power Flip)
        // - CLASS A requires valid motive structure, active trigger (or PRZ + Power), RR1 >= 1.35, and bounded SL1 <= 7.0%
        val isCounterTrend = !macroDaily.isAlignedWithSetup && macroDaily.trend != DailyTrend.NEUTRAL
        val tripleConfirmed = hasRsiDiv && hasTrendlineBreak && (buyAlertCond || sellAlertCond)
        val effectiveTotal = if (isCounterTrend && !tripleConfirmed) {
            (score.totalScore - 7.0).coerceAtLeast(0.0)
        } else {
            score.totalScore
        }
        val rrValidClassA = tradeLevels.rr1 >= 1.35 && tradeLevels.riskPct <= 7.0
        val triggerReady = waveContext.isTriggerActivated || (fib.przConfluence && (buyAlertCond || sellAlertCond))
        val grade = when {
            waveContext.phase == WavePositionPhase.INVALIDATED -> SetupGrade.NO_TRADE
            !validElliott -> SetupGrade.NO_TRADE
            waveContext.phase == WavePositionPhase.APPROACHING_PRZ -> SetupGrade.NO_TRADE
            effectiveTotal >= 80.0 && rrValidClassA && triggerReady -> SetupGrade.CLASS_A
            effectiveTotal >= 60.0 && tradeLevels.rr1 >= 1.25 -> SetupGrade.CLASS_B
            else -> SetupGrade.NO_TRADE
        }

        val signalState = when {
            waveContext.phase == WavePositionPhase.INVALIDATED -> SignalState.SCANNING
            validElliott && (buyAlertCond || sellAlertCond) && (hasTrendlineBreak || waveContext.isTriggerActivated) -> SignalState.ACTIVE_BREAKOUT
            validElliott && (buyAlertCond || sellAlertCond) -> SignalState.POWER_ALERT_READY
            validElliott && (isFormingW5 || isMidWaveApproaching) && (fib.przConfluence || hasTrendlineBreak) -> SignalState.FORMING_W5_PRZ
            validElliott && fib.przConfluence -> SignalState.IN_PRZ
            else -> SignalState.SCANNING
        }

        val nextWave = buildNextWaveForecast(
            pair = pair,
            timeframe = timeframe,
            effectiveSlopeScale = effectiveSlopeScale,
            direction = setupDir,
            validElliott = validElliott,
            elliottAudit = elliottAudit,
            isFormingW5 = isFormingW5,
            isOverlap = isOverlap,
            isTruncated = isTruncated,
            buyAlert = buyAlertCond,
            sellAlert = sellAlertCond,
            bPrev = bPrev, bCurr = bCurr, sPrev = sPrev, sCurr = sCurr,
            buyDeltaPct = buyPowerDeltaPct, sellDeltaPct = sellPowerDeltaPct,
            fib = fib,
            macroDaily = macroDaily,
            hasRsiDiv = hasRsiDiv,
            latestRsi = latestRsi,
            latestRsiSig = latestRsiSig,
            hasTrendlineBreak = hasTrendlineBreak,
            tradeLevels = tradeLevels,
            score = score,
            waveContext = waveContext,
            reliability = reliability
        )

        return CoinAnalysis(
            pair = pair,
            timeframe = timeframe,
            effectiveSlopeScale = effectiveSlopeScale,
            lastPrice = lastPrice,
            change24hPct = change24hPct,
            volume24hUsd = volume24hUsd,
            candles = sortedCandles,
            allPivots = effectivePivots,
            wavePivots = wavePivots,
            elliottAudit = elliottAudit,
            isFormingW5 = isFormingW5,
            breakoutTrendline = breakoutLine,
            macroDaily = macroDaily,
            legs = legs,
            bPrev = bPrev, bCurr = bCurr, sPrev = sPrev, sCurr = sCurr,
            buyPowerDeltaPct = buyPowerDeltaPct,
            sellPowerDeltaPct = sellPowerDeltaPct,
            buyAlertCond = buyAlertCond,
            sellAlertCond = sellAlertCond,
            validElliott = validElliott,
            isOverlap = isOverlap,
            isTruncated = isTruncated,
            patternName = patternName,
            alertLabel = alertLabel,
            fib = fib,
            keyLevels = keyLevels,
            tradeLevels = tradeLevels,
            rsiSeries = rsiSeries,
            rsiSignalSeries = rsiSignalSeries,
            latestRsi = latestRsi,
            latestRsiSignal = latestRsiSig,
            latestAtr = latestAtr,
            hasRsiDivergence = hasRsiDiv,
            rsiConfirm = rsiConfirm,
            hasTrendlineBreak = hasTrendlineBreak,
            score = score,
            grade = grade,
            signalState = signalState,
            waveContext = waveContext,
            reliability = reliability,
            nextWave = nextWave,
            dataSource = dataSource,
            analyzedAtMs = nowMs
        )
    }

    private data class WaveHypothesis(
        val sixPivots: List<SwingPivot>,
        val outerPredecessor: SwingPivot?,
        val audit: ElliottQualityAudit,
        val structuralFitness: Double
    )

    /**
     * Filters out minor consolidation noise pivots whose swing amplitude is smaller than
     * `minAtrMultiple * ATR(14)` at that bar, preserving strict High/Low alternation.
     */
    fun filterPivotsByAtrProminence(
        rawPivots: List<SwingPivot>,
        atrSeries: List<Double>,
        minAtrMultiple: Double = 1.05,
        maxSwings: Int = 16
    ): List<SwingPivot> {
        if (rawPivots.size <= 6) return rawPivots

        val filtered = ArrayList<SwingPivot>(rawPivots.size)
        for (p in rawPivots) {
            if (filtered.isEmpty()) {
                filtered.add(p)
                continue
            }
            val last = filtered.last()
            if (last.isHigh == p.isHigh) {
                if ((p.isHigh && p.price > last.price) || (!p.isHigh && p.price < last.price)) {
                    filtered[filtered.lastIndex] = p
                }
                continue
            }
            val localAtr = atrSeries.getOrElse(p.barIndex) { abs(p.price - last.price) }
            val minLeg = max(localAtr * minAtrMultiple, last.price * 0.008)
            val legAmp = abs(p.price - last.price)

            if (legAmp >= minLeg) {
                filtered.add(p)
            } else if (filtered.size >= 2) {
                // Micro counter-bounce: if the next move continues past the prior extreme, let it collapse cleanly
                val prevSameSide = filtered[filtered.size - 2]
                if ((p.isHigh && p.price > prevSameSide.price) || (!p.isHigh && p.price < prevSameSide.price)) {
                    filtered.removeAt(filtered.lastIndex)
                    filtered[filtered.lastIndex] = p
                }
            }
        }

        // If prominence filtering was overly aggressive on ultra-low-vol pairs, fall back smoothly to raw swings
        val chosen = if (filtered.size >= 6) filtered else rawPivots
        return if (chosen.size > maxSwings) chosen.takeLast(maxSwings) else chosen
    }

    /**
     * Evaluates candidate 6-pivot Elliott sequences ending at the latest significant swing P5:
     * 1. Exact contiguous last 6 swings [n-6..n-1]
     * 2. Degree-merged macro 6-pivot hypotheses skipping minor internal consolidation pairs
     *    (e.g., an internal 3-wave pullback inside Wave 3 or Wave 4)
     * Picks the highest-fitness canonical Elliott count so leg detection locks onto the TRUE wave degree.
     */
    private fun selectOptimalElliottSixPivots(
        pivots: List<SwingPivot>,
        latestAtr: Double
    ): WaveHypothesis {
        val n = pivots.size
        val lastIdx = n - 1
        val candidates = ArrayList<WaveHypothesis>(16)

        fun evaluateCandidate(indices: IntArray, recencyBonus: Double) {
            val six = indices.map { pivots[it] }
            // Verify strict alternation
            for (k in 1 until 6) {
                if (six[k].isHigh == six[k - 1].isHigh) return
            }
            val audit = evaluateElliottAudit(six, latestAtr)
            val fitness = scoreElliottStructuralFitness(six, audit) + recencyBonus
            val pred = if (indices[0] > 0) pivots[indices[0] - 1] else null
            candidates.add(WaveHypothesis(six, pred, audit, fitness))
        }

        // 1. Primary contiguous last 6 pivots (highest recency preference when valid)
        evaluateCandidate(intArrayOf(n - 6, n - 5, n - 4, n - 3, n - 2, lastIdx), recencyBonus = 6.0)

        // 2. Macro degree candidates collapsing 1 or 2 internal sub-wave pairs (same parity indices!)
        if (n >= 8) {
            val p5Idx = lastIdx
            val minStart = max(0, n - 12)
            for (i4 in (p5Idx - 1) downTo (minStart + 4) step 2) {
                for (i3 in (i4 - 1) downTo (minStart + 3) step 2) {
                    for (i2 in (i3 - 1) downTo (minStart + 2) step 2) {
                        for (i1 in (i2 - 1) downTo (minStart + 1) step 2) {
                            val i0 = i1 - 1
                            if (i0 < minStart) continue
                            // Ensure merged sub-segments respect actual swing extremes between chosen indices
                            if (!isValidMacroSubsequence(pivots, intArrayOf(i0, i1, i2, i3, i4, p5Idx))) continue
                            val skippedPairs = ((p5Idx - i0) - 5) / 2
                            val penalty = skippedPairs * 2.5
                            evaluateCandidate(intArrayOf(i0, i1, i2, i3, i4, p5Idx), recencyBonus = 4.0 - penalty)
                            if (candidates.size >= 36) break
                        }
                        if (candidates.size >= 36) break
                    }
                    if (candidates.size >= 36) break
                }
                if (candidates.size >= 36) break
            }
        }

        return candidates.maxByOrNull { it.structuralFitness }
            ?: run {
                val fallbackSix = pivots.takeLast(6)
                WaveHypothesis(fallbackSix, pivots.getOrNull(n - 7), evaluateElliottAudit(fallbackSix, latestAtr), 0.0)
            }
    }

    /**
     * Ensures that if a macro leg skips minor internal pivots between A and B,
     * no skipped pivot violated the extreme of A or B.
     */
    private fun isValidMacroSubsequence(pivots: List<SwingPivot>, idx: IntArray): Boolean {
        for (seg in 0 until 5) {
            val a = idx[seg]
            val b = idx[seg + 1]
            if (b - a <= 1) continue
            val pA = pivots[a]
            val pB = pivots[b]
            val hiBound = max(pA.price, pB.price)
            val loBound = min(pA.price, pB.price)
            for (k in (a + 1) until b) {
                val px = pivots[k].price
                if (px > hiBound * 1.002 || px < loBound * 0.998) return false
            }
        }
        return true
    }

    /**
     * Audits a 6-pivot sequence strictly against Investopedia & Scribd Elliott Wave rules & guidelines.
     */
    fun evaluateElliottAudit(six: List<SwingPivot>, latestAtr: Double): ElliottQualityAudit {
        val p0 = six[0]
        val p1 = six[1]
        val p2 = six[2]
        val p3 = six[3]
        val p4 = six[4]
        val p5 = six[5]
        val isBearish5Wave = p0.isHigh

        val w1 = abs(p1.price - p0.price).coerceAtLeast(1e-9)
        val w2 = abs(p2.price - p1.price)
        val w3 = abs(p3.price - p2.price).coerceAtLeast(1e-9)
        val w4 = abs(p4.price - p3.price)
        val w5 = abs(p5.price - p4.price)
        val net13 = abs(p3.price - p0.price).coerceAtLeast(1e-9)

        val d2 = max(1, p2.barIndex - p1.barIndex)
        val d4 = max(1, p4.barIndex - p3.barIndex)
        val r21 = w2 / w1
        val r31 = w3 / w1
        val r43 = w4 / w3
        val r51 = w5 / w1
        val r54 = if (w4 > 0.0) w5 / w4 else 0.0
        val r5_13 = w5 / net13

        // Indestructible Elliott Laws
        val rule1 = if (isBearish5Wave) p2.price < p0.price else p2.price > p0.price
        val rule2NotShortest = !(w3 < w1 && w3 < w5)
        val rule2bW3BreaksW1 = if (isBearish5Wave) p3.price < p1.price else p3.price > p1.price
        val rule3NonOverlap = if (isBearish5Wave) p4.price <= p1.price else p4.price >= p1.price
        val w4RespectsW2 = if (isBearish5Wave) p4.price < p2.price else p4.price > p2.price
        val isTruncated = if (isBearish5Wave) p5.price > p3.price else p5.price < p3.price

        // Wave Proportionality & Completeness Laws (eliminates degenerate micro-wiggles)
        val w5Bars = max(1, p5.barIndex - p4.barIndex)
        val w2Proportional = r21 in 0.20..0.95
        val w4Proportional = r43 in 0.15..0.82
        val w5Complete = r54 >= 0.382 && w5Bars >= 2

        // Corrective Pattern Discrimination (Scribd 10.1 Corrective Rules & Characteristics)
        val isContractingTriangle = if (isBearish5Wave) {
            (p0.price > p2.price && p2.price > p4.price) && (p1.price < p3.price && p3.price < p5.price)
        } else {
            (p0.price < p2.price && p2.price < p4.price) && (p1.price > p3.price && p3.price > p5.price)
        }
        val isFlatLike = r21 >= 0.88 && r31 <= 1.25 && !rule3NonOverlap && !w4RespectsW2
        // Canonical Contracting Ending Diagonal: W4 overlaps W1 but strictly respects W2, and W5 does not dwarf W3
        val isEndingDiagonal = rule1 && rule2NotShortest && rule2bW3BreaksW1 &&
            !rule3NonOverlap && w4RespectsW2 && w2Proportional && w4Proportional && w5Complete && (w5 <= w3 * 1.15)

        val structureType = when {
            isContractingTriangle -> WaveStructureType.CONTRACTING_TRIANGLE
            isFlatLike -> WaveStructureType.CORRECTIVE_FLAT
            rule1 && rule2NotShortest && rule2bW3BreaksW1 && rule3NonOverlap && w2Proportional && w4Proportional && isTruncated && r54 >= 0.45 && w5Bars >= 2 -> WaveStructureType.TRUNCATED_FIFTH
            rule1 && rule2NotShortest && rule2bW3BreaksW1 && rule3NonOverlap && w2Proportional && w4Proportional && w5Complete && !isTruncated && r31 >= 0.95 -> WaveStructureType.CLEAN_IMPULSE
            isEndingDiagonal -> WaveStructureType.ENDING_DIAGONAL
            rule1 && rule2bW3BreaksW1 && r21 in 0.35..0.786 -> WaveStructureType.CORRECTIVE_ZIGZAG
            else -> WaveStructureType.DEVELOPING
        }

        // Guideline of Alternation (Investopedia & Scribd): W2 sharp/deep vs W4 shallow/sideways (or vice versa)
        val depthAlternation = (r21 >= 0.50 && r43 <= 0.42) || (r21 <= 0.42 && r43 >= 0.50)
        val timeAlternation = (d4 >= d2 * 1.35) || (d2 >= d4 * 1.35)
        val guidelineAlternation = depthAlternation || timeAlternation
        val altSummary = when {
            depthAlternation && timeAlternation -> "Strong W2/W4 Depth + Time Alternation (${String.format(Locale.US, "%.0f", r21 * 100)}% vs ${String.format(Locale.US, "%.0f", r43 * 100)}%)"
            depthAlternation -> "W2/W4 Depth Alternation (${String.format(Locale.US, "%.0f", r21 * 100)}% vs ${String.format(Locale.US, "%.0f", r43 * 100)}%)"
            timeAlternation -> "W2/W4 Duration Alternation (${d2}b vs ${d4}b)"
            else -> "Similar W2/W4 profile (${String.format(Locale.US, "%.0f", r21 * 100)}% / ${String.format(Locale.US, "%.0f", r43 * 100)}%)"
        }

        // Guideline: W3 Extension (typically 1.272 - 2.618 of W1)
        val guidelineW3Ext = r31 >= 1.272

        // Guideline: Canonical Wave 5 Fibonacci Harmony (W5 ≈ W1 OR 0.618*(P0->P3) OR W5/W4 Fib)
        val guidelineW5Fib = nearRatio(r5_13, 0.618, 0.10) ||
            nearRatio(r5_13, 0.382, 0.08) ||
            nearRatio(r51, 1.00, 0.14) ||
            nearRatio(r51, 0.618, 0.10) ||
            nearRatio(r54, 1.272, 0.14) ||
            nearRatio(r54, 1.618, 0.16)

        // Guideline: Elliott Base Channeling (line P1->P3 projected at P5 bar, or parallel from P2->P4)
        val channelTouch = run {
            val dt13 = (p3.barIndex - p1.barIndex).coerceAtLeast(1).toDouble()
            val slope13 = (p3.price - p1.price) / dt13
            val projectedP5Channel = p1.price + slope13 * (p5.barIndex - p1.barIndex)
            abs(p5.price - projectedP5Channel) <= max(latestAtr * 1.6, p5.price * 0.028)
        }

        return ElliottQualityAudit(
            structureType = structureType,
            rule1W2RespectsP0 = rule1,
            rule2W3NotShortest = rule2NotShortest,
            rule2bW3BreaksW1 = rule2bW3BreaksW1,
            rule3NonOverlapImpulse = rule3NonOverlap,
            guidelineAlternation = guidelineAlternation,
            guidelineW3Extended = guidelineW3Ext,
            guidelineW5FibHarmony = guidelineW5Fib,
            guidelineChannelTouch = channelTouch,
            alternationSummary = altSummary
        )
    }

    private fun scoreElliottStructuralFitness(six: List<SwingPivot>, audit: ElliottQualityAudit): Double {
        var score = 0.0
        if (audit.rule1W2RespectsP0) score += 20.0
        if (audit.rule2W3NotShortest) score += 18.0
        if (audit.rule2bW3BreaksW1) score += 22.0
        when (audit.structureType) {
            WaveStructureType.CLEAN_IMPULSE -> score += 24.0
            WaveStructureType.ENDING_DIAGONAL -> score += 20.0
            WaveStructureType.TRUNCATED_FIFTH -> score += 18.0
            WaveStructureType.CORRECTIVE_ZIGZAG -> score += 6.0
            WaveStructureType.CONTRACTING_TRIANGLE, WaveStructureType.CORRECTIVE_FLAT -> score -= 18.0
            WaveStructureType.DEVELOPING -> score -= 10.0
        }
        if (audit.guidelineAlternation) score += 8.0
        if (audit.guidelineW3Extended) score += 8.0
        if (audit.guidelineW5FibHarmony) score += 7.0
        if (audit.guidelineChannelTouch) score += 5.0

        // Penalize degenerate tiny waves or wildly unbalanced single-bar spikes
        val w1 = abs(six[1].price - six[0].price).coerceAtLeast(1e-9)
        val w2 = abs(six[2].price - six[1].price)
        val r21 = w2 / w1
        if (r21 in 0.35..0.786) score += 6.0
        if (r21 < 0.18 || r21 > 0.94) score -= 8.0
        return score
    }

    private fun computeLiveWaveContext(
        candles: List<Candle>,
        p5: SwingPivot,
        isMidWaveApproaching: Boolean,
        tradeLevels: TradeLevels,
        breakoutLine: BreakoutTrendline?,
        latestAtr: Double,
        przTolPct: Double
    ): LiveWaveContext {
        val lastIdx = candles.lastIndex
        val lastClose = candles[lastIdx].close
        val barsSinceP5 = (lastIdx - p5.barIndex).coerceAtLeast(0)
        val isLong = tradeLevels.direction == TradeDirection.LONG

        val fallbackTrigger = if (isLong) {
            min(p5.price + latestAtr * 0.55, tradeLevels.tp1Price * 0.995)
        } else {
            max(p5.price - latestAtr * 0.55, tradeLevels.tp1Price * 1.005)
        }
        val triggerPrice = breakoutLine?.endProjectedPrice ?: fallbackTrigger

        val remainingToTp1Pct = if (lastClose > 0.0) {
            val raw = if (isLong) (tradeLevels.tp1Price - lastClose) / lastClose * 100.0
            else (lastClose - tradeLevels.tp1Price) / lastClose * 100.0
            raw.coerceAtLeast(0.0)
        } else 0.0

        if (isMidWaveApproaching) {
            return LiveWaveContext(
                phase = WavePositionPhase.APPROACHING_PRZ,
                status = PredictionTrackStatus.AWAITING_TRIGGER,
                waveProgressPct = 0.0,
                triggerPrice = triggerPrice,
                isTriggerActivated = false,
                barsSinceP5 = barsSinceP5,
                remainingToTp1Pct = remainingToTp1Pct
            )
        }

        var invalidatedPostP5 = false
        var triggerCrossedPostP5 = breakoutLine?.isBroken == true
        var tp1ReachedPostP5 = false
        val postP5HardInv = if (isLong) p5.price - latestAtr * 0.55 else p5.price + latestAtr * 0.55

        for (i in (p5.barIndex + 1)..lastIdx) {
            val c = candles[i]
            if (isLong) {
                if (c.low <= postP5HardInv && !tp1ReachedPostP5) {
                    invalidatedPostP5 = true
                    break
                }
                if (c.close > triggerPrice || c.high >= triggerPrice + latestAtr * 0.25) {
                    triggerCrossedPostP5 = true
                }
                if (c.high >= tradeLevels.tp1Price) {
                    tp1ReachedPostP5 = true
                }
            } else {
                if (c.high >= postP5HardInv && !tp1ReachedPostP5) {
                    invalidatedPostP5 = true
                    break
                }
                if (c.close < triggerPrice || c.low <= triggerPrice - latestAtr * 0.25) {
                    triggerCrossedPostP5 = true
                }
                if (c.low <= tradeLevels.tp1Price) {
                    tp1ReachedPostP5 = true
                }
            }
        }

        val fullSpan = abs(tradeLevels.tp2Price - p5.price).coerceAtLeast(latestAtr)
        val rawProgress = if (isLong) {
            ((lastClose - p5.price) / fullSpan) * 100.0
        } else {
            ((p5.price - lastClose) / fullSpan) * 100.0
        }
        val clampedProgress = rawProgress.coerceIn(0.0, 125.0)
        val distFromP5Pct = if (p5.price > 0.0) abs(lastClose - p5.price) / p5.price * 100.0 else 0.0

        if (invalidatedPostP5 || (isLong && lastClose < postP5HardInv) || (!isLong && lastClose > postP5HardInv)) {
            return LiveWaveContext(
                phase = WavePositionPhase.INVALIDATED,
                status = PredictionTrackStatus.FAILED_INVALIDATED,
                waveProgressPct = 0.0,
                triggerPrice = triggerPrice,
                isTriggerActivated = false,
                barsSinceP5 = barsSinceP5,
                remainingToTp1Pct = remainingToTp1Pct
            )
        }

        if (clampedProgress >= 62.0 || (tp1ReachedPostP5 && clampedProgress >= 50.0)) {
            return LiveWaveContext(
                phase = WavePositionPhase.MID_WAVE_EXTENDED,
                status = PredictionTrackStatus.VERIFIED_HIT,
                waveProgressPct = clampedProgress,
                triggerPrice = triggerPrice,
                isTriggerActivated = true,
                barsSinceP5 = barsSinceP5,
                remainingToTp1Pct = remainingToTp1Pct
            )
        }

        if (triggerCrossedPostP5) {
            val favorable = if (isLong) lastClose >= triggerPrice else lastClose <= triggerPrice
            val status = when {
                tp1ReachedPostP5 -> PredictionTrackStatus.VERIFIED_HIT
                favorable -> PredictionTrackStatus.TRACKING_FAVORABLE
                else -> PredictionTrackStatus.TRACKING_PULLBACK
            }
            return LiveWaveContext(
                phase = WavePositionPhase.MID_WAVE_TRIGGERED,
                status = status,
                waveProgressPct = clampedProgress,
                triggerPrice = triggerPrice,
                isTriggerActivated = true,
                barsSinceP5 = barsSinceP5,
                remainingToTp1Pct = remainingToTp1Pct
            )
        }

        val nearPivot = distFromP5Pct <= max(przTolPct, 2.2) || clampedProgress < 18.0
        return LiveWaveContext(
            phase = if (nearPivot) WavePositionPhase.AT_REVERSAL_PIVOT else WavePositionPhase.MID_WAVE_TRIGGERED,
            status = if (nearPivot) PredictionTrackStatus.AWAITING_TRIGGER else PredictionTrackStatus.TRACKING_FAVORABLE,
            waveProgressPct = clampedProgress,
            triggerPrice = triggerPrice,
            isTriggerActivated = !nearPivot,
            barsSinceP5 = barsSinceP5,
            remainingToTp1Pct = remainingToTp1Pct
        )
    }

    private fun auditRecentPredictions(
        pair: CryptoPair,
        timeframe: Timeframe,
        candles: List<Candle>,
        config: EfpConfig
    ): Pair<Int, Int> {
        val n = candles.size
        val startBar = (n - 135).coerceAtLeast(65)
        val endBar = n - 6
        if (startBar >= endBar) return 0 to 0

        var verifiedHits = 0
        var totalAudited = 0
        var lastP5Ts = -1L
        var bar = startBar

        while (bar <= endBar) {
            val winStart = (bar - 120).coerceAtLeast(0)
            val slice = candles.subList(winStart, bar + 1)
            val hist = analyze(
                pair = pair,
                timeframe = timeframe,
                candles = slice,
                change24hPct = 0.0,
                volume24hUsd = 0.0,
                config = config,
                dailyCandles = emptyList(),
                dataSource = "Audit",
                nowMs = slice.last().closeTimeMs,
                includeHistoricalAudit = false
            )

            val tl = hist.tradeLevels
            val p5Ts = hist.wavePivots.lastOrNull()?.timestampMs ?: -1L
            val qualifies = hist.validElliott &&
                tl != null &&
                hist.score.totalScore >= 60.0 &&
                hist.waveContext.isTriggerActivated &&
                hist.waveContext.phase != WavePositionPhase.INVALIDATED &&
                p5Ts != lastP5Ts

            if (!qualifies) {
                bar += 4
                continue
            }

            lastP5Ts = p5Ts
            val dir = tl!!.direction
            var hitTarget = false
            var hitStop = false
            val maxLookahead = min(bar + 32, n - 1)
            for (fwd in (bar + 1)..maxLookahead) {
                val c = candles[fwd]
                if (dir == TradeDirection.LONG) {
                    if (c.low <= tl.sl1Price || c.low <= tl.hardInvalidation) {
                        hitStop = true
                        break
                    }
                    if (c.high >= tl.tp1Price) {
                        hitTarget = true
                        break
                    }
                } else {
                    if (c.high >= tl.sl1Price || c.high >= tl.hardInvalidation) {
                        hitStop = true
                        break
                    }
                    if (c.low <= tl.tp1Price) {
                        hitTarget = true
                        break
                    }
                }
            }

            if (hitTarget || hitStop) {
                totalAudited++
                if (hitTarget) verifiedHits++
                bar += 10
            } else {
                bar += 5
            }
        }
        return verifiedHits to totalAudited
    }

    private fun computePredictionReliability(
        efpScore: Double,
        validElliott: Boolean,
        elliottAudit: ElliottQualityAudit,
        waveContext: LiveWaveContext,
        macroDaily: MacroDailyAlignment,
        rr1: Double,
        verifiedHits: Int,
        totalAudits: Int
    ): PredictionReliability {
        val rawEmpiricalPct = if (totalAudits > 0) (verifiedHits * 100.0 / totalAudits) else 50.0
        val bayesianHitRate = ((verifiedHits + 1.65) / (totalAudits + 3.0)) * 100.0

        val timingQuality = when (waveContext.phase) {
            WavePositionPhase.MID_WAVE_TRIGGERED -> when (waveContext.status) {
                PredictionTrackStatus.VERIFIED_HIT -> 94.0
                PredictionTrackStatus.TRACKING_FAVORABLE -> if (waveContext.waveProgressPct <= 45.0) 100.0 else 86.0
                PredictionTrackStatus.TRACKING_PULLBACK -> 76.0
                else -> 80.0
            }
            WavePositionPhase.AT_REVERSAL_PIVOT -> 88.0
            WavePositionPhase.APPROACHING_PRZ -> 64.0
            WavePositionPhase.MID_WAVE_EXTENDED -> 52.0
            WavePositionPhase.INVALIDATED -> 0.0
        }

        val macroBonus = when {
            macroDaily.isAlignedWithSetup -> 100.0
            macroDaily.trend == DailyTrend.NEUTRAL -> 60.0
            else -> 25.0
        }

        val elliottPurityBonus = when {
            !validElliott -> -15.0
            elliottAudit.structureType == WaveStructureType.CLEAN_IMPULSE && elliottAudit.guidelineAlternation -> 6.0
            elliottAudit.structureType == WaveStructureType.ENDING_DIAGONAL -> 5.0
            else -> 0.0
        }

        val confidence = if (waveContext.phase == WavePositionPhase.INVALIDATED) {
            min(18.0, efpScore * 0.18)
        } else {
            val base = (0.48 * efpScore) +
                (0.22 * timingQuality) +
                (0.22 * bayesianHitRate) +
                (0.08 * macroBonus) +
                elliottPurityBonus
            val triggerQualityBoost = if (validElliott && waveContext.isTriggerActivated &&
                (waveContext.status == PredictionTrackStatus.TRACKING_FAVORABLE || waveContext.status == PredictionTrackStatus.VERIFIED_HIT) &&
                rr1 >= 1.25
            ) 4.0 else 0.0
            (base + triggerQualityBoost).coerceIn(0.0, 100.0)
        }

        val badge = if (totalAudits > 0) {
            "CONF ${confidence.toInt()}% • $verifiedHits/$totalAudits"
        } else {
            "CONF ${confidence.toInt()}%"
        }

        return PredictionReliability(
            confidenceScore = confidence,
            historicalVerifiedCount = verifiedHits,
            historicalTotalCount = totalAudits,
            empiricalHitRatePct = rawEmpiricalPct,
            timingQualityScore = timingQuality,
            badgeText = badge
        )
    }

    private data class PivotDetectionResult(
        val pivots: List<SwingPivot>,
        val isFormingW5: Boolean,
        val isMidWaveApproaching: Boolean
    )

    private fun attachFormingOrMidWaveW5(
        confirmedPivots: List<SwingPivot>,
        candles: List<Candle>,
        rsiSeries: List<Double>,
        latestAtr: Double,
        minRightBars: Int
    ): PivotDetectionResult {
        if (confirmedPivots.size < 5 || candles.isEmpty()) {
            return PivotDetectionResult(confirmedPivots, isFormingW5 = false, isMidWaveApproaching = false)
        }
        val lastConfirmed = confirmedPivots.last()
        val lastIdx = candles.lastIndex
        val needLow = lastConfirmed.isHigh

        val searchStart = lastConfirmed.barIndex + 2
        val searchEnd = lastIdx - minRightBars
        if (searchStart <= searchEnd) {
            var bestIdx = -1
            var bestPrice = if (needLow) Double.MAX_VALUE else Double.MIN_VALUE

            for (idx in searchStart..searchEnd) {
                val px = if (needLow) candles[idx].low else candles[idx].high
                val isBetter = if (needLow) px < bestPrice else px > bestPrice
                if (isBetter) {
                    var validLocal = true
                    val leftBound = max(lastConfirmed.barIndex + 1, idx - minRightBars)
                    val rightBound = min(lastIdx, idx + minRightBars)
                    for (k in leftBound..rightBound) {
                        if (k == idx) continue
                        if (needLow && candles[k].low < px) { validLocal = false; break }
                        if (!needLow && candles[k].high > px) { validLocal = false; break }
                    }
                    if (validLocal) {
                        bestIdx = idx
                        bestPrice = px
                    }
                }
            }
            if (bestIdx != -1 && abs(bestPrice - lastConfirmed.price) >= latestAtr * 0.95) {
                val formingPivot = SwingPivot(
                    barIndex = bestIdx,
                    timestampMs = candles[bestIdx].openTimeMs,
                    price = bestPrice,
                    isHigh = !needLow,
                    rsiAtPivot = rsiSeries.getOrElse(bestIdx) { 50.0 },
                    isUnconfirmed = true
                )
                return PivotDetectionResult(
                    pivots = confirmedPivots + formingPivot,
                    isFormingW5 = true,
                    isMidWaveApproaching = false
                )
            }
        }

        if (lastIdx - lastConfirmed.barIndex >= 3) {
            var extremeIdx = lastConfirmed.barIndex + 1
            var extremePx = if (needLow) candles[extremeIdx].low else candles[extremeIdx].high
            for (i in (lastConfirmed.barIndex + 2)..lastIdx) {
                val px = if (needLow) candles[i].low else candles[i].high
                if ((needLow && px < extremePx) || (!needLow && px > extremePx)) {
                    extremePx = px
                    extremeIdx = i
                }
            }
            val moveDist = abs(extremePx - lastConfirmed.price)
            if (moveDist >= latestAtr * 1.15 && lastIdx - extremeIdx <= 1) {
                val liveDevelopingPivot = SwingPivot(
                    barIndex = extremeIdx,
                    timestampMs = candles[extremeIdx].openTimeMs,
                    price = extremePx,
                    isHigh = !needLow,
                    rsiAtPivot = rsiSeries.getOrElse(extremeIdx) { 50.0 },
                    isUnconfirmed = true
                )
                return PivotDetectionResult(
                    pivots = confirmedPivots + liveDevelopingPivot,
                    isFormingW5 = true,
                    isMidWaveApproaching = true
                )
            }
        }

        return PivotDetectionResult(confirmedPivots, isFormingW5 = false, isMidWaveApproaching = false)
    }

    private data class PrzCluster(
        val lower: Double,
        val upper: Double,
        val center: Double,
        val liveDistPct: Double,
        val p5DistPct: Double,
        val confluenceCount: Int,
        val activeMacroRatioLabel: String
    )

    private fun computeTightPrzCluster(
        isLong: Boolean,
        pPrevOuter: SwingPivot?,
        p0: SwingPivot,
        p1: SwingPivot,
        p3: SwingPivot,
        p4: SwingPivot,
        p5: SwingPivot,
        w1: Double,
        w4: Double,
        netW13: Double,
        lastPrice: Double,
        przTolPct: Double,
        macroLevels: List<Pair<String, Double>>
    ): PrzCluster {
        val candidates = mutableListOf<Pair<String, Double>>()
        val microRatios = doubleArrayOf(0.382, 0.500, 0.618, 1.000, 1.272, 1.618)
        val w1Ratios = doubleArrayOf(0.618, 1.000, 1.618)
        val w13Ratios = doubleArrayOf(0.382, 0.618, 1.000)

        // 1. Micro W5/W4 Linear & Log projections from P4
        if (w4 > 0.0 && p3.price > 0.0 && p4.price > 0.0) {
            val legRatio = if (isLong) p3.price / p4.price else p4.price / p3.price
            for (r in microRatios) {
                val linProj = if (isLong) p4.price - r * w4 else p4.price + r * w4
                val logProj = if (isLong) p4.price * legRatio.pow(r) else p4.price / legRatio.pow(r)
                if (linProj > 0.0) candidates.add("W5/W4_LIN_$r" to linProj)
                if (logProj > 0.0 && logProj.isFinite()) candidates.add("W5/W4_LOG_$r" to logProj)
            }
        }

        // 2. Canonical W5/W1 Equality & Extension (Linear & Log)
        if (w1 > 0.0 && p0.price > 0.0 && p1.price > 0.0) {
            val w1RatioLog = if (isLong) p1.price / p0.price else p0.price / p1.price
            for (r in w1Ratios) {
                val linProj = if (isLong) p4.price - r * w1 else p4.price + r * w1
                val logProj = if (isLong) p4.price * w1RatioLog.pow(r) else p4.price / w1RatioLog.pow(r)
                if (linProj > 0.0) candidates.add("W5/W1_LIN_$r" to linProj)
                if (logProj > 0.0 && logProj.isFinite()) candidates.add("W5/W1_LOG_$r" to logProj)
            }
        }

        // 3. Canonical Scribd/Investopedia W5 = 0.618 / 0.382 * (P0 -> P3 net distance) in Linear & Log
        if (netW13 > 0.0 && p0.price > 0.0 && p3.price > 0.0) {
            val w13RatioLog = if (isLong) p3.price / p0.price else p0.price / p3.price
            for (r in w13Ratios) {
                val linProj = if (isLong) p4.price - r * netW13 else p4.price + r * netW13
                val logProj = if (isLong) p4.price * w13RatioLog.pow(r) else p4.price / w13RatioLog.pow(r)
                if (linProj > 0.0) candidates.add("W5/W13_LIN_$r" to linProj)
                if (logProj > 0.0 && logProj.isFinite()) candidates.add("W5/W13_LOG_$r" to logProj)
            }
        }

        // 4. Outer Macro Swing Linear & Log Retracements
        if (pPrevOuter != null) {
            val outerLo = min(pPrevOuter.price, p0.price)
            val outerHi = max(pPrevOuter.price, p0.price)
            if (outerHi > outerLo) {
                for (r in doubleArrayOf(0.236, 0.382, 0.500, 0.618, 0.786, 0.886)) {
                    candidates.add("OUTER_LIN_$r" to fibLin(outerLo, outerHi, r))
                    candidates.add("OUTER_LOG_$r" to fibLog(outerLo, outerHi, r))
                }
            }
        }

        macroLevels.forEach { (lbl, px) -> candidates.add("MAC_$lbl" to px) }

        val tolFrac = (przTolPct / 100.0).coerceIn(0.005, 0.06)
        val hits = candidates.filter { (_, px) ->
            px > 0.0 && abs(px - p5.price) / p5.price <= tolFrac
        }

        val distinctSources = hits.map { it.first.substringBeforeLast("_") }.toSet()
        val confluenceCount = max(distinctSources.size, if (hits.size >= 2) 2 else hits.size)

        val lower: Double
        val upper: Double
        if (hits.size >= 2) {
            val prices = hits.map { it.second }
            lower = min(prices.min(), p5.price * (1.0 - tolFrac * 0.25))
            upper = max(prices.max(), p5.price * (1.0 + tolFrac * 0.25))
        } else {
            val nearest = candidates
                .filter { it.second > 0.0 }
                .minByOrNull { abs(it.second - p5.price) }
                ?.second
                ?: p5.price
            val halfBand = p5.price * (tolFrac * 0.55)
            val clampedNearest = nearest.coerceIn(p5.price - p5.price * tolFrac, p5.price + p5.price * tolFrac)
            lower = min(p5.price, clampedNearest) - halfBand * 0.35
            upper = max(p5.price, clampedNearest) + halfBand * 0.35
        }

        val safeLower = lower.coerceAtLeast(1e-9)
        val safeUpper = max(upper, safeLower * 1.002)
        val center = (safeLower + safeUpper) / 2.0
        val p5DistPct = if (p5.price > 0.0) abs(p5.price - center) / p5.price * 100.0 else 0.0
        val liveDistPct = if (lastPrice > 0.0) abs(lastPrice - center) / lastPrice * 100.0 else 0.0

        val activeMacroRatio = macroLevels
            .minByOrNull { (_, px) -> abs(px - lastPrice) }
            ?.first
            ?: if (isLong) "0.382" else "0.618"

        return PrzCluster(
            lower = safeLower,
            upper = safeUpper,
            center = center,
            liveDistPct = liveDistPct,
            p5DistPct = p5DistPct,
            confluenceCount = confluenceCount,
            activeMacroRatioLabel = activeMacroRatio
        )
    }

    fun extractAtrZigZagPivots(
        candles: List<Candle>,
        rsiSeries: List<Double>,
        atrSeries: List<Double>,
        atrMultiplier: Double = 2.0,
        maxSwings: Int = 16
    ): List<SwingPivot> {
        val n = candles.size
        if (n < 10) return emptyList()

        val result = ArrayDeque<SwingPivot>()
        var trend = 0
        var extremeIdx = 0
        var extremeHigh = candles[0].high
        var extremeLow = candles[0].low

        fun addPivot(idx: Int, price: Double, isHigh: Boolean) {
            val rVal = rsiSeries.getOrElse(idx) { 50.0 }
            val ts = candles[idx].openTimeMs
            if (result.isNotEmpty() && result.last().isHigh == isHigh) {
                val last = result.last()
                if ((isHigh && price > last.price) || (!isHigh && price < last.price)) {
                    result.removeLast()
                    result.addLast(SwingPivot(idx, ts, price, isHigh, rVal))
                }
            } else {
                result.addLast(SwingPivot(idx, ts, price, isHigh, rVal))
                if (result.size > maxSwings) result.removeFirst()
            }
        }

        for (i in 1 until n) {
            val atr = atrSeries.getOrElse(i) { candles[i].high - candles[i].low }
            val threshold = max(atr * atrMultiplier, candles[i].close * 0.005)
            val h = candles[i].high
            val l = candles[i].low

            when (trend) {
                0 -> {
                    if (h > extremeHigh) {
                        extremeHigh = h
                        if (extremeHigh - extremeLow >= threshold) {
                            addPivot(extremeIdx, extremeLow, false)
                            trend = 1
                            extremeIdx = i
                        }
                    }
                    if (l < extremeLow) {
                        extremeLow = l
                        if (extremeHigh - extremeLow >= threshold) {
                            addPivot(extremeIdx, extremeHigh, true)
                            trend = -1
                            extremeIdx = i
                        }
                    }
                }
                1 -> {
                    if (h >= extremeHigh) {
                        extremeHigh = h
                        extremeIdx = i
                    } else if (extremeHigh - l >= threshold) {
                        addPivot(extremeIdx, extremeHigh, true)
                        trend = -1
                        extremeLow = l
                        extremeIdx = i
                    }
                }
                -1 -> {
                    if (l <= extremeLow) {
                        extremeLow = l
                        extremeIdx = i
                    } else if (h - extremeLow >= threshold) {
                        addPivot(extremeIdx, extremeLow, false)
                        trend = 1
                        extremeHigh = h
                        extremeIdx = i
                    }
                }
            }
        }
        if (trend == 1 && extremeIdx < n - 1) {
            addPivot(extremeIdx, extremeHigh, true)
        } else if (trend == -1 && extremeIdx < n - 1) {
            addPivot(extremeIdx, extremeLow, false)
        }
        return result.toList()
    }

    private fun computeWave45BreakoutTrendline(
        candles: List<Candle>,
        p4: SwingPivot,
        p5: SwingPivot,
        isLong: Boolean
    ): BreakoutTrendline? {
        val lastIdx = candles.lastIndex
        if (lastIdx <= p5.barIndex || p5.barIndex <= p4.barIndex + 1) return null

        var anchorIdx = (p4.barIndex + p5.barIndex) / 2
        if (anchorIdx <= p4.barIndex) anchorIdx = p4.barIndex + 1

        if (isLong) {
            var bestSlope = Double.NEGATIVE_INFINITY
            var bestPrice = candles[anchorIdx].high
            for (k in (p4.barIndex + 1) until p5.barIndex) {
                val h = candles[k].high
                val slope = (h - p4.price) / (k - p4.barIndex).toDouble()
                if (slope < 0.0 && slope > bestSlope) {
                    bestSlope = slope
                    anchorIdx = k
                    bestPrice = h
                }
            }
            if (bestSlope == Double.NEGATIVE_INFINITY) {
                bestPrice = candles[anchorIdx].high
                bestSlope = ((bestPrice - p4.price) / (anchorIdx - p4.barIndex).toDouble()).coerceAtMost(-1e-9)
            }
            val projected = p4.price + bestSlope * (lastIdx - p4.barIndex)
            val clampedProj = projected.coerceIn(p5.price, p4.price)
            val isBroken = candles[lastIdx].close > clampedProj
            return BreakoutTrendline(
                startIdx = p4.barIndex,
                startPrice = p4.price,
                anchorIdx = anchorIdx,
                anchorPrice = bestPrice,
                endIdx = lastIdx,
                endProjectedPrice = clampedProj,
                isBroken = isBroken
            )
        } else {
            var bestSlope = Double.POSITIVE_INFINITY
            var bestPrice = candles[anchorIdx].low
            for (k in (p4.barIndex + 1) until p5.barIndex) {
                val l = candles[k].low
                val slope = (l - p4.price) / (k - p4.barIndex).toDouble()
                if (slope > 0.0 && slope < bestSlope) {
                    bestSlope = slope
                    anchorIdx = k
                    bestPrice = l
                }
            }
            if (bestSlope == Double.POSITIVE_INFINITY) {
                bestPrice = candles[anchorIdx].low
                bestSlope = ((bestPrice - p4.price) / (anchorIdx - p4.barIndex).toDouble()).coerceAtLeast(1e-9)
            }
            val projected = p4.price + bestSlope * (lastIdx - p4.barIndex)
            val clampedProj = projected.coerceIn(p4.price, p5.price)
            val isBroken = candles[lastIdx].close < clampedProj
            return BreakoutTrendline(
                startIdx = p4.barIndex,
                startPrice = p4.price,
                anchorIdx = anchorIdx,
                anchorPrice = bestPrice,
                endIdx = lastIdx,
                endProjectedPrice = clampedProj,
                isBroken = isBroken
            )
        }
    }

    fun computeMacroDailyAlignment(
        dailyCandles: List<Candle>,
        setupDirection: TradeDirection
    ): MacroDailyAlignment = computeMacroHtfAlignment(dailyCandles, setupDirection, "1D")

    fun computeMacroHtfAlignment(
        htfCandles: List<Candle>,
        setupDirection: TradeDirection,
        htfLabel: String
    ): MacroDailyAlignment {
        if (htfCandles.isEmpty()) {
            return MacroDailyAlignment(DailyTrend.NEUTRAL, 0.0, 0.0, 0.0, false, "$htfLabel N/A", htfLabel)
        }
        val closes = htfCandles.map { it.close }
        val ema20 = computeEma(closes, 20).lastOrNull() ?: closes.last()
        val ema50 = computeEma(closes, 50).lastOrNull() ?: closes.last()
        val lastClose = closes.last()

        val trend = when {
            lastClose > ema20 && ema20 >= ema50 -> DailyTrend.BULLISH
            lastClose < ema20 && ema20 <= ema50 -> DailyTrend.BEARISH
            lastClose > ema50 * 1.01 -> DailyTrend.BULLISH
            lastClose < ema50 * 0.99 -> DailyTrend.BEARISH
            else -> DailyTrend.NEUTRAL
        }
        val aligned = when (setupDirection) {
            TradeDirection.LONG -> trend == DailyTrend.BULLISH
            TradeDirection.SHORT -> trend == DailyTrend.BEARISH
            TradeDirection.NEUTRAL -> false
        }
        val badge = when {
            setupDirection == TradeDirection.NEUTRAL -> "$htfLabel ${trend.label}"
            aligned -> "$htfLabel ALIGNED"
            trend == DailyTrend.NEUTRAL -> "$htfLabel RANGE"
            else -> "$htfLabel COUNTER"
        }
        return MacroDailyAlignment(
            trend = trend,
            ema20 = ema20,
            ema50 = ema50,
            lastDailyClose = lastClose,
            isAlignedWithSetup = aligned,
            badgeLabel = badge,
            htfLabel = htfLabel
        )
    }

    private fun aggregateToHigherTimeframe(candles: List<Candle>, targetTf: Timeframe): List<Candle> {
        if (candles.isEmpty()) return emptyList()
        val bucketMs = targetTf.intervalMs
        return candles
            .groupBy { it.openTimeMs / bucketMs }
            .toSortedMap()
            .values
            .map { bucket ->
                Candle(
                    openTimeMs = bucket.first().openTimeMs,
                    closeTimeMs = bucket.last().closeTimeMs,
                    open = bucket.first().open,
                    high = bucket.maxOf { it.high },
                    low = bucket.minOf { it.low },
                    close = bucket.last().close,
                    volume = bucket.sumOf { it.volume }
                )
            }
    }

    fun computeEma(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1.0)
        val out = MutableList(values.size) { values[0] }
        for (i in 1 until values.size) {
            out[i] = values[i] * k + out[i - 1] * (1.0 - k)
        }
        return out
    }

    fun computeLegPower(
        waveNumber: Int,
        idxA: Int,
        priceA: Double,
        idxB: Int,
        priceB: Double,
        slopeScale: Double
    ): LegPower {
        val d = max(1.0, (idxB - idxA).toDouble())
        val pctMove = if (priceA > 0.0) abs(priceB - priceA) / priceA * 100.0 else 0.0
        val slopeDeg = atan(pctMove / (d * slopeScale.coerceAtLeast(0.1))) * 180.0 / PI
        val xPower = d * slopeDeg
        return LegPower(
            waveNumber = waveNumber,
            startIdx = idxA,
            endIdx = idxB,
            startPrice = priceA,
            endPrice = priceB,
            barsD = d,
            pctMove = pctMove,
            slopeDeg = slopeDeg,
            xPower = xPower,
            isBearish = priceB < priceA
        )
    }

    fun fibLin(lo: Double, hi: Double, ratio: Double): Double = lo + ratio * (hi - lo)

    fun fibLog(lo: Double, hi: Double, ratio: Double): Double =
        if (lo > 0.0 && hi > 0.0) lo * (hi / lo).pow(ratio) else fibLin(lo, hi, ratio)

    fun nearRatio(value: Double, target: Double, tol: Double): Boolean = abs(value - target) <= tol

    fun computeRsi(candles: List<Candle>, length: Int): List<Double> {
        val n = candles.size
        if (n == 0) return emptyList()
        val rsi = MutableList(n) { 50.0 }
        if (n <= length) return rsi

        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..length) {
            val change = candles[i].close - candles[i - 1].close
            if (change > 0) avgGain += change else avgLoss += -change
        }
        avgGain /= length
        avgLoss /= length
        rsi[length] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))

        for (i in (length + 1) until n) {
            val change = candles[i].close - candles[i - 1].close
            val gain = if (change > 0) change else 0.0
            val loss = if (change < 0) -change else 0.0
            avgGain = (avgGain * (length - 1) + gain) / length
            avgLoss = (avgLoss * (length - 1) + loss) / length
            rsi[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return rsi
    }

    fun computeSma(values: List<Double>, length: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val out = MutableList(values.size) { values[0] }
        var rolling = 0.0
        for (i in values.indices) {
            rolling += values[i]
            if (i >= length) {
                rolling -= values[i - length]
                out[i] = rolling / length
            } else {
                out[i] = rolling / (i + 1)
            }
        }
        return out
    }

    fun computeAtr(candles: List<Candle>, length: Int): List<Double> {
        val n = candles.size
        if (n == 0) return emptyList()
        val tr = DoubleArray(n)
        tr[0] = candles[0].high - candles[0].low
        for (i in 1 until n) {
            val hl = candles[i].high - candles[i].low
            val hc = abs(candles[i].high - candles[i - 1].close)
            val lc = abs(candles[i].low - candles[i - 1].close)
            tr[i] = max(hl, max(hc, lc))
        }
        val atr = MutableList(n) { tr[0] }
        var sum = 0.0
        for (i in 0 until n) {
            if (i < length) {
                sum += tr[i]
                atr[i] = sum / (i + 1)
            } else if (i == length) {
                sum = 0.0
                for (j in 1..length) sum += tr[j]
                atr[i] = sum / length
            } else {
                atr[i] = (atr[i - 1] * (length - 1) + tr[i]) / length
            }
        }
        return atr
    }

    fun extractAlternatingPivots(
        candles: List<Candle>,
        rsiSeries: List<Double>,
        left: Int,
        right: Int,
        maxSwings: Int = 28
    ): List<SwingPivot> {
        val n = candles.size
        if (n < left + right + 1) return emptyList()

        val result = ArrayDeque<SwingPivot>()

        fun pushPivot(idx: Int, price: Double, isHigh: Boolean) {
            val rVal = rsiSeries.getOrElse(idx) { 50.0 }
            val ts = candles[idx].openTimeMs
            if (result.isEmpty()) {
                result.addLast(SwingPivot(idx, ts, price, isHigh, rVal))
            } else {
                val last = result.last()
                if (last.isHigh == isHigh) {
                    if ((isHigh && price > last.price) || (!isHigh && price < last.price)) {
                        result.removeLast()
                        result.addLast(SwingPivot(idx, ts, price, isHigh, rVal))
                    }
                } else {
                    result.addLast(SwingPivot(idx, ts, price, isHigh, rVal))
                    if (result.size > maxSwings) {
                        result.removeFirst()
                    }
                }
            }
        }

        for (barIndex in (left + right) until n) {
            val pivotIdx = barIndex - right
            val pivotHigh = candles[pivotIdx].high
            val pivotLow = candles[pivotIdx].low

            var isPh = true
            var isPl = true
            for (k in (pivotIdx - left)..(pivotIdx + right)) {
                if (k == pivotIdx) continue
                if (k < pivotIdx) {
                    if (candles[k].high > pivotHigh) isPh = false
                    if (candles[k].low < pivotLow) isPl = false
                } else {
                    if (candles[k].high >= pivotHigh) isPh = false
                    if (candles[k].low <= pivotLow) isPl = false
                }
                if (!isPh && !isPl) break
            }

            if (isPh) pushPivot(pivotIdx, pivotHigh, true)
            if (isPl) pushPivot(pivotIdx, pivotLow, false)
        }
        return result.toList()
    }

    private fun computeKeyStructureLevels(
        candles: List<Candle>,
        pivots: List<SwingPivot>
    ): KeyStructureLevels {
        val highs = pivots.filter { it.isHigh }.sortedByDescending { it.price }
        val lows = pivots.filter { !it.isHigh }.sortedBy { it.price }

        val fallbackHigh = candles.maxOfOrNull { it.high } ?: 0.0
        val fallbackLow = candles.minOfOrNull { it.low } ?: 0.0

        return KeyStructureLevels(
            majorResistance = highs.firstOrNull()?.price ?: fallbackHigh,
            majorSupport = lows.firstOrNull()?.price ?: fallbackLow,
            secondaryResistance = highs.getOrNull(1)?.price,
            secondarySupport = lows.getOrNull(1)?.price,
            recentHighs = highs.take(3),
            recentLows = lows.take(3)
        )
    }

    private fun buildNextWaveForecast(
        pair: CryptoPair,
        timeframe: Timeframe,
        effectiveSlopeScale: Double,
        direction: TradeDirection,
        validElliott: Boolean,
        elliottAudit: ElliottQualityAudit,
        isFormingW5: Boolean,
        isOverlap: Boolean,
        isTruncated: Boolean,
        buyAlert: Boolean,
        sellAlert: Boolean,
        bPrev: Double,
        bCurr: Double,
        sPrev: Double,
        sCurr: Double,
        buyDeltaPct: Double,
        sellDeltaPct: Double,
        fib: DualScaleFib,
        macroDaily: MacroDailyAlignment,
        hasRsiDiv: Boolean,
        latestRsi: Double,
        latestRsiSig: Double,
        hasTrendlineBreak: Boolean,
        tradeLevels: TradeLevels,
        score: ScoreBreakdown,
        waveContext: LiveWaveContext,
        reliability: PredictionReliability
    ): NextWaveForecast {
        val reasons = mutableListOf<String>()
        val isLong = direction == TradeDirection.LONG

        reasons.add(
            "MID-WAVE & VERIFICATION: ${waveContext.phase.shortLabel} (${waveContext.status.label}, progress ${String.format(Locale.US, "%.0f", waveContext.waveProgressPct)}% toward TP2, trigger ${PipCalculator.formatPriceForPair(waveContext.triggerPrice, pair)}). ${reliability.badgeText}."
        )
        reasons.add(
            "ELLIOTT STRUCTURE (${elliottAudit.structureType.shortLabel}): ${elliottAudit.alternationSummary}. W3/W1=${String.format(Locale.US, "%.2f", fib.r31)}, W5/(W1+W3)=${String.format(Locale.US, "%.2f", fib.r5_13)}."
        )

        val scaleTag = "${timeframe.label} scale=${String.format(Locale.US, "%.2f", effectiveSlopeScale)}"
        if (isLong) {
            reasons.add(
                if (buyAlert) {
                    "LEG POWER ($scaleTag): BUYING POWER ALERT — Buy W2→W4 (${String.format(Locale.US, "%.1f", bPrev)} → ${String.format(Locale.US, "%.1f", bCurr)}, +${String.format(Locale.US, "%.0f", buyDeltaPct)}%) while Sell W3→W5 weakened (-${String.format(Locale.US, "%.0f", sellDeltaPct)}%)."
                } else {
                    "LEG POWER ($scaleTag): Buy W2→W4 (${String.format(Locale.US, "%.1f", bPrev)} → ${String.format(Locale.US, "%.1f", bCurr)}) vs Sell W3→W5 (${String.format(Locale.US, "%.1f", sPrev)} → ${String.format(Locale.US, "%.1f", sCurr)})."
                }
            )
        } else {
            reasons.add(
                if (sellAlert) {
                    "LEG POWER ($scaleTag): SELLING POWER ALERT — Sell W2→W4 (${String.format(Locale.US, "%.1f", sPrev)} → ${String.format(Locale.US, "%.1f", sCurr)}, +${String.format(Locale.US, "%.0f", sellDeltaPct)}%) while Buy W3→W5 faded (-${String.format(Locale.US, "%.0f", buyDeltaPct)}%)."
                } else {
                    "LEG POWER ($scaleTag): Buy W3→W5 (${String.format(Locale.US, "%.1f", bPrev)} → ${String.format(Locale.US, "%.1f", bCurr)}) vs Sell W2→W4 (${String.format(Locale.US, "%.1f", sPrev)} → ${String.format(Locale.US, "%.1f", sCurr)})."
                }
            )
        }

        reasons.add(
            "DUAL-SCALE FIB PRZ: ${fib.confluenceCount}x confluence (W5/W4=${String.format(Locale.US, "%.2f", fib.r54)}, W5/W1=${String.format(Locale.US, "%.2f", fib.r51)}, live PRZ dist ${String.format(Locale.US, "%.1f", fib.przDistPct)}%)."
        )

        val headline = when {
            waveContext.phase == WavePositionPhase.INVALIDATED -> "STRUCTURE INVALIDATED — REBUILDING COUNT"
            !validElliott -> "${elliottAudit.structureType.shortLabel} — NO IMPULSE REVERSAL"
            waveContext.phase == WavePositionPhase.MID_WAVE_TRIGGERED && isLong -> "MID-WAVE BULLISH IMPULSE — TRIGGER ACTIVE"
            waveContext.phase == WavePositionPhase.MID_WAVE_TRIGGERED && !isLong -> "MID-WAVE BEARISH IMPULSE — TRIGGER ACTIVE"
            waveContext.phase == WavePositionPhase.MID_WAVE_EXTENDED -> "PREDICTION VERIFIED IN-FLIGHT — LATE ENTRY"
            waveContext.phase == WavePositionPhase.APPROACHING_PRZ -> "MID-W5 HEADING INTO PRZ — WAIT TRIGGER"
            score.totalScore >= 80.0 && isLong -> "NEXT WAVE: BULLISH IMPULSE REVERSAL"
            score.totalScore >= 80.0 && !isLong -> "NEXT WAVE: BEARISH REVERSAL IMPULSE"
            isFormingW5 && isLong -> "EARLY FORMING W5 BOTTOM — WATCH BREAKOUT"
            isFormingW5 && !isLong -> "EARLY FORMING W5 TOP — WATCH BREAKDOWN"
            else -> "CONSOLIDATING — AWAITING 4H TRIGGER"
        }

        val stageLabel = "${waveContext.phase.shortLabel} • ${waveContext.status.label}"

        return NextWaveForecast(
            headline = headline,
            projectedDirection = direction,
            projectedTargetPrice = tradeLevels.tp2Price,
            projectedMidPrice = tradeLevels.tp1Price,
            waveStageLabel = stageLabel,
            reasoningSteps = reasons
        )
    }

    val MULTI_KEY_COMPARATOR: Comparator<CoinAnalysis> = Comparator { a, b ->
        val invA = a.waveContext.phase == WavePositionPhase.INVALIDATED
        val invB = b.waveContext.phase == WavePositionPhase.INVALIDATED
        if (invA != invB) return@Comparator if (invA) 1 else -1

        val confCmp = b.reliability.confidenceScore.compareTo(a.reliability.confidenceScore)
        if (confCmp != 0) return@Comparator confCmp

        val stCmp = b.signalState.priority.compareTo(a.signalState.priority)
        if (stCmp != 0) return@Comparator stCmp

        val sCmp = b.score.totalScore.compareTo(a.score.totalScore)
        if (sCmp != 0) return@Comparator sCmp

        val rrA = a.tradeLevels?.rr1 ?: 0.0
        val rrB = b.tradeLevels?.rr1 ?: 0.0
        val rrCmp = rrB.compareTo(rrA)
        if (rrCmp != 0) return@Comparator rrCmp

        b.volume24hUsd.compareTo(a.volume24hUsd)
    }
}
