package com.example.quant

import com.example.data.local.TradePositionEntity
import com.example.data.local.TradeStatus
import com.example.data.repository.TradeSettlementEvent

data class ReplayOutcome(
    val updatedPosition: TradePositionEntity,
    val settlementEvent: TradeSettlementEvent? = null,
    val tp1NewlyReached: Boolean = false,
    val tp2NewlyReached: Boolean = false
)

/**
 * Chronological 15m candle replay engine for accurate background SL/TP settlement
 * and TP1 auto-breakeven protection.
 */
object CandleReplaySettler {

    fun replay(
        position: TradePositionEntity,
        candles15m: List<Candle>,
        nowMs: Long = System.currentTimeMillis()
    ): ReplayOutcome {
        if (position.status.isClosed) {
            return ReplayOutcome(position)
        }

        // A bar crossing the entry/evaluation watermark contains extrema from before
        // that watermark. Its OHLC data cannot establish post-entry chronology.
        val watermark = maxOf(position.openedAtMs, position.lastEvaluatedAtMs)
        val ordered = candles15m
            .sortedBy { it.openTimeMs }
            .filter { bar ->
                bar.openTimeMs >= watermark && bar.closeTimeMs > watermark &&
                    bar.closeTimeMs >= bar.openTimeMs && bar.closeTimeMs <= nowMs
            }

        if (ordered.isEmpty()) {
            return ReplayOutcome(position)
        }

        val dir = position.direction
        var tp1Hit = position.tp1Reached
        var tp2Hit = position.tp2Reached
        var beArmed = position.breakevenArmed
        var effStop = position.effectiveStopPrice
        var tp1NewlyHit = false
        var tp2NewlyHit = false
        var latestClose = position.currentOrClosePrice
        var latestTs = position.lastEvaluatedAtMs

        for (bar in ordered) {
            latestClose = bar.close
            latestTs = maxOf(latestTs, bar.closeTimeMs)

            if (dir == TradeDirection.LONG) {
                // 1. Check Hard Invalidation & Active Stop (SL1 or Breakeven Entry) first on this bar
                if (bar.low <= position.hardInvalidationPrice && !beArmed) {
                    return settle(
                        position, TradeStatus.LOSS_INV, position.hardInvalidationPrice,
                        tp1Hit, tp2Hit, beArmed, effStop, bar.closeTimeMs, tp1NewlyHit, tp2NewlyHit
                    )
                }
                if (bar.low <= effStop) {
                    val stopStatus = if (beArmed) TradeStatus.BREAKEVEN_AFTER_TP1 else TradeStatus.LOSS_SL1
                    val exitPx = if (beArmed) position.entryPrice else position.sl1Price
                    return settle(
                        position, stopStatus, exitPx,
                        tp1Hit, tp2Hit, beArmed, effStop, bar.closeTimeMs, tp1NewlyHit, tp2NewlyHit
                    )
                }

                // 2. Check TP1 -> TP2 -> TP3 milestones
                if (!tp1Hit && bar.high >= position.tp1Price) {
                    tp1Hit = true
                    tp1NewlyHit = true
                    if (position.autoBreakevenEnabled) {
                        beArmed = true
                        effStop = position.entryPrice
                    }
                }
                if (!tp2Hit && bar.high >= position.tp2Price) {
                    tp2Hit = true
                    tp2NewlyHit = true
                }
                if (bar.high >= position.tp3Price) {
                    return settle(
                        position, TradeStatus.WIN_TP3, position.tp3Price,
                        tp1Hit, tp2Hit, beArmed, effStop, bar.closeTimeMs, tp1NewlyHit, tp2NewlyHit
                    )
                }
            } else if (dir == TradeDirection.SHORT) {
                if (bar.high >= position.hardInvalidationPrice && !beArmed) {
                    return settle(
                        position, TradeStatus.LOSS_INV, position.hardInvalidationPrice,
                        tp1Hit, tp2Hit, beArmed, effStop, bar.closeTimeMs, tp1NewlyHit, tp2NewlyHit
                    )
                }
                if (bar.high >= effStop) {
                    val stopStatus = if (beArmed) TradeStatus.BREAKEVEN_AFTER_TP1 else TradeStatus.LOSS_SL1
                    val exitPx = if (beArmed) position.entryPrice else position.sl1Price
                    return settle(
                        position, stopStatus, exitPx,
                        tp1Hit, tp2Hit, beArmed, effStop, bar.closeTimeMs, tp1NewlyHit, tp2NewlyHit
                    )
                }

                if (!tp1Hit && bar.low <= position.tp1Price) {
                    tp1Hit = true
                    tp1NewlyHit = true
                    if (position.autoBreakevenEnabled) {
                        beArmed = true
                        effStop = position.entryPrice
                    }
                }
                if (!tp2Hit && bar.low <= position.tp2Price) {
                    tp2Hit = true
                    tp2NewlyHit = true
                }
                if (bar.low <= position.tp3Price) {
                    return settle(
                        position, TradeStatus.WIN_TP3, position.tp3Price,
                        tp1Hit, tp2Hit, beArmed, effStop, bar.closeTimeMs, tp1NewlyHit, tp2NewlyHit
                    )
                }
            }
        }

        // Still open after replaying all missed 15m bars -> update unrealized pip PnL & milestones
        val pips = PipCalculator.calculatePips(dir, position.entryPrice, latestClose, position.pipSize)
        val pct = PipCalculator.calculatePctMove(dir, position.entryPrice, latestClose)
        val rr = PipCalculator.calculateRR(dir, position.entryPrice, position.sl1Price, latestClose)

        val updated = position.copy(
            currentOrClosePrice = latestClose,
            effectiveStopPrice = effStop,
            tp1Reached = tp1Hit,
            tp2Reached = tp2Hit,
            breakevenArmed = beArmed,
            realizedPips = pips,
            realizedPct = pct,
            realizedRR = rr,
            lastEvaluatedAtMs = minOf(latestTs, nowMs)
        )
        return ReplayOutcome(
            updatedPosition = updated,
            settlementEvent = null,
            tp1NewlyReached = tp1NewlyHit,
            tp2NewlyReached = tp2NewlyHit
        )
    }

