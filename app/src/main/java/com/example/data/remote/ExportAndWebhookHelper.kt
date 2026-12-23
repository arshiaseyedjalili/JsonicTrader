package com.example.data.remote

import com.example.quant.CoinAnalysis
import com.example.quant.PipCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class WebhookDispatchResult(
    val success: Boolean,
    val message: String
)

/**
 * Exports EFP coin analysis & scanner snapshots to JSON / CSV
 * and dispatches formatted signal alerts to Discord or Telegram webhooks.
 */
object ExportAndWebhookHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun analysisToJson(analysis: CoinAnalysis): String {
        val root = JSONObject()
        root.put("symbol", analysis.pair.symbol)
        root.put("timeframe", analysis.timeframe.code)
        root.put("last_price", analysis.lastPrice)
        root.put("change_24h_pct", round4(analysis.change24hPct))
        root.put("volume_24h_usd", round2(analysis.volume24hUsd))
        root.put("data_source", analysis.dataSource)
        root.put("grade", analysis.grade.shortLabel)
        root.put("signal_state", analysis.signalState.label)
        root.put("pattern", analysis.patternName)
        root.put("alert", analysis.alertLabel)
        root.put("valid_elliott", analysis.validElliott)
        root.put("ending_diagonal_overlap", analysis.isOverlap)
        root.put("truncated_w5", analysis.isTruncated)
        root.put("forming_w5", analysis.isFormingW5)
        root.put("htf_macro", analysis.macroDaily.badgeLabel)
        root.put("rsi_14", round2(analysis.latestRsi))
        root.put("rsi_sma_14", round2(analysis.latestRsiSignal))
        root.put("rsi_divergence", analysis.hasRsiDivergence)
        root.put("trendline_break", analysis.hasTrendlineBreak)

        val scoreObj = JSONObject()
        scoreObj.put("total", round2(analysis.score.totalScore))
        scoreObj.put("elliott", round2(analysis.score.elliottScore))
        scoreObj.put("fib_prz", round2(analysis.score.fibPrzScore))
        scoreObj.put("leg_power", round2(analysis.score.legPowerScore))
        scoreObj.put("momentum", round2(analysis.score.momentumScore))
        root.put("score", scoreObj)

        val legsArr = JSONArray()
        analysis.legs.forEach { leg ->
            legsArr.put(
                JSONObject()
                    .put("wave", leg.waveNumber)
                    .put("side", if (leg.isBearish) "SELL" else "BUY")
                    .put("bars_D", leg.barsD)
                    .put("pct_move", round2(leg.pctMove))
                    .put("slope_deg_S", round2(leg.slopeDeg))
                    .put("power_X", round2(leg.xPower))
            )
        }
        root.put("legs", legsArr)

        analysis.fib?.let { f ->
            root.put(
                "dual_scale_fib",
                JSONObject()
                    .put("prz_lower", f.przLower)
                    .put("prz_upper", f.przUpper)
                    .put("prz_center", f.przCenter)
                    .put("prz_dist_pct", round2(f.przDistPct))
                    .put("confluence_count", f.confluenceCount)
                    .put("prz_confirmed", f.przConfluence)
                    .put("w5_w4", round4(f.r54))
                    .put("w5_w1", round4(f.r51))
                    .put("lin_382", f.lin382).put("log_382", f.log382)
                    .put("lin_500", f.lin500).put("log_500", f.log500)
                    .put("lin_618", f.lin618).put("log_618", f.log618)
            )
        }

        analysis.tradeLevels?.let { tl ->
            root.put(
                "trade_levels",
                JSONObject()
                    .put("direction", tl.direction.name)
                    .put("entry", tl.entryPrice)
                    .put("sl1", tl.sl1Price)
                    .put("hard_invalidation", tl.hardInvalidation)
                    .put("tp1", tl.tp1Price)
                    .put("tp2", tl.tp2Price)
                    .put("tp3", tl.tp3Price)
                    .put("rr_tp1", round2(tl.rr1))
                    .put("rr_tp2", round2(tl.rr2))
                    .put("rr_tp3", round2(tl.rr3))
            )
        }

