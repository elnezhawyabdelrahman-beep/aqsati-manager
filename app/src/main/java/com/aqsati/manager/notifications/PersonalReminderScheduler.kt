package com.aqsati.manager.notifications
import android.content.Context
import androidx.work.*
import java.util.Calendar
import java.util.concurrent.TimeUnit
object PersonalReminderScheduler{
 private fun enqueue(context:Context,name:String,purchaseId:Long,installmentId:Long,delay:Long,overdue:Boolean){
  val req=OneTimeWorkRequestBuilder<PersonalReminderWorker>().setInputData(workDataOf("purchaseId" to purchaseId,"installmentId" to installmentId,"overdue" to overdue)).setInitialDelay(delay.coerceAtLeast(0),TimeUnit.MILLISECONDS).build()
  WorkManager.getInstance(context).enqueueUniqueWork(name,ExistingWorkPolicy.REPLACE,req)
 }
 fun schedule(context:Context,purchaseId:Long,installmentId:Long,dueAt:Long,daysBefore:Int,hour:Int,minute:Int){
  val at=Calendar.getInstance().apply{timeInMillis=dueAt;set(Calendar.HOUR_OF_DAY,hour);set(Calendar.MINUTE,minute);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0);add(Calendar.DAY_OF_YEAR,-daysBefore)}.timeInMillis
  enqueue(context,"personal_due_${purchaseId}_${installmentId}",purchaseId,installmentId,at-System.currentTimeMillis(),false)
  enqueue(context,"personal_overdue_${purchaseId}_${installmentId}",purchaseId,installmentId,dueAt+TimeUnit.DAYS.toMillis(1)-System.currentTimeMillis(),true)
 }
}
