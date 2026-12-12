package com.aqsati.manager.ui
import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aqsati.manager.data.*
import com.aqsati.manager.notifications.PersonalReminderScheduler
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
private fun pMoney(v:Long)=String.format(Locale("ar","EG"),"%,.2f ج.م",v/100.0)
private fun pParse(v:String):Long?=v.trim().replace(",","").toDoubleOrNull()?.takeIf{it>=0}?.let{(it*100).toLong()}
private fun pDate(v:Long)=SimpleDateFormat("yyyy/MM/dd",Locale.getDefault()).format(Date(v))
@Composable fun PersonalInstallmentsPage(dao:PersonalInstallmentsDao,modifier:Modifier=Modifier){
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 val sellers by dao.observeSellers().collectAsState(initial=emptyList());val purchases by dao.observePurchases().collectAsState(initial=emptyList())
 val installments by dao.observeInstallments().collectAsState(initial=emptyList());val payments by dao.observePayments().collectAsState(initial=emptyList())
 var sid by remember{mutableStateOf<Long?>(null)};var pid by remember{mutableStateOf<Long?>(null)};var addSeller by remember{mutableStateOf(false)}
 var addProduct by remember{mutableStateOf(false)};var sellerInfo by remember{mutableStateOf(false)};var monthInfo by remember{mutableStateOf(false)}
 var payId by remember{mutableStateOf<Long?>(null)};var search by remember{mutableStateOf("")};var msg by remember{mutableStateOf("")}
 val personalPrefs=remember(context){context.getSharedPreferences("aqsati_personal_settings",android.content.Context.MODE_PRIVATE)}
 var personalReminders by remember{mutableStateOf(personalPrefs.getBoolean("reminders_enabled",true))}
 var showPersonalSettings by remember{mutableStateOf(false)};var showPersonalNotifications by remember{mutableStateOf(false)}
 var pendingPersonalRestore by remember{mutableStateOf<String?>(null)}
 var seenPersonalIds by remember{mutableStateOf(personalPrefs.getStringSet("seen_installment_ids", emptySet())?.toSet().orEmpty())}
 val now=System.currentTimeMillis()
 val pendingPersonal=installments.filter{it.paidPiasters<it.amountPiasters}.sortedBy{it.dueAt}
 val actionablePersonal=pendingPersonal.filter{it.dueAt<=now}
 val personalUnread=actionablePersonal.count{it.id.toString() !in seenPersonalIds}
 fun openPersonalNotificationCenter(){
  val seen=(seenPersonalIds+actionablePersonal.map{it.id.toString()}).toSet()
  seenPersonalIds=seen;personalPrefs.edit().putStringSet("seen_installment_ids",seen).apply()
  showPersonalNotifications=true
 }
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
 fun saveSeller(n:String,ph:String?,ad:String?,notes:String?,photo:String?){scope.launch{runCatching{dao.addSeller(PersonalSellerEntity(name=n.trim(),phone=ph,address=ad,notes=notes,photoUri=photo))}.onSuccess{addSeller=false;msg="تمت إضافة البائع."}.onFailure{msg="تعذرت الإضافة: ${it.message}"}}}
 fun saveProduct(n:String,tv:String,dv:String,nv:String,first:Long,days:String,hour:String,minute:String){
  val t=pParse(tv);val d=pParse(dv);val count=nv.toIntOrNull();val lead=days.toIntOrNull()?:1;val h=hour.toIntOrNull()?:9;val m=minute.toIntOrNull()?:0
  if(n.isBlank()||t==null||t<=0||d==null||d>t||count==null||count !in 1..120||first<=0||lead !in 0..1||h !in 0..23||m !in 0..59){msg="راجع اسم المنتج والسعر والمقدم وعدد الأقساط والتاريخ وموعد الإشعار.";return}
  val rem=t-d;if(rem<count){msg="المتبقي لا يكفي لعدد الأقساط.";return}
  scope.launch{runCatching{
   val id=dao.addPurchase(PersonalPurchaseEntity(sellerId=sid?:error("البائع غير محدد"),productName=n.trim(),totalPiasters=t,downPaymentPiasters=d,installmentCount=count,firstDueAt=first,reminderDaysBefore=lead,reminderHour=h,reminderMinute=m))
   val cal=Calendar.getInstance().apply{timeInMillis=first};var extra=rem%count;val base=rem/count
   val rows=(0 until count).map{idx->if(idx>0)cal.add(Calendar.MONTH,1);PersonalInstallmentEntity(purchaseId=id,amountPiasters=base+(if(extra>0){extra--;1L}else 0L),dueAt=cal.timeInMillis)}
   dao.addInstallments(rows);rows.firstOrNull()?.let{PersonalReminderScheduler.schedule(context,id,it.id,it.dueAt,lead,h,m)}
  }.onSuccess{addProduct=false;msg="تم حفظ المنتج وإنشاء الأقساط وجدولة الإشعارات."}.onFailure{msg="تعذرت إضافة المنتج: ${it.message}"}}
 }
 Column(modifier.fillMaxSize().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  if(pid==null && sid==null) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
   Column(Modifier.weight(1f)) { Text("أقساطي الشخصية",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.ExtraBold); Text("مساحة مستقلة لمشترياتك الشخصية",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
   BadgedBox(badge={if(personalUnread>0) Badge { Text(personalUnread.toString()) }}) { IconButton(onClick={openPersonalNotificationCenter()}) { Icon(Icons.Rounded.Notifications,null) } }
   IconButton(onClick={showPersonalSettings=true}) { Icon(Icons.Rounded.Settings,null) }
  }
  when{
   product!=null->{
    Row(verticalAlignment=Alignment.CenterVertically){
     IconButton(onClick={pid=null}){Icon(Icons.Rounded.ArrowBack,null)}
     Column(Modifier.weight(1f)){Text(product.productName,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);Text(seller?.name.orEmpty(),style=MaterialTheme.typography.bodySmall)}
     BadgedBox(badge={if(personalUnread>0)Badge{Text(personalUnread.toString())}}){IconButton(onClick={openPersonalNotificationCenter()}){Icon(Icons.Rounded.Notifications,null)}}
     IconButton(onClick={showPersonalSettings=true}){Icon(Icons.Rounded.Settings,null)}
    }
    val paid=product.downPaymentPiasters+payments.filter{p->productRows.any{it.id==p.installmentId}}.sumOf{it.amountPiasters}
    LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp)){
     item{PCard("السعر الإجمالي",pMoney(product.totalPiasters))}
     item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){PCard("المقدم",pMoney(product.downPaymentPiasters),Modifier.weight(1f));PCard("المدفوع",pMoney(paid),Modifier.weight(1f))}}
     item{PCard("المتبقي",pMoney((product.totalPiasters-paid).coerceAtLeast(0)))}
     item{Text("جدول الأقساط",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)}
     items(productRows,key={it.id}){row->
      val left=row.amountPiasters-row.paidPiasters;val late=row.dueAt<System.currentTimeMillis()&&left>0
      val bg=when{left==0L->Color(0xFFE3F5E8);late->Color(0xFFFFE5E5);row.paidPiasters>0->Color(0xFFFFF2CC);else->MaterialTheme.colorScheme.surfaceVariant}
      Card(colors=CardDefaults.cardColors(containerColor=bg),shape=RoundedCornerShape(18.dp),border=androidx.compose.foundation.BorderStroke(1.dp,when{left==0L->Color(0xFF9DD9AC);late->Color(0xFFF2A0A0);row.paidPiasters>0->Color(0xFFE8C45D);else->MaterialTheme.colorScheme.outlineVariant})){Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
       Row(verticalAlignment=Alignment.CenterVertically){Text("القسط ${productRows.indexOf(row)+1}",fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));Surface(color=when{left==0L->Color(0xFFBFE8C9);late->Color(0xFFFFCACA);row.paidPiasters>0->Color(0xFFFFDF8A);else->MaterialTheme.colorScheme.surfaceVariant},shape=RoundedCornerShape(30.dp)){Text(when{left==0L->"مدفوع";late->"متأخر";row.paidPiasters>0->"مدفوع جزئيًا";row.dueAt<System.currentTimeMillis()+86400000L->"مستحق قريبًا";else->"قادم"},modifier=Modifier.padding(horizontal=10.dp,vertical=5.dp),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.labelMedium,color=Color(0xFF28332D))}}
       Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Rounded.CalendarMonth,null,tint=MaterialTheme.colorScheme.primary);Text("موعد الاستحقاق: ${pDate(row.dueAt)}",fontWeight=FontWeight.Medium)}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){PCard("قيمة القسط",pMoney(row.amountPiasters),Modifier.weight(1f));PCard("المتبقي",pMoney(left),Modifier.weight(1f))}
        if(row.paidPiasters>0)PCard("تم سداده",pMoney(row.paidPiasters))
       val paymentHistory=payments.filter{it.installmentId==row.id}.sortedByDescending{it.paidAt}
       if(paymentHistory.isNotEmpty()){
        HorizontalDivider()
        Text("سجل دفعات القسط",fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.labelMedium)
        paymentHistory.forEach{payment->
         Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface.copy(alpha=.8f)),shape=RoundedCornerShape(10.dp)){
          Column(Modifier.fillMaxWidth().padding(9.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
           Text(pMoney(payment.amountPiasters),fontWeight=FontWeight.Bold)
           Text("${pDate(payment.paidAt)} • ${SimpleDateFormat("hh:mm a",Locale.getDefault()).format(Date(payment.paidAt))}",style=MaterialTheme.typography.bodySmall)
           payment.note?.takeIf{it.isNotBlank()}?.let{Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
          }
         }
        }
       }
       if(left>0)Button(onClick={payId=row.id},modifier=Modifier.fillMaxWidth()){Text("تسجيل سداد")}
      }}
     }
    }
   }
   seller!=null->{
    Row(verticalAlignment=Alignment.CenterVertically){
     IconButton(onClick={sid=null}){Icon(Icons.Rounded.ArrowBack,null)}
     Column(Modifier.weight(1f)){Text(seller.name,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold);Text("مشترياتك من هذا البائع",style=MaterialTheme.typography.bodySmall)}
     BadgedBox(badge={if(personalUnread>0)Badge{Text(personalUnread.toString())}}){IconButton(onClick={openPersonalNotificationCenter()}){Icon(Icons.Rounded.Notifications,null)}}
     IconButton(onClick={showPersonalSettings=true}){Icon(Icons.Rounded.Settings,null)}
     IconButton(onClick={sellerInfo=true}){Icon(Icons.Rounded.Info,null)}
    }
    val monthly=sellerProducts.sumOf{p->monthRows.filter{it.purchaseId==p.id}.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)}}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){PCard("قسط الشهر",pMoney(monthly),Modifier.weight(1f));PCard("عدد المنتجات",sellerProducts.size.toString(),Modifier.weight(1f))}
    Button(onClick={addProduct=true},modifier=Modifier.fillMaxWidth()){Icon(Icons.Rounded.Add,null);Text("إضافة منتج")}
    LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp)){items(sellerProducts,key={it.id}){p->
     val rows=installments.filter{it.purchaseId==p.id};val pPaid=p.downPaymentPiasters+payments.filter{pay->rows.any{it.id==pay.installmentId}}.sumOf{it.amountPiasters};val left=(p.totalPiasters-pPaid).coerceAtLeast(0)
     val due=rows.filter{it.dueAt>=monthStart&&it.dueAt<monthEnd}.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)}
     Card(Modifier.fillMaxWidth().clickable{pid=p.id},shape=RoundedCornerShape(18.dp),border=androidx.compose.foundation.BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
      Row(verticalAlignment=Alignment.CenterVertically){Text(p.productName,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));TextButton(onClick={pid=p.id}){Text("تفاصيل المنتج")}}
      Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){PValue("الإجمالي",pMoney(p.totalPiasters),Modifier.weight(1f));PValue("المقدم",pMoney(p.downPaymentPiasters),Modifier.weight(1f))}
      Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){PValue("المدفوع",pMoney(pPaid),Modifier.weight(1f));PValue("المتبقي",pMoney(left),Modifier.weight(1f))}
      HorizontalDivider();Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){PValue("قيمة القسط",pMoney(rows.firstOrNull()?.amountPiasters?:0),Modifier.weight(1f));PValue("المستحق هذا الشهر",pMoney(due),Modifier.weight(1f))}
     }}
    }}
   }
   else->{
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){Icon(Icons.Rounded.ShoppingBag,null,tint=MaterialTheme.colorScheme.primary);Column{Text("إدارة مشترياتك الشخصية",fontWeight=FontWeight.Bold);Text("البائعون والمنتجات والأقساط في مكان واحد، بعيدًا عن نشاطك التجاري.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}}
    Card(Modifier.fillMaxWidth().clickable{monthInfo=true},colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer),shape=RoundedCornerShape(18.dp)){Column(Modifier.padding(16.dp)){Text("إجمالي أقساط جميع البائعين هذا الشهر",fontWeight=FontWeight.SemiBold);Text(pMoney(monthTotal),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.ExtraBold);Text("اضغط لعرض تفاصيل كل بائع ومنتجاته",style=MaterialTheme.typography.bodySmall)}}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){PCard("إجمالي المدفوع",pMoney(allPaid),Modifier.weight(1f));PCard("إجمالي المتبقي",pMoney(allRemain),Modifier.weight(1f))}
    OutlinedTextField(search,{search=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("ابحث عن بائع")},leadingIcon={Icon(Icons.Rounded.Search,null)})
    Button(onClick={addSeller=true},modifier=Modifier.fillMaxWidth()){Icon(Icons.Rounded.Add,null);Text("إضافة بائع")}
    LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp)){val filtered=sellers.filter{it.name.contains(search,true)||it.phone.orEmpty().contains(search,true)}
     if(filtered.isEmpty())item{PEmpty()}
     items(filtered,key={it.id}){s->
      val ps=purchases.filter{it.sellerId==s.id};val ids=ps.map{it.id}.toSet();val rows=installments.filter{it.purchaseId in ids}
      val paid=ps.sumOf{it.downPaymentPiasters}+payments.filter{pay->rows.any{it.id==pay.installmentId}}.sumOf{it.amountPiasters};val left=(ps.sumOf{it.totalPiasters}-paid).coerceAtLeast(0);val due=monthRows.filter{it.purchaseId in ids}.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)}
      Card(Modifier.fillMaxWidth().clickable{sid=s.id},shape=RoundedCornerShape(17.dp)){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
       Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Rounded.Storefront,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){Text(s.name,fontWeight=FontWeight.Bold);Text(s.phone?:"رقم الهاتف غير مسجل",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};TextButton(onClick={sid=s.id;sellerInfo=true}){Text("عرض التفاصيل")}}
       HorizontalDivider();Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){PValue("المنتجات",ps.size.toString(),Modifier.weight(1f));PValue("المتبقي",pMoney(left),Modifier.weight(1f));PValue("قسط الشهر",pMoney(due),Modifier.weight(1f))}
      }}
     }
    }
   }
  }
 }
 if(addSeller)PSellerDialog({addSeller=false},::saveSeller)
 if(addProduct)PProductDialog({addProduct=false},::saveProduct)
 if(sellerInfo&&seller!=null)AlertDialog(onDismissRequest={sellerInfo=false},title={Text("تفاصيل البائع")},text={Column(verticalArrangement=Arrangement.spacedBy(6.dp)){Text("الاسم: ${seller.name}");Text("الهاتف: ${seller.phone?:"غير مسجل"}");Text("العنوان: ${seller.address?:"غير مسجل"}");Text("ملاحظات: ${seller.notes?:"لا توجد"}")}},confirmButton={TextButton(onClick={sellerInfo=false}){Text("إغلاق")}})
 if(monthInfo)AlertDialog(onDismissRequest={monthInfo=false},title={Text("أقساط جميع البائعين هذا الشهر")},text={Column(Modifier.heightIn(max=430.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){sellers.forEach{s->val ids=purchases.filter{it.sellerId==s.id}.map{it.id}.toSet();val rows=monthRows.filter{it.purchaseId in ids && it.paidPiasters<it.amountPiasters};if(rows.isNotEmpty()){Text(s.name,fontWeight=FontWeight.Bold);rows.groupBy{it.purchaseId}.forEach{(id,rs)->Text("• ${purchases.firstOrNull{it.id==id}?.productName}: ${pMoney(rs.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)})}")};Text("إجمالي البائع: ${pMoney(rows.sumOf{(it.amountPiasters-it.paidPiasters).coerceAtLeast(0)})}",color=MaterialTheme.colorScheme.primary);HorizontalDivider()}}}},confirmButton={TextButton(onClick={monthInfo=false}){Text("إغلاق")}})
 if(payId!=null){val row=installments.firstOrNull{it.id==payId};if(row!=null)PPaymentDialog(row.amountPiasters-row.paidPiasters,{payId=null}){amount,note->
  val id=payId?:return@PPaymentDialog
  scope.launch{runCatching{dao.recordPersonalPayment(id,amount,note)}.onSuccess{val r=dao.getInstallment(id);val p=r?.let{dao.getPurchase(it.purchaseId)};if(p!=null){if(r!=null&&r.paidPiasters>=r.amountPiasters){val next=dao.nextUnpaidInstallment(p.id);if(next!=null)PersonalReminderScheduler.schedule(context,p.id,next.id,next.dueAt,p.reminderDaysBefore,p.reminderHour,p.reminderMinute)}};payId=null;msg="تم تسجيل السداد."}.onFailure{msg="تعذر تسجيل السداد: ${it.message}"}}
 }}
 if(showPersonalSettings) AlertDialog(
  onDismissRequest={showPersonalSettings=false},
  title={Text("إعدادات أقساطي الشخصية")},
  text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
   Text("هذه الإعدادات مستقلة عن إعدادات النشاط التجاري ونسخه الاحتياطية.")
   Row(verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f)){Text("تذكيرات الأقساط الشخصية",fontWeight=FontWeight.SemiBold);Text("تنبيهات قبل الاستحقاق وعند التأخر",style=MaterialTheme.typography.bodySmall)}
    Switch(checked=personalReminders,onCheckedChange={enabled->
     personalReminders=enabled;personalPrefs.edit().putBoolean("reminders_enabled",enabled).apply()
     if(enabled) purchases.forEach{purchase->installments.filter{it.purchaseId==purchase.id&&it.paidPiasters<it.amountPiasters}.minByOrNull{it.dueAt}?.let{row->PersonalReminderScheduler.schedule(context,purchase.id,row.id,row.dueAt,purchase.reminderDaysBefore,purchase.reminderHour,purchase.reminderMinute)}}
    })
   }
   HorizontalDivider()
   Text("النسخ الاحتياطي الشخصي",fontWeight=FontWeight.Bold)
   Text("يحفظ البائعين والمنتجات والأقساط وسجل السداد فقط، ولا يضم بيانات النشاط التجاري.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
   OutlinedButton(onClick={personalExportLauncher.launch("aqsati-personal-backup.json")},modifier=Modifier.fillMaxWidth()){
    Icon(Icons.Rounded.CloudDownload,null);Spacer(Modifier.width(6.dp));Text("تصدير نسخة أقساطي الشخصية")
   }
   OutlinedButton(onClick={personalImportLauncher.launch(arrayOf("application/json","text/*"))},modifier=Modifier.fillMaxWidth()){
    Icon(Icons.Rounded.Restore,null);Spacer(Modifier.width(6.dp));Text("استعادة نسخة أقساطي الشخصية")
   }
  }},
  confirmButton={TextButton(onClick={showPersonalSettings=false}){Text("تم")}}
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
    currentPurchases.forEach{purchase->currentRows.filter{it.purchaseId==purchase.id&&it.paidPiasters<it.amountPiasters}.minByOrNull{it.dueAt}?.let{row->PersonalReminderScheduler.schedule(context,purchase.id,row.id,row.dueAt,purchase.reminderDaysBefore,purchase.reminderHour,purchase.reminderMinute)}}
    seenPersonalIds=emptySet();personalPrefs.edit().remove("seen_installment_ids").apply()
   }.onSuccess{msg="تمت استعادة النسخة الشخصية بنجاح وإعادة جدولة التذكيرات."}.onFailure{msg="فشلت استعادة النسخة الشخصية: ${it.message}"}}
  }){Text("استعادة واستبدال")}},
  dismissButton={TextButton(onClick={pendingPersonalRestore=null}){Text("إلغاء")}}
 )
 if(showPersonalNotifications) AlertDialog(
  onDismissRequest={showPersonalNotifications=false},
  title={Text("إشعارات أقساطي الشخصية")},
  text={Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
   if(pendingPersonal.isEmpty()) Text("لا توجد أقساط مستحقة أو قادمة.")
   pendingPersonal.forEach{row->
    val purchase=purchases.firstOrNull{it.id==row.purchaseId};val sellerRow=sellers.firstOrNull{it.id==purchase?.sellerId}
    val late=row.dueAt<now
    Card(colors=CardDefaults.cardColors(containerColor=if(late)MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant)){
     Column(Modifier.padding(11.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
      Text(if(late)"قسط شخصي متأخر" else "تذكير قسط شخصي",fontWeight=FontWeight.Bold)
      Text("${sellerRow?.name.orEmpty()} • ${purchase?.productName.orEmpty()}")
      Text("الموعد: ${pDate(row.dueAt)} • المتبقي: ${pMoney((row.amountPiasters-row.paidPiasters).coerceAtLeast(0))}",style=MaterialTheme.typography.bodySmall)
     }
    }
   }
  }},
  confirmButton={TextButton(onClick={showPersonalNotifications=false}){Text("إغلاق")}}
 )
 if(msg.isNotBlank())AlertDialog(onDismissRequest={msg=""},title={Text("أقساطي الشخصية")},text={Text(msg)},confirmButton={TextButton(onClick={msg=""}){Text("حسنًا")}})
}
@Composable private fun PCard(label:String,value:String,modifier:Modifier=Modifier.fillMaxWidth()){Card(modifier,shape=RoundedCornerShape(15.dp)){Column(Modifier.padding(12.dp)){Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)}}}
@Composable private fun PValue(label:String,value:String,modifier:Modifier){Column(modifier.padding(6.dp)){Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.SemiBold)}}
@Composable private fun PEmpty(){Card{Column(Modifier.fillMaxWidth().padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Rounded.Storefront,null);Text("لا يوجد بائعون حتى الآن",fontWeight=FontWeight.Bold);Text("أضف اسم البائع ثم المنتجات التي اشتريتها منه.",style=MaterialTheme.typography.bodySmall)}}}
@Composable private fun PSellerDialog(close:()->Unit,save:(String,String?,String?,String?,String?)->Unit){
 var name by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")};var address by remember{mutableStateOf("")};var notes by remember{mutableStateOf("")};var photo by remember{mutableStateOf<String?>(null)}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){photo=it?.toString()}
 AlertDialog(onDismissRequest=close,title={Text("إضافة بائع")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){OutlinedTextField(name,{name=it},label={Text("اسم البائع *")});OutlinedTextField(phone,{phone=it},label={Text("رقم الهاتف (اختياري)")});OutlinedTextField(address,{address=it},label={Text("العنوان (اختياري)")});OutlinedTextField(notes,{notes=it},label={Text("ملاحظات (اختياري)")});OutlinedButton(onClick={picker.launch("image/*")}){Icon(Icons.Rounded.AddPhotoAlternate,null);Text(if(photo==null)"إضافة صورة اختيارية" else "تم اختيار الصورة")}}},confirmButton={TextButton(enabled=name.isNotBlank(),onClick={save(name,phone.ifBlank{null},address.ifBlank{null},notes.ifBlank{null},photo)}){Text("إضافة")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}
@Composable private fun PProductDialog(close:()->Unit,save:(String,String,String,String,Long,String,String,String)->Unit){
 val ctx=LocalContext.current;var name by remember{mutableStateOf("")};var total by remember{mutableStateOf("")};var down by remember{mutableStateOf("0")};var count by remember{mutableStateOf("12")}
 var due by remember{mutableLongStateOf(Calendar.getInstance().apply{add(Calendar.MONTH,1)}.timeInMillis)};var days by remember{mutableStateOf("1")};var hour by remember{mutableStateOf("9")};var minute by remember{mutableStateOf("0")}
 AlertDialog(onDismissRequest=close,title={Text("إضافة منتج بالتقسيط")},text={Column(Modifier.heightIn(max=550.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
  OutlinedTextField(name,{name=it},label={Text("اسم المنتج *")});OutlinedTextField(total,{total=it},label={Text("السعر الإجمالي بالتقسيط *")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal));OutlinedTextField(down,{down=it},label={Text("المقدم")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal));OutlinedTextField(count,{count=it},label={Text("عدد الأقساط")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
  OutlinedButton(onClick={val c=Calendar.getInstance().apply{timeInMillis=due};DatePickerDialog(ctx,{_,y,m,d->c.set(y,m,d);due=c.timeInMillis},c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show()},modifier=Modifier.fillMaxWidth()){Icon(Icons.Rounded.CalendarMonth,null);Text("تاريخ أول قسط: ${pDate(due)}")}
  Text("موعد الإشعار",fontWeight=FontWeight.SemiBold);Text("اختار قبل موعد القسط بيوم أو في نفس يوم الاستحقاق.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant);OutlinedTextField(days,{days=it},label={Text("0 = نفس اليوم، 1 = قبل الموعد بيوم")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number));Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){OutlinedTextField(hour,{hour=it},modifier=Modifier.weight(1f),label={Text("الساعة 0-23")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number));OutlinedTextField(minute,{minute=it},modifier=Modifier.weight(1f),label={Text("الدقيقة 0-59")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))}
  val t=pParse(total);val d=pParse(down);val n=count.toIntOrNull();if(t!=null&&d!=null&&n!=null&&n>0&&d<=t)Text("المتبقي: ${pMoney(t-d)} • القسط التقريبي: ${pMoney((t-d)/n)}",color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall)
 }},confirmButton={TextButton(onClick={save(name,total,down,count,due,days,hour,minute)}){Text("حفظ وإنشاء الأقساط")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}
@Composable private fun PPaymentDialog(remaining:Long,close:()->Unit,save:(Long,String?)->Unit){
 var amount by remember{mutableStateOf((remaining/100.0).toString())};var note by remember{mutableStateOf("")}
 AlertDialog(onDismissRequest=close,title={Text("تسجيل سداد")},text={Column(verticalArrangement=Arrangement.spacedBy(7.dp)){Text("المتبقي: ${pMoney(remaining)}");OutlinedTextField(amount,{amount=it},label={Text("المبلغ المدفوع بالجنيه")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal));OutlinedTextField(note,{note=it},label={Text("ملاحظة (اختياري)")})}},confirmButton={TextButton(onClick={pParse(amount)?.takeIf{it>0&&it<=remaining}?.let{save(it,note.ifBlank{null})}}){Text("تأكيد السداد")}},dismissButton={TextButton(onClick=close){Text("إلغاء")}})
}