        return root.toString(2)
    }

    fun analysisToCsv(analyses: List<CoinAnalysis>): String {
        val sb = StringBuilder()
        sb.appendLine("rank,symbol,timeframe,price,change_24h_pct,grade,score,direction,signal_state,pattern,alert,htf_macro,buy_x_prev,buy_x_curr,sell_x_prev,sell_x_curr,prz_dist_pct,entry,sl1,hard_inv,tp1,tp2,tp3,rr_tp1,rr_tp2,rsi14,rsi_div")
        analyses.forEachIndexed { idx, a ->
            val tl = a.tradeLevels
            val pair = a.pair
            sb.appendLine(
                listOf(
                    idx + 1,
                    pair.symbol,
                    a.timeframe.code,
                    PipCalculator.formatPriceForPair(a.lastPrice, pair),
                    String.format(Locale.US, "%.2f", a.change24hPct),
                    a.grade.shortLabel,
                    String.format(Locale.US, "%.1f", a.score.totalScore),
                    tl?.direction?.name ?: "NEUTRAL",
                    "\"${a.signalState.label}\"",
                    "\"${a.patternName}\"",
                    "\"${a.alertLabel}\"",
                    a.macroDaily.badgeLabel,
                    String.format(Locale.US, "%.1f", a.bPrev),
                    String.format(Locale.US, "%.1f", a.bCurr),
                    String.format(Locale.US, "%.1f", a.sPrev),
                    String.format(Locale.US, "%.1f", a.sCurr),
                    String.format(Locale.US, "%.2f", a.fib?.przDistPct ?: 0.0),
                    tl?.let { PipCalculator.formatPriceForPair(it.entryPrice, pair) } ?: "",
                    tl?.let { PipCalculator.formatPriceForPair(it.sl1Price, pair) } ?: "",
                    tl?.let { PipCalculator.formatPriceForPair(it.hardInvalidation, pair) } ?: "",
                    tl?.let { PipCalculator.formatPriceForPair(it.tp1Price, pair) } ?: "",
                    tl?.let { PipCalculator.formatPriceForPair(it.tp2Price, pair) } ?: "",
                    tl?.let { PipCalculator.formatPriceForPair(it.tp3Price, pair) } ?: "",
                    tl?.let { String.format(Locale.US, "%.2f", it.rr1) } ?: "",
                    tl?.let { String.format(Locale.US, "%.2f", it.rr2) } ?: "",
                    String.format(Locale.US, "%.1f", a.latestRsi),
                    a.hasRsiDivergence
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    suspend fun sendWebhookAlert(
        webhookUrl: String,
        analysis: CoinAnalysis
    ): WebhookDispatchResult = withContext(Dispatchers.IO) {
        val url = webhookUrl.trim()
        if (url.isEmpty() || (!url.startsWith("https://") && !url.startsWith("http://"))) {
            return@withContext WebhookDispatchResult(false, "Configure a valid Discord or Telegram Webhook URL in Config first.")
        }

        val tl = analysis.tradeLevels
        val pair = analysis.pair
        val dir = tl?.direction?.name ?: "NEUTRAL"
        val summaryText = buildString {
            appendLine("[EFP QUANT SCANNER] ${pair.symbol} (${analysis.timeframe.label}) — ${analysis.grade.shortLabel} (${analysis.score.totalScore.toInt()}/100)")
            appendLine("Signal: $dir • ${analysis.alertLabel} • ${analysis.macroDaily.badgeLabel}")
            appendLine("Pattern: ${analysis.patternName}")
            appendLine("Leg Power: BUY ${String.format(Locale.US, "%.1f", analysis.bPrev)}→${String.format(Locale.US, "%.1f", analysis.bCurr)} | SELL ${String.format(Locale.US, "%.1f", analysis.sPrev)}→${String.format(Locale.US, "%.1f", analysis.sCurr)}")
            if (tl != null) {
                appendLine("Entry: ${PipCalculator.formatPriceForPair(tl.entryPrice, pair)} | SL1: ${PipCalculator.formatPriceForPair(tl.sl1Price, pair)} | INV: ${PipCalculator.formatPriceForPair(tl.hardInvalidation, pair)}")
                append("TP1: ${PipCalculator.formatPriceForPair(tl.tp1Price, pair)} (1:${String.format(Locale.US, "%.2f", tl.rr1)}) | TP2: ${PipCalculator.formatPriceForPair(tl.tp2Price, pair)} | TP3: ${PipCalculator.formatPriceForPair(tl.tp3Price, pair)}")
            }
        }

        val payloadJson = when {
            url.contains("api.telegram.org", ignoreCase = true) -> {
                JSONObject().put("text", summaryText).toString()
            }
            url.contains("discord.com/api/webhooks", ignoreCase = true) ||
                url.contains("discordapp.com/api/webhooks", ignoreCase = true) -> {
                JSONObject().put("content", "```\n$summaryText\n```").toString()
            }
            else -> {
                JSONObject()
                    .put("text", summaryText)
                    .put("content", summaryText)
                    .put("efp_payload", JSONObject(analysisToJson(analysis)))
                    .toString()
            }
        }

        return@withContext try {
            val req = Request.Builder()
                .url(url)
                .post(payloadJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("User-Agent", "EFPQuantAndroid/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    WebhookDispatchResult(true, "Webhook delivered (${resp.code}) for ${pair.symbol}")
                } else {
                    WebhookDispatchResult(false, "Webhook failed (HTTP ${resp.code})")
                }
            }
        } catch (e: Exception) {
            WebhookDispatchResult(false, "Webhook error: ${e.message ?: "network error"}")
        }
    }

    private fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0
    private fun round4(v: Double): Double = Math.round(v * 10000.0) / 10000.0
}
