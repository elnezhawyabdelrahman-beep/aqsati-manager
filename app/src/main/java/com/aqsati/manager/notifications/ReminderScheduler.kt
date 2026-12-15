package com.aqsati.manager.notifications

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    private const val WORK_NAME = "aqsati_installment_reminders"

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
