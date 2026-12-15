package com.aqsati.manager.data
import org.json.JSONArray
import org.json.JSONObject

object TrashManager {
 const val COMMERCIAL="trash_commercial"
 const val PERSONAL="trash_personal"
 data class Record(val log:ActivityLogEntity,val type:String,val entityId:Long,val personal:Boolean)
 suspend fun archiveCommercial(dao:AqsatiDao,type:String,id:Long,title:String,snapshot:String){
  dao.addActivityLog(ActivityLogEntity(category=COMMERCIAL,title=title,details=JSONObject().put("type",type).put("id",id).put("snapshot",snapshot).toString()))
 }
 suspend fun archivePersonal(dao:AqsatiDao,type:String,id:Long,title:String,snapshot:String){
  dao.addActivityLog(ActivityLogEntity(category=PERSONAL,title=title,details=JSONObject().put("type",type).put("id",id).put("snapshot",snapshot).toString()))
 }
 fun records(logs:List<ActivityLogEntity>)=logs.filter{it.category==COMMERCIAL||it.category==PERSONAL}.mapNotNull{
  runCatching{val o=JSONObject(it.details);Record(it,o.getString("type"),o.getLong("id"),it.category==PERSONAL)}.getOrNull()
 }
 suspend fun restoreCommercial(dao:AqsatiDao,r:Record){
  val old=JSONObject(JSONObject(r.log.details).getString("snapshot"));val now=JSONObject(BackupManager(dao).exportJson());val id=r.entityId
  val oc=old.getJSONArray("customers");val ok=old.getJSONArray("contracts");val oi=old.getJSONArray("installments");val op=old.getJSONArray("payments");val oe=old.getJSONArray("expenses");val ox=old.getJSONArray("cashEntries")
  val nc=now.getJSONArray("customers");val nk=now.getJSONArray("contracts");val ni=now.getJSONArray("installments");val np=now.getJSONArray("payments")
  fun addAncestors(contractId:Long){
   val c=ok.one{it.getLong("id")==contractId}!!
   val contractAlreadyPresent=nk.one{it.getLong("id")==contractId}!=null
   add(nc,oc){it.getLong("id")==c.getLong("customerId")}
   add(nk,ok){it.getLong("id")==contractId}
   if(!contractAlreadyPresent){
    val rows=oi.many{it.getLong("contractId")==contractId}
    val ids=rows.map{it.getLong("id")}.toSet()
    add(ni,oi){it.getLong("contractId")==contractId}
    add(np,op){it.getLong("installmentId") in ids}
    add(now.getJSONArray("expenses"),oe){it.optLong("contractId",-1)==contractId}
    add(now.getJSONArray("cashEntries"),ox){it.optLong("contractId",-1)==contractId}
   }
  }
  when(r.type){
   "customer"->{
    add(nc,oc){it.getLong("id")==id}
    val ids=ok.many{it.getLong("customerId")==id}.map{it.getLong("id")}.toSet()
    add(nk,ok){it.getLong("customerId")==id}
    val rows=oi.many{it.getLong("contractId") in ids};val iids=rows.map{it.getLong("id")}.toSet()
    add(ni,oi){it.getLong("contractId") in ids};add(np,op){it.getLong("installmentId") in iids}
    add(now.getJSONArray("expenses"),oe){it.optLong("customerId",-1)==id||it.optLong("contractId",-1) in ids}
    add(now.getJSONArray("cashEntries"),ox){it.optLong("customerId",-1)==id||it.optLong("contractId",-1) in ids}
   }
   "contract"->{
    addAncestors(id);val rows=oi.many{it.getLong("contractId")==id};val ids=rows.map{it.getLong("id")}.toSet()
    add(ni,oi){it.getLong("contractId")==id};add(np,op){it.getLong("installmentId") in ids}
    add(now.getJSONArray("expenses"),oe){it.optLong("contractId",-1)==id};add(now.getJSONArray("cashEntries"),ox){it.optLong("contractId",-1)==id}
   }
   "installment"->{
    val row=oi.one{it.getLong("id")==id}!!;val parentExisted=nk.one{it.getLong("id")==row.getLong("contractId")}!=null;addAncestors(row.getLong("contractId"))
    val existed=ni.one{it.getLong("id")==id}!=null;add(ni,oi){it.getLong("id")==id};add(np,op){it.getLong("installmentId")==id}
    if(parentExisted&&!existed){val c=nk.one{it.getLong("id")==row.getLong("contractId")}!!;c.put("totalInstallmentPiasters",c.getLong("totalInstallmentPiasters")+row.getLong("amountPiasters"));c.put("installmentCount",c.getInt("installmentCount")+1)}
   }
   "payment"->{
    val pay=op.one{it.getLong("id")==id}!!;val row=oi.one{it.getLong("id")==pay.getLong("installmentId")}!!
    val contractExisted=nk.one{it.getLong("id")==row.getLong("contractId")}!=null
    val installmentExisted=ni.one{it.getLong("id")==row.getLong("id")}!=null
    addAncestors(row.getLong("contractId"));add(ni,oi){it.getLong("id")==row.getLong("id")}
    if(contractExisted&&!installmentExisted){val c=nk.one{it.getLong("id")==row.getLong("contractId")}!!;c.put("totalInstallmentPiasters",c.getLong("totalInstallmentPiasters")+row.getLong("amountPiasters"));c.put("installmentCount",c.getInt("installmentCount")+1)}
    add(np,op){it.getLong("id")==id}
    val target=ni.one{it.getLong("id")==row.getLong("id")}!!;val paid=np.many{it.getLong("installmentId")==row.getLong("id")}.sumOf{it.getLong("amountPiasters")}
    target.put("paidPiasters",paid);target.put("status",status(paid,target.getLong("amountPiasters")))
   }
   "expense"->{
    val item=oe.one{it.getLong("id")==id}!!
    val cid=item.lng("contractId");val customerId=item.lng("customerId")
    if(cid!=null)addAncestors(cid) else if(customerId!=null)add(nc,oc){it.getLong("id")==customerId}
    add(now.getJSONArray("expenses"),oe){it.getLong("id")==id}
   }
   "cash"->{
    val item=ox.one{it.getLong("id")==id}!!
    val cid=item.lng("contractId");val customerId=item.lng("customerId")
    if(cid!=null)addAncestors(cid) else if(customerId!=null)add(nc,oc){it.getLong("id")==customerId}
    add(now.getJSONArray("cashEntries"),ox){it.getLong("id")==id}
   }
   else->error("نوع العنصر غير مدعوم للاستعادة.")
  }
  if(r.type=="installment"||r.type=="payment"){
   val iid=if(r.type=="installment")id else op.one{it.getLong("id")==id}!!.getLong("installmentId")
   val row=ni.one{it.getLong("id")==iid}!!;val paid=np.many{it.getLong("installmentId")==iid}.sumOf{it.getLong("amountPiasters")}
   row.put("paidPiasters",paid);row.put("status",status(paid,row.getLong("amountPiasters")))
   val c=nk.one{it.getLong("id")==row.getLong("contractId")}!!
   val rows=ni.many{it.getLong("contractId")==c.getLong("id")&&it.optString("status")!="CANCELLED"}
   c.put("status",if(rows.isNotEmpty()&&rows.all{it.getLong("paidPiasters")>=it.getLong("amountPiasters")})"COMPLETED" else "ACTIVE")
  }
  BackupManager(dao).restoreJson(now.toString())
  dao.deleteActivityLog(r.log.id);dao.addActivityLog(ActivityLogEntity(category="trash_restore",title="استعادة "+r.log.title,details="تم دمج العنصر مع البيانات الحالية وتحديث الحسابات."))
 }
 suspend fun restorePersonal(dao:PersonalInstallmentsDao,r:Record){
  val old=JSONObject(JSONObject(r.log.details).getString("snapshot"));val now=JSONObject(PersonalBackupManager(dao).exportJson());val id=r.entityId
  val os=old.getJSONArray("sellers");val op=old.getJSONArray("purchases");val oi=old.getJSONArray("installments");val oy=old.getJSONArray("payments")
  val ns=now.getJSONArray("sellers");val np=now.getJSONArray("purchases");val ni=now.getJSONArray("installments");val ny=now.getJSONArray("payments")
  fun parent(p:JSONObject){
   val purchaseAlreadyPresent=np.one{it.getLong("id")==p.getLong("id")}!=null
   add(ns,os){it.getLong("id")==p.getLong("sellerId")}
   add(np,op){it.getLong("id")==p.getLong("id")}
   if(!purchaseAlreadyPresent){
    val rows=oi.many{it.getLong("purchaseId")==p.getLong("id")}
    val ids=rows.map{it.getLong("id")}.toSet()
    add(ni,oi){it.getLong("purchaseId")==p.getLong("id")}
    add(ny,oy){it.getLong("installmentId") in ids}
   }
  }
  when(r.type){
   "seller"->{add(ns,os){it.getLong("id")==id};val ids=op.many{it.getLong("sellerId")==id}.map{it.getLong("id")}.toSet();add(np,op){it.getLong("sellerId")==id};val iids=oi.many{it.getLong("purchaseId") in ids}.map{it.getLong("id")}.toSet();add(ni,oi){it.getLong("purchaseId") in ids};add(ny,oy){it.getLong("installmentId") in iids}}
   "purchase"->{val p=op.one{it.getLong("id")==id}!!;parent(p);val ids=oi.many{it.getLong("purchaseId")==id}.map{it.getLong("id")}.toSet();add(ni,oi){it.getLong("purchaseId")==id};add(ny,oy){it.getLong("installmentId") in ids}}
   "installment"->{val row=oi.one{it.getLong("id")==id}!!;val p=op.one{it.getLong("id")==row.getLong("purchaseId")}!!;val parentExisted=np.one{it.getLong("id")==p.getLong("id")}!=null;parent(p);val exists=ni.one{it.getLong("id")==id}!=null;add(ni,oi){it.getLong("id")==id};add(ny,oy){it.getLong("installmentId")==id};if(parentExisted&&!exists){val x=np.one{it.getLong("id")==p.getLong("id")}!!;x.put("totalPiasters",x.getLong("totalPiasters")+row.getLong("amountPiasters"));x.put("installmentCount",x.getInt("installmentCount")+1)}}
   "payment"->{val pay=oy.one{it.getLong("id")==id}!!;val row=oi.one{it.getLong("id")==pay.getLong("installmentId")}!!;val p=op.one{it.getLong("id")==row.getLong("purchaseId")}!!;val purchaseExisted=np.one{it.getLong("id")==p.getLong("id")}!=null;val installmentExisted=ni.one{it.getLong("id")==row.getLong("id")}!=null;parent(p);add(ni,oi){it.getLong("id")==row.getLong("id")};if(purchaseExisted&&!installmentExisted){val x=np.one{it.getLong("id")==p.getLong("id")}!!;x.put("totalPiasters",x.getLong("totalPiasters")+row.getLong("amountPiasters"));x.put("installmentCount",x.getInt("installmentCount")+1)};add(ny,oy){it.getLong("id")==id};val x=ni.one{it.getLong("id")==row.getLong("id")}!!;val paid=ny.many{it.getLong("installmentId")==row.getLong("id")}.sumOf{it.getLong("amountPiasters")};x.put("paidPiasters",paid);x.put("status",status(paid,x.getLong("amountPiasters")))}
   else->error("نوع العنصر الشخصي غير مدعوم للاستعادة.")
  }
  if(r.type=="installment"||r.type=="payment"){
   val iid=if(r.type=="installment")id else oy.one{it.getLong("id")==id}!!.getLong("installmentId")
   val row=ni.one{it.getLong("id")==iid}!!;val paid=ny.many{it.getLong("installmentId")==iid}.sumOf{it.getLong("amountPiasters")};row.put("paidPiasters",paid);row.put("status",status(paid,row.getLong("amountPiasters")))
   val p=np.one{it.getLong("id")==row.getLong("purchaseId")}!!;val rows=ni.many{it.getLong("purchaseId")==p.getLong("id")};p.put("status",if(rows.isNotEmpty()&&rows.all{it.getLong("paidPiasters")>=it.getLong("amountPiasters")})"COMPLETED" else "ACTIVE")
  }
  PersonalBackupManager(dao).restoreJson(now.toString())
 }
 private fun status(paid:Long,total:Long)=if(paid>=total)"PAID" else if(paid>0)"PARTIAL" else "UPCOMING"
 private inline fun JSONArray.many(test:(JSONObject)->Boolean):(List<JSONObject>)=(0 until length()).map{getJSONObject(it)}.filter(test)
 private inline fun JSONArray.one(test:(JSONObject)->Boolean):JSONObject?=(0 until length()).map{getJSONObject(it)}.firstOrNull(test)
 private inline fun add(target:JSONArray,source:JSONArray,test:(JSONObject)->Boolean){val ids=(0 until target.length()).map{target.getJSONObject(it).optLong("id")}.toSet();source.many(test).forEach{if(it.optLong("id") !in ids)target.put(JSONObject(it.toString()))}}
}
