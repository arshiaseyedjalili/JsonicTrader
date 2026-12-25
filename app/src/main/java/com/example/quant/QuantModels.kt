package com.example.quant

import java.util.Locale

enum class Timeframe(
    val code: String,
    val label: String,
    val intervalMs: Long,
    val okxBar: String,
    val bybitInterval: String,
    val defaultSlopeScale: Double
) {
    H4("4h", "4H", 14_400_000L, "4H", "240", 2.20),
    H1("1h", "1H", 3_600_000L, "1H", "60", 1.10),
    M15("15m", "15M", 900_000L, "15m", "15", 0.55),
    D1("1d", "1D", 86_400_000L, "1D", "D", 3.50);

    fun higherTimeframe(): Timeframe = when (this) {
        M15 -> H1
        H1 -> H4
        H4 -> D1
        D1 -> D1
    }

    companion object {
        // Platform operates exclusively on 4H for market scanning (1D macro context, 15m internal replay only)
        val PRIMARY_SCAN_TIMEFRAME: Timeframe = H4
        val SCAN_TIMEFRAMES: List<Timeframe> = listOf(H4)
    }
}

enum class PivotMode(val label: String) {
    SWING_BARS("PROMINENCE SWING"),
    ATR_ZIGZAG("ATR ZIGZAG")
}

/**
 * Canonical Elliott Wave Structure classification incorporating Investopedia & Scribd rules:
 * Distinguishes clean 5-wave Impulses, Ending Diagonals, Truncated 5ths, and Corrective patterns
 * (Zigzag 5-3-5, Flat 3-3-5, Contracting Triangle A-B-C-D-E) so corrective chop isn't mislabeled.
 */
enum class WaveStructureType(val shortLabel: String) {
    CLEAN_IMPULSE("5-WAVE IMPULSE"),
    ENDING_DIAGONAL("ENDING DIAGONAL"),
    TRUNCATED_FIFTH("TRUNCATED W5"),
    CORRECTIVE_ZIGZAG("ABC ZIGZAG (5-3-5)"),
    CORRECTIVE_FLAT("ABC FLAT (3-3-5)"),
    CONTRACTING_TRIANGLE("TRIANGLE (A-B-C-D-E)"),
    DEVELOPING("DEVELOPING SWING")
}

enum class TradeDirection {
    LONG, SHORT, NEUTRAL
}

enum class DailyTrend(val label: String) {
    BULLISH("BULL"),
    BEARISH("BEAR"),
    NEUTRAL("RANGE")
}

enum class SetupGrade(val label: String, val shortLabel: String) {
    CLASS_A("CLASS A (Full Size)", "CLASS A"),
    CLASS_B("CLASS B (Half Size)", "CLASS B"),
    NO_TRADE("NO-TRADE", "SCAN")
}

enum class SignalState(val label: String, val priority: Int) {
    ACTIVE_BREAKOUT("Active Breakout", 5),
    POWER_ALERT_READY("Power Alert Ready", 4),
    FORMING_W5_PRZ("Forming W5 PRZ", 3),
    IN_PRZ("In PRZ Zone", 2),
    SCANNING("Scanning", 1)
}

enum class WavePositionPhase(val shortLabel: String, val description: String) {
    MID_WAVE_TRIGGERED("MID-WAVE ACTIVE", "Trigger confirmed; live price advancing mid-wave in predicted direction"),
    AT_REVERSAL_PIVOT("AT PRZ PIVOT", "Price sitting at Wave 5 PRZ turning pivot"),
    APPROACHING_PRZ("MID-W5 TO PRZ", "Mid-wave inside developing W5 approaching PRZ — awaiting trigger"),
    MID_WAVE_EXTENDED("IN-FLIGHT LATE", "Prediction verified in-flight (>62% toward TP2); reduced fresh R:R"),
    INVALIDATED("INVALIDATED", "Structure invalidated past Hard Stop after P5")
}

enum class PredictionTrackStatus(val label: String) {
    VERIFIED_HIT("VERIFIED ✓"),
    TRACKING_FAVORABLE("IN-WAVE ✓"),
    AWAITING_TRIGGER("WAIT TRIG"),
    TRACKING_PULLBACK("PULLBACK"),
    FAILED_INVALIDATED("FAILED ✗")
}

data class LiveWaveContext(
    val phase: WavePositionPhase,
    val status: PredictionTrackStatus,
    val waveProgressPct: Double,
    val triggerPrice: Double,
    val isTriggerActivated: Boolean,
    val barsSinceP5: Int,
    val remainingToTp1Pct: Double
)

