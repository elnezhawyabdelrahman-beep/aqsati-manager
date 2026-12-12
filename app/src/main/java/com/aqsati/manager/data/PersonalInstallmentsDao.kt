package com.aqsati.manager.data
import androidx.room.*
import kotlinx.coroutines.flow.Flow
@Dao interface PersonalInstallmentsDao{
 @Query("SELECT * FROM personal_sellers ORDER BY createdAt") fun observeSellers():Flow<List<PersonalSellerEntity>>
 @Query("SELECT * FROM personal_purchases ORDER BY createdAt DESC") fun observePurchases():Flow<List<PersonalPurchaseEntity>>
 @Query("SELECT * FROM personal_installments ORDER BY dueAt") fun observeInstallments():Flow<List<PersonalInstallmentEntity>>
 @Query("SELECT * FROM personal_payments ORDER BY paidAt DESC") fun observePayments():Flow<List<PersonalPaymentEntity>>
 @Query("SELECT * FROM personal_installments WHERE id=:id LIMIT 1") suspend fun getInstallment(id:Long):PersonalInstallmentEntity?
 @Query("SELECT * FROM personal_installments WHERE id=:id LIMIT 1") suspend fun getInstallmentOnce(id:Long):PersonalInstallmentEntity?
 @Query("SELECT * FROM personal_purchases WHERE id=:id LIMIT 1") suspend fun getPurchase(id:Long):PersonalPurchaseEntity?
 @Query("SELECT * FROM personal_sellers WHERE id=:id LIMIT 1") suspend fun sellerForPurchase(id:Long):PersonalSellerEntity?
 @Insert suspend fun addSeller(item:PersonalSellerEntity):Long
 @Insert suspend fun addPurchase(item:PersonalPurchaseEntity):Long
 @Insert suspend fun addInstallments(items:List<PersonalInstallmentEntity>)
 @Insert suspend fun addPayment(item:PersonalPaymentEntity):Long
 @Query("UPDATE personal_installments SET paidPiasters=paidPiasters+:amount,status=CASE WHEN paidPiasters+:amount>=amountPiasters THEN 'PAID' ELSE 'PARTIAL' END WHERE id=:id AND paidPiasters+:amount<=amountPiasters") suspend fun applyPayment(id:Long,amount:Long):Int
 @Query("SELECT * FROM personal_installments WHERE purchaseId=:purchaseId AND paidPiasters<amountPiasters ORDER BY dueAt LIMIT 1") suspend fun nextUnpaidInstallment(purchaseId:Long):PersonalInstallmentEntity?
 @Query("UPDATE personal_purchases SET status='COMPLETED' WHERE id=:id AND NOT EXISTS(SELECT 1 FROM personal_installments WHERE purchaseId=:id AND paidPiasters<amountPiasters)") suspend fun markCompleted(id:Long)
 @Transaction suspend fun recordPersonalPayment(id:Long,amount:Long,note:String?){require(amount>0){"يجب أن يكون مبلغ السداد أكبر من صفر."};val row=getInstallment(id)?:error("القسط غير موجود");require(amount<=row.amountPiasters-row.paidPiasters){"المبلغ أكبر من المتبقي في القسط"};check(applyPayment(id,amount)==1);addPayment(PersonalPaymentEntity(installmentId=id,amountPiasters=amount,note=note?.trim()?.ifBlank{null}));markCompleted(row.purchaseId)}
}
