package com.aqsati.manager.ui

import com.aqsati.manager.FinancialPrivacy

import android.content.Intent
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aqsati.manager.data.CustomerEntity
import com.aqsati.manager.data.ContractEntity
import com.aqsati.manager.ui.AqsatiViewModel
import com.aqsati.manager.createAqsatiPdf
import com.aqsati.manager.shareAqsatiPdf
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale

@Composable
fun CustomerManagementPage(
    vm: AqsatiViewModel,
    modifier: Modifier = Modifier.fillMaxSize(),
    customerFilter: String? = null,
    openCustomerId: Long? = null,
    openContractId: Long? = null,
    openPaymentId: Long? = null,
    openInstallmentId: Long? = null
) {
    val context = LocalContext.current
    val sortPreferences = remember(context) {
        context.getSharedPreferences("aqsati_settings", android.content.Context.MODE_PRIVATE)
    }
    val customers by vm.customers.collectAsState()
    val contracts by vm.contracts.collectAsState()
    val installments by vm.installments.collectAsState()
    val payments by vm.payments.collectAsState()
    val expenses by vm.expenses.collectAsState()
    val cashEntries by vm.cashEntries.collectAsState()
    val now = System.currentTimeMillis()
    val gracePeriodDays = remember(context) { sortPreferences.getInt("commercial_grace_days", 2).coerceIn(0, 7) }
    val graceMillis = gracePeriodDays * 86_400_000L
    val filteredCustomerIds = remember(customers, contracts, installments, payments, customerFilter, gracePeriodDays, now) {
        when (customerFilter) {
            "overdue" -> {
                val overdueContractIds = installments.filter {
                    it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters && it.dueAt + graceMillis <= now
                }.map { it.contractId }.toSet()
                contracts.filter { it.id in overdueContractIds }.map { it.customerId }.toSet()
            }
            "regular" -> customers.filter { customer ->
                val ids = contracts.filter { it.customerId == customer.id }.map { it.id }.toSet()
                val rows = installments.filter { it.contractId in ids && it.status != "CANCELLED" }
                val lateOccurrences = rows.count { row ->
                    val lastPaidAt = payments.filter { it.installmentId == row.id }.maxOfOrNull { it.paidAt }
                    if (row.paidPiasters >= row.amountPiasters) lastPaidAt != null && lastPaidAt >= row.dueAt + graceMillis
                    else now >= row.dueAt + graceMillis
                }
                rows.isNotEmpty() && lateOccurrences < 2
            }.map { it.id }.toSet()
            else -> null
        }
    }
    var search by remember { mutableStateOf("") }
    var sortMode by remember(sortPreferences) {
        mutableIntStateOf(sortPreferences.getInt("customers_sort_mode", 0).coerceIn(0, 2))
    }
    var selectedId by remember(openCustomerId) { mutableStateOf(openCustomerId) }
    var detailsId by remember { mutableStateOf<Long?>(null) }
    var addProductFor by remember { mutableStateOf<CustomerEntity?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CustomerEntity?>(null) }
    var deleting by remember { mutableStateOf<CustomerEntity?>(null) }
    var message by remember { mutableStateOf("") }
    var selectingCustomers by remember { mutableStateOf(false) }
    var selectedCustomerIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBulkCustomerDelete by remember { mutableStateOf(false) }
    val filtered = remember(customers, search, sortMode, filteredCustomerIds) {
        val q = search.trim().lowercase(Locale.ROOT)
        customers.filter { customer ->
            (filteredCustomerIds == null || customer.id in filteredCustomerIds) &&
                (q.isBlank() || listOfNotNull(customer.fullName, customer.phone, customer.address, customer.nationalId)
                    .any { it.lowercase(Locale.ROOT).contains(q) })
        }.let { list ->
            when (sortMode) {
                1 -> list.sortedByDescending { it.createdAt }
                2 -> list.sortedBy { it.fullName.lowercase(Locale.ROOT) }
                else -> list.sortedBy { it.createdAt }
            }
        }
    }
    val selected = customers.firstOrNull { it.id == selectedId }
    val detailsCustomer = customers.firstOrNull { it.id == detailsId }

    BackHandler(enabled = addProductFor != null || selectedId != null || detailsId != null) {
        when {
            addProductFor != null -> addProductFor = null
            detailsId != null -> detailsId = null
            selectedId != null -> selectedId = null
        }
    }

    if (addProductFor != null) {
        val customer = addProductFor!!
        Box(modifier.fillMaxSize()) {
        AddCustomerProductScreen(customer, vm, onBack = { addProductFor = null }, onSaved = {
            addProductFor = null
            selectedId = customer.id
            message = "تمت إضافة العملية وإنشاء جدول الأقساط بنجاح."
        })
        }
    } else {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (selected == null && detailsCustomer == null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    AqsatiText(
                        when (customerFilter) {
                            "regular" -> "العملاء المنتظمون"
                            "overdue" -> "العملاء المتأخرون"
                            else -> "إدارة العملاء"
                        },
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
                    )
                    AqsatiText("${filtered.size} عميل", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Button(onClick = { editing = null; showForm = true }) {
                        Icon(Icons.Rounded.PersonAdd, null)
                        Spacer(Modifier.width(6.dp))
                        AqsatiText("إضافة عميل")
                    }
                    TextButton(onClick = { selectingCustomers = !selectingCustomers; selectedCustomerIds = emptySet() }) {
                        AqsatiText(if (selectingCustomers) "إلغاء التحديد" else "تحديد العملاء")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = search, onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { AqsatiText("ابحث بالاسم أو الهاتف أو العنوان أو الرقم القومي") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (search.isNotEmpty()) IconButton(onClick = { search = "" }) { Icon(Icons.Rounded.Close, "مسح البحث") } },
                singleLine = true, shape = MaterialTheme.shapes.medium
            )
            if (selectingCustomers) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val visible = filtered.map { it.id }.toSet()
                        selectedCustomerIds = if (selectedCustomerIds.containsAll(visible) && visible.isNotEmpty()) selectedCustomerIds - visible else selectedCustomerIds + visible
                    }, modifier = Modifier.weight(1f)) { AqsatiText("تحديد / إلغاء الظاهر") }
                    Button(onClick = { confirmBulkCustomerDelete = true }, enabled = selectedCustomerIds.isNotEmpty(),
                        modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                        AqsatiText("حذف المحدد (${selectedCustomerIds.size})")
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    sortMode = (sortMode + 1) % 3
                    sortPreferences.edit().putInt("customers_sort_mode", sortMode).apply()
                }) {
                    Icon(Icons.Rounded.Sort, null)
                    Spacer(Modifier.width(4.dp))
                    AqsatiText(when (sortMode) {
                        1 -> "الأحدث أولاً"
                        2 -> "الترتيب الأبجدي"
                        else -> "الأقدم أولاً • الأحدث في الأسفل"
                    })
                }
            }
            if (message.isNotBlank()) {
                AqsatiText(message, color = if (message.startsWith("تمت")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
            }
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (search.isBlank()) Icons.Rounded.PeopleOutline else Icons.Rounded.SearchOff, null,
                            Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                        AqsatiText(if (search.isBlank()) "لا يوجد عملاء حتى الآن" else "لا توجد نتائج مطابقة", fontWeight = FontWeight.Bold)
                        AqsatiText(if (search.isBlank()) "أضف أول عميل لتبدأ في تسجيل تعاملاته." else "جرّب البحث باسم أو رقم هاتف مختلف.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (search.isBlank()) Button(onClick = { editing = null; showForm = true }) { AqsatiText("إضافة أول عميل") }
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(filtered, key = { it.id }) { customer ->
                        CustomerListCard(customer = customer, onClick = { if (!selectingCustomers) selectedId = customer.id },
                            onDetailsClick = { if (!selectingCustomers) detailsId = customer.id },
                            selecting = selectingCustomers, checked = customer.id in selectedCustomerIds,
                            onToggle = { checked -> selectedCustomerIds = if (checked) selectedCustomerIds + customer.id else selectedCustomerIds - customer.id })
                    }
                }
            }
        } else if (detailsCustomer != null) {
            CustomerDetailPanel(customer = detailsCustomer, vm = vm, onBack = { detailsId = null },
                onEdit = { editing = detailsCustomer; showForm = true }, onDelete = { deleting = detailsCustomer })
        } else if (selected != null) {
            CustomerProductsPanel(customer = selected, vm = vm, onBack = { selectedId = null },
                onShowDetails = { detailsId = selected.id }, onAddProduct = { addProductFor = selected },
                openContractId = openContractId, openPaymentId = openPaymentId, openInstallmentId = openInstallmentId)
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

    if (confirmBulkCustomerDelete) {
        val targets = customers.filter { it.id in selectedCustomerIds }
        val targetContracts = contracts.filter { it.customerId in selectedCustomerIds }
        val targetInstallments = installments.filter { row -> targetContracts.any { it.id == row.contractId } }
        val targetPayments = payments.filter { it.installmentId in targetInstallments.map { row -> row.id }.toSet() }
        val targetContractIds = targetContracts.map { it.id }.toSet()
        val targetExpenses = expenses.filter { it.customerId in selectedCustomerIds || it.contractId in targetContractIds }
        val targetCash = cashEntries.filter { it.customerId in selectedCustomerIds || it.contractId in targetContractIds }
        AlertDialog(onDismissRequest = { confirmBulkCustomerDelete = false },
            title = { AqsatiText("مراجعة حذف العملاء المحددين") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AqsatiText("عدد العملاء: ${targets.size}")
                AqsatiText("العمليات المرتبطة: ${targetContracts.size}")
                AqsatiText("الأقساط: ${targetInstallments.size} • الدفعات: ${targetPayments.size}")
                AqsatiText("المصروفات: ${targetExpenses.size} • حركات الصندوق: ${targetCash.size}")
                AqsatiText("سيتم حذف هذه السجلات التجارية المرتبطة فقط. أقساطي الشخصية لن تتأثر.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Button(onClick = {
                vm.deleteCustomers(selectedCustomerIds) { result ->
                    result.fold({ message = "تم حذف $it عميل وسجلاتهم التجارية المرتبطة." }, { message = "تعذر الحذف: ${it.message}" })
                }
                confirmBulkCustomerDelete = false
                selectingCustomers = false
                selectedCustomerIds = emptySet()
            }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("تأكيد الحذف") } },
            dismissButton = { TextButton(onClick = { confirmBulkCustomerDelete = false }) { AqsatiText("إلغاء") } })
    }
    deleting?.let { customer ->
        val contracts by vm.observeCustomerContracts(customer.id).collectAsState(initial = emptyList())
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { AqsatiText("حذف العميل") },
            text = {
                AqsatiText(if (contracts.isEmpty()) "هل تريد حذف العميل «${customer.fullName}»؟"
                    else "سيتم حذف العميل «${customer.fullName}» وكل عملياته وأقساطه ودفعاته ومصروفاته وحركات الصندوق المرتبطة به.")
            },
            confirmButton = {
                Button(onClick = {
                    vm.deleteCustomer(customer.id) { result ->
                        result.onSuccess { deleted ->
                            if (deleted) { selectedId = null; detailsId = null; message = "تم حذف العميل وكل سجلاته المرتبطة." }
                            else message = "العميل غير موجود."
                        }.onFailure { message = "تعذر الحذف: ${it.message}" }
                        deleting = null
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("حذف العميل وكل سجلاته") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { AqsatiText("إلغاء") } }
        )
    }
    }
}

