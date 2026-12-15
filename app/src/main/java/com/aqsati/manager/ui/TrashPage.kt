package com.aqsati.manager.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aqsati.manager.data.*
import kotlinx.coroutines.launch
import com.aqsati.manager.notifications.PersonalReminderScheduler
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TrashPage(logs:List<ActivityLogEntity>,dao:AqsatiDao,personalDao:PersonalInstallmentsDao,modifier:Modifier=Modifier){
 val scope=rememberCoroutineScope()
 val context=LocalContext.current
 val records=remember(logs){TrashManager.records(logs).sortedByDescending{it.log.createdAt}}
 var personal by remember{mutableStateOf(false)}
 var pending by remember{mutableStateOf<TrashManager.Record?>(null)}
 var message by remember{mutableStateOf("")}
 val visible=records.filter{it.personal==personal}
 Column(modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Text("سلة المحذوفات",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.ExtraBold)
  Text("استعادة فردية مع الحفاظ على البيانات الحالية وتحديث الحسابات المرتبطة.",color=MaterialTheme.colorScheme.onSurfaceVariant)
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
   FilterChip(selected=!personal,onClick={personal=false},label={Text("النشاط التجاري")})
   FilterChip(selected=personal,onClick={personal=true},label={Text("أقساطي الشخصية")})
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
   Text(if(personal)"المحذوفات الشخصية" else "المحذوفات التجارية",fontWeight=FontWeight.Bold)
   Text(visible.size.toString()+" عنصر",color=MaterialTheme.colorScheme.primary)
  }
  if(visible.isEmpty()){
   Card(Modifier.fillMaxWidth(),shape = MaterialTheme.shapes.medium){
    Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
     Icon(Icons.Rounded.DeleteSweep,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(38.dp))
     Text("السلة فارغة",fontWeight=FontWeight.Bold)
     Text("العناصر المحذوفة بعد تفعيل الأرشفة ستظهر هنا.",color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
   }
  }else LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp)){
   items(visible,key={it.log.id}){item->
    Card(Modifier.fillMaxWidth(),shape = MaterialTheme.shapes.medium){
     Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
      Row(verticalAlignment=Alignment.CenterVertically){
       Icon(Icons.Rounded.DeleteSweep,null,tint=MaterialTheme.colorScheme.primary)
       Spacer(Modifier.width(9.dp))
       Column(Modifier.weight(1f)){
        Text(item.log.title,fontWeight=FontWeight.Bold)
        Text("النوع: "+when(item.type){"customer"->"عميل";"contract"->"منتج / عملية";"installment"->"قسط";"payment"->"دفعة";"expense"->"مصروف";"cash"->"حركة صندوق";"seller"->"بائع شخصي";"purchase"->"منتج شخصي";else->"عنصر"},style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
        Text(SimpleDateFormat("yyyy/MM/dd • hh:mm a",Locale.getDefault()).format(Date(item.log.createdAt)),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        TrashManager.details(item).forEach { detail -> Text(detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
       }
       Surface(color=MaterialTheme.colorScheme.secondaryContainer,shape = MaterialTheme.shapes.medium){Text(if(item.personal)"شخصي" else "تجاري",Modifier.padding(horizontal=10.dp,vertical=5.dp),style=MaterialTheme.typography.labelSmall)}
      }
      Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
       Button(onClick={scope.launch{runCatching{
        if(item.personal) {
         TrashManager.restorePersonal(personalDao,item)
         // Re-register reminders for every unpaid installment restored with this item.
         val restoredPurchases = personalDao.backupPurchases()
         val restoredInstallments = personalDao.backupInstallments()
         restoredPurchases.forEach { purchase ->
          restoredInstallments.filter { it.purchaseId == purchase.id && it.paidPiasters < it.amountPiasters }
           .forEach { row -> PersonalReminderScheduler.schedule(context, purchase.id, row.id, row.dueAt, purchase.reminderDaysBefore, purchase.reminderHour, purchase.reminderMinute) }
         }
        } else TrashManager.restoreCommercial(dao,item)
        if(item.personal){dao.deleteActivityLog(item.log.id);dao.addActivityLog(ActivityLogEntity(category="trash_restore",title="استعادة "+item.log.title,details="تمت استعادة العنصر الشخصي وتحديث حساباته وإعادة جدولة تذكيراته."))}
        message="تمت الاستعادة وتحديث الحسابات المرتبطة."
       }.onFailure{message="تعذرت الاستعادة: "+(it.message?: "خطأ غير معروف")}}},modifier=Modifier.weight(1f)){
        Icon(Icons.Rounded.Restore,null);Spacer(Modifier.width(5.dp));Text("استعادة")
       }
       OutlinedButton(onClick={pending=item},modifier=Modifier.weight(1f)){
        Icon(Icons.Rounded.DeleteForever,null);Spacer(Modifier.width(5.dp));Text("حذف نهائي")
       }
      }
     }
    }
   }
  }
  if(message.isNotBlank())Text(message,color=MaterialTheme.colorScheme.primary)
 }
 pending?.let{item->
  AlertDialog(onDismissRequest={pending=null},title={Text("حذف نهائي؟")},text={Text("سيتم حذف «"+item.log.title+"» من السلة نهائيًا ولن يمكن استعادته.")},
   confirmButton={TextButton(onClick={scope.launch{dao.deleteActivityLog(item.log.id);dao.addActivityLog(ActivityLogEntity(category="trash_permanent_delete",title="حذف نهائي: "+item.log.title,details="تم حذف العنصر من سلة المحذوفات نهائيًا."));pending=null;message="تم الحذف النهائي."}}){Text("حذف نهائي",color=MaterialTheme.colorScheme.error)}},
   dismissButton={TextButton(onClick={pending=null}){Text("إلغاء")}})
 }
}
