package com.aqsati.manager.ui

import android.content.Intent
import android.app.DatePickerDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.aqsati.manager.data.CustomerEntity
import com.aqsati.manager.ui.AqsatiViewModel
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale

@Composable
fun CustomerManagementPage(vm: AqsatiViewModel) {
    val customers by vm.customers.collectAsState()
    var search by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var detailsId by remember { mutableStateOf<Long?>(null) }
    var addProductFor by remember { mutableStateOf<CustomerEntity?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CustomerEntity?>(null) }
    var deleting by remember { mutableStateOf<CustomerEntity?>(null) }
    var message by remember { mutableStateOf("") }
    var newestFirst by remember { mutableStateOf(true) }

    val filtered = remember(customers, search, newestFirst) {
        val q = search.trim().lowercase(Locale.ROOT)
        customers.filter { customer ->
            q.isBlank() || listOfNotNull(customer.fullName, customer.phone, customer.address, customer.nationalId)
                .any { it.lowercase(Locale.ROOT).contains(q) }
        }.let { list -> if (newestFirst) list.sortedByDescending { it.createdAt } else list.sortedBy { it.fullName.lowercase(Locale.ROOT) } }
    }
    val selected = customers.firstOrNull { it.id == selectedId }
    val detailsCustomer = customers.firstOrNull { it.id == detailsId }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (selected == null && detailsCustomer == null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("إدارة العملاء", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${customers.size} عميل مسجل", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = { editing = null; showForm = true }) {
                    Icon(Icons.Rounded.PersonAdd, null)
                    Spacer(Modifier.width(6.dp))
                    Text("إضافة عميل")
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = search, onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("ابحث بالاسم أو الهاتف أو العنوان أو الرقم القومي") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (search.isNotEmpty()) IconButton(onClick = { search = "" }) { Icon(Icons.Rounded.Close, "مسح البحث") } },
                singleLine = true, shape = RoundedCornerShape(16.dp)
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { newestFirst = !newestFirst }) {
                    Icon(Icons.Rounded.Sort, null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (newestFirst) "الأحدث أولاً" else "الترتيب الأبجدي")
                }
            }
            if (message.isNotBlank()) {
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
            }
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (search.isBlank()) Icons.Rounded.PeopleOutline else Icons.Rounded.SearchOff, null,
                            Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(if (search.isBlank()) "لا يوجد عملاء حتى الآن" else "لا توجد نتائج مطابقة", fontWeight = FontWeight.Bold)
                        Text(if (search.isBlank()) "أضف أول عميل لتبدأ في تسجيل تعاملاته." else "جرّب البحث باسم أو رقم هاتف مختلف.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (search.isBlank()) Button(onClick = { editing = null; showForm = true }) { Text("إضافة أول عميل") }
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(filtered, key = { it.id }) { customer ->
                        CustomerListCard(customer = customer, onClick = { selectedId = customer.id }, onDetailsClick = { detailsId = customer.id })
                    }
                }
            }
        } else if (selected != null) {
            CustomerProductsPanel(customer = selected, vm = vm, onBack = { selectedId = null },
                onShowDetails = { detailsId = selected.id }, onAddProduct = { addProductFor = selected })
        } else if (detailsCustomer != null) {
            CustomerDetailPanel(customer = detailsCustomer, vm = vm, onBack = { detailsId = null },
                onEdit = { editing = detailsCustomer; showForm = true }, onDelete = { deleting = detailsCustomer })
        }
    }

    addProductFor?.let { customer ->
        AddCustomerProductDialog(customer.fullName, onDismiss = { addProductFor = null }) { name, cash, percent, down, count, weekly, cost, firstDue ->
            vm.addContract(customer.id, name, cash, percent, down, count, firstDue,
                if (weekly) "WEEKLY" else "MONTHLY", cost)
            addProductFor = null
        }
    }

    if (showForm) {
        CustomerFormDialog(
            initial = editing,
            onDismiss = { showForm = false; editing = null },
            onSave = { name, phone, address, nationalId, notes, photo ->
                val current = editing
                if (current == null) {
                    vm.addCustomer(name, phone, address, nationalId, notes, photo) { result ->
                        result.onSuccess { showForm = false; message = ""; editing = null }
                            .onFailure { message = "تعذر حفظ العميل: ${it.message ?: "خطأ غير معروف"}" }
                    }
                } else {
                    vm.updateCustomer(current.copy(
                        fullName = name, phone = phone.ifBlank { null }, address = address.ifBlank { null },
                        nationalId = nationalId.ifBlank { null }, notes = notes.ifBlank { null }, photoUri = photo
                    )) { result ->
                        result.onSuccess { showForm = false; message = ""; editing = null }
                            .onFailure { message = "تعذر تحديث بيانات العميل: ${it.message ?: "خطأ غير معروف"}" }
                    }
                }
            }
        )
    }

    deleting?.let { customer ->
        val contracts by vm.observeCustomerContracts(customer.id).collectAsState(initial = emptyList())
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف العميل") },
            text = {
                Text(if (contracts.isEmpty())
                    "هل تريد حذف العميل «${customer.fullName}»؟ لا يمكن التراجع عن هذا الإجراء."
                else "لا يمكن حذف «${customer.fullName}» لأنه مرتبط بـ ${contracts.size} عملية تقسيط. احتفظ بسجل العميل حتى لا تضيع البيانات المالية.")
            },
            confirmButton = {
                if (contracts.isEmpty()) Button(onClick = {
                    vm.deleteCustomer(customer.id) { deleted ->
                        if (deleted) { selectedId = null; message = "" }
                        else message = "لم يتم الحذف؛ قد يكون للعميل عمليات مرتبطة."
                        deleting = null
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("حذف نهائي") }
                else TextButton(onClick = { deleting = null }) { Text("فهمت") }
            },
            dismissButton = { if (contracts.isEmpty()) TextButton(onClick = { deleting = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun CustomerListCard(customer: CustomerEntity, onClick: () -> Unit, onDetailsClick: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            CustomerAvatar(customer.photoUri, customer.fullName)
            Spacer(Modifier.width(12.dp))
            Text(customer.fullName, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onDetailsClick) { Text("عرض التفاصيل") }
            Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


@Composable
private fun CustomerProductsPanel(customer: CustomerEntity, vm: AqsatiViewModel, onBack: () -> Unit, onShowDetails: () -> Unit, onAddProduct: () -> Unit) {
    val contracts by vm.observeCustomerContracts(customer.id).collectAsState(initial = emptyList())
    val payments by vm.payments.collectAsState()
    var expandedId by remember { mutableStateOf<Long?>(null) }
    var paying by remember { mutableStateOf<com.aqsati.manager.data.InstallmentEntity?>(null) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowForward, "رجوع") }
            Text(customer.fullName, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = onShowDetails) { Text("عرض التفاصيل") }
        }
        Button(onClick = onAddProduct, modifier = Modifier.fillMaxWidth()) { Text("إضافة منتج لهذا العميل") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (contracts.isEmpty()) item { Text("لا توجد منتجات مسجلة لهذا العميل. أضف أول منتج لبدء التقسيط.") }
            items(contracts, key = { it.id }) { contract ->
                val schedule by vm.observeContractInstallments(contract.id).collectAsState(initial = emptyList())
                val paidCount = schedule.count { it.paidPiasters >= it.amountPiasters }
                val paidTotal = schedule.sumOf { it.paidPiasters }
                val remaining = (contract.totalInstallmentPiasters - contract.downPaymentPiasters - paidTotal).coerceAtLeast(0)
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(contract.productName, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            TextButton(onClick = { expandedId = if (expandedId == contract.id) null else contract.id }) {
                                Text(if (expandedId == contract.id) "إخفاء" else "تفاصيل الأقساط")
                            }
                        }
                        Text("إجمالي التقسيط: " + moneyText(contract.totalInstallmentPiasters))
                        Text("المتبقي: " + moneyText(remaining) + " • المدفوع: " + moneyText(contract.downPaymentPiasters + paidTotal))
                        Text("تم دفع " + paidCount + " من " + schedule.size + " قسط")
                        LinearProgressIndicator(progress = { if (schedule.isEmpty()) 1f else paidCount.toFloat() / schedule.size }, modifier = Modifier.fillMaxWidth())
                        if (expandedId == contract.id) {
                            HorizontalDivider()
                            Text("سعر الكاش: " + moneyText(contract.cashPricePiasters))
                            Text("نسبة الزيادة: " + contract.increasePercent + "%")
                            Text("المقدم: " + moneyText(contract.downPaymentPiasters))
                            Text(if (contract.scheduleType == "WEEKLY") "نظام السداد: أسبوعي" else "نظام السداد: شهري")
                            schedule.forEachIndexed { index, installment ->
                                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("القسط " + (index + 1) + ": " + moneyText(installment.amountPiasters), fontWeight = FontWeight.SemiBold)
                                            Text("موعده: " + SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(installment.dueAt)))
                                            Text("المدفوع: " + moneyText(installment.paidPiasters) + " • المتبقي: " + moneyText(installment.amountPiasters - installment.paidPiasters))
                                        }
                                        if (installment.paidPiasters < installment.amountPiasters) OutlinedButton(onClick = { paying = installment }) { Text("تحصيل") }
                                    }
                                    payments.filter { it.installmentId == installment.id }.forEach { payment ->
                                        Text("دفعة " + moneyText(payment.amountPiasters) + " — " + SimpleDateFormat("yyyy/MM/dd • hh:mm a", Locale.getDefault()).format(Date(payment.paidAt)),
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                if (index < schedule.lastIndex) HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
    paying?.let { installment ->
        var amount by remember(installment.id) { mutableStateOf(String.format(Locale.US, "%.2f", (installment.amountPiasters - installment.paidPiasters) / 100.0)) }
        AlertDialog(onDismissRequest = { paying = null }, title = { Text("تسجيل تحصيل") },
            text = { OutlinedTextField(amount, { amount = it }, label = { Text("المبلغ بالجنيه") }, singleLine = true) },
            confirmButton = { Button(onClick = { vm.recordPayment(installment.id, parseMoneyLocal(amount)); paying = null },
                enabled = parseMoneyLocal(amount) in 1..(installment.amountPiasters - installment.paidPiasters)) { Text("تأكيد التحصيل") } },
            dismissButton = { TextButton(onClick = { paying = null }) { Text("إلغاء") } })
    }
}

@Composable
private fun AddCustomerProductDialog(customerName: String, onDismiss: () -> Unit, onSave: (String, Long, Double, Long, Int, Boolean, Long?, Long) -> Unit) {
    var product by remember { mutableStateOf("") }
    var cash by remember { mutableStateOf("") }
    var percent by remember { mutableStateOf("0") }
    var down by remember { mutableStateOf("0") }
    var cost by remember { mutableStateOf("") }
    var count by remember { mutableStateOf("6") }
    var weekly by remember { mutableStateOf(false) }
    var firstDue by remember { mutableLongStateOf(System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000) }
    val context = LocalContext.current
    val cashValue = parseMoneyLocal(cash)
    val percentValue = percent.toDoubleOrNull() ?: 0.0
    val total = (cashValue * (1.0 + percentValue / 100.0)).toLong()
    val downValue = parseMoneyLocal(down)
    val countValue = count.toIntOrNull() ?: 0
    val remaining = (total - downValue).coerceAtLeast(0)
    val valid = product.isNotBlank() && cashValue > 0 && percentValue >= 0 && downValue in 0..total && countValue > 0
    AlertDialog(onDismissRequest = onDismiss, title = { Text("إضافة منتج للعميل") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("العميل: " + customerName, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(product, { product = it }, modifier = Modifier.fillMaxWidth(), label = { Text("اسم المنتج *") }, singleLine = true)
                OutlinedTextField(cash, { cash = it }, modifier = Modifier.fillMaxWidth(), label = { Text("سعر الكاش بالجنيه *") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(percent, { percent = it }, modifier = Modifier.fillMaxWidth(), label = { Text("نسبة الزيادة %") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(down, { down = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المقدم بالجنيه") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(cost, { cost = it }, modifier = Modifier.fillMaxWidth(), label = { Text("تكلفة الشراء الأصلية (اختياري)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(count, { count = it }, modifier = Modifier.fillMaxWidth(), label = { Text("عدد الأقساط") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(weekly, { weekly = it }); Text("سداد أسبوعي (غير ذلك شهري)") }
                OutlinedButton(onClick = {
                    val cal = Calendar.getInstance().apply { timeInMillis = firstDue }
                    DatePickerDialog(context, { _, year, month, day ->
                        firstDue = Calendar.getInstance().apply { set(year, month, day, 9, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                }, modifier = Modifier.fillMaxWidth()) { Text("موعد أول قسط: " + SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(firstDue))) }
                HorizontalDivider()
                Text("إجمالي التقسيط: " + moneyText(total), fontWeight = FontWeight.Bold)
                Text("المقدم: " + moneyText(downValue))
                Text("المتبقي: " + moneyText(remaining))
                Text("القسط التقريبي: " + if (countValue > 0) moneyText(remaining / countValue) else "—")
            }
        },
        confirmButton = { Button(onClick = { onSave(product.trim(), cashValue, percentValue, downValue, countValue, weekly, if (cost.isBlank()) null else parseMoneyLocal(cost), firstDue) }, enabled = valid) { Text("حفظ المنتج وإنشاء الأقساط") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}

private fun parseMoneyLocal(value: String): Long = ((value.trim().replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).toLong()

@Composable
private fun CustomerDetailPanel(
    customer: CustomerEntity, vm: AqsatiViewModel, onBack: () -> Unit,
    onEdit: () -> Unit, onDelete: () -> Unit
) {
    val contracts by vm.observeCustomerContracts(customer.id).collectAsState(initial = emptyList())
    val context = LocalContext.current
    val totalValue = contracts.sumOf { it.totalInstallmentPiasters }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowForward, "رجوع") }
            Text("ملف العميل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, "تعديل بيانات العميل") }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, "حذف العميل", tint = MaterialTheme.colorScheme.error) }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(20.dp), tonalElevation = 1.dp) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomerAvatar(customer.photoUri, customer.fullName, 82)
                        Text(customer.fullName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("عميل منذ ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(customer.createdAt))}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!customer.phone.isNullOrBlank()) {
                                OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))) }) {
                                    Icon(Icons.Rounded.Call, null); Spacer(Modifier.width(5.dp)); Text("اتصال")
                                }
                                OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${customer.phone}"))) }) {
                                    Icon(Icons.Rounded.Sms, null); Spacer(Modifier.width(5.dp)); Text("رسالة")
                                }
                            }
                        }
                    }
                }
            }
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("البيانات الشخصية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        CustomerInfoRow(Icons.Rounded.Phone, "رقم الهاتف", customer.phone)
                        CustomerInfoRow(Icons.Rounded.LocationOn, "العنوان", customer.address)
                        CustomerInfoRow(Icons.Rounded.Badge, "الرقم القومي", customer.nationalId)
                        CustomerInfoRow(Icons.Rounded.Notes, "ملاحظات", customer.notes)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CustomerStatCard("عدد العمليات", contracts.size.toString(), Modifier.weight(1f))
                    CustomerStatCard("إجمالي قيمة العمليات", moneyText(totalValue), Modifier.weight(1f))
                }
            }
            item { Text("سجل عمليات التقسيط", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (contracts.isEmpty()) item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                        Text("لا توجد عمليات تقسيط لهذا العميل", fontWeight = FontWeight.SemiBold)
                        Text("سيظهر سجل تعاملاته هنا عند إنشاء أول عملية.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(contracts, key = { it.id }) { contract ->
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(contract.productName, fontWeight = FontWeight.Bold)
                        Text("قيمة العملية: ${moneyText(contract.totalInstallmentPiasters)}")
                        Text("المقدم: ${moneyText(contract.downPaymentPiasters)} • عدد الأقساط: ${contract.installmentCount}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (contract.status == "COMPLETED") "مكتملة" else "نشطة",
                            color = if (contract.status == "COMPLETED") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerInfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String?) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value?.takeIf { it.isNotBlank() } ?: "غير مسجل")
        }
    }
}

@Composable
private fun CustomerStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun CustomerAvatar(photoUri: String?, name: String, size: Int = 54) {
    val bitmap = remember(photoUri) {
        runCatching {
            val path = Uri.parse(photoUri ?: "").path
            if (path.isNullOrBlank()) null else BitmapFactory.decodeFile(path)
        }.getOrNull()
    }
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(size.dp)) {
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize())
        else Box(contentAlignment = Alignment.Center) {
            Text(name.trim().firstOrNull()?.toString() ?: "؟", style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CustomerFormDialog(
    initial: CustomerEntity?, onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String?) -> Unit
) {
    val context = LocalContext.current
    var name by remember(initial?.id) { mutableStateOf(initial?.fullName ?: "") }
    var phone by remember(initial?.id) { mutableStateOf(initial?.phone ?: "") }
    var address by remember(initial?.id) { mutableStateOf(initial?.address ?: "") }
    var nationalId by remember(initial?.id) { mutableStateOf(initial?.nationalId ?: "") }
    var notes by remember(initial?.id) { mutableStateOf(initial?.notes ?: "") }
    var photoUri by remember(initial?.id) { mutableStateOf(initial?.photoUri) }
    var validation by remember { mutableStateOf("") }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            val file = File(context.filesDir, "customer_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
                ?: error("تعذرت قراءة الصورة")
            photoUri = Uri.fromFile(file).toString()
        }.onFailure { validation = "تعذر حفظ الصورة المختارة." }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        if (bitmap != null) runCatching {
            val file = File(context.filesDir, "customer_camera_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            photoUri = Uri.fromFile(file).toString()
        }.onFailure { validation = "تعذر حفظ الصورة الملتقطة." }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "إضافة عميل جديد" else "تعديل بيانات العميل") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(name, { name = it; validation = "" }, label = { Text("الاسم بالكامل *") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, isError = name.isBlank())
                OutlinedTextField(phone, { phone = it }, label = { Text("رقم الهاتف") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                OutlinedTextField(address, { address = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(nationalId, { nationalId = it }, label = { Text("الرقم القومي") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(notes, { notes = it }, label = { Text("ملاحظات إضافية") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Text("صورة العميل (اختيارية)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { gallery.launch("image/*") }) { Icon(Icons.Rounded.PhotoLibrary, null); Spacer(Modifier.width(4.dp)); Text("المعرض") }
                    OutlinedButton(onClick = { camera.launch(null) }) { Icon(Icons.Rounded.PhotoCamera, null); Spacer(Modifier.width(4.dp)); Text("الكاميرا") }
                    if (photoUri != null) TextButton(onClick = { photoUri = null }) { Text("إزالة") }
                }
                if (validation.isNotBlank()) Text(validation, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Text("* الاسم فقط هو الحقل الإلزامي. باقي البيانات اختيارية ويمكن استكمالها لاحقاً.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) validation = "اكتب اسم العميل أولاً."
                else onSave(name.trim(), phone.trim(), address.trim(), nationalId.trim(), notes.trim(), photoUri)
            }, enabled = name.isNotBlank()) { Text(if (initial == null) "حفظ العميل" else "حفظ التعديلات") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

private fun moneyText(piasters: Long): String = "%,.2f ج.م".format(Locale.US, piasters / 100.0)
