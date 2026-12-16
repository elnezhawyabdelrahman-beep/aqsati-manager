package com.aqsati.manager.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aqsati.manager.data.AqsatiDao
import com.aqsati.manager.data.PersonalInstallmentsDao
import com.aqsati.manager.data.PersonalBackupManager
import com.aqsati.manager.data.ActivityLogEntity
import com.aqsati.manager.data.BackupManager
import com.aqsati.manager.data.TrashManager
import com.aqsati.manager.data.CashEntryEntity
import com.aqsati.manager.data.ContractEntity
import com.aqsati.manager.data.CustomerEntity
import com.aqsati.manager.data.ExpenseEntity
import com.aqsati.manager.data.InstallmentEntity
import com.aqsati.manager.security.OwnerVault
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.math.BigDecimal
import java.math.RoundingMode

class AqsatiViewModel(private val dao: AqsatiDao, private val personalDao: PersonalInstallmentsDao, private val ownerVault: OwnerVault) : ViewModel() {
    val activityLogs = dao.observeActivityLogs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private suspend fun logActivity(category: String, title: String, details: String = "") { dao.addActivityLog(ActivityLogEntity(category = category, title = title, details = details)); dao.trimActivityLogs() }
    private companion object {
        const val UNDO_WINDOW_MILLIS = 48L * 60L * 60L * 1000L
    }
    private suspend fun captureUndoSnapshot(): String = BackupManager(dao).exportJson()
    private suspend fun saveUndoSnapshot(title: String, snapshot: String) {
        dao.addActivityLog(ActivityLogEntity(category = "undo_snapshot", title = "تراجع متاح: $title", details = snapshot))
        dao.trimUndoSnapshots()
        dao.trimActivityLogs()
    }
    private suspend fun latestValidUndoSnapshot(): ActivityLogEntity? {
        val snapshot = dao.latestUndoSnapshot() ?: return null
        if (System.currentTimeMillis() - snapshot.createdAt > UNDO_WINDOW_MILLIS) {
            dao.deleteActivityLog(snapshot.id)
            return null
        }
        return snapshot
    }
    fun undoLastChange(onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            runCatching {
                val snapshot = latestValidUndoSnapshot() ?: error("انتهت مهلة التراجع (48 ساعة)، أو لا يوجد إجراء يمكن التراجع عنه.")
                val latest = dao.latestActivityLogOnce()
                check(latest?.id == snapshot.id) { "تم تنفيذ إجراء آخر بعد هذا التعديل؛ لا يمكن التراجع عنه بأمان." }
                val personal = snapshot.category == "undo_snapshot_personal"
                if (personal) PersonalBackupManager(personalDao).restoreJson(snapshot.details)
                else BackupManager(dao).restoreJson(snapshot.details)
                dao.deleteActivityLog(snapshot.id)
                logActivity("undo", "التراجع عن آخر تعديل",
                    if (personal) "تمت استعادة بيانات أقساطي الشخصية إلى حالتها السابقة."
                    else "تمت استعادة بيانات النشاط التجاري إلى حالتها السابقة.")
            }.onSuccess { onResult(Result.success(Unit)) }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun savePersonalUndoSnapshot(title: String, snapshot: String) {
        viewModelScope.launch {
            dao.addActivityLog(ActivityLogEntity(category = "undo_snapshot_personal", title = "تراجع متاح: $title", details = snapshot))
            dao.trimUndoSnapshots()
            dao.trimActivityLogs()
        }
    }
    fun recordExternalActivity(category: String, title: String, details: String = "") { viewModelScope.launch { logActivity(category, title, details) } }
    val customers = dao.observeCustomers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val customerCount = dao.observeCustomerCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val activeCustomers = dao.observeActiveCustomerCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val overdueCustomers = dao.observeOverdueCustomerCount(System.currentTimeMillis()).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val contracts = dao.observeContracts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val installments = dao.observeInstallments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val payments = dao.observePayments().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val cashEntries = dao.observeCashEntries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val collected = dao.observeCollectedPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val balances = dao.observeContractBalancesPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val sales = dao.observeInstallmentSalesPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val paidInstallments = dao.observePaidInstallmentsPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val completedInstallments = dao.observeCompletedInstallmentCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val remainingInstallments = dao.observeRemainingInstallmentCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val activeContracts = dao.observeActiveContractCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val completedContracts = dao.observeCompletedContractCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val expenses = dao.observeExpenses().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val expensesTotal = combine(dao.observeExpensesPiasters(), contracts) { additional, rows ->
        additional + rows.sumOf { purchaseCostPiasters(it) ?: 0L }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val cashIn = dao.observeCashInPiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val cashOut = dao.observeCashOutPiasters()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val openingBalance = dao.observeOpeningBalancePiasters().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun observeCustomer(id: Long) = dao.observeCustomer(id)
    fun observeCustomerContracts(id: Long) = dao.observeCustomerContracts(id)
    fun observeContractInstallments(id: Long) = dao.observeContractInstallments(id)
    fun purchaseCostPiasters(contract: ContractEntity): Long? =
        ownerVault.decryptCost(contract.purchaseCostCiphertext) ?: contract.purchaseCostPiasters

    fun addCustomer(name: String, phone: String = "", address: String = "", nationalId: String = "", notes: String = "", photoUri: String? = null, onResult: (Result<Long>) -> Unit = {}) {
        if (name.isBlank()) { onResult(Result.failure(IllegalArgumentException("الاسم مطلوب"))); return }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                dao.addCustomer(CustomerEntity(
                    fullName = name.trim(), phone = phone.trim().ifBlank { null },
                    address = address.trim().ifBlank { null }, nationalId = nationalId.trim().ifBlank { null },
                    notes = notes.trim().ifBlank { null }, photoUri = photoUri
                ))
            }.onSuccess { logActivity("customers", "إضافة عميل", "تمت إضافة العميل بنجاح."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(it)) }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun updateCustomer(customer: CustomerEntity, onResult: (Result<Unit>) -> Unit = {}) {
        if (customer.fullName.isBlank()) { onResult(Result.failure(IllegalArgumentException("الاسم مطلوب"))); return }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                dao.updateCustomer(customer.id, customer.fullName.trim(), customer.phone?.trim()?.ifBlank { null },
                    customer.address?.trim()?.ifBlank { null }, customer.nationalId?.trim()?.ifBlank { null },
                    customer.notes?.trim()?.ifBlank { null }, customer.photoUri)
            }.onSuccess { logActivity("customers", "تعديل بيانات عميل", "تم حفظ تعديلات بيانات العميل."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(Unit)) }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun deleteCustomer(customerId: Long, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching { dao.observeCustomerOnce(customerId)?.let { TrashManager.archiveCommercial(dao,"customer",customerId,"عميل: "+it.fullName,undoBefore) }; dao.deleteCustomerSafely(customerId) }.onSuccess { deleted ->
                if (deleted) logActivity("customers", "حذف عميل", "تم حذف العميل وكل سجلاته المالية المرتبطة بشكل مترابط."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(deleted))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun deleteCustomers(customerIds: Set<Long>, onResult: (Result<Int>) -> Unit = {}) {
        if (customerIds.isEmpty()) { onResult(Result.success(0)); return }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val names = customerIds.mapNotNull { dao.observeCustomerOnce(it)?.let { c -> TrashManager.archiveCommercial(dao,"customer",c.id,"عميل: "+c.fullName,undoBefore); c.fullName } }
                val deleted = dao.deleteCustomersSafely(customerIds.toList())
                if (deleted > 0) logActivity("customers", "حذف عملاء متعددين",
                    "تم حذف $deleted عميل مع سجلاتهم التجارية المرتبطة: ${names.joinToString("، ")}."); saveUndoSnapshot("آخر إجراء", undoBefore)
                deleted
            }.onSuccess { onResult(Result.success(it)) }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun addContract(
        customerId: Long, productName: String, cashPricePiasters: Long,
        increasePercent: Double, downPaymentPiasters: Long, installmentCount: Int,
        firstDueAt: Long, scheduleType: String = "MONTHLY", purchaseCostPiasters: Long? = null,
        photoUri: String? = null, notes: String? = null,
        installmentAmountPiasters: Long? = null,
        purchaseCostPaidFromCash: Boolean = false,
        onResult: (Result<Long>) -> Unit = {}
    ) {
        if (productName.isBlank() || cashPricePiasters <= 0L || installmentCount !in 1..120 ||
            firstDueAt <= 0L || scheduleType != "MONTHLY" || !increasePercent.isFinite() || increasePercent < 0.0 ||
            purchaseCostPiasters == null || purchaseCostPiasters <= 0L || downPaymentPiasters > cashPricePiasters) {
            onResult(Result.failure(IllegalArgumentException("راجع اسم المنتج والأسعار والنسبة وعدد الأشهر.")))
            return
        }
        val totalResult = runCatching {
            BigDecimal.valueOf(cashPricePiasters - downPaymentPiasters)
                .multiply(BigDecimal.ONE.add(
                    BigDecimal.valueOf(increasePercent).divide(BigDecimal.valueOf(100), 12, RoundingMode.HALF_UP)
                ))
                .add(BigDecimal.valueOf(downPaymentPiasters))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }
        if (totalResult.isFailure) {
            onResult(Result.failure(IllegalArgumentException("إجمالي التقسيط أكبر من النطاق المسموح.")))
            return
        }
        val total = totalResult.getOrThrow()
        if (downPaymentPiasters < 0L || downPaymentPiasters > cashPricePiasters) {
            onResult(Result.failure(IllegalArgumentException("المقدم يجب أن يكون بين صفر وإجمالي التقسيط.")))
            return
        }
        val remaining = total - downPaymentPiasters
        if (remaining > 0L && remaining < installmentCount.toLong()) {
            onResult(Result.failure(IllegalArgumentException("المبلغ المتبقي صغير جداً لعدد الأشهر المحدد.")))
            return
        }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val contract = ContractEntity(
                    customerId = customerId,
                    productName = productName.trim(),
                    cashPricePiasters = cashPricePiasters,
                    increasePercent = increasePercent,
                    downPaymentPiasters = downPaymentPiasters,
                    totalInstallmentPiasters = total,
                    purchaseCostCiphertext = ownerVault.encryptCost(purchaseCostPiasters),
                    purchaseCostPiasters = null,
                    installmentCount = installmentCount,
                    firstDueAt = firstDueAt,
                    scheduleType = "MONTHLY",
                    productPhotoUri = photoUri,
                    notes = notes,
                    status = if (remaining == 0L) "COMPLETED" else "ACTIVE",
                    purchaseCostPaidFromCash = purchaseCostPaidFromCash
                )
                val base = if (installmentAmountPiasters != null && installmentAmountPiasters > 0L)
                    installmentAmountPiasters else remaining / installmentCount
                require(remaining == 0L || (base > 0L && base * (installmentCount - 1L) < remaining)) {
                    "قيمة القسط لا تتوافق مع المبلغ المتبقي وعدد الأشهر."
                }
                var remainder = if (installmentAmountPiasters != null && installmentAmountPiasters > 0L)
                    remaining - base * installmentCount else remaining % installmentCount
                val anchorDay = Calendar.getInstance().apply { timeInMillis = firstDueAt }.get(Calendar.DAY_OF_MONTH)
                val schedule = if (remaining == 0L) emptyList() else (0 until installmentCount).map { index ->
                    val dueCalendar = Calendar.getInstance().apply {
                        timeInMillis = firstDueAt
                        set(Calendar.DAY_OF_MONTH, 1)
                        add(Calendar.MONTH, index)
                        set(Calendar.DAY_OF_MONTH, minOf(anchorDay, getActualMaximum(Calendar.DAY_OF_MONTH)))
                    }
                    val extra = if (installmentAmountPiasters != null && installmentAmountPiasters > 0L) {
                        if (index == installmentCount - 1) remainder else 0L
                    } else if (remainder-- > 0L) 1L else 0L
                    InstallmentEntity(
                        contractId = 0L,
                        amountPiasters = base + extra,
                        dueAt = dueCalendar.timeInMillis
                    )
                }
                val downEntry = if (downPaymentPiasters > 0L) CashEntryEntity(
                    title = "مقدم عملية تقسيط",
                    amountPiasters = downPaymentPiasters,
                    direction = "IN"
                ) else null
                val purchaseCostEntry = if (purchaseCostPaidFromCash) CashEntryEntity(
                    title = "تكلفة شراء المنتج",
                    amountPiasters = purchaseCostPiasters,
                    direction = "OUT"
                ) else null
                dao.addContractWithSchedule(contract, schedule, downEntry, purchaseCostEntry)
            }.onSuccess { logActivity("contracts", "إضافة عملية تقسيط", "تم إنشاء عملية تقسيط وجدول الأقساط."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(it)) }
                .onFailure { onResult(Result.failure(it)) }
        }
    }


    fun reviseContractFinancials(
        contractId: Long,
        productName: String,
        notes: String,
        cashPricePiasters: Long,
        increasePercent: Double,
        downPaymentPiasters: Long,
        installmentCount: Int,
        firstDueAt: Long,
        scheduleType: String,
        productPhotoUri: String? = null,
        manualInstallmentPiasters: Long? = null,
        newPurchaseCostPiasters: Long? = null,
        purchaseCostPaidFromCash: Boolean? = null,
        onResult: (Result<Long>) -> Unit = {}
    ) {
        if (productName.isBlank() || cashPricePiasters <= 0L || !increasePercent.isFinite() || increasePercent < 0.0 ||
            downPaymentPiasters < 0L || downPaymentPiasters > cashPricePiasters || installmentCount <= 0 || firstDueAt <= 0L ||
            scheduleType != "MONTHLY" ||
            (manualInstallmentPiasters != null && manualInstallmentPiasters <= 0L) ||
            (newPurchaseCostPiasters != null && newPurchaseCostPiasters <= 0L)) {
            onResult(Result.failure(IllegalArgumentException("راجع السعر والنسبة والمقدم وعدد الأقساط وقيمة القسط.")))
            return
        }
        val totalResult = runCatching {
            BigDecimal.valueOf(cashPricePiasters - downPaymentPiasters)
                .multiply(BigDecimal.ONE.add(
                    BigDecimal.valueOf(increasePercent).divide(BigDecimal.valueOf(100), 12, RoundingMode.HALF_UP)
                ))
                .add(BigDecimal.valueOf(downPaymentPiasters))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }
        if (totalResult.isFailure) {
            onResult(Result.failure(IllegalArgumentException("القيمة الإجمالية أكبر من النطاق المسموح.")))
            return
        }
        val total = totalResult.getOrThrow()
        if (downPaymentPiasters > total) {
            onResult(Result.failure(IllegalArgumentException("المقدم لا يمكن أن يتجاوز إجمالي التقسيط.")))
            return
        }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val existing = dao.getContract(contractId) ?: error("العملية غير موجودة.")
                val oldCost = purchaseCostPiasters(existing) ?: error("تكلفة الشراء غير مسجلة.")
                val newCost = newPurchaseCostPiasters ?: oldCost
                val newCostPaidFromCash = purchaseCostPaidFromCash ?: existing.purchaseCostPaidFromCash
                dao.reviseContractFinancials(
                    contractId = contractId,
                    productName = productName.trim(),
                    notes = notes.trim().ifBlank { null },
                    cashPrice = cashPricePiasters,
                    increasePercent = increasePercent,
                    downPayment = downPaymentPiasters,
                    total = total,
                    installmentCount = installmentCount,
                    firstDueAt = firstDueAt,
                    scheduleType = scheduleType,
                    productPhotoUri = productPhotoUri,
                    manualInstallmentPiasters = manualInstallmentPiasters,
                    purchaseCostCiphertext = ownerVault.encryptCost(newCost),
                    purchaseCostPaidFromCash = newCostPaidFromCash,
                    previousPurchaseCostPiasters = oldCost,
                    newPurchaseCostPiasters = newCost
                )
            }.onSuccess { logActivity("contracts", "تعديل شروط عملية", "تم تحديث بيانات المنتج والأسعار والمقدم والتكلفة وجدول الأقساط."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(it)) }
                .onFailure { onResult(Result.failure(it)) }
        }
    }

