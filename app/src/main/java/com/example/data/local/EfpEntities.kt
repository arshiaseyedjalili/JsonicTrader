package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.quant.EfpConfig
import com.example.quant.PivotMode
import com.example.quant.TradeDirection

@Entity(tableName = "user_accounts")
data class UserAccountEntity(
    @PrimaryKey val email: String,
    val passcodeSalt: String,
    val passcodeHash: String,
    val biometricEnabled: Boolean = true,
    val createdAtMs: Long,
    val lastLoginAtMs: Long
)

enum class TradeStatus(val label: String, val isClosed: Boolean, val isWin: Boolean) {
    OPEN("OPEN", false, false),
    WIN_TP1("WIN • TP1", true, true),
    WIN_TP2("WIN • TP2", true, true),
    WIN_TP3("WIN • TP3", true, true),
    BREAKEVEN_AFTER_TP1("BE • TP1 LOCKED", true, true),
    LOSS_SL1("LOSS • SL1", true, false),
    LOSS_INV("LOSS • INV", true, false),
    CLOSED_PROFIT("WIN • MANUAL", true, true),
    CLOSED_LOSS("LOSS • MANUAL", true, false)
}

@Entity(tableName = "trade_positions")
data class TradePositionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userEmail: String = "",
    val symbol: String,
    val timeframeCode: String = "4h",
    val directionName: String,
    val statusName: String,
    val entryPrice: Double,
    val sl1Price: Double,
    val effectiveStopPrice: Double,
    val hardInvalidationPrice: Double,
    val tp1Price: Double,
    val tp2Price: Double,
    val tp3Price: Double,
    val currentOrClosePrice: Double,
    val pipSize: Double,
    val realizedPips: Double,
    val realizedPct: Double,
    val realizedRR: Double,
    val efpScore: Double,
    val patternLabel: String,
    val gradeLabel: String,
    val tp1Reached: Boolean = false,
    val tp2Reached: Boolean = false,
    val breakevenArmed: Boolean = false,
    val autoBreakevenEnabled: Boolean = true,
    val openedAtMs: Long,
    val lastEvaluatedAtMs: Long = openedAtMs,
    val closedAtMs: Long? = null
) {
    val direction: TradeDirection
        get() = runCatching { TradeDirection.valueOf(directionName) }.getOrDefault(TradeDirection.LONG)

    val status: TradeStatus
        get() = runCatching { TradeStatus.valueOf(statusName) }.getOrDefault(TradeStatus.OPEN)
}

enum class PredictionAuditOutcome(val label: String, val isResolved: Boolean, val isAccurate: Boolean) {
    TRACKING("TRACKING", false, false),
    VERIFIED_TP1("HIT TP1+", true, true),
    VERIFIED_TP2("HIT TP2+", true, true),
    VERIFIED_TP3("HIT TP3", true, true),
    FAILED_SL("HIT SL1", true, false),
    FAILED_INV("INVALIDATED", true, false)
}

@Entity(tableName = "prediction_audits")
data class PredictionAuditEntity(
    @PrimaryKey val auditKey: String,
    val symbol: String,
    val timeframeCode: String = "4h",
    val directionName: String,
    val p5TimestampMs: Long,
    val triggerPrice: Double,
    val sl1Price: Double,
    val hardInvalidationPrice: Double,
    val tp1Price: Double,
    val tp2Price: Double,
    val tp3Price: Double,
    val efpScore: Double,
    val confidenceAtTrigger: Double,
    val outcomeName: String = PredictionAuditOutcome.TRACKING.name,
    val maxFavorablePct: Double = 0.0,
    val createdAtMs: Long,
    val lastCheckedAtMs: Long = createdAtMs,
    val resolvedAtMs: Long? = null
) {
    val direction: TradeDirection
        get() = runCatching { TradeDirection.valueOf(directionName) }.getOrDefault(TradeDirection.LONG)

    val outcome: PredictionAuditOutcome
        get() = runCatching { PredictionAuditOutcome.valueOf(outcomeName) }.getOrDefault(PredictionAuditOutcome.TRACKING)
}

/**
 * Immutable non-repainting structural signal lock per symbol.
 * Guarantees an active 4H setup's direction, entry, SL1, Hard Inv, and TP1-TP3
 * do not flicker or mutate across live rescans until invalidated or TP2 is reached.
 */
@Entity(tableName = "signal_locks")
data class SignalLockEntity(
    @PrimaryKey val symbol: String,
    val directionName: String,
    val gradeName: String,
    val patternName: String,
    val p5TimestampMs: Long,
    val entryPrice: Double,
    val sl1Price: Double,
    val hardInvalidationPrice: Double,
    val tp1Price: Double,
    val tp2Price: Double,
    val tp3Price: Double,
    val lockedScore: Double,
    val lockedAtMs: Long
) {
    val direction: TradeDirection
        get() = runCatching { TradeDirection.valueOf(directionName) }.getOrDefault(TradeDirection.LONG)
}

@Entity(
    tableName = "coin_activations",
    primaryKeys = ["userEmail", "symbol"]
)
data class CoinActivationEntity(
    val userEmail: String,
    val symbol: String,
    val isActivated: Boolean,
    val activatedAtMs: Long
)

@Entity(tableName = "efp_config")
data class EfpConfigEntity(
    @PrimaryKey val userEmail: String,
    val pivotModeName: String = PivotMode.SWING_BARS.name,
    val pivotLeft: Int = 5,
    val pivotRight: Int = 5,
    val formingW5MinRight: Int = 2,
    val atrZigZagMultiplier: Double = 2.0,
    val slopeScale4h: Double = 2.20,
    val minPowerDiffPct: Double = 15.0,
    val przTolPct: Double = 2.5,
    val rsiLen: Int = 14,
    val rsiSigLen: Int = 14,
    val atrLen: Int = 14,
    val weightElliott: Double = 25.0,
    val weightFibPrz: Double = 25.0,
    val weightLegPower: Double = 30.0,
    val weightMomentum: Double = 20.0,
    val autoBreakevenOnTp1: Boolean = true,
    val backgroundClassAAlertsEnabled: Boolean = false,
    val webhookUrl: String = "",
    val customWatchlistCsv: String = "",
    val disabledWatchlistCsv: String = ""
) {
    fun toDomainConfig(): EfpConfig = EfpConfig(
        pivotMode = runCatching { PivotMode.valueOf(pivotModeName) }.getOrDefault(PivotMode.SWING_BARS),
        pivotLeft = pivotLeft,
        pivotRight = pivotRight,
        formingW5MinRight = formingW5MinRight,
        atrZigZagMultiplier = atrZigZagMultiplier,
        slopeScale4h = slopeScale4h,
        minPowerDiffPct = minPowerDiffPct,
        przTolPct = przTolPct,
        rsiLen = rsiLen,
        rsiSigLen = rsiSigLen,
        atrLen = atrLen,
        weightElliott = weightElliott,
        weightFibPrz = weightFibPrz,
        weightLegPower = weightLegPower,
        weightMomentum = weightMomentum,
        autoBreakevenOnTp1 = autoBreakevenOnTp1,
        backgroundClassAAlertsEnabled = backgroundClassAAlertsEnabled,
        webhookUrl = webhookUrl,
        customWatchlistCsv = customWatchlistCsv,
        disabledWatchlistCsv = disabledWatchlistCsv
    )
}
