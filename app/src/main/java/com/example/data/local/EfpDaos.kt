package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserAccountDao {
    @Query("SELECT * FROM user_accounts WHERE email = :email LIMIT 1")
    suspend fun findByEmail(email: String): UserAccountEntity?

    @Query("SELECT * FROM user_accounts ORDER BY lastLoginAtMs DESC LIMIT 1")
    suspend fun getMostRecentAccount(): UserAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: UserAccountEntity)

    @Query("UPDATE user_accounts SET lastLoginAtMs = :ts WHERE email = :email")
    suspend fun updateLastLogin(email: String, ts: Long)

    @Query("UPDATE user_accounts SET biometricEnabled = :enabled WHERE email = :email")
    suspend fun updateBiometricEnabled(email: String, enabled: Boolean)
}

@Dao
interface TradePositionDao {
    @Query("SELECT * FROM trade_positions WHERE userEmail = :userEmail ORDER BY openedAtMs DESC")
    fun observeAllPositions(userEmail: String): Flow<List<TradePositionEntity>>

    @Query("SELECT * FROM trade_positions WHERE userEmail = :userEmail AND statusName = 'OPEN'")
    suspend fun getOpenPositionsOnce(userEmail: String): List<TradePositionEntity>

    @Query("SELECT * FROM trade_positions WHERE statusName = 'OPEN'")
    suspend fun getAllUsersOpenPositionsOnce(): List<TradePositionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPosition(position: TradePositionEntity): Long

    @Update
    suspend fun updatePosition(position: TradePositionEntity)

    @Query("DELETE FROM trade_positions WHERE id = :id")
    suspend fun deletePositionById(id: Long)

    @Query("DELETE FROM trade_positions WHERE userEmail = :userEmail AND statusName != 'OPEN'")
    suspend fun clearClosedHistory(userEmail: String)
}

@Dao
interface CoinActivationDao {
    @Query("SELECT * FROM coin_activations WHERE userEmail = :userEmail")
    fun observeAllActivations(userEmail: String): Flow<List<CoinActivationEntity>>

    @Query("SELECT * FROM coin_activations WHERE userEmail = :userEmail AND symbol = :symbol LIMIT 1")
    suspend fun getActivation(userEmail: String, symbol: String): CoinActivationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActivation(entity: CoinActivationEntity)
}

@Dao
interface EfpConfigDao {
    @Query("SELECT * FROM efp_config WHERE userEmail = :userEmail LIMIT 1")
    fun observeConfig(userEmail: String): Flow<EfpConfigEntity?>

    @Query("SELECT * FROM efp_config WHERE userEmail = :userEmail LIMIT 1")
    suspend fun getConfigOnce(userEmail: String): EfpConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(entity: EfpConfigEntity)
}

@Dao
interface PredictionAuditDao {
    @Query("SELECT * FROM prediction_audits ORDER BY createdAtMs DESC LIMIT 200")
    fun observeAllAudits(): Flow<List<PredictionAuditEntity>>

    @Query("SELECT * FROM prediction_audits WHERE symbol = :symbol ORDER BY createdAtMs DESC LIMIT 25")
    suspend fun getAuditsForSymbol(symbol: String): List<PredictionAuditEntity>

    @Query("SELECT * FROM prediction_audits WHERE outcomeName = 'TRACKING'")
    suspend fun getTrackingAuditsOnce(): List<PredictionAuditEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: PredictionAuditEntity): Long

    @Update
    suspend fun updateAudit(entity: PredictionAuditEntity)
}

@Dao
interface SignalLockDao {
    @Query("SELECT * FROM signal_locks WHERE symbol = :symbol LIMIT 1")
    suspend fun getLock(symbol: String): SignalLockEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLock(entity: SignalLockEntity)

    @Query("DELETE FROM signal_locks WHERE symbol = :symbol")
    suspend fun deleteLock(symbol: String)
}
