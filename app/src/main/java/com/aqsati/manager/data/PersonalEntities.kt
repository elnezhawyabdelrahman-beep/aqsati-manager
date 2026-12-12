package com.aqsati.manager.data
import androidx.room.*
@Entity(tableName="personal_sellers",indices=[Index("name"),Index("createdAt")])
data class PersonalSellerEntity(@PrimaryKey(autoGenerate=true) val id:Long=0,val name:String,val phone:String?=null,val address:String?=null,val notes:String?=null,val photoUri:String?=null,val createdAt:Long=System.currentTimeMillis())
@Entity(tableName="personal_purchases",indices=[Index("sellerId"),Index("createdAt")])
data class PersonalPurchaseEntity(@PrimaryKey(autoGenerate=true) val id:Long=0,val sellerId:Long,val productName:String,val totalPiasters:Long,val downPaymentPiasters:Long,val installmentCount:Int,val firstDueAt:Long,@ColumnInfo(defaultValue="1") val reminderDaysBefore:Int=1,@ColumnInfo(defaultValue="9") val reminderHour:Int=9,@ColumnInfo(defaultValue="0") val reminderMinute:Int=0,val createdAt:Long=System.currentTimeMillis(),@ColumnInfo(defaultValue="'ACTIVE'") val status:String="ACTIVE")
@Entity(tableName="personal_installments",indices=[Index("purchaseId"),Index("dueAt")])
data class PersonalInstallmentEntity(@PrimaryKey(autoGenerate=true) val id:Long=0,val purchaseId:Long,val amountPiasters:Long,val dueAt:Long,@ColumnInfo(defaultValue="0") val paidPiasters:Long=0,@ColumnInfo(defaultValue="'UPCOMING'") val status:String="UPCOMING")
@Entity(tableName="personal_payments",indices=[Index("installmentId"),Index("paidAt")])
data class PersonalPaymentEntity(@PrimaryKey(autoGenerate=true) val id:Long=0,val installmentId:Long,val amountPiasters:Long,val paidAt:Long=System.currentTimeMillis(),val note:String?=null)
