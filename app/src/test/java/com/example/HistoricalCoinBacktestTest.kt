package com.example

import com.example.data.remote.ExchangeProvider
import com.example.data.remote.FallbackMarketDataProvider
import com.example.data.remote.MarketDataClient
import com.example.quant.Candle
import com.example.quant.CryptoPair
import com.example.quant.EfpConfig
import com.example.quant.EfpQuantEngine
import com.example.quant.PipCalculator
import com.example.quant.Timeframe
import com.example.quant.Top20Pairs
import com.example.quant.TradeDirection
import com.example.quant.WavePositionPhase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Two separate test paths: deterministic simulated fixture checks and opt-in historical
 * exchange diagnostics. Historical diagnostics are OHLC-only research observations,
 * not execution-quality backtest or profitability validation.
 */
class HistoricalCoinBacktestTest {

    private data class VerifiedSetupResult(
        val entryTimeMs: Long,
        val direction: TradeDirection,
        val structure: String,
        val score: Double,
        val outcome: String,
        val rr: Double,
        val pct: Double
    )

    @Test
    fun simulatedFixtureIsExplicitDeterministicAndUsesOnlyClosedCandles() {
        val fixedNow = 1_700_000_000_000L
        val pair = Top20Pairs.bySymbol("BTC/USDT")
        val first = FallbackMarketDataProvider.generateCandles(pair, Timeframe.H4, 651, fixedNow)
        val second = FallbackMarketDataProvider.generateCandles(pair, Timeframe.H4, 651, fixedNow)
        assertEquals("Offline Sim", first.source)
        assertEquals(first.candles, second.candles)
        val closed = validatedClosedCandles(first.candles, fixedNow)
        assertEquals(650, closed.size)
        assertTrue(closed.all { it.closeTimeMs <= fixedNow })

        val prefix = closed.take(220)
        val asOf = prefix.last().closeTimeMs
        val a = EfpQuantEngine.analyze(pair, Timeframe.H4, prefix, 0.0, 0.0,
            dataSource = first.source, nowMs = asOf)
        val b = EfpQuantEngine.analyze(pair, Timeframe.H4, prefix, 0.0, 0.0,
            dataSource = second.source, nowMs = asOf)
        assertEquals(a.wavePivots, b.wavePivots)
        assertEquals(a.score.totalScore, b.score.totalScore, 0.0)
        assertTrue(a.score.totalScore in 0.0..100.0)
        assertTrue(a.wavePivots.all { it.timestampMs <= asOf })
    }

    @Test
    fun historicalDataCoverageRejectsMissingAndDuplicateBars() {
        val fixedNow = 1_700_000_000_000L
        val pair = Top20Pairs.bySymbol("BTC/USDT")
        // Keep 651 closed bars so a removed bar still meets the 650-bar minimum.
        // This exercises chronology/coverage independently of the count assertion.
        val fixture = FallbackMarketDataProvider.generateCandles(pair, Timeframe.H4, 652, fixedNow).candles
        val closed = fixture.filter { it.closeTimeMs <= fixedNow }
        assertEquals(651, closed.size)
        assertEquals(650, validatedClosedCandles(closed, fixedNow).size)
        val missing = closed.filterIndexed { index, _ -> index != 10 }
        val duplicate = closed.toMutableList().apply { add(10, closed[9]) }
        for (invalid in listOf(missing, duplicate, closed.reversed())) {
            assertTrue(
                "Missing, duplicate, and out-of-order bars must fail coverage validation",
                runCatching { validatedClosedCandles(invalid, fixedNow) }.exceptionOrNull() is AssertionError
            )
        }
    }

