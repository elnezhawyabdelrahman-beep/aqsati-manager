package com.aqsati.manager.notifications
import android.content.Context
import androidx.work.*
import java.util.Calendar
import java.util.concurrent.TimeUnit
object PersonalReminderScheduler{
 private fun enqueue(context:Context,name:String,purchaseId:Long,installmentId:Long,delay:Long,overdue:Boolean){
  val req=OneTimeWorkRequestBuilder<PersonalReminderWorker>().setInputData(workDataOf("purchaseId" to purchaseId,"installmentId" to installmentId,"overdue" to overdue)).addTag("personal_purchase_$purchaseId").setInitialDelay(delay.coerceAtLeast(0),TimeUnit.MILLISECONDS).build()
  WorkManager.getInstance(context).enqueueUniqueWork(name,ExistingWorkPolicy.REPLACE,req)
 }
 fun schedule(context:Context,purchaseId:Long,installmentId:Long,dueAt:Long,daysBefore:Int,hour:Int,minute:Int){
  val wm=WorkManager.getInstance(context);wm.cancelAllWorkByTag("personal_purchase_$purchaseId")
  val due=Calendar.getInstance().apply{timeInMillis=dueAt;set(Calendar.HOUR_OF_DAY,hour);set(Calendar.MINUTE,minute);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}
  val remindAt=(due.clone() as Calendar).apply{add(Calendar.DAY_OF_YEAR,-daysBefore)}.timeInMillis
  enqueue(context,"personal_due_$purchaseId",purchaseId,installmentId,remindAt-System.currentTimeMillis(),false)
  enqueue(context,"personal_overdue_$purchaseId",purchaseId,installmentId,due.timeInMillis+TimeUnit.DAYS.toMillis(1)-System.currentTimeMillis(),true)
 }
}