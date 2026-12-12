package com.aqsati.manager.data

import org.json.JSONArray
import org.json.JSONObject

class BackupManager(private val dao: AqsatiDao) {
    suspend fun exportJson(): String {
        val root = JSONObject()
        root.put("format", "aqsati-backup")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("customers", JSONArray().apply { dao.backupCustomers().forEach { item ->
            put(JSONObject().apply {
                put("id", item.id); put("fullName", item.fullName); putNullable("phone", item.phone)
                putNullable("address", item.address); putNullable("nationalId", item.nationalId)
                putNullable("notes", item.notes); putNullable("photoUri", item.photoUri); put("createdAt", item.createdAt)
            })
        } })
        root.put("contracts", JSONArray().apply { dao.backupContracts().forEach { item ->
            put(JSONObject().apply {
                put("id", item.id); put("customerId", item.customerId); put("productName", item.productName)
                put("cashPricePiasters", item.cashPricePiasters); put("increasePercent", item.increasePercent)
                put("downPaymentPiasters", item.downPaymentPiasters); put("totalInstallmentPiasters", item.totalInstallmentPiasters)
                putNullable("purchaseCostCiphertext", item.purchaseCostCiphertext); put("createdAt", item.createdAt)
                putNullable("purchaseCostPiasters", item.purchaseCostPiasters); put("installmentCount", item.installmentCount)
                put("firstDueAt", item.firstDueAt); put("scheduleType", item.scheduleType); putNullable("notes", item.notes)
                putNullable("productPhotoUri", item.productPhotoUri); put("status", item.status)
                put("purchaseCostPaidFromCash", item.purchaseCostPaidFromCash)
            })
        } })
        root.put("installments", JSONArray().apply { dao.backupInstallments().forEach { item ->
            put(JSONObject().apply {
                put("id", item.id); put("contractId", item.contractId); put("amountPiasters", item.amountPiasters)
                put("dueAt", item.dueAt); put("paidPiasters", item.paidPiasters); put("status", item.status); putNullable("note", item.note)
            })
        } })
        root.put("payments", JSONArray().apply { dao.backupPayments().forEach { item ->
            put(JSONObject().apply {
                put("id", item.id); put("installmentId", item.installmentId); put("amountPiasters", item.amountPiasters)
                put("paidAt", item.paidAt); putNullable("note", item.note); putNullable("receiptNumber", item.receiptNumber)
            })
        } })
        root.put("expenses", JSONArray().apply { dao.backupExpenses().forEach { item ->
            put(JSONObject().apply {
                put("id", item.id); put("title", item.title); put("amountPiasters", item.amountPiasters)
                put("category", item.category); putNullable("note", item.note); put("createdAt", item.createdAt)
                put("paidFromCash", item.paidFromCash); putNullable("customerId", item.customerId); putNullable("contractId", item.contractId)
            })
        } })
        root.put("cashEntries", JSONArray().apply { dao.backupCashEntries().forEach { item ->
            put(JSONObject().apply {
                put("id", item.id); put("title", item.title); put("amountPiasters", item.amountPiasters)
                put("direction", item.direction); put("createdAt", item.createdAt); putNullable("note", item.note)
                putNullable("customerId", item.customerId); putNullable("contractId", item.contractId)
            })
        } })
        return root.toString(2)
    }

    suspend fun restoreJson(json: String) {
        val root = JSONObject(json)
        require(root.optString("format") == "aqsati-backup") { "ملف النسخة الاحتياطية غير صالح." }
        require(root.optInt("version", -1) == 1) { "إصدار النسخة الاحتياطية غير مدعوم." }

        val customers = root.getJSONArray("customers").toObjects { o ->
            CustomerEntity(o.getLong("id"), o.getString("fullName"), o.nullableString("phone"),
                o.nullableString("address"), o.nullableString("nationalId"), o.nullableString("notes"),
                o.nullableString("photoUri"), o.optLong("createdAt"))
        }
        val contracts = root.getJSONArray("contracts").toObjects { o ->
            ContractEntity(o.getLong("id"), o.getLong("customerId"), o.getString("productName"),
                o.getLong("cashPricePiasters"), o.getDouble("increasePercent"), o.getLong("downPaymentPiasters"),
                o.getLong("totalInstallmentPiasters"), o.nullableString("purchaseCostCiphertext"),
                o.optLong("createdAt"), o.nullableLong("purchaseCostPiasters"), o.optInt("installmentCount", 1),
                o.optLong("firstDueAt"), o.optString("scheduleType", "MONTHLY"), o.nullableString("notes"),
                o.nullableString("productPhotoUri"), o.optString("status", "ACTIVE"),
                o.optBoolean("purchaseCostPaidFromCash", false))
        }
        val installments = root.getJSONArray("installments").toObjects { o ->
            InstallmentEntity(o.getLong("id"), o.getLong("contractId"), o.getLong("amountPiasters"),
                o.getLong("dueAt"), o.optLong("paidPiasters"), o.optString("status", "UPCOMING"), o.nullableString("note"))
        }
        val payments = root.getJSONArray("payments").toObjects { o ->
            PaymentEntity(o.getLong("id"), o.getLong("installmentId"), o.getLong("amountPiasters"),
                o.optLong("paidAt"), o.nullableString("note"), o.nullableString("receiptNumber"))
        }
        val expenses = root.getJSONArray("expenses").toObjects { o ->
            ExpenseEntity(o.getLong("id"), o.getString("title"), o.getLong("amountPiasters"),
                o.optString("category", "OTHER"), o.nullableString("note"), o.optLong("createdAt"),
                o.optBoolean("paidFromCash", true), o.nullableLong("customerId"), o.nullableLong("contractId"))
        }
        val cashEntries = root.getJSONArray("cashEntries").toObjects { o ->
            CashEntryEntity(o.getLong("id"), o.getString("title"), o.getLong("amountPiasters"),
                o.getString("direction"), o.optLong("createdAt"), o.nullableString("note"),
                o.nullableLong("customerId"), o.nullableLong("contractId"))
        }
        require(contracts.all { c -> customers.any { it.id == c.customerId } }) { "النسخة تحتوي على عملية مرتبطة بعميل غير موجود." }
        require(installments.all { i -> contracts.any { it.id == i.contractId } }) { "النسخة تحتوي على قسط مرتبط بعملية غير موجودة." }
        require(payments.all { p -> installments.any { it.id == p.installmentId } }) { "النسخة تحتوي على تحصيل مرتبط بقسط غير موجود." }
        dao.replaceAllData(customers, contracts, installments, payments, expenses, cashEntries)
    }

    private fun JSONObject.putNullable(key: String, value: String?) { put(key, value ?: JSONObject.NULL) }
    private fun JSONObject.putNullable(key: String, value: Long?) { put(key, value ?: JSONObject.NULL) }
    private fun JSONObject.nullableString(key: String): String? = if (isNull(key)) null else optString(key)
    private fun JSONObject.nullableLong(key: String): Long? = if (isNull(key)) null else optLong(key)
    private inline fun <T> JSONArray.toObjects(mapper: (JSONObject) -> T): List<T> =
        (0 until length()).map { mapper(getJSONObject(it)) }
}
