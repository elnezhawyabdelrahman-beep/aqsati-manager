package com.aqsati.manager.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import java.util.UUID

@Dao
interface AqsatiDao {
    @Query("SELECT * FROM activity_logs ORDER BY createdAt DESC LIMIT 1000")
    fun observeActivityLogs(): Flow<List<ActivityLogEntity>>
    @Insert suspend fun addActivityLog(item: ActivityLogEntity): Long
    @Query("SELECT * FROM activity_logs WHERE category IN ('undo_snapshot','undo_snapshot_personal') ORDER BY id DESC LIMIT 1") suspend fun latestUndoSnapshot(): ActivityLogEntity?
    @Query("SELECT * FROM activity_logs ORDER BY id DESC LIMIT 1") suspend fun latestActivityLogOnce(): ActivityLogEntity?
    @Query("DELETE FROM activity_logs WHERE id = :id") suspend fun deleteActivityLog(id: Long): Int
    @Query("DELETE FROM activity_logs WHERE category IN ('undo_snapshot','undo_snapshot_personal') AND id NOT IN (SELECT id FROM activity_logs WHERE category IN ('undo_snapshot','undo_snapshot_personal') ORDER BY id DESC LIMIT 3)") suspend fun trimUndoSnapshots()
    @Query("DELETE FROM activity_logs WHERE category NOT IN ('trash_commercial','trash_personal') AND id NOT IN (SELECT id FROM activity_logs WHERE category NOT IN ('trash_commercial','trash_personal') ORDER BY createdAt DESC LIMIT 1000)") suspend fun trimActivityLogs()

    @Query("SELECT * FROM customers ORDER BY fullName COLLATE NOCASE")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    fun observeCustomer(id: Long): Flow<CustomerEntity?>

    @Query("SELECT COUNT(*) FROM contracts WHERE customerId = :customerId")
    suspend fun countCustomerContracts(customerId: Long): Int

    @Query("DELETE FROM customers WHERE id = :customerId AND NOT EXISTS (SELECT 1 FROM contracts WHERE customerId = :customerId)")
    suspend fun deleteCustomerIfNoContracts(customerId: Long): Int

