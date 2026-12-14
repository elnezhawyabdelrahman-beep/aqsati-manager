package com.aqsati.manager.data
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
@Dao interface PersonalInstallmentsDao{
 @Query("SELECT * FROM personal_sellers ORDER BY createdAt") fun observeSellers():Flow<List<PersonalSellerEntity>>
 @Query("SELECT * FROM personal_purchases ORDER BY createdAt DESC") fun observePurchases():Flow<List<PersonalPurchaseEntity>>
 @Query("SELECT * FROM personal_installments ORDER BY dueAt") fun observeInstallments():Flow<List<PersonalInstallmentEntity>>
 @Query("SELECT * FROM personal_payments ORDER BY paidAt DESC") fun observePayments():Flow<List<PersonalPaymentEntity>>
 @Query("SELECT * FROM personal_installments WHERE id=:id LIMIT 1") suspend fun getInstallment(id:Long):PersonalInstallmentEntity?
 @Query("SELECT * FROM personal_installments WHERE id=:id LIMIT 1") suspend fun getInstallmentOnce(id:Long):PersonalInstallmentEntity?
 @Query("SELECT * FROM personal_installments WHERE purchaseId=:purchaseId ORDER BY dueAt,id") suspend fun installmentsForPurchase(purchaseId:Long):List<PersonalInstallmentEntity>
 @Query("SELECT * FROM personal_purchases WHERE id=:id LIMIT 1") suspend fun getPurchase(id:Long):PersonalPurchaseEntity?
 @Query("SELECT * FROM personal_sellers WHERE id=:id LIMIT 1") suspend fun sellerForPurchase(id:Long):PersonalSellerEntity?
 @Query("SELECT * FROM personal_sellers ORDER BY createdAt") suspend fun backupSellers():List<PersonalSellerEntity>
 @Query("SELECT * FROM personal_purchases ORDER BY createdAt") suspend fun backupPurchases():List<PersonalPurchaseEntity>
 @Query("SELECT * FROM personal_installments ORDER BY dueAt") suspend fun backupInstallments():List<PersonalInstallmentEntity>
 @Query("SELECT * FROM personal_payments ORDER BY paidAt") suspend fun backupPayments():List<PersonalPaymentEntity>
 @Query("DELETE FROM personal_payments") suspend fun clearPayments()
 @Query("DELETE FROM personal_installments") suspend fun clearInstallments()
 @Query("DELETE FROM personal_purchases") suspend fun clearPurchases()
 @Query("DELETE FROM personal_sellers") suspend fun clearSellers()
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun restoreSellers(items:List<PersonalSellerEntity>)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun restorePurchases(items:List<PersonalPurchaseEntity>)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun restoreInstallments(items:List<PersonalInstallmentEntity>)
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun restorePayments(items:List<PersonalPaymentEntity>)
 @Transaction suspend fun replacePersonalData(sellers:List<PersonalSellerEntity>,purchases:List<PersonalPurchaseEntity>,installments:List<PersonalInstallmentEntity>,payments:List<PersonalPaymentEntity>){
  clearPayments();clearInstallments();clearPurchases();clearSellers()
  if(sellers.isNotEmpty())restoreSellers(sellers)
  if(purchases.isNotEmpty())restorePurchases(purchases)
  if(installments.isNotEmpty())restoreInstallments(installments)
  if(payments.isNotEmpty())restorePayments(payments)
 }
 @Insert suspend fun addSeller(item:PersonalSellerEntity):Long
 @Insert suspend fun addPurchase(item:PersonalPurchaseEntity):Long
 @Insert suspend fun addInstallments(items:List<PersonalInstallmentEntity>)
 @Insert suspend fun addPayment(item:PersonalPaymentEntity):Long
 @Query("UPDATE personal_installments SET paidPiasters=paidPiasters+:amount,status=CASE WHEN paidPiasters+:amount>=amountPiasters THEN 'PAID' ELSE 'PARTIAL' END WHERE id=:id AND paidPiasters+:amount<=amountPiasters") suspend fun applyPayment(id:Long,amount:Long):Int
 @Query("SELECT * FROM personal_installments WHERE purchaseId=:purchaseId AND paidPiasters<amountPiasters ORDER BY dueAt LIMIT 1") suspend fun nextUnpaidInstallment(purchaseId:Long):PersonalInstallmentEntity?
 @Query("UPDATE personal_purchases SET status='COMPLETED' WHERE id=:id AND NOT EXISTS(SELECT 1 FROM personal_installments WHERE purchaseId=:id AND paidPiasters<amountPiasters)") suspend fun markCompleted(id:Long)
 @Transaction suspend fun recordPersonalPayment(id:Long,amount:Long,note:String?){require(amount>0){"يجب أن يكون مبلغ السداد أكبر من صفر."};val row=getInstallment(id)?:error("القسط غير موجود");require(amount<=row.amountPiasters-row.paidPiasters){"المبلغ أكبر من المتبقي في القسط"};check(applyPayment(id,amount)==1);addPayment(PersonalPaymentEntity(installmentId=id,amountPiasters=amount,note=note?.trim()?.ifBlank{null}));markCompleted(row.purchaseId)}

