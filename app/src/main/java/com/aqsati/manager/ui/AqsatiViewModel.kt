package com.aqsati.manager.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aqsati.manager.data.AqsatiDao
import com.aqsati.manager.data.CashEntryEntity
import com.aqsati.manager.data.ContractEntity
import com.aqsati.manager.data.CustomerEntity
import com.aqsati.manager.data.ExpenseEntity
import com.aqsati.manager.data.InstallmentEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

class AqsatiViewModel(private val dao: AqsatiDao) : ViewModel() {
    val customers = dao.observeCustomers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val customerCount = dao.observeCustomerCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val activeCustomers = dao.observeActiveCustomerCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val overdueCustomers = dao.observeOverdueCustomerCount(System.currentTimeMillis()).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val contracts = dao.observeContracts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val installments = dao.observeInstallments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val collected = dao.observeCollectedPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val balances = dao.observeContractBalancesPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val sales = dao.observeInstallmentSalesPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val paidInstallments = dao.observePaidInstallmentsPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val completedInstallments = dao.observeCompletedInstallmentCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val remainingInstallments = dao.observeRemainingInstallmentCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val activeContracts = dao.observeActiveContractCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val completedContracts = dao.observeCompletedContractCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val expenses = dao.observeExpenses().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val expensesTotal = dao.observeExpensesPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val cashIn = dao.observeCashInPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val cashOut = dao.observeCashOutPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    fun observeCustomer(id: Long) = dao.observeCustomer(id)
    fun observeCustomerContracts(id: Long) = dao.observeCustomerContracts(id)

    fun addCustomer(name: String, phone: String = "", address: String = "", nationalId: String = "", notes: String = "", photoUri: String? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            dao.addCustomer(CustomerEntity(
                fullName = name.trim(), phone = phone.trim().ifBlank { null },
                address = address.trim().ifBlank { null }, nationalId = nationalId.trim().ifBlank { null },
                notes = notes.trim().ifBlank { null }, photoUri = photoUri
            ))
        }
    }

    fun addContract(
        customerId: Long, productName: String, cashPricePiasters: Long,
        increasePercent: Double, downPaymentPiasters: Long, installmentCount: Int,
        firstDueAt: Long, scheduleType: String, purchaseCostPiasters: Long? = null,
        photoUri: String? = null, notes: String? = null
    ) {
        if (productName.isBlank() || cashPricePiasters <= 0 || installmentCount <= 0) return
        val total = (cashPricePiasters * (1.0 + increasePercent / 100.0)).toLong()
        val remaining = (total - downPaymentPiasters).coerceAtLeast(0)
        if (downPaymentPiasters < 0 || downPaymentPiasters > total) return
        viewModelScope.launch {
            val contractId = dao.addContract(ContractEntity(
                customerId = customerId, productName = productName.trim(),
                cashPricePiasters = cashPricePiasters, increasePercent = increasePercent,
                downPaymentPiasters = downPaymentPiasters, totalInstallmentPiasters = total,
                purchaseCostPiasters = purchaseCostPiasters, installmentCount = installmentCount,
                firstDueAt = firstDueAt, scheduleType = scheduleType,
                productPhotoUri = photoUri, notes = notes
            ))
            if (downPaymentPiasters > 0) dao.addCashEntry(CashEntryEntity(
                title = "مقدم عملية تقسيط #$contractId", amountPiasters = downPaymentPiasters, direction = "IN"
            ))
            val base = remaining / installmentCount
            val remainder = remaining % installmentCount
            val calendar = Calendar.getInstance().apply { timeInMillis = firstDueAt }
            val schedule = (0 until installmentCount).map { index ->
                if (index > 0) {
                    if (scheduleType == "WEEKLY") calendar.add(Calendar.DAY_OF_YEAR, 7)
                    else calendar.add(Calendar.MONTH, 1)
                }
                InstallmentEntity(
                    contractId = contractId,
                    amountPiasters = base + if (index == installmentCount - 1) remainder else 0,
                    dueAt = calendar.timeInMillis
                )
            }
            if (schedule.isNotEmpty()) dao.addInstallments(schedule)
        }
    }

    fun recordPayment(installmentId: Long, amountPiasters: Long, note: String = "") {
        viewModelScope.launch { dao.recordPayment(installmentId, amountPiasters, note.trim().ifBlank { null }) }
    }

    fun addExpense(title: String, amountPiasters: Long, category: String, note: String = "") {
        if (title.isBlank() || amountPiasters <= 0) return
        viewModelScope.launch {
            dao.addExpense(ExpenseEntity(title = title.trim(), amountPiasters = amountPiasters, category = category, note = note.trim().ifBlank { null }))
        }
    }
}