    @Query("SELECT COUNT(*) FROM customers")
    fun observeCustomerCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT customerId) FROM contracts WHERE status = 'ACTIVE'")
    fun observeActiveCustomerCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT c.customerId) FROM contracts c INNER JOIN installments i ON i.contractId = c.id WHERE c.status = 'ACTIVE' AND i.status != 'CANCELLED' AND i.paidPiasters < i.amountPiasters AND i.dueAt < :now")
    fun observeOverdueCustomerCount(now: Long): Flow<Int>

    @Query("SELECT * FROM contracts ORDER BY createdAt DESC")
    fun observeContracts(): Flow<List<ContractEntity>>

    @Query("SELECT * FROM contracts WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeCustomerContracts(customerId: Long): Flow<List<ContractEntity>>

    @Query("SELECT * FROM installments ORDER BY dueAt")
    fun observeInstallments(): Flow<List<InstallmentEntity>>

    @Query("SELECT * FROM installments WHERE contractId = :contractId ORDER BY dueAt")
    fun observeContractInstallments(contractId: Long): Flow<List<InstallmentEntity>>

    @Query("SELECT * FROM installments WHERE status != 'CANCELLED' AND paidPiasters < amountPiasters AND dueAt BETWEEN :start AND :end ORDER BY dueAt LIMIT 30")
    suspend fun getUpcomingInstallments(start: Long, end: Long): List<InstallmentEntity>

    @Query("SELECT * FROM installments WHERE status != 'CANCELLED' AND paidPiasters < amountPiasters AND dueAt < :now ORDER BY dueAt LIMIT 30")
    suspend fun getOverdueInstallments(now: Long): List<InstallmentEntity>

    @Query("SELECT COALESCE((SELECT SUM(amountPiasters) FROM payments), 0) + COALESCE((SELECT SUM(downPaymentPiasters) FROM contracts), 0)")
    fun observeCollectedPiasters(): Flow<Long>

    @Query("SELECT COALESCE(SUM(totalInstallmentPiasters), 0) FROM contracts WHERE status != 'CANCELLED'")
    fun observeInstallmentSalesPiasters(): Flow<Long>

    @Query("SELECT COALESCE(SUM(amountPiasters - paidPiasters), 0) FROM installments WHERE status != 'CANCELLED'")
    fun observeContractBalancesPiasters(): Flow<Long>

    @Query("SELECT COALESCE(SUM(paidPiasters), 0) FROM installments WHERE status != 'CANCELLED'")
    fun observePaidInstallmentsPiasters(): Flow<Long>

    @Query("SELECT COUNT(*) FROM installments WHERE status != 'CANCELLED' AND paidPiasters >= amountPiasters")
    fun observeCompletedInstallmentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM installments WHERE status != 'CANCELLED' AND paidPiasters < amountPiasters")
    fun observeRemainingInstallmentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM contracts WHERE status = 'ACTIVE'")
    fun observeActiveContractCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM contracts WHERE status = 'COMPLETED'")
    fun observeCompletedContractCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(amountPiasters), 0) FROM expenses")
    fun observeExpensesPiasters(): Flow<Long>

    @Query("SELECT COALESCE((SELECT SUM(amountPiasters) FROM cash_entries WHERE direction = 'IN'), 0) + COALESCE((SELECT SUM(amountPiasters) FROM payments), 0)")
    fun observeCashInPiasters(): Flow<Long>

    @Query("SELECT COALESCE((SELECT SUM(amountPiasters) FROM cash_entries WHERE direction = 'OUT'), 0) + COALESCE((SELECT SUM(amountPiasters) FROM expenses WHERE paidFromCash = 1), 0)")
    fun observeCashOutPiasters(): Flow<Long>

    @Query("SELECT SUM(amountPiasters) FROM cash_entries WHERE direction = 'OPENING_ADJUSTMENT'")
    fun observeOpeningBalancePiasters(): Flow<Long?>

    @Query("SELECT SUM(amountPiasters) FROM cash_entries WHERE direction = 'OPENING_ADJUSTMENT'")
    suspend fun getOpeningBalancePiasters(): Long?

    @Query("SELECT * FROM expenses ORDER BY createdAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM payments ORDER BY paidAt DESC")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM cash_entries ORDER BY createdAt DESC")
    fun observeCashEntries(): Flow<List<CashEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addCustomer(customer: CustomerEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addContract(contract: ContractEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addInstallments(items: List<InstallmentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addPayment(payment: PaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addExpense(expense: ExpenseEntity): Long

    @Query("UPDATE expenses SET paidFromCash = 1 WHERE id = :expenseId AND paidFromCash = 0")
    suspend fun markExpensePaidFromCash(expenseId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addCashEntry(entry: CashEntryEntity): Long

    @Query("SELECT * FROM customers ORDER BY id")
    suspend fun backupCustomers(): List<CustomerEntity>

    @Query("SELECT * FROM contracts ORDER BY id")
    suspend fun backupContracts(): List<ContractEntity>

    @Query("SELECT * FROM installments ORDER BY id")
    suspend fun backupInstallments(): List<InstallmentEntity>

    @Query("SELECT * FROM payments ORDER BY id")
    suspend fun backupPayments(): List<PaymentEntity>

    @Query("SELECT * FROM expenses ORDER BY id")
    suspend fun backupExpenses(): List<ExpenseEntity>

    @Query("SELECT * FROM cash_entries ORDER BY id")
    suspend fun backupCashEntries(): List<CashEntryEntity>

    @Query("DELETE FROM payments")
    suspend fun clearPayments()

    @Query("DELETE FROM installments")
    suspend fun clearInstallments()

    @Query("DELETE FROM contracts")
    suspend fun clearContracts()

    @Query("DELETE FROM customers")
    suspend fun clearCustomers()

    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    @Query("DELETE FROM cash_entries")
    suspend fun clearCashEntries()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun restoreCustomers(items: List<CustomerEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun restoreContracts(items: List<ContractEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun restoreInstallments(items: List<InstallmentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun restorePayments(items: List<PaymentEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun restoreExpenses(items: List<ExpenseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun restoreCashEntries(items: List<CashEntryEntity>)

    @Transaction
    suspend fun replaceAllData(
        customers: List<CustomerEntity>, contracts: List<ContractEntity>,
        installments: List<InstallmentEntity>, payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>, cashEntries: List<CashEntryEntity>
    ) {
        clearPayments()
        clearInstallments()
        clearContracts()
        clearCustomers()
        clearExpenses()
        clearCashEntries()
        if (customers.isNotEmpty()) restoreCustomers(customers)
        if (contracts.isNotEmpty()) restoreContracts(contracts)
        if (installments.isNotEmpty()) restoreInstallments(installments)
        if (payments.isNotEmpty()) restorePayments(payments)
        if (expenses.isNotEmpty()) restoreExpenses(expenses)
        if (cashEntries.isNotEmpty()) restoreCashEntries(cashEntries)
    }

    @Query("UPDATE customers SET fullName = :name, phone = :phone, address = :address, nationalId = :nationalId, notes = :notes, photoUri = :photoUri WHERE id = :id")
    suspend fun updateCustomer(id: Long, name: String, phone: String?, address: String?, nationalId: String?, notes: String?, photoUri: String?)

    @Query("UPDATE installments SET paidPiasters = paidPiasters + :amount, status = CASE WHEN paidPiasters + :amount >= amountPiasters THEN 'PAID' ELSE 'PARTIAL' END WHERE id = :id AND status != 'CANCELLED' AND paidPiasters + :amount <= amountPiasters")
    suspend fun applyPaymentToInstallment(id: Long, amount: Long): Int

    @Query("SELECT * FROM installments WHERE id = :id LIMIT 1")
    suspend fun getInstallment(id: Long): InstallmentEntity?

    @Query("UPDATE installments SET dueAt = :newDueAt WHERE id = :id AND status != 'CANCELLED' AND paidPiasters < amountPiasters")
    suspend fun updateInstallmentDueDate(id: Long, newDueAt: Long): Int

    @Query("SELECT COUNT(*) FROM installments WHERE contractId = :contractId AND status != 'CANCELLED' AND paidPiasters < amountPiasters")
    suspend fun countUnpaidInstallments(contractId: Long): Int

    @Query("UPDATE contracts SET status = :status WHERE id = :contractId")
    suspend fun updateContractStatus(contractId: Long, status: String)

    @Query("SELECT * FROM contracts WHERE id = :contractId LIMIT 1")
    suspend fun getContract(contractId: Long): ContractEntity?

    @Query("SELECT * FROM installments WHERE contractId = :contractId ORDER BY dueAt")
    suspend fun getContractInstallmentsOnce(contractId: Long): List<InstallmentEntity>

    @Query("UPDATE contracts SET productName = :productName, notes = :notes WHERE id = :contractId AND status != 'CANCELLED'")
    suspend fun updateContractDetails(contractId: Long, productName: String, notes: String?): Int

    @Query("UPDATE installments SET status = 'CANCELLED' WHERE contractId = :contractId AND paidPiasters < amountPiasters")
    suspend fun markUnpaidInstallmentsCancelled(contractId: Long): Int

    @Query("UPDATE contracts SET purchaseCostCiphertext = :ciphertext, purchaseCostPiasters = NULL, purchaseCostPaidFromCash = :paidFromCash WHERE id = :contractId AND status = 'ACTIVE'")
    suspend fun updateContractPurchaseCostFields(contractId: Long, ciphertext: String, paidFromCash: Boolean): Int
    @Query("SELECT COUNT(*) FROM cash_entries WHERE contractId = :contractId AND direction = 'OUT' AND title = 'تكلفة شراء المنتج'")
    suspend fun countContractPurchaseCostEntries(contractId: Long): Int

    @Query("UPDATE contracts SET productName = :productName, notes = :notes, productPhotoUri = :productPhotoUri, cashPricePiasters = :cashPrice, increasePercent = :increasePercent, downPaymentPiasters = :downPayment, totalInstallmentPiasters = :total, installmentCount = :installmentCount, firstDueAt = :firstDueAt, scheduleType = :scheduleType WHERE id = :contractId AND status = 'ACTIVE'")
    suspend fun updateContractFinancialFields(
        contractId: Long, productName: String, notes: String?, productPhotoUri: String?, cashPrice: Long, increasePercent: Double, downPayment: Long,
        total: Long, installmentCount: Int, firstDueAt: Long, scheduleType: String
    ): Int

    @Query("UPDATE installments SET amountPiasters = :amount, dueAt = :dueAt, status = :status WHERE id = :installmentId AND status != 'CANCELLED'")
    suspend fun updateInstallmentScheduleRow(installmentId: Long, amount: Long, dueAt: Long, status: String): Int

    @Query("DELETE FROM installments WHERE id = :installmentId AND paidPiasters = 0 AND status != 'CANCELLED'")
    suspend fun deleteUnusedInstallment(installmentId: Long): Int

    @Transaction
    suspend fun reviseContractFinancials(
        contractId: Long,
        productName: String,
        notes: String?,
        cashPrice: Long,
        increasePercent: Double,
        downPayment: Long,
        total: Long,
        installmentCount: Int,
        firstDueAt: Long,
        scheduleType: String,
        productPhotoUri: String? = null,
        manualInstallmentPiasters: Long? = null,
        purchaseCostCiphertext: String? = null,
        purchaseCostPaidFromCash: Boolean? = null,
        previousPurchaseCostPiasters: Long? = null,
        newPurchaseCostPiasters: Long? = null
    ): Long {
        require(cashPrice > 0) { "Cash price must be positive" }
        require(increasePercent.isFinite() && increasePercent >= 0.0) { "Invalid increase percentage" }
        require(downPayment >= 0 && downPayment <= cashPrice) { "Invalid down payment" }
        require(installmentCount > 0) { "Installment count must be positive" }
        require(firstDueAt > 0L) { "First due date is required" }
        require(scheduleType == "MONTHLY") { "Installment schedules must be monthly" }
        val contract = getContract(contractId) ?: error("Contract not found")
        require(contract.status == "ACTIVE") { "Only active contracts can be edited" }

        val current = getContractInstallmentsOnce(contractId)
            .filter { it.status != "CANCELLED" }
            .sortedBy { it.dueAt }
        val fullyPaid = current.filter { it.paidPiasters >= it.amountPiasters }
        val partiallyPaid = current.filter { it.paidPiasters > 0 && it.paidPiasters < it.amountPiasters }
        val unpaid = current.filter { it.paidPiasters == 0L }
        require(productName.isNotBlank()) { "اسم المنتج مطلوب." }
        require(installmentCount >= fullyPaid.size) {
            "لا يمكن تقليل عدد الأقساط عن عدد الأقساط التي تم سدادها بالكامل."
        }

        val paidSoFar = current.sumOf { it.paidPiasters }
        val remaining = total - downPayment - paidSoFar
        require(remaining >= 0L) {
            "التعديل سيجعل المبالغ المسددة أكبر من إجمالي العملية الجديد؛ راجع المقدم أو السعر."
        }

        val slotCount = installmentCount - fullyPaid.size
        require(slotCount >= partiallyPaid.size && (remaining == 0L || slotCount >= 1)) {
            "عدد الأقساط الجديد أقل من عدد الأقساط التي لها تحصيلات جزئية."
        }

        check(updateContractFinancialFields(
            contractId, productName.trim(), notes?.trim()?.ifBlank { null }, productPhotoUri, cashPrice, increasePercent, downPayment, total,
            installmentCount, firstDueAt, scheduleType
        ) == 1) { "تعذر تحديث بيانات العملية" }

        val downPaymentDelta = downPayment - contract.downPaymentPiasters
        if (downPaymentDelta != 0L) {
            addCashEntry(CashEntryEntity(
                title = if (downPaymentDelta > 0L) "تحصيل فرق مقدم العملية" else "رد فرق مقدم العملية",
                amountPiasters = kotlin.math.abs(downPaymentDelta),
                direction = if (downPaymentDelta > 0L) "IN" else "OUT",
                customerId = contract.customerId,
                contractId = contractId,
                note = "تسوية تلقائية ناتجة عن تعديل مقدم العملية."
            ))
        }
        if (purchaseCostCiphertext != null && purchaseCostPaidFromCash != null &&
            previousPurchaseCostPiasters != null && newPurchaseCostPiasters != null) {
            check(updateContractPurchaseCostFields(contractId, purchaseCostCiphertext, purchaseCostPaidFromCash) == 1) {
                "تعذر تحديث تكلفة شراء المنتج."
            }
            val hasOriginalCostEntry = countContractPurchaseCostEntries(contractId) > 0
            when {
                !contract.purchaseCostPaidFromCash && purchaseCostPaidFromCash -> addCashEntry(CashEntryEntity(
                    title = "تكلفة شراء المنتج",
                    amountPiasters = newPurchaseCostPiasters,
                    direction = "OUT",
                    customerId = contract.customerId,
                    contractId = contractId,
                    note = "تسجيل تلقائي لتكلفة الشراء بعد تغيير طريقة الدفع."
                ))
                contract.purchaseCostPaidFromCash && !purchaseCostPaidFromCash && hasOriginalCostEntry -> addCashEntry(CashEntryEntity(
                    title = "رد تكلفة شراء المنتج",
                    amountPiasters = previousPurchaseCostPiasters,
                    direction = "IN",
                    customerId = contract.customerId,
                    contractId = contractId,
                    note = "رد تلقائي لتكلفة الشراء بعد تغيير طريقة الدفع."
                ))
                contract.purchaseCostPaidFromCash && purchaseCostPaidFromCash && hasOriginalCostEntry &&
                    newPurchaseCostPiasters != previousPurchaseCostPiasters -> {
                    val delta = newPurchaseCostPiasters - previousPurchaseCostPiasters
                    addCashEntry(CashEntryEntity(
                        title = if (delta > 0L) "تسوية تكلفة شراء المنتج" else "رد فرق تكلفة شراء المنتج",
                        amountPiasters = kotlin.math.abs(delta),
                        direction = if (delta > 0L) "OUT" else "IN",
                        customerId = contract.customerId,
                        contractId = contractId,
                        note = "تسوية تلقائية لفرق تكلفة الشراء بعد التعديل."
                    ))
                }
                contract.purchaseCostPaidFromCash && purchaseCostPaidFromCash && !hasOriginalCostEntry -> addCashEntry(CashEntryEntity(
                    title = "تكلفة شراء المنتج",
                    amountPiasters = newPurchaseCostPiasters,
                    direction = "OUT",
                    customerId = contract.customerId,
                    contractId = contractId,
                    note = "تسجيل تكلفة الشراء في الصندوق لتصحيح سجل العملية."
                ))
            }
        }

        if (remaining == 0L) {
            partiallyPaid.forEach { row ->
                check(updateInstallmentScheduleRow(row.id, row.paidPiasters, row.dueAt, "PAID") == 1)
            }
            unpaid.forEach { check(deleteUnusedInstallment(it.id) == 1) }
            updateContractStatus(contractId, "COMPLETED")
            return 0L
        }

        val slots = slotCount
        val reusable = partiallyPaid.sortedBy { it.dueAt } + unpaid.sortedBy { it.dueAt }
        require(remaining >= slots.toLong()) { "المبلغ المتبقي لا يكفي لعدد الأقساط المحدد." }
        if (manualInstallmentPiasters != null) {
            require(manualInstallmentPiasters > 0L) { "قيمة القسط اليدوي يجب أن تكون أكبر من صفر." }
            require(if (slots == 1) manualInstallmentPiasters == remaining else manualInstallmentPiasters <= (remaining - 1L) / (slots - 1L)) {
                "قيمة القسط اليدوي كبيرة بالنسبة للمتبقي وعدد الأقساط."
            }
        }
        val baseExtra = manualInstallmentPiasters ?: (remaining / slots)
        var remainder = if (manualInstallmentPiasters == null) remaining % slots else remaining - baseExtra * (slots - 1L)
        val anchorDay = Calendar.getInstance().apply { timeInMillis = firstDueAt }.get(Calendar.DAY_OF_MONTH)

        for (index in 0 until slots) {
            val dueCalendar = Calendar.getInstance().apply {
                timeInMillis = firstDueAt
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, index)
                set(Calendar.DAY_OF_MONTH, minOf(anchorDay, getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            val old = reusable.getOrNull(index)
            val alreadyPaid = old?.paidPiasters ?: 0L
            val extra = if (manualInstallmentPiasters != null && index == slots - 1) remainder else baseExtra + if (manualInstallmentPiasters == null && remainder-- > 0) 1L else 0L
            val amount = alreadyPaid + extra
            val status = when {
                amount <= alreadyPaid -> "PAID"
                alreadyPaid > 0 -> "PARTIAL"
                else -> "UPCOMING"
            }
            if (old != null) {
                check(updateInstallmentScheduleRow(old.id, amount, dueCalendar.timeInMillis, status) == 1) {
                    "تعذر تحديث أحد الأقساط"
                }
            } else {
                addInstallments(listOf(InstallmentEntity(
                    contractId = contractId,
                    amountPiasters = amount,
                    dueAt = dueCalendar.timeInMillis,
                    paidPiasters = 0L,
                    status = status
                )))
            }
        }
        reusable.drop(slots).forEach { row ->
            check(row.paidPiasters == 0L && deleteUnusedInstallment(row.id) == 1) {
                "تعذر إزالة قسط غير مستخدم"
            }
        }
        return remaining
    }

    @Transaction
    suspend fun cancelContract(contractId: Long): Boolean {
        val contract = getContract(contractId) ?: return false
        if (contract.status == "CANCELLED" || contract.status == "COMPLETED") return false
        updateContractStatus(contractId, "CANCELLED")
        markUnpaidInstallmentsCancelled(contractId)
        return true
    }

    @Transaction
    suspend fun rescheduleRemainingInstallments(contractId: Long, firstDueAt: Long, scheduleType: String): Int {
        require(scheduleType == "MONTHLY") { "Installment schedules must be monthly" }
        val contract = getContract(contractId) ?: error("Contract not found")
        require(contract.status == "ACTIVE") { "Only active contracts can be rescheduled" }
        val unpaid = getContractInstallmentsOnce(contractId).filter { it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters }.sortedBy { it.dueAt }
        if (unpaid.isEmpty()) return 0
        val anchorDay = Calendar.getInstance().apply { timeInMillis = firstDueAt }.get(Calendar.DAY_OF_MONTH)
        unpaid.forEachIndexed { index, installment ->
            val dueCalendar = Calendar.getInstance().apply {
                timeInMillis = firstDueAt
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, index)
                set(Calendar.DAY_OF_MONTH, minOf(anchorDay, getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            updateInstallmentDueDate(installment.id, dueCalendar.timeInMillis)
        }
        return unpaid.size
    }

    @Transaction
    suspend fun settleContractEarly(contractId: Long): Long {
        val contract = getContract(contractId) ?: error("Contract not found")
        require(contract.status == "ACTIVE") { "Only active contracts can be settled" }
        val unpaid = getContractInstallmentsOnce(contractId).filter { it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters }
        val outstanding = unpaid.sumOf { it.amountPiasters - it.paidPiasters }
        require(outstanding > 0) { "No outstanding balance" }
        val receiptNumber = "AQ-" + UUID.randomUUID().toString().take(8).uppercase()
        unpaid.forEach { installment ->
            val remaining = installment.amountPiasters - installment.paidPiasters
            check(applyPaymentToInstallment(installment.id, remaining) == 1) { "Could not settle installment" }
            addPayment(PaymentEntity(
                installmentId = installment.id,
                amountPiasters = remaining,
                note = "سداد مبكر للعملية #$contractId",
                receiptNumber = receiptNumber
            ))
        }
        updateContractStatus(contractId, "COMPLETED")
        return outstanding
    }

    @Transaction
    suspend fun addContractWithSchedule(
        contract: ContractEntity,
        schedule: List<InstallmentEntity>,
        downPaymentEntry: CashEntryEntity?,
        purchaseCostEntry: CashEntryEntity?
    ): Long {
        val contractId = addContract(contract)
        if (downPaymentEntry != null) addCashEntry(downPaymentEntry.copy(customerId = contract.customerId, contractId = contractId))
        if (purchaseCostEntry != null) addCashEntry(purchaseCostEntry.copy(customerId = contract.customerId, contractId = contractId))
        addInstallments(schedule.map { it.copy(contractId = contractId) })
        return contractId
    }

    /** Allocate one received amount to a contract, FIFO by default or to one selected installment. */
    @Transaction
    suspend fun recordContractPayment(contractId: Long, amountPiasters: Long, selectedInstallmentId: Long?, note: String?): String {
        require(amountPiasters > 0L) { "يجب أن يكون مبلغ التحصيل أكبر من صفر." }
        val contract = getContract(contractId) ?: error("العملية غير موجودة.")
        require(contract.status == "ACTIVE") { "لا يمكن التحصيل على عملية غير نشطة." }
        val openRows = getContractInstallmentsOnce(contractId).filter { it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters }.sortedWith(compareBy<InstallmentEntity> { it.dueAt }.thenBy { it.id })
        require(openRows.isNotEmpty()) { "لا توجد أقساط متبقية لهذه العملية." }
        val totalOutstanding = openRows.sumOf { it.amountPiasters - it.paidPiasters }
        require(amountPiasters <= totalOutstanding) { "المبلغ أكبر من إجمالي المتبقي للعملية." }
        val targets = if (selectedInstallmentId == null) openRows else {
            val selected = openRows.firstOrNull { it.id == selectedInstallmentId } ?: error("القسط المحدد غير متاح أو مكتمل.")
            require(amountPiasters <= selected.amountPiasters - selected.paidPiasters) { "المبلغ أكبر من متبقي القسط المحدد." }
            listOf(selected)
        }
        var left = amountPiasters
        val receiptNumber = "AQ-" + UUID.randomUUID().toString().take(8).uppercase()
        val allocations = mutableListOf<String>()
        for (row in targets) {
            if (left == 0L) break
            val applied = minOf(left, row.amountPiasters - row.paidPiasters)
            check(applyPaymentToInstallment(row.id, applied) == 1) { "تعذر تحديث القسط." }
            addPayment(PaymentEntity(installmentId = row.id, amountPiasters = applied, note = note?.trim()?.ifBlank { null } ?: "تحصيل للعملية #" + contractId, receiptNumber = receiptNumber))
            allocations += "القسط #" + row.id + ": " + (applied / 100.0) + " ج.م"
            left -= applied
        }
        check(left == 0L) { "تعذر توزيع كامل مبلغ التحصيل." }
        if (countUnpaidInstallments(contractId) == 0) updateContractStatus(contractId, "COMPLETED")
        return allocations.joinToString(" • ")
    }
    @Transaction
    suspend fun recordPayment(installmentId: Long, amountPiasters: Long, note: String?): Long {
        require(amountPiasters > 0) { "Payment must be positive" }
        val installment = getInstallment(installmentId) ?: error("Installment not found")
        require(amountPiasters <= installment.amountPiasters - installment.paidPiasters) { "Payment exceeds remaining amount" }
        check(applyPaymentToInstallment(installmentId, amountPiasters) == 1) { "Payment could not be applied" }
        val receiptNumber = "AQ-" + UUID.randomUUID().toString().take(8).uppercase()
        val paymentId = addPayment(PaymentEntity(installmentId = installmentId, amountPiasters = amountPiasters, note = note, receiptNumber = receiptNumber))
        if (countUnpaidInstallments(installment.contractId) == 0) updateContractStatus(installment.contractId, "COMPLETED")
        return paymentId
    }

    @Query("SELECT * FROM payments WHERE id = :id LIMIT 1") suspend fun getPaymentById(id: Long): PaymentEntity?
    @Query("SELECT COALESCE(SUM(amountPiasters), 0) FROM payments WHERE installmentId = :installmentId") suspend fun sumPaymentsForInstallment(installmentId: Long): Long
    @Query("UPDATE payments SET amountPiasters = :amount, paidAt = :paidAt, note = :note, receiptNumber = :receiptNumber WHERE id = :id") suspend fun updatePaymentFields(id: Long, amount: Long, paidAt: Long, note: String?, receiptNumber: String?): Int
    @Query("DELETE FROM payments WHERE id = :id") suspend fun deletePaymentById(id: Long): Int
    @Query("UPDATE installments SET paidPiasters = :paid, status = CASE WHEN :paid >= amountPiasters THEN 'PAID' WHEN :paid > 0 THEN 'PARTIAL' ELSE 'UPCOMING' END WHERE id = :id") suspend fun recalculateInstallmentPaid(id: Long, paid: Long): Int
    @Query("UPDATE installments SET amountPiasters = :amount, dueAt = :dueAt, note = :note, status = CASE WHEN paidPiasters >= :amount THEN 'PAID' WHEN paidPiasters > 0 THEN 'PARTIAL' ELSE 'UPCOMING' END WHERE id = :id") suspend fun updateInstallmentFields(id: Long, amount: Long, dueAt: Long, note: String?): Int
    @Query("UPDATE contracts SET totalInstallmentPiasters = :total, installmentCount = :count WHERE id = :id") suspend fun updateContractTotals(id: Long, total: Long, count: Int): Int
    @Query("SELECT * FROM contracts WHERE customerId = :customerId") suspend fun getCustomerContractsOnce(customerId: Long): List<ContractEntity>
    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1") suspend fun observeCustomerOnce(id: Long): CustomerEntity?
    @Query("DELETE FROM payments WHERE installmentId IN (SELECT id FROM installments WHERE contractId = :contractId)") suspend fun deleteContractPayments(contractId: Long): Int
    @Query("DELETE FROM installments WHERE contractId = :contractId") suspend fun deleteContractInstallments(contractId: Long): Int
    @Query("DELETE FROM expenses WHERE contractId = :contractId") suspend fun deleteContractExpenses(contractId: Long): Int
    @Query("DELETE FROM cash_entries WHERE contractId = :contractId") suspend fun deleteContractCashEntries(contractId: Long): Int
    @Query("DELETE FROM contracts WHERE id = :contractId") suspend fun deleteContractRow(contractId: Long): Int
    @Query("DELETE FROM expenses WHERE customerId = :customerId") suspend fun deleteCustomerExpenses(customerId: Long): Int
    @Query("DELETE FROM cash_entries WHERE customerId = :customerId") suspend fun deleteCustomerCashEntries(customerId: Long): Int
    @Query("DELETE FROM customers WHERE id = :customerId") suspend fun deleteCustomerRow(customerId: Long): Int
    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1") suspend fun getExpenseById(id: Long): ExpenseEntity?
    @Query("UPDATE expenses SET title = :title, amountPiasters = :amount, category = :category, note = :note, createdAt = :createdAt, paidFromCash = :paidFromCash, customerId = :customerId, contractId = :contractId WHERE id = :id")
    suspend fun updateExpenseFields(id: Long, title: String, amount: Long, category: String, note: String?, createdAt: Long, paidFromCash: Boolean, customerId: Long?, contractId: Long?): Int
    @Query("DELETE FROM expenses WHERE id = :id") suspend fun deleteExpenseById(id: Long): Int
    @Query("DELETE FROM expenses WHERE id IN (:ids)") suspend fun deleteExpensesByIds(ids: List<Long>): Int
    @Query("SELECT * FROM cash_entries WHERE id = :id LIMIT 1") suspend fun getCashEntryById(id: Long): CashEntryEntity?
    @Query("UPDATE cash_entries SET title = :title, amountPiasters = :amount, direction = :direction, createdAt = :createdAt, note = :note, customerId = :customerId, contractId = :contractId WHERE id = :id AND direction != 'OPENING_ADJUSTMENT'")
    suspend fun updateCashEntryFields(id: Long, title: String, amount: Long, direction: String, createdAt: Long, note: String?, customerId: Long?, contractId: Long?): Int
    @Query("DELETE FROM cash_entries WHERE id = :id AND direction != 'OPENING_ADJUSTMENT'") suspend fun deleteCashEntryById(id: Long): Int
    @Query("DELETE FROM cash_entries WHERE id IN (:ids) AND direction != 'OPENING_ADJUSTMENT'") suspend fun deleteCashEntriesByIds(ids: List<Long>): Int

    @Transaction
    suspend fun updatePaymentSafely(id: Long, amount: Long, paidAt: Long, note: String?, receiptNumber: String? = null): Boolean {
        require(amount > 0L && paidAt > 0L) { "راجع مبلغ الدفعة وتاريخها." }
        val payment = getPaymentById(id) ?: return false
        val installment = getInstallment(payment.installmentId) ?: error("القسط المرتبط بالدفعة غير موجود.")
        val others = sumPaymentsForInstallment(installment.id) - payment.amountPiasters
        require(others + amount <= installment.amountPiasters) { "مجموع الدفعات سيتجاوز قيمة القسط." }
        check(updatePaymentFields(id, amount, paidAt, note?.trim()?.ifBlank { null }, receiptNumber?.trim()?.ifBlank { null }) == 1)
        check(recalculateInstallmentPaid(installment.id, sumPaymentsForInstallment(installment.id)) == 1)
        val contract = getContract(installment.contractId)
        if (contract != null && contract.status != "CANCELLED") {
            updateContractStatus(contract.id, if (countUnpaidInstallments(contract.id) == 0) "COMPLETED" else "ACTIVE")
        }
        return true
    }

    @Transaction
    suspend fun deletePaymentSafely(id: Long): Boolean {
        val payment = getPaymentById(id) ?: return false
        val installment = getInstallment(payment.installmentId) ?: error("القسط المرتبط بالدفعة غير موجود.")
        check(deletePaymentById(id) == 1)
        check(recalculateInstallmentPaid(installment.id, sumPaymentsForInstallment(installment.id)) == 1)
        val contract = getContract(installment.contractId)
        if (contract != null && contract.status != "CANCELLED") updateContractStatus(contract.id, if (countUnpaidInstallments(contract.id) == 0) "COMPLETED" else "ACTIVE")
        return true
    }

    @Transaction
    suspend fun updateInstallmentSafely(id: Long, amount: Long, dueAt: Long, note: String? = null): Boolean {
        require(amount > 0L && dueAt > 0L) { "راجع قيمة القسط وتاريخه." }
        val row = getInstallment(id) ?: return false
        val paid = sumPaymentsForInstallment(id)
        require(amount >= paid) { "قيمة القسط لا يمكن أن تقل عن إجمالي ما تم تحصيله." }
        val contract = getContract(row.contractId) ?: error("العملية المرتبطة بالقسط غير موجودة.")
        val newTotal = contract.totalInstallmentPiasters + amount - row.amountPiasters
        require(newTotal >= contract.downPaymentPiasters) { "التعديل غير صالح." }
        check(updateInstallmentFields(id, amount, dueAt, note?.trim()?.ifBlank { null }) == 1)
        check(updateContractTotals(contract.id, newTotal, contract.installmentCount) == 1)
        if (contract.status != "CANCELLED") updateContractStatus(contract.id, if (countUnpaidInstallments(contract.id) == 0) "COMPLETED" else "ACTIVE")
        return true
    }

    @Transaction
    suspend fun deleteInstallmentSafely(id: Long): Boolean {
        val row = getInstallment(id) ?: return false
        val contract = getContract(row.contractId) ?: error("العملية المرتبطة بالقسط غير موجودة.")
        val newTotal = contract.totalInstallmentPiasters - row.amountPiasters
        require(newTotal >= contract.downPaymentPiasters) { "لا يمكن حذف هذا القسط دون تعديل المقدم." }
        deletePaymentRowsForInstallment(id)
        check(deleteInstallmentRow(id) == 1)
        check(updateContractTotals(contract.id, newTotal, (contract.installmentCount - 1).coerceAtLeast(0)) == 1)
        if (contract.status != "CANCELLED") updateContractStatus(contract.id, if (countUnpaidInstallments(contract.id) == 0) "COMPLETED" else "ACTIVE")
        return true
    }
    @Query("DELETE FROM payments WHERE installmentId = :installmentId") suspend fun deletePaymentRowsForInstallment(installmentId: Long): Int
    @Query("DELETE FROM installments WHERE id = :installmentId") suspend fun deleteInstallmentRow(installmentId: Long): Int

    @Transaction
    suspend fun deleteInstallmentsSafely(ids: List<Long>): Int {
        var deleted = 0
        ids.distinct().forEach { id -> if (deleteInstallmentSafely(id)) deleted++ }
        return deleted
    }

    @Transaction
    suspend fun deletePaymentsSafely(ids: List<Long>): Int {
        var deleted = 0
        ids.distinct().forEach { id -> if (deletePaymentSafely(id)) deleted++ }
        return deleted
    }

    @Transaction
    suspend fun deleteContractSafely(contractId: Long): Boolean {
        if (getContract(contractId) == null) return false
        deleteContractPayments(contractId); deleteContractInstallments(contractId)
        deleteContractExpenses(contractId); deleteContractCashEntries(contractId)
        check(deleteContractRow(contractId) == 1)
        return true
    }

    @Transaction
    suspend fun deleteCustomerSafely(customerId: Long): Boolean {
        if (observeCustomerOnce(customerId) == null) return false
        getCustomerContractsOnce(customerId).forEach { deleteContractSafely(it.id) }
        deleteCustomerExpenses(customerId); deleteCustomerCashEntries(customerId)
        return deleteCustomerRow(customerId) == 1
    }

    @Transaction
    suspend fun deleteContractsSafely(ids: List<Long>): Int {
        var deleted = 0
        ids.distinct().forEach { if (deleteContractSafely(it)) deleted++ }
        return deleted
    }

    @Transaction
    suspend fun deleteCustomersSafely(ids: List<Long>): Int {
        var deleted = 0
        ids.distinct().forEach { if (deleteCustomerSafely(it)) deleted++ }
        return deleted
    }

}
