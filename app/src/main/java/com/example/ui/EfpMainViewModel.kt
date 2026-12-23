package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AuthSessionStore
import com.example.data.local.EfpDatabase
import com.example.data.local.PredictionAuditEntity
import com.example.data.local.TradePositionEntity
import com.example.data.local.TradeStatus
import com.example.data.repository.AuthResult
import com.example.data.repository.EfpRepository
import com.example.data.repository.ReplayBatchSummary
import com.example.quant.CoinAnalysis
import com.example.quant.EfpConfig
import com.example.quant.EfpQuantEngine
import com.example.quant.PipCalculator
import com.example.quant.SetupGrade
import com.example.quant.Timeframe
import com.example.quant.Top20Pairs
import com.example.quant.TradeDirection
import com.example.quant.WavePositionPhase
import com.example.ui.components.BotMood
import com.example.worker.ClassAAlertScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

enum class AppTab(val label: String) {
    SCANNER("SCANNER"),
    POSITIONS("POSITIONS"),
    ACTIVE_LAB("ACTIVE LAB"),
    SETTINGS("CONFIG")
}

enum class DirectionFilter(val label: String) {
    ALL("ALL"),
    LONG("LONG"),
    SHORT("SHORT")
}

enum class GradeFilter(val label: String) {
    ALL("ALL"),
    CLASS_A_AND_B("A + B"),
    CLASS_A_ONLY("CLASS A")
}

enum class SortOption(val label: String) {
    EFP_RANK("CONF RANK"),
    SCORE("SCORE"),
    RR_TP1("R:R TP1"),
    VOLUME("24H VOL")
}

/**
 * Isolated 1-second 4H candle-close countdown leaf state (zero root recompositions).
 */
data class CandleCountdownState(
    val formattedHms: String = "--:--:--",
    val progressFraction: Float = 0f,
    val timeframeLabel: String = "4H"
)

data class AuthUiState(
    val isAuthenticated: Boolean = false,
    val currentUserEmail: String? = null,
    val savedEmailHint: String = "",
    val biometricEnrolledEmail: String? = null,
    val biometricEnabledForUser: Boolean = true,
    val authError: String? = null,
    val isAuthenticating: Boolean = false
)

data class CoinPerformanceRow(
    val symbol: String,
    val isActivated: Boolean,
    val closedTrades: Int,
    val openTrades: Int,
    val wins: Int,
    val netPips: Double,
    val avgRR: Double,
    val latestScore: Double,
    val latestConfidence: Double,
    val latestDirection: TradeDirection
)

data class PerformanceSummary(
    val totalClosed: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val winRatePct: Double = 0.0,
    val netRealizedPips: Double = 0.0,
    val openUnrealizedPips: Double = 0.0,
    val avgRR: Double = 0.0,
    val cumulativePipCurve: List<Double> = emptyList(),
    val perCoinRows: List<CoinPerformanceRow> = emptyList()
)

data class EfpUiState(
    val auth: AuthUiState = AuthUiState(),
    val currentTab: AppTab = AppTab.SCANNER,
    val selectedCoinSymbol: String? = null,
    val config: EfpConfig = EfpConfig(),
    val isScanning: Boolean = false,
    val isOfflineFallback: Boolean = false,
    val errorMessage: String? = null,
    val dataSource: String = "BINANCE LIVE",
    val lastScanAtMs: Long = 0L,
    val analyses: List<CoinAnalysis> = emptyList(),
    val filteredAnalyses: List<CoinAnalysis> = emptyList(),
    val activatedSymbols: Set<String> = emptySet(),
    val openPositions: List<TradePositionEntity> = emptyList(),
    val closedPositions: List<TradePositionEntity> = emptyList(),
    val predictionAudits: List<PredictionAuditEntity> = emptyList(),
    val performance: PerformanceSummary = PerformanceSummary(),
    val isSendingWebhook: Boolean = false,
    val directionFilter: DirectionFilter = DirectionFilter.ALL,
    val gradeFilter: GradeFilter = GradeFilter.ALL,
    val rsiDivOnly: Boolean = false,
    val activatedOnly: Boolean = false,
    val sortOption: SortOption = SortOption.EFP_RANK,
    val botMood: BotMood = BotMood.SCAN,
    val botHeadline: String = "JSONIC TRADER // 4H LIVE",
    val botMessage: String = "Syncing 20 high-liquidity 4H pairs via Elliott Wave Neural Engine...",
    val snackbarEvent: String? = null
) {
    val selectedAnalysis: CoinAnalysis?
        get() = selectedCoinSymbol?.let { sym -> analyses.firstOrNull { it.pair.symbol == sym } }

    val classALongCount: Int
        get() = analyses.count { it.grade == SetupGrade.CLASS_A && it.tradeLevels?.direction == TradeDirection.LONG }

    val classAShortCount: Int
        get() = analyses.count { it.grade == SetupGrade.CLASS_A && it.tradeLevels?.direction == TradeDirection.SHORT }

    val topPair: CoinAnalysis?
        get() = analyses.firstOrNull()
}