    @Test
    fun verifyUpgraded4hElliottEngineOnLiveHistoricalCoins() = runBlocking {
        assumeTrue(
            "Real-market diagnostics are disabled by default; set JSONIC_ENABLE_LIVE_DATA_TESTS=true explicitly.",
            System.getenv("JSONIC_ENABLE_LIVE_DATA_TESTS") == "true"
        )
        val asOf = System.currentTimeMillis()
        val client = MarketDataClient()
        val config = EfpConfig()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val targets = listOf(
            Top20Pairs.bySymbol("BTC/USDT"),
            Top20Pairs.bySymbol("ETH/USDT"),
            Top20Pairs.bySymbol("SOL/USDT"),
            Top20Pairs.bySymbol("BCH/USDT")
        )

        println("================ JSONIC TRADER 4H CANONICAL ELLIOTT VERIFICATION ================")
        for (pair in targets) {
            val fetched = requireNotNull(client.fetchCandles(pair, Timeframe.H4, limit = 651)) {
                "No exchange data for ${pair.symbol}; refusing simulated substitution."
            }
            assertTrue("Expected an identified exchange source, got ${fetched.source}",
                ExchangeProvider.entries.any { it.displayName == fetched.source })
            val candles = validatedClosedCandles(fetched.candles, asOf)
            assertEquals("Expected 650 closed 4H bars for ${pair.symbol}", 650, candles.size)

            val firstDate = fmt.format(Date(candles.first().openTimeMs))
            val lastDate = fmt.format(Date(candles.last().closeTimeMs))

            // 1. Live 4H Snapshot Verification
            val liveAnalysis = EfpQuantEngine.analyze(
                pair = pair,
                timeframe = Timeframe.H4,
                candles = candles.takeLast(220),
                change24hPct = 0.0,
                volume24hUsd = 0.0,
                config = config,
                dataSource = fetched.source,
                nowMs = candles.last().closeTimeMs
            )

            liveAnalysis.tradeLevels?.let { tl ->
                if (tl.direction == TradeDirection.LONG) {
                    assertTrue(tl.hardInvalidation < tl.sl1Price)
                    assertTrue(tl.sl1Price < tl.entryPrice)
                    assertTrue(tl.entryPrice < tl.tp1Price)
                    assertTrue(tl.tp1Price < tl.tp2Price)
                    assertTrue(tl.tp2Price < tl.tp3Price)
                } else {
                    assertTrue(tl.hardInvalidation > tl.sl1Price)
                    assertTrue(tl.sl1Price > tl.entryPrice)
                    assertTrue(tl.entryPrice > tl.tp1Price)
                    assertTrue(tl.tp1Price > tl.tp2Price)
                    assertTrue(tl.tp2Price > tl.tp3Price)
                }
            }

            // 2. Prefix-only OHLC diagnostic; fills, trading costs and intrabar ordering are not modeled.
            val outcomes = walkForward4hVerify(pair, candles, config, fetched.source)
            val wins = outcomes.count { it.outcome.startsWith("WIN") }
            val bes = outcomes.count { it.outcome == "BE_TP1" }
            val losses = outcomes.count { it.outcome == "LOSS" }
            val protectedPct = if (outcomes.isNotEmpty()) (wins + bes) * 100.0 / outcomes.size else 0.0
            val avgRR = if (outcomes.isNotEmpty()) outcomes.map { it.rr }.average() else 0.0

            println("\n[${pair.symbol} | 4H | Source=${fetched.source} | ${candles.size} bars | $firstDate -> $lastDate UTC]")
            println(
                "  LIVE 4H: price=${PipCalculator.formatPriceForPair(liveAnalysis.lastPrice, pair)} | " +
                    "structure=${liveAnalysis.elliottAudit.structureType.shortLabel} | " +
                    "grade=${liveAnalysis.grade.shortLabel} (${liveAnalysis.score.totalScore.toInt()}/100) | " +
                    "conf=${liveAnalysis.reliability.badgeText} | phase=${liveAnalysis.waveContext.phase.shortLabel} | " +
                    "alt=${liveAnalysis.elliottAudit.alternationSummary}"
            )
            println(
                "  4H OHLC DIAGNOSTIC (>=65; no fill/cost model): setups=${outcomes.size} (W:$wins / BE:$bes / L:$losses) | " +
                    "Protected=${String.format(Locale.US, "%.1f", protectedPct)}% | AvgRR=${String.format(Locale.US, "%+.2fR", avgRR)}"
            )
            outcomes.take(4).forEachIndexed { idx, r ->
                println(
                    "    #${idx + 1} ${fmt.format(Date(r.entryTimeMs))} ${r.direction} [${r.structure}] " +
                        "score=${r.score.toInt()} -> ${r.outcome} (${String.format(Locale.US, "%+.2fR", r.rr)}, ${PipCalculator.formatPct(r.pct)})"
                )
            }
        }
        println("=================================================================================")
    }

