package com.example.data.remote

import com.example.quant.Candle
import com.example.quant.CryptoPair
import com.example.quant.Timeframe
import com.example.quant.Top20Pairs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class TickerSnapshot(
    val symbol: String,
    val lastPrice: Double,
    val change24hPct: Double,
    val volume24hUsd: Double,
    val source: String
)

data class CandleFetchResult(
    val candles: List<Candle>,
    val source: String
)

class MarketDataClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchAllTickers(pairs: List<CryptoPair> = Top20Pairs.ALL): Map<String, TickerSnapshot> =
        withContext(Dispatchers.IO) {
            fetchBinanceTickers(pairs)
                ?: fetchOkxTickers(pairs)
                ?: fetchBybitTickers(pairs)
                ?: emptyMap()
        }

    /**
     * Fetches strictly normalized, ascending OHLCV candles via ExchangeNormalizer
     * with silent multi-exchange failover: Binance Vision -> OKX -> Bybit.
     */
    suspend fun fetchCandles(
        pair: CryptoPair,
        timeframe: Timeframe,
        limit: Int = 200,
        startTimeMs: Long? = null
    ): CandleFetchResult? = withContext(Dispatchers.IO) {
        fetchBinanceCandles(pair, timeframe, limit, startTimeMs)
            ?: fetchOkxCandles(pair, timeframe, limit)
            ?: fetchBybitCandles(pair, timeframe, limit, startTimeMs)
    }

    private fun getBody(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "EFPQuantAndroid/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchBinanceTickers(pairs: List<CryptoPair>): Map<String, TickerSnapshot>? {
        val symbolsJson = pairs.joinToString(
            prefix = "[",
            postfix = "]",
            separator = ","
        ) { "\"${ExchangeNormalizer.symbolFor(it, ExchangeProvider.BINANCE)}\"" }
        val encoded = java.net.URLEncoder.encode(symbolsJson, "UTF-8")
        val url = "https://data-api.binance.vision/api/v3/ticker/24hr?symbols=$encoded"
        val body = getBody(url) ?: return null
        return try {
            val arr = JSONArray(body)
            val byBinance = pairs.associateBy { ExchangeNormalizer.symbolFor(it, ExchangeProvider.BINANCE) }
            val result = mutableMapOf<String, TickerSnapshot>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val sym = obj.optString("symbol")
                val pair = byBinance[sym] ?: continue
                result[pair.symbol] = TickerSnapshot(
                    symbol = pair.symbol,
                    lastPrice = obj.optString("lastPrice").toDoubleOrNull() ?: 0.0,
                    change24hPct = obj.optString("priceChangePercent").toDoubleOrNull() ?: 0.0,
                    volume24hUsd = obj.optString("quoteVolume").toDoubleOrNull() ?: 0.0,
                    source = ExchangeProvider.BINANCE.displayName
                )
            }
            result.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchOkxTickers(pairs: List<CryptoPair>): Map<String, TickerSnapshot>? {
        val body = getBody("https://www.okx.com/api/v5/market/tickers?instType=SPOT") ?: return null
        return try {
            val root = JSONObject(body)
            val data = root.optJSONArray("data") ?: return null
            val byOkx = pairs.associateBy { ExchangeNormalizer.symbolFor(it, ExchangeProvider.OKX) }
            val result = mutableMapOf<String, TickerSnapshot>()
            for (i in 0 until data.length()) {
                val obj = data.getJSONObject(i)
                val instId = obj.optString("instId")
                val pair = byOkx[instId] ?: continue
                val last = obj.optString("last").toDoubleOrNull() ?: 0.0
                val open24h = obj.optString("open24h").toDoubleOrNull() ?: last
                val pct = if (open24h > 0.0) (last - open24h) / open24h * 100.0 else 0.0
                val volUsd = obj.optString("volCcy24h").toDoubleOrNull() ?: 0.0
                result[pair.symbol] = TickerSnapshot(
                    symbol = pair.symbol,
                    lastPrice = last,
                    change24hPct = pct,
                    volume24hUsd = volUsd,
                    source = ExchangeProvider.OKX.displayName
                )
            }
            result.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchBybitTickers(pairs: List<CryptoPair>): Map<String, TickerSnapshot>? {
        val body = getBody("https://api.bybit.com/v5/market/tickers?category=spot") ?: return null
        return try {
            val root = JSONObject(body)
            val list = root.optJSONObject("result")?.optJSONArray("list") ?: return null
            val bySym = pairs.associateBy { ExchangeNormalizer.symbolFor(it, ExchangeProvider.BYBIT) }
            val result = mutableMapOf<String, TickerSnapshot>()
            for (i in 0 until list.length()) {
                val obj = list.getJSONObject(i)
                val sym = obj.optString("symbol")
                val pair = bySym[sym] ?: continue
                val last = obj.optString("lastPrice").toDoubleOrNull() ?: 0.0
                val pct = (obj.optString("price24hPcnt").toDoubleOrNull() ?: 0.0) * 100.0
                val volUsd = obj.optString("turnover24h").toDoubleOrNull() ?: 0.0
                result[pair.symbol] = TickerSnapshot(
                    symbol = pair.symbol,
                    lastPrice = last,
                    change24hPct = pct,
                    volume24hUsd = volUsd,
                    source = ExchangeProvider.BYBIT.displayName
                )
            }
            result.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchBinanceCandles(
        pair: CryptoPair,
        timeframe: Timeframe,
        limit: Int,
        startTimeMs: Long?
    ): CandleFetchResult? {
        val sym = ExchangeNormalizer.symbolFor(pair, ExchangeProvider.BINANCE)
        val interval = ExchangeNormalizer.intervalFor(timeframe, ExchangeProvider.BINANCE)
        val startParam = if (startTimeMs != null && startTimeMs > 0L) "&startTime=$startTimeMs" else ""
        val url = "https://data-api.binance.vision/api/v3/klines?symbol=$sym&interval=$interval&limit=${limit.coerceAtMost(1000)}$startParam"
        val body = getBody(url) ?: return null
        val normalized = ExchangeNormalizer.parseBinanceKlines(body)
        return normalized.takeIf { it.isNotEmpty() }?.let {
            CandleFetchResult(it, ExchangeProvider.BINANCE.displayName)
        }
    }

    private fun fetchOkxCandles(
        pair: CryptoPair,
        timeframe: Timeframe,
        limit: Int
    ): CandleFetchResult? {
        val instId = ExchangeNormalizer.symbolFor(pair, ExchangeProvider.OKX)
        val bar = ExchangeNormalizer.intervalFor(timeframe, ExchangeProvider.OKX)
        val url = "https://www.okx.com/api/v5/market/candles?instId=$instId&bar=$bar&limit=${limit.coerceAtMost(300)}"
        val body = getBody(url) ?: return null
        val normalized = ExchangeNormalizer.parseOkxKlines(body, timeframe)
        return normalized.takeIf { it.isNotEmpty() }?.let {
            CandleFetchResult(it, ExchangeProvider.OKX.displayName)
        }
    }

    private fun fetchBybitCandles(
        pair: CryptoPair,
        timeframe: Timeframe,
        limit: Int,
        startTimeMs: Long?
    ): CandleFetchResult? {
        val sym = ExchangeNormalizer.symbolFor(pair, ExchangeProvider.BYBIT)
        val interval = ExchangeNormalizer.intervalFor(timeframe, ExchangeProvider.BYBIT)
        val startParam = if (startTimeMs != null && startTimeMs > 0L) "&start=$startTimeMs" else ""
        val url = "https://api.bybit.com/v5/market/kline?category=spot&symbol=$sym&interval=$interval&limit=${limit.coerceAtMost(1000)}$startParam"
        val body = getBody(url) ?: return null
        val normalized = ExchangeNormalizer.parseBybitKlines(body, timeframe)
        return normalized.takeIf { it.isNotEmpty() }?.let {
            CandleFetchResult(it, ExchangeProvider.BYBIT.displayName)
        }
    }
}
