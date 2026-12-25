package com.example

import com.example.data.local.AuthSessionStore
import com.example.data.local.PredictionAuditOutcome
import com.example.data.local.TradePositionEntity
import com.example.data.local.TradeStatus
import com.example.data.remote.ExchangeNormalizer
import com.example.data.remote.ExchangeProvider
import com.example.data.remote.ExportAndWebhookHelper
import com.example.quant.Candle
import com.example.quant.CandleReplaySettler
import com.example.quant.DailyTrend
import com.example.quant.EfpConfig
import com.example.quant.EfpQuantEngine
import com.example.quant.PipCalculator
import com.example.quant.PivotMode
import com.example.quant.PredictionAuditTracker
import com.example.quant.Timeframe
import com.example.quant.Top20Pairs
import com.example.quant.TradeDirection
import com.example.quant.WavePositionPhase
import com.example.quant.WaveStructureType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.atan

class EfpQuantEngineTest {

    @Test
    fun exclusive4hScanScopeAndSlopeScaleDefaultsPreventAngleSaturation() {
        assertEquals(listOf(Timeframe.H4), Timeframe.SCAN_TIMEFRAMES)
        val cfg = EfpConfig()
        assertEquals(2.20, cfg.slopeScaleFor(Timeframe.H4), 1e-6)

        val leg4h = EfpQuantEngine.computeLegPower(
            waveNumber = 3,
            idxA = 10,
            priceA = 100.0,
            idxB = 16,
            priceB = 125.0,
            slopeScale = cfg.slopeScaleFor(Timeframe.H4)
        )
        val expectedSlope = atan(25.0 / (6.0 * 2.20)) * 180.0 / PI
        assertEquals(expectedSlope, leg4h.slopeDeg, 1e-6)
        assertTrue("4H slope should stay well below 75 deg saturation, got ${leg4h.slopeDeg}", leg4h.slopeDeg < 70.0)
    }

    @Test
    fun dualScaleFibonacciLinearAndLogAreAccurate() {
        val lo = 100.0
        val hi = 400.0
        assertEquals(250.0, EfpQuantEngine.fibLin(lo, hi, 0.5), 1e-6)
        assertEquals(200.0, EfpQuantEngine.fibLog(lo, hi, 0.5), 1e-6)
        assertTrue(EfpQuantEngine.fibLog(lo, hi, 0.618) < EfpQuantEngine.fibLin(lo, hi, 0.618))
    }

    @Test
    fun pipCalculatorComputesLongAndShortPipsAndRR() {
        val btc = Top20Pairs.bySymbol("BTC/USDT")
        val longPips = PipCalculator.calculatePips(TradeDirection.LONG, 60000.0, 60450.0, btc.pipSize)
        val shortPips = PipCalculator.calculatePips(TradeDirection.SHORT, 60000.0, 59600.0, btc.pipSize)
        val rr = PipCalculator.calculateRR(TradeDirection.LONG, 60000.0, 59500.0, 61500.0)

        assertEquals(450.0, longPips, 1e-6)
        assertEquals(400.0, shortPips, 1e-6)
        assertEquals(3.0, rr, 1e-6)
    }

    @Test
    fun exchangeNormalizerMapsSymbolsIntervalsAndSortsAscending() {
        val btc = Top20Pairs.bySymbol("BTC/USDT")
        assertEquals("BTCUSDT", ExchangeNormalizer.symbolFor(btc, ExchangeProvider.BINANCE))
        assertEquals("BTC-USDT", ExchangeNormalizer.symbolFor(btc, ExchangeProvider.OKX))
        assertEquals("BTCUSDT", ExchangeNormalizer.symbolFor(btc, ExchangeProvider.BYBIT))

        assertEquals("4h", ExchangeNormalizer.intervalFor(Timeframe.H4, ExchangeProvider.BINANCE))
        assertEquals("4H", ExchangeNormalizer.intervalFor(Timeframe.H4, ExchangeProvider.OKX))
        assertEquals("240", ExchangeNormalizer.intervalFor(Timeframe.H4, ExchangeProvider.BYBIT))

        val raw = listOf(
            Candle(3000L, 3999L, 102.0, 105.0, 101.0, 104.0, 10.0),
            Candle(1000L, 1999L, 100.0, 101.0, 99.0, 100.5, 10.0),
            Candle(2000L, 2999L, 0.0, 0.0, 0.0, 0.0, 0.0),
            Candle(2000L, 2999L, 100.5, 103.0, 100.0, 102.0, 12.0),
            Candle(1000L, 1999L, 100.0, 102.0, 99.5, 101.0, 15.0)
        )
        val normalized = ExchangeNormalizer.normalizeCandles(raw)
        assertEquals(3, normalized.size)
        assertEquals(1000L, normalized[0].openTimeMs)
        assertEquals(2000L, normalized[1].openTimeMs)
        assertEquals(3000L, normalized[2].openTimeMs)
        assertEquals(101.0, normalized[0].close, 1e-6)
    }

