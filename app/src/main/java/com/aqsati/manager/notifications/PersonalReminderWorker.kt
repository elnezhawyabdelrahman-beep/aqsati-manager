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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Calendar
import java.util.concurrent.TimeUnit
class PersonalReminderWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p){
 override suspend fun doWork():Result{
  val ctx=applicationContext
  val prefs=ctx.getSharedPreferences("aqsati_personal_settings",Context.MODE_PRIVATE)
  if(!prefs.getBoolean("reminders_enabled",true))return Result.success()
  if(inputData.getBoolean("overdue",false)&&!prefs.getBoolean("overdue_notifications_enabled",true))return Result.success()
  if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(ctx,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return Result.success()
  val db=Room.databaseBuilder(ctx,AqsatiDatabase::class.java,"aqsati.db").addMigrations(AqsatiDatabase.MIGRATION_1_2,AqsatiDatabase.MIGRATION_2_3,AqsatiDatabase.MIGRATION_3_4,AqsatiDatabase.MIGRATION_4_5).build()
  return try{
   val pid=inputData.getLong("purchaseId",-1);val iid=inputData.getLong("installmentId",-1);val late=inputData.getBoolean("overdue",false)
   val dao=db.personalInstallmentsDao();val row=dao.getInstallmentOnce(iid)?:return Result.success()
   if(row.paidPiasters>=row.amountPiasters)return Result.success()
   val purchase=dao.getPurchase(pid)?:return Result.success();val seller=dao.sellerForPurchase(purchase.sellerId)
   val all=dao.installmentsForPurchase(pid);val current=all.firstOrNull{it.paidPiasters<it.amountPiasters}?:return Result.success()
   if(current.id!=iid)return Result.success()
   if(late&&row.dueAt>=System.currentTimeMillis())return Result.success()
   if(!late&&row.dueAt<System.currentTimeMillis()-TimeUnit.DAYS.toMillis(1))return Result.success()
   if(Build.VERSION.SDK_INT>=26){val nm=ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager;nm.createNotificationChannel(NotificationChannel(CHANNEL,"تذكيرات الأقساط الشخصية",NotificationManager.IMPORTANCE_HIGH))}
   val index=all.indexOfFirst{it.id==iid}+1;val who=seller?.name?.takeIf{it.isNotBlank()}?:"الشخص غير محدد";val product=purchase.productName
   val date=SimpleDateFormat("d MMMM yyyy",Locale("ar","EG")).format(Date(row.dueAt));val remain=(row.amountPiasters-row.paidPiasters).coerceAtLeast(0)
   val amount=String.format(Locale("ar","EG"),"%.2f",remain/100.0)
   val body=if(late)"القسط رقم $index من منتج $product لدى $who متأخر منذ $date. المتبقي $amount جنيه." else {
    val due=Calendar.getInstance().apply{timeInMillis=row.dueAt};val tomorrow=Calendar.getInstance().apply{add(Calendar.DAY_OF_YEAR,1)}
    val whenText=if(tomorrow.get(Calendar.YEAR)==due.get(Calendar.YEAR)&&tomorrow.get(Calendar.DAY_OF_YEAR)==due.get(Calendar.DAY_OF_YEAR))"بكرة" else "النهارده"
    "ما تنساش: $whenText موعد دفع القسط رقم $index من منتج $product لدى $who، بتاريخ $date. المتبقي $amount جنيه."
   }
   val title=if(late)"قسط شخصي متأخر" else "تذكير بموعد قسطك الشخصي"
   val n=NotificationCompat.Builder(ctx,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body)).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
   NotificationManagerCompat.from(ctx).notify((pid*31+iid).toInt(),n);Result.success()
  }catch(_:Exception){Result.retry()}finally{db.close()}
 }
 companion object{const val CHANNEL="aqsati_personal_installments"}
}