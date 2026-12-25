package com.example.data.repository

import com.example.data.local.AuthSessionStore
import com.example.data.local.CoinActivationEntity
import com.example.data.local.EfpConfigEntity
import com.example.data.local.EfpDatabase
import com.example.data.local.PredictionAuditEntity
import com.example.data.local.SignalLockEntity
import com.example.data.local.TradePositionEntity
import com.example.data.local.TradeStatus
import com.example.data.local.UserAccountEntity
import com.example.data.remote.ExportAndWebhookHelper
import com.example.data.remote.FallbackMarketDataProvider
import com.example.data.remote.MarketDataClient
import com.example.data.remote.TickerSnapshot
import com.example.data.remote.WebhookDispatchResult
import com.example.quant.Candle
import com.example.quant.CandleReplaySettler
import com.example.quant.CoinAnalysis
import com.example.quant.CryptoPair
import com.example.quant.EfpConfig
import com.example.quant.EfpQuantEngine
import com.example.quant.PipCalculator
import com.example.quant.PredictionAuditTracker
import com.example.quant.SetupGrade
import com.example.quant.Timeframe
import com.example.quant.Top20Pairs
import com.example.quant.TradeDirection
import com.example.quant.TradeLevels
import com.example.quant.WavePositionPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class ScanBatchResult(
    val analyses: List<CoinAnalysis>,
    val primarySource: String,
    val succeededCount: Int,
    val scannedAtMs: Long,
    val isOfflineFallback: Boolean = false
)

data class TradeSettlementEvent(
    val symbol: String,
    val direction: TradeDirection,
    val status: TradeStatus,
    val pips: Double,
    val pct: Double
)

data class ReplayBatchSummary(
    val settledEvents: List<TradeSettlementEvent>,
    val breakevenArmedSymbols: List<String>,
    val tp2HitSymbols: List<String>,
    val verifiedPredictionsCount: Int = 0
)

sealed class AuthResult {
    data class Success(val account: UserAccountEntity, val isNewAccount: Boolean) : AuthResult()
    data class Error(val message: String) : AuthResult()
}