    private fun validatedClosedCandles(candles: List<Candle>, asOf: Long): List<Candle> {
        val interval = Timeframe.H4.intervalMs
        val closed = candles.filter { it.closeTimeMs <= asOf }
        assertTrue("At least 650 closed 4H bars required", closed.size >= 650)
        assertTrue("Invalid OHLCV or interval", closed.all { bar ->
            bar.closeTimeMs - bar.openTimeMs in (interval - 1)..interval &&
                bar.open.isFinite() && bar.high.isFinite() && bar.low.isFinite() &&
                bar.close.isFinite() && bar.volume.isFinite() && bar.low > 0.0 &&
                bar.low <= minOf(bar.open, bar.close) && bar.high >= maxOf(bar.open, bar.close) &&
                bar.volume >= 0.0
        })
        assertTrue("Duplicate, misordered, or missing 4H bars",
            closed.zipWithNext().all { (a, b) -> b.openTimeMs - a.openTimeMs == interval })
        return closed.takeLast(650)
    }

    private fun walkForward4hVerify(
        pair: CryptoPair,
        candles: List<Candle>,
        config: EfpConfig,
        dataSource: String
    ): List<VerifiedSetupResult> {
        val results = mutableListOf<VerifiedSetupResult>()
        val window = 180
        var i = window
        var lastP5Ts = -1L

        while (i < candles.size - 12) {
            val slice = candles.subList(i - window, i + 1)
            val analysis = EfpQuantEngine.analyze(
                pair, Timeframe.H4, slice, 0.0, 0.0, config,
                dataSource = dataSource, nowMs = slice.last().closeTimeMs
            )
            val tl = analysis.tradeLevels
            val p5Ts = analysis.wavePivots.lastOrNull()?.timestampMs ?: -1L
            val qualifies = tl != null &&
                analysis.validElliott &&
                analysis.score.totalScore >= 65.0 &&
                (analysis.waveContext.phase == WavePositionPhase.MID_WAVE_TRIGGERED ||
                    analysis.waveContext.phase == WavePositionPhase.AT_REVERSAL_PIVOT) &&
                p5Ts != lastP5Ts

            if (qualifies && tl != null) {
                lastP5Ts = p5Ts
                val isLong = tl.direction == TradeDirection.LONG
                var stop = tl.sl1Price
                var tp1Hit = false
                var exitPx = candles[minOf(i + 36, candles.lastIndex)].close
                var reason = "TIMEOUT"
                var exitIdx = minOf(i + 36, candles.lastIndex)

                for (j in (i + 1)..exitIdx) {
                    val b = candles[j]
                    val hitStop = if (isLong) b.low <= stop else b.high >= stop
                    if (hitStop) {
                        exitPx = stop
                        reason = if (tp1Hit) "BE_TP1" else "LOSS"
                        exitIdx = j
                        break
                    }
                    if (!tp1Hit && ((isLong && b.high >= tl.tp1Price) || (!isLong && b.low <= tl.tp1Price))) {
                        tp1Hit = true
                        stop = tl.entryPrice
                    }
                    if ((isLong && b.high >= tl.tp2Price) || (!isLong && b.low <= tl.tp2Price)) {
                        exitPx = tl.tp2Price
                        reason = "WIN_TP2"
                        exitIdx = j
                        break
                    }
                }
                if (reason == "TIMEOUT") {
                    val pctCheck = PipCalculator.calculatePctMove(tl.direction, tl.entryPrice, exitPx)
                    reason = if (pctCheck > 0) "WIN_TIME" else "LOSS"
                }
                val rr = PipCalculator.calculateRR(tl.direction, tl.entryPrice, tl.sl1Price, exitPx)
                val pct = PipCalculator.calculatePctMove(tl.direction, tl.entryPrice, exitPx)
                results.add(
                    VerifiedSetupResult(
                        entryTimeMs = candles[i].closeTimeMs,
                        direction = tl.direction,
                        structure = analysis.elliottAudit.structureType.shortLabel,
                        score = analysis.score.totalScore,
                        outcome = reason,
                        rr = rr,
                        pct = pct
                    )
                )
                i = exitIdx + 2
            } else {
                i += 2
            }
        }
        return results
    }
}