 @Query("UPDATE personal_sellers SET name=:name,phone=:phone,address=:address,notes=:notes,photoUri=:photoUri WHERE id=:id")
 suspend fun updateSellerFields(id:Long,name:String,phone:String?,address:String?,notes:String?,photoUri:String?):Int
 @Query("SELECT * FROM personal_payments WHERE id=:id LIMIT 1") suspend fun getPersonalPayment(id:Long):PersonalPaymentEntity?
 @Query("SELECT COALESCE(SUM(amountPiasters),0) FROM personal_payments WHERE installmentId=:id") suspend fun sumPersonalPayments(id:Long):Long
 @Query("UPDATE personal_payments SET amountPiasters=:amount,paidAt=:paidAt,note=:note WHERE id=:id") suspend fun updatePersonalPaymentFields(id:Long,amount:Long,paidAt:Long,note:String?):Int
 @Query("DELETE FROM personal_payments WHERE id=:id") suspend fun deletePersonalPaymentRow(id:Long):Int
 @Query("UPDATE personal_installments SET paidPiasters=:paid,status=CASE WHEN :paid>=amountPiasters THEN 'PAID' WHEN :paid>0 THEN 'PARTIAL' ELSE 'UPCOMING' END WHERE id=:id") suspend fun recalcPersonalInstallment(id:Long,paid:Long):Int
 @Query("UPDATE personal_installments SET amountPiasters=:amount,dueAt=:dueAt,status=CASE WHEN paidPiasters>=:amount THEN 'PAID' WHEN paidPiasters>0 THEN 'PARTIAL' ELSE 'UPCOMING' END WHERE id=:id") suspend fun updatePersonalInstallmentFields(id:Long,amount:Long,dueAt:Long):Int
 @Query("UPDATE personal_purchases SET totalPiasters=:total,installmentCount=:count,status=:status WHERE id=:id") suspend fun updatePersonalPurchaseTotals(id:Long,total:Long,count:Int,status:String):Int
 @Query("UPDATE personal_purchases SET productName=:name WHERE id=:id") suspend fun updatePersonalPurchaseName(id:Long,name:String):Int
 @Query("UPDATE personal_purchases SET sellerId=:sellerId,productName=:name,totalPiasters=:total,downPaymentPiasters=:down,installmentCount=:count,firstDueAt=:firstDueAt,reminderDaysBefore=:days,reminderHour=:hour,reminderMinute=:minute,status=:status WHERE id=:id")
 suspend fun updatePersonalPurchaseFields(id:Long,sellerId:Long,name:String,total:Long,down:Long,count:Int,firstDueAt:Long,days:Int,hour:Int,minute:Int,status:String):Int
 @Query("UPDATE personal_installments SET amountPiasters=:amount,dueAt=:dueAt,status=:status WHERE id=:id")
 suspend fun updatePersonalInstallmentScheduleRow(id:Long,amount:Long,dueAt:Long,status:String):Int
 @Query("DELETE FROM personal_installments WHERE id=:id AND paidPiasters=0")
 suspend fun deleteUnusedPersonalInstallment(id:Long):Int
 @Transaction suspend fun revisePersonalPurchase(id:Long,sellerId:Long,name:String,total:Long,down:Long,count:Int,firstDueAt:Long,days:Int,hour:Int,minute:Int):Int {
  require(name.isNotBlank()){"اسم المنتج مطلوب."}
  require(total>0L&&down>=0L&&down<=total){"راجع السعر الإجمالي والمقدم."}
  require(count in 1..120){"عدد الأقساط يجب أن يكون بين 1 و120."}
  require(firstDueAt>0L&&days in 0..30&&hour in 0..23&&minute in 0..59){"راجع تاريخ أول قسط وموعد التذكير."}
  getPurchase(id)?:error("المنتج غير موجود.")
  getSeller(sellerId)?:error("البائع المحدد غير موجود.")
  val current=installmentsForPurchase(id).sortedBy{it.dueAt}
  val fullyPaid=current.filter{it.paidPiasters>=it.amountPiasters}
  val partiallyPaid=current.filter{it.paidPiasters>0L&&it.paidPiasters<it.amountPiasters}
  val unpaid=current.filter{it.paidPiasters==0L}
  require(count>=fullyPaid.size+partiallyPaid.size){"لا يمكن تقليل عدد الأقساط عن الأقساط التي تم سدادها أو بدأ سدادها."}
  val paidSoFar=current.sumOf{it.paidPiasters}
  val remaining=total-down-paidSoFar
  require(remaining>=0L){"المقدم والسعر الجديدان أقل من المبالغ التي تم سدادها بالفعل."}
  val slots=count-fullyPaid.size
  require(slots>=partiallyPaid.size){"عدد الأقساط الجديد لا يكفي الأقساط التي لها دفعات جزئية."}
  check(updatePersonalPurchaseFields(id,sellerId,name.trim(),total,down,count,firstDueAt,days,hour,minute,if(remaining==0L)"COMPLETED" else "ACTIVE")==1)
  if(remaining==0L){
   partiallyPaid.forEach{check(updatePersonalInstallmentScheduleRow(it.id,it.paidPiasters,it.dueAt,"PAID")==1)}
   unpaid.forEach{check(deleteUnusedPersonalInstallment(it.id)==1)}
   return 0
  }
  require(slots>0&&remaining>=slots.toLong()){"المبلغ المتبقي لا يكفي لعدد الأقساط المحدد."}
  val reusable=partiallyPaid+unpaid
  val base=remaining/slots
  var remainder=remaining%slots
  val calendar=Calendar.getInstance().apply{timeInMillis=firstDueAt}
  for(index in 0 until slots){
   if(index>0)calendar.add(Calendar.MONTH,1)
   val old=reusable.getOrNull(index)
   val paid=old?.paidPiasters?:0L
   val amount=paid+base+(if(remainder-->0L)1L else 0L)
   val status=when{amount<=paid->"PAID";paid>0L->"PARTIAL";else->"UPCOMING"}
   if(old!=null)check(updatePersonalInstallmentScheduleRow(old.id,amount,calendar.timeInMillis,status)==1)
   else addInstallments(listOf(PersonalInstallmentEntity(purchaseId=id,amountPiasters=amount,dueAt=calendar.timeInMillis)))
  }
  reusable.drop(slots).forEach{check(it.paidPiasters==0L&&deleteUnusedPersonalInstallment(it.id)==1)}
  return slots
 }
 @Query("DELETE FROM personal_payments WHERE installmentId IN (SELECT id FROM personal_installments WHERE purchaseId=:purchaseId)") suspend fun deletePurchasePayments(purchaseId:Long):Int
 @Query("DELETE FROM personal_installments WHERE purchaseId=:purchaseId") suspend fun deletePurchaseInstallments(purchaseId:Long):Int
 @Query("DELETE FROM personal_purchases WHERE id=:purchaseId") suspend fun deletePurchaseRow(purchaseId:Long):Int
 @Query("DELETE FROM personal_purchases WHERE sellerId=:sellerId") suspend fun deleteSellerPurchases(sellerId:Long):Int
 @Query("DELETE FROM personal_sellers WHERE id=:sellerId") suspend fun deleteSellerRow(sellerId:Long):Int
 @Query("SELECT * FROM personal_sellers WHERE id=:sellerId LIMIT 1") suspend fun getSeller(sellerId:Long):PersonalSellerEntity?
 @Query("SELECT * FROM personal_purchases WHERE sellerId=:sellerId") suspend fun purchasesForSeller(sellerId:Long):List<PersonalPurchaseEntity>
 @Query("DELETE FROM personal_payments WHERE installmentId=:installmentId") suspend fun deletePersonalPaymentsForInstallment(installmentId:Long):Int
 @Query("DELETE FROM personal_installments WHERE id=:installmentId") suspend fun deletePersonalInstallmentRow(installmentId:Long):Int