class EfpRepository(
    private val database: EfpDatabase,
    private val marketClient: MarketDataClient = MarketDataClient()
) {
    private val userDao = database.userAccountDao()
    private val tradeDao = database.tradePositionDao()
    private val activationDao = database.coinActivationDao()
    private val configDao = database.efpConfigDao()
    private val predictionAuditDao = database.predictionAuditDao()
    private val signalLockDao = database.signalLockDao()

    private val dailyCache = ConcurrentHashMap<String, Pair<Long, List<Candle>>>()

    val predictionAudits: Flow<List<PredictionAuditEntity>> = predictionAuditDao.observeAllAudits()

    fun observePositions(userEmail: String): Flow<List<TradePositionEntity>> =
        tradeDao.observeAllPositions(userEmail)

    fun observeActivations(userEmail: String): Flow<List<CoinActivationEntity>> =
        activationDao.observeAllActivations(userEmail)

    fun observeConfig(userEmail: String): Flow<EfpConfigEntity?> =
        configDao.observeConfig(userEmail)

    suspend fun getConfigOnce(userEmail: String): EfpConfigEntity? =
        configDao.getConfigOnce(userEmail)

    suspend fun getMostRecentAccount(): UserAccountEntity? =
        userDao.getMostRecentAccount()

    suspend fun findAccount(email: String): UserAccountEntity? =
        userDao.findByEmail(email.trim().lowercase())

    suspend fun authenticateOrRegister(
        rawEmail: String,
        passcode: String,
        enableBiometric: Boolean = true
    ): AuthResult = withContext(Dispatchers.IO) {
        val email = rawEmail.trim().lowercase()
        if (!AuthSessionStore.isValidEmail(email)) {
            return@withContext AuthResult.Error("Enter a valid email address (e.g. trader@jsonic.ai)")
        }
        if (passcode.trim().length < 4) {
            return@withContext AuthResult.Error("Passcode / PIN must be at least 4 characters")
        }

        val now = System.currentTimeMillis()
        val existing = userDao.findByEmail(email)
        if (existing != null) {
            val expected = AuthSessionStore.hashPasscode(existing.passcodeSalt, passcode)
            if (expected != existing.passcodeHash) {
                return@withContext AuthResult.Error("Incorrect passcode for $email")
            }
            userDao.updateLastLogin(email, now)
            if (existing.biometricEnabled != enableBiometric) {
                userDao.updateBiometricEnabled(email, enableBiometric)
            }
            AuthResult.Success(
                account = existing.copy(lastLoginAtMs = now, biometricEnabled = enableBiometric),
                isNewAccount = false
            )
        } else {
            val salt = AuthSessionStore.generateSalt()
            val hash = AuthSessionStore.hashPasscode(salt, passcode)
            val created = UserAccountEntity(
                email = email,
                passcodeSalt = salt,
                passcodeHash = hash,
                biometricEnabled = enableBiometric,
                createdAtMs = now,
                lastLoginAtMs = now
            )
            userDao.upsertAccount(created)
            AuthResult.Success(account = created, isNewAccount = true)
        }
    }

    suspend fun touchBiometricLogin(email: String): UserAccountEntity? = withContext(Dispatchers.IO) {
        val normalized = email.trim().lowercase()
        val account = userDao.findByEmail(normalized) ?: return@withContext null
        val now = System.currentTimeMillis()
        userDao.updateLastLogin(normalized, now)
        account.copy(lastLoginAtMs = now)
    }

    suspend fun setBiometricEnabled(email: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        userDao.updateBiometricEnabled(email.trim().lowercase(), enabled)
    }

    fun getCachedDailyCandles(symbol: String): List<Candle> =
        dailyCache[symbol]?.second.orEmpty()

    /**
     * Scans the entire watchlist exclusively on the 4H timeframe (with 1D macro alignment).
     */
    suspend fun scanAll4hWatchlist(
        config: EfpConfig
    ): ScanBatchResult = withContext(Dispatchers.IO) {
        val pairs = Top20Pairs.resolveWatchlist(config.customWatchlistCsv, config.disabledWatchlistCsv)
        val tickers = marketClient.fetchAllTickers(pairs)
        val semaphore = Semaphore(5)
        val nowMs = System.currentTimeMillis()

        var liveSuccesses = 0
        val results = coroutineScope {
            pairs.map { pair ->
                async {
                    semaphore.withPermit {
                        val liveRes = marketClient.fetchCandles(pair, Timeframe.H4, limit = 240)
                        val candleRes = if (liveRes != null && liveRes.candles.isNotEmpty()) {
                            liveSuccesses++
                            liveRes
                        } else {
                            FallbackMarketDataProvider.generateCandles(pair, Timeframe.H4, limit = 240, nowMs = nowMs)
                        }
                        val isSimulated = candleRes.source == "Offline Sim"
                        val dailyBars = if (isSimulated) {
                            FallbackMarketDataProvider.generateCandles(pair, Timeframe.D1, limit = 65, nowMs = nowMs).candles
                        } else {
                            getCachedOrFetchDaily(pair, nowMs)
                        }
                        val ticker = tickers[pair.symbol]
                        val changePct = ticker?.change24hPct ?: computeFallback24hPct(candleRes.candles)
                        val volUsd = ticker?.volume24hUsd ?: (candleRes.candles.takeLast(6).sumOf { it.volume * it.close })

                        val dbAudits = predictionAuditDao.getAuditsForSymbol(pair.symbol)
                            .filter { it.outcome.isResolved }
                        val dbHits = dbAudits.count { it.outcome.isAccurate }
                        val dbTotal = dbAudits.size

                        val rawAnalysis = EfpQuantEngine.analyze(
                            pair = pair,
                            timeframe = Timeframe.H4,
                            candles = candleRes.candles,
                            change24hPct = changePct,
                            volume24hUsd = volUsd,
                            config = config,
                            dailyCandles = dailyBars,
                            dataSource = candleRes.source,
                            nowMs = nowMs,
                            externalVerifiedHits = dbHits,
                            externalTotalAudits = dbTotal
                        )

                        val analysis = if (!isSimulated) {
                            applyNonRepaintingSignalLock(rawAnalysis, nowMs)
                        } else {
                            rawAnalysis
                        }

                        if (!isSimulated) {
                            val auditRec = PredictionAuditTracker.buildAuditRecordIfTriggered(analysis, nowMs)
                            if (auditRec != null) {
                                predictionAuditDao.insertIfAbsent(auditRec)
                            }
                        }
                        analysis
                    }
                }
            }.awaitAll()
        }

        val sorted = results.sortedWith(EfpQuantEngine.MULTI_KEY_COMPARATOR)
        val offlineFallback = liveSuccesses == 0
        val primarySrc = if (offlineFallback) "Offline Sim" else (sorted.firstOrNull { it.dataSource != "Offline Sim" }?.dataSource ?: "Binance Live")
        ScanBatchResult(
            analyses = sorted,
            primarySource = primarySrc,
            succeededCount = sorted.size,
            scannedAtMs = nowMs,
            isOfflineFallback = offlineFallback
        )
    }

    suspend fun sendTestWebhook(webhookUrl: String, analysis: CoinAnalysis): WebhookDispatchResult =
        ExportAndWebhookHelper.sendWebhookAlert(webhookUrl, analysis)

    private suspend fun getCachedOrFetchDaily(pair: CryptoPair, nowMs: Long): List<Candle> {
        val cached = dailyCache[pair.symbol]
        if (cached != null && nowMs - cached.first < 1_800_000L && cached.second.size >= 20) {
            return cached.second
        }
        val fetched = marketClient.fetchCandles(pair, Timeframe.D1, limit = 65)?.candles.orEmpty()
        if (fetched.size >= 15) {
            dailyCache[pair.symbol] = nowMs to fetched
        }
        return fetched
    }

    suspend fun fetchLiveTickers(config: EfpConfig = EfpConfig()): Map<String, TickerSnapshot> {
        val pairs = Top20Pairs.resolveWatchlist(config.customWatchlistCsv, config.disabledWatchlistCsv)
        return marketClient.fetchAllTickers(pairs)
    }

    suspend fun confirmPosition(
        userEmail: String,
        analysis: CoinAnalysis,
        autoBreakevenOnTp1: Boolean
    ): TradePositionEntity? {
        val levels = analysis.tradeLevels ?: return null
        val now = System.currentTimeMillis()
        val entity = TradePositionEntity(
            userEmail = userEmail,
            symbol = analysis.pair.symbol,
            timeframeCode = Timeframe.H4.code,
            directionName = levels.direction.name,
            statusName = TradeStatus.OPEN.name,
            entryPrice = levels.entryPrice,
            sl1Price = levels.sl1Price,
            effectiveStopPrice = levels.sl1Price,
            hardInvalidationPrice = levels.hardInvalidation,
            tp1Price = levels.tp1Price,
            tp2Price = levels.tp2Price,
            tp3Price = levels.tp3Price,
            currentOrClosePrice = analysis.lastPrice,
            pipSize = analysis.pair.effectivePipSize(analysis.lastPrice),
            realizedPips = 0.0,
            realizedPct = 0.0,
            realizedRR = 0.0,
            efpScore = analysis.score.totalScore,
            patternLabel = analysis.patternName,
            gradeLabel = analysis.grade.shortLabel,
            tp1Reached = false,
            tp2Reached = false,
            breakevenArmed = false,
            autoBreakevenEnabled = autoBreakevenOnTp1,
            openedAtMs = now,
            lastEvaluatedAtMs = now,
            closedAtMs = null
        )
        val id = tradeDao.insertPosition(entity)
        return entity.copy(id = id)
    }

    suspend fun replayOpenPositionsWith15mCandles(userEmail: String?): ReplayBatchSummary = withContext(Dispatchers.IO) {
        val openList = if (userEmail.isNullOrBlank()) {
            tradeDao.getAllUsersOpenPositionsOnce()
        } else {
            tradeDao.getOpenPositionsOnce(userEmail)
        }
        val trackingAudits = predictionAuditDao.getTrackingAuditsOnce()
        if (openList.isEmpty() && trackingAudits.isEmpty()) {
            return@withContext ReplayBatchSummary(emptyList(), emptyList(), emptyList(), 0)
        }

        val nowMs = System.currentTimeMillis()
        val allSymbols = (openList.map { it.symbol } + trackingAudits.map { it.symbol }).toSet()
        val settled = mutableListOf<TradeSettlementEvent>()
        val beArmed = mutableListOf<String>()
        val tp2Hits = mutableListOf<String>()
        var newlyVerifiedAudits = 0

        for (symbol in allSymbols) {
            val pair = Top20Pairs.bySymbol(symbol)
            val positions = openList.filter { it.symbol == symbol }
            val audits = trackingAudits.filter { it.symbol == symbol }

            val earliestTs = listOfNotNull(
                positions.minOfOrNull { it.lastEvaluatedAtMs },
                audits.minOfOrNull { it.lastCheckedAtMs }
            ).minOrNull() ?: continue

            val startMs = (earliestTs - Timeframe.M15.intervalMs).coerceAtLeast(0L)
            val barsNeeded = (((nowMs - startMs) / Timeframe.M15.intervalMs) + 4L).toInt().coerceIn(20, 500)
            val res = marketClient.fetchCandles(
                pair = pair,
                timeframe = Timeframe.M15,
                limit = barsNeeded,
                startTimeMs = startMs
            ) ?: continue

            for (pos in positions) {
                val outcome = CandleReplaySettler.replay(pos, res.candles, nowMs)
                tradeDao.updatePosition(outcome.updatedPosition)
                if (outcome.settlementEvent != null) settled.add(outcome.settlementEvent)
                if (outcome.tp1NewlyReached && outcome.updatedPosition.breakevenArmed) beArmed.add(symbol)
                if (outcome.tp2NewlyReached) tp2Hits.add(symbol)
            }

            for (audit in audits) {
                val updated = PredictionAuditTracker.evaluateAuditAgainstCandles(audit, res.candles, nowMs)
                if (updated != audit) {
                    predictionAuditDao.updateAudit(updated)
                    if (updated.outcome.isResolved && updated.outcome.isAccurate) {
                        newlyVerifiedAudits++
                    }
                }
            }
        }
        ReplayBatchSummary(settled, beArmed, tp2Hits, newlyVerifiedAudits)
    }

    suspend fun evaluateOpenPositions(userEmail: String, livePrices: Map<String, Double>): ReplayBatchSummary {
        val openList = tradeDao.getOpenPositionsOnce(userEmail)
        if (openList.isEmpty()) return ReplayBatchSummary(emptyList(), emptyList(), emptyList())

        val settled = mutableListOf<TradeSettlementEvent>()
        val beArmed = mutableListOf<String>()
        val tp2Hits = mutableListOf<String>()
        val now = System.currentTimeMillis()

        for (pos in openList) {
            val livePx = livePrices[pos.symbol] ?: continue
            if (livePx <= 0.0) continue

            val outcome = CandleReplaySettler.evaluateLiveTick(pos, livePx, now)
            tradeDao.updatePosition(outcome.updatedPosition)
            if (outcome.settlementEvent != null) settled.add(outcome.settlementEvent)
            if (outcome.tp1NewlyReached && outcome.updatedPosition.breakevenArmed) beArmed.add(pos.symbol)
            if (outcome.tp2NewlyReached) tp2Hits.add(pos.symbol)
        }
        return ReplayBatchSummary(settled, beArmed, tp2Hits)
    }

    suspend fun closePositionManually(
        position: TradePositionEntity,
        closePrice: Double,
        forcedStatus: TradeStatus? = null
    ): TradeSettlementEvent {
        val dir = position.direction
        val pips = PipCalculator.calculatePips(dir, position.entryPrice, closePrice, position.pipSize)
        val pct = PipCalculator.calculatePctMove(dir, position.entryPrice, closePrice)
        val rr = PipCalculator.calculateRR(dir, position.entryPrice, position.sl1Price, closePrice)

        val finalStatus = forcedStatus ?: when {
            dir == TradeDirection.LONG && closePrice >= position.tp3Price -> TradeStatus.WIN_TP3
            dir == TradeDirection.LONG && closePrice >= position.tp2Price -> TradeStatus.WIN_TP2
            dir == TradeDirection.LONG && closePrice >= position.tp1Price -> TradeStatus.WIN_TP1
            dir == TradeDirection.SHORT && closePrice <= position.tp3Price -> TradeStatus.WIN_TP3
            dir == TradeDirection.SHORT && closePrice <= position.tp2Price -> TradeStatus.WIN_TP2
            dir == TradeDirection.SHORT && closePrice <= position.tp1Price -> TradeStatus.WIN_TP1
            pips >= 0.0 -> TradeStatus.CLOSED_PROFIT
            else -> TradeStatus.CLOSED_LOSS
        }
        val now = System.currentTimeMillis()
        tradeDao.updatePosition(
            position.copy(
                statusName = finalStatus.name,
                currentOrClosePrice = closePrice,
                realizedPips = pips,
                realizedPct = pct,
                realizedRR = rr,
                lastEvaluatedAtMs = now,
                closedAtMs = now
            )
        )
        return TradeSettlementEvent(position.symbol, dir, finalStatus, pips, pct)
    }

    suspend fun deleteTrade(id: Long) = tradeDao.deletePositionById(id)

    suspend fun clearClosedHistory(userEmail: String) = tradeDao.clearClosedHistory(userEmail)

    suspend fun toggleCoinActivation(userEmail: String, symbol: String): Boolean {
        val current = activationDao.getActivation(userEmail, symbol)
        val next = !(current?.isActivated ?: false)
        activationDao.upsertActivation(
            CoinActivationEntity(
                userEmail = userEmail,
                symbol = symbol,
                isActivated = next,
                activatedAtMs = System.currentTimeMillis()
            )
        )
        return next
    }

    suspend fun saveConfig(userEmail: String, config: EfpConfig) {
        configDao.upsertConfig(
            EfpConfigEntity(
                userEmail = userEmail,
                pivotModeName = config.pivotMode.name,
                pivotLeft = config.pivotLeft,
                pivotRight = config.pivotRight,
                formingW5MinRight = config.formingW5MinRight,
                atrZigZagMultiplier = config.atrZigZagMultiplier,
                slopeScale4h = config.slopeScale4h,
                minPowerDiffPct = config.minPowerDiffPct,
                przTolPct = config.przTolPct,
                rsiLen = config.rsiLen,
                rsiSigLen = config.rsiSigLen,
                atrLen = config.atrLen,
                weightElliott = config.weightElliott,
                weightFibPrz = config.weightFibPrz,
                weightLegPower = config.weightLegPower,
                weightMomentum = config.weightMomentum,
                autoBreakevenOnTp1 = config.autoBreakevenOnTp1,
                backgroundClassAAlertsEnabled = config.backgroundClassAAlertsEnabled,
                webhookUrl = config.webhookUrl,
                customWatchlistCsv = config.customWatchlistCsv,
                disabledWatchlistCsv = config.disabledWatchlistCsv
            )
        )
    }

    /**
     * Enforces non-repainting structural signal stability across rescans and live ticks:
     * Once a valid triggered 4H setup locks, its direction and structural levels (Entry/SL1/INV/TP1-TP3)
     * remain immutable until Hard Invalidation is breached, TP2 is reached, or 72h elapses.
     */
    private suspend fun applyNonRepaintingSignalLock(
        analysis: CoinAnalysis,
        nowMs: Long
    ): CoinAnalysis {
        val symbol = analysis.pair.symbol
        val existing = signalLockDao.getLock(symbol)
        val livePx = analysis.lastPrice
        val latestBar = analysis.candles.lastOrNull()

        if (existing != null) {
            val isLong = existing.direction == TradeDirection.LONG
            val expired = (nowMs - existing.lockedAtMs) > 72L * 3_600_000L
            val invalidated = if (isLong) {
                livePx <= existing.hardInvalidationPrice || (latestBar != null && latestBar.low <= existing.hardInvalidationPrice)
            } else {
                livePx >= existing.hardInvalidationPrice || (latestBar != null && latestBar.high >= existing.hardInvalidationPrice)
            }
            val tp2Completed = if (isLong) {
                livePx >= existing.tp2Price || (latestBar != null && latestBar.high >= existing.tp2Price)
            } else {
                livePx <= existing.tp2Price || (latestBar != null && latestBar.low <= existing.tp2Price)
            }

            if (expired || invalidated || tp2Completed) {
                signalLockDao.deleteLock(symbol)
            } else {
                // Keep immutable locked structural levels so active setups NEVER flicker or repaint!
                val effPip = analysis.pair.effectivePipSize(existing.entryPrice)
                val risk = kotlin.math.abs(existing.entryPrice - existing.sl1Price).coerceAtLeast(effPip)
                val lockedLevels = TradeLevels(
                    direction = existing.direction,
                    entryPrice = existing.entryPrice,
                    sl1Price = existing.sl1Price,
                    hardInvalidation = existing.hardInvalidationPrice,
                    tp1Price = existing.tp1Price,
                    tp2Price = existing.tp2Price,
                    tp3Price = existing.tp3Price,
                    rr1 = kotlin.math.abs(existing.tp1Price - existing.entryPrice) / risk,
                    rr2 = kotlin.math.abs(existing.tp2Price - existing.entryPrice) / risk,
                    rr3 = kotlin.math.abs(existing.tp3Price - existing.entryPrice) / risk,
                    riskPips = risk / effPip,
                    tp1Pips = kotlin.math.abs(existing.tp1Price - existing.entryPrice) / effPip,
                    tp2Pips = kotlin.math.abs(existing.tp2Price - existing.entryPrice) / effPip,
                    tp3Pips = kotlin.math.abs(existing.tp3Price - existing.entryPrice) / effPip,
                    riskPct = risk / existing.entryPrice * 100.0,
                    tp1Pct = kotlin.math.abs(existing.tp1Price - existing.entryPrice) / existing.entryPrice * 100.0,
                    tp2Pct = kotlin.math.abs(existing.tp2Price - existing.entryPrice) / existing.entryPrice * 100.0,
                    tp3Pct = kotlin.math.abs(existing.tp3Price - existing.entryPrice) / existing.entryPrice * 100.0
                )
                val lockedGrade = runCatching { SetupGrade.valueOf(existing.gradeName) }.getOrDefault(analysis.grade)
                return analysis.copy(
                    tradeLevels = lockedLevels,
                    grade = lockedGrade,
                    patternName = existing.patternName,
                    isSignalLocked = true
                )
            }
        }

        val tl = analysis.tradeLevels
        val p5Ts = analysis.wavePivots.lastOrNull()?.timestampMs ?: 0L
        if (analysis.validElliott &&
            tl != null &&
            (analysis.grade == SetupGrade.CLASS_A || analysis.grade == SetupGrade.CLASS_B) &&
            analysis.waveContext.phase != WavePositionPhase.INVALIDATED &&
            analysis.waveContext.phase != WavePositionPhase.APPROACHING_PRZ
        ) {
            signalLockDao.upsertLock(
                SignalLockEntity(
                    symbol = symbol,
                    directionName = tl.direction.name,
                    gradeName = analysis.grade.name,
                    patternName = analysis.patternName,
                    p5TimestampMs = p5Ts,
                    entryPrice = tl.entryPrice,
                    sl1Price = tl.sl1Price,
                    hardInvalidationPrice = tl.hardInvalidation,
                    tp1Price = tl.tp1Price,
                    tp2Price = tl.tp2Price,
                    tp3Price = tl.tp3Price,
                    lockedScore = analysis.score.totalScore,
                    lockedAtMs = nowMs
                )
            )
            return analysis.copy(isSignalLocked = true)
        }
        return analysis
    }

    private fun computeFallback24hPct(candles: List<Candle>): Double {
        val refIdx = (candles.lastIndex - 6).coerceAtLeast(0)
        val openRef = candles[refIdx].open
        val last = candles.last().close
        return if (openRef > 0.0) (last - openRef) / openRef * 100.0 else 0.0
    }
}