data class PredictionReliability(
    val confidenceScore: Double,
    val historicalVerifiedCount: Int,
    val historicalTotalCount: Int,
    val empiricalHitRatePct: Double,
    val timingQualityScore: Double,
    val badgeText: String
)

/**
 * Explicit Elliott Wave Quality Metrics audited against canonical rules & guidelines.
 */
data class ElliottQualityAudit(
    val structureType: WaveStructureType,
    val rule1W2RespectsP0: Boolean,
    val rule2W3NotShortest: Boolean,
    val rule2bW3BreaksW1: Boolean,
    val rule3NonOverlapImpulse: Boolean,
    val guidelineAlternation: Boolean,    // W2 vs W4 depth or duration alternation
    val guidelineW3Extended: Boolean,     // W3 >= 1.272 * W1 (ideal 1.618-2.618)
    val guidelineW5FibHarmony: Boolean,   // W5 ≈ W1 or 0.618*(P0->P3) or W5/W4 golden ratio
    val guidelineChannelTouch: Boolean,   // P5 tests Elliott parallel channel boundary
    val alternationSummary: String
)

data class CryptoPair(
    val symbol: String,
    val base: String,
    val name: String,
    val binanceSymbol: String,
    val okxInstId: String,
    val pipSize: Double,
    val priceDecimals: Int
) {
    /**
     * Dynamically adapts pip size to current market price so a major historical
     * coin repricing (e.g., OP dropping from $2 to $0.06) never inflates SL/TP distances.
     */
    fun effectivePipSize(livePrice: Double): Double {
        if (livePrice <= 0.0) return pipSize
        val rel = pipSize / livePrice
        if (rel in 0.0001..0.0035) return pipSize
        val target = livePrice * 0.001 // ~0.1% clean pip unit
        return when {
            target >= 1.0 -> 1.0
            target >= 0.1 -> 0.1
            target >= 0.05 -> 0.05
            target >= 0.01 -> 0.01
            target >= 0.005 -> 0.005
            target >= 0.001 -> 0.001
            target >= 0.0005 -> 0.0005
            else -> 0.0001
        }
    }
}

object Top20Pairs {
    val ALL: List<CryptoPair> = listOf(
        CryptoPair("BTC/USDT", "BTC", "Bitcoin", "BTCUSDT", "BTC-USDT", 1.0, 2),
        CryptoPair("ETH/USDT", "ETH", "Ethereum", "ETHUSDT", "ETH-USDT", 0.1, 2),
        CryptoPair("SOL/USDT", "SOL", "Solana", "SOLUSDT", "SOL-USDT", 0.05, 2),
        CryptoPair("BNB/USDT", "BNB", "BNB", "BNBUSDT", "BNB-USDT", 0.05, 2),
        CryptoPair("XRP/USDT", "XRP", "Ripple", "XRPUSDT", "XRP-USDT", 0.001, 4),
        CryptoPair("ADA/USDT", "ADA", "Cardano", "ADAUSDT", "ADA-USDT", 0.001, 4),
        CryptoPair("AVAX/USDT", "AVAX", "Avalanche", "AVAXUSDT", "AVAX-USDT", 0.01, 2),
        CryptoPair("LINK/USDT", "LINK", "Chainlink", "LINKUSDT", "LINK-USDT", 0.01, 3),
        CryptoPair("TON/USDT", "TON", "Toncoin", "TONUSDT", "TON-USDT", 0.005, 3),
        CryptoPair("SUI/USDT", "SUI", "Sui", "SUIUSDT", "SUI-USDT", 0.005, 4),
        CryptoPair("DOT/USDT", "DOT", "Polkadot", "DOTUSDT", "DOT-USDT", 0.01, 3),
        CryptoPair("NEAR/USDT", "NEAR", "NEAR Protocol", "NEARUSDT", "NEAR-USDT", 0.005, 3),
        CryptoPair("UNI/USDT", "UNI", "Uniswap", "UNIUSDT", "UNI-USDT", 0.01, 3),
        CryptoPair("AAVE/USDT", "AAVE", "Aave", "AAVEUSDT", "AAVE-USDT", 0.05, 2),
        CryptoPair("LTC/USDT", "LTC", "Litecoin", "LTCUSDT", "LTC-USDT", 0.05, 2),
        CryptoPair("BCH/USDT", "BCH", "Bitcoin Cash", "BCHUSDT", "BCH-USDT", 0.1, 2),
        CryptoPair("ATOM/USDT", "ATOM", "Cosmos", "ATOMUSDT", "ATOM-USDT", 0.01, 3),
        CryptoPair("ARB/USDT", "ARB", "Arbitrum", "ARBUSDT", "ARB-USDT", 0.001, 4),
        CryptoPair("OP/USDT", "OP", "Optimism", "OPUSDT", "OP-USDT", 0.005, 4),
        CryptoPair("INJ/USDT", "INJ", "Injective", "INJUSDT", "INJ-USDT", 0.01, 3)
    )

