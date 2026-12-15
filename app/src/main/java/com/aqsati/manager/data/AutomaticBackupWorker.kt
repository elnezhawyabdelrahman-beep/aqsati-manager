package com.aqsati.manager.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Creates independent, app-private backups for the commercial and personal modules.
 * Files remain inside noBackupFilesDir and are never uploaded or mixed together.
 */
class AutomaticBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val db = androidx.room.Room.databaseBuilder(
                applicationContext,
                AqsatiDatabase::class.java,
                "aqsati.db"
            ).addMigrations(
                AqsatiDatabase.MIGRATION_1_2,
                AqsatiDatabase.MIGRATION_2_3,
                AqsatiDatabase.MIGRATION_3_4,
                AqsatiDatabase.MIGRATION_4_5,
                AqsatiDatabase.MIGRATION_5_6
            ).build()
            try {
                val directory = File(applicationContext.noBackupFilesDir, "aqsati_auto_backups")
                    .apply { mkdirs() }
                val stamp = System.currentTimeMillis()
                val commercial = BackupManager(db.aqsatiDao()).exportJson()
                val personal = PersonalBackupManager(db.personalInstallmentsDao()).exportJson()
                File(directory, "commercial-$stamp.json").writeText(commercial, Charsets.UTF_8)
                File(directory, "personal-$stamp.json").writeText(personal, Charsets.UTF_8)
                listOf("commercial-", "personal-").forEach { prefix ->
                    directory.listFiles()
                        .orEmpty()
                        .filter { it.name.startsWith(prefix) && it.extension == "json" }
                        .sortedByDescending { it.lastModified() }
                        .drop(7)
                        .forEach { it.delete() }
                }
                Result.success()
            } finally {
                db.close()
            }
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_NAME = "aqsati_daily_private_backup"
        private const val INITIAL_NAME = "aqsati_initial_private_backup"

        fun schedule(context: Context) {
            val manager = WorkManager.getInstance(context.applicationContext)
            manager.enqueueUniqueWork(
                INITIAL_NAME,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<AutomaticBackupWorker>()
                    .addTag("aqsati-private-backup")
                    .build()
            )
            manager.enqueueUniquePeriodicWork(
                PERIODIC_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<AutomaticBackupWorker>(24, TimeUnit.HOURS)
                    .addTag("aqsati-private-backup")
                    .build()
            )
        }
    }
}