    fun updateContractDetails(contractId: Long, productName: String, notes: String, onResult: (Result<Unit>) -> Unit = {}) {
        if (productName.isBlank()) { onResult(Result.failure(IllegalArgumentException("اسم المنتج مطلوب"))); return }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                check(dao.updateContractDetails(contractId, productName.trim(), notes.trim().ifBlank { null }) == 1) {
                    "تعذر تعديل العملية"
                }
            }.onSuccess { logActivity("contracts", "تعديل بيانات عملية", "تم تحديث اسم المنتج أو الملاحظات."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(Unit)) }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun cancelContract(contractId: Long, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching { dao.cancelContract(contractId) }
                .onSuccess { if (it) logActivity("contracts", "إلغاء عملية تقسيط", "تم إلغاء العملية والأقساط غير المسددة."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(it)) }
                .onFailure { onResult(Result.failure(it)) }
        }
    }

    fun rescheduleRemainingInstallments(contractId: Long, firstDueAt: Long, scheduleType: String, onResult: (Result<Int>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching { dao.rescheduleRemainingInstallments(contractId, firstDueAt, scheduleType) }
                .onSuccess { if (it > 0) logActivity("installments", "إعادة جدولة الأقساط", "تم تعديل " + it + " قسط."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(it)) }
                .onFailure { onResult(Result.failure(it)) }
        }
    }

    fun settleContractEarly(contractId: Long, onResult: (Result<Long>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching { dao.settleContractEarly(contractId) }
                .onSuccess { logActivity("payments", "سداد مبكر", "تم سداد المتبقي من العملية بالكامل."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(it)) }
                .onFailure { onResult(Result.failure(it)) }
        }
    }

    fun recordContractPayment(contractId: Long, amountPiasters: Long, selectedInstallmentId: Long? = null, note: String = "", onResult: (Result<String>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching { dao.recordContractPayment(contractId, amountPiasters, selectedInstallmentId, note.trim().ifBlank { null }) }
                .onSuccess { logActivity("payments", "تسجيل تحصيل", "تم تسجيل تحصيل بقيمة " + (amountPiasters / 100.0) + " ج.م."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(it)) }
                .onFailure { onResult(Result.failure(it)) }
        }
    }
    fun recordPayment(installmentId: Long, amountPiasters: Long, note: String = "") {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            dao.recordPayment(installmentId, amountPiasters, note.trim().ifBlank { null }); logActivity("payments", "تسجيل دفعة قسط", "تم تسجيل دفعة بقيمة " + (amountPiasters / 100.0) + " ج.م."); saveUndoSnapshot("آخر إجراء", undoBefore) }
    }

    fun rescheduleInstallment(installmentId: Long, newDueAt: Long) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            dao.updateInstallmentDueDate(installmentId, newDueAt); logActivity("installments", "تعديل موعد قسط", "تم تحديث موعد استحقاق أحد الأقساط."); saveUndoSnapshot("آخر إجراء", undoBefore) }
    }

    fun setOpeningBalance(targetPiasters: Long, onResult: (Result<Unit>) -> Unit = {}) {
        if (targetPiasters < 0L) {
            onResult(Result.failure(IllegalArgumentException("رصيد البداية لا يمكن أن يكون سالباً.")))
            return
        }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val current = dao.getOpeningBalancePiasters()
                val delta = targetPiasters - (current ?: 0L)
                if (current == null || delta != 0L) {
                    dao.addCashEntry(CashEntryEntity(
                        title = if (current == null) "تحديد رصيد افتتاحي" else "تسوية رصيد افتتاحي",
                        amountPiasters = delta,
                        direction = "OPENING_ADJUSTMENT",
                        note = "تعديل رصيد البداية مع الاحتفاظ بسجل التعديلات"
                    ))
                }
            }.onSuccess { logActivity("cash", "تعديل رصيد الصندوق", "تم تحديث رصيد بداية الصندوق."); saveUndoSnapshot("آخر إجراء", undoBefore); onResult(Result.success(Unit)) }
                .onFailure { onResult(Result.failure(it)) }
        }
    }

    fun reconcileCashBalance(actualBalancePiasters: Long, onResult: (Result<Long>) -> Unit = {}) {
        if (actualBalancePiasters < 0L) {
            onResult(Result.failure(IllegalArgumentException("الرصيد الفعلي لا يمكن أن يكون سالبًا.")))
            return
        }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val currentBalance = cashIn.value - cashOut.value + (openingBalance.value ?: 0L)
                val difference = actualBalancePiasters - currentBalance
                if (difference != 0L) {
                    dao.addCashEntry(CashEntryEntity(
                        title = "تسوية الصندوق",
                        amountPiasters = kotlin.math.abs(difference),
                        direction = if (difference > 0L) "IN" else "OUT",
                        note = "تسوية الفرق بين الرصيد المحسوب والرصيد الفعلي."
                    ))
                }
                difference
            }.onSuccess { difference ->
                if (difference != 0L) logActivity("cash", "تسوية الصندوق", "تم تسجيل فرق تسوية بقيمة ${kotlin.math.abs(difference) / 100.0} ج.م."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(difference))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun addCashEntry(
        title: String, amountPiasters: Long, direction: String, note: String = "",
        customerId: Long? = null, contractId: Long? = null, createdAt: Long = System.currentTimeMillis()
    ) {
        if (title.isBlank() || amountPiasters <= 0 || direction !in setOf("IN", "OUT")) return
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            dao.addCashEntry(CashEntryEntity(
                title = title.trim(), amountPiasters = amountPiasters,
                direction = direction, createdAt = createdAt, note = note.trim().ifBlank { null },
                customerId = customerId, contractId = contractId
            ))
            logActivity("cash", "إضافة حركة للصندوق", title + " • " + (amountPiasters / 100.0) + " ج.م"); saveUndoSnapshot("آخر إجراء", undoBefore)
        }
    }

    fun addExpense(
        title: String, amountPiasters: Long, category: String, note: String = "",
        paidFromCash: Boolean = true, customerId: Long? = null, contractId: Long? = null, createdAt: Long = System.currentTimeMillis()
    ) {
        if (title.isBlank() || amountPiasters <= 0) return
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            dao.addExpense(ExpenseEntity(
                title = title.trim(), amountPiasters = amountPiasters, category = category,
                note = note.trim().ifBlank { null }, paidFromCash = paidFromCash, createdAt = createdAt,
                customerId = customerId, contractId = contractId
            ))
            logActivity("expenses", "إضافة مصروف", title + " • " + (amountPiasters / 100.0) + " ج.م"); saveUndoSnapshot("آخر إجراء", undoBefore)
        }
    }
    fun markExpensePaidFromCash(expenseId: Long, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            val updated = runCatching { dao.markExpensePaidFromCash(expenseId) == 1 }.getOrDefault(false)
            if (updated) logActivity("expenses", "تحديث طريقة دفع مصروف", "تم تسجيل أن المصروف دُفع من الصندوق."); saveUndoSnapshot("آخر إجراء", undoBefore)
            onResult(updated)
        }
    }

    suspend fun exportBackupJson(): String {
        val json = BackupManager(dao).exportJson()
        logActivity("backup", "إنشاء نسخة احتياطية يدوية", "تم إنشاء نسخة احتياطية يدوية للنشاط التجاري.")
        return json
    }

    suspend fun restoreBackupJson(json: String) {
        BackupManager(dao).restoreJson(json)
        logActivity("backup", "استعادة نسخة النشاط التجاري", "تم استعادة نسخة احتياطية للنشاط التجاري.")
    }

    suspend fun restorePersonalBackupJson(json: String) {
        PersonalBackupManager(personalDao).restoreJson(json)
        logActivity("backup_personal", "استعادة نسخة أقساطي الشخصية", "تم استعادة النسخة الشخصية بشكل مستقل عن بيانات النشاط التجاري.")
    }

    suspend fun changeAppPin(currentPin: String, newPin: String): Result<Unit> = runCatching {
        require(newPin.length >= 4) { "وسيلة الحماية يجب ألا تقل عن 4 خانات." }
        check(ownerVault.verifyPassword(currentPin.toCharArray())) { "رمز الحماية الحالي غير صحيح." }
        ownerVault.setPassword(newPin.toCharArray())
        logActivity("settings", "تغيير رمز الحماية", "تم تغيير رمز حماية التطبيق.")
    }

    fun updateExpense(item: ExpenseEntity, onResult: (Result<Unit>) -> Unit = {}) {
        if (item.title.isBlank() || item.amountPiasters <= 0L || item.createdAt <= 0L) {
            onResult(Result.failure(IllegalArgumentException("راجع اسم المصروف والمبلغ والتاريخ."))); return
        }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = dao.getExpenseById(item.id) ?: error("المصروف غير موجود.")
                check(dao.updateExpenseFields(item.id, item.title.trim(), item.amountPiasters, item.category.trim().ifBlank { "مصروفات عامة" },
                    item.note?.trim()?.ifBlank { null }, item.createdAt, item.paidFromCash, item.customerId, item.contractId) == 1) { "المصروف غير موجود." }
                before
            }.onSuccess { before ->
                logActivity("expenses", "تعديل مصروف", "${before.title}: ${before.amountPiasters / 100.0} ج.م ← ${item.title}: ${item.amountPiasters / 100.0} ج.م • ${if (item.paidFromCash) "من الصندوق" else "خارج الصندوق"}."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(Unit))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun deleteExpense(id: Long, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = dao.getExpenseById(id) ?: return@runCatching null
                TrashManager.archiveCommercial(dao,"expense",id,"مصروف: "+before.title,undoBefore)
                if (dao.deleteExpenseById(id) == 1) before else null
            }.onSuccess { item ->
                if (item != null) logActivity("expenses", "حذف مصروف", "${item.title} • ${item.amountPiasters / 100.0} ج.م • ${if (item.paidFromCash) "كان محسوبًا على الصندوق" else "لم يكن محسوبًا على الصندوق"}."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(item != null))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun deleteExpenses(ids: Set<Long>, onResult: (Result<Int>) -> Unit = {}) {
        if (ids.isEmpty()) { onResult(Result.success(0)); return }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val selected = expenses.value.filter { it.id in ids }
                selected.forEach { TrashManager.archiveCommercial(dao,"expense",it.id,"مصروف: "+it.title,undoBefore) }
                val deleted = dao.deleteExpensesByIds(selected.map { it.id })
                if (deleted > 0) logActivity("expenses", "حذف مصروفات متعددة", "تم حذف $deleted مصروف بإجمالي ${selected.sumOf { it.amountPiasters } / 100.0} ج.م: ${selected.joinToString("، ") { it.title }}. تم تحديث رصيد الصندوق تلقائيًا حسب طريقة الدفع."); saveUndoSnapshot("آخر إجراء", undoBefore)
                deleted
            }.onSuccess { onResult(Result.success(it)) }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun updateCashEntry(item: CashEntryEntity, onResult: (Result<Unit>) -> Unit = {}) {
        if (item.title.isBlank() || item.amountPiasters <= 0L || item.direction !in setOf("IN", "OUT") || item.createdAt <= 0L) {
            onResult(Result.failure(IllegalArgumentException("راجع بيانات الحركة النقدية."))); return
        }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = dao.getCashEntryById(item.id) ?: error("الحركة غير موجودة.")
                check(dao.updateCashEntryFields(item.id, item.title.trim(), item.amountPiasters, item.direction, item.createdAt,
                    item.note?.trim()?.ifBlank { null }, item.customerId, item.contractId) == 1) { "الحركة غير موجودة أو لا يمكن تعديلها." }
                before
            }.onSuccess { before ->
                logActivity("cash", "تعديل حركة نقدية", "${before.title} • ${before.amountPiasters / 100.0} ج.م (${before.direction}) ← ${item.title} • ${item.amountPiasters / 100.0} ج.م (${item.direction})."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(Unit))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun deleteCashEntry(id: Long, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = dao.getCashEntryById(id) ?: return@runCatching null
                TrashManager.archiveCommercial(dao,"cash",id,"حركة صندوق: "+before.title,undoBefore)
                if (dao.deleteCashEntryById(id) == 1) before else null
            }.onSuccess { item ->
                if (item != null) logActivity("cash", "حذف حركة نقدية", "${item.title} • ${item.amountPiasters / 100.0} ج.م • ${item.direction}."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(item != null))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun deleteCashEntries(ids: Set<Long>, onResult: (Result<Int>) -> Unit = {}) {
        if (ids.isEmpty()) { onResult(Result.success(0)); return }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val selected = cashEntries.value.filter { it.id in ids && it.direction != "OPENING_ADJUSTMENT" }
                selected.forEach { TrashManager.archiveCommercial(dao,"cash",it.id,"حركة صندوق: "+it.title,undoBefore) }
                val deleted = dao.deleteCashEntriesByIds(selected.map { it.id })
                if (deleted > 0) logActivity("cash", "حذف حركات نقدية متعددة", "تم حذف $deleted حركة بإجمالي ${selected.sumOf { it.amountPiasters } / 100.0} ج.م: ${selected.joinToString("، ") { it.title }}."); saveUndoSnapshot("آخر إجراء", undoBefore)
                deleted
            }.onSuccess { onResult(Result.success(it)) }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun deleteContract(id: Long, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = dao.getContract(id) ?: return@runCatching null
                TrashManager.archiveCommercial(dao,"contract",id,"منتج/عملية: "+before.productName,undoBefore)
                if (dao.deleteContractSafely(id)) before else null
            }.onSuccess { contract ->
                if (contract != null) logActivity("contracts", "حذف عملية تقسيط", "العملية: ${contract.productName} • السعر: ${contract.cashPricePiasters / 100.0} ج.م • إجمالي الأقساط: ${contract.totalInstallmentPiasters / 100.0} ج.م. تم حذف الأقساط والدفعات والحركات المرتبطة."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(contract != null))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun deleteInstallments(ids: Set<Long>, onResult: (Result<Int>) -> Unit = {}) {
        if (ids.isEmpty()) { onResult(Result.success(0)); return }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = installments.value.filter { it.id in ids }
                before.forEach { TrashManager.archiveCommercial(dao,"installment",it.id,"قسط رقم #"+it.id,undoBefore) }
                val deleted = dao.deleteInstallmentsSafely(before.map { it.id })
                if (deleted > 0) logActivity("installments", "حذف أقساط متعددة",
                    "تم حذف $deleted قسط بإجمالي ${before.sumOf { it.amountPiasters } / 100.0} ج.م، والتحصيلات التابعة لها ${before.sumOf { it.paidPiasters } / 100.0} ج.م."); saveUndoSnapshot("آخر إجراء", undoBefore)
                deleted
            }.onSuccess { onResult(Result.success(it)) }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun deletePayments(ids: Set<Long>, onResult: (Result<Int>) -> Unit = {}) {
        if (ids.isEmpty()) { onResult(Result.success(0)); return }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = payments.value.filter { it.id in ids }
                before.forEach { TrashManager.archiveCommercial(dao,"payment",it.id,"دفعة رقم #"+it.id,undoBefore) }
                val deleted = dao.deletePaymentsSafely(before.map { it.id })
                if (deleted > 0) logActivity("payments", "حذف دفعات متعددة",
                    "تم حذف $deleted دفعة بإجمالي ${before.sumOf { it.amountPiasters } / 100.0} ج.م وإعادة حساب حالات الأقساط والعمليات."); saveUndoSnapshot("آخر إجراء", undoBefore)
                deleted
            }.onSuccess { onResult(Result.success(it)) }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun deleteContracts(ids: Set<Long>, onResult: (Result<Int>) -> Unit = {}) {
        if (ids.isEmpty()) { onResult(Result.success(0)); return }
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val names = ids.mapNotNull { id -> dao.getContract(id)?.let { c -> TrashManager.archiveCommercial(dao,"contract",id,"منتج/عملية: "+c.productName,undoBefore); c.productName } }
                val deleted = dao.deleteContractsSafely(ids.toList())
                if (deleted > 0) logActivity("contracts", "حذف عمليات متعددة",
                    "تم حذف $deleted عملية وكل أقساطها ودفعاتها وسجلاتها المرتبطة: ${names.joinToString("، ")}."); saveUndoSnapshot("آخر إجراء", undoBefore)
                deleted
            }.onSuccess { onResult(Result.success(it)) }.onFailure { onResult(Result.failure(it)) }
        }
    }

    fun updateInstallment(id: Long, amount: Long, dueAt: Long, note: String? = null, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = dao.getInstallment(id) ?: return@runCatching null
                if (dao.updateInstallmentSafely(id, amount, dueAt, note)) before else null
            }.onSuccess { before ->
                if (before != null) logActivity("installments", "تعديل قسط", "القسط #$id: ${before.amountPiasters / 100.0} ج.م بتاريخ ${auditDate(before.dueAt)} ← ${amount / 100.0} ج.م بتاريخ ${auditDate(dueAt)}."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(before != null))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun deleteInstallment(id: Long, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = dao.getInstallment(id) ?: return@runCatching null
                TrashManager.archiveCommercial(dao,"installment",id,"قسط رقم #"+id,undoBefore)
                if (dao.deleteInstallmentSafely(id)) before else null
            }.onSuccess { before ->
                if (before != null) logActivity("installments", "حذف قسط", "تم حذف القسط #$id بقيمة ${before.amountPiasters / 100.0} ج.م، والدفعات المرتبطة به، وتحديث إجمالي العملية."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(before != null))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun updatePayment(id: Long, amount: Long, paidAt: Long, note: String?, receiptNumber: String? = null, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = dao.getPaymentById(id) ?: return@runCatching null
                if (dao.updatePaymentSafely(id, amount, paidAt, note, receiptNumber)) before else null
            }.onSuccess { before ->
                if (before != null) logActivity("payments", "تعديل دفعة", "الدفعة #$id: ${before.amountPiasters / 100.0} ج.م بتاريخ ${auditDate(before.paidAt)} ← ${amount / 100.0} ج.م بتاريخ ${auditDate(paidAt)}. أُعيد حساب القسط والتحصيل."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(before != null))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }
    fun deletePayment(id: Long, onResult: (Result<Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val undoBefore = captureUndoSnapshot()
            runCatching {
                val before = dao.getPaymentById(id) ?: return@runCatching null
                TrashManager.archiveCommercial(dao,"payment",id,"دفعة رقم #"+id,undoBefore)
                if (dao.deletePaymentSafely(id)) before else null
            }.onSuccess { before ->
                if (before != null) logActivity("payments", "حذف دفعة", "تم حذف الدفعة #$id بقيمة ${before.amountPiasters / 100.0} ج.م بتاريخ ${before.paidAt} وإعادة حساب القسط والتحصيل."); saveUndoSnapshot("آخر إجراء", undoBefore)
                onResult(Result.success(before != null))
            }.onFailure { onResult(Result.failure(it)) }
        }
    }

}

private fun auditDate(timestamp: Long): String = SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(timestamp))
