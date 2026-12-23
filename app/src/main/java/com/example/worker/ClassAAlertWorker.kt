package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.local.AuthSessionStore
import com.example.data.local.EfpDatabase
import com.example.data.remote.MarketDataClient
import com.example.data.repository.EfpRepository
import com.example.quant.EfpConfig
import com.example.quant.EfpQuantEngine
import com.example.quant.PipCalculator
import com.example.quant.SetupGrade
import com.example.quant.Timeframe
import com.example.quant.Top20Pairs
import kotlinx.coroutines.flow.firstOrNull
import java.util.concurrent.TimeUnit

object ClassAAlertScheduler {
    private const val UNIQUE_WORK_NAME = "jsonic_class_a_4h_scan"

    fun schedule(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<ClassAAlertWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}

/**
 * Periodic WorkManager 4H scanner that replays open trades on 15m candles
 * and notifies the authenticated user when a Class A 4H setup or exit triggers.
 */
class ClassAAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = EfpDatabase.getInstance(applicationContext)
        val client = MarketDataClient()
        val repo = EfpRepository(db, client)
        val sessionStore = AuthSessionStore(applicationContext)
        val userEmail = sessionStore.activeSessionEmail ?: sessionStore.lastEmail.takeIf { it.isNotBlank() }

        val savedCfg = userEmail?.let { repo.getConfigOnce(it) }
        val config = savedCfg?.toDomainConfig() ?: EfpConfig()

        // 1. Chronologically replay open trades on internal 15m candles
        val replay = repo.replayOpenPositionsWith15mCandles(userEmail)
        if (replay.settledEvents.isNotEmpty()) {
            val ev = replay.settledEvents.first()
            postNotification(
                id = 4101,
                title = "Jsonic Trader • Trade Settled: ${ev.symbol}",
                body = "${ev.status.label} • ${PipCalculator.formatPips(ev.pips)} (${PipCalculator.formatPct(ev.pct)})"
            )
        } else if (replay.breakevenArmedSymbols.isNotEmpty()) {
            val sym = replay.breakevenArmedSymbols.first()
            postNotification(
                id = 4102,
                title = "TP1 Hit • Auto-Breakeven Armed",
                body = "$sym hit TP1! Effective stop moved to Entry."
            )
        }

        // 2. Scan activated pairs (or top 5) strictly on 4H
        val activeSymbols = if (!userEmail.isNullOrBlank()) {
            repo.observeActivations(userEmail).firstOrNull()
                .orEmpty()
                .filter { it.isActivated }
                .map { it.symbol }
        } else emptyList()

        val targets = if (activeSymbols.isNotEmpty()) {
            activeSymbols.map { Top20Pairs.bySymbol(it) }
        } else {
            Top20Pairs.resolveWatchlist(config.customWatchlistCsv, config.disabledWatchlistCsv).take(5)
        }

        val classAHits = mutableListOf<String>()
        for (pair in targets) {
            val res = client.fetchCandles(pair, Timeframe.H4, limit = 200) ?: continue
            val analysis = EfpQuantEngine.analyze(
                pair = pair,
                timeframe = Timeframe.H4,
                candles = res.candles,
                change24hPct = 0.0,
                volume24hUsd = 0.0,
                config = config,
                dataSource = res.source
            )
            if (analysis.grade == SetupGrade.CLASS_A) {
                val dir = analysis.tradeLevels?.direction?.name ?: "SETUP"
                classAHits.add("${pair.base} $dir (${analysis.reliability.confidenceScore.toInt()}% CONF)")
            }
        }

        if (classAHits.isNotEmpty()) {
            postNotification(
                id = 4103,
                title = "Jsonic Trader • Class A 4H Alert",
                body = classAHits.take(3).joinToString(" • ")
            )
        }

        return Result.success()
    }

    private fun postNotification(id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val channelId = "jsonic_class_a_alerts"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                channelId,
                "Jsonic Trader 4H Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            mgr.createNotificationChannel(channel)
        }

        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(id, notif)
        }
    }
}
