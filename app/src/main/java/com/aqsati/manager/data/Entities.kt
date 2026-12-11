package com.aqsati.manager.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val phone: String? = null,
    val address: String? = null,
    val nationalId: String? = null,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "contracts")
data class ContractEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val productName: String,
    val cashPricePiasters: Long,
    val increasePercent: Double,
    val downPaymentPiasters: Long,
    val totalInstallmentPiasters: Long,
    val purchaseCostCiphertext: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "installments")
data class InstallmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contractId: Long,
    val amountPiasters: Long,
    val dueAt: Long,
    val paidPiasters: Long = 0
)

@Entity(tableName = "payments")
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val installmentId: Long,
    val amountPiasters: Long,
    val paidAt: Long = System.currentTimeMillis(),
    val note: String? = null
)