    fun createCustomPair(rawInput: String): CryptoPair? {
        val cleaned = rawInput.trim().uppercase(Locale.US)
            .replace("-", "/")
            .replace("_", "/")
        if (cleaned.isEmpty()) return null
        val base = when {
            cleaned.contains("/") -> cleaned.substringBefore("/").trim()
            cleaned.endsWith("USDT") && cleaned.length > 4 -> cleaned.removeSuffix("USDT")
            else -> cleaned
        }
        if (base.length < 2 || base.length > 10 || !base.all { it.isLetterOrDigit() }) return null
        val symbol = "$base/USDT"
        ALL.firstOrNull { it.symbol == symbol }?.let { return it }
        return CryptoPair(
            symbol = symbol,
            base = base,
            name = "$base Spot",
            binanceSymbol = "${base}USDT",
            okxInstId = "$base-USDT",
            pipSize = 0.01,
            priceDecimals = 4
        )
    }

    fun resolveWatchlist(customSymbolsCsv: String, disabledSymbolsCsv: String = ""): List<CryptoPair> {
        val disabled = disabledSymbolsCsv.split(",")
            .map { it.trim().uppercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()
        val extras = customSymbolsCsv.split(",")
            .mapNotNull { createCustomPair(it) }
        val combined = LinkedHashMap<String, CryptoPair>()
        ALL.forEach { if (!disabled.contains(it.symbol)) combined[it.symbol] = it }
        extras.forEach { if (!disabled.contains(it.symbol)) combined[it.symbol] = it }
        return if (combined.isEmpty()) ALL else combined.values.toList()
    }

    fun bySymbol(symbol: String): CryptoPair =
        ALL.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
            ?: createCustomPair(symbol)
            ?: ALL.first()
}

data class EfpConfig(
    val pivotMode: PivotMode = PivotMode.SWING_BARS,
    val pivotLeft: Int = 5,
    val pivotRight: Int = 5,
    val formingW5MinRight: Int = 2,
    val atrZigZagMultiplier: Double = 2.0,
    val slopeScale4h: Double = 2.20,
    val minPowerDiffPct: Double = 15.0,
    val przTolPct: Double = 2.5,
    val rsiLen: Int = 14,
    val rsiSigLen: Int = 14,
    val atrLen: Int = 14,
    val weightElliott: Double = 25.0,
    val weightFibPrz: Double = 25.0,
    val weightLegPower: Double = 30.0,
    val weightMomentum: Double = 20.0,
    val autoBreakevenOnTp1: Boolean = true,
    val backgroundClassAAlertsEnabled: Boolean = false,
    val webhookUrl: String = "",
    val customWatchlistCsv: String = "",
    val disabledWatchlistCsv: String = ""
) {
    fun slopeScaleFor(timeframe: Timeframe): Double = when (timeframe) {
        Timeframe.H4 -> slopeScale4h
        else -> timeframe.defaultSlopeScale
    }

    fun normalizedWeights(): QuadWeights {
        val sum = (weightElliott + weightFibPrz + weightLegPower + weightMomentum).coerceAtLeast(1.0)
        val factor = 100.0 / sum
        return QuadWeights(
            elliott = weightElliott * factor,
            fibPrz = weightFibPrz * factor,
            legPower = weightLegPower * factor,
            momentum = weightMomentum * factor
        )
    }
}

data class QuadWeights(
    val elliott: Double,
    val fibPrz: Double,
    val legPower: Double,
    val momentum: Double
)

data class Candle(
    val openTimeMs: Long,
    val closeTimeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

data class SwingPivot(
    val barIndex: Int,
    val timestampMs: Long,
    val price: Double,
    val isHigh: Boolean,
    val rsiAtPivot: Double,
    val isUnconfirmed: Boolean = false
)

data class BreakoutTrendline(
    val startIdx: Int,
    val startPrice: Double,
    val anchorIdx: Int,
    val anchorPrice: Double,
    val endIdx: Int,
    val endProjectedPrice: Double,
    val isBroken: Boolean
)

data class MacroDailyAlignment(
    val trend: DailyTrend,
    val ema20: Double,
    val ema50: Double,
    val lastDailyClose: Double,
    val isAlignedWithSetup: Boolean,
    val badgeLabel: String,
    val htfLabel: String = "1D"
)

data class LegPower(
    val waveNumber: Int,
    val startIdx: Int,
    val endIdx: Int,
    val startPrice: Double,
    val endPrice: Double,
    val barsD: Double,
    val pctMove: Double,
    val slopeDeg: Double,
    val xPower: Double,
    val isBearish: Boolean
)

data class DualScaleFib(
    val macroLow: Double,
    val macroHigh: Double,
    val isLong: Boolean,
    val lin236: Double,
    val lin382: Double,
    val lin500: Double,
    val lin618: Double,
    val lin786: Double,
    val lin886: Double,
    val log236: Double,
    val log382: Double,
    val log500: Double,
    val log618: Double,
    val log786: Double,
    val log886: Double,
    val przLower: Double,
    val przUpper: Double,
    val przCenter: Double,
    val przDistPct: Double,
    val p5PrzDistPct: Double,
    val confluenceCount: Int,
    val activePrzRatioLabel: String,
    val r21: Double,
    val r31: Double,
    val r43: Double,
    val r54: Double,
    val r51: Double,
    val r5_13: Double, // W5 / (P0->P3 net span) — classic 0.618 / 0.382 Wave 5 target!
    val microHit: Boolean,
    val w51Hit: Boolean,
    val przConfluence: Boolean
)

data class KeyStructureLevels(
    val majorResistance: Double,
    val majorSupport: Double,
    val secondaryResistance: Double?,
    val secondarySupport: Double?,
    val recentHighs: List<SwingPivot>,
    val recentLows: List<SwingPivot>
)

data class TradeLevels(
    val direction: TradeDirection,
    val entryPrice: Double,
    val sl1Price: Double,
    val hardInvalidation: Double,
    val tp1Price: Double,
    val tp2Price: Double,
    val tp3Price: Double,
    val rr1: Double,
    val rr2: Double,
    val rr3: Double,
    val riskPips: Double,
    val tp1Pips: Double,
    val tp2Pips: Double,
    val tp3Pips: Double,
    val riskPct: Double,
    val tp1Pct: Double,
    val tp2Pct: Double,
    val tp3Pct: Double
)

data class ScoreBreakdown(
    val elliottScore: Double,
    val fibPrzScore: Double,
    val legPowerScore: Double,
    val momentumScore: Double,
    val elliottMax: Double = 25.0,
    val fibPrzMax: Double = 25.0,
    val legPowerMax: Double = 30.0,
    val momentumMax: Double = 20.0
) {
    val totalScore: Double
        get() = (elliottScore + fibPrzScore + legPowerScore + momentumScore).coerceIn(0.0, 100.0)
}

data class NextWaveForecast(
    val headline: String,
    val projectedDirection: TradeDirection,
    val projectedTargetPrice: Double,
    val projectedMidPrice: Double,
    val waveStageLabel: String,
    val reasoningSteps: List<String>
)

data class CoinAnalysis(
    val pair: CryptoPair,
    val timeframe: Timeframe,
    val effectiveSlopeScale: Double,
    val lastPrice: Double,
    val change24hPct: Double,
    val volume24hUsd: Double,
    val candles: List<Candle>,
    val allPivots: List<SwingPivot>,
    val wavePivots: List<SwingPivot>,
    val elliottAudit: ElliottQualityAudit,
    val isFormingW5: Boolean,
    val breakoutTrendline: BreakoutTrendline?,
    val macroDaily: MacroDailyAlignment,
    val legs: List<LegPower>,
    val bPrev: Double,
    val bCurr: Double,
    val sPrev: Double,
    val sCurr: Double,
    val buyPowerDeltaPct: Double,
    val sellPowerDeltaPct: Double,
    val buyAlertCond: Boolean,
    val sellAlertCond: Boolean,
    val validElliott: Boolean,
    val isOverlap: Boolean,
    val isTruncated: Boolean,
    val patternName: String,
    val alertLabel: String,
    val fib: DualScaleFib?,
    val keyLevels: KeyStructureLevels,
    val tradeLevels: TradeLevels?,
    val rsiSeries: List<Double>,
    val rsiSignalSeries: List<Double>,
    val latestRsi: Double,
    val latestRsiSignal: Double,
    val latestAtr: Double,
    val hasRsiDivergence: Boolean,
    val rsiConfirm: Boolean,
    val hasTrendlineBreak: Boolean,
    val score: ScoreBreakdown,
    val grade: SetupGrade,
    val signalState: SignalState,
    val waveContext: LiveWaveContext,
    val reliability: PredictionReliability,
    val nextWave: NextWaveForecast,
    val dataSource: String,
    val analyzedAtMs: Long,
    val isSignalLocked: Boolean = false
)
