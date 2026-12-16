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
import com.aqsati.manager.data.AqsatiDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class InstallmentReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val prefs = context.getSharedPreferences("aqsati_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("installment_reminders", true)) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val database = Room.databaseBuilder(context, AqsatiDatabase::class.java, "aqsati.db")
            .addMigrations(
                AqsatiDatabase.MIGRATION_1_2, AqsatiDatabase.MIGRATION_2_3,
                AqsatiDatabase.MIGRATION_3_4, AqsatiDatabase.MIGRATION_4_5,
                AqsatiDatabase.MIGRATION_5_6
            ).build()
        return try {
            val now = System.currentTimeMillis()
            val graceDays = prefs.getInt("commercial_grace_days", 2).coerceIn(0, 7)
            val graceMillis = TimeUnit.DAYS.toMillis(graceDays.toLong())
            val dao = database.aqsatiDao()
            // Remove any still-visible reminder as soon as a commercial installment is fully paid.
            dao.backupInstallments().filter { it.paidPiasters >= it.amountPiasters }.forEach { paidRow ->
                val baseId = paidRow.id * 3L
                NotificationManagerCompat.from(context).cancel((baseId + 0L).toInt())
                NotificationManagerCompat.from(context).cancel((baseId + 1L).toInt())
                NotificationManagerCompat.from(context).cancel((baseId + 2L).toInt())
                listOf("commercial_before_${paidRow.id}", "commercial_due_${paidRow.id}", "commercial_overdue_${paidRow.id}")
                    .forEach { NotificationInbox.delete(context, "general", it) }
                prefs.edit()
                    .remove("commercial_before_notified_${paidRow.id}")
                    .remove("commercial_due_notified_${paidRow.id}")
                    .remove("commercial_overdue_notified_${paidRow.id}")
                    .apply()
            }
            val today = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val todayStart = today.timeInMillis
            val tomorrowStart = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
            val reminderDateEnd = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 31) }.timeInMillis
            val upcoming = dao.getUpcomingInstallments(todayStart, reminderDateEnd)
            val overdue = dao.getOverdueInstallments(now).filter { row ->
                val defaultOverdueAt = row.dueAt + graceMillis
                val savedOverdueAt = prefs.getLong("commercial_overdue_at_${row.id}", 0L)
                val configuredOverdueAt = if (savedOverdueAt >= row.dueAt + TimeUnit.DAYS.toMillis(1)) savedOverdueAt else defaultOverdueAt
                configuredOverdueAt >= todayStart && configuredOverdueAt <= now
            }
            val overdueIds = overdue.map { it.id }.toSet()
            createChannel()

            upcoming.filterNot { it.id in overdueIds }.forEach { row ->
                val reminderEnabled = prefs.getBoolean("commercial_reminder_enabled_contract_${row.contractId}", true)
                val leadDays = prefs.getInt("commercial_product_reminder_days_${row.contractId}", prefs.getInt("commercial_reminder_days_before", 2)).coerceIn(0, 30)
                val hour = prefs.getInt("commercial_product_reminder_hour_${row.contractId}", prefs.getInt("commercial_reminder_hour", 9)).coerceIn(0, 23)
                val minute = prefs.getInt("commercial_product_reminder_minute_${row.contractId}", prefs.getInt("commercial_reminder_minute", 0)).coerceIn(0, 59)
                val dueDay = Calendar.getInstance().apply { timeInMillis = row.dueAt; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                val reminderDay = Calendar.getInstance().apply { timeInMillis = dueDay; add(Calendar.DAY_OF_YEAR, -leadDays) }.timeInMillis
                val clock = Calendar.getInstance()
                val afterChosenTime = clock.get(Calendar.HOUR_OF_DAY) > hour || (clock.get(Calendar.HOUR_OF_DAY) == hour && clock.get(Calendar.MINUTE) >= minute)
                val firstContractRow = dao.getContractInstallmentsOnce(row.contractId).minByOrNull { it.dueAt }
                val customReminderAt = if (reminderEnabled) prefs.getLong("commercial_reminder_at_${row.id}",
                    if (firstContractRow?.id == row.id) prefs.getLong("commercial_reminder_at_contract_${row.contractId}", 0L) else 0L) else 0L
                val dueDayEnd = Calendar.getInstance().apply { timeInMillis = row.dueAt; set(Calendar.HOUR_OF_DAY,23); set(Calendar.MINUTE,59); set(Calendar.SECOND,59); set(Calendar.MILLISECOND,999) }.timeInMillis
                val reminderIsDue = when {
                    customReminderAt > 0L -> customReminderAt >= todayStart && customReminderAt < tomorrowStart &&
                        customReminderAt < dueDayEnd && now >= customReminderAt
                    dueDay == todayStart -> afterChosenTime
                    reminderEnabled -> reminderDay == todayStart && afterChosenTime
                    else -> false
                }
                if (reminderIsDue) {
                    val isBefore = dueDay > todayStart
                    val stage = if (isBefore) "before" else "due"
                    val key = "commercial_${stage}_notified_${row.id}"
                    if (!prefs.getBoolean(key, false)) {
                        postInstallmentNotification(row.id, row.contractId, false, dao, context, isBefore, leadDays)
                        prefs.edit().putBoolean(key, true).apply()
                    }
                }
            }
            overdue.forEach { row ->
                val key = "commercial_overdue_notified_${row.id}"
                if (!prefs.getBoolean(key, false)) {
                    postInstallmentNotification(row.id, row.contractId, true, dao, context)
                    prefs.edit().putBoolean(key, true).apply()
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            database.close()
        }
    }

    private suspend fun postInstallmentNotification(
        installmentId: Long, contractId: Long, overdue: Boolean,
        dao: com.aqsati.manager.data.AqsatiDao, context: Context, dueTomorrow: Boolean = false, reminderDays: Int = 2
    ) {
        val contract = dao.getContract(contractId) ?: return
        val customer = dao.observeCustomerOnce(contract.customerId)
        val rows = dao.getContractInstallmentsOnce(contractId).sortedBy { it.dueAt }
        val row = rows.firstOrNull { it.id == installmentId } ?: return
        if (row.paidPiasters >= row.amountPiasters) return
        val index = rows.indexOfFirst { it.id == row.id } + 1
        val name = customer?.fullName?.takeIf { it.isNotBlank() } ?: "عميل غير معروف"
        val dueDate = SimpleDateFormat("d MMMM yyyy", Locale("ar", "EG")).format(Date(row.dueAt))
        val remaining = (row.amountPiasters - row.paidPiasters).coerceAtLeast(0L)
        val title = when { overdue -> "تنبيه: قسط متأخر"; dueTomorrow -> "تذكير قبل موعد القسط"; else -> "موعد القسط اليوم" }
        val body = if (overdue) {
            "العميل: $name • المنتج: ${contract.productName} • المتأخر: ${moneyText(remaining)} جنيه • كان موعده: $dueDate"
        } else {
            "العميل: $name • المنتج: ${contract.productName} • المطلوب: ${moneyText(remaining)} جنيه • موعد السداد: $dueDate"
        }
        val stage = if (overdue) "overdue" else if (dueTomorrow) "before" else "due"
        val inboxId = "commercial_${stage}_$installmentId"
        if (!NotificationInbox.add(context, "general", inboxId, title, body, contractId = contractId, installmentId = installmentId)) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("open_contract_id", contractId)
            putExtra("open_installment_id", installmentId)
            putExtra("inbox_notification_id", inboxId)
            putExtra("inbox_scope", "general")
        }
        val notificationId = (installmentId * 3L + if (overdue) 2L else if (dueTomorrow) 0L else 1L).toInt()
        val pendingIntent = PendingIntent.getActivity(
            context, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_aqsati_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            val sentKey = when (stage) {
                "before" -> "commercial_before_sent_$installmentId"
                "due" -> "commercial_due_sent_$installmentId"
                else -> "commercial_overdue_sent_$installmentId"
            }
            context.getSharedPreferences("aqsati_settings", Context.MODE_PRIVATE)
                .edit()
                .putBoolean(sentKey, true)
                .putLong("${sentKey}_at", System.currentTimeMillis())
                .putBoolean("commercial_reminder_sent_$installmentId", !overdue)
                .putBoolean("commercial_reminder_sent_contract_$contractId", !overdue)
                .apply()
        }
    }

    private fun moneyText(piasters: Long): String = String.format(Locale("ar", "EG"), "%.2f", piasters / 100.0)

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "تنبيهات الأقساط", NotificationManager.IMPORTANCE_HIGH))
        }
    }

    companion object { const val CHANNEL_ID = "aqsati_installments" }
}
