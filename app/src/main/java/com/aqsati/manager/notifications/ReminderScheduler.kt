package com.aqsati.manager.notifications

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    private const val WORK_NAME = "aqsati_installment_reminders"

    fun scheduleCustom(context: Context, contractId: Long, reminderAt: Long) {
        val name = "aqsati_custom_reminder_contract_$contractId"
        val delay = (reminderAt - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<InstallmentReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelCustom(context: Context, contractId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork("aqsati_custom_reminder_contract_$contractId")
    }

    fun schedule(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences("aqsati_settings", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("installment_reminders", enabled).apply()
        val manager = WorkManager.getInstance(context)
        if (!enabled) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<InstallmentReminderWorker>(15, TimeUnit.MINUTES).build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
