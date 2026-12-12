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
import com.aqsati.manager.data.AqsatiDatabase
class PersonalReminderWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p){
 override suspend fun doWork():Result{
  val personalPrefs=applicationContext.getSharedPreferences("aqsati_personal_settings",Context.MODE_PRIVATE)
  if(!personalPrefs.getBoolean("reminders_enabled",true))return Result.success()
  if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(applicationContext,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return Result.success()
  val db=Room.databaseBuilder(applicationContext,AqsatiDatabase::class.java,"aqsati.db").addMigrations(AqsatiDatabase.MIGRATION_1_2,AqsatiDatabase.MIGRATION_2_3,AqsatiDatabase.MIGRATION_3_4,AqsatiDatabase.MIGRATION_4_5).build()
  return try{val pid=inputData.getLong("purchaseId",-1);val iid=inputData.getLong("installmentId",-1);val late=inputData.getBoolean("overdue",false)
   val row=db.personalInstallmentsDao().getInstallmentOnce(iid)?:return Result.success();if(row.paidPiasters>=row.amountPiasters)return Result.success()
   val p=db.personalInstallmentsDao().getPurchase(pid)?:return Result.success();val s=db.personalInstallmentsDao().sellerForPurchase(p.sellerId)
   if(late&&row.dueAt>=System.currentTimeMillis())return Result.success()
   if(Build.VERSION.SDK_INT>=26){val nm=applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager;nm.createNotificationChannel(NotificationChannel(CHANNEL,"تذكيرات الأقساط الشخصية",NotificationManager.IMPORTANCE_HIGH))}
   val remain=row.amountPiasters-row.paidPiasters;val msg="${p.productName} • ${s?.name.orEmpty()} • المتبقي ${String.format("%.2f",remain/100.0)} جنيه"
   val title=if(late)"قسط شخصي متأخر" else "تذكير قسط شخصي"
   val n=NotificationCompat.Builder(applicationContext,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(msg).setStyle(NotificationCompat.BigTextStyle().bigText(msg)).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
   NotificationManagerCompat.from(applicationContext).notify((pid*31+iid+(if(late)100000 else 0)).toInt(),n);Result.success()
  }catch(_:Exception){Result.retry()}finally{db.close()}
 }
 companion object{const val CHANNEL="aqsati_personal_installments"}
}
