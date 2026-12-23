package com.example.data.remote

import com.example.quant.Candle
import com.example.quant.CryptoPair
import com.example.quant.Timeframe
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Deterministic offline market data provider used ONLY when all live exchange APIs
 * (Binance Vision, OKX, Bybit) are unreachable. Always tagged as "Offline Sim".
 */
object FallbackMarketDataProvider {

    private val basePrices = mapOf(
        "BTC/USDT" to 96500.0,
        "ETH/USDT" to 3420.0,
        "SOL/USDT" to 218.5,
        "BNB/USDT" to 685.0,
        "XRP/USDT" to 2.38,
        "ADA/USDT" to 1.04,
        "AVAX/USDT" to 44.8,
        "LINK/USDT" to 23.4,
        "TON/USDT" to 6.15,
        "SUI/USDT" to 4.18,
        "DOT/USDT" to 8.65,
        "NEAR/USDT" to 6.82,
        "UNI/USDT" to 14.25,
        "AAVE/USDT" to 312.0,
        "LTC/USDT" to 114.5,
        "BCH/USDT" to 522.0,
        "ATOM/USDT" to 8.95,
        "ARB/USDT" to 0.98,
        "OP/USDT" to 2.16,
        "INJ/USDT" to 28.4
    )

    fun generateCandles(
        pair: CryptoPair,
        timeframe: Timeframe,
        limit: Int = 200,
        nowMs: Long = System.currentTimeMillis()
    ): CandleFetchResult {
        val count = limit.coerceIn(80, 1000)
        val anchor = basePrices[pair.symbol] ?: 10.0
        val seed = abs(pair.symbol.hashCode())
        val isBullReversalBias = (seed % 2 == 0)
        val volScale = when (timeframe) {
            Timeframe.M15 -> 0.0045
            Timeframe.H1 -> 0.0095
            Timeframe.H4 -> 0.0190
            Timeframe.D1 -> 0.0360
        }

        val alignedEnd = (nowMs / timeframe.intervalMs) * timeframe.intervalMs
        val startOpen = alignedEnd - (count - 1).toLong() * timeframe.intervalMs

        // Build structured multi-wave price path so Elliott / Fib / Leg Power math can be exercised offline
        val prices = DoubleArray(count)
        var cursor = anchor * (if (isBullReversalBias) 1.08 else 0.92)
        val phaseShift = (seed % 17) * 0.27

        for (i in 0 until count) {
            val progress = i.toDouble() / count
            val macroCycle = sin(progress * 4.5 * PI + phaseShift) * 0.065
            val subWave = sin(progress * 15.0 * PI + phaseShift * 1.4) * 0.026
            val microRipple = cos(progress * 37.0 * PI + seed % 11) * 0.008

            // Final 75 bars shape a clear 5-wave EFP structure (alternating bullish/bearish reversal setups)
            val tailIndex = i - (count - 75)
            val targetPrice = if (tailIndex >= 0) {
                val t = tailIndex.toDouble() / 74.0
                val waveShape = if (isBullReversalBias) {
                    // Bearish 5-wave into Ending Diagonal / Truncated W5 bottom + initial reversal
                    when {
                        t < 0.14 -> 1.00 + 0.08 * (t / 0.14)                      // Up to P0
                        t < 0.30 -> 1.08 - 0.12 * ((t - 0.14) / 0.16)             // W1 down to P1 (0.96)
                        t < 0.44 -> 0.96 + 0.06 * ((t - 0.30) / 0.14)             // W2 up to P2 (1.02 < 1.08)
                        t < 0.66 -> 1.02 - 0.17 * ((t - 0.44) / 0.22)             // W3 down to P3 (0.85)
                        t < 0.84 -> 0.85 + 0.13 * ((t - 0.66) / 0.18)             // W4 strong buy up to P4 (0.98 > P1 overlap)
                        t < 0.94 -> 0.98 - 0.115 * ((t - 0.84) / 0.10)            // W5 weaker sell down to P5 (0.865 > P3 truncated)
                        else -> 0.865 + 0.045 * ((t - 0.94) / 0.06)               // Reversal breakout
                    }
                } else {
                    // Bullish 5-wave into Exhausted Top + initial Short breakdown
                    when {
                        t < 0.14 -> 1.00 - 0.07 * (t / 0.14)                      // Down to P0 (0.93)
                        t < 0.30 -> 0.93 + 0.12 * ((t - 0.14) / 0.16)             // W1 up to P1 (1.05)
                        t < 0.44 -> 1.05 - 0.06 * ((t - 0.30) / 0.14)             // W2 down to P2 (0.99 > 0.93)
                        t < 0.66 -> 0.99 + 0.18 * ((t - 0.44) / 0.22)             // W3 up to P3 (1.17)
                        t < 0.84 -> 1.17 - 0.14 * ((t - 0.66) / 0.18)             // W4 strong sell to P4 (1.03 < P1 overlap)
                        t < 0.94 -> 1.03 + 0.12 * ((t - 0.84) / 0.10)             // W5 weak buy to P5 (1.15 < P3 truncated)
                        else -> 1.15 - 0.04 * ((t - 0.94) / 0.06)                 // Breakdown
                    }
                }
                val noise = sin(tailIndex * 1.9 + seed) * volScale * 0.18
                anchor * (waveShape + noise)
            } else {
                anchor * (1.0 + macroCycle + subWave + microRipple)
            }
            cursor = targetPrice.coerceAtLeast(pair.pipSize * 10.0)
            prices[i] = cursor
        }

        val candles = ArrayList<Candle>(count)
        for (i in 0 until count) {
            val openTs = startOpen + i.toLong() * timeframe.intervalMs
            val close = prices[i]
            val open = if (i == 0) close * (1.0 - volScale * 0.2) else prices[i - 1]
            val bodyHi = max(open, close)
            val bodyLo = min(open, close)
            val wickRatio = 0.25 + (abs(sin(i * 1.3 + seed)) * 0.45)
            val high = bodyHi * (1.0 + volScale * wickRatio * 0.45)
            val low = (bodyLo * (1.0 - volScale * wickRatio * 0.45)).coerceAtLeast(pair.pipSize)
            val vol = (120_000_000.0 / anchor) * (0.65 + abs(cos(i * 0.7 + seed)) * 0.9)

            candles.add(
                Candle(
                    openTimeMs = openTs,
                    closeTimeMs = openTs + timeframe.intervalMs - 1L,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = vol
                )
            )
        }
        return CandleFetchResult(candles = candles, source = "Offline Sim")
    }

    fun generateTickers(pairs: List<CryptoPair>, nowMs: Long = System.currentTimeMillis()): Map<String, TickerSnapshot> {
        return pairs.associate { pair ->
            val res = generateCandles(pair, Timeframe.H4, limit = 90, nowMs = nowMs)
            val last = res.candles.last().close
            val ref = res.candles[(res.candles.lastIndex - 6).coerceAtLeast(0)].open
            val pct = if (ref > 0.0) (last - ref) / ref * 100.0 else 0.0
            val volUsd = res.candles.takeLast(6).sumOf { it.volume * it.close }
            pair.symbol to TickerSnapshot(
                symbol = pair.symbol,
                lastPrice = last,
                change24hPct = pct,
                volume24hUsd = volUsd,
                source = "Offline Sim"
            )
        }
    }
}