 @Transaction suspend fun updatePersonalPaymentSafely(id:Long,amount:Long,paidAt:Long,note:String?):Boolean {
  require(amount>0&&paidAt>0){"راجع مبلغ الدفعة وتاريخها."}
  val payment=getPersonalPayment(id)?:return false
  val row=getInstallment(payment.installmentId)?:error("القسط غير موجود.")
  val others=sumPersonalPayments(row.id)-payment.amountPiasters
  require(others+amount<=row.amountPiasters){"مجموع الدفعات سيتجاوز قيمة القسط."}
  check(updatePersonalPaymentFields(id,amount,paidAt,note?.trim()?.ifBlank{null})==1)
  check(recalcPersonalInstallment(row.id,sumPersonalPayments(row.id))==1)
  val purchase=getPurchase(row.purchaseId)
  if(purchase!=null){
   val complete=installmentsForPurchase(purchase.id).all{it.paidPiasters>=it.amountPiasters}
   updatePersonalPurchaseTotals(purchase.id,purchase.totalPiasters,purchase.installmentCount,if(complete)"COMPLETED" else "ACTIVE")
  }
  return true
 }
 @Transaction suspend fun deletePersonalPaymentSafely(id:Long):Boolean {
  val payment=getPersonalPayment(id)?:return false
  val row=getInstallment(payment.installmentId)?:error("القسط غير موجود.")
  check(deletePersonalPaymentRow(id)==1)
  val paid=sumPersonalPayments(row.id)
  check(recalcPersonalInstallment(row.id,paid)==1)
  val purchase=getPurchase(row.purchaseId)
  if(purchase!=null) {
   val complete=installmentsForPurchase(purchase.id).all{it.id==row.id && paid>=it.amountPiasters || it.id!=row.id && it.paidPiasters>=it.amountPiasters}
   updatePersonalPurchaseTotals(purchase.id,purchase.totalPiasters,purchase.installmentCount,if(complete)"COMPLETED" else "ACTIVE")
  }
  return true
 }
 @Transaction suspend fun updatePersonalInstallmentSafely(id:Long,amount:Long,dueAt:Long):Boolean {
  require(amount>0&&dueAt>0){"راجع قيمة القسط وتاريخه."}
  val row=getInstallment(id)?:return false
  val paid=sumPersonalPayments(id)
  require(amount>=paid){"قيمة القسط لا يمكن أن تقل عن إجمالي الدفعات."}
  val purchase=getPurchase(row.purchaseId)?:error("المنتج غير موجود.")
  val total=purchase.totalPiasters+amount-row.amountPiasters
  require(total>=purchase.downPaymentPiasters){"قيمة التعديل غير صالحة."}
  check(updatePersonalInstallmentFields(id,amount,dueAt)==1)
  updatePersonalPurchaseTotals(purchase.id,total,purchase.installmentCount,purchase.status)
  return true
 }
 @Transaction suspend fun deletePersonalInstallmentSafely(id:Long):Boolean {
  val row=getInstallment(id)?:return false
  val purchase=getPurchase(row.purchaseId)?:error("المنتج غير موجود.")
  val total=purchase.totalPiasters-row.amountPiasters
  require(total>=purchase.downPaymentPiasters){"لا يمكن حذف القسط مع الاحتفاظ بالمقدم الحالي."}
  deletePersonalPaymentsForInstallment(id)
  check(deletePersonalInstallmentRow(id)==1)
  val count=(purchase.installmentCount-1).coerceAtLeast(0)
  val remain=installmentsForPurchase(purchase.id).any{it.paidPiasters<it.amountPiasters}
  updatePersonalPurchaseTotals(purchase.id,total,count,if(remain)"ACTIVE" else "COMPLETED")
  return true
 }
 @Transaction suspend fun deletePersonalInstallmentsSafely(ids:List<Long>):Int {
  var deleted=0
  ids.distinct().forEach{if(deletePersonalInstallmentSafely(it))deleted++}
  return deleted
 }
 @Transaction suspend fun deletePersonalPaymentsSafely(ids:List<Long>):Int {
  var deleted=0
  ids.distinct().forEach{if(deletePersonalPaymentSafely(it))deleted++}
  return deleted
 }
 @Transaction suspend fun deletePersonalPurchaseSafely(id:Long):Boolean {
  if(getPurchase(id)==null)return false
  deletePurchasePayments(id);deletePurchaseInstallments(id)
  check(deletePurchaseRow(id)==1)
  return true
 }
 @Transaction suspend fun deletePersonalSellerSafely(id:Long):Boolean {
  if(getSeller(id)==null)return false
  purchasesForSeller(id).forEach{deletePersonalPurchaseSafely(it.id)}
  return deleteSellerRow(id)==1
 }
 @Transaction suspend fun deletePersonalPurchasesSafely(ids:List<Long>):Int {
  var count=0
  ids.distinct().forEach { if(deletePersonalPurchaseSafely(it)) count++ }
  return count
 }
 @Transaction suspend fun deletePersonalSellersSafely(ids:List<Long>):Int {
  var count=0
  ids.distinct().forEach { if(deletePersonalSellerSafely(it)) count++ }
  return count
 }

}