@Composable
private fun CustomerListCard(
    customer: CustomerEntity, onClick: () -> Unit, onDetailsClick: () -> Unit,
    selecting: Boolean = false, checked: Boolean = false, onToggle: (Boolean) -> Unit = {}
) {
    Surface(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selecting) Checkbox(checked = checked, onCheckedChange = onToggle)
            CustomerAvatar(customer.photoUri, customer.fullName)
            Spacer(Modifier.width(12.dp))
            AqsatiText(customer.fullName, modifier = Modifier.weight(1f), fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onDetailsClick) { AqsatiText("عرض التفاصيل") }
            Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomerProductsPanel(customer: CustomerEntity, vm: AqsatiViewModel, onBack: () -> Unit, onShowDetails: () -> Unit, onAddProduct: () -> Unit, openContractId: Long? = null, openPaymentId: Long? = null, openInstallmentId: Long? = null) {
    val context = LocalContext.current
    val graceDays = remember(context) { context.getSharedPreferences("aqsati_settings", android.content.Context.MODE_PRIVATE).getInt("commercial_grace_days", 2).coerceIn(0, 7) }
    val graceMillis = graceDays * 86_400_000L
    val contracts by vm.observeCustomerContracts(customer.id).collectAsState(initial = emptyList())
    val payments by vm.payments.collectAsState()
    var expandedId by remember(openContractId) { mutableStateOf(openContractId) }
    var paying by remember { mutableStateOf<com.aqsati.manager.data.InstallmentEntity?>(null) }
    var editingContract by remember { mutableStateOf<ContractEntity?>(null) }
    var deletingContract by remember { mutableStateOf<ContractEntity?>(null) }
    var editingInstallment by remember { mutableStateOf<com.aqsati.manager.data.InstallmentEntity?>(null) }
    var deletingInstallment by remember { mutableStateOf<com.aqsati.manager.data.InstallmentEntity?>(null) }
    var editingPayment by remember { mutableStateOf<com.aqsati.manager.data.PaymentEntity?>(null) }
    var deletingPayment by remember { mutableStateOf<com.aqsati.manager.data.PaymentEntity?>(null) }
    var actionMessage by remember { mutableStateOf("") }
    var pendingPdfLines by remember { mutableStateOf<List<String>?>(null) }
    var pendingPdfName by remember { mutableStateOf("aqsati-installment.pdf") }
    val installmentPdfSaveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val lines = pendingPdfLines
        if (uri != null && lines != null) runCatching {
            val bytes = createAqsatiPdf(context, lines)
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("تعذر فتح ملف PDF للحفظ.")
        }.onFailure { actionMessage = "تعذر حفظ PDF: ${it.message}" }
        pendingPdfLines = null
    }
    var selectingContracts by remember { mutableStateOf(false) }
    var selectedContractIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBulkContractDelete by remember { mutableStateOf(false) }
    var selectingInstallments by remember { mutableStateOf(false) }
    var selectedInstallmentIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBulkInstallmentDelete by remember { mutableStateOf(false) }
    var selectingPayments by remember { mutableStateOf(false) }
    var selectedPaymentIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBulkPaymentDelete by remember { mutableStateOf(false) }
    val allInstallments by vm.installments.collectAsState()
    val allExpenses by vm.expenses.collectAsState()
    val allCashEntries by vm.cashEntries.collectAsState()
    val productListState = rememberLazyListState()
    LaunchedEffect(openPaymentId, openContractId, openInstallmentId, payments) {
        if (openInstallmentId != null && openContractId != null) expandedId = openContractId
        if (openPaymentId != null && openContractId != null) {
            val targetPayment = payments.firstOrNull { it.id == openPaymentId }
            val targetInstallment = targetPayment?.let { payment -> vm.installments.value.firstOrNull { it.id == payment.installmentId } }
            if (targetInstallment?.contractId == openContractId) {
                expandedId = openContractId
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowForward, "رجوع") }
            AqsatiText(customer.fullName, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = {
                val report = buildList {
                    add("أقساطي — كشف جميع منتجات العميل")
                    add("العميل: ${customer.fullName}")
                    add("تاريخ إصدار الكشف: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date())}")
                    contracts.forEachIndexed { productIndex, item ->
                        val rows = allInstallments.filter { it.contractId == item.id }.sortedBy { it.dueAt }
                        add("")
                        add("المنتج ${productIndex + 1}: ${item.productName}")
                        add("سعر البيع النقدي: ${pdfMoneyText(item.cashPricePiasters)}")
                        add("إجمالي الاتفاق: ${pdfMoneyText(item.totalInstallmentPiasters)} • المقدم: ${pdfMoneyText(item.downPaymentPiasters)}")
                        add("عدد الأقساط: ${rows.size}")
                        add("المدفوع: ${pdfMoneyText(item.downPaymentPiasters + rows.sumOf { it.paidPiasters })} • المتبقي: ${pdfMoneyText((item.totalInstallmentPiasters - item.downPaymentPiasters - rows.sumOf { it.paidPiasters }).coerceAtLeast(0L))}")
                        rows.forEachIndexed { rowIndex, row ->
                            add("")
                            add("القسط ${rowIndex + 1}")
                            add("تاريخ الاستحقاق: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(row.dueAt))}")
                            add("قيمة القسط: ${pdfMoneyText(row.amountPiasters)}")
                            add("المدفوع: ${pdfMoneyText(row.paidPiasters)}")
                            add("المتبقي: ${pdfMoneyText((row.amountPiasters - row.paidPiasters).coerceAtLeast(0L))}")
                            add(when { row.paidPiasters >= row.amountPiasters -> "[[STATUS_PAID]] حالة القسط: مدفوع"; row.paidPiasters > 0L -> "[[STATUS_PARTIAL]] حالة القسط: مدفوع جزئيًا"; else -> "[[STATUS_UNPAID]] حالة القسط: غير مدفوع" })
                            payments.filter { it.installmentId == row.id }.sortedBy { it.paidAt }.forEachIndexed { paymentIndex, payment ->
                                add("دفعة ${paymentIndex + 1}: ${pdfMoneyText(payment.amountPiasters)}")
                                add("تاريخ الدفع الفعلي: ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(payment.paidAt))}")
                                add("رقم الإيصال: ${payment.receiptNumber ?: "PAY-${payment.id}"}")
                            }
                        }
                    }
                }
                shareAqsatiPdf(context, "aqsati-customer-${customer.id}.pdf", report)
            }) { AqsatiText("كشف العميل") }
            TextButton(onClick = onShowDetails) { AqsatiText("عرض التفاصيل") }
        }
        var upcomingDays by remember { mutableIntStateOf(30) }
        var showUpcomingOptions by remember { mutableStateOf(false) }
        val customerRows = allInstallments.filter { row -> contracts.any { it.id == row.contractId } && row.status != "CANCELLED" }
        val customerRowIds = customerRows.map { it.id }.toSet()
        val customerPayments = payments.filter { it.installmentId in customerRowIds }.sortedBy { it.paidAt }
        val overdueRowsForShare = customerRows.filter { it.paidPiasters < it.amountPiasters && it.dueAt + graceMillis <= System.currentTimeMillis() }.sortedBy { it.dueAt }
        val upcomingRowsForShare = customerRows.filter { it.paidPiasters < it.amountPiasters && it.dueAt > System.currentTimeMillis() && it.dueAt <= System.currentTimeMillis() + upcomingDays * 86_400_000L }.sortedBy { it.dueAt }
        val elapsedRowsForScore = customerRows.filter { it.dueAt + graceMillis <= System.currentTimeMillis() }
        val paidOnTimeRowsForScore = elapsedRowsForScore.count { row ->
            row.paidPiasters >= row.amountPiasters &&
                payments.filter { it.installmentId == row.id }.maxOfOrNull { it.paidAt }?.let { it <= row.dueAt + graceMillis } == true
        }
        val commitmentScore = if (elapsedRowsForScore.isEmpty()) 100 else (paidOnTimeRowsForScore * 100 / elapsedRowsForScore.size).coerceIn(0, 100)
        val totalAgreementForShare = contracts.filter { it.status != "CANCELLED" }.sumOf { it.totalInstallmentPiasters }
        val totalPaidForShare = contracts.filter { it.status != "CANCELLED" }.sumOf { contract ->
            contract.downPaymentPiasters + customerRows.filter { it.contractId == contract.id }.sumOf { it.paidPiasters }
        }.coerceAtMost(totalAgreementForShare)
        fun appendInstallmentBreakdown(
            target: MutableList<String>,
            rows: List<com.aqsati.manager.data.InstallmentEntity>
        ) {
            rows.sortedBy { it.dueAt }.forEachIndexed { index, row ->
                val rowPayments = payments.filter { it.installmentId == row.id }.sortedBy { it.paidAt }
                val completeSchedule = allInstallments.filter { it.contractId == row.contractId && it.status != "CANCELLED" }.sortedBy { it.dueAt }
                val actualInstallmentNumber = completeSchedule.indexOfFirst { it.id == row.id } + 1
                val status = when {
                    row.paidPiasters >= row.amountPiasters -> "[[STATUS_PAID]] حالة القسط: مدفوع"
                    row.paidPiasters > 0L -> "[[STATUS_PARTIAL]] حالة القسط: مدفوع جزئيًا"
                    else -> "[[STATUS_UNPAID]] حالة القسط: غير مدفوع"
                }
                target.add("")
                target.add("القسط ${actualInstallmentNumber.coerceAtLeast(1)} من ${completeSchedule.size}")
                target.add("تاريخ الاستحقاق: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(row.dueAt))}")
                target.add("قيمة القسط المستحقة: ${pdfMoneyText(row.amountPiasters)}")
                target.add("إجمالي المدفوع من القسط: ${pdfMoneyText(row.paidPiasters)}")
                target.add("المتبقي من القسط: ${pdfMoneyText((row.amountPiasters - row.paidPiasters).coerceAtLeast(0L))}")
                target.add(status)
                if (rowPayments.isEmpty()) {
                    target.add("لا توجد دفعات مسجلة لهذا القسط.")
                } else {
                    target.add("تفاصيل الدفعات وتواريخ السداد:")
                    rowPayments.forEachIndexed { paymentIndex, payment ->
                        target.add("دفعة ${paymentIndex + 1}: ${pdfMoneyText(payment.amountPiasters)}")
                        target.add("تاريخ الدفع الفعلي: ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(payment.paidAt))}")
                        target.add("رقم الإيصال: ${payment.receiptNumber ?: "PAY-${payment.id}"}")
                    }
                }
            }
        }

        fun appendProductHeader(
            target: MutableList<String>,
            contract: ContractEntity,
            rows: List<com.aqsati.manager.data.InstallmentEntity>
        ) {
            val allProductRows = allInstallments.filter { it.contractId == contract.id && it.status != "CANCELLED" }
            val paid = (contract.downPaymentPiasters + allProductRows.sumOf { it.paidPiasters }).coerceAtMost(contract.totalInstallmentPiasters)
            target.add("")
            target.add("المنتج: ${contract.productName}")
            target.add("سعر البيع النقدي للمنتج: ${pdfMoneyText(contract.cashPricePiasters)}")
            target.add("إجمالي سعر المنتج بالتقسيط: ${pdfMoneyText(contract.totalInstallmentPiasters)}")
            target.add("المقدم: ${pdfMoneyText(contract.downPaymentPiasters)}")
            target.add("عدد الأقساط الكلي للمنتج: ${allProductRows.size}")
            target.add("عدد الأقساط الظاهرة في هذا الكشف: ${rows.size}")
            target.add("إجمالي المدفوع للمنتج: ${pdfMoneyText(paid)}")
            target.add("إجمالي المتبقي للمنتج: ${pdfMoneyText((contract.totalInstallmentPiasters - paid).coerceAtLeast(0L))}")
            target.add("تفاصيل أقساط المنتج:")
            appendInstallmentBreakdown(target, rows)
        }

        fun shareCustomerCollections() {
            val lines = buildList {
                add("أقساطي — إجمالي تحصيلات العميل")
                add("العميل: ${customer.fullName}")
                add("تاريخ إصدار المستند: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date())}")
                add("إجمالي التحصيلات المسجلة: ${pdfMoneyText(contracts.filter { it.status != "CANCELLED" }.sumOf { it.downPaymentPiasters } + customerPayments.sumOf { it.amountPiasters })}")
                contracts.filter { it.status != "CANCELLED" }.forEach { contract ->
                    val rows = customerRows.filter { it.contractId == contract.id }
                    appendProductHeader(this, contract, rows)
                    add("تحصيلات هذا المنتج:")
                    add("المقدم المحصل: ${pdfMoneyText(contract.downPaymentPiasters)}")
                    add("تاريخ استلام المقدم: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(contract.createdAt))}")
                    val productPayments = customerPayments.filter { payment -> rows.any { it.id == payment.installmentId } }
                    if (productPayments.isEmpty()) add("لا توجد دفعات أقساط مسجلة لهذا المنتج.")
                    productPayments.forEachIndexed { index, payment ->
                        val linkedRow = rows.firstOrNull { it.id == payment.installmentId }
                        val installmentNumber = rows.sortedBy { it.dueAt }.indexOfFirst { it.id == linkedRow?.id } + 1
                        add("تحصيل ${index + 1} — القسط ${installmentNumber.coerceAtLeast(1)} — ${pdfMoneyText(payment.amountPiasters)}")
                        add("تاريخ التحصيل الفعلي: ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(payment.paidAt))}")
                        add("رقم الإيصال: ${payment.receiptNumber ?: "PAY-${payment.id}"}")
                    }
                }
                add("")
                add("هذا المستند لا يتضمن تكلفة الشراء أو الملاحظات الداخلية أو بيانات الهوية.")
            }
            shareAqsatiPdf(context, "aqsati-customer-collections-${customer.id}.pdf", lines)
        }

        fun shareCustomerOverdue() {
            val lines = buildList {
                add("أقساطي — كشف الأقساط المتأخرة")
                add("العميل: ${customer.fullName}")
                add("عدد الأقساط المتأخرة: ${overdueRowsForShare.size}")
                add("إجمالي المتبقي المتأخر: ${pdfMoneyText(overdueRowsForShare.sumOf { (it.amountPiasters - it.paidPiasters).coerceAtLeast(0L) })}")
                contracts.filter { it.status != "CANCELLED" }.forEach { contract ->
                    val rows = overdueRowsForShare.filter { it.contractId == contract.id }
                    if (rows.isNotEmpty()) appendProductHeader(this, contract, rows)
                }
                if (overdueRowsForShare.isEmpty()) add("لا توجد أقساط متأخرة مسجلة لهذا العميل.")
                add("")
                add("هذا المستند لا يتضمن تكلفة الشراء أو الملاحظات الداخلية أو بيانات الهوية.")
            }
            shareAqsatiPdf(context, "aqsati-customer-overdue-${customer.id}.pdf", lines)
        }

        fun shareCustomerUpcoming() {
            val lines = buildList {
                add("أقساطي — الأقساط القادمة")
                add("العميل: ${customer.fullName}")
                add("الفترة: ${upcomingDays} يومًا")
                add("إجمالي المستحق خلال الفترة: ${pdfMoneyText(upcomingRowsForShare.sumOf { (it.amountPiasters - it.paidPiasters).coerceAtLeast(0L) })}")
                contracts.filter { it.status != "CANCELLED" }.forEach { contract ->
                    val rows = upcomingRowsForShare.filter { it.contractId == contract.id }
                    if (rows.isNotEmpty()) appendProductHeader(this, contract, rows)
                }
                if (upcomingRowsForShare.isEmpty()) add("لا توجد أقساط قادمة خلال الفترة المحددة.")
                add("")
                add("هذا المستند لا يتضمن تكلفة الشراء أو الملاحظات الداخلية أو بيانات الهوية.")
            }
            shareAqsatiPdf(context, "aqsati-customer-upcoming-${customer.id}.pdf", lines)
        }

        fun shareCustomerSummary() {
            val remaining = (totalAgreementForShare - totalPaidForShare).coerceAtLeast(0L)
            shareAqsatiPdf(context, "aqsati-customer-summary-${customer.id}.pdf", listOf(
                "أقساطي — كشف حساب مختصر",
                "العميل: ${customer.fullName}",
                "عدد المنتجات: ${contracts.count { it.status != "CANCELLED" }}",
                "إجمالي قيمة الاتفاقات: ${pdfMoneyText(totalAgreementForShare)}",
                "إجمالي المدفوع: ${pdfMoneyText(totalPaidForShare)}",
                "إجمالي المتبقي: ${pdfMoneyText(remaining)}",
                "تاريخ إصدار الكشف: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date())}",
                "هذا الكشف لا يتضمن تكلفة الشراء أو الملاحظات الداخلية أو بيانات الهوية."
            ))
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val tabletLayout = maxWidth >= 600.dp
            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(if (tabletLayout) 8.dp else 5.dp), verticalArrangement = Arrangement.spacedBy(if (tabletLayout) 4.dp else 2.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            AqsatiText("مشاركة الإيصالات", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            AqsatiText("اختر الكشف المطلوب", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            AqsatiText("الالتزام", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AqsatiText("${commitmentScore}٪", style = MaterialTheme.typography.labelMedium, color = if (commitmentScore >= 80) MaterialTheme.colorScheme.tertiary else if (commitmentScore >= 50) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    }
                    LinearProgressIndicator(progress = { commitmentScore / 100f }, modifier = Modifier.fillMaxWidth().height(3.dp))
                    AqsatiText(
                        if (elapsedRowsForScore.isEmpty()) "لا توجد أقساط حل موعدها بعد." else "تم سداد ${paidOnTimeRowsForScore} من ${elapsedRowsForScore.size} قسط مستحق في موعده أو ضمن فترة السماح.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        OutlinedButton(onClick = { shareCustomerCollections() }, modifier = Modifier.weight(1f).heightIn(min = 32.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                            Icon(Icons.Rounded.ReceiptLong, null, Modifier.size(13.dp)); Spacer(Modifier.width(3.dp))
                            AqsatiText("التحصيلات", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        OutlinedButton(onClick = { shareCustomerOverdue() }, modifier = Modifier.weight(1f).heightIn(min = 32.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                            Icon(Icons.Rounded.WarningAmber, null, Modifier.size(13.dp)); Spacer(Modifier.width(3.dp))
                            AqsatiText("المتأخرة", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showUpcomingOptions = true }, modifier = Modifier.weight(1f).heightIn(min = 30.dp), contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)) {
                            AqsatiText("الفترة: ${upcomingDays} يوم", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        OutlinedButton(onClick = { shareCustomerUpcoming() }, modifier = Modifier.weight(1f).heightIn(min = 32.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                            Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(13.dp)); Spacer(Modifier.width(3.dp))
                            AqsatiText("القادمة", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                        OutlinedButton(onClick = { shareCustomerSummary() }, modifier = Modifier.weight(1f).heightIn(min = 32.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                            Icon(Icons.Rounded.Summarize, null, Modifier.size(13.dp)); Spacer(Modifier.width(3.dp))
                            AqsatiText("كشف مختصر", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        if (showUpcomingOptions) AlertDialog(
            onDismissRequest = { showUpcomingOptions = false },
            title = { AqsatiText("حدد فترة الأقساط القادمة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 15, 30, 60, 90).forEach { days ->
                        Row(Modifier.fillMaxWidth().clickable { upcomingDays = days; showUpcomingOptions = false }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = upcomingDays == days, onClick = { upcomingDays = days; showUpcomingOptions = false })
                            AqsatiText("$days يومًا")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUpcomingOptions = false }) { AqsatiText("تم") } }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAddProduct, modifier = Modifier.weight(1f)) { AqsatiText("إضافة منتج لهذا العميل") }
            OutlinedButton(onClick = { selectingContracts = !selectingContracts; selectedContractIds = emptySet() }) {
                AqsatiText(if (selectingContracts) "إلغاء التحديد" else "تحديد")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TextButton(onClick = { selectingInstallments = !selectingInstallments; selectedInstallmentIds = emptySet(); if (selectingInstallments) selectingPayments = false }) {
                AqsatiText(if (selectingInstallments) "إلغاء تحديد الأقساط" else "تحديد الأقساط")
            }
            TextButton(onClick = { selectingPayments = !selectingPayments; selectedPaymentIds = emptySet(); if (selectingPayments) selectingInstallments = false }) {
                AqsatiText(if (selectingPayments) "إلغاء تحديد الدفعات" else "تحديد الدفعات")
            }
        }
        if (selectingInstallments) {
            val visibleIds = allInstallments.filter { row -> contracts.any { it.id == row.contractId } && row.status != "CANCELLED" }.map { it.id }.toSet()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { selectedInstallmentIds = if (selectedInstallmentIds.containsAll(visibleIds)) selectedInstallmentIds - visibleIds else selectedInstallmentIds + visibleIds }, modifier = Modifier.weight(1f)) { AqsatiText("تحديد / إلغاء الكل") }
                Button(onClick = { confirmBulkInstallmentDelete = true }, enabled = selectedInstallmentIds.isNotEmpty(), modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("حذف الأقساط (${selectedInstallmentIds.size})") }
            }
        }
        if (selectingPayments) {
            val visiblePaymentIds = payments.filter { payment -> allInstallments.any { row -> row.id == payment.installmentId && contracts.any { it.id == row.contractId } } }.map { it.id }.toSet()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { selectedPaymentIds = if (selectedPaymentIds.containsAll(visiblePaymentIds)) selectedPaymentIds - visiblePaymentIds else selectedPaymentIds + visiblePaymentIds }, modifier = Modifier.weight(1f)) { AqsatiText("تحديد / إلغاء الكل") }
                Button(onClick = { confirmBulkPaymentDelete = true }, enabled = selectedPaymentIds.isNotEmpty(), modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("حذف الدفعات (${selectedPaymentIds.size})") }
            }
        }
        if (selectingContracts) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val visible = contracts.map { it.id }.toSet()
                selectedContractIds = if (selectedContractIds.containsAll(visible)) selectedContractIds - visible else selectedContractIds + visible
            }, modifier = Modifier.weight(1f)) { AqsatiText("تحديد / إلغاء الكل") }
            Button(onClick = { confirmBulkContractDelete = true }, enabled = selectedContractIds.isNotEmpty(),
                modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                AqsatiText("حذف المحدد (${selectedContractIds.size})")
            }
        }
        LazyColumn(state = productListState, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
            if (contracts.isEmpty()) item { AqsatiText("لا توجد منتجات مسجلة لهذا العميل. أضف أول منتج لبدء التقسيط.") }
            items(contracts, key = { it.id }) { contract ->
                val schedule by vm.observeContractInstallments(contract.id).collectAsState(initial = emptyList())
                val paidCount = schedule.count { it.paidPiasters >= it.amountPiasters }
                val paidTotal = schedule.sumOf { it.paidPiasters }
                val remaining = (contract.totalInstallmentPiasters - contract.downPaymentPiasters - paidTotal).coerceAtLeast(0)
                val overdueCount = schedule.count { it.paidPiasters < it.amountPiasters && it.dueAt + graceMillis <= System.currentTimeMillis() }
                val contractCardColor = when {
                    contract.status == "CANCELLED" -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                    remaining == 0L -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.34f)
                    overdueCount > 0 -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.30f)
                    paidTotal > 0L -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.30f)
                    else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
                }
                Surface(modifier = Modifier.fillMaxWidth().animateContentSize().clickable(enabled = !selectingContracts) { expandedId = if (expandedId == contract.id) null else contract.id },
                    shape = MaterialTheme.shapes.large, color = contractCardColor, tonalElevation = 2.dp) {
                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (selectingContracts) Checkbox(checked = contract.id in selectedContractIds, onCheckedChange = { checked ->
                                selectedContractIds = if (checked) selectedContractIds + contract.id else selectedContractIds - contract.id
                            })
                            AqsatiText(contract.productName, Modifier.weight(1f), fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleLarge)
                            if (!selectingContracts) {
                                TextButton(onClick = { expandedId = if (expandedId == contract.id) null else contract.id }) {
                                    AqsatiText(if (expandedId == contract.id) "إخفاء" else "تفاصيل الأقساط")
                                }
                                IconButton(onClick = { editingContract = contract }) { Icon(Icons.Rounded.Edit, contentDescription = "تعديل العملية") }
                                IconButton(onClick = { deletingContract = contract }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف العملية", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), shape = MaterialTheme.shapes.medium) {
                            Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                AqsatiText("ملخص المبالغ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    CustomerStatCard("إجمالي التقسيط", moneyText(contract.totalInstallmentPiasters), Modifier.weight(1f))
                                    CustomerStatCard("المقدم", moneyText(contract.downPaymentPiasters), Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    CustomerStatCard("المدفوع", moneyText(contract.downPaymentPiasters + paidTotal), Modifier.weight(1f))
                                    CustomerStatCard("المتبقي", moneyText(remaining), Modifier.weight(1f))
                                }
                            }
                        }
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), shape = MaterialTheme.shapes.medium) {
                            Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                val totalPaid = (contract.downPaymentPiasters + paidTotal).coerceAtMost(contract.totalInstallmentPiasters)
                                val paymentRatio = if (contract.totalInstallmentPiasters <= 0L) 0f else totalPaid.toFloat() / contract.totalInstallmentPiasters.toFloat()
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AqsatiText("حالة السداد", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    AqsatiText("${(paymentRatio * 100).toInt()}٪", style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                                AqsatiText("تم دفع ${moneyText(totalPaid)} من أصل ${moneyText(contract.totalInstallmentPiasters)} • $paidCount من أصل ${schedule.size} أقساط",
                                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                LinearProgressIndicator(progress = { paymentRatio.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        if (expandedId == contract.id) {
                            Dialog(
                                onDismissRequest = { expandedId = null },
                                properties = DialogProperties(usePlatformDefaultWidth = false)
                            ) {
                                Surface(
                                    modifier = Modifier.fillMaxSize().padding(12.dp),
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 8.dp
                                ) {
                                    Column(
                                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            AqsatiText("تفاصيل المنتج والأقساط", Modifier.weight(1f),
                                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                            IconButton(onClick = { expandedId = null }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "إغلاق تفاصيل المنتج")
                                            }
                                        }
                            val contractPdfLines = buildList {
                                add("أقساطي — إيصال وبيان اتفاق المنتج")
                                add("العميل: ${customer.fullName}")
                                add("المنتج: ${contract.productName}")
                                add("رقم العملية: #${contract.id}")
                                add("تاريخ الاتفاق: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(contract.createdAt))}")
                                add("سعر البيع النقدي: ${pdfMoneyText(contract.cashPricePiasters)}")
                                add("المقدم: ${pdfMoneyText(contract.downPaymentPiasters)}")
                                add("إجمالي الاتفاق: ${pdfMoneyText(contract.totalInstallmentPiasters)}")
                                add("إجمالي المدفوع: ${pdfMoneyText((contract.downPaymentPiasters + paidTotal).coerceAtMost(contract.totalInstallmentPiasters))}")
                                add("إجمالي المتبقي: ${pdfMoneyText(remaining)}")
                                add("الأقساط المدفوعة بالكامل: $paidCount من أصل ${schedule.size}")
                                add("جدول الأقساط")
                                schedule.forEachIndexed { rowIndex, row ->
                                    val rowPayments = payments.filter { it.installmentId == row.id }.sortedBy { it.paidAt }
                                    add("")
                                    add("القسط ${rowIndex + 1}")
                                    add("تاريخ الاستحقاق: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(row.dueAt))}")
                                    add("قيمة القسط: ${pdfMoneyText(row.amountPiasters)}")
                                    add("المدفوع: ${pdfMoneyText(row.paidPiasters)}")
                                    add("المتبقي: ${pdfMoneyText((row.amountPiasters - row.paidPiasters).coerceAtLeast(0L))}")
                                    add(when { row.paidPiasters >= row.amountPiasters -> "[[STATUS_PAID]] حالة القسط: مدفوع"; row.paidPiasters > 0L -> "[[STATUS_PARTIAL]] حالة القسط: مدفوع جزئيًا"; else -> "[[STATUS_UNPAID]] حالة القسط: غير مدفوع" })
                                    rowPayments.forEachIndexed { paymentIndex, payment ->
                                        add("دفعة ${paymentIndex + 1}: ${pdfMoneyText(payment.amountPiasters)}")
                                        add("تاريخ الدفع الفعلي: ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(payment.paidAt))}")
                                        add("رقم الإيصال: ${payment.receiptNumber ?: "PAY-${payment.id}"}")
                                    }
                                }
                                add("تاريخ إصدار المستند: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date())}")
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { shareAqsatiPdf(context, "aqsati-contract-${contract.id}.pdf", contractPdfLines) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(5.dp)); AqsatiText("مشاركة إيصال المنتج")
                                }
                                OutlinedButton(onClick = { pendingPdfLines = contractPdfLines; pendingPdfName = "aqsati-contract-${contract.id}.pdf"; installmentPdfSaveLauncher.launch(pendingPdfName) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.Download, null); Spacer(Modifier.width(5.dp)); AqsatiText("حفظ PDF")
                                }
                            }
                            val productReceiptsPdfLines = buildList {
                                add("أقساطي — سجل جميع إيصالات المنتج")
                                add("العميل: ${customer.fullName}")
                                add("المنتج: ${contract.productName}")
                                add("سعر البيع النقدي للمنتج: ${pdfMoneyText(contract.cashPricePiasters)}")
                                add("إجمالي سعر المنتج بالتقسيط: ${pdfMoneyText(contract.totalInstallmentPiasters)}")
                                add("المقدم: ${pdfMoneyText(contract.downPaymentPiasters)}")
                                add("عدد الأقساط: ${schedule.size}")
                                add("إجمالي التحصيلات: ${pdfMoneyText(payments.filter { payment -> schedule.any { it.id == payment.installmentId } }.sumOf { it.amountPiasters })}")
                                payments.filter { payment -> schedule.any { it.id == payment.installmentId } }
                                    .sortedBy { it.paidAt }.forEachIndexed { receiptIndex, payment ->
                                        val linked = schedule.firstOrNull { it.id == payment.installmentId }
                                        val installmentNumber = schedule.sortedBy { it.dueAt }.indexOfFirst { it.id == linked?.id } + 1
                                        add("")
                                        add("الإيصال ${receiptIndex + 1}: ${payment.receiptNumber ?: "PAY-${payment.id}"}")
                                        add("القسط المرتبط: ${installmentNumber.coerceAtLeast(1)} من ${schedule.size}")
                                        if (linked != null) {
                                            add("تاريخ استحقاق القسط: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(linked.dueAt))}")
                                            add("قيمة القسط المستحقة: ${pdfMoneyText(linked.amountPiasters)}")
                                            add("إجمالي المدفوع من القسط: ${pdfMoneyText(linked.paidPiasters)}")
                                            add("المتبقي من القسط: ${pdfMoneyText((linked.amountPiasters - linked.paidPiasters).coerceAtLeast(0L))}")
                                            add(when { linked.paidPiasters >= linked.amountPiasters -> "[[STATUS_PAID]] حالة القسط: مدفوع"; linked.paidPiasters > 0L -> "[[STATUS_PARTIAL]] حالة القسط: مدفوع جزئيًا"; else -> "[[STATUS_UNPAID]] حالة القسط: غير مدفوع" })
                                        }
                                        add("المبلغ المحصل في هذه العملية: ${pdfMoneyText(payment.amountPiasters)}")
                                        add("تاريخ التحصيل الفعلي: ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(payment.paidAt))}")
                                    }
                                if (payments.none { payment -> schedule.any { it.id == payment.installmentId } }) add("لا توجد إيصالات تحصيل مسجلة لهذا المنتج.")
                            }
                            OutlinedButton(
                                onClick = { shareAqsatiPdf(context, "aqsati-product-receipts-${contract.id}.pdf", productReceiptsPdfLines) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.ReceiptLong, null); Spacer(Modifier.width(6.dp)); AqsatiText("مشاركة كل إيصالات المنتج")
                            }
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), shape = MaterialTheme.shapes.medium) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AqsatiText("تفاصيل الاتفاق", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    SummaryMoneyRow("سعر الكاش", contract.cashPricePiasters)
                                    vm.purchaseCostPiasters(contract)?.let { SummaryMoneyRow("تكلفة الشراء الأصلية", it) }
                                    SummaryMoneyRow("المقدم", contract.downPaymentPiasters)
                                    AqsatiText("نسبة الزيادة: ${contract.increasePercent}%", style = MaterialTheme.typography.bodySmall)
                                    AqsatiText(if (contract.scheduleType == "WEEKLY") "نظام السداد: أسبوعي" else "نظام السداد: شهري",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            AqsatiText("جدول الأقساط وسجل الدفعات", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            schedule.forEachIndexed { index, installment ->
                                val installmentStatus = when {
                                    installment.paidPiasters >= installment.amountPiasters -> "مدفوع"
                                    installment.paidPiasters > 0L -> "مدفوع جزئيًا"
                                    else -> "غير مدفوع"
                                }
                                val rowColor = when {
                                    installment.paidPiasters >= installment.amountPiasters -> Color(0xFFE3F5E8)
                                    installment.paidPiasters > 0L -> Color(0xFFFFF2D5)
                                    else -> Color(0xFFFCE7E7)
                                }
                                val installmentBringRequester = remember(installment.id) { BringIntoViewRequester() }
                                LaunchedEffect(openInstallmentId) {
                                    if (openInstallmentId == installment.id) installmentBringRequester.bringIntoView()
                                }
                                Surface(modifier = Modifier.fillMaxWidth().bringIntoViewRequester(installmentBringRequester), color = if (installment.id == openInstallmentId) MaterialTheme.colorScheme.tertiaryContainer else rowColor, shape = MaterialTheme.shapes.medium, border = if (installment.id == openInstallmentId) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.tertiary) else null) {
                                    Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (selectingInstallments) Checkbox(checked = installment.id in selectedInstallmentIds, onCheckedChange = { checked ->
                                                selectedInstallmentIds = if (checked) selectedInstallmentIds + installment.id else selectedInstallmentIds - installment.id
                                            })
                                            Column(Modifier.weight(1f)) {
                                                AqsatiText("القسط " + (index + 1) + if (installment.id == openInstallmentId) " • القسط المرتبط بالإشعار" else "", fontWeight = FontWeight.Bold)
                                                AqsatiText("موعده: " + SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(installment.dueAt)),
                                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            AqsatiText(moneyText(installment.amountPiasters), fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                                            AqsatiText(installmentStatus, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                                color = when { installment.paidPiasters >= installment.amountPiasters -> Color(0xFF187A3B); installment.paidPiasters > 0L -> Color(0xFF9A6A00); else -> Color(0xFFB42323) })
                                            if (!selectingInstallments) {
                                                IconButton(onClick = { editingInstallment = installment }) { Icon(Icons.Rounded.Edit, contentDescription = "تعديل القسط") }
                                                IconButton(onClick = { deletingInstallment = installment }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف القسط", tint = MaterialTheme.colorScheme.error) }
                                                if (installment.paidPiasters < installment.amountPiasters) OutlinedButton(onClick = { paying = installment }, modifier = Modifier.widthIn(min = 58.dp)) { AqsatiText("تحصيل", maxLines = 1, softWrap = false) }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                            CustomerStatCard("المدفوع", moneyText(installment.paidPiasters), Modifier.weight(1f))
                                            CustomerStatCard("المتبقي", moneyText((installment.amountPiasters - installment.paidPiasters).coerceAtLeast(0)), Modifier.weight(1f))
                                        }
                                        val installmentPayments = payments.filter { it.installmentId == installment.id }.sortedByDescending { it.paidAt }
                                        val contractPaidTotal = (contract.downPaymentPiasters + schedule.sumOf { it.paidPiasters }).coerceAtMost(contract.totalInstallmentPiasters)
                                        val contractRemaining = (contract.totalInstallmentPiasters - contractPaidTotal).coerceAtLeast(0L)
                                        val installmentStatusText = when {
                                            installment.paidPiasters >= installment.amountPiasters -> "مدفوع بالكامل"
                                            installment.paidPiasters > 0L -> "مدفوع جزئيًا"
                                            else -> "غير مدفوع"
                                        }
                                        val installmentPdfLines = buildList {
                                            add("أقساطي — إيصال القسط المحدد")
                                            add("العميل: ${customer.fullName}")
                                            add("المنتج: ${contract.productName}")
                                            add("سعر البيع النقدي للمنتج: ${pdfMoneyText(contract.cashPricePiasters)}")
                                            add("إجمالي سعر المنتج بالتقسيط: ${pdfMoneyText(contract.totalInstallmentPiasters)}")
                                            add("المقدم: ${pdfMoneyText(contract.downPaymentPiasters)}")
                                            add("رقم القسط: ${index + 1} من ${schedule.size}")
                                            add("تاريخ الاستحقاق: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(installment.dueAt))}")
                                            add("قيمة هذا القسط المستحقة: ${pdfMoneyText(installment.amountPiasters)}")
                                            add("المدفوع من هذا القسط: ${pdfMoneyText(installment.paidPiasters)}")
                                            add("المتبقي من هذا القسط: ${pdfMoneyText((installment.amountPiasters - installment.paidPiasters).coerceAtLeast(0L))}")
                                            add(when { installment.paidPiasters >= installment.amountPiasters -> "[[STATUS_PAID]] حالة القسط: مدفوع"; installment.paidPiasters > 0L -> "[[STATUS_PARTIAL]] حالة القسط: مدفوع جزئيًا"; else -> "[[STATUS_UNPAID]] حالة القسط: غير مدفوع" })
                                            add("عمليات الدفع المرتبطة بهذا القسط فقط:")
                                            if (installmentPayments.isEmpty()) add("لا توجد دفعات مسجلة لهذا القسط.")
                                            installmentPayments.asReversed().forEachIndexed { paymentIndex, payment ->
                                                add("دفعة ${paymentIndex + 1}: ${pdfMoneyText(payment.amountPiasters)} • ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(payment.paidAt))}${payment.receiptNumber?.let { " • إيصال $it" } ?: ""}")
                                            }
                                            add("تاريخ إصدار الإيصال: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date())}")
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { shareAqsatiPdf(context, "aqsati-installment-${contract.id}-${index + 1}.pdf", installmentPdfLines) }, modifier = Modifier.weight(1f)) {
                                                Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(5.dp)); AqsatiText("مشاركة PDF")
                                            }
                                            OutlinedButton(onClick = { pendingPdfLines = installmentPdfLines; pendingPdfName = "aqsati-installment-${contract.id}-${index + 1}.pdf"; installmentPdfSaveLauncher.launch(pendingPdfName) }, modifier = Modifier.weight(1f)) {
                                                Icon(Icons.Rounded.Download, null); Spacer(Modifier.width(5.dp)); AqsatiText("حفظ PDF")
                                            }
                                        }
                                        if (installmentPayments.isNotEmpty()) {
                                            HorizontalDivider()
                                            AqsatiText("سجل الدفعات", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                                            installmentPayments.forEach { payment ->
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (selectingPayments) Checkbox(checked = payment.id in selectedPaymentIds, onCheckedChange = { checked ->
                                                        selectedPaymentIds = if (checked) selectedPaymentIds + payment.id else selectedPaymentIds - payment.id
                                                    })
                                                    AqsatiText(moneyText(payment.amountPiasters) + " • " +
                                                        SimpleDateFormat("yyyy/MM/dd - hh:mm a", Locale.getDefault()).format(Date(payment.paidAt)) +
                                                        (payment.note?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""),
                                                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    if (!selectingPayments) {
                                                        IconButton(onClick = {
                                                            val receiptLines = listOf(
                                                                "أقساطي — إيصال عملية دفع واحدة",
                                                                "العميل: ${customer.fullName}",
                                                                "المنتج: ${contract.productName}",
                                                                "سعر البيع النقدي للمنتج: ${pdfMoneyText(contract.cashPricePiasters)}",
                                                                "إجمالي سعر المنتج بالتقسيط: ${pdfMoneyText(contract.totalInstallmentPiasters)}",
                                                                "المقدم: ${pdfMoneyText(contract.downPaymentPiasters)}",
                                                                "رقم القسط: ${index + 1} من ${schedule.size}",
                                                                "تاريخ الاستحقاق: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(installment.dueAt))}",
                                                                "قيمة القسط: ${pdfMoneyText(installment.amountPiasters)}",
                                                                "المبلغ المستلم في هذه العملية: ${pdfMoneyText(payment.amountPiasters)}",
                                                                "إجمالي المدفوع من القسط: ${pdfMoneyText(installment.paidPiasters)}",
                                                                "المتبقي من القسط: ${pdfMoneyText((installment.amountPiasters - installment.paidPiasters).coerceAtLeast(0L))}",
                                                                "${when { installment.paidPiasters >= installment.amountPiasters -> "[[STATUS_PAID]]"; installment.paidPiasters > 0L -> "[[STATUS_PARTIAL]]"; else -> "[[STATUS_UNPAID]]" }} حالة القسط: ${when { installment.paidPiasters >= installment.amountPiasters -> "مدفوع"; installment.paidPiasters > 0L -> "مدفوع جزئيًا"; else -> "غير مدفوع" }}",
                                                                "تاريخ الاستلام: ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(payment.paidAt))}",
                                                                "رقم الإيصال: ${payment.receiptNumber ?: "PAY-${payment.id}"}",
                                                                "هذا الإيصال يخص عملية الدفع المحددة فقط، ولا يحتوي على بيانات الهوية أو تكلفة الشراء أو الملاحظات الداخلية."
                                                            )
                                                            shareAqsatiPdf(context, "aqsati-payment-${payment.id}.pdf", receiptLines)
                                                        }) { Icon(Icons.Rounded.Share, contentDescription = "مشاركة إيصال الدفعة") }
                                                        IconButton(onClick = { editingPayment = payment }) { Icon(Icons.Rounded.Edit, contentDescription = "تعديل الدفعة") }
                                                        IconButton(onClick = { deletingPayment = payment }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الدفعة", tint = MaterialTheme.colorScheme.error) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                                        }
                                    }
                                }
                        }
                    }
                }
            }
        }
    }

    if (confirmBulkInstallmentDelete) {
        val selectedRows = allInstallments.filter { it.id in selectedInstallmentIds }
        val selectedPaymentRows = payments.filter { payment -> payment.installmentId in selectedRows.map { it.id }.toSet() }
        AlertDialog(onDismissRequest = { confirmBulkInstallmentDelete = false },
            title = { AqsatiText("مراجعة حذف الأقساط المحددة") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AqsatiText("عدد الأقساط: ${selectedRows.size}")
                AqsatiText("إجمالي قيم الأقساط: ${pdfMoneyText(selectedRows.sumOf { it.amountPiasters })}")
                AqsatiText("المبالغ المحصلة التي ستُحذف سجلاتها: ${pdfMoneyText(selectedPaymentRows.sumOf { it.amountPiasters })}")
                AqsatiText("سيتم تعديل إجمالي العملية وعدد أقساطها وإعادة حساب حالتها تلقائيًا.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Button(onClick = {
                vm.deleteInstallments(selectedInstallmentIds) { result -> result.fold({ actionMessage = "تم حذف $it قسط وتحديث إجماليات العمليات." }, { actionMessage = "تعذر الحذف: ${it.message}" }) }
                confirmBulkInstallmentDelete = false; selectingInstallments = false; selectedInstallmentIds = emptySet()
            }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("تأكيد الحذف") } },
            dismissButton = { TextButton(onClick = { confirmBulkInstallmentDelete = false }) { AqsatiText("إلغاء") } })
    }
    if (confirmBulkPaymentDelete) {
        val selectedRows = payments.filter { it.id in selectedPaymentIds }
        AlertDialog(onDismissRequest = { confirmBulkPaymentDelete = false },
            title = { AqsatiText("مراجعة حذف الدفعات المحددة") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AqsatiText("عدد الدفعات: ${selectedRows.size}")
                AqsatiText("إجمالي المبلغ المحصل: ${pdfMoneyText(selectedRows.sumOf { it.amountPiasters })}")
                AqsatiText("سيتم إعادة حساب الأقساط وحالة كل عملية بعد الحذف.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Button(onClick = {
                vm.deletePayments(selectedPaymentIds) { result -> result.fold({ actionMessage = "تم حذف $it دفعة وإعادة حساب حالات السداد." }, { actionMessage = "تعذر الحذف: ${it.message}" }) }
                confirmBulkPaymentDelete = false; selectingPayments = false; selectedPaymentIds = emptySet()
            }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("تأكيد الحذف") } },
            dismissButton = { TextButton(onClick = { confirmBulkPaymentDelete = false }) { AqsatiText("إلغاء") } })
    }
    if (confirmBulkContractDelete) {
        val targets = contracts.filter { it.id in selectedContractIds }
        val rows = allInstallments.filter { it.contractId in selectedContractIds }
        val rowIds = rows.map { it.id }.toSet()
        val linkedPayments = payments.filter { it.installmentId in rowIds }
        val linkedExpenses = allExpenses.filter { it.contractId in selectedContractIds }
        val linkedCash = allCashEntries.filter { it.contractId in selectedContractIds }
        AlertDialog(onDismissRequest = { confirmBulkContractDelete = false },
            title = { AqsatiText("مراجعة حذف العمليات المحددة") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AqsatiText("عدد العمليات: ${targets.size}")
                AqsatiText("الأقساط: ${rows.size} • الدفعات: ${linkedPayments.size}")
                AqsatiText("المصروفات المرتبطة: ${linkedExpenses.size} • حركات الصندوق: ${linkedCash.size}")
                AqsatiText("المبالغ المسددة في الدفعات: ${pdfMoneyText(linkedPayments.sumOf { it.amountPiasters })}")
                AqsatiText("سيتم حذف العمليات والسجلات المرتبطة بها نهائيًا. لن تتأثر أقساطي الشخصية.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Button(onClick = {
                vm.deleteContracts(selectedContractIds) { result ->
                    result.fold({ actionMessage = "تم حذف $it عملية وسجلاتها المرتبطة." }, { actionMessage = "تعذر الحذف: ${it.message}" })
                }
                confirmBulkContractDelete = false
                selectingContracts = false
                selectedContractIds = emptySet()
            }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("تأكيد الحذف") } },
            dismissButton = { TextButton(onClick = { confirmBulkContractDelete = false }) { AqsatiText("إلغاء") } })
    }
    editingContract?.let { contract ->
        val contractRows = vm.installments.value.filter { it.contractId == contract.id && it.status != "CANCELLED" }
        val firstDue = contractRows.filter { it.paidPiasters < it.amountPiasters }.minByOrNull { it.dueAt }?.dueAt ?: contract.firstDueAt
        ContractFinancialEditDialog(contract, vm.purchaseCostPiasters(contract) ?: 0L, firstDue, contractRows.sumOf { it.paidPiasters },
            onDismiss = { editingContract = null }) { name, notes, cashPrice, increase, down, count, due, purchaseCost, paidFromCash, photoUri, reminderAt ->
            vm.reviseContractFinancials(
                contractId = contract.id, productName = name, notes = notes,
                cashPricePiasters = cashPrice, increasePercent = increase,
                downPaymentPiasters = down, installmentCount = count,
                firstDueAt = due, scheduleType = "MONTHLY", productPhotoUri = photoUri,
                newPurchaseCostPiasters = purchaseCost, purchaseCostPaidFromCash = paidFromCash
            ) { result ->
                actionMessage = result.fold(
                    {
                        val selected = Calendar.getInstance().apply { timeInMillis = reminderAt }
                        val dueDay = Calendar.getInstance().apply { timeInMillis = due; set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0) }
                        val reminderDay = Calendar.getInstance().apply { timeInMillis = reminderAt; set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0) }
                        val lead = ((dueDay.timeInMillis-reminderDay.timeInMillis)/86_400_000L).toInt().coerceIn(0,30)
                        val prefs = context.getSharedPreferences("aqsati_settings", android.content.Context.MODE_PRIVATE)
                        val editor = prefs.edit()
                            .putInt("commercial_product_reminder_days_${contract.id}", lead)
                            .putInt("commercial_product_reminder_hour_${contract.id}", selected.get(Calendar.HOUR_OF_DAY))
                            .putInt("commercial_product_reminder_minute_${contract.id}", selected.get(Calendar.MINUTE))
                        contractRows.forEach { editor.remove("commercial_reminder_at_${it.id}") }
                        editor.apply()
                        "تم تعديل بيانات المنتج والأسعار والمقدم والتكلفة وجدول الأقساط ومواعيد التذكير."
                    },
                    { "تعذر تعديل العملية: ${it.message ?: "خطأ"}" }
                )
            }
            editingContract = null
        }
    }
    deletingContract?.let { contract ->
        val linkedInstallments = vm.installments.value.filter { it.contractId == contract.id }
        val linkedInstallmentIds = linkedInstallments.map { it.id }.toSet()
        val linkedPayments = payments.filter { it.installmentId in linkedInstallmentIds }
        val linkedExpenses = vm.expenses.value.filter { it.contractId == contract.id }
        val linkedCash = vm.cashEntries.value.filter { it.contractId == contract.id }
        val collectedForDelete = contract.downPaymentPiasters + linkedPayments.sumOf { it.amountPiasters }
        val outstandingForDelete = linkedInstallments.sumOf { (it.amountPiasters - it.paidPiasters).coerceAtLeast(0L) }
        AlertDialog(onDismissRequest = { deletingContract = null }, title = { AqsatiText("مراجعة حذف العملية") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                AqsatiText("العملية: «${contract.productName}»")
                AqsatiText("إجمالي الأقساط: ${pdfMoneyText(contract.totalInstallmentPiasters)}")
                AqsatiText("المقدم والتحصيلات المسجلة: ${pdfMoneyText(collectedForDelete)}")
                AqsatiText("المتبقي على العميل: ${pdfMoneyText(outstandingForDelete)}")
                HorizontalDivider()
                AqsatiText("سيتم حذف ${linkedInstallments.size} قسط، و${linkedPayments.size} دفعة، و${linkedExpenses.size} مصروف مرتبط، و${linkedCash.size} حركة نقدية مرتبطة.")
                AqsatiText("الحذف نهائي لهذه السجلات المرتبطة؛ راجع الأرقام قبل التأكيد.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Button(onClick = {
                vm.deleteContract(contract.id) { result ->
                    result.onSuccess { actionMessage = if (it) "تم حذف العملية وكل سجلاتها المرتبطة." else "العملية غير موجودة." }
                        .onFailure { actionMessage = "تعذر الحذف: ${it.message}" }
                }
                deletingContract = null
            }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("حذف العملية") } },
            dismissButton = { TextButton(onClick = { deletingContract = null }) { AqsatiText("إلغاء") } })
    }
    editingInstallment?.let { row ->
        val defaultLateAt = Calendar.getInstance().apply { timeInMillis = row.dueAt; add(Calendar.DAY_OF_YEAR, 2) }.timeInMillis
        val reminderPrefs = context.getSharedPreferences("aqsati_settings", android.content.Context.MODE_PRIVATE)
        val lateAt = reminderPrefs.getLong("commercial_overdue_at_${row.id}", defaultLateAt)
        val contract = contracts.firstOrNull { it.id == row.contractId }
        val defaultReminderAt = Calendar.getInstance().apply {
            timeInMillis = row.dueAt
            add(Calendar.DAY_OF_YEAR, -reminderPrefs.getInt("commercial_product_reminder_days_${row.contractId}", reminderPrefs.getInt("commercial_reminder_days_before", 2)).coerceIn(0, 30))
            set(Calendar.HOUR_OF_DAY, reminderPrefs.getInt("commercial_product_reminder_hour_${row.contractId}", reminderPrefs.getInt("commercial_reminder_hour", 9)).coerceIn(0, 23))
            set(Calendar.MINUTE, reminderPrefs.getInt("commercial_product_reminder_minute_${row.contractId}", reminderPrefs.getInt("commercial_reminder_minute", 0)).coerceIn(0, 59))
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val reminderAt = reminderPrefs.getLong("commercial_reminder_at_${row.id}", defaultReminderAt)
        InstallmentEditDialog(row.id, row.amountPiasters, row.dueAt, row.note.orEmpty(), reminderAt, lateAt, onDismiss = { editingInstallment = null }) { amount, dueAt, note, selectedReminderAt, overdueAt ->
            vm.updateInstallment(row.id, amount, dueAt, note) { result ->
                if (result.getOrDefault(false)) {
                    reminderPrefs.edit()
                        .putLong("commercial_reminder_at_${row.id}", selectedReminderAt)
                        .putLong("commercial_overdue_at_${row.id}", overdueAt)
                        .remove("commercial_reminder_sent_${row.id}")
                        .remove("commercial_before_sent_${row.id}")
                        .remove("commercial_due_sent_${row.id}")
                        .remove("commercial_overdue_sent_${row.id}")
                        .apply()
                    actionMessage = "تم تعديل القسط ومواعيد التذكير وإشعار التأخير."
                } else actionMessage = "تعذر تعديل القسط: ${result.exceptionOrNull()?.message}"
            }
            editingInstallment = null
        }
    }
    deletingInstallment?.let { row ->
        val linkedRows = payments.filter { it.installmentId == row.id }
        AlertDialog(onDismissRequest = { deletingInstallment = null }, title = { AqsatiText("مراجعة حذف القسط") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AqsatiText("قيمة القسط: ${pdfMoneyText(row.amountPiasters)}")
                AqsatiText("المحصل المسجل: ${pdfMoneyText(row.paidPiasters)}")
                AqsatiText("المتبقي: ${pdfMoneyText((row.amountPiasters - row.paidPiasters).coerceAtLeast(0L))}")
                AqsatiText("عدد الدفعات المرتبطة التي ستُحذف: ${linkedRows.size}")
                AqsatiText("سيتم تقليل إجمالي العملية بقيمة القسط وإعادة حساب حالتها.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(onClick = {
                vm.deleteInstallment(row.id) { result ->
                    actionMessage = if (result.getOrDefault(false)) "تم حذف القسط وتحديث إجمالي العملية." else "تعذر حذف القسط: ${result.exceptionOrNull()?.message}"
                }
                deletingInstallment = null
            }) { AqsatiText("حذف", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingInstallment = null }) { AqsatiText("إلغاء") } })
    }
    editingPayment?.let { payment ->
        PaymentEditDialog(payment.amountPiasters, payment.paidAt, payment.note.orEmpty(), payment.receiptNumber.orEmpty(), onDismiss = { editingPayment = null }) { amount, paidAt, note, receiptNumber ->
            vm.updatePayment(payment.id, amount, paidAt, note, receiptNumber) { result ->
                actionMessage = if (result.getOrDefault(false)) "تم تعديل الدفعة وإعادة حساب القسط." else "تعذر تعديل الدفعة: ${result.exceptionOrNull()?.message}"
            }
            editingPayment = null
        }
    }
    deletingPayment?.let { payment ->
        val parentInstallment = vm.installments.value.firstOrNull { it.id == payment.installmentId }
        AlertDialog(onDismissRequest = { deletingPayment = null }, title = { AqsatiText("مراجعة حذف الدفعة") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AqsatiText("مبلغ الدفعة: ${pdfMoneyText(payment.amountPiasters)}")
                AqsatiText("تاريخها: ${SimpleDateFormat("yyyy/MM/dd - hh:mm a", Locale.getDefault()).format(Date(payment.paidAt))}")
                if (parentInstallment != null) {
                    AqsatiText("القسط المرتبط: ${pdfMoneyText(parentInstallment.amountPiasters)}")
                    AqsatiText("المدفوع حاليًا من القسط: ${pdfMoneyText(parentInstallment.paidPiasters)}")
                }
                AqsatiText("سيتم حذف الدفعة وإعادة حساب المدفوع والمتبقي وحالة القسط.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(onClick = {
                vm.deletePayment(payment.id) { result ->
                    actionMessage = if (result.getOrDefault(false)) "تم حذف الدفعة وإعادة حساب الرصيد." else "تعذر حذف الدفعة: ${result.exceptionOrNull()?.message}"
                }
                deletingPayment = null
            }) { AqsatiText("حذف", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingPayment = null }) { AqsatiText("إلغاء") } })
    }
    if (actionMessage.isNotBlank()) AlertDialog(onDismissRequest = { actionMessage = "" }, title = { AqsatiText("إدارة العملية") },
        text = { AqsatiText(actionMessage) }, confirmButton = { TextButton(onClick = { actionMessage = "" }) { AqsatiText("حسنًا") } })

    paying?.let { installment ->
        var amount by remember(installment.id) { mutableStateOf(String.format(Locale.US, "%.2f", (installment.amountPiasters - installment.paidPiasters) / 100.0)) }
        AlertDialog(onDismissRequest = { paying = null }, title = { AqsatiText("تسجيل تحصيل") },
            text = { OutlinedTextField(amount, { amount = it }, label = { AqsatiText("المبلغ بالجنيه") }, singleLine = true) },
            confirmButton = { Button(onClick = { vm.recordPayment(installment.id, parseMoneyLocal(amount)); paying = null },
                enabled = parseMoneyLocal(amount) in 1..(installment.amountPiasters - installment.paidPiasters)) { AqsatiText("تأكيد التحصيل") } },
            dismissButton = { TextButton(onClick = { paying = null }) { AqsatiText("إلغاء") } })
    }
}

@Composable
private fun AddCustomerProductScreen(
    customer: CustomerEntity,
    vm: AqsatiViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    var product by remember { mutableStateOf("") }
    var purchaseCost by remember { mutableStateOf("") }
    var purchaseCostPaidFromCash by remember { mutableStateOf(false) }
    var cash by remember { mutableStateOf("") }
    var percent by remember { mutableStateOf("0") }
    var down by remember { mutableStateOf("0") }
    var months by remember { mutableStateOf("") }
    var firstDue by remember { mutableLongStateOf(System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000) }
    val context = LocalContext.current
    val reminderPrefs = remember(context) { context.getSharedPreferences("aqsati_settings", android.content.Context.MODE_PRIVATE) }
    var reminderLeadDays by remember { mutableIntStateOf(reminderPrefs.getInt("commercial_reminder_days_before", 2).coerceIn(0, 30)) }
    var reminderHour by remember { mutableIntStateOf(reminderPrefs.getInt("commercial_reminder_hour", 9).coerceIn(0, 23)) }
    var reminderMinute by remember { mutableIntStateOf(reminderPrefs.getInt("commercial_reminder_minute", 0).coerceIn(0, 59)) }
    var reminderAt by remember { mutableLongStateOf(Calendar.getInstance().apply {
        timeInMillis = firstDue
        add(Calendar.DAY_OF_YEAR, -reminderLeadDays)
        set(Calendar.HOUR_OF_DAY, reminderHour); set(Calendar.MINUTE, reminderMinute)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis) }
    var reminderEnabled by remember { mutableStateOf(true) }
    val firstDueEnd = Calendar.getInstance().apply { timeInMillis = firstDue; set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999) }.timeInMillis
    val validReminderAt = !reminderEnabled || (reminderAt < firstDueEnd && reminderAt > System.currentTimeMillis())
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    val cashValue = parseMoneyLocal(cash)
    val costValue = parseMoneyLocal(purchaseCost)
    val downValue = parseMoneyLocal(down)
    val percentValue = percent.replace(',', '.').toBigDecimalOrNull()
    val balanceBeforeInterest = (cashValue - downValue).coerceAtLeast(0L)
    val total = runCatching {
        java.math.BigDecimal.valueOf(balanceBeforeInterest)
            .multiply(java.math.BigDecimal.ONE.add((percentValue ?: java.math.BigDecimal.ZERO)
                .divide(java.math.BigDecimal("100"), 12, java.math.RoundingMode.HALF_UP)))
            .add(java.math.BigDecimal.valueOf(downValue))
            .setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
    }.getOrDefault(0L)
    val increase = (total - cashValue).coerceAtLeast(0L)
    val monthCount = months.toIntOrNull() ?: 0
    val remaining = (total - downValue).coerceAtLeast(0L)
    val monthlyBase = if (monthCount > 0) remaining / monthCount else 0L
    val valid = product.isNotBlank() && costValue > 0L && cashValue > 0L &&
        percentValue != null && percentValue >= java.math.BigDecimal.ZERO &&
        downValue in 0..cashValue && monthCount in 1..120 && firstDue > 0L &&
        total > 0L && remaining > 0L && validReminderAt

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowForward, contentDescription = localizedAqsatiLabel("رجوع")) }
            Column(Modifier.weight(1f)) {
                AqsatiText("إضافة عملية تقسيط", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AqsatiText("للعميل: ${customer.fullName}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(Icons.Rounded.AddShoppingCart, null, Modifier.padding(11.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AqsatiText("بيانات المنتج", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(product, { product = it; error = "" }, modifier = Modifier.fillMaxWidth(),
                        label = { AqsatiText("اسم المنتج") }, placeholder = { AqsatiText("مثال: هاتف سامسونج") }, singleLine = true)
                    OutlinedTextField(purchaseCost, { purchaseCost = it; error = "" }, modifier = Modifier.fillMaxWidth(),
                        label = { AqsatiText("السعر الأصلي للمنتج") }, suffix = { AqsatiText("ج.م") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = purchaseCostPaidFromCash, onCheckedChange = { purchaseCostPaidFromCash = it })
                        Column(Modifier.weight(1f)) {
                            AqsatiText("تم دفع تكلفة المنتج من الصندوق")
                            AqsatiText("فعّلها فقط إذا دفعت تكلفة الشراء فعلياً من أموال النشاط.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    AqsatiText("يُحفظ السعر الأصلي داخل بياناتك ولا يظهر في مستندات العميل.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AqsatiText("تفاصيل التقسيط", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(cash, { cash = it; error = "" }, modifier = Modifier.fillMaxWidth(),
                        label = { AqsatiText("سعر البيع كاش") }, suffix = { AqsatiText("ج.م") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(percent, { percent = it; error = "" }, modifier = Modifier.fillMaxWidth(),
                        label = { AqsatiText("نسبة الزيادة") }, suffix = { AqsatiText("%") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(down, { down = it; error = "" }, modifier = Modifier.fillMaxWidth(),
                        label = { AqsatiText("المقدم") }, suffix = { AqsatiText("ج.م") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(months, { months = it; error = "" }, modifier = Modifier.fillMaxWidth(),
                        label = { AqsatiText("عدد الأشهر") }, suffix = { AqsatiText("شهر") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Text("موعد تذكير الأقساط", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                        AqsatiText("تفعيل موعد التذكير الأول (اختياري)", fontWeight = FontWeight.Medium)
                    }
                    if (reminderEnabled) {
                        AqsatiDateTimePickerButton("موعد التذكير الأول", reminderAt, Modifier.fillMaxWidth()) { reminderAt = it }
                        AqsatiReminderCountdown(reminderAt, "")
                        if (!validReminderAt) AqsatiText("اختر موعدًا مستقبليًا قبل نهاية يوم أول قسط.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        AqsatiText("سيُطبّق نفس الفارق والساعة على الأقساط الشهرية التالية، ويمكنك تعديل موعد كل قسط لاحقاً.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AqsatiDatePickerButton("موعد أول قسط", firstDue, Modifier.fillMaxWidth()) { firstDue = it }
                }
            }
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AqsatiText("ملخص الحساب", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    SummaryMoneyRow("قيمة الزيادة", increase)
                    SummaryMoneyRow("إجمالي التقسيط", total, emphasized = true)
                    SummaryMoneyRow("المتبقي بعد المقدم", remaining)
                    SummaryMoneyRow("القسط الشهري التقريبي", monthlyBase, emphasized = true)
                    AqsatiText("سيتم توزيع فرق القروش تلقائياً على الأقساط حتى يساوي مجموعها المتبقي بالكامل.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            if (error.isNotBlank()) AqsatiText(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            else if (!valid) AqsatiText(
                "أكمل الحقول المطلوبة، وتأكد أن المقدم لا يتجاوز سعر البيع كاش وأن عدد الأشهر من 1 إلى 120.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(6.dp))
        }
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
            Button(
                onClick = {
                    if (!valid) {
                        error = "راجع البيانات: أدخل الأسعار والنسبة والمقدم وعدد الأشهر بشكل صحيح."
                    } else {
                        saving = true
                        error = ""
                        vm.addContract(
                            customerId = customer.id,
                            productName = product.trim(),
                            cashPricePiasters = cashValue,
                            increasePercent = percentValue!!.toDouble(),
                            downPaymentPiasters = downValue,
                            installmentCount = monthCount,
                            firstDueAt = firstDue,
                            scheduleType = "MONTHLY",
                            purchaseCostPiasters = costValue,
                            purchaseCostPaidFromCash = purchaseCostPaidFromCash,
                            onResult = { result ->
                                saving = false
                                result.onSuccess { contractId ->
                                    val selectedReminder = Calendar.getInstance().apply { timeInMillis = reminderAt }
                                    val dueDay = Calendar.getInstance().apply { timeInMillis = firstDue; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                                    val reminderDay = Calendar.getInstance().apply { timeInMillis = reminderAt; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                                    val leadDays = ((dueDay.timeInMillis - reminderDay.timeInMillis) / 86_400_000L).toInt().coerceIn(0, 30)
                                    reminderPrefs.edit()
                                        .putBoolean("commercial_reminder_enabled_contract_$contractId", reminderEnabled)
                                        .putInt("commercial_product_reminder_days_$contractId", leadDays)
                                        .putInt("commercial_product_reminder_hour_$contractId", selectedReminder.get(Calendar.HOUR_OF_DAY))
                                        .putInt("commercial_product_reminder_minute_$contractId", selectedReminder.get(Calendar.MINUTE))
                                        .putLong("commercial_reminder_at_contract_$contractId", if (reminderEnabled) reminderAt else 0L)
                                        .putBoolean("commercial_reminder_sent_contract_$contractId", false)
                                        .apply()
                                    if (reminderEnabled) com.aqsati.manager.notifications.ReminderScheduler.scheduleCustom(context, contractId, reminderAt)
                                    else com.aqsati.manager.notifications.ReminderScheduler.cancelCustom(context, contractId)
                                    onSaved()
                                }.onFailure { error = it.message ?: "تعذر حفظ العملية. حاول مرة أخرى." }
                            }
                        )
                    }
                },
                enabled = valid && !saving,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(54.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                if (saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else {
                    Icon(Icons.Rounded.CheckCircle, null)
                    Spacer(Modifier.width(8.dp))
                    AqsatiText("حفظ العملية وإنشاء الأقساط")
                }
            }
        }
    }
}

@Composable
private fun SummaryMoneyRow(label: String, amount: Long, emphasized: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        AqsatiText(label, fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal)
        AqsatiText(moneyText(amount), fontWeight = FontWeight.Bold,
            style = if (emphasized) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
    }
}

private fun parseMoneyLocal(value: String): Long = runCatching {
    java.math.BigDecimal(value.trim().replace(',', '.')).movePointRight(2)
        .setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
}.getOrDefault(0L)

@Composable
private fun CustomerDetailPanel(
    customer: CustomerEntity, vm: AqsatiViewModel, onBack: () -> Unit,
    onEdit: () -> Unit, onDelete: () -> Unit
) {
    val context = LocalContext.current
    val customerContracts by vm.observeCustomerContracts(customer.id).collectAsState(initial = emptyList())
    val allInstallments by vm.installments.collectAsState()
    val allPayments by vm.payments.collectAsState()
    val customerStatementLines = remember(customer, customerContracts, allInstallments, allPayments) {
        buildList {
            add("أقساطي — كشف حساب العميل")
            add("اسم العميل: ${customer.fullName}")
            add("تاريخ إصدار الكشف: ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date())}")
            add("")
            var customerTotal = 0L
            var customerPaid = 0L
            customerContracts.filter { it.status != "CANCELLED" }.forEachIndexed { contractIndex, contract ->
                val rows = allInstallments.filter { it.contractId == contract.id && it.status != "CANCELLED" }.sortedBy { it.dueAt }
                val paid = (contract.downPaymentPiasters + rows.sumOf { it.paidPiasters }).coerceAtMost(contract.totalInstallmentPiasters)
                val remaining = (contract.totalInstallmentPiasters - paid).coerceAtLeast(0L)
                customerTotal += contract.totalInstallmentPiasters
                customerPaid += paid
                add("المنتج ${contractIndex + 1}: ${contract.productName}")
                add("إجمالي الاتفاق: ${pdfMoneyText(contract.totalInstallmentPiasters)}")
                add("المقدم: ${pdfMoneyText(contract.downPaymentPiasters)}")
                add("إجمالي المدفوع: ${pdfMoneyText(paid)}")
                add("المتبقي: ${pdfMoneyText(remaining)}")
                add("جدول الأقساط:")
                rows.forEachIndexed { rowIndex, row ->
                    add("القسط ${rowIndex + 1} • ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(row.dueAt))} • القيمة ${pdfMoneyText(row.amountPiasters)} • المدفوع ${pdfMoneyText(row.paidPiasters)} • المتبقي ${pdfMoneyText((row.amountPiasters - row.paidPiasters).coerceAtLeast(0L))}")
                    allPayments.filter { it.installmentId == row.id }.sortedBy { it.paidAt }.forEach { payment ->
                        add("دفعة ${pdfMoneyText(payment.amountPiasters)} • ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(payment.paidAt))}${payment.receiptNumber?.let { " • إيصال $it" } ?: ""}")
                    }
                }
                add("")
            }
            add("ملخص العميل")
            add("إجمالي قيمة الاتفاقات: ${pdfMoneyText(customerTotal)}")
            add("إجمالي المدفوع: ${pdfMoneyText(customerPaid)}")
            add("إجمالي المتبقي: ${pdfMoneyText((customerTotal - customerPaid).coerceAtLeast(0L))}")
            add("")
            add("هذا الكشف لا يتضمن تكلفة الشراء أو بيانات الهوية أو الملاحظات الداخلية.")
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowForward, "رجوع") }
            AqsatiText("تفاصيل العميل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, "تعديل بيانات العميل") }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, "حذف العميل", tint = MaterialTheme.colorScheme.error) }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium, tonalElevation = 1.dp) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CustomerAvatar(customer.photoUri, customer.fullName, 82)
                        AqsatiText(customer.fullName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        AqsatiText("عميل منذ " + SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(customer.createdAt)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!customer.phone.isNullOrBlank() && !FinancialPrivacy.hidden) {
                                OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + customer.phone))) }) {
                                    Icon(Icons.Rounded.Call, null); Spacer(Modifier.width(5.dp)); AqsatiText("اتصال")
                                }
                                OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + customer.phone))) }) {
                                    Icon(Icons.Rounded.Sms, null); Spacer(Modifier.width(5.dp)); AqsatiText("رسالة")
                                }
                            }
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        AqsatiText("كشف حساب العميل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        AqsatiText("ملف مستقل يضم منتجات العميل وأقساطه ومدفوعاته، دون تكلفة الشراء أو بيانات الهوية أو الملاحظات الداخلية.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { shareAqsatiPdf(context, "aqsati-customer-${customer.id}-statement.pdf", customerStatementLines) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(7.dp)); AqsatiText("مشاركة كشف حساب العميل PDF")
                        }
                    }
                }
            }
            item {
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        AqsatiText("البيانات المسجلة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        CustomerInfoRow(Icons.Rounded.Phone, "رقم الهاتف", customer.phone)
                        CustomerInfoRow(Icons.Rounded.LocationOn, "العنوان", customer.address)
                        CustomerInfoRow(Icons.Rounded.Badge, "الرقم القومي", customer.nationalId)
                        CustomerInfoRow(Icons.Rounded.Notes, "ملاحظات", customer.notes)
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
            AqsatiText(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AqsatiText(if (FinancialPrivacy.hidden) "••••••" else value?.takeIf { it.isNotBlank() } ?: "غير مسجل")
        }
    }
}

@Composable
private fun CustomerStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            AqsatiText(label, style = MaterialTheme.typography.labelSmall)
            AqsatiText(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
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
            AqsatiText(name.trim().firstOrNull()?.toString() ?: "؟", style = MaterialTheme.typography.titleLarge,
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
        title = { AqsatiText(if (initial == null) "إضافة عميل جديد" else "تعديل بيانات العميل") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(name, { name = it; validation = "" }, label = { AqsatiText("الاسم بالكامل *") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, isError = name.isBlank())
                OutlinedTextField(phone, { phone = it }, label = { AqsatiText("رقم الهاتف") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                OutlinedTextField(address, { address = it }, label = { AqsatiText("العنوان") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(nationalId, { nationalId = it }, label = { AqsatiText("الرقم القومي") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(notes, { notes = it }, label = { AqsatiText("ملاحظات إضافية") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                AqsatiText("صورة العميل (اختيارية)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { gallery.launch("image/*") }) { Icon(Icons.Rounded.PhotoLibrary, null); Spacer(Modifier.width(4.dp)); AqsatiText("المعرض") }
                    OutlinedButton(onClick = { camera.launch(null) }) { Icon(Icons.Rounded.PhotoCamera, null); Spacer(Modifier.width(4.dp)); AqsatiText("الكاميرا") }
                    if (photoUri != null) TextButton(onClick = { photoUri = null }) { AqsatiText("إزالة") }
                }
                if (validation.isNotBlank()) AqsatiText(validation, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                AqsatiText("* الاسم فقط هو الحقل الإلزامي. باقي البيانات اختيارية ويمكن استكمالها لاحقاً.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) validation = "اكتب اسم العميل أولاً."
                else onSave(name.trim(), phone.trim(), address.trim(), nationalId.trim(), notes.trim(), photoUri)
            }, enabled = name.isNotBlank()) { AqsatiText(if (initial == null) "حفظ العميل" else "حفظ التعديلات") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } }
    )
}

private fun moneyText(piasters: Long): String = FinancialPrivacy.display(piasters)
private fun pdfMoneyText(piasters: Long): String = "%,.2f ج.م".format(Locale.US, piasters / 100.0)

@Composable
private fun ContractPhotoPickerRow(selectedUri: String?, onSelected: (String?) -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val file = File(context.filesDir, "aqsati_product_${System.currentTimeMillis()}.img")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                } ?: error("تعذر قراءة الصورة.")
                onSelected(Uri.fromFile(file).toString())
            }
        }
    }
    OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.AddPhotoAlternate, null)
        Spacer(Modifier.width(7.dp))
        AqsatiText(if (selectedUri.isNullOrBlank()) "إضافة صورة المنتج (اختياري)" else "تغيير صورة المنتج")
    }
}

@Composable
private fun ContractFinancialEditDialog(
    initial: ContractEntity, initialPurchaseCost: Long, initialFirstDueAt: Long, initialPaidSoFar: Long,
    onDismiss: () -> Unit,
    onSave: (String, String, Long, Double, Long, Int, Long, Long, Boolean, String?, Long) -> Unit
) {
    val context = LocalContext.current
    var name by remember(initial.id) { mutableStateOf(initial.productName) }
    var notes by remember(initial.id) { mutableStateOf(initial.notes.orEmpty()) }
    var photoUri by remember(initial.id) { mutableStateOf(initial.productPhotoUri) }
    var cashPrice by remember(initial.id) { mutableStateOf(String.format(Locale.US, "%.2f", initial.cashPricePiasters / 100.0)) }
    var purchaseCost by remember(initial.id) { mutableStateOf(String.format(Locale.US, "%.2f", initialPurchaseCost / 100.0)) }
    var percent by remember(initial.id) { mutableStateOf(initial.increasePercent.toString()) }
    var down by remember(initial.id) { mutableStateOf(String.format(Locale.US, "%.2f", initial.downPaymentPiasters / 100.0)) }
    var count by remember(initial.id) { mutableStateOf(initial.installmentCount.toString()) }
    var due by remember(initial.id) { mutableLongStateOf(initialFirstDueAt) }
    val reminderPrefs = remember(context) { context.getSharedPreferences("aqsati_settings", android.content.Context.MODE_PRIVATE) }
    val defaultLead = reminderPrefs.getInt("commercial_product_reminder_days_${initial.id}", reminderPrefs.getInt("commercial_reminder_days_before", 2)).coerceIn(0, 30)
    val defaultHour = reminderPrefs.getInt("commercial_product_reminder_hour_${initial.id}", reminderPrefs.getInt("commercial_reminder_hour", 9)).coerceIn(0, 23)
    val defaultMinute = reminderPrefs.getInt("commercial_product_reminder_minute_${initial.id}", reminderPrefs.getInt("commercial_reminder_minute", 0)).coerceIn(0, 59)
    var reminderAt by remember(initial.id) { mutableLongStateOf(Calendar.getInstance().apply {
        timeInMillis = initialFirstDueAt; add(Calendar.DAY_OF_YEAR, -defaultLead)
        set(Calendar.HOUR_OF_DAY, defaultHour); set(Calendar.MINUTE, defaultMinute)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis) }
    val validReminderAt = reminderAt < due && (reminderAt > System.currentTimeMillis() || due <= System.currentTimeMillis())
    var paidFromCash by remember(initial.id) { mutableStateOf(initial.purchaseCostPaidFromCash) }
    var validation by remember { mutableStateOf("") }
    val price = parseMoneyLocal(cashPrice)
    val cost = parseMoneyLocal(purchaseCost)
    val downPayment = parseMoneyLocal(down)
    val increase = percent.trim().replace(',', '.').toDoubleOrNull()
    val installmentCount = count.toIntOrNull()
    val total = if (price > 0 && downPayment in 0..price && increase != null && increase.isFinite() && increase >= 0.0) {
        runCatching {
            java.math.BigDecimal.valueOf(price - downPayment)
                .multiply(java.math.BigDecimal.ONE.add(java.math.BigDecimal.valueOf(increase).divide(java.math.BigDecimal.valueOf(100), 12, java.math.RoundingMode.HALF_UP)))
                .add(java.math.BigDecimal.valueOf(downPayment)).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
        }.getOrNull()
    } else null
    AlertDialog(onDismissRequest = onDismiss, title = { AqsatiText("تعديل اتفاق العملية بالكامل") },
        text = { Column(Modifier.heightIn(max = 570.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AqsatiText("بيانات المنتج", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(name, { name = it; validation = "" }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("اسم المنتج") })
            OutlinedTextField(notes, { notes = it }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("ملاحظات") }, minLines = 2)
            ContractPhotoPickerRow(photoUri, { photoUri = it })
            AqsatiText("الأسعار والحسابات", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(cashPrice, { cashPrice = it; validation = "" }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("سعر البيع النقدي") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(purchaseCost, { purchaseCost = it; validation = "" }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("تكلفة الشراء") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = paidFromCash, onCheckedChange = { paidFromCash = it })
                AqsatiText("تكلفة الشراء مدفوعة من الصندوق")
            }
            OutlinedTextField(percent, { percent = it; validation = "" }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("نسبة الزيادة على المتبقي بعد المقدم %") })
            OutlinedTextField(down, { down = it; validation = "" }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("مقدم العميل") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(count, { count = it; validation = "" }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("عدد الأقساط") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (total != null && installmentCount != null && installmentCount > 0) {
                AqsatiText("إجمالي الاتفاق الجديد: ${moneyText(total)}")
                AqsatiText("المتبقي بعد المقدم والتحصيلات: ${moneyText((total - downPayment - initialPaidSoFar).coerceAtLeast(0L))}")
                AqsatiText("متوسط القسط الجديد: ${moneyText((total - downPayment - initialPaidSoFar).coerceAtLeast(0L) / installmentCount)}")
            }
            AqsatiDatePickerButton("موعد أول قسط متبقٍ", due, Modifier.fillMaxWidth()) { due = it }
            AqsatiDateTimePickerButton("موعد التذكير", reminderAt, Modifier.fillMaxWidth()) { reminderAt = it }
            if (!validReminderAt) AqsatiText("اختر موعد تذكير مستقبلياً وقبل الاستحقاق.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (validation.isNotBlank()) AqsatiText(validation, color = MaterialTheme.colorScheme.error)
            AqsatiText("سيتم الحفاظ على التحصيلات السابقة وتسجيل فرق المقدم أو تكلفة الشراء كحركة تسوية في الصندوق.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } },
        confirmButton = { Button(enabled = name.isNotBlank() && price > 0L && cost > 0L && downPayment in 0..price &&
            increase != null && increase.isFinite() && increase >= 0.0 && installmentCount != null && installmentCount > 0 && validReminderAt,
            onClick = { if (increase != null && installmentCount != null) onSave(name.trim(), notes, price, increase, downPayment, installmentCount, due, cost, paidFromCash, photoUri, reminderAt) }) {
            AqsatiText("حفظ التعديلات")
        } },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } }
    )
}
@Composable
private fun ContractDetailsEditDialog(initialName: String, initialNotes: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var notes by remember(initialName) { mutableStateOf(initialNotes) }
    AlertDialog(onDismissRequest = onDismiss, title = { AqsatiText("تعديل بيانات العملية") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { AqsatiText("اسم المنتج") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, label = { AqsatiText("ملاحظات") }, minLines = 2)
        } },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name, notes) }) { AqsatiText("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } })
}

@Composable
private fun InstallmentEditDialog(
    installmentId: Long,
    initialAmount: Long,
    initialDueAt: Long,
    initialNote: String,
    initialReminderAt: Long,
    initialOverdueAt: Long,
    onDismiss: () -> Unit,
    onSave: (Long, Long, String, Long, Long) -> Unit
) {
    var amount by remember(initialDueAt) { mutableStateOf(String.format(Locale.US, "%.2f", initialAmount / 100.0)) }
    var dueAt by remember(initialDueAt) { mutableLongStateOf(initialDueAt) }
    var reminderAt by remember(initialDueAt) { mutableLongStateOf(initialReminderAt) }
    var overdueAt by remember(initialDueAt) { mutableLongStateOf(initialOverdueAt) }
    var note by remember(initialDueAt) { mutableStateOf(initialNote) }
    val validReminder = reminderAt < dueAt && (reminderAt > System.currentTimeMillis() || dueAt <= System.currentTimeMillis())
    val validOverdue = overdueAt >= dueAt + 86_400_000L && overdueAt > System.currentTimeMillis()
    AlertDialog(onDismissRequest = onDismiss, title = { AqsatiText("تعديل القسط") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(amount, { amount = it }, label = { AqsatiText("قيمة القسط بالجنيه") }, singleLine = true)
            AqsatiDatePickerButton("موعد الاستحقاق", dueAt, Modifier.fillMaxWidth()) { dueAt = it }
            AqsatiDateTimePickerButton("موعد تذكير القسط", reminderAt, Modifier.fillMaxWidth()) { reminderAt = it }
            AqsatiReminderCountdown(reminderAt, "commercial_reminder_sent_$installmentId")
            AqsatiDateTimePickerButton("موعد إشعار التأخير", overdueAt, Modifier.fillMaxWidth()) { overdueAt = it }
            AqsatiReminderCountdown(overdueAt, "commercial_overdue_sent_$installmentId")
            if (!validReminder) AqsatiText("يجب أن يكون التذكير قبل الاستحقاق وفي موعد لم يمر.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (!validOverdue) AqsatiText("يجب أن يكون إشعار التأخير بعد الاستحقاق بيوم على الأقل وفي موعد لم يمر.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(note, { note = it }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("ملاحظات القسط") }, minLines = 2)
        } },
        confirmButton = { TextButton(enabled = validReminder && validOverdue, onClick = { parseMoneyLocal(amount).takeIf { it > 0L }?.let { onSave(it, dueAt, note, reminderAt, overdueAt) } }) { AqsatiText("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } })
}

@Composable
private fun PaymentEditDialog(initialAmount: Long, initialPaidAt: Long, initialNote: String, initialReceiptNumber: String, onDismiss: () -> Unit, onSave: (Long, Long, String?, String?) -> Unit) {
    val context = LocalContext.current
    var amount by remember(initialPaidAt) { mutableStateOf(String.format(Locale.US, "%.2f", initialAmount / 100.0)) }
    var paidAt by remember(initialPaidAt) { mutableLongStateOf(initialPaidAt) }
    var note by remember(initialPaidAt) { mutableStateOf(initialNote) }
    var receiptNumber by remember(initialPaidAt) { mutableStateOf(initialReceiptNumber) }
    AlertDialog(onDismissRequest = onDismiss, title = { AqsatiText("تعديل الدفعة") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(amount, { amount = it }, label = { AqsatiText("المبلغ بالجنيه") }, singleLine = true)
            AqsatiDatePickerButton("تاريخ الدفعة", paidAt, Modifier.fillMaxWidth()) { paidAt = it }
            OutlinedTextField(note, { note = it }, label = { AqsatiText("ملاحظة") })
            OutlinedTextField(receiptNumber, { receiptNumber = it }, label = { AqsatiText("رقم الإيصال (اختياري)") }, singleLine = true)
        } },
        confirmButton = { TextButton(onClick = { parseMoneyLocal(amount).takeIf { it > 0L }?.let { onSave(it, paidAt, note.ifBlank { null }, receiptNumber.ifBlank { null }) } }) { AqsatiText("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } })
}
