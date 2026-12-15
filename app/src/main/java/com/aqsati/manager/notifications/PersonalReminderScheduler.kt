package com.aqsati.manager.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.Calendar
import java.util.concurrent.TimeUnit

object PersonalReminderScheduler {
    private fun enqueue(context: Context, name: String, purchaseId: Long, installmentId: Long, delay: Long, overdue: Boolean) {
        val request = OneTimeWorkRequestBuilder<PersonalReminderWorker>()
            .setInputData(workDataOf("purchaseId" to purchaseId, "installmentId" to installmentId, "overdue" to overdue))
            .addTag("personal_purchase_$purchaseId")
            .setInitialDelay(delay.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    fun schedule(context: Context, purchaseId: Long, installmentId: Long, dueAt: Long, daysBefore: Int, hour: Int, minute: Int) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelAllWorkByTag("personal_purchase_$purchaseId")
        val due = Calendar.getInstance().apply {
            timeInMillis = dueAt
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val reminderAt = (due.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -daysBefore.coerceIn(0, 30)) }.timeInMillis
        val graceDays = context.getSharedPreferences("aqsati_personal_settings", Context.MODE_PRIVATE)
            .getInt("personal_grace_days", 2).coerceIn(0, 7)
        val overdueAt = (due.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, graceDays) }.timeInMillis
        enqueue(context, "personal_due_$purchaseId", purchaseId, installmentId, reminderAt - System.currentTimeMillis(), false)
        enqueue(context, "personal_overdue_$purchaseId", purchaseId, installmentId, overdueAt - System.currentTimeMillis(), true)
    }
}
