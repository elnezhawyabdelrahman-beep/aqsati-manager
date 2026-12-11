package com.aqsati.manager.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [CustomerEntity::class, ContractEntity::class, InstallmentEntity::class, PaymentEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AqsatiDatabase : RoomDatabase() {
    abstract fun aqsatiDao(): AqsatiDao
}
