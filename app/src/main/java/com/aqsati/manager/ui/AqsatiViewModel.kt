package com.aqsati.manager.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aqsati.manager.data.AqsatiDao
import com.aqsati.manager.data.CustomerEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AqsatiViewModel(private val dao: AqsatiDao) : ViewModel() {
    val customers = dao.observeCustomers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val customerCount = dao.observeCustomerCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val collected = dao.observeCollectedPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val balances = dao.observeContractBalancesPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    fun addCustomer(name: String, phone: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            dao.addCustomer(CustomerEntity(fullName = name.trim(), phone = phone.trim().ifBlank { null }))
        }
    }
}