    /**
     * Single live ticker tick evaluation with TP1 auto-breakeven & milestone tracking.
     */
    fun evaluateLiveTick(
        position: TradePositionEntity,
        livePrice: Double,
        nowMs: Long = System.currentTimeMillis()
    ): ReplayOutcome {
        if (position.status.isClosed || livePrice <= 0.0) return ReplayOutcome(position)
        val syntheticBar = Candle(
            // This observation is a point in time, not a one-second OHLC interval.
            openTimeMs = nowMs,
            closeTimeMs = nowMs,
            open = livePrice,
            high = livePrice,
            low = livePrice,
            close = livePrice,
            volume = 0.0
        )
        return replay(position, listOf(syntheticBar), nowMs)
    }

    private fun settle(
        position: TradePositionEntity,
        status: TradeStatus,
        exitPrice: Double,
        tp1Hit: Boolean,
        tp2Hit: Boolean,
        beArmed: Boolean,
        effStop: Double,
        settledAtMs: Long,
        tp1NewlyHit: Boolean,
        tp2NewlyHit: Boolean
    ): ReplayOutcome {
        val dir = position.direction
        val pips = PipCalculator.calculatePips(dir, position.entryPrice, exitPrice, position.pipSize)
        val pct = PipCalculator.calculatePctMove(dir, position.entryPrice, exitPrice)
        val rr = PipCalculator.calculateRR(dir, position.entryPrice, position.sl1Price, exitPrice)

        val updated = position.copy(
            statusName = status.name,
            currentOrClosePrice = exitPrice,
            effectiveStopPrice = effStop,
            tp1Reached = tp1Hit,
            tp2Reached = tp2Hit,
            breakevenArmed = beArmed,
            realizedPips = pips,
            realizedPct = pct,
            realizedRR = rr,
            lastEvaluatedAtMs = settledAtMs,
            closedAtMs = settledAtMs
        )
        val event = TradeSettlementEvent(
            symbol = position.symbol,
            direction = dir,
            status = status,
            pips = pips,
            pct = pct
        )
        return ReplayOutcome(
            updatedPosition = updated,
            settlementEvent = event,
            tp1NewlyReached = tp1NewlyHit,
            tp2NewlyReached = tp2NewlyHit
        )
    }
}
