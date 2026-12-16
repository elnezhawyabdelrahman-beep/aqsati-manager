package com.aqsati.manager.ui

import com.aqsati.manager.FinancialPrivacy
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aqsati.manager.data.*
import com.aqsati.manager.notifications.PersonalReminderScheduler
import com.aqsati.manager.notifications.NotificationInbox
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
private fun pMoney(v:Long)=FinancialPrivacy.display(v)
private fun pParse(v:String):Long?=v.trim().replace(",","").toDoubleOrNull()?.takeIf{it>=0}?.let{(it*100).toLong()}
private fun pDate(v:Long)=SimpleDateFormat("yyyy/MM/dd",Locale.getDefault()).format(Date(v))
private fun pDaysBetween(later:Long,earlier:Long):Int{
 val end=Calendar.getInstance().apply{timeInMillis=later;set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}
 val start=Calendar.getInstance().apply{timeInMillis=earlier;set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}
 return ((end.timeInMillis-start.timeInMillis)/86_400_000L).toInt().coerceIn(0,30)
}
private fun pTime(hour:Int,minute:Int)=String.format(Locale("ar","EG"),"%02d:%02d",hour,minute)
private fun showPersonalPartialPaymentNotification(context:android.content.Context,seller:String,product:String,index:Int,paid:Long,remaining:Long,purchaseId:Long,installmentId:Long){
 val body="إجمالي المدفوع من القسط رقم $index لمنتج $product لدى $seller: ${pMoney(paid)}. المتبقي ${pMoney(remaining)}."
 val receivedAt=System.currentTimeMillis()
 NotificationInbox.add(context,"personal","personal_partial_${installmentId}_${receivedAt}","تم تسجيل سداد جزئي",body,personalPurchaseId=purchaseId,installmentId=installmentId,receivedAt=receivedAt)
 if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
 val channel="aqsati_personal_partial_payments"
 val manager=context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as NotificationManager
 if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(NotificationChannel(channel,"إشعارات السداد الجزئي الشخصي",NotificationManager.IMPORTANCE_DEFAULT))
 val notification=NotificationCompat.Builder(context,channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("تم تسجيل سداد جزئي").setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true).build()
 if(NotificationManagerCompat.from(context).areNotificationsEnabled())NotificationManagerCompat.from(context).notify((purchaseId*37+installmentId).toInt(),notification)
}
@Composable fun PersonalInstallmentsPage(dao:PersonalInstallmentsDao,activityDao:AqsatiDao,modifier:Modifier=Modifier,notificationAllowed:Boolean=false,onRequestNotificationPermission:()->Unit={},onActivityLog:(String,String)->Unit={_,_->},onUndoSnapshot:(String,String)->Unit={_,_->},initialPurchaseId:Long?=null,initialInstallmentId:Long?=null){
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 val lifecycleOwner=LocalLifecycleOwner.current
 val sellers by dao.observeSellers().collectAsState(initial=emptyList());val purchases by dao.observePurchases().collectAsState(initial=emptyList())
 val installments by dao.observeInstallments().collectAsState(initial=emptyList());val payments by dao.observePayments().collectAsState(initial=emptyList())
 var sid by remember{mutableStateOf<Long?>(null)};var pid by remember{mutableStateOf<Long?>(initialPurchaseId)};var addSeller by remember{mutableStateOf(false)}
 var addProduct by remember{mutableStateOf(false)};var sellerInfo by remember{mutableStateOf(false)};var monthInfo by remember{mutableStateOf(false)}
 var payId by remember{mutableStateOf<Long?>(null)};var deletingPurchase by remember{mutableStateOf<PersonalPurchaseEntity?>(null)};var deletingSeller by remember{mutableStateOf<PersonalSellerEntity?>(null)};var editingPurchaseDetails by remember{mutableStateOf<PersonalPurchaseEntity?>(null)};var editingSeller by remember{mutableStateOf<PersonalSellerEntity?>(null)};var editingPersonalInstallment by remember{mutableStateOf<PersonalInstallmentEntity?>(null)};var deletingPersonalInstallment by remember{mutableStateOf<PersonalInstallmentEntity?>(null)};var editingPersonalPayment by remember{mutableStateOf<PersonalPaymentEntity?>(null)};var deletingPersonalPayment by remember{mutableStateOf<PersonalPaymentEntity?>(null)};var search by remember{mutableStateOf("")};var msg by remember{mutableStateOf("")}
 var selectingSellers by remember{mutableStateOf(false)};var selectedSellerIds by remember{mutableStateOf(setOf<Long>())};var confirmBulkSellerDelete by remember{mutableStateOf(false)}
 var selectingPurchases by remember{mutableStateOf(false)};var selectedPurchaseIds by remember{mutableStateOf(setOf<Long>())};var confirmBulkPurchaseDelete by remember{mutableStateOf(false)}
 var selectingPersonalInstallments by remember{mutableStateOf(false)};var selectedPersonalInstallmentIds by remember{mutableStateOf(setOf<Long>())};var confirmBulkPersonalInstallmentDelete by remember{mutableStateOf(false)}
 var selectingPersonalPayments by remember{mutableStateOf(false)};var selectedPersonalPaymentIds by remember{mutableStateOf(setOf<Long>())};var confirmBulkPersonalPaymentDelete by remember{mutableStateOf(false)}
 val personalPrefs=remember(context){context.getSharedPreferences("aqsati_personal_settings",android.content.Context.MODE_PRIVATE)}
 var personalReminders by remember{mutableStateOf(personalPrefs.getBoolean("reminders_enabled",true))}
 var partialNotifications by remember{mutableStateOf(personalPrefs.getBoolean("partial_notifications_enabled",true))}
 var overdueNotifications by remember{mutableStateOf(personalPrefs.getBoolean("overdue_notifications_enabled",true))}
 var personalGraceDays by remember{mutableIntStateOf(personalPrefs.getInt("personal_grace_days",2).coerceIn(0,7))}
 val personalGraceMillis=java.util.concurrent.TimeUnit.DAYS.toMillis(personalGraceDays.toLong())
 var hidePaidInstallments by remember{mutableStateOf(personalPrefs.getBoolean("hide_paid_installments",false))}
 var sellerSort by remember{mutableStateOf(personalPrefs.getString("seller_sort","oldest")?:"oldest")}
 var defaultInstallmentCount by remember{mutableStateOf(personalPrefs.getInt("default_installment_count",12))}
 var defaultReminderDays by remember{mutableIntStateOf(personalPrefs.getInt("default_reminder_days",2))}
 var defaultReminderHour by remember{mutableIntStateOf(personalPrefs.getInt("default_reminder_hour",9))}
 var defaultReminderMinute by remember{mutableIntStateOf(personalPrefs.getInt("default_reminder_minute",0))}
 var showSellerPhoneOnCard by remember{mutableStateOf(personalPrefs.getBoolean("card_show_seller_phone",true))}
 var showDueOnCard by remember{mutableStateOf(personalPrefs.getBoolean("card_show_due",true))}
 var showRemainingOnCard by remember{mutableStateOf(personalPrefs.getBoolean("card_show_remaining",true))}
 var settingsSection by remember{mutableStateOf<String?>(null)}
 var askPersonalPermission by remember{mutableStateOf(false)}
 var personalPermissionDeclined by remember{mutableStateOf(false)}
 var defaultCountText by remember{mutableStateOf(personalPrefs.getInt("default_installment_count",12).toString())}
 var showPersonalSettings by remember{mutableStateOf(false)};var showPersonalNotifications by remember{mutableStateOf(false)}
 var pendingPersonalRestore by remember{mutableStateOf<String?>(null)}
 var personalInbox by remember{mutableStateOf(NotificationInbox.all(context,"personal"))}
 var focusInstallmentId by remember{mutableStateOf(initialInstallmentId)}
 var selectingPersonalNotifications by remember{mutableStateOf(false)}
 var selectedPersonalNotificationIds by remember{mutableStateOf(setOf<String>())}
 var confirmDeletePersonalAll by remember{mutableStateOf(false)}
 var confirmDeletePersonalSelected by remember{mutableStateOf(false)}
 var pendingPersonalNotificationDeleteId by remember{mutableStateOf<String?>(null)}
 DisposableEffect(lifecycleOwner) {
  val observer=LifecycleEventObserver { _, event -> if(event==Lifecycle.Event.ON_RESUME) personalInbox=NotificationInbox.all(context,"personal") }
  lifecycleOwner.lifecycle.addObserver(observer)
  onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
 }
 LaunchedEffect(initialPurchaseId,purchases) {
  val initial = initialPurchaseId?.let { id -> purchases.firstOrNull { it.id == id } }
  if (initial != null) { sid = initial.sellerId; pid = initial.id }
 }
 LaunchedEffect(sid,pid) {
  selectingSellers=false;selectedSellerIds=emptySet()
  selectingPurchases=false;selectedPurchaseIds=emptySet()
  selectingPersonalInstallments=false;selectedPersonalInstallmentIds=emptySet()
  selectingPersonalPayments=false;selectedPersonalPaymentIds=emptySet()
  confirmBulkSellerDelete=false;confirmBulkPurchaseDelete=false
  confirmBulkPersonalInstallmentDelete=false;confirmBulkPersonalPaymentDelete=false
 }
 val now=System.currentTimeMillis()
 val pendingPersonal=installments.filter{it.paidPiasters<it.amountPiasters}.sortedBy{it.dueAt}
 val actionablePersonal=pendingPersonal.filter{it.dueAt<=now}
 val personalUnread=personalInbox.count{!it.isRead}
 fun refreshPersonalInbox(){personalInbox=NotificationInbox.all(context,"personal")}
 fun openPersonalNotificationCenter(){refreshPersonalInbox();showPersonalNotifications=true}
 val personalExportLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
  if(uri!=null)scope.launch{runCatching{
   val json=withContext(Dispatchers.IO){PersonalBackupManager(dao).exportJson()}
   withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(json)}?:error("تعذر فتح ملف الحفظ.")}
  }.onSuccess{msg="تم تصدير نسخة أقساطي الشخصية بشكل مستقل."}.onFailure{msg="تعذر إنشاء النسخة الشخصية: ${it.message}"}}
 }
 val personalImportLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  if(uri!=null)scope.launch{runCatching{withContext(Dispatchers.IO){context.contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()}?:error("تعذرت قراءة الملف.")}}.onSuccess{pendingPersonalRestore=it}.onFailure{msg="تعذرت قراءة النسخة الشخصية: ${it.message}"}}
 }
 val seller=sellers.firstOrNull{it.id==sid};val product=purchases.firstOrNull{it.id==pid}
 val monthStart=remember{Calendar.getInstance().apply{set(Calendar.DAY_OF_MONTH,1);set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}.timeInMillis}
 val monthEnd=remember(monthStart){Calendar.getInstance().apply{timeInMillis=monthStart;add(Calendar.MONTH,1)}.timeInMillis}
 val monthRows=installments.filter{it.dueAt>=monthStart&&it.dueAt<monthEnd}
 val monthTotal=monthRows.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)}
 val allRemain=installments.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)}
 val allPaid=purchases.sumOf{it.downPaymentPiasters}+payments.sumOf{it.amountPiasters}
 val sellerProducts=purchases.filter{it.sellerId==sid};val productRows=installments.filter{it.purchaseId==pid}.sortedBy{it.dueAt}
 val visibleProductRows=if(hidePaidInstallments)productRows.filter{it.paidPiasters<it.amountPiasters}else productRows
 val personalDetailsListState=rememberLazyListState()
 LaunchedEffect(focusInstallmentId,visibleProductRows,product){val targetIndex=visibleProductRows.indexOfFirst{it.id==focusInstallmentId};if(targetIndex>=0)personalDetailsListState.animateScrollToItem(6+targetIndex)}
 val sortedSellers=when(sellerSort){"newest"->sellers.sortedByDescending{it.createdAt};"alphabetical"->sellers.sortedBy{it.name.lowercase(Locale.getDefault())};else->sellers.sortedBy{it.createdAt}}
 fun saveSeller(n:String,ph:String?,ad:String?,notes:String?,photo:String?){scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();runCatching{dao.addSeller(PersonalSellerEntity(name=n.trim(),phone=ph,address=ad,notes=notes,photoUri=photo))}.onSuccess{onUndoSnapshot("إضافة بائع",undoBefore);onActivityLog("personal","إضافة بائع • $n • تمت إضافة بائع جديد إلى قسم أقساطي الشخصية.");addSeller=false;msg="تمت إضافة البائع."}.onFailure{msg="تعذرت الإضافة: ${it.message}"}}}
 fun saveProduct(n:String,tv:String,dv:String,nv:String,first:Long,days:String,hour:String,minute:String){
  val t=pParse(tv);val d=pParse(dv);val count=nv.toIntOrNull();val reminderEnabled=days!="disabled";val lead=days.toIntOrNull()?:defaultReminderDays;val h=hour.toIntOrNull()?:9;val m=minute.toIntOrNull()?:0
  if(n.isBlank()||t==null||t<=0||d==null||d>t||count==null||count !in 1..120||first<=0||(reminderEnabled&&(lead !in 0..30||h !in 0..23||m !in 0..59))){msg="راجع اسم المنتج والسعر والمقدم وعدد الأقساط والتاريخ وموعد الإشعار.";return}
  val rem=t-d;if(rem<count){msg="المتبقي لا يكفي لعدد الأقساط.";return}
  scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();runCatching{
   val id=dao.addPurchase(PersonalPurchaseEntity(sellerId=sid?:error("البائع غير محدد"),productName=n.trim(),totalPiasters=t,downPaymentPiasters=d,installmentCount=count,firstDueAt=first,reminderDaysBefore=lead,reminderHour=h,reminderMinute=m))
   personalPrefs.edit().putBoolean("personal_reminder_enabled_purchase_$id",reminderEnabled).apply()
   val anchorDay=Calendar.getInstance().apply{timeInMillis=first}.get(Calendar.DAY_OF_MONTH)
   var extra=rem%count;val base=rem/count
   val rows=(0 until count).map{idx->
    val dueCalendar=Calendar.getInstance().apply{
     timeInMillis=first
     set(Calendar.DAY_OF_MONTH,1)
     add(Calendar.MONTH,idx)
     set(Calendar.DAY_OF_MONTH,minOf(anchorDay,getActualMaximum(Calendar.DAY_OF_MONTH)))
    }
    PersonalInstallmentEntity(purchaseId=id,amountPiasters=base+(if(extra>0){extra--;1L}else 0L),dueAt=dueCalendar.timeInMillis)
   }
   dao.addInstallments(rows);rows.forEach{row->PersonalReminderScheduler.schedule(context,id,row.id,row.dueAt,lead,h,m)}
  }.onSuccess{onUndoSnapshot("إضافة منتج شخصي",undoBefore);onActivityLog("personal","إضافة منتج شخصي • $n • تم إنشاء المنتج وأقساطه.");addProduct=false;msg=if(reminderEnabled)"تم حفظ المنتج وإنشاء الأقساط وجدولة التذكيرات." else "تم حفظ المنتج وإنشاء الأقساط بدون موعد تذكير."}.onFailure{msg="تعذرت إضافة المنتج: ${it.message}"}}
 }
 Column(modifier.fillMaxSize().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  if(pid==null && sid==null) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
   Column(Modifier.weight(1f)) { Text("أقساطي الشخصية",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.ExtraBold); Text("مساحة مستقلة لمشترياتك الشخصية",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
   Box(Modifier.size(48.dp),contentAlignment=Alignment.Center){
    Surface(
     modifier=Modifier.size(42.dp).clickable{openPersonalNotificationCenter()},
     shape=RoundedCornerShape(12.dp),
     color=Color.Transparent,
      border=null
    ){
     Box(contentAlignment=Alignment.Center){
      Icon(Icons.Rounded.Notifications,null)
      if(personalUnread>0)Surface(Modifier.align(Alignment.CenterEnd).offset(x=(-8).dp,y=(-8).dp).size(9.dp),shape=RoundedCornerShape(50),color=Color(0xFF22B85A)){}
     }
    }
   }
   IconButton(onClick={showPersonalSettings=true}) { Icon(Icons.Rounded.Settings,null) }
  }
  when{
   product!=null->{
    Row(verticalAlignment=Alignment.CenterVertically){
     IconButton(onClick={pid=null}){Icon(Icons.Rounded.ArrowBack,null)}
     Column(Modifier.weight(1f)){Text(product.productName,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);Text(seller?.name.orEmpty(),style=MaterialTheme.typography.bodySmall)}
     IconButton(onClick={editingPurchaseDetails=product}){Icon(Icons.Rounded.Edit,null)}
     IconButton(onClick={deletingPurchase=product}){Icon(Icons.Rounded.DeleteOutline,null,tint=MaterialTheme.colorScheme.error)}
     Box(Modifier.size(48.dp),contentAlignment=Alignment.Center){
    Surface(
     modifier=Modifier.size(42.dp).clickable{openPersonalNotificationCenter()},
     shape=RoundedCornerShape(12.dp),
     color=Color.Transparent,
      border=null
    ){
     Box(contentAlignment=Alignment.Center){
      Icon(Icons.Rounded.Notifications,null)
      if(personalUnread>0)Surface(Modifier.align(Alignment.CenterEnd).offset(x=(-8).dp,y=(-8).dp).size(9.dp),shape=RoundedCornerShape(50),color=Color(0xFF22B85A)){}
     }
    }
   }
     IconButton(onClick={showPersonalSettings=true}){Icon(Icons.Rounded.Settings,null)}
    }
    val paid=(product.downPaymentPiasters+payments.filter{p->productRows.any{it.id==p.installmentId}}.sumOf{it.amountPiasters}).coerceAtMost(product.totalPiasters)
    val remaining=(product.totalPiasters-paid).coerceAtLeast(0)
    val overdueCount=productRows.count{it.dueAt+personalGraceMillis<System.currentTimeMillis()&&it.paidPiasters<it.amountPiasters}
    LazyColumn(state=personalDetailsListState,verticalArrangement=Arrangement.spacedBy(15.dp)){
     item{PersonalPaymentProgress(paid,product.totalPiasters,overdueCount,productRows.count{it.paidPiasters>=it.amountPiasters},productRows.size)}
     item{
      Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
        OutlinedButton(onClick={selectingPersonalInstallments=!selectingPersonalInstallments;selectedPersonalInstallmentIds=emptySet();if(selectingPersonalInstallments)selectingPersonalPayments=false},modifier=Modifier.weight(1f)){Text(if(selectingPersonalInstallments)"إلغاء تحديد الأقساط" else "تحديد الأقساط")}
        OutlinedButton(onClick={selectingPersonalPayments=!selectingPersonalPayments;selectedPersonalPaymentIds=emptySet();if(selectingPersonalPayments)selectingPersonalInstallments=false},modifier=Modifier.weight(1f)){Text(if(selectingPersonalPayments)"إلغاء تحديد الدفعات" else "تحديد الدفعات")}
       }
       if(selectingPersonalInstallments)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
        OutlinedButton(onClick={val ids=productRows.map{it.id}.toSet();selectedPersonalInstallmentIds=if(selectedPersonalInstallmentIds.containsAll(ids))selectedPersonalInstallmentIds-ids else selectedPersonalInstallmentIds+ids},modifier=Modifier.weight(1f)){Text("تحديد / إلغاء الكل")}
        Button(onClick={confirmBulkPersonalInstallmentDelete=true},enabled=selectedPersonalInstallmentIds.isNotEmpty(),modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){Text("حذف المحدد (${selectedPersonalInstallmentIds.size})")}
       }
       if(selectingPersonalPayments)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
        val ids=payments.filter{pay->productRows.any{it.id==pay.installmentId}}.map{it.id}.toSet()
        OutlinedButton(onClick={selectedPersonalPaymentIds=if(selectedPersonalPaymentIds.containsAll(ids))selectedPersonalPaymentIds-ids else selectedPersonalPaymentIds+ids},modifier=Modifier.weight(1f)){Text("تحديد / إلغاء الكل")}
        Button(onClick={confirmBulkPersonalPaymentDelete=true},enabled=selectedPersonalPaymentIds.isNotEmpty(),modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){Text("حذف المحدد (${selectedPersonalPaymentIds.size})")}
       }
      }
     }
     item{Text("تفاصيل المبلغ",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)}
     item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){PCard("السعر الإجمالي",pMoney(product.totalPiasters),Modifier.weight(1f));PCard("المقدم",pMoney(product.downPaymentPiasters),Modifier.weight(1f))}}
     item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){PCard("إجمالي المدفوع",pMoney(paid),Modifier.weight(1f));PCard("المتبقي",pMoney(remaining),Modifier.weight(1f))}}
     item{Text("جدول الأقساط",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)}
     items(visibleProductRows,key={it.id}){row->
      val left=row.amountPiasters-row.paidPiasters;val late=row.dueAt+personalGraceMillis<System.currentTimeMillis()&&left>0
      val bg=when{left==0L->Color(0xFFE3F5E8);late->Color(0xFFFFE5E5);row.paidPiasters>0->Color(0xFFFFF2CC);else->MaterialTheme.colorScheme.surfaceVariant}
      Card(colors=CardDefaults.cardColors(containerColor=bg),shape = MaterialTheme.shapes.medium,border=androidx.compose.foundation.BorderStroke(1.dp,when{left==0L->Color(0xFF9DD9AC);late->Color(0xFFF2A0A0);row.paidPiasters>0->Color(0xFFE8C45D);else->MaterialTheme.colorScheme.outlineVariant})){Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
       Row(verticalAlignment=Alignment.CenterVertically){
        if(selectingPersonalInstallments)Checkbox(checked=row.id in selectedPersonalInstallmentIds,onCheckedChange={checked->selectedPersonalInstallmentIds=if(checked)selectedPersonalInstallmentIds+row.id else selectedPersonalInstallmentIds-row.id})
        Text("القسط ${productRows.indexOf(row)+1}" + if(row.id==focusInstallmentId) " • القسط المرتبط بالإشعار" else "",fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
        if(!selectingPersonalInstallments){IconButton(onClick={editingPersonalInstallment=row}){Icon(Icons.Rounded.Edit,null)};IconButton(onClick={deletingPersonalInstallment=row}){Icon(Icons.Rounded.DeleteOutline,null,tint=MaterialTheme.colorScheme.error)}}
        Surface(color=if(row.id==focusInstallmentId)MaterialTheme.colorScheme.tertiaryContainer else when{left==0L->Color(0xFFBFE8C9);late->Color(0xFFFFCACA);row.paidPiasters>0->Color(0xFFFFDF8A);else->MaterialTheme.colorScheme.surfaceVariant},shape = MaterialTheme.shapes.medium,border=if(row.id==focusInstallmentId)androidx.compose.foundation.BorderStroke(2.dp,MaterialTheme.colorScheme.tertiary) else null){Text(when{left==0L->"مدفوع";late->"متأخر";row.paidPiasters>0->"مدفوع جزئيًا";row.dueAt<System.currentTimeMillis()+86400000L->"مستحق قريبًا";else->"قادم"},modifier=Modifier.padding(horizontal=10.dp,vertical=5.dp),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.labelMedium,color=Color(0xFF28332D))}}
       Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Rounded.CalendarMonth,null,tint=MaterialTheme.colorScheme.primary);Text("موعد الاستحقاق: ${pDate(row.dueAt)}",fontWeight=FontWeight.Medium)}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){PCard("قيمة القسط",pMoney(row.amountPiasters),Modifier.weight(1f));PCard("المتبقي",pMoney(left),Modifier.weight(1f))}
        if(row.paidPiasters>0)PCard("تم سداده",pMoney(row.paidPiasters))
       val paymentHistory=payments.filter{it.installmentId==row.id}.sortedByDescending{it.paidAt}
       if(paymentHistory.isNotEmpty()){
        HorizontalDivider()
        Text("سجل دفعات القسط",fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.labelMedium)
        paymentHistory.forEach{payment->
         Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface.copy(alpha=.8f)),shape = MaterialTheme.shapes.medium){
          Column(Modifier.fillMaxWidth().padding(9.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
           Text(pMoney(payment.amountPiasters),fontWeight=FontWeight.Bold)
           Text("${pDate(payment.paidAt)} • ${SimpleDateFormat("hh:mm a",Locale.getDefault()).format(Date(payment.paidAt))}",style=MaterialTheme.typography.bodySmall)
           payment.note?.takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
           Row(verticalAlignment=Alignment.CenterVertically){
            if(selectingPersonalPayments)Checkbox(checked=payment.id in selectedPersonalPaymentIds,onCheckedChange={checked->selectedPersonalPaymentIds=if(checked)selectedPersonalPaymentIds+payment.id else selectedPersonalPaymentIds-payment.id})
            if(!selectingPersonalPayments){TextButton(onClick={editingPersonalPayment=payment}){Text("تعديل")};TextButton(onClick={deletingPersonalPayment=payment}){Text("حذف",color=MaterialTheme.colorScheme.error)}}
           }
          }
         }
        }
       }
       if(left>0 && !selectingPersonalInstallments && !selectingPersonalPayments)Button(onClick={payId=row.id},modifier=Modifier.fillMaxWidth()){Text("تسجيل سداد")}
      }}
     }
    }
   }
   seller!=null->{
    Row(verticalAlignment=Alignment.CenterVertically){
     IconButton(onClick={sid=null}){Icon(Icons.Rounded.ArrowBack,null)}
     Column(Modifier.weight(1f)){Text(seller.name,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);Text("مشترياتك من هذا البائع",style=MaterialTheme.typography.bodySmall)}
     Box(Modifier.size(48.dp),contentAlignment=Alignment.Center){
    Surface(
     modifier=Modifier.size(42.dp).clickable{openPersonalNotificationCenter()},
     shape=RoundedCornerShape(12.dp),
     color=Color.Transparent,
      border=null
    ){
     Box(contentAlignment=Alignment.Center){
      Icon(Icons.Rounded.Notifications,null)
      if(personalUnread>0)Surface(Modifier.align(Alignment.CenterEnd).offset(x=(-8).dp,y=(-8).dp).size(9.dp),shape=RoundedCornerShape(50),color=Color(0xFF22B85A)){}
     }
    }
   }
     IconButton(onClick={showPersonalSettings=true}){Icon(Icons.Rounded.Settings,null)}
     IconButton(onClick={sellerInfo=true}){Icon(Icons.Rounded.Info,null)}
     IconButton(onClick={editingSeller=seller}){Icon(Icons.Rounded.Edit,null)}
     IconButton(onClick={deletingSeller=seller}){Icon(Icons.Rounded.DeleteOutline,null,tint=MaterialTheme.colorScheme.error)}
    }
    val monthly=sellerProducts.sumOf{p->monthRows.filter{it.purchaseId==p.id}.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)}}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){PCard("قسط الشهر",pMoney(monthly),Modifier.weight(1f));PCard("عدد المنتجات",sellerProducts.size.toString(),Modifier.weight(1f))}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
     Button(onClick={addProduct=true},modifier=Modifier.weight(1f)){Icon(Icons.Rounded.Add,null);Text("إضافة منتج")}
     OutlinedButton(onClick={selectingPurchases=!selectingPurchases;selectedPurchaseIds=emptySet()}){Text(if(selectingPurchases)"إلغاء التحديد" else "تحديد")}
    }
    if(selectingPurchases) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
     OutlinedButton(onClick={val visible=sellerProducts.map{it.id}.toSet();selectedPurchaseIds=if(selectedPurchaseIds.containsAll(visible))selectedPurchaseIds-visible else selectedPurchaseIds+visible},modifier=Modifier.weight(1f)){Text("تحديد / إلغاء الكل")}
     Button(onClick={confirmBulkPurchaseDelete=true},enabled=selectedPurchaseIds.isNotEmpty(),modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){Text("حذف المحدد (${selectedPurchaseIds.size})")}
    }
    LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp)){items(sellerProducts,key={it.id}){p->
     val rows=installments.filter{it.purchaseId==p.id};val pPaid=p.downPaymentPiasters+payments.filter{pay->rows.any{it.id==pay.installmentId}}.sumOf{it.amountPiasters};val left=(p.totalPiasters-pPaid).coerceAtLeast(0)
     val due=rows.filter{it.dueAt>=monthStart&&it.dueAt<monthEnd}.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)}
     Card(Modifier.fillMaxWidth().clickable{pid=p.id},shape = MaterialTheme.shapes.medium,border=androidx.compose.foundation.BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
      Row(verticalAlignment=Alignment.CenterVertically){
       if(selectingPurchases)Checkbox(checked=p.id in selectedPurchaseIds,onCheckedChange={checked->selectedPurchaseIds=if(checked)selectedPurchaseIds+p.id else selectedPurchaseIds-p.id})
       Text(p.productName,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
       if(!selectingPurchases){TextButton(onClick={pid=p.id}){Text("تفاصيل المنتج")};IconButton(onClick={editingPurchaseDetails=p}){Icon(Icons.Rounded.Edit,null)};IconButton(onClick={deletingPurchase=p}){Icon(Icons.Rounded.DeleteOutline,null,tint=MaterialTheme.colorScheme.error)}}
      }
      PersonalPaymentProgress(pPaid.coerceAtMost(p.totalPiasters),p.totalPiasters,rows.count{it.dueAt+personalGraceMillis<System.currentTimeMillis()&&it.paidPiasters<it.amountPiasters},rows.count{it.paidPiasters>=it.amountPiasters},rows.size)
      Row(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
       Surface(color=if(left==0L)Color(0xFFE3F5E8) else MaterialTheme.colorScheme.surfaceVariant,shape = MaterialTheme.shapes.medium){Text(if(left==0L)"مكتمل" else "قيد السداد",modifier=Modifier.padding(horizontal=10.dp,vertical=5.dp),style=MaterialTheme.typography.labelSmall,fontWeight=FontWeight.Bold)}
       if(showRemainingOnCard)PValue("المتبقي",pMoney(left),Modifier.weight(1f))
       if(showDueOnCard)PValue("المستحق هذا الشهر",pMoney(due),Modifier.weight(1f))
      }
     }}
    }}
   }
   else->{
    Card(Modifier.fillMaxWidth(),shape = MaterialTheme.shapes.medium,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){Icon(Icons.Rounded.ShoppingBag,null,tint=MaterialTheme.colorScheme.primary);Column{Text("إدارة مشترياتك الشخصية",fontWeight=FontWeight.Bold);Text("البائعون والمنتجات والأقساط في مكان واحد، بعيدًا عن نشاطك التجاري.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}
    Card(Modifier.fillMaxWidth().clickable{monthInfo=true},colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer),shape = MaterialTheme.shapes.medium){Column(Modifier.padding(16.dp)){Text("إجمالي أقساط جميع البائعين هذا الشهر",fontWeight=FontWeight.SemiBold);Text(pMoney(monthTotal),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.ExtraBold);Text("اضغط لعرض تفاصيل كل بائع ومنتجاته",style=MaterialTheme.typography.bodySmall)}}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){PCard("إجمالي المدفوع",pMoney(allPaid),Modifier.weight(1f));PCard("إجمالي المتبقي",pMoney(allRemain),Modifier.weight(1f))}
    OutlinedTextField(search,{search=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("ابحث عن بائع")},leadingIcon={Icon(Icons.Rounded.Search,null)})
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
     Button(onClick={addSeller=true},modifier=Modifier.weight(1f)){Icon(Icons.Rounded.Add,null);Text("إضافة بائع")}
     OutlinedButton(onClick={selectingSellers=!selectingSellers;selectedSellerIds=emptySet()}){Text(if(selectingSellers)"إلغاء التحديد" else "تحديد")}
    }
    if(selectingSellers) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
     OutlinedButton(onClick={val visible=sortedSellers.filter{it.name.contains(search,true)||it.phone.orEmpty().contains(search,true)}.map{it.id}.toSet();selectedSellerIds=if(selectedSellerIds.containsAll(visible))selectedSellerIds-visible else selectedSellerIds+visible},modifier=Modifier.weight(1f)){Text("تحديد / إلغاء الظاهر")}
     Button(onClick={confirmBulkSellerDelete=true},enabled=selectedSellerIds.isNotEmpty(),modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){Text("حذف المحدد (${selectedSellerIds.size})")}
    }
    LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp)){val filtered=sortedSellers.filter{it.name.contains(search,true)||it.phone.orEmpty().contains(search,true)}
     if(filtered.isEmpty())item{PEmpty()}
     items(filtered,key={it.id}){s->
      val ps=purchases.filter{it.sellerId==s.id};val ids=ps.map{it.id}.toSet();val rows=installments.filter{it.purchaseId in ids}
      val paid=ps.sumOf{it.downPaymentPiasters}+payments.filter{pay->rows.any{it.id==pay.installmentId}}.sumOf{it.amountPiasters};val left=(ps.sumOf{it.totalPiasters}-paid).coerceAtLeast(0);val due=monthRows.filter{it.purchaseId in ids}.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)}
      Card(Modifier.fillMaxWidth().clickable{sid=s.id},shape = MaterialTheme.shapes.medium){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
       Row(verticalAlignment=Alignment.CenterVertically){
       if(selectingSellers)Checkbox(checked=s.id in selectedSellerIds,onCheckedChange={checked->selectedSellerIds=if(checked)selectedSellerIds+s.id else selectedSellerIds-s.id})
       Icon(Icons.Rounded.Storefront,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){Text(s.name,fontWeight=FontWeight.Bold);if(showSellerPhoneOnCard)Text(if(FinancialPrivacy.hidden)"••••••" else s.phone?:"رقم الهاتف غير مسجل",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
       if(!selectingSellers)TextButton(onClick={sid=s.id;sellerInfo=true}){Text("عرض التفاصيل")}
      }
       HorizontalDivider();Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){PValue("المنتجات",ps.size.toString(),Modifier.weight(1f));PValue("المتبقي",pMoney(left),Modifier.weight(1f));PValue("قسط الشهر",pMoney(due),Modifier.weight(1f))}
      }}
     }
    }
   }
  }
 }
 if(addSeller)PSellerDialog({addSeller=false},::saveSeller)
 if(addProduct)PProductDialog({addProduct=false},defaultInstallmentCount,defaultReminderDays,defaultReminderHour,defaultReminderMinute,::saveProduct)
 if(sellerInfo&&seller!=null)AlertDialog(onDismissRequest={sellerInfo=false},title={Text("تفاصيل البائع")},text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){Text("الاسم: ${seller.name}");Text("الهاتف: ${if(FinancialPrivacy.hidden)"••••••" else seller.phone?:"غير مسجل"}");Text("العنوان: ${if(FinancialPrivacy.hidden)"••••••" else seller.address?:"غير مسجل"}");Text("ملاحظات: ${if(FinancialPrivacy.hidden)"••••••" else seller.notes?:"لا توجد"}")}},confirmButton={TextButton(onClick={sellerInfo=false}){Text("إغلاق")}})
 if(monthInfo)AlertDialog(onDismissRequest={monthInfo=false},title={Text("أقساط جميع البائعين هذا الشهر")},text={Column(Modifier.heightIn(max=430.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){sellers.forEach{s->val ids=purchases.filter{it.sellerId==s.id}.map{it.id}.toSet();val rows=monthRows.filter{it.purchaseId in ids && it.paidPiasters<it.amountPiasters};if(rows.isNotEmpty()){Text(s.name,fontWeight=FontWeight.Bold);rows.groupBy{it.purchaseId}.forEach{(id,rs)->Text("• ${purchases.firstOrNull{it.id==id}?.productName}: ${pMoney(rs.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)})}")};Text("إجمالي البائع: ${pMoney(rows.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)})}",color=MaterialTheme.colorScheme.primary);HorizontalDivider()}}}},confirmButton={TextButton(onClick={monthInfo=false}){Text("إغلاق")}})
 if(payId!=null){val row=installments.firstOrNull{it.id==payId};if(row!=null)PPaymentDialog(row.amountPiasters-row.paidPiasters,{payId=null}){amount,note->
  val id=payId?:return@PPaymentDialog
  scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();runCatching{dao.recordPersonalPayment(id,amount,note)}.onSuccess{onUndoSnapshot("تسجيل دفعة شخصية",undoBefore);onActivityLog("personal","تسجيل دفعة شخصية • تم تسجيل ${pMoney(amount)} في قسم أقساطي الشخصية.");val r=dao.getInstallment(id);val p=r?.let{dao.getPurchase(it.purchaseId)};if(p!=null&&r!=null){
    if(r.paidPiasters<r.amountPiasters&&partialNotifications&&personalPrefs.getBoolean("partial_notifications_enabled",true)){
     val who=dao.sellerForPurchase(p.sellerId)?.name?:"البائع";val allRows=dao.installmentsForPurchase(p.id);val index=allRows.indexOfFirst{it.id==r.id}+1
     showPersonalPartialPaymentNotification(context,who,p.productName,index,r.paidPiasters,(r.amountPiasters-r.paidPiasters).coerceAtLeast(0),p.id,r.id);refreshPersonalInbox()
    }
    if(r.paidPiasters>=r.amountPiasters){PersonalReminderScheduler.cancelInstallment(context,p.id,r.id);dao.installmentsForPurchase(p.id).filter{it.paidPiasters<it.amountPiasters}.forEach{row->PersonalReminderScheduler.schedule(context,p.id,row.id,row.dueAt,p.reminderDaysBefore,p.reminderHour,p.reminderMinute)}}
   };payId=null;msg="تم تسجيل السداد."}.onFailure{msg="تعذر تسجيل السداد: ${it.message}"}}
 }}

 if(editingPurchaseDetails!=null)PPurchaseEditDialog(editingPurchaseDetails!!,sellers,{editingPurchaseDetails=null}){name,sellerId,total,down,count,due,days,hour,minute->
  val target=editingPurchaseDetails?:return@PPurchaseEditDialog
  scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();runCatching{
   dao.revisePersonalPurchase(target.id,sellerId,name,total,down,count,due,days,hour,minute)
   val updated=dao.getPurchase(target.id)?:error("المنتج غير موجود بعد التعديل.")
   dao.installmentsForPurchase(target.id).filter{it.paidPiasters<it.amountPiasters}.forEach{row->
    PersonalReminderScheduler.schedule(context,updated.id,row.id,row.dueAt,updated.reminderDaysBefore,updated.reminderHour,updated.reminderMinute)
   }
  }.onSuccess{
   onActivityLog("personal","تعديل اتفاق شراء • ${target.productName} • تم تحديث بيانات المنتج وجدول أقساطه الشخصي.")
   onUndoSnapshot("تعديل اتفاق شراء",undoBefore)
   msg="تم تعديل اتفاق الشراء وإعادة توزيع الأقساط مع الحفاظ على الدفعات السابقة."
  }.onFailure{msg="تعذر تعديل اتفاق الشراء: ${it.message}"}}
  editingPurchaseDetails=null
 }
 if(confirmBulkPersonalInstallmentDelete){
  val rows=productRows.filter{it.id in selectedPersonalInstallmentIds}
  val paymentRows=payments.filter{pay->rows.any{it.id==pay.installmentId}}
  AlertDialog(onDismissRequest={confirmBulkPersonalInstallmentDelete=false},title={Text("مراجعة حذف الأقساط الشخصية")},
   text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
    Text("عدد الأقساط: ${rows.size}")
    Text("إجمالي قيمة الأقساط: ${pMoney(rows.sumOf{it.amountPiasters})}")
    Text("سجلات الدفعات التابعة التي ستُحذف: ${paymentRows.size} • ${pMoney(paymentRows.sumOf{it.amountPiasters})}")
    Text("سيُعاد حساب إجمالي المنتج وعدد الأقساط والمتبقي تلقائيًا. لن تتأثر بيانات النشاط التجاري.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
   }},
   confirmButton={TextButton(onClick={scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();installments.filter{it.id in selectedPersonalInstallmentIds}.forEach{TrashManager.archivePersonal(activityDao,"installment",it.id,"قسط شخصي رقم #"+it.id,undoBefore)};runCatching{dao.deletePersonalInstallmentsSafely(selectedPersonalInstallmentIds.toList())}.onSuccess{onUndoSnapshot("حذف أقساط شخصية متعددة",undoBefore);onActivityLog("personal","حذف $it قسطًا شخصيًا ونقلها إلى سلة المحذوفات.");msg="تم حذف $it قسط وإعادة حساب اتفاق الشراء."}.onFailure{msg="تعذر الحذف: ${it.message}"};confirmBulkPersonalInstallmentDelete=false;selectingPersonalInstallments=false;selectedPersonalInstallmentIds=emptySet()}}){Text("تأكيد الحذف",color=MaterialTheme.colorScheme.error)}},
   dismissButton={TextButton(onClick={confirmBulkPersonalInstallmentDelete=false}){Text("إلغاء")}})
 }
 if(confirmBulkPersonalPaymentDelete){
  val rows=payments.filter{it.id in selectedPersonalPaymentIds}
  AlertDialog(onDismissRequest={confirmBulkPersonalPaymentDelete=false},title={Text("مراجعة حذف الدفعات الشخصية")},
   text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
    Text("عدد الدفعات: ${rows.size}")
    Text("إجمالي المبالغ: ${pMoney(rows.sumOf{it.amountPiasters})}")
    Text("سيُعاد حساب المدفوع والمتبقي وحالة الأقساط والمنتج تلقائيًا.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
   }},
   confirmButton={TextButton(onClick={scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();payments.filter{it.id in selectedPersonalPaymentIds}.forEach{TrashManager.archivePersonal(activityDao,"payment",it.id,"دفعة شخصية رقم #"+it.id,undoBefore)};runCatching{dao.deletePersonalPaymentsSafely(selectedPersonalPaymentIds.toList())}.onSuccess{onUndoSnapshot("حذف دفعات شخصية متعددة",undoBefore);onActivityLog("personal","حذف $it دفعة شخصية ونقلها إلى سلة المحذوفات.");msg="تم حذف $it دفعة وإعادة حساب حالة السداد."}.onFailure{msg="تعذر الحذف: ${it.message}"};confirmBulkPersonalPaymentDelete=false;selectingPersonalPayments=false;selectedPersonalPaymentIds=emptySet()}}){Text("تأكيد الحذف",color=MaterialTheme.colorScheme.error)}},
   dismissButton={TextButton(onClick={confirmBulkPersonalPaymentDelete=false}){Text("إلغاء")}})
 }
 if(confirmBulkSellerDelete){
  val targets=sellers.filter{it.id in selectedSellerIds}
  val targetPurchases=purchases.filter{it.sellerId in selectedSellerIds}
  val purchaseIds=targetPurchases.map{it.id}.toSet()
  val targetRows=installments.filter{it.purchaseId in purchaseIds}
  val rowIds=targetRows.map{it.id}.toSet()
  val targetPayments=payments.filter{it.installmentId in rowIds}
  AlertDialog(onDismissRequest={confirmBulkSellerDelete=false},title={Text("مراجعة حذف البائعين المحددين")},
   text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
    Text("عدد البائعين: ${targets.size}")
    Text("المنتجات المرتبطة: ${targetPurchases.size}")
    Text("الأقساط: ${targetRows.size} • الدفعات: ${targetPayments.size}")
    Text("إجمالي المبالغ المتبقية: ${pMoney(targetRows.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0L)})}")
    Text("سيتم حذف هذه البيانات من أقساطي الشخصية فقط، دون المساس بالنشاط التجاري.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
   }},
   confirmButton={TextButton(onClick={scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();sellers.filter{it.id in selectedSellerIds}.forEach{TrashManager.archivePersonal(activityDao,"seller",it.id,"بائع: "+it.name,undoBefore)};runCatching{dao.deletePersonalSellersSafely(selectedSellerIds.toList())}.onSuccess{onUndoSnapshot("حذف بائعين متعددين",undoBefore);onActivityLog("personal","حذف $it بائعًا وبياناتهم الشخصية المرتبطة ونقلها إلى سلة المحذوفات.");msg="تم حذف $it بائع وبياناتهم الشخصية المرتبطة."}.onFailure{msg="تعذر الحذف: ${it.message}"};confirmBulkSellerDelete=false;selectingSellers=false;selectedSellerIds=emptySet()}}){Text("تأكيد الحذف",color=MaterialTheme.colorScheme.error)}},
   dismissButton={TextButton(onClick={confirmBulkSellerDelete=false}){Text("إلغاء")}})
 }
 if(confirmBulkPurchaseDelete){
  val targets=sellerProducts.filter{it.id in selectedPurchaseIds}
  val ids=targets.map{it.id}.toSet()
  val rows=installments.filter{it.purchaseId in ids}
  val rowIds=rows.map{it.id}.toSet()
  val payRows=payments.filter{it.installmentId in rowIds}
  AlertDialog(onDismissRequest={confirmBulkPurchaseDelete=false},title={Text("مراجعة حذف المنتجات المحددة")},
   text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
    Text("عدد المنتجات: ${targets.size}")
    Text("الأقساط المرتبطة: ${rows.size} • الدفعات: ${payRows.size}")
    Text("المبالغ المسددة المسجلة: ${pMoney(rows.sumOf{it.paidPiasters})}")
    Text("المتبقي في الجداول: ${pMoney(rows.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0L)})}")
    Text("سيتم حذف المنتجات وأقساطها ودفعاتها من الحساب الشخصي فقط.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
   }},
   confirmButton={TextButton(onClick={scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();purchases.filter{it.id in selectedPurchaseIds}.forEach{TrashManager.archivePersonal(activityDao,"purchase",it.id,"منتج شخصي: "+it.productName,undoBefore)};runCatching{dao.deletePersonalPurchasesSafely(selectedPurchaseIds.toList())}.onSuccess{onUndoSnapshot("حذف منتجات شخصية متعددة",undoBefore);onActivityLog("personal","حذف $it منتجًا شخصيًا مع أقساطه ودفعاته ونقلها إلى سلة المحذوفات.");msg="تم حذف $it منتج وجداولها ودفعاتها."}.onFailure{msg="تعذر الحذف: ${it.message}"};confirmBulkPurchaseDelete=false;selectingPurchases=false;selectedPurchaseIds=emptySet()}}){Text("تأكيد الحذف",color=MaterialTheme.colorScheme.error)}},
   dismissButton={TextButton(onClick={confirmBulkPurchaseDelete=false}){Text("إلغاء")}})
 }
 deletingPurchase?.let{target->AlertDialog(onDismissRequest={deletingPurchase=null},title={Text("حذف المنتج")},text={Text("سيتم حذف «${target.productName}» وجدول أقساطه وسجل دفعاته الشخصي فقط. لن تتأثر بيانات النشاط التجاري.")},confirmButton={TextButton(onClick={scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();TrashManager.archivePersonal(activityDao,"purchase",target.id,"منتج شخصي: "+target.productName,undoBefore);runCatching{dao.deletePersonalPurchaseSafely(target.id)}.onSuccess{onUndoSnapshot("حذف منتج شخصي",undoBefore);onActivityLog("personal","حذف منتج شخصي • ${target.productName} • نُقلت أقساطه ودفعاته إلى سلة المحذوفات.");PersonalReminderScheduler.cancelPurchase(context,target.id);pid=null;msg="تم حذف المنتج وأقساطه ودفعاته الشخصية."}.onFailure{msg="تعذر الحذف: ${it.message}"};deletingPurchase=null}}){Text("حذف",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={deletingPurchase=null}){Text("إلغاء")}})}
 deletingSeller?.let{target->AlertDialog(onDismissRequest={deletingSeller=null},title={Text("حذف البائع")},text={Text("سيتم حذف «${target.name}» وكل المنتجات والأقساط والدفعات المسجلة لهذا البائع داخل أقساطي الشخصية فقط.")},confirmButton={TextButton(onClick={scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();TrashManager.archivePersonal(activityDao,"seller",target.id,"بائع: "+target.name,undoBefore);runCatching{dao.deletePersonalSellerSafely(target.id)}.onSuccess{onUndoSnapshot("حذف بائع شخصي",undoBefore);onActivityLog("personal","حذف بائع شخصي • ${target.name} • نُقلت بياناته الشخصية المرتبطة إلى سلة المحذوفات.");sid=null;pid=null;msg="تم حذف البائع وبياناته الشخصية."}.onFailure{msg="تعذر الحذف: ${it.message}"};deletingSeller=null}}){Text("حذف",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={deletingSeller=null}){Text("إلغاء")}})}
 deletingPersonalPayment?.let{target->AlertDialog(onDismissRequest={deletingPersonalPayment=null},title={Text("حذف دفعة شخصية")},text={Text("سيتم حذف الدفعة وإعادة حساب المبلغ المدفوع والمتبقي للقسط والمنتج.")},confirmButton={TextButton(onClick={scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();TrashManager.archivePersonal(activityDao,"payment",target.id,"دفعة شخصية رقم #"+target.id,undoBefore);runCatching{dao.deletePersonalPaymentSafely(target.id)}.onSuccess{onUndoSnapshot("حذف دفعة شخصية",undoBefore);onActivityLog("personal","حذف دفعة شخصية #${target.id} ونقلها إلى سلة المحذوفات.");msg="تم حذف الدفعة وإعادة حساب السداد."}.onFailure{msg="تعذر حذف الدفعة: ${it.message}"};deletingPersonalPayment=null}}){Text("حذف",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={deletingPersonalPayment=null}){Text("إلغاء")}})}


 if(editingSeller!=null)PSellerEditDialog(editingSeller!!,{editingSeller=null}){name,phone,address,notes->
  val target=editingSeller?:return@PSellerEditDialog
  scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();runCatching{dao.updateSellerFields(target.id,name.trim(),phone.ifBlank{null},address.ifBlank{null},notes.ifBlank{null},target.photoUri)}.onSuccess{onUndoSnapshot("تعديل بائع شخصي",undoBefore);onActivityLog("personal","تعديل بيانات بائع • ${target.name} • تم تعديل بياناته في قسم أقساطي الشخصية.");msg="تم تعديل بيانات البائع."}.onFailure{msg="تعذر تعديل البائع: ${it.message}"}}
  editingSeller=null
 }
 if(editingPersonalInstallment!=null) {
  val target=editingPersonalInstallment!!
  val defaultLateAt=Calendar.getInstance().apply { timeInMillis=target.dueAt; add(Calendar.DAY_OF_YEAR,2) }.timeInMillis
  val selectedLateAt=personalPrefs.getLong("personal_overdue_at_${target.id}",defaultLateAt)
  val targetPurchase=purchases.firstOrNull{it.id==target.purchaseId}
  val defaultReminderAt=Calendar.getInstance().apply {
   timeInMillis=target.dueAt
   add(Calendar.DAY_OF_YEAR,-(targetPurchase?.reminderDaysBefore?:1).coerceIn(0,30))
   set(Calendar.HOUR_OF_DAY,targetPurchase?.reminderHour?:9)
   set(Calendar.MINUTE,targetPurchase?.reminderMinute?:0)
   set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)
  }.timeInMillis
  val selectedReminderAt=personalPrefs.getLong("personal_reminder_at_${target.id}",defaultReminderAt)
  PInstallmentEditDialog(target,selectedReminderAt,selectedLateAt,{editingPersonalInstallment=null}){amount,dueAt,reminderAt,overdueAt->
   scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();runCatching{
    dao.updatePersonalInstallmentSafely(target.id,amount,dueAt)
    personalPrefs.edit()
     .putLong("personal_reminder_at_${target.id}",reminderAt)
     .putLong("personal_overdue_at_${target.id}",overdueAt)
     .remove("personal_due_sent_${target.id}")
     .remove("personal_overdue_sent_${target.id}")
     .apply()
    val updated=dao.getInstallment(target.id)
    val purchase=dao.getPurchase(target.purchaseId)
    if(updated!=null&&purchase!=null&&updated.paidPiasters<updated.amountPiasters){
     PersonalReminderScheduler.schedule(context,purchase.id,target.id,updated.dueAt,purchase.reminderDaysBefore,purchase.reminderHour,purchase.reminderMinute)
    } else PersonalReminderScheduler.cancelInstallment(context,target.purchaseId,target.id)
   }.onSuccess{onUndoSnapshot("تعديل قسط شخصي",undoBefore);onActivityLog("personal","تعديل قسط شخصي #${target.id} • تم تعديل قيمته وموعد الاستحقاق وموعد إشعار التأخير.");msg="تم تعديل القسط وموعد إشعار التأخير."}.onFailure{msg="تعذر تعديل القسط: ${it.message}"}}
   editingPersonalInstallment=null
  }
 }
 deletingPersonalInstallment?.let{target->AlertDialog(onDismissRequest={deletingPersonalInstallment=null},title={Text("حذف القسط")},text={Text("سيتم حذف القسط وسجل دفعاته، وتعديل إجمالي المنتج تلقائياً.")},confirmButton={TextButton(onClick={scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();TrashManager.archivePersonal(activityDao,"installment",target.id,"قسط شخصي رقم #"+target.id,undoBefore);runCatching{dao.deletePersonalInstallmentSafely(target.id)}.onSuccess{onUndoSnapshot("حذف قسط شخصي",undoBefore);onActivityLog("personal","حذف قسط شخصي #${target.id} ونقل بياناته إلى سلة المحذوفات.");PersonalReminderScheduler.cancelInstallment(context,target.purchaseId,target.id);msg="تم حذف القسط وتحديث إجمالي المنتج."}.onFailure{msg="تعذر حذف القسط: ${it.message}"};deletingPersonalInstallment=null}}){Text("حذف",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={deletingPersonalInstallment=null}){Text("إلغاء")}})}
 if(editingPersonalPayment!=null)PPersonalPaymentEditDialog(editingPersonalPayment!!,{editingPersonalPayment=null}){amount,paidAt,note->
  val target=editingPersonalPayment?:return@PPersonalPaymentEditDialog
  scope.launch{val undoBefore=PersonalBackupManager(dao).exportJson();runCatching{dao.updatePersonalPaymentSafely(target.id,amount,paidAt,note)}.onSuccess{onUndoSnapshot("تعديل دفعة شخصية",undoBefore);onActivityLog("personal","تعديل دفعة شخصية #${target.id} • تم تعديل بياناتها وإعادة حساب حالة القسط.");msg="تم تعديل الدفعة وإعادة حساب القسط."}.onFailure{msg="تعذر تعديل الدفعة: ${it.message}"}}
  editingPersonalPayment=null
 }

 if(askPersonalPermission)AlertDialog(onDismissRequest={askPersonalPermission=false;personalPermissionDeclined=true},title={Text("السماح بإشعارات أقساطي الشخصية؟")},text={Text("هل تسمح بإشعارات الأقساط الشخصية؟ عند الموافقة سيطلب أندرويد الإذن ثم يفتح إعدادات إشعارات التطبيق.")},confirmButton={Button(onClick={askPersonalPermission=false;personalPermissionDeclined=false;onRequestNotificationPermission()}){Text("السماح")}},dismissButton={TextButton(onClick={askPersonalPermission=false;personalPermissionDeclined=true}){Text("عدم السماح")}})
 if(showPersonalSettings) AlertDialog(
  onDismissRequest={showPersonalSettings=false;settingsSection=null},
  title={Row(verticalAlignment=Alignment.CenterVertically){if(settingsSection!=null)IconButton(onClick={settingsSection=null}){Icon(Icons.Rounded.ArrowBack,null)};Text(when(settingsSection){"general"->"الإعدادات العامة";"installments"->"إعدادات الأقساط";"notifications"->"إعدادات الإشعارات";"cards"->"تخصيص الكروت";"backup"->"النسخ الاحتياطي";"history"->"سجل العمليات";else->"إعدادات أقساطي الشخصية"},fontWeight=FontWeight.Bold)}},
  text={Column(Modifier.heightIn(max=540.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
   if(settingsSection==null){
    Text("إعدادات مستقلة تمامًا عن النشاط التجاري.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    listOf("general" to ("الإعدادات العامة" to "العملة والترتيب وإظهار البيانات"),"installments" to ("إعدادات الأقساط" to "القيم الافتراضية والمواعيد والسداد"),"notifications" to ("الإشعارات" to "التذكير والسداد الجزئي والتأخير"),"cards" to ("تخصيص الكروت" to "اختيار الملخص الظاهر على الكروت"),"backup" to ("النسخ الاحتياطي والبيانات" to "تصدير واستعادة البيانات الشخصية"),"history" to ("سجل العمليات" to "مراجعة الدفعات المسجلة")).forEach{(key,item)->
     Card(Modifier.fillMaxWidth().clickable{settingsSection=key},shape = MaterialTheme.shapes.medium){Row(Modifier.padding(13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
      Icon(when(key){"general"->Icons.Rounded.Tune;"installments"->Icons.Rounded.CalendarMonth;"notifications"->Icons.Rounded.Notifications;"cards"->Icons.Rounded.ViewAgenda;"backup"->Icons.Rounded.Backup;else->Icons.Rounded.History},null,tint=MaterialTheme.colorScheme.primary)
      Column(Modifier.weight(1f)){Text(item.first,fontWeight=FontWeight.SemiBold);Text(item.second,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
      Icon(Icons.Rounded.ChevronLeft,null)
     }}
    }
   }else when(settingsSection){
    "general"->{
     Text("العملة الحالية: الجنيه المصري (ج.م). يتم حفظ المبالغ وعرضها بالجنيه المصري دون تحويل عملات.",style=MaterialTheme.typography.bodySmall)
     Text("ترتيب البائعين",fontWeight=FontWeight.SemiBold)
     Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){FilterChip(selected=sellerSort=="oldest",onClick={sellerSort="oldest";personalPrefs.edit().putString("seller_sort",sellerSort).apply();onActivityLog("settings","أقساطي الشخصية • ترتيب البائعين: الأقدم أولاً")},label={Text("الأقدم أولًا")});FilterChip(selected=sellerSort=="newest",onClick={sellerSort="newest";personalPrefs.edit().putString("seller_sort",sellerSort).apply();onActivityLog("settings","أقساطي الشخصية • ترتيب البائعين: الأحدث أولاً")},label={Text("الأحدث أولًا")});FilterChip(selected=sellerSort=="alphabetical",onClick={sellerSort="alphabetical";personalPrefs.edit().putString("seller_sort",sellerSort).apply();onActivityLog("settings","أقساطي الشخصية • ترتيب البائعين أبجدياً")},label={Text("أبجديًا")})}
     SettingSwitch("إخفاء الأقساط المدفوعة من جدول الأقساط",hidePaidInstallments){hidePaidInstallments=it;personalPrefs.edit().putBoolean("hide_paid_installments",it).apply();onActivityLog("settings","أقساطي الشخصية • ${if(it)"إخفاء الأقساط المدفوعة" else "إظهار الأقساط المدفوعة"}")}
    }
    "installments"->{
     OutlinedTextField(defaultCountText,{v->defaultCountText=v;v.toIntOrNull()?.takeIf{it in 1..120}?.let{defaultInstallmentCount=it;personalPrefs.edit().putInt("default_installment_count",it).apply();onActivityLog("settings","أقساطي الشخصية • تغيير عدد الأقساط الافتراضي إلى $it")}},label={Text("عدد الأقساط الافتراضي للمنتجات الجديدة")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
     Text("التذكير الافتراضي للمنتجات الجديدة",fontWeight=FontWeight.SemiBold)
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(selected=defaultReminderDays==0,onClick={defaultReminderDays=0;personalPrefs.edit().putInt("default_reminder_days",0).apply();onActivityLog("settings","أقساطي الشخصية • ضبط التذكير الافتراضي في نفس اليوم")},label={Text("نفس اليوم")});FilterChip(selected=defaultReminderDays==1,onClick={defaultReminderDays=1;personalPrefs.edit().putInt("default_reminder_days",1).apply();onActivityLog("settings","أقساطي الشخصية • ضبط التذكير قبل الاستحقاق بيوم")},label={Text("قبلها بيوم")});FilterChip(selected=defaultReminderDays==2,onClick={defaultReminderDays=2;personalPrefs.edit().putInt("default_reminder_days",2).apply();onActivityLog("settings","أقساطي الشخصية • ضبط التذكير قبل الاستحقاق بيومين")},label={Text("قبلها بيومين")})}
      val defaultTimeValue=Calendar.getInstance().apply{set(Calendar.HOUR_OF_DAY,defaultReminderHour);set(Calendar.MINUTE,defaultReminderMinute);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}.timeInMillis
      AqsatiTimePickerButton("الوقت الافتراضي",defaultTimeValue,Modifier.fillMaxWidth()){selected->
       val picked=Calendar.getInstance().apply{timeInMillis=selected}
       defaultReminderHour=picked.get(Calendar.HOUR_OF_DAY);defaultReminderMinute=picked.get(Calendar.MINUTE)
       personalPrefs.edit().putInt("default_reminder_hour",defaultReminderHour).putInt("default_reminder_minute",defaultReminderMinute).apply()
       onActivityLog("settings","أقساطي الشخصية • تغيير وقت التذكير الافتراضي إلى ${pTime(defaultReminderHour,defaultReminderMinute)}")
      }
     Text("تُستخدم هذه القيم عند إضافة منتج جديد، ويمكن تغيير موعده من شاشة الإضافة.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
    "notifications"->{
     Text(if(notificationAllowed && !personalPermissionDeclined) "حالة إذن الإشعارات: مسموح" else "حالة إذن الإشعارات: غير مسموح",color=if(notificationAllowed && !personalPermissionDeclined)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,fontWeight=FontWeight.SemiBold)
     OutlinedButton(onClick={askPersonalPermission=true},modifier=Modifier.fillMaxWidth()){Icon(Icons.Rounded.NotificationsActive,null);Spacer(Modifier.width(7.dp));Text("السماح بإشعارات أقساطي الشخصية")}
     SettingSwitch("تذكيرات موعد القسط",personalReminders){enabled->personalReminders=enabled;personalPrefs.edit().putBoolean("reminders_enabled",enabled).apply();onActivityLog("settings","أقساطي الشخصية • تذكيرات الأقساط: ${if(enabled)"مفعّلة" else "متوقفة"}");if(enabled)purchases.forEach{purchase->installments.filter{it.purchaseId==purchase.id&&it.paidPiasters<it.amountPiasters}.forEach{row->PersonalReminderScheduler.schedule(context,purchase.id,row.id,row.dueAt,purchase.reminderDaysBefore,purchase.reminderHour,purchase.reminderMinute)}}}
     SettingSwitch("إشعارات السداد الجزئي",partialNotifications){partialNotifications=it;personalPrefs.edit().putBoolean("partial_notifications_enabled",it).apply();onActivityLog("settings","أقساطي الشخصية • إشعارات السداد الجزئي: ${if(it)"مفعّلة" else "متوقفة"}")}
     SettingSwitch("إشعارات الأقساط المتأخرة",overdueNotifications){overdueNotifications=it;personalPrefs.edit().putBoolean("overdue_notifications_enabled",it).apply();onActivityLog("settings","أقساطي الشخصية • إشعارات التأخير: ${if(it)"مفعّلة" else "متوقفة"}")}
     Text("فترة السماح قبل اعتبار القسط متأخرًا",fontWeight=FontWeight.SemiBold)
     Text("$personalGraceDays يوم",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
     Slider(value=personalGraceDays.toFloat(),onValueChange={value->
      val updated=value.toInt().coerceIn(0,7)
      if(updated!=personalGraceDays){
       personalGraceDays=updated
       personalPrefs.edit().putInt("personal_grace_days",updated).apply()
       onActivityLog("settings","أقساطي الشخصية • تغيير فترة السماح إلى $updated يوم")
       purchases.forEach{purchase->
        installments.filter{it.purchaseId==purchase.id&&it.paidPiasters<it.amountPiasters}
         .forEach{row->PersonalReminderScheduler.schedule(context,purchase.id,row.id,row.dueAt,purchase.reminderDaysBefore,purchase.reminderHour,purchase.reminderMinute)}
       }
      }
     },valueRange=0f..7f,steps=6)
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
      Text("بدون سماح",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
      Text("7 أيام",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
     }
     if(personalGraceDays==2)Text("يومان — الإعداد الافتراضي",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
     Text("فترة السماح الشخصية مستقلة عن إعدادات النشاط التجاري. كل نوع من الإشعارات مستقل ويمكن تشغيله أو إيقافه.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
    "cards"->{
     SettingSwitch("إظهار رقم هاتف البائع على الكارت",showSellerPhoneOnCard){showSellerPhoneOnCard=it;personalPrefs.edit().putBoolean("card_show_seller_phone",it).apply();onActivityLog("settings","أقساطي الشخصية • ${if(it)"إظهار" else "إخفاء"} هاتف البائع على الكارت")}
     SettingSwitch("إظهار موعد الاستحقاق على الكارت",showDueOnCard){showDueOnCard=it;personalPrefs.edit().putBoolean("card_show_due",it).apply();onActivityLog("settings","أقساطي الشخصية • ${if(it)"إظهار" else "إخفاء"} موعد الاستحقاق على الكارت")}
     SettingSwitch("إظهار المبلغ المتبقي على الكارت",showRemainingOnCard){showRemainingOnCard=it;personalPrefs.edit().putBoolean("card_show_remaining",it).apply();onActivityLog("settings","أقساطي الشخصية • ${if(it)"إظهار" else "إخفاء"} المبلغ المتبقي على الكارت")}
    }
    "backup"->{
     Text("النسخ الاحتياطي يشمل البائعين والمنتجات والأقساط وسجل الدفعات الشخصية فقط.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
     OutlinedButton(onClick={personalExportLauncher.launch("aqsati-personal-backup.json")},modifier=Modifier.fillMaxWidth()){Icon(Icons.Rounded.CloudDownload,null);Spacer(Modifier.width(6.dp));Text("تصدير نسخة أقساطي الشخصية")}
     OutlinedButton(onClick={personalImportLauncher.launch(arrayOf("application/json","text/*"))},modifier=Modifier.fillMaxWidth()){Icon(Icons.Rounded.Restore,null);Spacer(Modifier.width(6.dp));Text("استعادة نسخة أقساطي الشخصية")}
    }
    "history"->{
     if(payments.isEmpty())Text("لا توجد عمليات سداد مسجلة حتى الآن.")
     payments.sortedByDescending{it.paidAt}.take(30).forEach{payment->
      val row=installments.firstOrNull{it.id==payment.installmentId};val purchase=purchases.firstOrNull{it.id==row?.purchaseId};val sellerName=sellers.firstOrNull{it.id==purchase?.sellerId}?.name.orEmpty()
      Card(shape = MaterialTheme.shapes.medium){Column(Modifier.padding(10.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
       Text(pMoney(payment.amountPiasters),fontWeight=FontWeight.Bold)
       Text("${sellerName} • ${purchase?.productName.orEmpty()}",style=MaterialTheme.typography.bodySmall)
       Text("${pDate(payment.paidAt)} • القسط رقم ${(installments.filter{it.purchaseId==purchase?.id}.sortedBy{it.dueAt}.indexOfFirst{it.id==row?.id}+1).coerceAtLeast(1)}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
      }}
     }
    }
   }
  }},
  confirmButton={TextButton(onClick={showPersonalSettings=false;settingsSection=null}){Text("إغلاق")}}
 )
 if(pendingPersonalRestore!=null)AlertDialog(
  onDismissRequest={pendingPersonalRestore=null},
  title={Text("استعادة بيانات أقساطي الشخصية")},
  text={Text("سيتم استبدال بيانات البائعين والمنتجات والأقساط والدفعات الشخصية فقط. بيانات النشاط التجاري لن تتأثر. يفضل تصدير نسخة حالية قبل المتابعة.")},
  confirmButton={TextButton(onClick={
   val json=pendingPersonalRestore?:return@TextButton;pendingPersonalRestore=null
   scope.launch{runCatching{
    withContext(Dispatchers.IO){PersonalBackupManager(dao).restoreJson(json)}
    val currentPurchases=withContext(Dispatchers.IO){dao.backupPurchases()}
    val currentRows=withContext(Dispatchers.IO){dao.backupInstallments()}
    currentPurchases.forEach{purchase->currentRows.filter{it.purchaseId==purchase.id&&it.paidPiasters<it.amountPiasters}.forEach{row->PersonalReminderScheduler.schedule(context,purchase.id,row.id,row.dueAt,purchase.reminderDaysBefore,purchase.reminderHour,purchase.reminderMinute)}}
    refreshPersonalInbox()
   }.onSuccess{msg="تمت استعادة النسخة الشخصية بنجاح وإعادة جدولة التذكيرات."}.onFailure{msg="فشلت استعادة النسخة الشخصية: ${it.message}"}}
  }){Text("استعادة واستبدال")}},
  dismissButton={TextButton(onClick={pendingPersonalRestore=null}){Text("إلغاء")}}
 )
 if(showPersonalNotifications) AlertDialog(
  onDismissRequest={showPersonalNotifications=false;selectingPersonalNotifications=false;selectedPersonalNotificationIds=emptySet()},
  title={Text("إشعارات أقساطي الشخصية")},
  text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
   if(personalInbox.isNotEmpty()){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
     TextButton(onClick={NotificationInbox.markAllRead(context,"personal");refreshPersonalInbox()},enabled=personalInbox.any{!it.isRead}){Text("تحديد الكل كمقروء")}
     TextButton(onClick={confirmDeletePersonalAll=true}){Text("حذف الكل",color=MaterialTheme.colorScheme.error)}
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
     TextButton(onClick={selectingPersonalNotifications=!selectingPersonalNotifications;selectedPersonalNotificationIds=emptySet()}){
      Text(if(selectingPersonalNotifications)"إلغاء التحديد" else "تحديد")
     }
     if(selectingPersonalNotifications){
      TextButton(onClick={val ids=personalInbox.map{it.id}.toSet();selectedPersonalNotificationIds=if(selectedPersonalNotificationIds.containsAll(ids))emptySet() else ids}){Text("تحديد الكل")}
      TextButton(enabled=selectedPersonalNotificationIds.isNotEmpty(),onClick={confirmDeletePersonalSelected=true}){Text("حذف المحدد (${selectedPersonalNotificationIds.size})",color=MaterialTheme.colorScheme.error)}
     }
    }
   }
   if(personalInbox.isEmpty())Text("لا توجد إشعارات شخصية حتى الآن.")
   personalInbox.sortedByDescending{it.receivedAt}.forEach{item->
    val time=SimpleDateFormat("yyyy/MM/dd • h:mm a",Locale("ar","EG")).format(Date(item.receivedAt))
    val kind=when{item.id.contains("overdue",true)->"تأخير قسط";item.id.contains("partial",true)->"سداد جزئي";else->"تذكير قسط"}
    Card(modifier=Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Color(0xFFE5E7EB)),shape=MaterialTheme.shapes.medium,border=if(!item.isRead)androidx.compose.foundation.BorderStroke(1.5.dp,Color(0xFF22B85A)) else null){
     Column(Modifier.fillMaxWidth().clickable{NotificationInbox.markRead(context,"personal",item.id);refreshPersonalInbox()}.padding(11.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
      Row(verticalAlignment=Alignment.CenterVertically){
       if(selectingPersonalNotifications)Checkbox(checked=item.id in selectedPersonalNotificationIds,onCheckedChange={checked->selectedPersonalNotificationIds=if(checked)selectedPersonalNotificationIds+item.id else selectedPersonalNotificationIds-item.id})
       else if(!item.isRead)Surface(shape=RoundedCornerShape(50),color=Color(0xFF2EAD63),modifier=Modifier.size(8.dp)){}
       Column(Modifier.weight(1f).padding(start=7.dp)){
        Text(item.title,fontWeight=FontWeight.Bold)
        Text(kind,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.SemiBold)
       }
       Text(time,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
       IconButton(onClick={pendingPersonalNotificationDeleteId=item.id}){Icon(Icons.Rounded.DeleteOutline,null,tint=MaterialTheme.colorScheme.error)}
      }
      Text(item.message,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
      Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
       Text(if(item.isRead)"مقروء" else "غير مقروء",modifier=Modifier.weight(1f),style=MaterialTheme.typography.labelSmall,color=if(item.isRead)MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF2EAD63),fontWeight=FontWeight.Bold)
       val target=item.personalPurchaseId?.let{id->purchases.firstOrNull{it.id==id}}
       if(target!=null)TextButton(onClick={
        NotificationInbox.markRead(context,"personal",item.id);refreshPersonalInbox()
        sid=target.sellerId;pid=target.id;focusInstallmentId=item.installmentId
        showPersonalNotifications=false;selectingPersonalNotifications=false;selectedPersonalNotificationIds=emptySet()
       }){Text("التفاصيل")}
      }
     }
    }
   }
  }},
  confirmButton={TextButton(onClick={showPersonalNotifications=false;selectingPersonalNotifications=false;selectedPersonalNotificationIds=emptySet()}){Text("إغلاق")}}
 )
 if(pendingPersonalNotificationDeleteId!=null)AlertDialog(
  onDismissRequest={pendingPersonalNotificationDeleteId=null},
  title={Text("تأكيد حذف الإشعار")},
  text={Text("هل أنت متأكد أنك تريد حذف هذا الإشعار؟")},
  confirmButton={TextButton(onClick={
   val id=pendingPersonalNotificationDeleteId
   if(id!=null)NotificationInbox.delete(context,"personal",id)
   pendingPersonalNotificationDeleteId=null
   if(id!=null)selectedPersonalNotificationIds=selectedPersonalNotificationIds-id
   refreshPersonalInbox()
  }){Text("تأكيد الحذف",color=MaterialTheme.colorScheme.error)}},
  dismissButton={TextButton(onClick={pendingPersonalNotificationDeleteId=null}){Text("إلغاء")}}
 )
 if(confirmDeletePersonalAll)AlertDialog(
  onDismissRequest={confirmDeletePersonalAll=false},
  title={Text("حذف كل الإشعارات الشخصية؟")},
  text={Text("سيتم حذف إشعارات أقساطي الشخصية فقط، ولن تتأثر إشعارات النشاط التجاري.")},
  confirmButton={TextButton(onClick={NotificationInbox.deleteAll(context,"personal");refreshPersonalInbox();selectedPersonalNotificationIds=emptySet();selectingPersonalNotifications=false;confirmDeletePersonalAll=false}){Text("تأكيد الحذف",color=MaterialTheme.colorScheme.error)}},
  dismissButton={TextButton(onClick={confirmDeletePersonalAll=false}){Text("إلغاء")}}
 )
 if(confirmDeletePersonalSelected)AlertDialog(
  onDismissRequest={confirmDeletePersonalSelected=false},
  title={Text("حذف الإشعارات المحددة؟")},
  text={Text("سيتم حذف ${selectedPersonalNotificationIds.size} إشعار من أقساطي الشخصية فقط.")},
  confirmButton={TextButton(onClick={NotificationInbox.deleteMany(context,"personal",selectedPersonalNotificationIds);refreshPersonalInbox();selectedPersonalNotificationIds=emptySet();selectingPersonalNotifications=false;confirmDeletePersonalSelected=false}){Text("تأكيد الحذف",color=MaterialTheme.colorScheme.error)}},
  dismissButton={TextButton(onClick={confirmDeletePersonalSelected=false}){Text("إلغاء")}}
 )

 if(msg.isNotBlank())AlertDialog(onDismissRequest={msg=""},title={Text("أقساطي الشخصية")},text={Text(msg)},confirmButton={TextButton(onClick={msg=""}){Text("حسنًا")}})
}
@Composable private fun SettingSwitch(label:String,checked:Boolean,onChange:(Boolean)->Unit){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontWeight=FontWeight.Medium);Switch(checked=checked,onCheckedChange=onChange)}}
@Composable private fun PersonalPaymentProgress(paid:Long,total:Long,overdueCount:Int,paidInstallmentCount:Int,totalInstallmentCount:Int,modifier:Modifier=Modifier){
 val safeTotal=total.coerceAtLeast(0L)
 val safePaid=paid.coerceIn(0L,safeTotal)
 val progress=if(safeTotal==0L)0f else safePaid.toFloat()/safeTotal.toFloat()
 val remaining=(safeTotal-safePaid).coerceAtLeast(0L)
 val status=when{remaining==0L&&safeTotal>0L->"تم السداد بالكامل";overdueCount>0->"يوجد أقساط متأخرة";safePaid>0L->"تم السداد جزئيًا";else->"لم يبدأ السداد"}
 val statusColor=when{remaining==0L&&safeTotal>0L->Color(0xFF247A45);overdueCount>0->Color(0xFFB3261E);safePaid>0L->Color(0xFF9A6A00);else->MaterialTheme.colorScheme.primary}
 Card(modifier.fillMaxWidth(),shape = MaterialTheme.shapes.medium,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer.copy(alpha=.62f))){
  Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
   Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
    Surface(shape = MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surface.copy(alpha=.85f)){Icon(Icons.Rounded.Payments,null,Modifier.padding(9.dp),tint=MaterialTheme.colorScheme.primary)}
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
     Text("حالة السداد",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
     Text(status,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleSmall,color=statusColor)
    }
    Text("${(progress*100).toInt()}٪",fontWeight=FontWeight.ExtraBold,style=MaterialTheme.typography.titleMedium,color=statusColor)
   }
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
    Text("تم دفع ${pMoney(safePaid)} من أصل ${pMoney(safeTotal)}",modifier=Modifier.weight(1.2f),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.bodySmall)
    Text("$paidInstallmentCount من أصل $totalInstallmentCount قسط",modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
   }
   LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth(),color=statusColor,trackColor=MaterialTheme.colorScheme.surface.copy(alpha=.75f))
   Row(verticalAlignment=Alignment.CenterVertically){
    Text("المتبقي ${pMoney(remaining)}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.weight(1f))
    if(overdueCount>0)Text("$overdueCount متأخر",style=MaterialTheme.typography.labelSmall,color=Color(0xFFB3261E),fontWeight=FontWeight.Bold)
   }
  }
 }
}
@Composable private fun PCard(label:String,value:String,modifier:Modifier=Modifier.fillMaxWidth()){Card(modifier.animateContentSize(),shape = MaterialTheme.shapes.medium){Column(Modifier.padding(9.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleSmall)}}}
@Composable private fun PValue(label:String,value:String,modifier:Modifier){Column(modifier.padding(6.dp)){Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.SemiBold)}}
@Composable private fun PEmpty(){Card{Column(Modifier.fillMaxWidth().padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Rounded.Storefront,null);Text("لا يوجد بائعون حتى الآن",fontWeight=FontWeight.Bold);Text("أضف اسم البائع ثم المنتجات التي اشتريتها منه.",style=MaterialTheme.typography.bodySmall)}}}
@Composable private fun PSellerDialog(close:()->Unit,save:(String,String?,String?,String?,String?)->Unit){
 var name by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")};var address by remember{mutableStateOf("")};var notes by remember{mutableStateOf("")};var photo by remember{mutableStateOf<String?>(null)}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){photo=it?.toString()}
 AlertDialog(onDismissRequest=close,title={Text("إضافة بائع")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){OutlinedTextField(name,{name=it},label={Text("اسم البائع *")});OutlinedTextField(phone,{phone=it},label={Text("رقم الهاتف (اختياري)")});OutlinedTextField(address,{address=it},label={Text("العنوان (اختياري)")});OutlinedTextField(notes,{notes=it},label={Text("ملاحظات (اختياري)")});OutlinedButton(onClick={picker.launch("image/*")}){Icon(Icons.Rounded.AddPhotoAlternate,null);Text(if(photo==null)"إضافة صورة اختيارية" else "تم اختيار الصورة")}}},confirmButton={TextButton(enabled=name.isNotBlank(),onClick={save(name,phone.ifBlank{null},address.ifBlank{null},notes.ifBlank{null},photo)}){Text("إضافة")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}
@Composable private fun PProductDialog(close:()->Unit,defaultCount:Int,defaultDays:Int,defaultHour:Int,defaultMinute:Int,save:(String,String,String,String,Long,String,String,String)->Unit){
 var name by remember{mutableStateOf("")}
 var total by remember{mutableStateOf("")}
 var down by remember{mutableStateOf("0")}
 var count by remember{mutableStateOf(defaultCount.toString())}
 var due by remember{mutableLongStateOf(Calendar.getInstance().apply{add(Calendar.MONTH,1)}.timeInMillis)}
 var reminderAt by remember{mutableLongStateOf(Calendar.getInstance().apply{
  timeInMillis=due
  add(Calendar.DAY_OF_YEAR,-defaultDays.coerceIn(0,30))
  set(Calendar.HOUR_OF_DAY,defaultHour.coerceIn(0,23))
  set(Calendar.MINUTE,defaultMinute.coerceIn(0,59))
  set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)
 }.timeInMillis)}
 var reminderEnabled by remember{mutableStateOf(true)}
 val dueEnd=Calendar.getInstance().apply{timeInMillis=due;set(Calendar.HOUR_OF_DAY,23);set(Calendar.MINUTE,59);set(Calendar.SECOND,59);set(Calendar.MILLISECOND,999)}.timeInMillis
 val validReminder=!reminderEnabled||(reminderAt<dueEnd&&reminderAt>System.currentTimeMillis())
 val t=pParse(total);val d=pParse(down);val n=count.toIntOrNull()
 AlertDialog(onDismissRequest=close,title={Text("إضافة منتج بالتقسيط")},text={
  Column(Modifier.heightIn(max=550.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
   OutlinedTextField(name,{name=it},label={Text("اسم المنتج *")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(total,{total=it},label={Text("السعر الإجمالي بالتقسيط *")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
   OutlinedTextField(down,{down=it},label={Text("المقدم")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth())
   OutlinedTextField(count,{count=it},label={Text("عدد الأقساط")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth())
   AqsatiDatePickerButton("تاريخ أول قسط",due,Modifier.fillMaxWidth()){due=it}
   Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=reminderEnabled,onCheckedChange={reminderEnabled=it});Text("تفعيل موعد التذكير (اختياري)",fontWeight=FontWeight.SemiBold)}
   if(reminderEnabled){
    AqsatiDateTimePickerButton("موعد التذكير",reminderAt,Modifier.fillMaxWidth()){reminderAt=it}
    AqsatiReminderCountdown(reminderAt,"")
    if(!validReminder)Text("اختر موعدًا مستقبليًا قبل نهاية يوم الاستحقاق.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
   }
   if(t!=null&&d!=null&&n!=null&&n>0&&d<=t)Text("المتبقي: ${pMoney(t-d)} • القسط التقريبي: ${pMoney((t-d)/n)}",color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall)
  }
 },confirmButton={TextButton(enabled=name.isNotBlank()&&validReminder,onClick={
  val selected=Calendar.getInstance().apply{timeInMillis=reminderAt}
  save(name,total,down,count,due,if(reminderEnabled)pDaysBetween(due,reminderAt).toString() else "disabled",selected.get(Calendar.HOUR_OF_DAY).toString(),selected.get(Calendar.MINUTE).toString())
 }){Text("حفظ وإنشاء الأقساط")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}
@Composable private fun PPaymentDialog(remaining:Long,close:()->Unit,save:(Long,String?)->Unit){
 var amount by remember{mutableStateOf((remaining/100.0).toString())};var note by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest=close,title={Text("تسجيل سداد")},text={Column(verticalArrangement=Arrangement.spacedBy(7.dp)){Text("المتبقي: ${pMoney(remaining)}");OutlinedTextField(amount,{amount=it},label={Text("المبلغ المدفوع بالجنيه")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal));OutlinedTextField(note,{note=it},label={Text("ملاحظة (اختياري)")})}},confirmButton={TextButton(onClick={pParse(amount)?.takeIf{it>0&&it<=remaining}?.let{save(it,note.ifBlank{null})}}){Text("تأكيد السداد")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}

@Composable private fun PNameEditDialog(title:String,initial:String,close:()->Unit,save:(String)->Unit){
 var value by remember(initial){mutableStateOf(initial)}
 AlertDialog(onDismissRequest=close,title={Text(title)},text={OutlinedTextField(value,{value=it},label={Text("الاسم الجديد")},singleLine=true)},confirmButton={TextButton(enabled=value.isNotBlank(),onClick={save(value)}){Text("حفظ")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}

@Composable private fun PPurchaseEditDialog(initial:PersonalPurchaseEntity,sellers:List<PersonalSellerEntity>,close:()->Unit,save:(String,Long,Long,Long,Int,Long,Int,Int,Int)->Unit){
 var name by remember(initial.id){mutableStateOf(initial.productName)}
 var sellerId by remember(initial.id){mutableLongStateOf(initial.sellerId)}
 var total by remember(initial.id){mutableStateOf(String.format(Locale.US,"%.2f",initial.totalPiasters/100.0))}
 var down by remember(initial.id){mutableStateOf(String.format(Locale.US,"%.2f",initial.downPaymentPiasters/100.0))}
 var count by remember(initial.id){mutableStateOf(initial.installmentCount.toString())}
 var due by remember(initial.id){mutableLongStateOf(initial.firstDueAt)}
 var reminderAt by remember(initial.id){mutableLongStateOf(Calendar.getInstance().apply{
  timeInMillis=initial.firstDueAt
  add(Calendar.DAY_OF_YEAR,-initial.reminderDaysBefore.coerceIn(0,30))
  set(Calendar.HOUR_OF_DAY,initial.reminderHour)
  set(Calendar.MINUTE,initial.reminderMinute)
  set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)
 }.timeInMillis)}
 var sellerMenu by remember{mutableStateOf(false)}
 val totalValue=pParse(total);val downValue=pParse(down);val countValue=count.toIntOrNull()
 val validReminder=reminderAt<due&&(reminderAt>System.currentTimeMillis()||due<=System.currentTimeMillis())
 AlertDialog(onDismissRequest=close,title={Text("تعديل اتفاق الشراء بالكامل")},text={
  Column(Modifier.fillMaxWidth().heightIn(max=570.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)){
   Text("بيانات المنتج",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
   OutlinedTextField(name,{name=it},label={Text("اسم المنتج *")},modifier=Modifier.fillMaxWidth(),singleLine=true)
   Box{
    OutlinedButton(onClick={sellerMenu=true},modifier=Modifier.fillMaxWidth()){Text(sellers.firstOrNull{it.id==sellerId}?.name?:"اختر البائع")}
    DropdownMenu(expanded=sellerMenu,onDismissRequest={sellerMenu=false}){sellers.forEach{seller->DropdownMenuItem(text={Text(seller.name)},onClick={sellerId=seller.id;sellerMenu=false})}}
   }
   Text("تفاصيل المبلغ",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
   OutlinedTextField(total,{total=it},label={Text("السعر الإجمالي بالجنيه *")},modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
   OutlinedTextField(down,{down=it},label={Text("المقدم بالجنيه")},modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true)
   OutlinedTextField(count,{count=it},label={Text("عدد الأقساط *")},modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
   if(totalValue!=null&&downValue!=null&&countValue!=null&&countValue>0&&downValue<=totalValue){
    val remaining=(totalValue-downValue).coerceAtLeast(0L)
    Text("المتبقي للأقساط: ${pMoney(remaining)} • متوسط القسط: ${pMoney(remaining/countValue)}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.SemiBold)
   }
   Text("جدول السداد",fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
   AqsatiDatePickerButton("أول قسط",due,Modifier.fillMaxWidth()){due=it}
   AqsatiDateTimePickerButton("موعد التذكير",reminderAt,Modifier.fillMaxWidth()){reminderAt=it}
   if(!validReminder)Text("اختر موعد تذكير مستقبلياً وقبل موعد الاستحقاق.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
   Text("سيتم الحفاظ على كل الدفعات المسجلة، وإعادة توزيع المتبقي على الجدول الجديد. لا يمكن جعل الإجمالي الجديد أقل من المبالغ المدفوعة بالفعل.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
 },confirmButton={TextButton(enabled=name.isNotBlank()&&sellers.any{it.id==sellerId}&&totalValue!=null&&totalValue>0&&downValue!=null&&countValue!=null&&countValue in 1..120&&downValue<=totalValue&&validReminder,onClick={
  if(totalValue!=null&&downValue!=null&&countValue!=null){
   val selected=Calendar.getInstance().apply{timeInMillis=reminderAt}
   save(name.trim(),sellerId,totalValue,downValue,countValue,due,pDaysBetween(due,reminderAt),selected.get(Calendar.HOUR_OF_DAY),selected.get(Calendar.MINUTE))
  }
 }){Text("حفظ الاتفاق وإعادة جدولة الأقساط")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}
@Composable private fun PSellerEditDialog(initial:PersonalSellerEntity,close:()->Unit,save:(String,String,String,String)->Unit){
 var name by remember(initial.id){mutableStateOf(initial.name)}
 var phone by remember(initial.id){mutableStateOf(initial.phone.orEmpty())}
 var address by remember(initial.id){mutableStateOf(initial.address.orEmpty())}
 var notes by remember(initial.id){mutableStateOf(initial.notes.orEmpty())}
 AlertDialog(onDismissRequest=close,title={Text("تعديل بيانات البائع")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){OutlinedTextField(name,{name=it},label={Text("اسم البائع")});OutlinedTextField(phone,{phone=it},label={Text("رقم الهاتف")});OutlinedTextField(address,{address=it},label={Text("العنوان")});OutlinedTextField(notes,{notes=it},label={Text("ملاحظات")})}},confirmButton={TextButton(enabled=name.isNotBlank(),onClick={save(name,phone,address,notes)}){Text("حفظ")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}
@Composable private fun PInstallmentEditDialog(initial:PersonalInstallmentEntity,initialReminderAt:Long,initialOverdueAt:Long,close:()->Unit,save:(Long,Long,Long,Long)->Unit){
 var amount by remember(initial.id){mutableStateOf(String.format(Locale.US,"%.2f",initial.amountPiasters/100.0))}
 var due by remember(initial.id){mutableLongStateOf(initial.dueAt)}
 var reminderAt by remember(initial.id){mutableLongStateOf(initialReminderAt)}
 var overdueAt by remember(initial.id){mutableLongStateOf(initialOverdueAt)}
 val validReminder=reminderAt<due&&reminderAt>System.currentTimeMillis()
 val validOverdue=overdueAt>=due+java.util.concurrent.TimeUnit.DAYS.toMillis(1)&&overdueAt>System.currentTimeMillis()
 AlertDialog(onDismissRequest=close,title={Text("تعديل القسط")},text={
  Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
   OutlinedTextField(amount,{amount=it},label={Text("قيمة القسط بالجنيه")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
   AqsatiDatePickerButton("موعد الاستحقاق",due,Modifier.fillMaxWidth()){due=it}
   AqsatiDateTimePickerButton("موعد تذكير القسط",reminderAt,Modifier.fillMaxWidth()){reminderAt=it}
   AqsatiReminderCountdown(reminderAt, "personal_due_sent_${initial.id}")
   AqsatiDateTimePickerButton("موعد إشعار التأخير",overdueAt,Modifier.fillMaxWidth()){overdueAt=it}
   AqsatiReminderCountdown(overdueAt, "personal_overdue_sent_${initial.id}")
   if(!validReminder)Text("يجب أن يكون التذكير قبل موعد الاستحقاق.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
   if(!validOverdue)Text("يجب أن يكون إشعار التأخير بعد الاستحقاق بيوم على الأقل وفي موعد لم يمر.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
   Text("الإعداد الافتراضي لإشعار التأخير بعد يومين من الاستحقاق. ويمكن ضبط كل موعد لهذا القسط بشكل مستقل.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
 },confirmButton={TextButton(enabled=validReminder&&validOverdue,onClick={pParse(amount)?.takeIf{it>0}?.let{save(it,due,reminderAt,overdueAt)}}){Text("حفظ")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}
@Composable private fun PPersonalPaymentEditDialog(initial:PersonalPaymentEntity,close:()->Unit,save:(Long,Long,String?)->Unit){
 val ctx=LocalContext.current
 var amount by remember(initial.id){mutableStateOf(String.format(Locale.US,"%.2f",initial.amountPiasters/100.0))}
 var paidAt by remember(initial.id){mutableLongStateOf(initial.paidAt)}
 var note by remember(initial.id){mutableStateOf(initial.note.orEmpty())}
 AlertDialog(onDismissRequest=close,title={Text("تعديل الدفعة الشخصية")},text={Column(verticalArrangement=Arrangement.spacedBy(7.dp)){OutlinedTextField(amount,{amount=it},label={Text("المبلغ بالجنيه")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal));AqsatiDatePickerButton("تاريخ الدفعة",paidAt,Modifier.fillMaxWidth()){paidAt=it};OutlinedTextField(note,{note=it},label={Text("ملاحظة")})}},confirmButton={TextButton(onClick={pParse(amount)?.takeIf{it>0}?.let{save(it,paidAt,note.ifBlank{null})}}){Text("حفظ")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}
