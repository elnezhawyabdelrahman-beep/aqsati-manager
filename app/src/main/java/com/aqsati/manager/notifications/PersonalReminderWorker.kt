package com.aqsati.manager.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.aqsati.manager.MainActivity
import com.aqsati.manager.R
import com.aqsati.manager.notifications.NotificationInbox
import com.aqsati.manager.data.AqsatiDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class PersonalReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val prefs = ctx.getSharedPreferences("aqsati_personal_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("reminders_enabled", true)) return Result.success()
        val late = inputData.getBoolean("overdue", false)
        if (late && !prefs.getBoolean("overdue_notifications_enabled", true)) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val db = Room.databaseBuilder(ctx, AqsatiDatabase::class.java, "aqsati.db")
            .addMigrations(
                AqsatiDatabase.MIGRATION_1_2, AqsatiDatabase.MIGRATION_2_3,
                AqsatiDatabase.MIGRATION_3_4, AqsatiDatabase.MIGRATION_4_5,
                AqsatiDatabase.MIGRATION_5_6
            ).build()
        return try {
            val purchaseId = inputData.getLong("purchaseId", -1L)
            val installmentId = inputData.getLong("installmentId", -1L)
            val row = db.personalInstallmentsDao().getInstallmentOnce(installmentId) ?: return Result.success()
            if (row.paidPiasters >= row.amountPiasters) return Result.success()
            val purchase = db.personalInstallmentsDao().getPurchase(purchaseId) ?: return Result.success()
            if (!late && !prefs.getBoolean("personal_reminder_enabled_purchase_$purchaseId", true)) return Result.success()
            if (row.purchaseId != purchaseId) return Result.success()
            val all = db.personalInstallmentsDao().installmentsForPurchase(purchaseId)
            if (all.none { it.id == installmentId }) return Result.success()

            val now = System.currentTimeMillis()
            val graceDays = prefs.getInt("personal_grace_days", 2).coerceIn(0, 7)
            val graceMillis = TimeUnit.DAYS.toMillis(graceDays.toLong())
            val scheduledOverdueAt = inputData.getLong("overdueAt", 0L)
            val scheduledReminderAt = inputData.getLong("reminderAt", 0L)
            val todayStart = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)
            }.timeInMillis
            val effectiveOverdueAt = if (scheduledOverdueAt > 0L) scheduledOverdueAt else row.dueAt + graceMillis
            if (late && now < effectiveOverdueAt) return Result.retry()
            if (late && scheduledOverdueAt > 0L && scheduledOverdueAt < todayStart) return Result.success()
            if (!late && scheduledReminderAt > 0L && now < scheduledReminderAt) return Result.retry()
            if (!late && scheduledReminderAt > 0L && scheduledReminderAt < todayStart) return Result.success()
            val dueDayEnd = Calendar.getInstance().apply {
                timeInMillis = row.dueAt
                set(Calendar.HOUR_OF_DAY,23);set(Calendar.MINUTE,59);set(Calendar.SECOND,59);set(Calendar.MILLISECOND,999)
            }.timeInMillis
            if (!late && now >= dueDayEnd) return Result.success()

            val seller = db.personalInstallmentsDao().sellerForPurchase(purchase.sellerId)
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "تذكيرات الأقساط الشخصية", NotificationManager.IMPORTANCE_HIGH))
            }
            val index = all.indexOfFirst { it.id == installmentId } + 1
            val who = seller?.name?.takeIf { it.isNotBlank() } ?: "الشخص غير محدد"
            val dueDate = SimpleDateFormat("d MMMM yyyy", Locale("ar", "EG")).format(Date(row.dueAt))
            val remaining = (row.amountPiasters - row.paidPiasters).coerceAtLeast(0)
            val amount = String.format(Locale("ar", "EG"), "%.2f", remaining / 100.0)
            val title = if (late) "قسط شخصي متأخر" else if (purchase.reminderDaysBefore > 0) "تذكير قبل موعد قسطك الشخصي" else "موعد قسطك الشخصي اليوم"
            val dueReminderText = when (purchase.reminderDaysBefore) {
                0 -> "اليوم موعد القسط"
                1 -> "غدًا موعد القسط"
                else -> "موعد القسط بعد ${purchase.reminderDaysBefore} أيام"
            }
            val body = if (late) {
                "البائع: $who • المنتج: ${purchase.productName} • المتأخر: $amount جنيه • كان موعده: $dueDate"
            } else {
                "البائع: $who • المنتج: ${purchase.productName} • المطلوب: $amount جنيه • موعد السداد: $dueDate"
            }
            val inboxId = "personal_${if (late) "overdue" else "due"}_$installmentId"
            if (!NotificationInbox.add(ctx, "personal", inboxId, title, body, personalPurchaseId = purchaseId, installmentId = installmentId)) return Result.success()
            val intent = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra("open_personal_purchase_id", purchaseId)
                putExtra("open_personal_installment_id", installmentId)
                putExtra("inbox_notification_id", inboxId)
                putExtra("inbox_scope", "personal")
            }
            val notificationId = (purchaseId * 62L + installmentId * 2L + if (late) 1L else 0L).toInt()
            val pendingIntent = PendingIntent.getActivity(
                ctx, notificationId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
            )
            val notification = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_aqsati_logo)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            if (NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
                NotificationManagerCompat.from(ctx).notify(notificationId, notification)
                val sentKey = if (late) "personal_overdue_sent_$installmentId" else "personal_due_sent_$installmentId"
                prefs.edit().putBoolean(sentKey, true).putLong("${sentKey}_at", System.currentTimeMillis()).apply()
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            db.close()
        }
    }

    companion object { const val CHANNEL = "aqsati_personal_installments" }
}
