package com.aqsati.manager.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AqsatiDao {
    @Query("SELECT * FROM customers ORDER BY fullName COLLATE NOCASE")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT COUNT(*) FROM customers")
    fun observeCustomerCount(): Flow<Int>

    @Query("SELECT * FROM contracts ORDER BY createdAt DESC")
    fun observeContracts(): Flow<List<ContractEntity>>

    @Query("SELECT * FROM installments ORDER BY dueAt")
    fun observeInstallments(): Flow<List<InstallmentEntity>>

    @Query("SELECT COALESCE(SUM(amountPiasters), 0) FROM payments")
    fun observeCollectedPiasters(): Flow<Long>

    @Query("SELECT COALESCE(SUM(totalInstallmentPiasters - downPaymentPiasters), 0) FROM contracts")
    fun observeContractBalancesPiasters(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addCustomer(customer: CustomerEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addContract(contract: ContractEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addInstallments(items: List<InstallmentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addPayment(payment: PaymentEntity): Long
}