private data class InternalState(
    val auth: AuthUiState = AuthUiState(),
    val currentTab: AppTab = AppTab.SCANNER,
    val selectedCoinSymbol: String? = null,
    val config: EfpConfig = EfpConfig(),
    val isScanning: Boolean = false,
    val isOfflineFallback: Boolean = false,
    val errorMessage: String? = null,
    val dataSource: String = "Connecting...",
    val lastScanAtMs: Long = 0L,
    val analyses: List<CoinAnalysis> = emptyList(),
    val isSendingWebhook: Boolean = false,
    val directionFilter: DirectionFilter = DirectionFilter.ALL,
    val gradeFilter: GradeFilter = GradeFilter.ALL,
    val rsiDivOnly: Boolean = false,
    val activatedOnly: Boolean = false,
    val sortOption: SortOption = SortOption.EFP_RANK,
    val botMood: BotMood = BotMood.SCAN,
    val botHeadline: String = "JSONIC TRADER // 4H LIVE",
    val botMessage: String = "Scanning 20 top-liquidity 4H pairs for Elliott Wave setups...",
    val snackbarEvent: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class EfpMainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = EfpDatabase.getInstance(application)
    private val repository = EfpRepository(database)
    private val sessionStore = AuthSessionStore(application)

    private val activeEmailFlow = MutableStateFlow<String?>(null)
    private val internal = MutableStateFlow(
        InternalState(
            auth = AuthUiState(
                isAuthenticated = false,
                currentUserEmail = null,
                savedEmailHint = sessionStore.lastEmail,
                biometricEnrolledEmail = sessionStore.biometricEmail
            )
        )
    )

    private val _countdownState = MutableStateFlow(CandleCountdownState())
    val countdownState: StateFlow<CandleCountdownState> = _countdownState.asStateFlow()

    private val userPositionsFlow = activeEmailFlow.flatMapLatest { email ->
        if (email.isNullOrBlank()) flowOf(emptyList()) else repository.observePositions(email)
    }

    private val userActivationsFlow = activeEmailFlow.flatMapLatest { email ->
        if (email.isNullOrBlank()) flowOf(emptyList()) else repository.observeActivations(email)
    }

    val uiState: StateFlow<EfpUiState> = combine(
        internal,
        userPositionsFlow,
        userActivationsFlow,
        repository.predictionAudits
    ) { state, allPositions, activations, audits ->
        val activeSet = activations.filter { it.isActivated }.map { it.symbol }.toSet()
        val openList = allPositions.filter { !it.status.isClosed }
        val closedList = allPositions.filter { it.status.isClosed }
            .sortedByDescending { it.closedAtMs ?: it.openedAtMs }

        val filtered = applyFiltersAndSort(
            analyses = state.analyses,
            activeSet = activeSet,
            directionFilter = state.directionFilter,
            gradeFilter = state.gradeFilter,
            rsiDivOnly = state.rsiDivOnly,
            activatedOnly = state.activatedOnly,
            sortOption = state.sortOption
        )

        val perf = buildPerformanceSummary(
            openPositions = openList,
            closedPositions = closedList,
            analyses = state.analyses,
            activeSet = activeSet,
            config = state.config
        )

        EfpUiState(
            auth = state.auth,
            currentTab = state.currentTab,
            selectedCoinSymbol = state.selectedCoinSymbol,
            config = state.config,
            isScanning = state.isScanning,
            isOfflineFallback = state.isOfflineFallback,
            errorMessage = state.errorMessage,
            dataSource = state.dataSource,
            lastScanAtMs = state.lastScanAtMs,
            analyses = state.analyses,
            filteredAnalyses = filtered,
            activatedSymbols = activeSet,
            openPositions = openList,
            closedPositions = closedList,
            predictionAudits = audits,
            performance = perf,
            isSendingWebhook = state.isSendingWebhook,
            directionFilter = state.directionFilter,
            gradeFilter = state.gradeFilter,
            rsiDivOnly = state.rsiDivOnly,
            activatedOnly = state.activatedOnly,
            sortOption = state.sortOption,
            botMood = state.botMood,
            botHeadline = state.botHeadline,
            botMessage = state.botMessage,
            snackbarEvent = state.snackbarEvent
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = EfpUiState()
    )

    init {
        viewModelScope.launch {
            // Check if a saved account exists to offer biometric quick-unlock hint on Login screen
            val recent = repository.getMostRecentAccount()
            val bioEmail = sessionStore.biometricEmail
                ?: recent?.takeIf { it.biometricEnabled }?.email
            val hintEmail = sessionStore.lastEmail.ifBlank { recent?.email.orEmpty() }
            internal.update {
                it.copy(
                    auth = it.auth.copy(
                        savedEmailHint = hintEmail,
                        biometricEnrolledEmail = bioEmail
                    )
                )
            }
        }
        start4hCandleCountdownLoop()
        startLiveTickerLoop()
    }

    fun authenticateWithEmail(email: String, passcode: String, enableBiometric: Boolean = true) {
        viewModelScope.launch {
            internal.update { it.copy(auth = it.auth.copy(isAuthenticating = true, authError = null)) }
            when (val res = repository.authenticateOrRegister(email, passcode, enableBiometric)) {
                is AuthResult.Error -> {
                    internal.update {
                        it.copy(
                            auth = it.auth.copy(
                                isAuthenticating = false,
                                authError = res.message
                            )
                        )
                    }
                }
                is AuthResult.Success -> {
                    completeLogin(
                        email = res.account.email,
                        biometricEnabled = res.account.biometricEnabled,
                        welcomeNote = if (res.isNewAccount) {
                            "Profile created for ${res.account.email}"
                        } else {
                            "Welcome back, ${res.account.email}"
                        }
                    )
                }
            }
        }
    }

    fun authenticateViaBiometricSuccess() {
        val targetEmail = internal.value.auth.biometricEnrolledEmail
            ?: sessionStore.biometricEmail
            ?: return
        viewModelScope.launch {
            val acc = repository.touchBiometricLogin(targetEmail)
            if (acc != null) {
                completeLogin(
                    email = acc.email,
                    biometricEnabled = acc.biometricEnabled,
                    welcomeNote = "Biometric unlock verified • ${acc.email}"
                )
            } else {
                internal.update {
                    it.copy(auth = it.auth.copy(authError = "Account not found. Sign in with Email & PIN."))
                }
            }
        }
    }

    fun clearAuthError() {
        internal.update { it.copy(auth = it.auth.copy(authError = null)) }
    }

    fun toggleBiometricForCurrentUser(enabled: Boolean) {
        val email = activeEmailFlow.value ?: return
        viewModelScope.launch {
            repository.setBiometricEnabled(email, enabled)
            sessionStore.biometricEmail = if (enabled) email else null
            internal.update {
                it.copy(
                    auth = it.auth.copy(
                        biometricEnabledForUser = enabled,
                        biometricEnrolledEmail = if (enabled) email else null
                    ),
                    snackbarEvent = if (enabled) "Fingerprint quick-login enabled for $email" else "Fingerprint quick-login disabled"
                )
            }
        }
    }

    fun signOut() {
        val lastEmail = activeEmailFlow.value ?: sessionStore.lastEmail
        sessionStore.activeSessionEmail = null
        activeEmailFlow.value = null
        internal.update {
            it.copy(
                auth = it.auth.copy(
                    isAuthenticated = false,
                    currentUserEmail = null,
                    savedEmailHint = lastEmail,
                    biometricEnrolledEmail = sessionStore.biometricEmail,
                    authError = null
                ),
                selectedCoinSymbol = null,
                currentTab = AppTab.SCANNER
            )
        }
    }

    private suspend fun completeLogin(email: String, biometricEnabled: Boolean, welcomeNote: String) {
        sessionStore.lastEmail = email
        sessionStore.activeSessionEmail = email
        if (biometricEnabled) {
            sessionStore.biometricEmail = email
        }
        activeEmailFlow.value = email

        val savedCfg = repository.getConfigOnce(email)?.toDomainConfig() ?: EfpConfig()
        ClassAAlertScheduler.schedule(getApplication(), savedCfg.backgroundClassAAlertsEnabled)

        val existingActivations = repository.observeActivations(email).firstOrNull().orEmpty()
        if (existingActivations.isEmpty()) {
            repository.toggleCoinActivation(email, "BTC/USDT")
            repository.toggleCoinActivation(email, "ETH/USDT")
            repository.toggleCoinActivation(email, "SOL/USDT")
        }

        internal.update {
            it.copy(
                auth = AuthUiState(
                    isAuthenticated = true,
                    currentUserEmail = email,
                    savedEmailHint = email,
                    biometricEnrolledEmail = sessionStore.biometricEmail,
                    biometricEnabledForUser = biometricEnabled,
                    authError = null,
                    isAuthenticating = false
                ),
                config = savedCfg,
                snackbarEvent = welcomeNote
            )
        }
        forceRescan(reason = "4H Neural Scan initialized")
    }

    fun onAppResumed() {
        val email = activeEmailFlow.value ?: return
        viewModelScope.launch {
            val replay = repository.replayOpenPositionsWith15mCandles(email)
            announceReplaySummary(replay, prefix = "15m Sync")
        }
    }

    private fun start4hCandleCountdownLoop() {
        viewModelScope.launch {
            var lastAutoRefreshBucket = -1L
            val intervalMs = Timeframe.H4.intervalMs
            while (isActive) {
                val now = System.currentTimeMillis()
                val currentBucket = now / intervalMs
                val nextCloseMs = (currentBucket + 1L) * intervalMs
                val remainingMs = (nextCloseMs - now).coerceAtLeast(0L)
                val elapsedFrac = (1.0 - remainingMs.toDouble() / intervalMs.toDouble()).toFloat().coerceIn(0f, 1f)

                _countdownState.value = CandleCountdownState(
                    formattedHms = formatDurationHms(remainingMs),
                    progressFraction = elapsedFrac,
                    timeframeLabel = "4H"
                )

                if (lastAutoRefreshBucket != -1L && currentBucket > lastAutoRefreshBucket && activeEmailFlow.value != null) {
                    delay(3_000L)
                    forceRescan(reason = "4H candle closed — Elliott counts updated")
                }
                lastAutoRefreshBucket = currentBucket
                delay(1_000L)
            }
        }
    }

    private fun startLiveTickerLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                val email = activeEmailFlow.value ?: continue
                val currentAnalyses = internal.value.analyses
                if (currentAnalyses.isEmpty() || internal.value.isScanning || internal.value.isOfflineFallback) continue

                val tickers = repository.fetchLiveTickers(internal.value.config)
                if (tickers.isEmpty()) continue

                val livePrices = tickers.mapValues { it.value.lastPrice }
                val replaySummary = repository.evaluateOpenPositions(email, livePrices)

                val updatedAnalyses = currentAnalyses.map { item ->
                    val tk = tickers[item.pair.symbol] ?: return@map item
                    val updatedCandles = if (item.candles.isNotEmpty()) {
                        val last = item.candles.last()
                        val updatedLast = last.copy(
                            close = tk.lastPrice,
                            high = maxOf(last.high, tk.lastPrice),
                            low = minOf(last.low, tk.lastPrice)
                        )
                        item.candles.dropLast(1) + updatedLast
                    } else item.candles

                    item.copy(
                        lastPrice = tk.lastPrice,
                        change24hPct = tk.change24hPct,
                        volume24hUsd = tk.volume24hUsd,
                        candles = updatedCandles
                    )
                }

                internal.update { it.copy(analyses = updatedAnalyses) }
                announceReplaySummary(replaySummary, prefix = "Live")
            }
        }
    }

    fun forceRescan(reason: String = "Manual 4H scan") {
        val email = activeEmailFlow.value
        viewModelScope.launch {
            val cfg = internal.value.config
            val count = Top20Pairs.resolveWatchlist(cfg.customWatchlistCsv, cfg.disabledWatchlistCsv).size
            internal.update {
                it.copy(
                    isScanning = true,
                    errorMessage = null,
                    botMood = BotMood.SCAN,
                    botHeadline = "SCANNING $count PAIRS // 4H",
                    botMessage = "$reason..."
                )
            }

            val replay = repository.replayOpenPositionsWith15mCandles(email)
            val batch = repository.scanAll4hWatchlist(cfg)
            val top = batch.analyses.firstOrNull()
            if (top == null) {
                internal.update {
                    it.copy(
                        isScanning = false,
                        errorMessage = "Unable to sync 4H data. Tap RESCAN.",
                        dataSource = "OFFLINE",
                        botMood = BotMood.BEAR,
                        botHeadline = "FEED INTERRUPTED",
                        botMessage = "Check connectivity and tap RESCAN."
                    )
                }
                return@launch
            }

            val (mood, headline, msg) = computeBotCommentary(top, batch.succeededCount, batch.isOfflineFallback)

            internal.update {
                it.copy(
                    isScanning = false,
                    isOfflineFallback = batch.isOfflineFallback,
                    errorMessage = if (batch.isOfflineFallback) {
                        "Live exchanges unreachable — showing Offline 4H Simulation. Tap RESCAN when online."
                    } else null,
                    dataSource = batch.primarySource,
                    lastScanAtMs = batch.scannedAtMs,
                    analyses = batch.analyses,
                    botMood = mood,
                    botHeadline = headline,
                    botMessage = msg
                )
            }
            announceReplaySummary(replay, prefix = "15m Sync")
        }
    }

    fun sendTestWebhook(analysis: CoinAnalysis) {
        val url = internal.value.config.webhookUrl
        viewModelScope.launch {
            internal.update { it.copy(isSendingWebhook = true) }
            val result = repository.sendTestWebhook(url, analysis)
            internal.update {
                it.copy(
                    isSendingWebhook = false,
                    snackbarEvent = result.message
                )
            }
        }
    }

    fun addCustomWatchlistSymbol(rawSymbol: String) {
        val pair = Top20Pairs.createCustomPair(rawSymbol)
        if (pair == null) {
            internal.update { it.copy(snackbarEvent = "Invalid symbol (use e.g. DOGE/USDT or FET)") }
            return
        }
        val cfg = internal.value.config
        val existing = cfg.customWatchlistCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        val disabled = cfg.disabledWatchlistCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        disabled.remove(pair.symbol)
        if (Top20Pairs.ALL.none { it.symbol == pair.symbol }) {
            existing.add(pair.symbol)
        }
        val updated = cfg.copy(
            customWatchlistCsv = existing.joinToString(","),
            disabledWatchlistCsv = disabled.joinToString(",")
        )
        updateEfpConfig(updated)
        forceRescan("Added ${pair.symbol} to 4H watchlist")
    }

    private fun announceReplaySummary(summary: ReplayBatchSummary, prefix: String) {
        when {
            summary.settledEvents.isNotEmpty() -> {
                val ev = summary.settledEvents.first()
                val mood = if (ev.status.isWin) BotMood.BULL else BotMood.BEAR
                val msg = "[$prefix] ${ev.symbol} ${ev.status.label}: ${PipCalculator.formatPips(ev.pips)} (${PipCalculator.formatPct(ev.pct)})"
                internal.update {
                    it.copy(
                        botMood = mood,
                        botHeadline = if (ev.status.isWin) "TARGET / BE LOGGED" else "STOP TRIGGERED // LOGGED",
                        botMessage = msg,
                        snackbarEvent = msg
                    )
                }
            }
            summary.breakevenArmedSymbols.isNotEmpty() -> {
                val sym = summary.breakevenArmedSymbols.first()
                val msg = "[$prefix] $sym hit TP1! Auto-Breakeven stop armed at Entry."
                internal.update {
                    it.copy(
                        botMood = BotMood.BULL,
                        botHeadline = "TP1 HIT // BREAKEVEN ARMED",
                        botMessage = msg,
                        snackbarEvent = msg
                    )
                }
            }
            summary.tp2HitSymbols.isNotEmpty() -> {
                val sym = summary.tp2HitSymbols.first()
                val msg = "[$prefix] $sym reached TP2 (0.618 Golden Zone)!"
                internal.update {
                    it.copy(
                        botMood = BotMood.BULL,
                        botHeadline = "TP2 MILESTONE // $sym",
                        botMessage = msg,
                        snackbarEvent = msg
                    )
                }
            }
            summary.verifiedPredictionsCount > 0 -> {
                internal.update {
                    it.copy(
                        snackbarEvent = "[$prefix] Verified ${summary.verifiedPredictionsCount} live 4H prediction(s) hit target!"
                    )
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        internal.update { it.copy(currentTab = tab, selectedCoinSymbol = null) }
    }

    fun openCoinInspector(symbol: String) {
        internal.update { it.copy(selectedCoinSymbol = symbol) }
    }

    fun closeCoinInspector() {
        internal.update { it.copy(selectedCoinSymbol = null) }
    }

    fun setDirectionFilter(filter: DirectionFilter) {
        internal.update { it.copy(directionFilter = filter) }
    }

    fun setGradeFilter(filter: GradeFilter) {
        internal.update { it.copy(gradeFilter = filter) }
    }

    fun toggleRsiDivFilter() {
        internal.update { it.copy(rsiDivOnly = !it.rsiDivOnly) }
    }

    fun toggleActivatedOnlyFilter() {
        internal.update { it.copy(activatedOnly = !it.activatedOnly) }
    }

    fun setSortOption(option: SortOption) {
        internal.update { it.copy(sortOption = option) }
    }

    fun toggleCoinActivation(symbol: String) {
        val email = activeEmailFlow.value ?: return
        viewModelScope.launch {
            val isNowActive = repository.toggleCoinActivation(email, symbol)
            val msg = if (isNowActive) "$symbol activated in Active Lab" else "$symbol removed from Active Lab"
            internal.update { it.copy(snackbarEvent = msg) }
        }
    }

    fun confirmTradePosition(analysis: CoinAnalysis) {
        val email = activeEmailFlow.value ?: return
        viewModelScope.launch {
            val autoBe = internal.value.config.autoBreakevenOnTp1
            val created = repository.confirmPosition(email, analysis, autoBreakevenOnTp1 = autoBe)
            if (created != null) {
                val dir = created.direction.name
                val beTag = if (autoBe) " (TP1 Auto-BE ON)" else ""
                val msg = "Confirmed $dir on ${created.symbol} @ ${PipCalculator.formatPriceForPair(created.entryPrice, analysis.pair)}$beTag"
                internal.update {
                    it.copy(
                        botMood = if (created.direction == TradeDirection.LONG) BotMood.BULL else BotMood.BEAR,
                        botHeadline = "POSITION CONFIRMED // LIVE PIPS",
                        botMessage = msg,
                        snackbarEvent = msg
                    )
                }
            }
        }
    }

    fun closeTradeManually(position: TradePositionEntity, forcedStatus: TradeStatus? = null) {
        viewModelScope.launch {
            val livePx = internal.value.analyses
                .firstOrNull { it.pair.symbol == position.symbol }
                ?.lastPrice
                ?: position.currentOrClosePrice

            val event = repository.closePositionManually(position, livePx, forcedStatus)
            val msg = "Logged ${event.symbol} (${event.status.label}): ${PipCalculator.formatPips(event.pips)} | ${PipCalculator.formatPct(event.pct)}"
            internal.update {
                it.copy(
                    botMood = if (event.status.isWin) BotMood.BULL else BotMood.BEAR,
                    botHeadline = if (event.status.isWin) "PROFIT LOGGED // SAVED" else "LOSS LOGGED // SAVED",
                    botMessage = msg,
                    snackbarEvent = msg
                )
            }
        }
    }

    fun deleteTradeRecord(id: Long) {
        viewModelScope.launch { repository.deleteTrade(id) }
    }

    fun clearClosedTradeHistory() {
        val email = activeEmailFlow.value ?: return
        viewModelScope.launch {
            repository.clearClosedHistory(email)
            internal.update { it.copy(snackbarEvent = "Closed trade journal cleared") }
        }
    }

    fun updateEfpConfig(newConfig: EfpConfig) {
        val email = activeEmailFlow.value
        val current = internal.value.analyses
        val recomputed = current.map { existing ->
            val dailyCandles = repository.getCachedDailyCandles(existing.pair.symbol)
            EfpQuantEngine.analyze(
                pair = existing.pair,
                timeframe = Timeframe.H4,
                candles = existing.candles,
                change24hPct = existing.change24hPct,
                volume24hUsd = existing.volume24hUsd,
                config = newConfig,
                dailyCandles = dailyCandles,
                dataSource = existing.dataSource,
                nowMs = System.currentTimeMillis()
            )
        }.sortedWith(EfpQuantEngine.MULTI_KEY_COMPARATOR)

        ClassAAlertScheduler.schedule(getApplication(), newConfig.backgroundClassAAlertsEnabled)

        internal.update {
            it.copy(
                config = newConfig,
                analyses = recomputed,
                snackbarEvent = "Calibrated 4H (${newConfig.pivotMode.label} • scale=${String.format(Locale.US, "%.2f", newConfig.slopeScale4h)})"
            )
        }
        if (email != null) {
            viewModelScope.launch {
                repository.saveConfig(email, newConfig)
            }
        }
    }

    fun showMessage(msg: String) {
        internal.update { it.copy(snackbarEvent = msg) }
    }

    fun consumeSnackbar() {
        internal.update { it.copy(snackbarEvent = null) }
    }

    private fun computeBotCommentary(
        top: CoinAnalysis,
        count: Int,
        offline: Boolean
    ): Triple<BotMood, String, String> {
        val dir = top.tradeLevels?.direction ?: TradeDirection.NEUTRAL
        val confInt = top.reliability.confidenceScore.toInt()
        val macroTag = top.macroDaily.badgeLabel
        val phaseTag = top.waveContext.phase.shortLabel
        val prefix = if (offline) "[SIM] " else ""
        return when {
            top.buyAlertCond && top.grade == SetupGrade.CLASS_A -> Triple(
                BotMood.BULL,
                "${prefix}CLASS A LONG // ${top.pair.base} ($confInt% CONF)",
                "${top.pair.symbol} 4H • ${top.elliottAudit.structureType.shortLabel} • $macroTag"
            )
            top.sellAlertCond && top.grade == SetupGrade.CLASS_A -> Triple(
                BotMood.BEAR,
                "${prefix}CLASS A SHORT // ${top.pair.base} ($confInt% CONF)",
                "${top.pair.symbol} 4H • ${top.elliottAudit.structureType.shortLabel} • $macroTag"
            )
            top.waveContext.phase == WavePositionPhase.MID_WAVE_TRIGGERED -> Triple(
                if (dir == TradeDirection.LONG) BotMood.BULL else BotMood.BEAR,
                "${prefix}MID-WAVE ACTIVE // ${top.pair.base} ($confInt%)",
                "${top.pair.symbol} 4H trigger live (${top.waveContext.status.label}) • $macroTag"
            )
            else -> Triple(
                BotMood.SCAN,
                "${prefix}JSONIC 4H ENGINE // $count PAIRS",
                "Lead ${top.pair.symbol} (${dir.name} • ${top.reliability.badgeText} • $phaseTag)"
            )
        }
    }

    private fun applyFiltersAndSort(
        analyses: List<CoinAnalysis>,
        activeSet: Set<String>,
        directionFilter: DirectionFilter,
        gradeFilter: GradeFilter,
        rsiDivOnly: Boolean,
        activatedOnly: Boolean,
        sortOption: SortOption
    ): List<CoinAnalysis> {
        val filtered = analyses.filter { item ->
            val dirOk = when (directionFilter) {
                DirectionFilter.ALL -> true
                DirectionFilter.LONG -> item.tradeLevels?.direction == TradeDirection.LONG
                DirectionFilter.SHORT -> item.tradeLevels?.direction == TradeDirection.SHORT
            }
            val gradeOk = when (gradeFilter) {
                GradeFilter.ALL -> true
                GradeFilter.CLASS_A_AND_B -> item.grade == SetupGrade.CLASS_A || item.grade == SetupGrade.CLASS_B
                GradeFilter.CLASS_A_ONLY -> item.grade == SetupGrade.CLASS_A
            }
            val divOk = !rsiDivOnly || item.hasRsiDivergence
            val actOk = !activatedOnly || activeSet.contains(item.pair.symbol)
            dirOk && gradeOk && divOk && actOk
        }

        return when (sortOption) {
            SortOption.EFP_RANK -> filtered.sortedWith(EfpQuantEngine.MULTI_KEY_COMPARATOR)
            SortOption.SCORE -> filtered.sortedByDescending { it.score.totalScore }
            SortOption.RR_TP1 -> filtered.sortedByDescending { it.tradeLevels?.rr1 ?: 0.0 }
            SortOption.VOLUME -> filtered.sortedByDescending { it.volume24hUsd }
        }
    }

    private fun buildPerformanceSummary(
        openPositions: List<TradePositionEntity>,
        closedPositions: List<TradePositionEntity>,
        analyses: List<CoinAnalysis>,
        activeSet: Set<String>,
        config: EfpConfig
    ): PerformanceSummary {
        val wins = closedPositions.count { it.status.isWin }
        val losses = closedPositions.size - wins
        val winRate = if (closedPositions.isNotEmpty()) wins * 100.0 / closedPositions.size else 0.0
        val netRealized = closedPositions.sumOf { it.realizedPips }
        val openUnrealized = openPositions.sumOf { it.realizedPips }
        val avgRR = if (closedPositions.isNotEmpty()) {
            closedPositions.map { it.realizedRR }.average()
        } else 0.0

        val curve = mutableListOf<Double>()
        var running = 0.0
        closedPositions.sortedBy { it.closedAtMs ?: it.openedAtMs }.forEach { trade ->
            running += trade.realizedPips
            curve.add(running)
        }

        val analysisBySym = analyses.associateBy { it.pair.symbol }
        val roster = Top20Pairs.resolveWatchlist(config.customWatchlistCsv, config.disabledWatchlistCsv)
        val perCoin = roster.map { pair ->
            val closedForCoin = closedPositions.filter { it.symbol == pair.symbol }
            val openForCoin = openPositions.filter { it.symbol == pair.symbol }
            val an = analysisBySym[pair.symbol]
            CoinPerformanceRow(
                symbol = pair.symbol,
                isActivated = activeSet.contains(pair.symbol),
                closedTrades = closedForCoin.size,
                openTrades = openForCoin.size,
                wins = closedForCoin.count { it.status.isWin },
                netPips = closedForCoin.sumOf { it.realizedPips } + openForCoin.sumOf { it.realizedPips },
                avgRR = if (closedForCoin.isNotEmpty()) closedForCoin.map { it.realizedRR }.average() else 0.0,
                latestScore = an?.score?.totalScore ?: 0.0,
                latestConfidence = an?.reliability?.confidenceScore ?: 0.0,
                latestDirection = an?.tradeLevels?.direction ?: TradeDirection.NEUTRAL
            )
        }

        return PerformanceSummary(
            totalClosed = closedPositions.size,
            wins = wins,
            losses = losses,
            winRatePct = winRate,
            netRealizedPips = netRealized,
            openUnrealizedPips = openUnrealized,
            avgRR = avgRR,
            cumulativePipCurve = curve,
            perCoinRows = perCoin
        )
    }

    private fun formatDurationHms(ms: Long): String {
        val totalSec = ms / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }
}
