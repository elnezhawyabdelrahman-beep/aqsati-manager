package com.aqsati.manager.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.core.app.NotificationManagerCompat
import androidx.work.workDataOf
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Every personal installment owns its own due and overdue work.
 * Scheduling one installment must never cancel another installment of the same purchase.
 */
object PersonalReminderScheduler {
    private fun dueWorkName(purchaseId: Long, installmentId: Long) =
        "personal_due_${purchaseId}_${installmentId}"

    private fun overdueWorkName(purchaseId: Long, installmentId: Long) =
        "personal_overdue_${purchaseId}_${installmentId}"

    private fun enqueue(
        context: Context,
        name: String,
        purchaseId: Long,
        installmentId: Long,
        delay: Long,
        overdue: Boolean,
        overdueAt: Long = 0L
    ) {
        val request = OneTimeWorkRequestBuilder<PersonalReminderWorker>()
            .setInputData(workDataOf(
                "purchaseId" to purchaseId,
                "installmentId" to installmentId,
                "overdue" to overdue,
                "overdueAt" to overdueAt,
                "reminderAt" to if (overdue) 0L else delay + System.currentTimeMillis()
            ))
            .addTag("personal_purchase_$purchaseId")
            .addTag("personal_installment_$installmentId")
            .setInitialDelay(delay.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    fun schedule(
        context: Context,
        purchaseId: Long,
        installmentId: Long,
        dueAt: Long,
        daysBefore: Int,
        hour: Int,
        minute: Int
    ) {
        val dueDayEnd = Calendar.getInstance().apply {
            timeInMillis = dueAt
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        val due = Calendar.getInstance().apply {
            timeInMillis = dueAt
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val personalPrefs = context.getSharedPreferences("aqsati_personal_settings", Context.MODE_PRIVATE)
        val defaultReminderAt = (due.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -daysBefore.coerceIn(0, 30))
        }.timeInMillis
        val reminderAt = personalPrefs.getLong("personal_reminder_at_$installmentId", defaultReminderAt)
        val reminderEnabled = personalPrefs.getBoolean("personal_reminder_enabled_purchase_$purchaseId", true)
        val graceDays = context.getSharedPreferences("aqsati_personal_settings", Context.MODE_PRIVATE)
            .getInt("personal_grace_days", 2).coerceIn(0, 7)
        val defaultOverdueAt = (due.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, graceDays)
        }.timeInMillis
        val savedOverdueAt = context.getSharedPreferences("aqsati_personal_settings", Context.MODE_PRIVATE)
            .getLong("personal_overdue_at_$installmentId", 0L)
        val overdueAt = if (savedOverdueAt >= due.timeInMillis + TimeUnit.DAYS.toMillis(1)) savedOverdueAt else defaultOverdueAt

        if (reminderEnabled && reminderAt > System.currentTimeMillis() && reminderAt < dueDayEnd) {
            enqueue(context, dueWorkName(purchaseId, installmentId), purchaseId, installmentId,
                reminderAt - System.currentTimeMillis(), false, reminderAt)
        } else {
            WorkManager.getInstance(context).cancelUniqueWork(dueWorkName(purchaseId, installmentId))
        }
        if (overdueAt > System.currentTimeMillis()) {
            enqueue(context, overdueWorkName(purchaseId, installmentId), purchaseId, installmentId,
                overdueAt - System.currentTimeMillis(), true, overdueAt)
        } else {
            WorkManager.getInstance(context).cancelUniqueWork(overdueWorkName(purchaseId, installmentId))
        }
    }

    fun cancelInstallment(context: Context, purchaseId: Long, installmentId: Long) {
        val manager = WorkManager.getInstance(context)
        manager.cancelUniqueWork(dueWorkName(purchaseId, installmentId))
        manager.cancelUniqueWork(overdueWorkName(purchaseId, installmentId))
        val baseId = purchaseId * 62L + installmentId * 2L
        NotificationManagerCompat.from(context).cancel(baseId.toInt())
        NotificationManagerCompat.from(context).cancel((baseId + 1L).toInt())
        NotificationInbox.delete(context, "personal", "personal_due_$installmentId")
        NotificationInbox.delete(context, "personal", "personal_overdue_$installmentId")
    }

    fun cancelPurchase(context: Context, purchaseId: Long) {
        WorkManager.getInstance(context).cancelAllWorkByTag("personal_purchase_$purchaseId")
    }
}
