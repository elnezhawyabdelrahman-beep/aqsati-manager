package com.aqsati.manager.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.aqsati.manager.R
import com.aqsati.manager.data.AqsatiDatabase
import java.util.concurrent.TimeUnit

class InstallmentReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("aqsati_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("installment_reminders", true)) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val database = Room.databaseBuilder(applicationContext, AqsatiDatabase::class.java, "aqsati.db")
            .addMigrations(AqsatiDatabase.MIGRATION_1_2,AqsatiDatabase.MIGRATION_2_3,AqsatiDatabase.MIGRATION_3_4,AqsatiDatabase.MIGRATION_4_5).build()
        return try {
            val now = System.currentTimeMillis()
            val upcoming = database.aqsatiDao().getUpcomingInstallments(now, now + TimeUnit.DAYS.toMillis(1))
            val overdue = database.aqsatiDao().getOverdueInstallments(now)
            val total = upcoming.size + overdue.size
            if (total > 0) {
                createChannel()
                val message = buildString {
                    if (overdue.isNotEmpty()) append("أقساط متأخرة: ${overdue.size}")
                    if (upcoming.isNotEmpty()) {
                        if (isNotEmpty()) append(" • ")
                        append("أقساط تستحق خلال 24 ساعة: ${upcoming.size}")
                    }
                }
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("تذكير أقساطي")
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
            }
            Result.success()
        } catch (error: Exception) {
            Result.retry()
        } finally {
            database.close()
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "تنبيهات الأقساط", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "aqsati_installments"
        const val NOTIFICATION_ID = 7301
    }
}
