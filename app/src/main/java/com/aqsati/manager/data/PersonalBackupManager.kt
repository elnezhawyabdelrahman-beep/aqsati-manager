package com.aqsati.manager.data

import org.json.JSONArray
import org.json.JSONObject

/** A completely separate export format for personal purchases; it never touches business data. */
class PersonalBackupManager(private val dao: PersonalInstallmentsDao) {
    suspend fun exportJson(): String {
        val root = JSONObject().put("format", "aqsati-personal-backup").put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
        root.put("sellers", JSONArray().apply { dao.backupSellers().forEach { s ->
            put(JSONObject().put("id", s.id).put("name", s.name).put("phone", s.phone ?: JSONObject.NULL)
                .put("address", s.address ?: JSONObject.NULL).put("notes", s.notes ?: JSONObject.NULL)
                .put("photoUri", s.photoUri ?: JSONObject.NULL).put("createdAt", s.createdAt))
        } })
        root.put("purchases", JSONArray().apply { dao.backupPurchases().forEach { p ->
            put(JSONObject().put("id", p.id).put("sellerId", p.sellerId).put("productName", p.productName)
                .put("totalPiasters", p.totalPiasters).put("downPaymentPiasters", p.downPaymentPiasters)
                .put("installmentCount", p.installmentCount).put("firstDueAt", p.firstDueAt)
                .put("reminderDaysBefore", p.reminderDaysBefore).put("reminderHour", p.reminderHour)
                .put("reminderMinute", p.reminderMinute).put("createdAt", p.createdAt).put("status", p.status))
        } })
        root.put("installments", JSONArray().apply { dao.backupInstallments().forEach { i ->
            put(JSONObject().put("id", i.id).put("purchaseId", i.purchaseId).put("amountPiasters", i.amountPiasters)
                .put("dueAt", i.dueAt).put("paidPiasters", i.paidPiasters).put("status", i.status))
        } })
        root.put("payments", JSONArray().apply { dao.backupPayments().forEach { p ->
            put(JSONObject().put("id", p.id).put("installmentId", p.installmentId).put("amountPiasters", p.amountPiasters)
                .put("paidAt", p.paidAt).put("note", p.note ?: JSONObject.NULL))
        } })
        return root.toString(2)
    }

    suspend fun restoreJson(json: String) {
        val root = JSONObject(json)
        require(root.optString("format") == "aqsati-personal-backup") { "هذا ليس ملف نسخة أقساطي الشخصية." }
        require(root.optInt("version", -1) == 1) { "إصدار النسخة الشخصية غير مدعوم." }
        val sellers = root.getJSONArray("sellers").objects { o ->
            PersonalSellerEntity(o.getLong("id"), o.getString("name"), o.nullableString("phone"),
                o.nullableString("address"), o.nullableString("notes"), o.nullableString("photoUri"), o.optLong("createdAt"))
        }
        val purchases = root.getJSONArray("purchases").objects { o ->
            PersonalPurchaseEntity(o.getLong("id"), o.getLong("sellerId"), o.getString("productName"),
                o.getLong("totalPiasters"), o.getLong("downPaymentPiasters"), o.getInt("installmentCount"),
                o.getLong("firstDueAt"), o.optInt("reminderDaysBefore", 1), o.optInt("reminderHour", 9),
                o.optInt("reminderMinute", 0), o.optLong("createdAt"), o.optString("status", "ACTIVE"))
        }
        val installments = root.getJSONArray("installments").objects { o ->
            PersonalInstallmentEntity(o.getLong("id"), o.getLong("purchaseId"), o.getLong("amountPiasters"),
                o.getLong("dueAt"), o.optLong("paidPiasters"), o.optString("status", "UPCOMING"))
        }
        val payments = root.getJSONArray("payments").objects { o ->
            PersonalPaymentEntity(o.getLong("id"), o.getLong("installmentId"), o.getLong("amountPiasters"),
                o.optLong("paidAt"), o.nullableString("note"))
        }
        require(purchases.all { p -> sellers.any { it.id == p.sellerId } }) { "يوجد منتج مرتبط ببائع غير موجود." }
        require(installments.all { i -> purchases.any { it.id == i.purchaseId } }) { "يوجد قسط مرتبط بمنتج غير موجود." }
        require(payments.all { p -> installments.any { it.id == p.installmentId } }) { "يوجد سداد مرتبط بقسط غير موجود." }
        require(installments.all { it.amountPiasters > 0 && it.paidPiasters in 0..it.amountPiasters }) { "قيم الأقساط في النسخة غير صالحة." }
        require(payments.all { it.amountPiasters > 0 }) { "يوجد سجل سداد بقيمة غير صالحة." }
        dao.replacePersonalData(sellers, purchases, installments, payments)
    }

    private inline fun <T> JSONArray.objects(mapper: (JSONObject) -> T): List<T> =
        (0 until length()).map { mapper(getJSONObject(it)) }
    private fun JSONObject.nullableString(key: String): String? = if (isNull(key)) null else optString(key)
}
