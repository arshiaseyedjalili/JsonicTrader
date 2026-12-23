package com.example.quant

import java.util.Locale
import kotlin.math.abs

object PipCalculator {

    fun calculatePips(
        direction: TradeDirection,
        entryPrice: Double,
        currentPrice: Double,
        pipSize: Double
    ): Double {
        if (pipSize <= 0.0) return 0.0
        val diff = when (direction) {
            TradeDirection.LONG -> currentPrice - entryPrice
            TradeDirection.SHORT -> entryPrice - currentPrice
            TradeDirection.NEUTRAL -> 0.0
        }
        return diff / pipSize
    }

    fun calculatePctMove(
        direction: TradeDirection,
        entryPrice: Double,
        currentPrice: Double
    ): Double {
        if (entryPrice <= 0.0) return 0.0
        val diff = when (direction) {
            TradeDirection.LONG -> currentPrice - entryPrice
            TradeDirection.SHORT -> entryPrice - currentPrice
            TradeDirection.NEUTRAL -> 0.0
        }
        return (diff / entryPrice) * 100.0
    }

    fun calculateRR(
        direction: TradeDirection,
        entryPrice: Double,
        sl1Price: Double,
        targetOrCurrentPrice: Double
    ): Double {
        val risk = when (direction) {
            TradeDirection.LONG -> entryPrice - sl1Price
            TradeDirection.SHORT -> sl1Price - entryPrice
            TradeDirection.NEUTRAL -> 0.0
        }
        if (risk <= 1e-9) return 0.0
        val reward = when (direction) {
            TradeDirection.LONG -> targetOrCurrentPrice - entryPrice
            TradeDirection.SHORT -> entryPrice - targetOrCurrentPrice
            TradeDirection.NEUTRAL -> 0.0
        }
        return reward / risk
    }

    fun formatPrice(price: Double, decimals: Int): String {
        if (price.isNaN() || price.isInfinite()) return "--"
        val d = decimals.coerceIn(0, 6)
        return String.format(Locale.US, "%.${d}f", price)
    }

    fun formatPriceForPair(price: Double, pair: CryptoPair): String =
        formatPrice(price, pair.priceDecimals)

    fun formatPips(pips: Double, includeSign: Boolean = true): String {
        val sign = when {
            !includeSign -> ""
            pips > 0.05 -> "+"
            pips < -0.05 -> "-"
            else -> ""
        }
        return "$sign${String.format(Locale.US, "%.1f", abs(pips))} pips"
    }

    fun formatPct(pct: Double, includeSign: Boolean = true): String {
        val sign = when {
            !includeSign -> ""
            pct > 0.005 -> "+"
            pct < -0.005 -> "-"
            else -> ""
        }
        return "$sign${String.format(Locale.US, "%.2f", abs(pct))}%"
    }

    fun formatCompactUsd(usd: Double): String {
        return when {
            usd >= 1_000_000_000.0 -> String.format(Locale.US, "$%.2fB", usd / 1_000_000_000.0)
            usd >= 1_000_000.0 -> String.format(Locale.US, "$%.1fM", usd / 1_000_000.0)
            usd >= 1_000.0 -> String.format(Locale.US, "$%.1fK", usd / 1_000.0)
            else -> String.format(Locale.US, "$%.0f", usd)
        }
    }
}
