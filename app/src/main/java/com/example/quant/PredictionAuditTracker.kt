package com.example.quant

import com.example.data.local.PredictionAuditEntity
import com.example.data.local.PredictionAuditOutcome
import kotlin.math.max

/**
 * Tracks live triggered EFP predictions over subsequent candles to objectively verify
 * whether each prediction reached TP1/TP2/TP3 (accurate) or hit SL1/Hard Invalidation (failed).
 */
object PredictionAuditTracker {

    fun buildAuditRecordIfTriggered(
        analysis: CoinAnalysis,
        nowMs: Long = System.currentTimeMillis()
    ): PredictionAuditEntity? {
        val tl = analysis.tradeLevels ?: return null
        val p5 = analysis.wavePivots.lastOrNull() ?: return null
        if (!analysis.validElliott) return null
        if (analysis.score.totalScore < 60.0) return null
        if (analysis.waveContext.phase == WavePositionPhase.INVALIDATED) return null
        if (!analysis.waveContext.isTriggerActivated && analysis.grade != SetupGrade.CLASS_A) return null

        val key = "${analysis.pair.symbol}|${analysis.timeframe.code}|${p5.timestampMs}"
        return PredictionAuditEntity(
            auditKey = key,
            symbol = analysis.pair.symbol,
            timeframeCode = analysis.timeframe.code,
            directionName = tl.direction.name,
            p5TimestampMs = p5.timestampMs,
            triggerPrice = tl.entryPrice,
            sl1Price = tl.sl1Price,
            hardInvalidationPrice = tl.hardInvalidation,
            tp1Price = tl.tp1Price,
            tp2Price = tl.tp2Price,
            tp3Price = tl.tp3Price,
            efpScore = analysis.score.totalScore,
            confidenceAtTrigger = analysis.reliability.confidenceScore,
            outcomeName = PredictionAuditOutcome.TRACKING.name,
            maxFavorablePct = 0.0,
            createdAtMs = nowMs,
            lastCheckedAtMs = nowMs,
            resolvedAtMs = null
        )
    }

    fun evaluateAuditAgainstCandles(
        audit: PredictionAuditEntity,
        candles: List<Candle>,
        nowMs: Long = System.currentTimeMillis()
    ): PredictionAuditEntity {
        if (audit.outcome.isResolved) return audit
        val ordered = candles
            .sortedBy { it.openTimeMs }
            .filter { it.closeTimeMs > audit.lastCheckedAtMs && it.closeTimeMs >= audit.createdAtMs }
        if (ordered.isEmpty()) return audit

        val dir = audit.direction
        var maxFav = audit.maxFavorablePct
        var tp1Reached = false
        var tp2Reached = false
        var latestTs = audit.lastCheckedAtMs

        for (bar in ordered) {
            latestTs = max(latestTs, bar.closeTimeMs)
            if (dir == TradeDirection.LONG) {
                val favPct = PipCalculator.calculatePctMove(dir, audit.triggerPrice, bar.high)
                maxFav = max(maxFav, favPct)

                if (!tp1Reached && bar.low <= audit.hardInvalidationPrice) {
                    return audit.copy(
                        outcomeName = PredictionAuditOutcome.FAILED_INV.name,
                        maxFavorablePct = maxFav,
                        lastCheckedAtMs = bar.closeTimeMs,
                        resolvedAtMs = bar.closeTimeMs
                    )
                }
                if (!tp1Reached && bar.low <= audit.sl1Price) {
                    return audit.copy(
                        outcomeName = PredictionAuditOutcome.FAILED_SL.name,
                        maxFavorablePct = maxFav,
                        lastCheckedAtMs = bar.closeTimeMs,
                        resolvedAtMs = bar.closeTimeMs
                    )
                }
                if (bar.high >= audit.tp3Price) {
                    return audit.copy(
                        outcomeName = PredictionAuditOutcome.VERIFIED_TP3.name,
                        maxFavorablePct = maxFav,
                        lastCheckedAtMs = bar.closeTimeMs,
                        resolvedAtMs = bar.closeTimeMs
                    )
                }
                if (bar.high >= audit.tp2Price) tp2Reached = true
                if (bar.high >= audit.tp1Price) tp1Reached = true
            } else {
                val favPct = PipCalculator.calculatePctMove(dir, audit.triggerPrice, bar.low)
                maxFav = max(maxFav, favPct)

                if (!tp1Reached && bar.high >= audit.hardInvalidationPrice) {
                    return audit.copy(
                        outcomeName = PredictionAuditOutcome.FAILED_INV.name,
                        maxFavorablePct = maxFav,
                        lastCheckedAtMs = bar.closeTimeMs,
                        resolvedAtMs = bar.closeTimeMs
                    )
                }
                if (!tp1Reached && bar.high >= audit.sl1Price) {
                    return audit.copy(
                        outcomeName = PredictionAuditOutcome.FAILED_SL.name,
                        maxFavorablePct = maxFav,
                        lastCheckedAtMs = bar.closeTimeMs,
                        resolvedAtMs = bar.closeTimeMs
                    )
                }
                if (bar.low <= audit.tp3Price) {
                    return audit.copy(
                        outcomeName = PredictionAuditOutcome.VERIFIED_TP3.name,
                        maxFavorablePct = maxFav,
                        lastCheckedAtMs = bar.closeTimeMs,
                        resolvedAtMs = bar.closeTimeMs
                    )
                }
                if (bar.low <= audit.tp2Price) tp2Reached = true
                if (bar.low <= audit.tp1Price) tp1Reached = true
            }
        }

        // If TP1 or TP2 was reached during replay, verify prediction as accurate!
        if (tp2Reached) {
            return audit.copy(
                outcomeName = PredictionAuditOutcome.VERIFIED_TP2.name,
                maxFavorablePct = maxFav,
                lastCheckedAtMs = minOf(latestTs, nowMs),
                resolvedAtMs = minOf(latestTs, nowMs)
            )
        }
        if (tp1Reached) {
            return audit.copy(
                outcomeName = PredictionAuditOutcome.VERIFIED_TP1.name,
                maxFavorablePct = maxFav,
                lastCheckedAtMs = minOf(latestTs, nowMs),
                resolvedAtMs = minOf(latestTs, nowMs)
            )
        }

        return audit.copy(
            maxFavorablePct = maxFav,
            lastCheckedAtMs = minOf(latestTs, nowMs)
        )
    }
}