    @Test
    fun canonicalCleanFiveWaveImpulsePassesAllElliottLawsAndGuidelines() {
        // Canonical Bearish 5-Wave Impulse (High-Low-High-Low-High-Low -> Bullish Reversal):
        // P0=300 -> P1=260 (W1=40)
        // P2=286 (W2=26, deep 65% sharp retrace, 8 bars)
        // P3=214 (W3=72, 1.80x W1 extended, breaks P1=260!)
        // P4=238 (W4=24, shallow 33% retrace, 16 bars -> clear depth & time alternation, non-overlap P4=238 < P1=260!)
        // P5=185 (W5=53, ~0.616 * (P0->P3=86)!)
        // Bounce to 198 on bar 91 -> Active Mid-Wave Long
        val waypoints = listOf(
            0 to 270.0,
            10 to 300.0, // P0 High
            22 to 260.0, // P1 Low
            30 to 286.0, // P2 High (deep 65%, fast 8 bars)
            50 to 214.0, // P3 Low (extended 1.8x W1)
            66 to 238.0, // P4 High (shallow 33%, slow 16 bars, P4 < P1 non-overlap)
            84 to 185.0, // P5 Low (W5 = 53 ≈ 0.618 * 86)
            88 to 199.0  // Mid-wave bullish trigger
        )
        val candles = buildInterpolatedCandles(waypoints)
        val analysis = EfpQuantEngine.analyze(
            pair = Top20Pairs.bySymbol("BCH/USDT"),
            timeframe = Timeframe.H4,
            candles = candles,
            change24hPct = 1.8,
            volume24hUsd = 420_000_000.0,
            config = EfpConfig(pivotLeft = 5, pivotRight = 5, formingW5MinRight = 2)
        )

        val audit = analysis.elliottAudit
        assertTrue("Expected valid canonical Elliott impulse", analysis.validElliott)
        assertEquals(WaveStructureType.CLEAN_IMPULSE, audit.structureType)
        assertTrue("Law 1: W2 must respect P0", audit.rule1W2RespectsP0)
        assertTrue("Law 2: W3 must not be shortest", audit.rule2W3NotShortest)
        assertTrue("Law 2b: W3 must break beyond W1", audit.rule2bW3BreaksW1)
        assertTrue("Law 3: Clean impulse must have non-overlapping W4", audit.rule3NonOverlapImpulse)
        assertTrue("Guideline: W2 deep/fast vs W4 shallow/slow alternation", audit.guidelineAlternation)
        assertTrue("Guideline: W3 extended >= 1.272*W1", audit.guidelineW3Extended)
        assertTrue("Guideline: W5 Fib harmony with 0.618*(P0->P3)", audit.guidelineW5FibHarmony)
        assertNotNull(analysis.fib)
        assertTrue("W5/(P0->P3) should be near 0.618, got ${analysis.fib!!.r5_13}", analysis.fib!!.r5_13 in 0.50..0.75)
    }

    @Test
    fun contractingTriangleCorrectiveChopIsRejectedAsFalseImpulse() {
        // Sideways converging A-B-C-D-E Contracting Triangle (each swing smaller than prior):
        // P0=150 -> P1=100 (50) -> P2=142 (42) -> P3=110 (32, fails to break P1!) -> P4=134 (24) -> P5=118 (16)
        val waypoints = listOf(
            0 to 125.0,
            10 to 150.0,
            22 to 100.0,
            34 to 142.0,
            46 to 110.0,
            58 to 134.0,
            70 to 118.0,
            74 to 122.0
        )
        val candles = buildInterpolatedCandles(waypoints)
        val analysis = EfpQuantEngine.analyze(
            pair = Top20Pairs.bySymbol("ATOM/USDT"),
            timeframe = Timeframe.H4,
            candles = candles,
            change24hPct = -0.3,
            volume24hUsd = 90_000_000.0,
            config = EfpConfig(pivotLeft = 4, pivotRight = 4, formingW5MinRight = 2)
        )

        assertFalse("Contracting Triangle chop must NOT pass as valid 5-wave impulse", analysis.validElliott)
        assertEquals(WaveStructureType.CONTRACTING_TRIANGLE, analysis.elliottAudit.structureType)
        assertFalse("Law 2b must fail because wave C/3 never broke wave A/1", analysis.elliottAudit.rule2bW3BreaksW1)
    }

