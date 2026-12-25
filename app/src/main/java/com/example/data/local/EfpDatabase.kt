package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserAccountEntity::class,
        TradePositionEntity::class,
        CoinActivationEntity::class,
        EfpConfigEntity::class,
        PredictionAuditEntity::class,
        SignalLockEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class EfpDatabase : RoomDatabase() {
    abstract fun userAccountDao(): UserAccountDao
    abstract fun tradePositionDao(): TradePositionDao
    abstract fun coinActivationDao(): CoinActivationDao
    abstract fun efpConfigDao(): EfpConfigDao
    abstract fun predictionAuditDao(): PredictionAuditDao
    abstract fun signalLockDao(): SignalLockDao

    companion object {
        @Volatile
        private var INSTANCE: EfpDatabase? = null

        fun getInstance(context: Context): EfpDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    EfpDatabase::class.java,
                    "jsonic_trader_local.db"
                ).fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
