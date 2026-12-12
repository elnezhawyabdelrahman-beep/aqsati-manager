package com.aqsati.manager.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "customers", indices = [Index("fullName"), Index("phone")])
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val phone: String? = null,
    val address: String? = null,
    val nationalId: String? = null,
    val notes: String? = null,
    val photoUri: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "contracts", indices = [Index("customerId"), Index("createdAt")])
data class ContractEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val productName: String,
    val cashPricePiasters: Long,
    val increasePercent: Double,
    val downPaymentPiasters: Long,
    val totalInstallmentPiasters: Long,
    // Kept for compatibility with the first database version. This field is NOT encryption.
    val purchaseCostCiphertext: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val purchaseCostPiasters: Long? = null,
    @ColumnInfo(defaultValue = "1") val installmentCount: Int = 1,
    @ColumnInfo(defaultValue = "0") val firstDueAt: Long = 0L,
    @ColumnInfo(defaultValue = "'MONTHLY'") val scheduleType: String = "MONTHLY",
    val notes: String? = null,
    val productPhotoUri: String? = null,
    @ColumnInfo(defaultValue = "'ACTIVE'") val status: String = "ACTIVE",
    @ColumnInfo(defaultValue = "0") val purchaseCostPaidFromCash: Boolean = false
)

@Entity(tableName = "installments", indices = [Index("contractId"), Index("dueAt")])
data class InstallmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contractId: Long,
    val amountPiasters: Long,
    val dueAt: Long,
    val paidPiasters: Long = 0,
    @ColumnInfo(defaultValue = "'UPCOMING'") val status: String = "UPCOMING",
    val note: String? = null
)

@Entity(tableName = "payments", indices = [Index("installmentId"), Index("paidAt")])
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val installmentId: Long,
    val amountPiasters: Long,
    val paidAt: Long = System.currentTimeMillis(),
    val note: String? = null,
    val receiptNumber: String? = null
)

@Entity(tableName = "expenses", indices = [Index("createdAt"), Index("customerId"), Index("contractId")])
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amountPiasters: Long,
    val category: String = "OTHER",
    val note: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "1") val paidFromCash: Boolean = true,
    val customerId: Long? = null,
    val contractId: Long? = null
)

@Entity(tableName = "cash_entries", indices = [Index("createdAt"), Index("customerId"), Index("contractId")])
data class CashEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amountPiasters: Long,
    val direction: String,
    val createdAt: Long = System.currentTimeMillis(),
    val note: String? = null,
    val customerId: Long? = null,
    val contractId: Long? = null
)