    @Test
    fun earlyFormingW5DetectsWithOnlyTwoRightBarsAndEnforcesStrictLevelOrder() {
        val waypoints = listOf(
            0 to 170.0,
            10 to 200.0, // P0 High
            22 to 150.0, // P1 Low
            32 to 175.0, // P2 High
            48 to 110.0, // P3 Low
            64 to 155.0, // P4 High (Ending Diagonal overlap > P1=150, respects P2=175)
            74 to 118.0, // P5 Low (3 bars from end -> Early Forming W5)
            77 to 132.0  // Mid-wave bullish bounce!
        )
        val candles = buildInterpolatedCandles(waypoints)
        val dailyBull = (0 until 55).map { d ->
            val p = 90.0 + d * 1.2
            Candle(
                openTimeMs = 1_690_000_000_000L + d * Timeframe.D1.intervalMs,
                closeTimeMs = 1_690_000_000_000L + (d + 1) * Timeframe.D1.intervalMs - 1L,
                open = p - 0.5, high = p + 1.0, low = p - 1.0, close = p, volume = 50000.0
            )
        }

        val analysis = EfpQuantEngine.analyze(
            pair = Top20Pairs.bySymbol("SOL/USDT"),
            timeframe = Timeframe.H4,
            candles = candles,
            change24hPct = 2.4,
            volume24hUsd = 850_000_000.0,
            config = EfpConfig(pivotLeft = 5, pivotRight = 5, formingW5MinRight = 2),
            dailyCandles = dailyBull
        )

        assertTrue("Expected early Forming W5 detection", analysis.isFormingW5)
        assertTrue("Expected valid Elliott 5-wave", analysis.validElliott)
        assertTrue("Expected Ending Diagonal overlap P4 > P1", analysis.isOverlap)
        assertTrue("Expected Truncated W5 P5 > P3", analysis.isTruncated)
        assertTrue("Expected Buying Power Alert", analysis.buyAlertCond)
        assertNotNull("Expected W4->W5 breakout trendline", analysis.breakoutTrendline)
        assertEquals(DailyTrend.BULLISH, analysis.macroDaily.trend)
        assertTrue("Expected 1D ALIGNED for Long setup", analysis.macroDaily.isAlignedWithSetup)

        val tl = analysis.tradeLevels!!
        assertTrue("Hard Inv must be < SL1", tl.hardInvalidation < tl.sl1Price)
        assertTrue("SL1 must be < Entry", tl.sl1Price < tl.entryPrice)
        assertTrue("Entry must be < TP1", tl.entryPrice < tl.tp1Price)
        assertTrue("TP1 must be < TP2", tl.tp1Price < tl.tp2Price)
        assertTrue("TP2 must be < TP3", tl.tp2Price < tl.tp3Price)

        val fib = analysis.fib!!
        val przBandPct = (fib.przUpper - fib.przLower) / fib.przCenter * 100.0
        assertTrue("PRZ band should be tight (< 12%), got $przBandPct%", przBandPct < 12.0)
        assertTrue("Expected high confidence score", analysis.reliability.confidenceScore >= 65.0)
    }

