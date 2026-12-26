package com.example

import com.example.data.local.TradePositionEntity
import com.example.data.local.TradeStatus
import com.example.quant.Candle
import com.example.quant.CandleReplaySettler
import com.example.quant.TradeDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayChronologyTest {
    private fun openPosition(openedAt: Long = 1_000_000L): TradePositionEntity =
        TradePositionEntity(
            symbol = "TEST",
            directionName = TradeDirection.LONG.name,
            statusName = TradeStatus.OPEN.name,
            entryPrice = 100.0,
            sl1Price = 90.0,
            effectiveStopPrice = 90.0,
            hardInvalidationPrice = 80.0,
            tp1Price = 110.0,
            tp2Price = 120.0,
            tp3Price = 130.0,
            currentOrClosePrice = 100.0,
            pipSize = 1.0,
            realizedPips = 0.0,
            realizedPct = 0.0,
            realizedRR = 0.0,
            efpScore = 70.0,
            patternLabel = "Test fixture",
            gradeLabel = "Test fixture",
            openedAtMs = openedAt
        )

    @Test
    fun ignoresPreEntryExtremaAndUnclosedFutureBar() {
        val pos = openPosition()
        val overlapsEntry = Candle(900_000L, 1_799_999L, 100.0, 105.0, 70.0, 100.0, 1.0)
        val closed = Candle(1_800_000L, 2_699_999L, 100.0, 106.0, 97.0, 103.0, 1.0)
        val unfinished = Candle(2_700_000L, 3_599_999L, 103.0, 132.0, 75.0, 104.0, 1.0)
        val result = CandleReplaySettler.replay(pos, listOf(unfinished, overlapsEntry, closed), 3_000_000L)
        assertEquals(TradeStatus.OPEN, result.updatedPosition.status)
        assertEquals(closed.closeTimeMs, result.updatedPosition.lastEvaluatedAtMs)
        assertEquals(103.0, result.updatedPosition.currentOrClosePrice, 0.0)
        assertFalse(result.updatedPosition.tp1Reached)
        assertNull(result.settlementEvent)
    }

    @Test
    fun replaysClosedBarsInOrderAndDoesNotReapplyProcessedHistory() {
        val pos = openPosition()
        val first = Candle(1_000_000L, 1_899_999L, 100.0, 112.0, 95.0, 108.0, 1.0)
        val second = Candle(1_900_000L, 2_799_999L, 108.0, 109.0, 99.0, 100.0, 1.0)
        val initial = CandleReplaySettler.replay(pos, listOf(first), 1_900_000L)
        assertTrue(initial.updatedPosition.breakevenArmed)
        val repeated = CandleReplaySettler.replay(initial.updatedPosition, listOf(first), 2_000_000L)
        assertEquals(initial.updatedPosition, repeated.updatedPosition)
        assertFalse(repeated.tp1NewlyReached)

        val result = CandleReplaySettler.replay(pos, listOf(second, first), 3_000_000L)
        assertEquals(TradeStatus.BREAKEVEN_AFTER_TP1, result.updatedPosition.status)
        assertEquals(second.closeTimeMs, result.updatedPosition.closedAtMs ?: -1L)
    }

    @Test
    fun pointTickAfterWatermarkIsEvaluatedWithoutAnArtificialLookback() {
        val pos = openPosition()
        val now = pos.lastEvaluatedAtMs + 1
        val result = CandleReplaySettler.evaluateLiveTick(pos, 111.0, now)
        assertEquals(now, result.updatedPosition.lastEvaluatedAtMs)
        assertTrue(result.updatedPosition.tp1Reached)
        assertTrue(result.updatedPosition.breakevenArmed)
    }
}
