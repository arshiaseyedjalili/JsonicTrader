package com.example.data.remote

import com.example.quant.Candle
import com.example.quant.CryptoPair
import com.example.quant.Timeframe
import org.json.JSONArray
import org.json.JSONObject

enum class ExchangeProvider(val displayName: String) {
    BINANCE("Binance Live"),
    OKX("OKX Live"),
    BYBIT("Bybit Live")
}

/**
 * Strict exchange symbol, interval, and OHLCV candle normalizer across Binance, OKX, and Bybit.
 * Always handles OKX/Bybit reverse-chronological arrays, removes malformed or duplicate bars,
 * and returns candles strictly sorted ascending by openTimeMs before entering EfpQuantEngine.
 */
object ExchangeNormalizer {

    fun symbolFor(pair: CryptoPair, provider: ExchangeProvider): String = when (provider) {
        ExchangeProvider.BINANCE -> pair.binanceSymbol // e.g. BTCUSDT
        ExchangeProvider.OKX -> pair.okxInstId         // e.g. BTC-USDT
        ExchangeProvider.BYBIT -> pair.binanceSymbol   // e.g. BTCUSDT
    }

    fun intervalFor(timeframe: Timeframe, provider: ExchangeProvider): String = when (provider) {
        ExchangeProvider.BINANCE -> when (timeframe) {
            Timeframe.M15 -> "15m"
            Timeframe.H1 -> "1h"
            Timeframe.H4 -> "4h"
            Timeframe.D1 -> "1d"
        }
        ExchangeProvider.OKX -> when (timeframe) {
            Timeframe.M15 -> "15m"
            Timeframe.H1 -> "1H"
            Timeframe.H4 -> "4H"
            Timeframe.D1 -> "1D"
        }
        ExchangeProvider.BYBIT -> when (timeframe) {
            Timeframe.M15 -> "15"
            Timeframe.H1 -> "60"
            Timeframe.H4 -> "240"
            Timeframe.D1 -> "D"
        }
    }

    fun parseBinanceKlines(jsonBody: String): List<Candle> {
        return try {
            val arr = JSONArray(jsonBody)
            val raw = ArrayList<Candle>(arr.length())
            for (i in 0 until arr.length()) {
                val row = arr.getJSONArray(i)
                raw.add(
                    Candle(
                        openTimeMs = row.getLong(0),
                        open = row.getString(1).toDouble(),
                        high = row.getString(2).toDouble(),
                        low = row.getString(3).toDouble(),
                        close = row.getString(4).toDouble(),
                        volume = row.getString(5).toDouble(),
                        closeTimeMs = row.getLong(6)
                    )
                )
            }
            normalizeCandles(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * OKX returns candles in reverse chronological order (newest first).
     * Reversed and strictly sorted ascending by openTimeMs.
     */
    fun parseOkxKlines(jsonBody: String, timeframe: Timeframe): List<Candle> {
        return try {
            val root = JSONObject(jsonBody)
            val data = root.optJSONArray("data") ?: return emptyList()
            val raw = ArrayList<Candle>(data.length())
            for (i in data.length() - 1 downTo 0) {
                val row = data.getJSONArray(i)
                val openTs = row.getString(0).toLong()
                raw.add(
                    Candle(
                        openTimeMs = openTs,
                        closeTimeMs = openTs + timeframe.intervalMs - 1L,
                        open = row.getString(1).toDouble(),
                        high = row.getString(2).toDouble(),
                        low = row.getString(3).toDouble(),
                        close = row.getString(4).toDouble(),
                        volume = row.getString(5).toDouble()
                    )
                )
            }
            normalizeCandles(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Bybit returns klines in reverse chronological order (newest first).
     * Reversed and strictly sorted ascending by openTimeMs.
     */
    fun parseBybitKlines(jsonBody: String, timeframe: Timeframe): List<Candle> {
        return try {
            val root = JSONObject(jsonBody)
            val list = root.optJSONObject("result")?.optJSONArray("list") ?: return emptyList()
            val raw = ArrayList<Candle>(list.length())
            for (i in list.length() - 1 downTo 0) {
                val row = list.getJSONArray(i)
                val openTs = row.getString(0).toLong()
                raw.add(
                    Candle(
                        openTimeMs = openTs,
                        closeTimeMs = openTs + timeframe.intervalMs - 1L,
                        open = row.getString(1).toDouble(),
                        high = row.getString(2).toDouble(),
                        low = row.getString(3).toDouble(),
                        close = row.getString(4).toDouble(),
                        volume = row.getString(5).toDouble()
                    )
                )
            }
            normalizeCandles(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Enforces data hygiene: drops invalid/non-positive candles, deduplicates identical openTimeMs
     * (keeping the latest entry), and strictly sorts ascending by openTimeMs.
     */
    fun normalizeCandles(raw: List<Candle>): List<Candle> {
        if (raw.isEmpty()) return emptyList()
        val deduped = LinkedHashMap<Long, Candle>(raw.size)
        for (c in raw) {
            if (c.open <= 0.0 || c.high <= 0.0 || c.low <= 0.0 || c.close <= 0.0) continue
            if (c.high < c.low) continue
            deduped[c.openTimeMs] = c
        }
        return deduped.values.sortedBy { it.openTimeMs }
    }
}