    @Test
    fun midWaveApproachingAndInvalidatedPhasesSortBelowVerifiedActiveTrigger() {
        val baseActive = buildInterpolatedCandles(
            listOf(0 to 170.0, 10 to 200.0, 22 to 150.0, 32 to 175.0, 48 to 110.0, 64 to 155.0, 74 to 118.0, 78 to 135.0)
        )
        val midW5Plunging = buildInterpolatedCandles(
            listOf(0 to 170.0, 10 to 200.0, 22 to 150.0, 32 to 175.0, 48 to 110.0, 64 to 155.0, 74 to 124.0)
        )
        val invalidated = buildInterpolatedCandles(
            listOf(0 to 170.0, 10 to 200.0, 22 to 150.0, 32 to 175.0, 48 to 110.0, 64 to 155.0, 74 to 118.0, 78 to 124.0, 82 to 98.0)
        )

        val sol = Top20Pairs.bySymbol("SOL/USDT")
        val aActive = EfpQuantEngine.analyze(sol, Timeframe.H4, baseActive, 2.0, 1e9, externalVerifiedHits = 4, externalTotalAudits = 5)
        val aMidApproach = EfpQuantEngine.analyze(sol, Timeframe.H4, midW5Plunging, -3.0, 1e9)
        val aInvalid = EfpQuantEngine.analyze(sol, Timeframe.H4, invalidated, -9.0, 1e9)

        assertEquals(WavePositionPhase.APPROACHING_PRZ, aMidApproach.waveContext.phase)
        assertFalse("Approaching PRZ should NOT prematurely fire trigger", aMidApproach.waveContext.isTriggerActivated)
        assertEquals(WavePositionPhase.INVALIDATED, aInvalid.waveContext.phase)

        val ranked = listOf(aInvalid, aMidApproach, aActive).sortedWith(EfpQuantEngine.MULTI_KEY_COMPARATOR)
        assertEquals("Active verified trigger must rank #1", aActive, ranked.first())
        assertEquals("Invalidated prediction must rank last", aInvalid, ranked.last())
        assertTrue(aActive.reliability.confidenceScore > aMidApproach.reliability.confidenceScore)
        assertTrue(aMidApproach.reliability.confidenceScore > aInvalid.reliability.confidenceScore)
    }

    @Test
    fun atrZigZagModeAndCustomWeightsNormalizeCleanly() {
        val waypoints = listOf(
            0 to 100.0, 12 to 135.0, 24 to 112.0, 38 to 165.0, 52 to 132.0, 64 to 158.0, 70 to 146.0
        )
        val candles = buildInterpolatedCandles(waypoints)
        val cfg = EfpConfig(
            pivotMode = PivotMode.ATR_ZIGZAG,
            atrZigZagMultiplier = 1.6,
            weightElliott = 40.0,
            weightFibPrz = 40.0,
            weightLegPower = 60.0,
            weightMomentum = 20.0
        )
        val weights = cfg.normalizedWeights()
        assertEquals(100.0, weights.elliott + weights.fibPrz + weights.legPower + weights.momentum, 1e-6)

        val analysis = EfpQuantEngine.analyze(Top20Pairs.bySymbol("ETH/USDT"), Timeframe.H4, candles, -1.2, 2e9, config = cfg)
        assertTrue("ATR ZigZag should extract alternating pivots", analysis.allPivots.size >= 4)
        for (i in 1 until analysis.allPivots.size) {
            assertTrue("ATR ZigZag pivots must strictly alternate", analysis.allPivots[i].isHigh != analysis.allPivots[i - 1].isHigh)
        }
        assertTrue(analysis.score.totalScore in 0.0..100.0)
    }

    @Test
    fun predictionAuditTrackerVerifiesAccurateAndFailedPredictions() {
        val waypoints = listOf(
            0 to 170.0, 10 to 200.0, 22 to 150.0, 32 to 175.0, 48 to 110.0, 64 to 155.0, 74 to 118.0, 78 to 135.0
        )
        val candles = buildInterpolatedCandles(waypoints)
        val analysis = EfpQuantEngine.analyze(Top20Pairs.bySymbol("SOL/USDT"), Timeframe.H4, candles, 3.0, 9e8)
        val audit = PredictionAuditTracker.buildAuditRecordIfTriggered(analysis, nowMs = candles.last().closeTimeMs)
        assertNotNull("Expected triggered setup to emit a tracked PredictionAuditEntity", audit)

        val baseTs = candles.last().closeTimeMs + 1_000L
        val rallyBar = Candle(
            openTimeMs = baseTs,
            closeTimeMs = baseTs + Timeframe.M15.intervalMs,
            open = audit!!.triggerPrice,
            high = audit.tp2Price * 1.01,
            low = audit.triggerPrice * 0.995,
            close = audit.tp2Price,
            volume = 5000.0
        )
        val verified = PredictionAuditTracker.evaluateAuditAgainstCandles(audit, listOf(rallyBar), nowMs = rallyBar.closeTimeMs + 1000L)
        assertEquals(PredictionAuditOutcome.VERIFIED_TP2, verified.outcome)
        assertTrue(verified.outcome.isAccurate)

        val crashBar = Candle(
            openTimeMs = baseTs,
            closeTimeMs = baseTs + Timeframe.M15.intervalMs,
            open = audit.triggerPrice,
            high = audit.triggerPrice * 1.002,
            low = audit.hardInvalidationPrice * 0.98,
            close = audit.hardInvalidationPrice * 0.99,
            volume = 5000.0
        )
        val failed = PredictionAuditTracker.evaluateAuditAgainstCandles(audit, listOf(crashBar), nowMs = crashBar.closeTimeMs + 1000L)
        assertEquals(PredictionAuditOutcome.FAILED_INV, failed.outcome)
        assertFalse(failed.outcome.isAccurate)
    }

    @Test
    fun replaySettlerArmsAutoBreakevenOnTp1AndDoesNotAdvanceEmptyTimestamp() {
        val openPos = TradePositionEntity(
            id = 1L,
            userEmail = "arshia@jsonic.ai",
            symbol = "ETH/USDT",
            timeframeCode = "4h",
            directionName = TradeDirection.LONG.name,
            statusName = TradeStatus.OPEN.name,
            entryPrice = 3000.0,
            sl1Price = 2900.0,
            effectiveStopPrice = 2900.0,
            hardInvalidationPrice = 2850.0,
            tp1Price = 3100.0,
            tp2Price = 3200.0,
            tp3Price = 3350.0,
            currentOrClosePrice = 3000.0,
            pipSize = 0.1,
            realizedPips = 0.0,
            realizedPct = 0.0,
            realizedRR = 0.0,
            efpScore = 85.0,
            patternLabel = "Ending Diagonal",
            gradeLabel = "CLASS A",
            tp1Reached = false,
            tp2Reached = false,
            breakevenArmed = false,
            autoBreakevenEnabled = true,
            openedAtMs = 1_000_000L,
            lastEvaluatedAtMs = 1_000_000L
        )

        val emptyOutcome = CandleReplaySettler.replay(openPos, emptyList(), nowMs = 9_999_999L)
        assertEquals(1_000_000L, emptyOutcome.updatedPosition.lastEvaluatedAtMs)

        val bars15m = listOf(
            Candle(1_000_000L, 1_900_000L, 3005.0, 3120.0, 2995.0, 3080.0, 100.0),
            Candle(1_900_000L, 2_800_000L, 3080.0, 3090.0, 2990.0, 2995.0, 100.0)
        )

        val outcome = CandleReplaySettler.replay(openPos, bars15m, nowMs = 3_000_000L)
        assertTrue(outcome.tp1NewlyReached)
        assertTrue(outcome.updatedPosition.tp1Reached)
        assertTrue(outcome.updatedPosition.breakevenArmed)
        assertEquals(TradeStatus.BREAKEVEN_AFTER_TP1, outcome.updatedPosition.status)
        assertEquals(0.0, outcome.updatedPosition.realizedPips, 1e-6)
        assertNotNull(outcome.settlementEvent)
    }

    @Test
    fun authSessionStoreValidatesEmailsAndHashesPasscodesWithSalts() {
        assertTrue(AuthSessionStore.isValidEmail("arshia@jsonic.ai"))
        assertTrue(AuthSessionStore.isValidEmail("trader.pro+1@gmail.com"))
        assertFalse(AuthSessionStore.isValidEmail("invalid-email"))
        assertFalse(AuthSessionStore.isValidEmail("@nodomain.com"))
        assertFalse(AuthSessionStore.isValidEmail("user@tld"))

        val salt1 = AuthSessionStore.generateSalt()
        val salt2 = AuthSessionStore.generateSalt()
        assertNotEquals(salt1, salt2)

        val h1 = AuthSessionStore.hashPasscode(salt1, "2026PIN")
        val h1Again = AuthSessionStore.hashPasscode(salt1, "2026PIN")
        val h2 = AuthSessionStore.hashPasscode(salt2, "2026PIN")
        assertEquals(64, h1.length)
        assertEquals(h1, h1Again)
        assertNotEquals(h1, h2)
    }

    @Test
    fun exportHelperProducesValidJsonAndCsv() {
        val candles = buildInterpolatedCandles(
            listOf(0 to 170.0, 10 to 200.0, 22 to 150.0, 32 to 175.0, 48 to 110.0, 64 to 155.0, 74 to 118.0, 77 to 132.0)
        )
        val analysis = EfpQuantEngine.analyze(Top20Pairs.bySymbol("SOL/USDT"), Timeframe.H4, candles, 2.1, 1e9)
        val json = ExportAndWebhookHelper.analysisToJson(analysis)
        val csv = ExportAndWebhookHelper.analysisToCsv(listOf(analysis))
        assertTrue(json.contains("\"SOL/USDT\""))
        assertTrue(json.contains("\"dual_scale_fib\""))
        assertTrue(csv.contains("SOL/USDT"))
        assertTrue(csv.lines().size >= 2)
    }

    @Test
    fun closedBarStructuralLockPreventsMidCandlePivotRepainting() {
        val base = buildInterpolatedCandles(
            listOf(0 to 270.0, 10 to 300.0, 22 to 260.0, 30 to 286.0, 50 to 214.0, 66 to 238.0, 84 to 185.0, 88 to 199.0)
        )
        val openStart = base.last().closeTimeMs + 1L
        val openClose = openStart + Timeframe.H4.intervalMs - 1L
        val liveTickA = Candle(openStart, openClose, 199.0, 202.0, 196.0, 200.0, 9000.0)
        val liveTickB = Candle(openStart, openClose, 199.0, 207.0, 192.0, 204.5, 11000.0)
        val nowMidBar = openStart + 3_600_000L // 1 hour into an unclosed 4H bar

        val bch = Top20Pairs.bySymbol("BCH/USDT")
        val a1 = EfpQuantEngine.analyze(bch, Timeframe.H4, base + liveTickA, 1.2, 4e8, nowMs = nowMidBar)
        val a2 = EfpQuantEngine.analyze(bch, Timeframe.H4, base + liveTickB, 2.4, 4e8, nowMs = nowMidBar)

        assertEquals("Closed-bar structural pivots must NOT repaint mid-candle", a1.wavePivots, a2.wavePivots)
        assertEquals("Structure classification must remain stable mid-candle", a1.elliottAudit.structureType, a2.elliottAudit.structureType)
    }

    @Test
    fun adaptivePipSizingPreventsOversizedStopLossOnRepricedAltcoins() {
        val op = Top20Pairs.bySymbol("OP/USDT")
        // OP dropped to ~$0.0647 while legacy pipSize was 0.005 (7.7% of price!)
        val effPip = op.effectivePipSize(0.0647)
        assertTrue("Effective pip must adapt down to <= 0.0005, got $effPip", effPip <= 0.0005)

        val waypoints = listOf(
            0 to 0.095, 10 to 0.105, 22 to 0.088, 30 to 0.098, 50 to 0.072, 66 to 0.081, 84 to 0.062, 88 to 0.065
        )
        val candles = buildInterpolatedCandles(waypoints)
        val analysis = EfpQuantEngine.analyze(op, Timeframe.H4, candles, -1.0, 1e8)
        val tl = analysis.tradeLevels!!
        assertTrue("SL1 riskPct must stay bounded <= 7.5% (not 31%!), got ${tl.riskPct}%", tl.riskPct <= 7.5)
        assertTrue("RR1 must be >= 1.35, got ${tl.rr1}", tl.rr1 >= 1.35)
    }

    private fun buildInterpolatedCandles(waypoints: List<Pair<Int, Double>>): List<Candle> {
        val out = mutableListOf<Candle>()
        val baseTs = 1_700_000_000_000L
        for (seg in 0 until waypoints.lastIndex) {
            val (i0, p0) = waypoints[seg]
            val (i1, p1) = waypoints[seg + 1]
            val steps = i1 - i0
            for (s in 0 until steps) {
                val idx = i0 + s
                val t = s.toDouble() / steps
                val close = p0 + (p1 - p0) * t
                val open = if (out.isEmpty()) close else out.last().close
                val hi = maxOf(open, close) * 1.003
                val lo = minOf(open, close) * 0.997
                out.add(
                    Candle(
                        openTimeMs = baseTs + idx * Timeframe.H4.intervalMs,
                        closeTimeMs = baseTs + (idx + 1) * Timeframe.H4.intervalMs - 1L,
                        open = open,
                        high = hi,
                        low = lo,
                        close = close,
                        volume = 10000.0
                    )
                )
            }
        }
        val (lastIdx, lastP) = waypoints.last()
        out.add(
            Candle(
                openTimeMs = baseTs + lastIdx * Timeframe.H4.intervalMs,
                closeTimeMs = baseTs + (lastIdx + 1) * Timeframe.H4.intervalMs - 1L,
                open = out.last().close,
                high = lastP * 1.003,
                low = lastP * 0.997,
                close = lastP,
                volume = 12000.0
            )
        )
        return out
    }
}
