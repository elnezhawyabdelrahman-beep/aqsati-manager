package com.aqsati.manager

import android.os.Bundle
import android.content.Intent
import android.app.DatePickerDialog
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.app.NotificationChannel
import android.app.PendingIntent
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.aqsati.manager.notifications.ReminderScheduler
import com.aqsati.manager.notifications.PersonalReminderScheduler
import com.aqsati.manager.notifications.NotificationInbox
import com.aqsati.manager.notifications.InboxNotification
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.ByteArrayOutputStream
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.Canvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import java.io.ByteArrayInputStream
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import com.aqsati.manager.data.AqsatiDatabase
import com.aqsati.manager.data.PersonalInstallmentsDao
import com.aqsati.manager.ui.PersonalInstallmentsPage
import com.aqsati.manager.ui.TrashPage
import com.aqsati.manager.data.CustomerEntity
import com.aqsati.manager.data.InstallmentEntity
import com.aqsati.manager.data.ContractEntity
import com.aqsati.manager.data.PaymentEntity
import com.aqsati.manager.data.ExpenseEntity
import com.aqsati.manager.data.CashEntryEntity
import com.aqsati.manager.ui.AqsatiViewModel
import com.aqsati.manager.ui.CustomerManagementPage
import com.aqsati.manager.ui.AqsatiText
import com.aqsati.manager.ui.AqsatiDatePickerButton
import com.aqsati.manager.ui.LocalAppLanguage
import com.aqsati.manager.ui.localizedAqsatiLabel
import com.aqsati.manager.security.OwnerVault
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    // Compose handles the new size/orientation without destroying the current UI composition.
    // Keeping this Activity alive preserves the active page, search, dialogs and in-progress forms.
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.getStringExtra("inbox_notification_id")?.let { id ->
            val scope = intent.getStringExtra("inbox_scope") ?: "general"
            NotificationInbox.markRead(this, scope, id)
        }
        val reminderPrefs = getSharedPreferences("aqsati_settings", MODE_PRIVATE)
        FinancialPrivacy.hidden = reminderPrefs.getBoolean("hide_financial_values", false)
        ReminderScheduler.schedule(applicationContext, reminderPrefs.getBoolean("installment_reminders", true))
        com.aqsati.manager.data.AutomaticBackupWorker.schedule(applicationContext)
        val database = Room.databaseBuilder(applicationContext, AqsatiDatabase::class.java, "aqsati.db")
            .addMigrations(AqsatiDatabase.MIGRATION_1_2, AqsatiDatabase.MIGRATION_2_3, AqsatiDatabase.MIGRATION_3_4, AqsatiDatabase.MIGRATION_4_5, AqsatiDatabase.MIGRATION_5_6).build()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AqsatiViewModel(database.aqsatiDao(), database.personalInstallmentsDao(), OwnerVault(applicationContext)) as T
        }
        setContent {
            val vm: AqsatiViewModel = viewModel(factory = factory)
            var darkMode by remember { mutableStateOf(reminderPrefs.getBoolean("dark_mode", false)) }
            var accentColor by remember { mutableIntStateOf(reminderPrefs.getInt("accent_color", 0xFF2457A6.toInt())) }
            AqsatiTheme(darkMode, accentColor) {
                AppLockGate(OwnerVault(applicationContext)) {
                AqsatiApp(vm, database, darkMode, accentColor,
                    initialContractId = intent.getLongExtra("open_contract_id", -1L).takeIf { it > 0L },
                    initialPersonalPurchaseId = intent.getLongExtra("open_personal_purchase_id", -1L).takeIf { it > 0L },
            initialInstallmentId = intent.getLongExtra("open_installment_id", -1L).takeIf { it > 0L },
            initialPersonalInstallmentId = intent.getLongExtra("open_personal_installment_id", -1L).takeIf { it > 0L },
                    onAccentColor = { color ->
                    accentColor = color
                    reminderPrefs.edit().putInt("accent_color", color).apply()
                }) { enabled ->
                    darkMode = enabled
                    reminderPrefs.edit().putBoolean("dark_mode", enabled).apply()
                }
                }
            }
        }
    }
}

@Composable
private fun AppLockGate(vault: OwnerVault, content: @Composable () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val lockPrefs = remember(context) { context.getSharedPreferences("aqsati_settings", android.content.Context.MODE_PRIVATE) }
    var lockEnabled by remember { mutableStateOf(lockPrefs.getBoolean("app_lock_enabled", vault.hasPassword())) }
    var credentialType by remember { mutableStateOf(lockPrefs.getString("app_lock_type", "pin") ?: "pin") }
    DisposableEffect(lockPrefs, vault) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "app_lock_enabled") lockEnabled = lockPrefs.getBoolean("app_lock_enabled", vault.hasPassword())
            if (key == "app_lock_type") credentialType = lockPrefs.getString("app_lock_type", "pin") ?: "pin"
        }
        lockPrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { lockPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var unlocked by remember { mutableStateOf(false) }
    LaunchedEffect(lockEnabled) { if (lockEnabled) unlocked = false }
    var credential by remember { mutableStateOf("") }
    var confirmCredential by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val setupRequired = !vault.hasPassword()

    DisposableEffect(lifecycleOwner, vault, lockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && lockEnabled && vault.hasPassword()) {
                unlocked = false
                credential = ""
                confirmCredential = ""
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!lockEnabled || unlocked) {
        content()
    } else {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(76.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
            AqsatiText(if (setupRequired) "إعداد حماية أقساطي" else "التطبيق محمي", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            AqsatiText(
                if (setupRequired) "اختر طريقة الحماية وأنشئ بياناتها. رمز PIN يقبل 4 أرقام أو أكثر."
                else "أدخل وسيلة الحماية لفتح بيانات التطبيق.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            if (setupRequired) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = credentialType == "pin", onClick = { credentialType = "pin"; credential = ""; confirmCredential = "" }, label = { AqsatiText("PIN") })
                    FilterChip(selected = credentialType == "pattern", onClick = { credentialType = "pattern"; credential = ""; confirmCredential = "" }, label = { AqsatiText("نمط") })
                    FilterChip(selected = credentialType == "password", onClick = { credentialType = "password"; credential = ""; confirmCredential = "" }, label = { AqsatiText("كلمة مرور") })
                }
            }
            Spacer(Modifier.height(12.dp))
            if (credentialType == "pattern") {
                AqsatiText("ارسم نمطًا باستخدام 4 نقاط على الأقل", style = MaterialTheme.typography.bodySmall)
                PatternLockInput(onPatternChange = { credential = it })
                if (setupRequired) {
                    AqsatiText("أعد رسم النمط للتأكيد", style = MaterialTheme.typography.bodySmall)
                    PatternLockInput(onPatternChange = { confirmCredential = it })
                }
            } else {
                OutlinedTextField(
                    value = credential,
                    onValueChange = { credential = if (credentialType == "pin") it.filter(Char::isDigit).take(12) else it.take(64); error = "" },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { AqsatiText(if (credentialType == "pin") "رمز PIN" else "كلمة المرور") }
                )
                if (setupRequired) {
                    OutlinedTextField(
                        value = confirmCredential,
                        onValueChange = { confirmCredential = if (credentialType == "pin") it.filter(Char::isDigit).take(12) else it.take(64); error = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { AqsatiText("تأكيد وسيلة الحماية") }
                    )
                }
            }
            if (error.isNotBlank()) AqsatiText(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val validLength = if (credentialType == "pattern") credential.toSet().size >= 4 else credential.length >= 4
                    if (setupRequired) {
                        if (!validLength) error = if (credentialType == "pattern") "النمط يجب أن يمر على 4 نقاط مختلفة على الأقل." else "وسيلة الحماية يجب ألا تقل عن 4 خانات."
                        else if (credential != confirmCredential) error = "بيانات التأكيد غير متطابقة."
                        else {
                            vault.setPassword(credential.toCharArray())
                            lockPrefs.edit().putString("app_lock_type", credentialType).putBoolean("app_lock_enabled", true).apply()
                            credential = ""; confirmCredential = ""; unlocked = true; error = ""
                        }
                    } else {
                        val valid = vault.verifyPassword(credential.toCharArray())
                        credential = ""
                        if (valid) { unlocked = true; error = "" }
                        else error = "بيانات الحماية غير صحيحة."
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = credential.isNotBlank() && (!setupRequired || confirmCredential.isNotBlank())
            ) { AqsatiText(if (setupRequired) "حفظ الحماية وفتح التطبيق" else "فتح التطبيق") }
        }
    }
}

@Composable
private fun PatternLockInput(onPatternChange: (String) -> Unit) {
    val selected = remember { mutableStateListOf<Int>() }
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    Canvas(
        Modifier.fillMaxWidth().height(220.dp).pointerInput(Unit) {
            fun addPoint(position: Offset) {
                val stepX = size.width / 4f
                val stepY = size.height / 4f
                val col = ((position.x / stepX) - 1f).roundToInt().coerceIn(0, 2)
                val row = ((position.y / stepY) - 1f).roundToInt().coerceIn(0, 2)
                val center = Offset(stepX * (col + 1), stepY * (row + 1))
                if ((position - center).getDistance() <= minOf(stepX, stepY) * 0.48f) {
                    val index = row * 3 + col + 1
                    if (index !in selected) selected.add(index)
                }
            }
            detectDragGestures(
                onDragStart = { selected.clear(); addPoint(it) },
                onDrag = { change, _ -> addPoint(change.position) },
                onDragEnd = { onPatternChange(selected.joinToString("")) }
            )
        }
    ) {
        val stepX = size.width / 4f
        val stepY = size.height / 4f
        val centers = (0..8).map { index -> Offset(stepX * (index % 3 + 1), stepY * (index / 3 + 1)) }
        selected.zipWithNext().forEach { (a, b) -> drawLine(primary, centers[a - 1], centers[b - 1], strokeWidth = 8f) }
        centers.forEachIndexed { index, center ->
            drawCircle(if (index + 1 in selected) primary else outline, radius = if (index + 1 in selected) 17f else 12f, center = center)
        }
    }
}
@Composable
private fun AqsatiTheme(darkMode: Boolean, accentColor: Int, content: @Composable () -> Unit) {
    val accent = Color(accentColor)
    val scheme = if (darkMode) darkColorScheme(
        primary = accent, secondary = Color(0xFFE2BD78),
        background = Color(0xFF111A18), surface = Color(0xFF1A2522),
        primaryContainer = accent.copy(alpha = 0.24f)
    ) else lightColorScheme(
        primary = accent, secondary = Color(0xFFB88A43),
        background = Color(0xFFF4F7F5), surface = Color.White,
        primaryContainer = accent.copy(alpha = 0.14f)
    )
    val shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp))
    MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
}

private enum class Page(val title: String) {
    HOME("الرئيسية"),
    CUSTOMERS("العملاء"),
    REGULAR_CUSTOMERS("العملاء المنتظمون"),
    OVERDUE_CUSTOMERS("العملاء المتأخرون"),
    CONTRACTS("عمليات التقسيط"),
    INSTALLMENTS("الأقساط"),
    CASH("الصندوق"),
    MORE("المزيد"),
    EXPENSES("المصروفات"),
    COLLECTIONS("التحصيلات"),
    REPORTS("التقارير والإحصائيات"),
    PROFITS("الأرباح"),
    RECEIPTS("العقود والإيصالات"),
    BACKUP("النسخ الاحتياطي"),
    NOTIFICATIONS("الإشعارات"),
    ACTIVITY_LOG("سجل النشاط"),
    TRASH("سلة المحذوفات"),
    PERSONAL_INSTALLMENTS("أقساطي الشخصية"),
    SETTINGS("الإعدادات")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AqsatiApp(vm: AqsatiViewModel, database: AqsatiDatabase, darkMode: Boolean, accentColor: Int,
    initialContractId: Long? = null, initialPersonalPurchaseId: Long? = null,
    initialInstallmentId: Long? = null, initialPersonalInstallmentId: Long? = null,
    onAccentColor: (Int) -> Unit, onDarkMode: (Boolean) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var generalInbox by remember { mutableStateOf(NotificationInbox.all(context, "general")) }
    var notificationPermissionGranted by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    var notificationPermissionStatus by remember { mutableStateOf(if (notificationPermissionGranted) "الإشعارات مسموح بها على الجهاز." else "الإشعارات غير مسموح بها على الجهاز.") }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationPermissionGranted = granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
        notificationPermissionStatus = if (notificationPermissionGranted) "تم السماح بالإشعارات. يمكنك ضبطها من إعدادات التطبيق." else "لم تسمح بالإشعارات؛ لن يفتح التطبيق صفحة إعداداتها."
        if (notificationPermissionGranted) context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else {
            notificationPermissionGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
            notificationPermissionStatus = if (notificationPermissionGranted) "الإشعارات مسموح بها." else "الإشعارات غير مفعلة حاليًا؛ يمكنك تشغيلها من صفحة إعدادات التطبيق."
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationPermissionGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
                notificationPermissionStatus = if (notificationPermissionGranted) "الإشعارات مسموح بها على الجهاز." else "الإشعارات غير مسموح بها على الجهاز."
                generalInbox = NotificationInbox.all(context, "general")
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val settingsPrefs = remember(context) { context.getSharedPreferences("aqsati_settings", android.content.Context.MODE_PRIVATE) }
    var page by remember { mutableStateOf(if (initialContractId != null) Page.CUSTOMERS else if (initialPersonalPurchaseId != null) Page.PERSONAL_INSTALLMENTS else Page.HOME) }
    val pageHistory = remember { mutableStateListOf<Page>() }
    var showExitConfirmation by remember { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    var showVoiceAssistant by remember { mutableStateOf(false) }
    var globalSearchQuery by remember { mutableStateOf("") }
    var selectedSearchCustomerId by remember { mutableStateOf<Long?>(null) }
    var selectedSearchContractId by remember { mutableStateOf(initialContractId) }
    var selectedSearchPaymentId by remember { mutableStateOf<Long?>(null) }
    var selectedSearchInstallmentId by remember { mutableStateOf(initialInstallmentId) }
    var language by remember { mutableStateOf(settingsPrefs.getString("language", "ar") ?: "ar") }
    var notificationsEnabled by remember { mutableStateOf(settingsPrefs.getBoolean("installment_reminders", true)) }
    var gracePeriodDays by remember { mutableIntStateOf(settingsPrefs.getInt("commercial_grace_days", 2).coerceIn(0, 7)) }
    val graceMillis = java.util.concurrent.TimeUnit.DAYS.toMillis(gracePeriodDays.toLong())
    val notificationCategories = listOf("customers", "contracts", "payments", "installments", "expenses", "cash", "personal")
    val notificationCategoryPrefs = remember { mutableStateMapOf<String, Boolean>().apply { notificationCategories.forEach { put(it, settingsPrefs.getBoolean("notify_$it", true)) } } }
    val activityLogs by vm.activityLogs.collectAsState()

    val customers by vm.customers.collectAsState()
    val contracts by vm.contracts.collectAsState()
    LaunchedEffect(initialContractId, contracts) {
        if (initialContractId != null) selectedSearchCustomerId = contracts.firstOrNull { it.id == initialContractId }?.customerId
    }
    val installments by vm.installments.collectAsState()
    val payments by vm.payments.collectAsState()
    val cashEntries by vm.cashEntries.collectAsState()
    val expenseItems by vm.expenses.collectAsState()
    val collected by vm.collected.collectAsState()
    val balances by vm.balances.collectAsState()
    val sales by vm.sales.collectAsState()
    val expenses by vm.expensesTotal.collectAsState()
    val active by vm.activeContracts.collectAsState()
    val completed by vm.completedContracts.collectAsState()
    val cashIn by vm.cashIn.collectAsState()
    val cashOut by vm.cashOut.collectAsState()
    val openingBalance by vm.openingBalance.collectAsState()
    val cashBalance = (openingBalance ?: 0L) + cashIn - cashOut
    val expectedProfit = contracts.filter { it.status != "CANCELLED" }.sumOf { contract ->
        contract.totalInstallmentPiasters - (vm.purchaseCostPiasters(contract) ?: 0L)
    }
    val realizedProfit = contracts.sumOf { contract ->
        val installmentIds = installments.filter { it.contractId == contract.id }.map { it.id }.toSet()
        val received = contract.downPaymentPiasters + payments.filter { it.installmentId in installmentIds }.sumOf { it.amountPiasters }
        val linkedExpenses = expenseItems.filter { it.contractId == contract.id }.sumOf { it.amountPiasters }
        received - (vm.purchaseCostPiasters(contract) ?: 0L) - linkedExpenses
    } - expenseItems.filter { it.contractId == null }.sumOf { it.amountPiasters }
    val todayStart = remember { Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis }
    val tomorrowStart = remember(todayStart) { Calendar.getInstance().apply { timeInMillis = todayStart; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis }
    val dueTodayCount = installments.count { it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters && it.dueAt >= todayStart && it.dueAt < tomorrowStart }
    val commercialUnreadCount = generalInbox.count { !it.isRead }
    val isCompact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
    val dashboardNow = System.currentTimeMillis()
    val regularCustomerIds = remember(customers, contracts, installments, payments, gracePeriodDays, dashboardNow) {
        customers.filter { customer ->
            val customerContractIds = contracts.filter { it.customerId == customer.id }.map { it.id }.toSet()
            val rows = installments.filter { it.contractId in customerContractIds && it.status != "CANCELLED" }
            val lateOccurrences = rows.count { row ->
                val lastPaymentAt = payments.filter { it.installmentId == row.id }.maxOfOrNull { it.paidAt }
                if (row.paidPiasters >= row.amountPiasters) {
                    lastPaymentAt != null && lastPaymentAt >= row.dueAt + graceMillis
                } else {
                    dashboardNow >= row.dueAt + graceMillis
                }
            }
            rows.isNotEmpty() && lateOccurrences < 2
        }.map { it.id }.toSet()
    }
    val overdueCustomerIds = remember(contracts, installments, gracePeriodDays, dashboardNow) {
        val overdueContractIds = installments.filter {
            it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters && it.dueAt + graceMillis <= dashboardNow
        }.map { it.contractId }.toSet()
        contracts.filter { it.id in overdueContractIds }.map { it.customerId }.toSet()
    }
    val upcomingDueLabels = remember(installments, contracts, customers) {
        installments.filter { it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters && it.dueAt >= dashboardNow }
            .sortedBy { it.dueAt }.take(4).map { row ->
                val contract = contracts.firstOrNull { it.id == row.contractId }
                val customer = customers.firstOrNull { it.id == contract?.customerId }
                "${date(row.dueAt)} • ${customer?.fullName.orEmpty()} • ${contract?.productName.orEmpty()} • ${money(row.amountPiasters - row.paidPiasters)}"
            }
    }
    val recentActivityLabels = remember(payments, contracts, installments, customers) {
        val paymentRows = payments.map { payment ->
            val installment = installments.firstOrNull { it.id == payment.installmentId }
            val contract = contracts.firstOrNull { it.id == installment?.contractId }
            Triple(payment.paidAt, "تحصيل • ${customers.firstOrNull { it.id == contract?.customerId }?.fullName.orEmpty()} • ${contract?.productName.orEmpty()}", money(payment.amountPiasters))
        }
        val contractRows = contracts.map { contract ->
            Triple(contract.createdAt, "عملية جديدة • ${customers.firstOrNull { it.id == contract.customerId }?.fullName.orEmpty()} • ${contract.productName}", money(contract.totalInstallmentPiasters))
        }
        (paymentRows + contractRows).sortedByDescending { it.first }.take(5)
            .map { "${date(it.first)} • ${it.second} • ${it.third}" }
    }

    var latestActivityId by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(activityLogs) {
        if (activityLogs.isNotEmpty()) {
            val newest = activityLogs.maxOf { it.id }
            if (latestActivityId < 0L) latestActivityId = newest
            else {
                activityLogs.filter { it.id > latestActivityId }.sortedBy { it.id }.forEach { event ->
                    if (notificationCategoryPrefs[event.category] != false && NotificationManagerCompat.from(context).areNotificationsEnabled()) postAqsatiActivityNotification(context, event.title, event.details)
                }
                latestActivityId = newest
            }
        }
        generalInbox = NotificationInbox.all(context, "general")
    }

    fun navigate(target: Page) {
        if (page != target) {
            pageHistory.add(page)
            page = target
        }
    }
    BackHandler(enabled = true) {
        when {
            drawerOpen -> drawerOpen = false
            showGlobalSearch -> showGlobalSearch = false
            pageHistory.isNotEmpty() -> page = pageHistory.removeAt(pageHistory.lastIndex)
            page != Page.HOME -> page = Page.HOME
            else -> showExitConfirmation = true
        }
    }

    CompositionLocalProvider(LocalAppLanguage provides language, LocalLayoutDirection provides if (language == "en") LayoutDirection.Ltr else LayoutDirection.Rtl) {
        val drawerState = rememberDrawerState(DrawerValue.Closed)
        val drawerScope = rememberCoroutineScope()
        LaunchedEffect(drawerOpen) {
            if (drawerOpen) drawerState.open() else drawerState.close()
        }
        val content: @Composable (Modifier) -> Unit = { shellModifier ->
            Scaffold(
                modifier = shellModifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = {
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                AqsatiText(page.title, fontWeight = FontWeight.Bold)
                                AqsatiText("إدارة أعمالك بسهولة", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        navigationIcon = {
                            if (isCompact) {
                                IconButton(onClick = { drawerOpen = true; drawerScope.launch { drawerState.open() } }) {
                                    Icon(Icons.Rounded.Menu, contentDescription = localizedAqsatiLabel("فتح القائمة"))
                                }
                            }
                        },
                        actions = {
                            if (page != Page.PERSONAL_INSTALLMENTS) {
                                IconButton(onClick = { globalSearchQuery = ""; showGlobalSearch = true }) {
                                    Icon(Icons.Rounded.Search, contentDescription = localizedAqsatiLabel("بحث شامل"))
                                }
                                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                    val hasUnread = commercialUnreadCount > 0
                                    Surface(
                                        modifier = Modifier.size(42.dp).clickable {
                                            generalInbox = NotificationInbox.all(context, "general")
                                            navigate(Page.NOTIFICATIONS)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.Transparent,
                                        border = null
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.NotificationsNone, contentDescription = localizedAqsatiLabel("إشعارات النشاط التجاري"))
                                            if (hasUnread) Surface(
                                                modifier = Modifier.align(Alignment.CenterEnd).offset(x = (-8).dp, y = (-8).dp).size(9.dp),
                                                shape = CircleShape, color = Color(0xFF22B85A)
                                            ) {}
                                        }
                                    }
                                }
                                IconButton(onClick = { navigate(Page.SETTINGS) }) {
                                    Icon(Icons.Rounded.Settings, contentDescription = localizedAqsatiLabel("إعدادات النشاط التجاري"))
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                    )
                },
                floatingActionButton = {
                    if (page != Page.PERSONAL_INSTALLMENTS) {
                        AssistantBubble(onClick = { showVoiceAssistant = true })
                    }
                }
            ) { innerPadding ->
                Box(Modifier.fillMaxSize().padding(innerPadding)) {
                AnimatedContent(
                    targetState = page,
                    transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.985f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.985f)) },
                    label = "aqsati_page_transition"
                ) { targetPage ->
                when (targetPage) {
                    Page.HOME -> HomeDashboardPage(
                        customerCount = customers.size, productCount = contracts.size, activeContracts = active, completedContracts = completed,
                        collected = collected, balances = balances, cashBalance = cashBalance,
                        salesTotal = sales, expensesTotal = expenses, expectedProfit = expectedProfit,
                        realizedProfit = realizedProfit, dueTodayCount = dueTodayCount,
                        upcomingDueLabels = upcomingDueLabels, recentActivityLabels = recentActivityLabels,
                        regularCustomers = regularCustomerIds.size, overdueCustomers = overdueCustomerIds.size,
                        onRegularCustomers = { navigate(Page.REGULAR_CUSTOMERS) },
                        onOverdueCustomers = { navigate(Page.OVERDUE_CUSTOMERS) },
                        onCustomers = { navigate(Page.CUSTOMERS) }, onContracts = { navigate(Page.CONTRACTS) },
                        onInstallments = { navigate(Page.INSTALLMENTS) }, onCash = { navigate(Page.CASH) },
                        modifier = Modifier.fillMaxSize()
                    )
                    Page.MORE -> MoreSectionsPage(modifier = Modifier.fillMaxSize(), onSelect = { navigate(it) })
                    Page.CUSTOMERS -> CustomerManagementPage(vm, modifier = Modifier.fillMaxSize(), openCustomerId = selectedSearchCustomerId, openContractId = selectedSearchContractId, openPaymentId = selectedSearchPaymentId, openInstallmentId = selectedSearchInstallmentId)
                    Page.REGULAR_CUSTOMERS -> CustomerManagementPage(vm, modifier = Modifier.fillMaxSize(), customerFilter = "regular")
                    Page.OVERDUE_CUSTOMERS -> CustomerManagementPage(vm, modifier = Modifier.fillMaxSize(), customerFilter = "overdue")
                    Page.CONTRACTS -> ContractsPage(vm)
                    Page.INSTALLMENTS -> InstallmentsPage(installments, contracts, customers, vm, gracePeriodDays)
                    Page.NOTIFICATIONS -> CommercialNotificationsPage(
                        notifications = generalInbox,
                        onOpenInstallment = { contractId, installmentId ->
                            selectedSearchCustomerId = contracts.firstOrNull { it.id == contractId }?.customerId
                            selectedSearchContractId = contractId
                            selectedSearchInstallmentId = installmentId
                            navigate(Page.CUSTOMERS)
                        },
                        onChanged = { generalInbox = NotificationInbox.all(context, "general") }
                    )
                    Page.ACTIVITY_LOG -> ActivityLogPage(activityLogs, onUndo = { vm.undoLastChange() })
                    Page.TRASH -> TrashPage(activityLogs, database.aqsatiDao(), database.personalInstallmentsDao())
                    Page.PERSONAL_INSTALLMENTS -> PersonalInstallmentsPage(database.personalInstallmentsDao(), database.aqsatiDao(), Modifier.fillMaxSize(), notificationPermissionGranted, ::requestNotificationPermission, onActivityLog = { category, details -> vm.recordExternalActivity(category, details) }, onUndoSnapshot = vm::savePersonalUndoSnapshot, initialPurchaseId = initialPersonalPurchaseId, initialInstallmentId = initialPersonalInstallmentId)
                    Page.CASH -> CashPage(cashIn, cashOut, cashBalance, openingBalance, vm::setOpeningBalance,
                        customers, contracts, installments, payments, expenseItems, cashEntries, vm)
                    Page.COLLECTIONS -> CollectionCenterPage(vm, gracePeriodDays)
                    Page.EXPENSES -> ExpensesPage(vm,
                        onOpenCustomer = { customerId -> selectedSearchCustomerId = customerId; selectedSearchContractId = null; navigate(Page.CUSTOMERS) },
                        onOpenContract = { contract -> selectedSearchCustomerId = contract.customerId; selectedSearchContractId = contract.id; navigate(Page.CUSTOMERS) })
                    Page.REPORTS -> ReportsPage(vm)
                    Page.PROFITS -> ProfitsPage(vm,
                        onOpenCustomer = { customerId -> selectedSearchCustomerId = customerId; selectedSearchContractId = null; navigate(Page.CUSTOMERS) },
                        onOpenContract = { contract -> selectedSearchCustomerId = contract.customerId; selectedSearchContractId = contract.id; navigate(Page.CUSTOMERS) })
                    Page.RECEIPTS -> ReceiptsPage(contracts, customers, installments, payments)
                    Page.SETTINGS, Page.BACKUP -> SettingsPage(vm, database.personalInstallmentsDao(), language, notificationsEnabled, darkMode, accentColor, notificationPermissionGranted, notificationPermissionStatus, notificationCategoryPrefs, gracePeriodDays, onGracePeriodDays = { days -> val next = days.coerceIn(0, 7); if (next != gracePeriodDays) vm.recordExternalActivity("settings", "تعديل فترة السماح", "تم ضبط فترة السماح إلى $next يوم."); gracePeriodDays = next; settingsPrefs.edit().putInt("commercial_grace_days", gracePeriodDays).apply() }, onNotificationCategory = { key, enabled -> notificationCategoryPrefs[key] = enabled; settingsPrefs.edit().putBoolean("notify_$key", enabled).apply(); vm.recordExternalActivity("settings", "تغيير نوع إشعار", "$key: ${if (enabled) "مفعّل" else "متوقف"}.") }, onRequestNotificationPermission = ::requestNotificationPermission, onAccentColor = { color -> onAccentColor(color); vm.recordExternalActivity("settings", "تغيير لون التطبيق", "تم تغيير لون الواجهة.") }, onLanguage = { language = it; settingsPrefs.edit().putString("language", it).apply(); vm.recordExternalActivity("settings", "تغيير لغة التطبيق", "تم اختيار اللغة: $it.") }, onNotifications = { enabled -> notificationsEnabled = enabled; settingsPrefs.edit().putBoolean("installment_reminders", enabled).apply(); ReminderScheduler.schedule(context.applicationContext, enabled); vm.recordExternalActivity("settings", "تغيير التذكيرات", if (enabled) "تم تفعيل تذكيرات الأقساط." else "تم إيقاف تذكيرات الأقساط.") }, onDarkMode = { enabled -> onDarkMode(enabled); vm.recordExternalActivity("settings", "تغيير المظهر", if (enabled) "تم تفعيل الوضع الليلي." else "تم تفعيل الوضع الفاتح.") })
                    else -> EmptySectionPage(title = targetPage.title, modifier = Modifier.fillMaxSize())
                }
                }
                }
            }
        }

        if (isCompact) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = true,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.fillMaxHeight().fillMaxWidth(0.86f).widthIn(max = 292.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        SidebarContent(
                            selected = page,
                            compact = true,
                            onSelect = { navigate(it); drawerOpen = false }
                        )
                    }
                }
            ) { content(Modifier) }
        } else {
            Row(Modifier.fillMaxSize()) {
                PermanentSidebar(selected = page, onSelect = { navigate(it) })
                content(Modifier.weight(1f))
            }
        }
    }

    if (showVoiceAssistant) {
        val now = System.currentTimeMillis()
        val dayStart = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dayEnd = Calendar.getInstance().apply { timeInMillis = dayStart; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        val unpaidRows = installments.filter { it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters }
        val overdueRows = unpaidRows.filter { it.dueAt + graceMillis <= now }
        val todayRows = unpaidRows.filter { it.dueAt >= dayStart && it.dueAt < dayEnd }
        AssistantDialog(
            vm = vm,
            customers = customers,
            contracts = contracts,
            installments = installments,
            payments = payments,
            expenseItems = expenseItems,
            onDismiss = { showVoiceAssistant = false },
            onNavigate = { target -> navigate(target); showVoiceAssistant = false },
            onOpenRecord = { customerId, contractId, installmentId ->
                selectedSearchCustomerId = customerId
                selectedSearchContractId = contractId
                selectedSearchInstallmentId = installmentId
                navigate(Page.CUSTOMERS)
                showVoiceAssistant = false
            },
            customerCount = customers.size,
            contractCount = contracts.size,
            overdueCount = overdueRows.size,
            todayCount = todayRows.size,
            remainingCount = unpaidRows.size,
            activeCount = active,
            completedCount = completed,
            collectedAmount = collected,
            salesAmount = sales,
            expensesAmount = expenses,
            expectedProfitAmount = expectedProfit,
            realizedProfitAmount = realizedProfit,
            cashBalance = cashBalance,
            graceMillis = graceMillis
        )
    }

    if (showGlobalSearch) {
        val query = globalSearchQuery.trim()
        val customerMatches = if (query.isBlank()) emptyList() else customers.filter {
            it.fullName.contains(query, ignoreCase = true) ||
                (it.phone?.contains(query, ignoreCase = true) == true) ||
                (it.nationalId?.contains(query, ignoreCase = true) == true)
        }.take(8)
        val contractMatches = if (query.isBlank()) emptyList() else contracts.filter {
            it.productName.contains(query, ignoreCase = true) ||
                customers.firstOrNull { customer -> customer.id == it.customerId }?.fullName?.contains(query, ignoreCase = true) == true
        }.take(8)
        val paymentMatches = if (query.isBlank()) emptyList() else payments.filter {
            (it.receiptNumber?.contains(query, ignoreCase = true) == true) ||
                (it.note?.contains(query, ignoreCase = true) == true) || it.id.toString() == query
        }.take(8)
        val installmentMatches = if (query.isBlank()) emptyList() else installments.filter {
            it.id.toString() == query || (it.note?.contains(query, ignoreCase = true) == true)
        }.take(8)
        val expenseMatches = if (query.isBlank()) emptyList() else expenseItems.filter {
            it.title.contains(query, ignoreCase = true) || it.category.contains(query, ignoreCase = true) ||
                (it.note?.contains(query, ignoreCase = true) == true)
        }.take(8)
        val cashMatches = if (query.isBlank()) emptyList() else cashEntries.filter {
            it.title.contains(query, ignoreCase = true) || (it.note?.contains(query, ignoreCase = true) == true) || it.id.toString() == query
        }.take(8)
        CompositionLocalProvider(LocalAppLanguage provides language, LocalLayoutDirection provides if (language == "en") LayoutDirection.Ltr else LayoutDirection.Rtl) {
        AlertDialog(
            onDismissRequest = { showGlobalSearch = false },
            title = { AqsatiText("البحث الشامل") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = globalSearchQuery,
                        onValueChange = { globalSearchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { AqsatiText("اسم عميل أو هاتف أو منتج أو رقم إيصال") },
                        trailingIcon = { Icon(Icons.Rounded.Search, null) }
                    )
                    if (query.isNotBlank()) {
                        AqsatiText("العملاء (" + customerMatches.size + ")", fontWeight = FontWeight.Bold)
                        customerMatches.forEach { customer ->
                            TextButton(
                                onClick = { selectedSearchCustomerId = customer.id; showGlobalSearch = false; navigate(Page.CUSTOMERS) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    AqsatiText(customer.fullName)
                                    AqsatiText(if (FinancialPrivacy.hidden) "••••••" else customer.phone.orEmpty(), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        AqsatiText("المنتجات وعمليات التقسيط (" + contractMatches.size + ")", fontWeight = FontWeight.Bold)
                        contractMatches.forEach { contract ->
                            TextButton(
                                onClick = { selectedSearchCustomerId = contract.customerId; selectedSearchContractId = contract.id; selectedSearchPaymentId = null; showGlobalSearch = false; navigate(Page.CUSTOMERS) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    AqsatiText(contract.productName)
                                    AqsatiText(customers.firstOrNull { it.id == contract.customerId }?.fullName.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        AqsatiText("الإيصالات والتحصيلات (" + paymentMatches.size + ")", fontWeight = FontWeight.Bold)
                        paymentMatches.forEach { payment ->
                            TextButton(
                                onClick = {
                                    val installment = installments.firstOrNull { row -> payments.any { it.id == payment.id && it.installmentId == row.id } }
                                    selectedSearchCustomerId = contracts.firstOrNull { it.id == installment?.contractId }?.customerId
                                    selectedSearchContractId = installment?.contractId
                                    selectedSearchPaymentId = payment.id
                                    showGlobalSearch = false
                                    navigate(Page.CUSTOMERS)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                AqsatiText("إيصال " + (payment.receiptNumber ?: "PAY-" + payment.id) + " • " + money(payment.amountPiasters))
                            }
                        }
                        AqsatiText("الأقساط (${installmentMatches.size})", fontWeight = FontWeight.Bold)
                        installmentMatches.forEach { row ->
                            val contract = contracts.firstOrNull { it.id == row.contractId }
                            TextButton(onClick = { showGlobalSearch = false; navigate(Page.INSTALLMENTS) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    AqsatiText("قسط #${row.id} • ${money(row.amountPiasters)}")
                                    AqsatiText("${contract?.productName.orEmpty()} • ${date(row.dueAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        AqsatiText("المصروفات (${expenseMatches.size})", fontWeight = FontWeight.Bold)
                        expenseMatches.forEach { item ->
                            TextButton(onClick = { showGlobalSearch = false; navigate(Page.EXPENSES) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    AqsatiText(item.title + " • " + money(item.amountPiasters))
                                    AqsatiText(item.category + " • " + date(item.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        AqsatiText("حركات الصندوق (${cashMatches.size})", fontWeight = FontWeight.Bold)
                        cashMatches.forEach { item ->
                            TextButton(onClick = { showGlobalSearch = false; navigate(Page.CASH) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    AqsatiText(item.title + " • " + money(item.amountPiasters))
                                    AqsatiText((if (item.direction == "IN") "وارد" else "صادر") + " • " + date(item.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (customerMatches.isEmpty() && contractMatches.isEmpty() && paymentMatches.isEmpty() && installmentMatches.isEmpty() && expenseMatches.isEmpty() && cashMatches.isEmpty()) {
                            EmptyState("لا توجد نتائج مطابقة", "جرّب اسم العميل أو رقم الهاتف أو المنتج أو القسط أو المصروف أو حركة الصندوق أو رقم الإيصال.")
                        }
                    } else {
                        AqsatiText("ابحث في العملاء والمنتجات والعمليات والأقساط والتحصيلات والمصروفات وحركات الصندوق.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showGlobalSearch = false }) { AqsatiText("إغلاق") } }
        )
        }
    }
    if (showExitConfirmation) {
        AlertDialog(
            onDismissRequest = { showExitConfirmation = false },
            title = { AqsatiText(if (language == "en") "Exit Aqsati?" else "الخروج من تطبيق أقساطي؟", fontWeight = FontWeight.Bold) },
            text = { AqsatiText(if (language == "en") "You are on the home page. Press Exit again to close the app." else "أنت الآن في الصفحة الرئيسية. هل تريد الخروج من التطبيق؟") },
            confirmButton = {
                TextButton(onClick = {
                    showExitConfirmation = false
                    (context as? ComponentActivity)?.finish()
                }) { AqsatiText(if (language == "en") "Exit" else "خروج") }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmation = false }) {
                    AqsatiText(if (language == "en") "Stay" else "إلغاء")
                }
            }
        )
    }
}

@Composable
private fun ActivityLogPage(events: List<com.aqsati.manager.data.ActivityLogEntity>, onUndo: () -> Unit = {}) {
    val visibleEvents = events.filter { it.category != "trash_commercial" && it.category != "trash_personal" }
    val undoWindowMillis = 48L * 60L * 60L * 1000L
    val now = System.currentTimeMillis()
    val latestUndoId = visibleEvents.maxByOrNull { it.id }?.takeIf {
        (it.category == "undo_snapshot" || it.category == "undo_snapshot_personal") &&
            now - it.createdAt <= undoWindowMillis
    }?.id
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        AqsatiText("سجل نشاط التطبيق", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        AqsatiText("كل الإضافات والتعديلات والتحصيلات والحركات المسجلة تظهر هنا مرتبة من الأحدث.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        if (visibleEvents.isEmpty()) EmptyState("السجل فارغ حاليًا", "ستظهر هنا الأحداث الجديدة التي تتم داخل التطبيق.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(visibleEvents, key = { it.id }) { event ->
                Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) { Icon(when(event.category) { "customers" -> Icons.Rounded.Person; "contracts" -> Icons.Rounded.Description; "payments" -> Icons.Rounded.Payments; "expenses" -> Icons.Rounded.ReceiptLong; "cash" -> Icons.Rounded.AccountBalance; "personal" -> Icons.Rounded.ShoppingBag; else -> Icons.Rounded.History }, null, Modifier.padding(10.dp), tint = MaterialTheme.colorScheme.primary) }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            AqsatiText(event.title, fontWeight = FontWeight.Bold)
                            if (event.category == "undo_snapshot" || event.category == "undo_snapshot_personal") {
                                val stillValid = now - event.createdAt <= undoWindowMillis
                                AqsatiText(
                                    if (stillValid) "تم حفظ نسخة قبل هذا الإجراء. التراجع متاح لمدة 48 ساعة، بشرط عدم تنفيذ إجراء آخر بعده."
                                    else "انتهت مهلة التراجع عن هذا الإجراء بعد مرور 48 ساعة.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (stillValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline
                                )
                            } else if (event.details.isNotBlank()) AqsatiText(event.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AqsatiText("${date(event.createdAt)} • ${SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(event.createdAt))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                            if (event.id == latestUndoId) {
                                OutlinedButton(onClick = onUndo, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Undo, null); Spacer(Modifier.width(6.dp)); AqsatiText("التراجع عن آخر تعديل") }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun postAqsatiActivityNotification(context: android.content.Context, title: String, details: String) {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
    val channelId = "aqsati_activity_events"
    val manager = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(channelId, "نشاط تطبيق أقساطي", NotificationManager.IMPORTANCE_DEFAULT))
    val cleanedTitle = title.takeIf { it.isNotBlank() && !it.contains('{') && !it.contains("ID", ignoreCase = true) }
        ?: "تنبيه من أقساطي"
    val technicalPayload = details.contains('{') || details.contains('}') || details.contains("ID ", ignoreCase = true) ||
        details.contains("null", ignoreCase = true) || details.contains("payload", ignoreCase = true) ||
        details.contains("notification", ignoreCase = true) || details.contains("json", ignoreCase = true)
    val body = if (details.isBlank() || technicalPayload) {
        "تم تنفيذ إجراء جديد داخل تطبيق أقساطي. افتح التطبيق للاطلاع على التفاصيل."
    } else {
        details.replace(Regex("\\b[A-Za-z_]{2,}\\b"), "")
            .replace(Regex("[{}\\[\\]\\\"=,:;]+"), " ")
            .replace(Regex("\\s+"), " ").trim()
            .takeIf { it.isNotBlank() } ?: "تم تنفيذ إجراء جديد داخل تطبيق أقساطي."
    }
    NotificationInbox.add(context, "general", "activity_${System.currentTimeMillis()}", cleanedTitle, body)
    val notification = NotificationCompat.Builder(context, channelId).setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(cleanedTitle).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true).build()
    NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
}

@Composable
private fun CommercialNotificationsPage(
    notifications: List<InboxNotification>,
    onOpenInstallment: (Long, Long?) -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val dateTimeFormat = remember { SimpleDateFormat("yyyy/MM/dd • h:mm a", Locale("ar", "EG")) }
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    val allIds = notifications.map { it.id }.toSet()
    Column(
        Modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                AqsatiText("إشعارات النشاط التجاري", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                AqsatiText("التذكيرات والتنبيهات الخاصة بعملاء النشاط التجاري فقط.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { selecting = !selecting; selectedIds = emptySet() }) {
                AqsatiText(if (selecting) "إلغاء التحديد" else "تحديد")
            }
        }
        if (notifications.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { NotificationInbox.markAllRead(context, "general"); onChanged() },
                    modifier = Modifier.weight(1f),
                    enabled = notifications.any { !it.isRead }
                ) { AqsatiText("تحديد الكل كمقروء") }
                OutlinedButton(
                    onClick = { confirmDeleteAll = true },
                    modifier = Modifier.weight(1f)
                ) { AqsatiText("حذف الكل") }
            }
            if (selecting) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { selectedIds = if (selectedIds.containsAll(allIds)) emptySet() else allIds },
                        modifier = Modifier.weight(1f)
                    ) { AqsatiText("تحديد الكل") }
                    Button(
                        onClick = { confirmDeleteSelected = true },
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { AqsatiText("حذف المحدد (${selectedIds.size})") }
                }
            }
        }
        if (notifications.isEmpty()) {
            EmptyState("لا توجد إشعارات", "ستظهر هنا تذكيرات الأقساط والتنبيهات الجديدة.")
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                notifications.sortedByDescending { it.receivedAt }.forEach { item ->
                    val kind = when {
                        item.id.contains("overdue", ignoreCase = true) -> "تأخير قسط"
                        item.id.startsWith("commercial_before_") || item.id.startsWith("commercial_due_") -> "تذكير قسط"
                        item.id.startsWith("activity_") -> "نشاط التطبيق"
                        else -> "تنبيه من أقساطي"
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFE5E7EB)),
                        shape = MaterialTheme.shapes.medium,
                        border = if (!item.isRead) androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF22B85A)) else null
                    ) {
                        Column(
                            Modifier.fillMaxWidth().clickable {
                                NotificationInbox.markRead(context, "general", item.id)
                                onChanged()
                            }.padding(13.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (selecting) {
                                    Checkbox(
                                        checked = item.id in selectedIds,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + item.id else selectedIds - item.id
                                        }
                                    )
                                } else if (!item.isRead) {
                                    Surface(shape = CircleShape, color = Color(0xFF2EAD63), modifier = Modifier.size(8.dp)) {}
                                }
                                Column(Modifier.weight(1f).padding(start = 7.dp)) {
                                    AqsatiText(item.title, fontWeight = FontWeight.Bold)
                                    AqsatiText(kind, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                }
                                AqsatiText(
                                    dateTimeFormat.format(Date(item.receivedAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(onClick = { pendingDeleteId = item.id }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الإشعار", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                            AqsatiText(item.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                AqsatiText(if (item.isRead) "مقروء" else "غير مقروء", style = MaterialTheme.typography.labelSmall,
                                    color = if (item.isRead) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF2EAD63), fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f))
                                if (item.contractId != null) {
                                    TextButton(onClick = {
                                        NotificationInbox.markRead(context, "general", item.id)
                                        onChanged()
                                        onOpenInstallment(item.contractId, item.installmentId)
                                    }) { AqsatiText("التفاصيل") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (pendingDeleteId != null) AlertDialog(
        onDismissRequest = { pendingDeleteId = null },
        title = { AqsatiText("تأكيد حذف الإشعار") },
        text = { AqsatiText("هل أنت متأكد أنك تريد حذف هذا الإشعار؟") },
        confirmButton = {
            TextButton(onClick = {
                val id = pendingDeleteId
                if (id != null) NotificationInbox.delete(context, "general", id)
                pendingDeleteId = null
                if (id != null) selectedIds = selectedIds - id
                onChanged()
            }) { AqsatiText("تأكيد الحذف", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { pendingDeleteId = null }) { AqsatiText("إلغاء") } }
    )
    if (confirmDeleteAll) AlertDialog(
        onDismissRequest = { confirmDeleteAll = false },
        title = { AqsatiText("حذف كل الإشعارات؟") },
        text = { AqsatiText("سيتم حذف جميع إشعارات النشاط التجاري فقط. لن تتأثر إشعارات أقساطي الشخصية.") },
        confirmButton = {
            TextButton(onClick = { NotificationInbox.deleteAll(context, "general"); selectedIds = emptySet(); selecting = false; confirmDeleteAll = false; onChanged() }) {
                AqsatiText("تأكيد الحذف", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { AqsatiText("إلغاء") } }
    )
    if (confirmDeleteSelected) AlertDialog(
        onDismissRequest = { confirmDeleteSelected = false },
        title = { AqsatiText("حذف الإشعارات المحددة؟") },
        text = { AqsatiText("سيتم حذف ${selectedIds.size} إشعار من إشعارات النشاط التجاري فقط.") },
        confirmButton = {
            TextButton(onClick = { NotificationInbox.deleteMany(context, "general", selectedIds); selectedIds = emptySet(); selecting = false; confirmDeleteSelected = false; onChanged() }) {
                AqsatiText("تأكيد الحذف", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDeleteSelected = false }) { AqsatiText("إلغاء") } }
    )
}

@Composable
private fun HomeDashboardPage(
    customerCount: Int, productCount: Int, activeContracts: Int, completedContracts: Int,
    collected: Long, balances: Long, cashBalance: Long,
    salesTotal: Long, expensesTotal: Long, expectedProfit: Long, realizedProfit: Long, dueTodayCount: Int,
    upcomingDueLabels: List<String>, recentActivityLabels: List<String>,
    regularCustomers: Int, overdueCustomers: Int,
    onRegularCustomers: () -> Unit, onOverdueCustomers: () -> Unit,
    onCustomers: () -> Unit, onContracts: () -> Unit,
    onInstallments: () -> Unit, onCash: () -> Unit,
    modifier: Modifier = Modifier.fillMaxSize()
) {
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = Color(0xFF2457A6),
                shadowElevation = 3.dp
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            AqsatiText("مرحباً بك في أقساطي", color = Color.White,
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                            AqsatiText("ملخص نشاطك المالي في مكان واحد", color = Color(0xFFD6EAE4),
                                style = MaterialTheme.typography.bodyMedium)
                        }
                        Surface(shape = MaterialTheme.shapes.medium, color = Color(0x33FFFFFF)) {
                            Icon(Icons.Rounded.AccountBalanceWallet, null,
                                Modifier.padding(13.dp).size(30.dp), tint = Color.White)
                        }
                    }
                    HorizontalDivider(color = Color(0x55FFFFFF))
                    AqsatiText("الرصيد الحالي في الصندوق", color = Color(0xFFD6EAE4), style = MaterialTheme.typography.labelMedium)
                    AqsatiText(money(cashBalance), color = Color.White, style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AqsatiText("أهم الأرقام", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DashboardMetric("العملاء", customerCount.toString(), Icons.Rounded.PeopleAlt, Modifier.weight(1f))
                    DashboardMetric("المنتجات", productCount.toString(), Icons.Rounded.Inventory2, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DashboardMetric("عمليات نشطة", activeContracts.toString(), Icons.Rounded.Description, Modifier.weight(1f))
                    DashboardMetric("مستحق اليوم", dueTodayCount.toString(), Icons.Rounded.Today, Modifier.weight(1f))
                }
                DashboardMetric("عمليات مكتملة", completedContracts.toString(), Icons.Rounded.TaskAlt, Modifier.fillMaxWidth())
            }
        }
        item {
            AqsatiText("متابعة العملاء", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DashboardStatusAction("عملاء منتظمون", regularCustomers, "ملتزمون بمواعيد السداد",
                    Color(0xFFE5F3EA), Color(0xFF247A45), onRegularCustomers, Modifier.weight(1f))
                DashboardStatusAction("عملاء متأخرون", overdueCustomers, "لديهم أقساط متأخرة",
                    Color(0xFFFCE8E8), Color(0xFFB3261E), onOverdueCustomers, Modifier.weight(1f))
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AqsatiText("إجراءات سريعة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    AqsatiText("اختصارات مستقلة للمهام اليومية، بعيدًا عن مؤشرات وتقارير النشاط.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashboardAction("العملاء", Icons.Rounded.PeopleAlt, onCustomers, Modifier.weight(1f))
                        DashboardAction("عمليات التقسيط", Icons.Rounded.Description, onContracts, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashboardAction("متابعة الأقساط", Icons.Rounded.CalendarMonth, onInstallments, Modifier.weight(1f))
                        DashboardAction("الصندوق", Icons.Rounded.AccountBalanceWallet, onCash, Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            AqsatiText("المؤشرات المالية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            DashboardMetric("إجمالي التحصيلات", money(collected), Icons.Rounded.Payments, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            DashboardMetric("المتبقي على العملاء", money(balances), Icons.Rounded.AccountBalance, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DashboardMetric("قيمة المبيعات", money(salesTotal), Icons.Rounded.TrendingUp, Modifier.weight(1f))
                DashboardMetric("إجمالي المصروفات", money(expensesTotal), Icons.Rounded.ReceiptLong, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DashboardMetric("الربح المتوقع", money(expectedProfit), Icons.Rounded.ShowChart, Modifier.weight(1f))
                DashboardMetric("الربح المحقق", money(realizedProfit), Icons.Rounded.Payments, Modifier.weight(1f))
            }
        }
        item {
            AqsatiText("أقرب الاستحقاقات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (upcomingDueLabels.isEmpty()) {
                AqsatiText("لا توجد أقساط قادمة مسجلة حالياً.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else upcomingDueLabels.forEach { line ->
                Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Event, null, tint = MaterialTheme.colorScheme.primary)
                        AqsatiText(line, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        item {
            AqsatiText("آخر العمليات والتحصيلات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (recentActivityLabels.isEmpty()) {
                AqsatiText("لا توجد عمليات أو تحصيلات مسجلة بعد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else recentActivityLabels.forEach { line ->
                Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.primary)
                        AqsatiText(line, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        item {
            AqsatiText("كل الأرقام المعروضة مرتبطة بالبيانات المسجلة داخل التطبيق.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DashboardMetric(
    label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier
) {
    val tint = when {
        label.contains("مصروف") || label.contains("متأخر") -> Color(0xFFFFF1E8)
        label.contains("ربح") || label.contains("تحصيل") -> Color(0xFFE8F4EE)
        label.contains("متبقي") || label.contains("مستحق") -> Color(0xFFFFF6DF)
        else -> Color(0xFFEAF1FA)
    }
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = tint, tonalElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = MaterialTheme.shapes.medium, color = Color.White.copy(alpha = 0.78f)) {
                    Icon(icon, null, Modifier.padding(10.dp).size(23.dp), tint = Color(0xFF365B55))
                }
                Spacer(Modifier.weight(1f))
                AqsatiText(label, style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF52615C), fontWeight = FontWeight.SemiBold)
            }
            AqsatiText(value, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold, color = Color(0xFF20332D))
        }
    }
}

@Composable
private fun DashboardStatusAction(
    title: String, count: Int, subtitle: String, background: Color, foreground: Color,
    onClick: () -> Unit, modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = background,
        tonalElevation = 1.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            AqsatiText(title, color = foreground, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            AqsatiText(count.toString(), color = foreground, fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.headlineMedium)
            AqsatiText(subtitle, color = foreground, style = MaterialTheme.typography.labelSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                AqsatiText("عرض العملاء", color = foreground, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelMedium)
                Icon(Icons.Rounded.ChevronLeft, null, tint = foreground)
            }
        }
    }
}

@Composable
private fun DashboardAction(
    label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    Surface(modifier.clickable(onClick = onClick), shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            AqsatiText(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermanentSidebar(selected: Page, onSelect: (Page) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxHeight().width(258.dp),
        color = Color.White,
        shadowElevation = 2.dp
    ) {
        SidebarContent(selected = selected, compact = false, onSelect = onSelect)
    }
}

@Composable
private fun SidebarContent(selected: Page, compact: Boolean, onSelect: (Page) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = Color(0xFFE8F0FF)) {
                Icon(Icons.Rounded.AccountBalanceWallet, null,
                    Modifier.padding(12.dp).size(27.dp), tint = Color(0xFF2457A6))
            }
            Column {
                AqsatiText("أقساطي", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold, color = Color(0xFF2457A6))
                AqsatiText("AQSATI MANAGER", style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8A9692))
            }
        }
        HorizontalDivider(color = Color(0xFFEFF2F1))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            AqsatiText("القائمة الرئيسية", Modifier.padding(start = 14.dp, top = 4.dp, bottom = 6.dp),
                style = MaterialTheme.typography.labelMedium, color = Color(0xFF89938F))
            val mainItems = listOf(
                Page.HOME, Page.CUSTOMERS, Page.CONTRACTS,
                Page.INSTALLMENTS, Page.CASH, Page.EXPENSES, Page.PROFITS
            )
            mainItems.forEach { item ->
                SidebarItem(item, selected == item) { onSelect(item) }
            }
            Spacer(Modifier.height(8.dp))
            SidebarItem(Page.MORE, selected == Page.MORE) { onSelect(Page.MORE) }
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = Color(0xFFEFF2F1))
            SidebarItem(Page.PERSONAL_INSTALLMENTS, selected == Page.PERSONAL_INSTALLMENTS) { onSelect(Page.PERSONAL_INSTALLMENTS) }
        }
        HorizontalDivider(color = Color(0xFFEFF2F1))
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SidebarItem(Page.SETTINGS, selected == Page.SETTINGS) { onSelect(Page.SETTINGS) }
        }
    }
}

@Composable
private fun SidebarItem(page: Page, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val icon = when (page) {
        Page.HOME -> Icons.Rounded.Dashboard
        Page.CUSTOMERS -> Icons.Rounded.PeopleAlt
        Page.CONTRACTS -> Icons.Rounded.Description
        Page.INSTALLMENTS -> Icons.Rounded.CalendarMonth
        Page.CASH -> Icons.Rounded.AccountBalance
        Page.EXPENSES -> Icons.Rounded.ReceiptLong
        Page.PROFITS -> Icons.Rounded.TrendingUp
        Page.MORE -> Icons.Rounded.GridView
        Page.PERSONAL_INSTALLMENTS -> Icons.Rounded.ShoppingBag
        Page.SETTINGS -> Icons.Rounded.Settings
        else -> Icons.Rounded.Circle
    }
    NavigationDrawerItem(
        modifier = modifier.fillMaxWidth(),
        icon = { Icon(icon, contentDescription = null) },
        label = { AqsatiText(page.title, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
        selected = selected,
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = Color(0xFFE8F0FF),
            selectedIconColor = Color(0xFF2457A6),
            selectedTextColor = Color(0xFF2457A6),
            unselectedIconColor = Color(0xFF7D8985),
            unselectedTextColor = Color(0xFF34413D)
        )
    )
}

@Composable
private fun MoreSectionsPage(modifier: Modifier = Modifier, onSelect: (Page) -> Unit) {
    val extraPages = listOf(
        Page.COLLECTIONS, Page.REPORTS,
        Page.RECEIPTS, Page.BACKUP, Page.NOTIFICATIONS, Page.ACTIVITY_LOG, Page.TRASH
    )
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AqsatiText("أقسام إضافية", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        AqsatiText("كل الأدوات الإضافية مجمعة هنا للوصول إليها بسهولة.",
            style = MaterialTheme.typography.bodyMedium, color = Color(0xFF89938F))
        extraPages.chunked(2).forEach { rowPages ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowPages.forEach { item ->
                    Surface(
                        modifier = Modifier.weight(1f).height(112.dp).clickable { onSelect(item) },
                        shape = MaterialTheme.shapes.medium,
                        color = Color.White,
                        shadowElevation = 1.dp
                    ) {
                        Column(
                            Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Icon(
                                when (item) {
                                    Page.PERSONAL_INSTALLMENTS -> Icons.Rounded.ShoppingBag
                                    Page.EXPENSES -> Icons.Rounded.Payments
                                    Page.COLLECTIONS -> Icons.Rounded.PriceCheck
                                    Page.REPORTS -> Icons.Rounded.BarChart
                                    Page.PROFITS -> Icons.Rounded.TrendingUp
                                    Page.RECEIPTS -> Icons.Rounded.ReceiptLong
                                    Page.BACKUP -> Icons.Rounded.Backup
                                    Page.ACTIVITY_LOG -> Icons.Rounded.History
                                    Page.TRASH -> Icons.Rounded.DeleteSweep
                                    else -> Icons.Rounded.Notifications
                                },
                                contentDescription = null,
                                tint = Color(0xFF2457A6)
                            )
                            AqsatiText(item.title, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (rowPages.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EmptySectionPage(title: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(22.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(shape = MaterialTheme.shapes.medium, color = Color.White, shadowElevation = 1.dp) {
                Icon(Icons.Rounded.Construction, null, Modifier.padding(24.dp).size(42.dp),
                    tint = Color(0xFF2457A6))
            }
            AqsatiText(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            AqsatiText("هذا القسم جاهز للتصميم وسيتم إضافة محتواه في المرحلة التالية",
                style = MaterialTheme.typography.bodyMedium, color = Color(0xFF89938F))
        }
    }
}

@Composable
private fun Dashboard(
    customers: Int, sales: Long, collected: Long, balances: Long, cash: Long, profit: String,
    activeCustomers: Int, overdueCustomers: Int, activeContracts: Int, completedContracts: Int,
    completedInstallments: Int, remainingInstallments: Int, expenses: Long
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { AqsatiText("ملخص نشاطك المالي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("إجمالي عمليات التقسيط", money(sales), Modifier.weight(1f))
                MetricCard("إجمالي المحصل", money(collected), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("المتبقي لدى العملاء", money(balances), Modifier.weight(1f))
                MetricCard("النقدية بالصندوق", money(cash), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("الربح التقديري", profit, Modifier.weight(1f))
                MetricCard("المصروفات", money(expenses), Modifier.weight(1f))
            }
        }
        item { AqsatiText("مؤشرات العملاء والعقود", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("إجمالي العملاء", customers.toString(), Modifier.weight(1f))
                MetricCard("عملاء نشطون", activeCustomers.toString(), Modifier.weight(1f))
                MetricCard("عملاء متأخرون", overdueCustomers.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("عقود نشطة", activeContracts.toString(), Modifier.weight(1f))
                MetricCard("عقود مكتملة", completedContracts.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("أقساط مكتملة", completedInstallments.toString(), Modifier.weight(1f))
                MetricCard("أقساط متبقية", remainingInstallments.toString(), Modifier.weight(1f))
            }
        }
        item { AqsatiText("الأرباح هنا تقديرية من بيانات التكلفة المسجلة؛ يلزم استكمال مراجعة محاسبية قبل اعتمادها كتقرير نهائي.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun MetricCard(title: String, value: String, modifier: Modifier = Modifier) {
    val palette = MaterialTheme.colorScheme
    val tone = when {
        title.contains("متأخر") || title.contains("المصروف") || title.contains("الخارج") -> palette.errorContainer
        title.contains("الربح") || title.contains("المحقق") -> palette.secondaryContainer
        title.contains("المتبقي") -> palette.tertiaryContainer
        title.contains("الصندوق") || title.contains("الداخل") || title.contains("المحصل") -> palette.primaryContainer
        else -> palette.surfaceVariant
    }
    Surface(modifier, color = tone.copy(alpha = 0.72f), contentColor = MaterialTheme.colorScheme.onSurface, shape = MaterialTheme.shapes.medium, tonalElevation = 2.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            AqsatiText(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AqsatiText(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun CustomersPage(customers: List<CustomerEntity>, onOpen: (CustomerEntity) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (customers.isEmpty()) item { EmptyState("لا يوجد عملاء بعد", "أضف أول عميل لبدء تسجيل عمليات التقسيط") }
        items(customers, key = { it.id }) { customer ->
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth().clickable { onOpen(customer) }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(Icons.Rounded.Person, null, Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        AqsatiText(customer.fullName, fontWeight = FontWeight.Bold)
                        AqsatiText(if (FinancialPrivacy.hidden) "••••••" else customer.phone ?: "لا يوجد رقم هاتف", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronLeft, null)
                }
            }
        }
    }
}

@Composable
private fun CustomerDetails(customer: CustomerEntity, vm: AqsatiViewModel, onAddContract: () -> Unit) {
    val contracts by vm.observeCustomerContracts(customer.id).collectAsState(initial = emptyList())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AqsatiText(customer.fullName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    AqsatiText("الهاتف: ${if (FinancialPrivacy.hidden) "••••••" else customer.phone ?: "غير مسجل"}")
                    AqsatiText("العنوان: ${if (FinancialPrivacy.hidden) "••••••" else customer.address ?: "غير مسجل"}")
                    AqsatiText("الرقم القومي: ${if (FinancialPrivacy.hidden) "••••••" else customer.nationalId ?: "غير مسجل"}")
                    if (!customer.notes.isNullOrBlank()) AqsatiText("ملاحظات: ${if (FinancialPrivacy.hidden) "••••••" else customer.notes}")
                }
            }
        }
        item { Button(onClick = onAddContract, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); AqsatiText("إضافة منتج / عملية تقسيط") } }
        item { AqsatiText("عمليات العميل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        if (contracts.isEmpty()) item { EmptyState("لا توجد عمليات", "يمكنك إضافة أكثر من منتج لهذا العميل") }
        items(contracts, key = { it.id }) { contract ->
            InfoCard(contract.productName, "سعر التقسيط: ${money(contract.totalInstallmentPiasters)}", "المقدم: ${money(contract.downPaymentPiasters)}")
        }
    }
}

@Composable
private fun ContractsPage(vm: AqsatiViewModel) {
    val contracts by vm.contracts.collectAsState()
    val customers by vm.customers.collectAsState()
    val installments by vm.installments.collectAsState()
    var editing by remember { mutableStateOf<com.aqsati.manager.data.ContractEntity?>(null) }
    var cancelling by remember { mutableStateOf<com.aqsati.manager.data.ContractEntity?>(null) }
    var settling by remember { mutableStateOf<com.aqsati.manager.data.ContractEntity?>(null) }
    var feedback by remember { mutableStateOf("") }
    val context = LocalContext.current

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (feedback.isNotBlank()) item {
            AqsatiText(feedback, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        if (contracts.isEmpty()) item { EmptyState("لا توجد عمليات تقسيط", "أضف عميلاً ثم سجل منتجاً جديداً") }
        items(contracts, key = { it.id }) { contract ->
            val customer = customers.firstOrNull { it.id == contract.customerId }?.fullName ?: "عميل غير معروف"
            val rows = installments.filter { it.contractId == contract.id }
            val remaining = rows.sumOf { (it.amountPiasters - it.paidPiasters).coerceAtLeast(0L) }
            val paid = rows.sumOf { it.paidPiasters }
            val isCancelled = contract.status == "CANCELLED"
            val isCompleted = contract.status == "COMPLETED"
            Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium, shadowElevation = 1.dp) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            AqsatiText(contract.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            AqsatiText(customer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AqsatiText(when { isCancelled -> "ملغاة"; isCompleted -> "مكتملة"; else -> "نشطة" },
                            color = when { isCancelled -> MaterialTheme.colorScheme.error; isCompleted -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.tertiary },
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        InstallmentSummaryChip("إجمالي التقسيط", money(contract.totalInstallmentPiasters), Modifier.weight(1f))
                        InstallmentSummaryChip("المقدم", money(contract.downPaymentPiasters), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        InstallmentSummaryChip("المحصل", money(paid), Modifier.weight(1f))
                        InstallmentSummaryChip("المتبقي", money(remaining), Modifier.weight(1f), remaining > 0)
                    }
                    if (!isCancelled && !isCompleted) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { editing = contract }) {
                                Icon(Icons.Rounded.Edit, null); Spacer(Modifier.width(4.dp)); AqsatiText("تعديل")
                            }
                            val firstRemaining = rows.filter { it.paidPiasters < it.amountPiasters }.minByOrNull { it.dueAt }
                            if (firstRemaining != null) {
                                AqsatiDatePickerButton("إعادة جدولة", firstRemaining.dueAt, Modifier.weight(1f)) { due ->
                                    vm.rescheduleRemainingInstallments(contract.id, due, "MONTHLY") { result ->
                                        feedback = result.fold(
                                            { "تم تحديث مواعيد ${it} قسط متبقٍ." },
                                            { "تعذرت إعادة الجدولة: ${it.message ?: "خطأ"}" }
                                        )
                                    }
                                }
                            } else {
                                OutlinedButton(onClick = { feedback = "لا توجد أقساط متبقية لإعادة الجدولة." }) {
                                    AqsatiText("إعادة جدولة")
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { settling = contract }, enabled = remaining > 0) {
                                Icon(Icons.Rounded.Payments, null); Spacer(Modifier.width(4.dp)); AqsatiText("سداد مبكر")
                            }
                            TextButton(onClick = { cancelling = contract }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                                Icon(Icons.Rounded.Cancel, null); Spacer(Modifier.width(4.dp)); AqsatiText("إلغاء العملية")
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { contract ->
        val contractRows = installments.filter { it.contractId == contract.id && it.status != "CANCELLED" }
        val fullyPaidCount = contractRows.count { it.paidPiasters >= it.amountPiasters }
        val firstOpenDue = contractRows.filter { it.paidPiasters < it.amountPiasters }.minByOrNull { it.dueAt }?.dueAt
        var productName by remember(contract.id) { mutableStateOf(contract.productName) }
        var notes by remember(contract.id) { mutableStateOf(contract.notes.orEmpty()) }
        var cashPrice by remember(contract.id) { mutableStateOf(String.format(Locale.US, "%.2f", contract.cashPricePiasters / 100.0)) }
        var purchaseCost by remember(contract.id) { mutableStateOf(String.format(Locale.US, "%.2f", (vm.purchaseCostPiasters(contract) ?: 0L) / 100.0)) }
        var purchaseCostPaidFromCash by remember(contract.id) { mutableStateOf(contract.purchaseCostPaidFromCash) }
        var percent by remember(contract.id) { mutableStateOf(contract.increasePercent.toString()) }
        var down by remember(contract.id) { mutableStateOf(String.format(Locale.US, "%.2f", contract.downPaymentPiasters / 100.0)) }
        var count by remember(contract.id) { mutableStateOf(contract.installmentCount.toString()) }
        var manualAmount by remember(contract.id) { mutableStateOf("") }
        var firstDueAt by remember(contract.id) { mutableLongStateOf(firstOpenDue ?: contract.firstDueAt) }
        var saving by remember(contract.id) { mutableStateOf(false) }
        var validation by remember(contract.id) { mutableStateOf("") }
        val pricePiasters = parseMoney(cashPrice)
        val percentValue = percent.trim().replace(',', '.').toDoubleOrNull()
        val downPiasters = parseMoney(down)
        val purchaseCostPiasters = parseMoney(purchaseCost)
        val countValue = count.toIntOrNull()
        val manualPiasters = if (manualAmount.isBlank()) null else parseMoney(manualAmount)
        val previewTotal = if (percentValue != null && percentValue.isFinite() && percentValue >= 0.0 && pricePiasters > 0L && downPiasters in 0L..pricePiasters) {
            runCatching {
                java.math.BigDecimal.valueOf(pricePiasters - downPiasters)
                    .multiply(java.math.BigDecimal.ONE.add(java.math.BigDecimal.valueOf(percentValue).divide(java.math.BigDecimal.valueOf(100), 12, java.math.RoundingMode.HALF_UP)))
                    .add(java.math.BigDecimal.valueOf(downPiasters))
                    .setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
            }.getOrNull()
        } else null
        val contextForEdit = LocalContext.current
        AlertDialog(
            onDismissRequest = { if (!saving) editing = null },
            title = { AqsatiText("تعديل الشروط المالية للعملية") },
            text = {
                Column(
                    Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    OutlinedTextField(productName, { productName = it; validation = "" }, label = { AqsatiText("اسم المنتج") }, singleLine = true)
                    OutlinedTextField(notes, { notes = it }, label = { AqsatiText("ملاحظات العملية") }, minLines = 2)
                    OutlinedTextField(cashPrice, { cashPrice = it; validation = "" }, label = { AqsatiText("سعر البيع النقدي بالجنيه") }, singleLine = true)
                    OutlinedTextField(purchaseCost, { purchaseCost = it; validation = "" }, label = { AqsatiText("تكلفة شراء المنتج بالجنيه") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = purchaseCostPaidFromCash, onCheckedChange = { purchaseCostPaidFromCash = it })
                        Column(Modifier.weight(1f)) {
                            AqsatiText("تم دفع تكلفة الشراء من الصندوق")
                            AqsatiText("عند التغيير سيُسجل التطبيق حركة تسوية تلقائية في الصندوق.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    OutlinedTextField(percent, { percent = it; validation = "" }, label = { AqsatiText("نسبة الزيادة على المتبقي بعد المقدم %") }, singleLine = true)
                    OutlinedTextField(down, { down = it; validation = "" }, label = { AqsatiText("المقدم بالجنيه") }, supportingText = { AqsatiText("فرق المقدم الجديد سيُسجل كتحصيل أو رد نقدي تلقائيًا.") }, singleLine = true)
                    OutlinedTextField(count, { count = it; validation = "" }, label = { AqsatiText("إجمالي عدد الأقساط") }, singleLine = true)
                    OutlinedTextField(
                        manualAmount,
                        { manualAmount = it; validation = "" },
                        label = { AqsatiText("قيمة القسط بالجنيه (اختياري)") },
                        supportingText = { AqsatiText("اتركه فارغاً للتوزيع التلقائي، وآخر قسط يستوعب فرق التقريب.") },
                        singleLine = true
                    )
                    AqsatiDatePickerButton("موعد أول قسط متبقٍ", firstDueAt, Modifier.fillMaxWidth()) { firstDueAt = it }
                    if (previewTotal != null && countValue != null && countValue > fullyPaidCount && downPiasters <= previewTotal) {
                        val previewRemaining = previewTotal - downPiasters -
                            contractRows.sumOf { it.paidPiasters }
                        AqsatiText("إجمالي التقسيط الجديد: ${money(previewTotal)}")
                        AqsatiText("عدد الأقساط المكتملة سابقاً: $fullyPaidCount")
                        AqsatiText("المتبقي بعد التحصيلات السابقة: ${money(previewRemaining.coerceAtLeast(0L))}")
                        AqsatiText("عدد الأقساط التي سيعاد توزيعها: ${(countValue - fullyPaidCount).coerceAtLeast(0)}")
                    }
                    AqsatiText("سيظل سجل كل دفعة سابقة كما هو، وسيتم إعادة توزيع المتبقي على أقساط شهرية فقط.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (validation.isNotBlank()) AqsatiText(validation, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving && productName.isNotBlank() && pricePiasters > 0L && percentValue != null && percentValue.isFinite() &&
                        percentValue >= 0.0 && downPiasters in 0L..pricePiasters && purchaseCostPiasters > 0L && countValue != null && countValue > 0 &&
                        (manualAmount.isBlank() || (manualPiasters != null && manualPiasters > 0L)),
                    onClick = {
                        saving = true
                        vm.reviseContractFinancials(
                            contractId = contract.id,
                            productName = productName,
                            notes = notes,
                            cashPricePiasters = pricePiasters,
                            increasePercent = percentValue!!,
                            downPaymentPiasters = downPiasters,
                            installmentCount = countValue!!,
                            firstDueAt = firstDueAt,
                            scheduleType = "MONTHLY",
                            manualInstallmentPiasters = manualPiasters,
                            newPurchaseCostPiasters = purchaseCostPiasters,
                            purchaseCostPaidFromCash = purchaseCostPaidFromCash
                        ) { result ->
                            saving = false
                            result.fold(
                                {
                                    feedback = "تم تحديث الشروط المالية وجدول الأقساط. سجل التحصيلات السابقة محفوظ."
                                    editing = null
                                },
                                { validation = it.message ?: "تعذر تعديل العملية." }
                            )
                        }
                    }
                ) { AqsatiText(if (saving) "جارٍ الحفظ..." else "حفظ التعديلات") }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }, enabled = !saving) { AqsatiText("إلغاء") }
            }
        )
    }

    cancelling?.let { contract ->
        AlertDialog(
            onDismissRequest = { cancelling = null },
            title = { AqsatiText("إلغاء عملية التقسيط") },
            text = { AqsatiText("سيتم إلغاء الأقساط غير المدفوعة مع الاحتفاظ بالعملية والتحصيلات السابقة في السجل. هل تريد المتابعة؟") },
            confirmButton = {
                Button(onClick = {
                    vm.cancelContract(contract.id) { result ->
                        feedback = result.fold(
                            { if (it) "تم إلغاء العملية مع الاحتفاظ بسجلها." else "لم يتم الإلغاء؛ ربما العملية مكتملة أو ملغاة بالفعل." },
                            { "تعذر إلغاء العملية: ${it.message ?: "خطأ"}" }
                        )
                    }
                    cancelling = null
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("تأكيد الإلغاء") }
            },
            dismissButton = { TextButton(onClick = { cancelling = null }) { AqsatiText("رجوع") } }
        )
    }

    settling?.let { contract ->
        val remaining = installments.filter { it.contractId == contract.id }.sumOf { (it.amountPiasters - it.paidPiasters).coerceAtLeast(0L) }
        AlertDialog(
            onDismissRequest = { settling = null },
            title = { AqsatiText("السداد المبكر") },
            text = { AqsatiText("سيتم تسجيل سداد كامل المبلغ المتبقي ${money(remaining)} وتحديث جميع الأقساط غير المكتملة إلى مدفوعة، مع الاحتفاظ بسجل التحصيلات السابقة.") },
            confirmButton = {
                Button(onClick = {
                    vm.settleContractEarly(contract.id) { result ->
                        feedback = result.fold(
                            { "تم تسجيل السداد المبكر بمبلغ ${money(it)} وإغلاق العملية." },
                            { "تعذر إتمام السداد: ${it.message ?: "خطأ"}" }
                        )
                    }
                    settling = null
                }) { AqsatiText("تأكيد السداد") }
            },
            dismissButton = { TextButton(onClick = { settling = null }) { AqsatiText("إلغاء") } }
        )
    }
}


@Composable
private fun CollectionCenterPage(vm: AqsatiViewModel, gracePeriodDays: Int) {
    val installments by vm.installments.collectAsState()
    val contracts by vm.contracts.collectAsState()
    val customers by vm.customers.collectAsState()
    var filter by remember { mutableStateOf("الكل") }
    var paying by remember { mutableStateOf<InstallmentEntity?>(null) }
    var message by remember { mutableStateOf("") }
    val now = System.currentTimeMillis()
    val todayStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val tomorrowStart = todayStart + java.util.concurrent.TimeUnit.DAYS.toMillis(1)
    val grace = java.util.concurrent.TimeUnit.DAYS.toMillis(gracePeriodDays.coerceIn(0, 7).toLong())
    val openRows = installments.filter { it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters }
    val overdueRows = openRows.filter { it.dueAt + grace < now }
    val todayRows = openRows.filter { it.dueAt >= todayStart && it.dueAt < tomorrowStart }
    val weekEnd = todayStart + java.util.concurrent.TimeUnit.DAYS.toMillis(7)
    val upcomingRows = openRows.filter { it.dueAt >= tomorrowStart && it.dueAt < weekEnd }
    val visibleRows = when (filter) {
        "المتأخرة" -> overdueRows
        "مستحقة اليوم" -> todayRows
        "القادمة" -> upcomingRows
        else -> openRows
    }.sortedBy { it.dueAt }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            AqsatiText("مركز التحصيل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            AqsatiText("تابع الأقساط المستحقة والمتأخرة وسجّل التحصيل مباشرة من كل قسط.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InstallmentSummaryChip("إجمالي المتبقي", money(openRows.sumOf { it.amountPiasters - it.paidPiasters }), Modifier.weight(1f))
                InstallmentSummaryChip("متأخرة", overdueRows.size.toString(), Modifier.weight(1f), overdueRows.isNotEmpty())
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InstallmentSummaryChip("مستحقة اليوم", todayRows.size.toString(), Modifier.weight(1f), todayRows.isNotEmpty())
                InstallmentSummaryChip("خلال 7 أيام", upcomingRows.size.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("الكل", "المتأخرة", "مستحقة اليوم", "القادمة").forEach { option ->
                    FilterChip(selected = filter == option, onClick = { filter = option }, label = { AqsatiText(option, maxLines = 1) })
                }
            }
        }
        if (visibleRows.isEmpty()) item {
            EmptyState("لا توجد أقساط في هذا التصنيف", "جرّب اختيار تصنيف آخر أو راجع الأقساط المسجلة.")
        }
        items(visibleRows, key = { "collection-" + it.id }) { row ->
            val contract = contracts.firstOrNull { it.id == row.contractId }
            val customer = customers.firstOrNull { it.id == contract?.customerId }
            val remaining = (row.amountPiasters - row.paidPiasters).coerceAtLeast(0L)
            val isLate = row.dueAt + grace < now
            val isPartial = row.paidPiasters > 0L
            val index = installments.filter { it.contractId == row.contractId && it.status != "CANCELLED" }
                .sortedBy { it.dueAt }.indexOfFirst { it.id == row.id } + 1
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = if (isLate) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                    else if (isPartial) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.38f)
                    else MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            AqsatiText(customer?.fullName ?: "عميل غير معروف", fontWeight = FontWeight.Bold)
                            AqsatiText(contract?.productName ?: "عملية غير معروفة", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AqsatiText(if (isLate) "متأخر" else if (isPartial) "مدفوع جزئياً" else "مستحق", color = if (isLate) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        AqsatiText("القسط $index • ${date(row.dueAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AqsatiText("المتبقي: ${money(remaining)}", fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InstallmentSummaryChip("قيمة القسط", money(row.amountPiasters), Modifier.weight(1f))
                        InstallmentSummaryChip("المدفوع", money(row.paidPiasters), Modifier.weight(1f))
                    }
                    Button(onClick = { paying = row }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Payments, null); Spacer(Modifier.width(7.dp)); AqsatiText("تسجيل تحصيل")
                    }
                }
            }
        }
        if (message.isNotBlank()) item { AqsatiText(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
    }
    paying?.let { row ->
        PaymentDialog(row, onDismiss = { paying = null }, onSave = { amount, _ ->
            vm.recordContractPayment(row.contractId, amount, row.id) { result ->
                message = result.fold({ "تم تسجيل التحصيل: $it" }, { "تعذر تسجيل التحصيل: ${it.message ?: "خطأ غير معروف"}" })
            }
            paying = null
        })
    }
}

@Composable
private fun InstallmentsPage(
    installments: List<InstallmentEntity>,
    contracts: List<com.aqsati.manager.data.ContractEntity>,
    customers: List<CustomerEntity>,
    vm: AqsatiViewModel,
    gracePeriodDays: Int
) {
    val activeRows = installments.filter { it.status != "CANCELLED" }
    val graceMillis = java.util.concurrent.TimeUnit.DAYS.toMillis(gracePeriodDays.coerceIn(0, 7).toLong())
    val payments by vm.payments.collectAsState()
    var contractId by remember { mutableStateOf<Long?>(null) }
    var detailRow by remember { mutableStateOf<InstallmentEntity?>(null) }
    var payingRow by remember { mutableStateOf<InstallmentEntity?>(null) }
    var feedback by remember { mutableStateOf("") }
    val contract = contracts.firstOrNull { it.id == contractId }
    val rows = activeRows.filter { it.contractId == contractId }.sortedBy { it.dueAt }
    val now = System.currentTimeMillis()
    val context = LocalContext.current

    if (contract == null) {
        val grouped = activeRows.groupBy { it.contractId }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                AqsatiText("الأقساط", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AqsatiText("كل عملية في بطاقة مستقلة. افتح العملية لمراجعة أقساطها واحداً واحداً.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (grouped.isEmpty()) item { EmptyState("لا توجد أقساط", "ستظهر العمليات هنا بعد إضافة منتجات بالتقسيط للعملاء.") }
            items(contracts.filter { grouped.containsKey(it.id) }, key = { it.id }) { item ->
                val list = grouped[item.id].orEmpty().sortedBy { it.dueAt }
                val paid = list.sumOf { it.paidPiasters }
                val total = list.sumOf { it.amountPiasters }
                val left = (total - paid).coerceAtLeast(0L)
                val completed = list.count { it.paidPiasters >= it.amountPiasters }
                val progressPercent = if (total <= 0L) 0 else ((paid.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                val overdue = list.count { it.paidPiasters < it.amountPiasters && it.dueAt + graceMillis <= now }
                val customerName = customers.firstOrNull { it.id == item.customerId }?.fullName ?: "عميل غير معروف"
                Surface(Modifier.fillMaxWidth().clickable { contractId = item.id },
                    shape = MaterialTheme.shapes.large, color = if (overdue > 0) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.34f) else if (left == 0L) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.34f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f), tonalElevation = 2.dp) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                AqsatiText(item.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                AqsatiText(customerName, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                            AqsatiText("$progressPercent٪", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = localizedAqsatiLabel("عرض التفاصيل"), tint = MaterialTheme.colorScheme.primary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InstallmentSummaryChip("عدد الأقساط", list.size.toString(), Modifier.weight(1f))
                            InstallmentSummaryChip("المدفوع", completed.toString() + " / " + list.size, Modifier.weight(1f))
                            InstallmentSummaryChip("المتأخر", overdue.toString(), Modifier.weight(1f), overdue > 0)
                        }
                        AqsatiText("تم دفع ${money(paid)} من أصل ${money(total)} • ${completed} من ${list.size} أقساط",
                            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        LinearProgressIndicator(progress = { if (total == 0L) 0f else (paid.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                AqsatiText("المتبقي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                AqsatiText(money(left), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            AqsatiText("فتح جدول الأقساط", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { contractId = null; detailRow = null }) { Icon(Icons.Rounded.ArrowForward, contentDescription = localizedAqsatiLabel("رجوع")) }
                Column(Modifier.weight(1f)) {
                    AqsatiText("جدول الأقساط", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    AqsatiText(contract.productName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val customerName = customers.firstOrNull { it.id == contract.customerId }?.fullName ?: "عميل غير معروف"
            val total = rows.sumOf { it.amountPiasters }
            val paid = rows.sumOf { it.paidPiasters }
            val left = (total - paid).coerceAtLeast(0L)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InstallmentSummaryChip("العميل", customerName, Modifier.weight(1f))
                InstallmentSummaryChip("المتبقي", money(left), Modifier.weight(1f))
            }
            if (feedback.isNotBlank()) AqsatiText(feedback, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.primary)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AqsatiText("ملخص العملية", fontWeight = FontWeight.Bold)
                            AqsatiText("إجمالي الأقساط: " + money(total))
                            AqsatiText("المحصل: " + money(paid))
                            AqsatiText("المتبقي: " + money(left), fontWeight = FontWeight.Bold)
                            LinearProgressIndicator(progress = { if (total == 0L) 0f else (paid.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                if (rows.isEmpty()) item { EmptyState("لا توجد أقساط", "لا يوجد جدول أقساط نشط لهذه العملية.") }
                itemsIndexed(rows, key = { _, row -> row.id }) { index, row ->
                    val due = (row.amountPiasters - row.paidPiasters).coerceAtLeast(0L)
                    val isPaid = due == 0L
                    val overdue = !isPaid && row.dueAt + graceMillis <= now
                    val partial = !isPaid && row.paidPiasters > 0L
                    val statusColor = when {
                        isPaid -> Color(0xFF247A45)
                        partial -> Color(0xFFB77900)
                        else -> Color(0xFFB3261E)
                    }
                    val statusSurface = when {
                        isPaid -> Color(0xFFE5F3EA)
                        partial -> Color(0xFFFFF4D6)
                        else -> Color(0xFFFCE8E8)
                    }
                    Surface(Modifier.fillMaxWidth().clickable { detailRow = row },
                        shape = MaterialTheme.shapes.medium, color = statusSurface, tonalElevation = 1.dp) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                                    AqsatiText((index + 1).toString(), Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    AqsatiText("القسط " + (index + 1), fontWeight = FontWeight.Bold)
                                    AqsatiText("الاستحقاق: " + date(row.dueAt), style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                AqsatiText(
                                    if (isPaid) "مدفوع" else if (partial) "مدفوع جزئياً" else "غير مدفوع",
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                InstallmentSummaryChip("قيمة القسط", money(row.amountPiasters), Modifier.weight(1f))
                                InstallmentSummaryChip("المدفوع", money(row.paidPiasters), Modifier.weight(1f))
                                InstallmentSummaryChip("المتبقي", money(due), Modifier.weight(1f))
                            }
                            if (!isPaid) Button(onClick = { payingRow = row }, modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = statusColor)) {
                                Icon(Icons.Rounded.Payments, null); Spacer(Modifier.width(6.dp)); AqsatiText("تسجيل تحصيل لهذا القسط")
                            } else AqsatiText("اضغط لعرض تفاصيل القسط والتحصيلات", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    detailRow?.let { row ->
        val history = payments.filter { it.installmentId == row.id }.sortedByDescending { it.paidAt }
        AlertDialog(
            onDismissRequest = { detailRow = null },
            title = { AqsatiText("تفاصيل القسط " + (rows.indexOfFirst { it.id == row.id } + 1)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AqsatiText("موعد الاستحقاق: " + date(row.dueAt))
                    AqsatiText("قيمة القسط: " + money(row.amountPiasters))
                    AqsatiText("المدفوع: " + money(row.paidPiasters))
                    AqsatiText("المتبقي: " + money((row.amountPiasters - row.paidPiasters).coerceAtLeast(0L)), fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    AqsatiText("سجل التحصيلات", fontWeight = FontWeight.Bold)
                    if (history.isEmpty()) AqsatiText("لا توجد تحصيلات مسجلة لهذا القسط.")
                    history.forEach { payment ->
                        AqsatiText(money(payment.amountPiasters) + " — " + SimpleDateFormat("yyyy/MM/dd - hh:mm a", Locale.getDefault()).format(Date(payment.paidAt)))
                        payment.note?.takeIf { it.isNotBlank() }?.let { AqsatiText(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AqsatiDatePickerButton("تعديل موعد الاستحقاق", row.dueAt) { newDate ->
                        vm.rescheduleInstallment(row.id, newDate)
                        detailRow = null
                        feedback = "تم تحديث موعد استحقاق القسط."
                    }
                    if (row.paidPiasters < row.amountPiasters) {
                        Button(onClick = { detailRow = null; payingRow = row }) { AqsatiText("تسجيل تحصيل") }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { detailRow = null }) { AqsatiText("إغلاق") } }
        )
    }
    payingRow?.let { row ->
        PaymentDialog(row, onDismiss = { payingRow = null }, onSave = { amount, _ ->
            vm.recordContractPayment(row.contractId, amount, row.id) { result ->
                feedback = result.fold({ "تم تسجيل التحصيل: " + it }, { "تعذر تسجيل التحصيل: " + (it.message ?: "خطأ غير معروف") })
            }
            payingRow = null
        })
    }
}

@Composable
private fun InstallmentSummaryChip(label: String, value: String, modifier: Modifier = Modifier, isAlert: Boolean = false) {
    Surface(modifier, shape = MaterialTheme.shapes.medium,
        color = if (isAlert) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            AqsatiText(label, style = MaterialTheme.typography.labelSmall,
                color = if (isAlert) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1)
            AqsatiText(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1,
                color = if (isAlert) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface)
        }
    }
}

private data class CashMovementUi(
    val id: String, val at: Long, val title: String, val amount: Long,
    val direction: String, val customer: String, val product: String, val note: String
)

@Composable
private fun CashPage(
    inTotal: Long, outTotal: Long, balance: Long, openingBalance: Long?,
    onSetOpeningBalance: (Long, (Result<Unit>) -> Unit) -> Unit,
    customers: List<CustomerEntity>, contracts: List<ContractEntity>,
    installments: List<InstallmentEntity>, payments: List<PaymentEntity>,
    expenses: List<ExpenseEntity>, cashEntries: List<CashEntryEntity>, vm: AqsatiViewModel
) {
    var showOpeningDialog by remember { mutableStateOf(false) }
    var showCashDialog by remember { mutableStateOf(false) }
    var showReconcileDialog by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var editingCashEntry by remember { mutableStateOf<CashEntryEntity?>(null) }
    var deletingCashEntry by remember { mutableStateOf<CashEntryEntity?>(null) }
    var selectingCashEntries by remember { mutableStateOf(false) }
    var selectedCashEntryIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBulkCashDelete by remember { mutableStateOf(false) }
    val orderedContracts = contracts.sortedWith(
        compareBy<ContractEntity> { customers.firstOrNull { customer -> customer.id == it.customerId }?.fullName.orEmpty().lowercase(Locale.ROOT) }
            .thenByDescending { it.createdAt }
    )
    fun contractIn(c: ContractEntity): Long {
        val ids = installments.filter { it.contractId == c.id }.map { it.id }.toSet()
        return cashEntries.filter { it.contractId == c.id && it.direction == "IN" }.sumOf { it.amountPiasters } +
            payments.filter { it.installmentId in ids }.sumOf { it.amountPiasters }
    }
    val history = buildList {
        cashEntries.forEach { entry ->
            add(CashMovementUi("cash-${entry.id}", entry.createdAt, entry.title, entry.amountPiasters,
                entry.direction, customers.firstOrNull { it.id == entry.customerId }?.fullName.orEmpty(),
                contracts.firstOrNull { it.id == entry.contractId }?.productName.orEmpty(), entry.note.orEmpty()))
        }
        payments.forEach { payment ->
            val installment = installments.firstOrNull { it.id == payment.installmentId }
            val contract = contracts.firstOrNull { it.id == installment?.contractId }
            add(CashMovementUi("payment-${payment.id}", payment.paidAt, "تحصيل قسط", payment.amountPiasters,
                "IN", customers.firstOrNull { it.id == contract?.customerId }?.fullName.orEmpty(),
                contract?.productName.orEmpty(), payment.note.orEmpty()))
        }
        expenses.filter { it.paidFromCash }.forEach { expense ->
            add(CashMovementUi("expense-${expense.id}", expense.createdAt, expense.title, expense.amountPiasters,
                "OUT", customers.firstOrNull { it.id == expense.customerId }?.fullName.orEmpty(),
                contracts.firstOrNull { it.id == expense.contractId }?.productName.orEmpty(), expense.note.orEmpty()))
        }
        contracts.filter { contract ->
            contract.purchaseCostPaidFromCash && cashEntries.none {
                it.contractId == contract.id && it.direction == "OUT" && it.title == "تكلفة شراء المنتج"
            }
        }.forEach { contract ->
            // Compatibility display for contracts created before purchase costs became ledger entries.
            val cost = vm.purchaseCostPiasters(contract) ?: 0L
            if (cost > 0L) add(CashMovementUi("purchase-${contract.id}", contract.createdAt, "تكلفة شراء المنتج", cost,
                "OUT", customers.firstOrNull { it.id == contract.customerId }?.fullName.orEmpty(), contract.productName, ""))
        }
    }.sortedByDescending { it.at }
    fun contractOut(c: ContractEntity): Long =
        (if (c.purchaseCostPaidFromCash && cashEntries.none {
            it.contractId == c.id && it.direction == "OUT" && it.title == "تكلفة شراء المنتج"
        }) (vm.purchaseCostPiasters(c) ?: 0L) else 0L) +
        expenses.filter { it.contractId == c.id && it.paidFromCash }.sumOf { it.amountPiasters } +
        cashEntries.filter { it.contractId == c.id && it.direction == "OUT" }.sumOf { it.amountPiasters }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AqsatiText("إجمالي الصندوق", fontWeight = FontWeight.Bold)
                    AqsatiText(money(balance), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    AqsatiText("الوارد " + money(inTotal) + " • الصادر " + money(outTotal))
                    OutlinedButton(onClick = { showOpeningDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        AqsatiText(if (openingBalance == null) "إضافة رصيد افتتاحي اختياري" else "تعديل رصيد البداية")
                    }
                    OutlinedButton(onClick = { showReconcileDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.AccountBalanceWallet, null); Spacer(Modifier.width(7.dp)); AqsatiText("تسوية الرصيد الفعلي")
                    }
                }
            }
        }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("إجمالي الداخل", money(inTotal), Modifier.weight(1f))
            MetricCard("إجمالي الخارج", money(outTotal), Modifier.weight(1f))
        } }
        item {
            MetricCard("رصيد البداية", openingBalance?.let(::money) ?: "غير محدد", Modifier.fillMaxWidth())
            if (openingBalance == null) AqsatiText("الرصيد محسوب من الحركات المسجلة فقط، ولا يمثل بالضرورة النقد الموجود قبل بدء التسجيل.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        item {
            OutlinedButton(onClick = { showCashDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); AqsatiText("تسجيل حركة نقدية")
            }
        }
        item { AqsatiText("صندوق المنتجات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(orderedContracts, key = { "cash-p-" + it.id }) { c ->
            val customer = customers.firstOrNull { it.id == c.customerId }
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f), tonalElevation = 1.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    AqsatiText(c.productName, fontWeight = FontWeight.Bold)
                    if (c.status == "CANCELLED") AqsatiText("عملية ملغاة — الحركات النقدية السابقة محفوظة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    AqsatiText(customer?.fullName ?: "عميل غير معروف", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyLine("الداخل", contractIn(c))
                    MoneyLine("الخارج", contractOut(c))
                    MoneyLine("صافي حركة المنتج", contractIn(c) - contractOut(c), true)
                }
            }
        }
        item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Spacer(Modifier.height(8.dp)); AqsatiText("صندوق العملاء", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) } }
        items(customers, key = { "cash-c-" + it.id }) { customer ->
            val rows = contracts.filter { it.customerId == customer.id }
            val incoming = rows.sumOf { contractIn(it) } + cashEntries.filter { it.customerId == customer.id && it.contractId == null && it.direction == "IN" }.sumOf { it.amountPiasters }
            val outgoing = rows.sumOf { contractOut(it) } + expenses.filter { it.customerId == customer.id && it.contractId == null && it.paidFromCash }.sumOf { it.amountPiasters } +
                cashEntries.filter { it.customerId == customer.id && it.contractId == null && it.direction == "OUT" }.sumOf { it.amountPiasters }
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    AqsatiText(customer.fullName, fontWeight = FontWeight.Bold)
                    AqsatiText(rows.size.toString() + " منتج / عملية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyLine("الداخل", incoming)
                    MoneyLine("الخارج", outgoing)
                    MoneyLine("صافي حركة العميل", incoming - outgoing, true)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AqsatiText("سجل الحركات النقدية", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = { selectingCashEntries = !selectingCashEntries; selectedCashEntryIds = emptySet() }) {
                    AqsatiText(if (selectingCashEntries) "إلغاء التحديد" else "تحديد")
                }
            }
            if (selectingCashEntries) {
                val editableIds = cashEntries.filter { it.direction != "OPENING_ADJUSTMENT" }.map { it.id }.toSet()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        selectedCashEntryIds = if (selectedCashEntryIds == editableIds) emptySet() else editableIds
                    }, modifier = Modifier.weight(1f)) { AqsatiText(if (selectedCashEntryIds == editableIds) "إلغاء تحديد الكل" else "تحديد الكل") }
                    Button(onClick = { confirmBulkCashDelete = true }, enabled = selectedCashEntryIds.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), modifier = Modifier.weight(1f)) {
                        AqsatiText("حذف المحدد (" + selectedCashEntryIds.size + ")")
                    }
                }
            }
        }
        if (history.isEmpty()) item { EmptyState("لا توجد حركات مسجلة", "ستظهر هنا التحصيلات والمصروفات والحركات النقدية بالتاريخ والوقت.") }
        items(history, key = { it.id }) { movement ->
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                color = when (movement.direction) {
                    "IN" -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.28f)
                    "OUT" -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.24f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }, tonalElevation = 1.dp) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val editableEntry = cashEntries.firstOrNull { "cash-${it.id}" == movement.id && it.direction != "OPENING_ADJUSTMENT" }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectingCashEntries && editableEntry != null) Checkbox(
                            checked = editableEntry.id in selectedCashEntryIds,
                            onCheckedChange = { checked -> selectedCashEntryIds = if (checked) selectedCashEntryIds + editableEntry.id else selectedCashEntryIds - editableEntry.id }
                        )
                        AqsatiText(movement.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        AqsatiText((if (movement.direction == "IN") "+" else if (movement.direction == "OUT") "−" else "↔ ") + money(movement.amount),
                            fontWeight = FontWeight.Bold, color = if (movement.direction == "IN") Color(0xFF247A45) else MaterialTheme.colorScheme.error)
                        if (editableEntry != null && !selectingCashEntries) {
                            IconButton(onClick = { editingCashEntry = editableEntry }) { Icon(Icons.Rounded.Edit, contentDescription = "تعديل الحركة") }
                            IconButton(onClick = { deletingCashEntry = editableEntry }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الحركة", tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                    AqsatiText(date(movement.at) + " • " + SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(movement.at)),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val link = listOf(movement.customer, movement.product).filter { it.isNotBlank() }.joinToString(" • ")
                    if (link.isNotBlank()) AqsatiText(link, style = MaterialTheme.typography.bodySmall)
                    if (movement.note.isNotBlank()) AqsatiText(movement.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (showCashDialog) AddCashEntryDialog(customers, contracts, onDismiss = { showCashDialog = false },
        onSave = { title, amount, direction, note, createdAt, customerId, contractId ->
            vm.addCashEntry(title, amount, direction, note, customerId, contractId, createdAt)
            showCashDialog = false
        })
    editingCashEntry?.let { entry ->
        CashEntryEditDialog(entry, customers, contracts, onDismiss = { editingCashEntry = null }) { updated ->
            vm.updateCashEntry(updated) { result ->
                status = if (result.isSuccess) "تم تعديل الحركة وتحديث رصيد الصندوق." else "تعذر تعديل الحركة: ${result.exceptionOrNull()?.message}"
            }
            editingCashEntry = null
        }
    }
    if (confirmBulkCashDelete) {
        val selected = cashEntries.filter { it.id in selectedCashEntryIds && it.direction != "OPENING_ADJUSTMENT" }
        AlertDialog(
            onDismissRequest = { confirmBulkCashDelete = false },
            title = { AqsatiText("مراجعة حذف حركات الصندوق") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AqsatiText("عدد الحركات: " + selected.size)
                AqsatiText("إجمالي القيم: " + money(selected.sumOf { it.amountPiasters }))
                AqsatiText("الوارد: " + money(selected.filter { it.direction == "IN" }.sumOf { it.amountPiasters }))
                AqsatiText("الصادر: " + money(selected.filter { it.direction == "OUT" }.sumOf { it.amountPiasters }))
                AqsatiText("لن يتم حذف رصيد البداية. سيُعاد حساب رصيد الصندوق بعد الحذف.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Button(onClick = {
                vm.deleteCashEntries(selectedCashEntryIds) { result ->
                    status = result.fold({ "تم حذف " + it + " حركة وتحديث رصيد الصندوق." }, { "تعذر الحذف: " + (it.message ?: "خطأ") })
                }
                confirmBulkCashDelete = false
                selectingCashEntries = false
                selectedCashEntryIds = emptySet()
            }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("تأكيد الحذف") } },
            dismissButton = { TextButton(onClick = { confirmBulkCashDelete = false }) { AqsatiText("إلغاء") } }
        )
    }
    deletingCashEntry?.let { entry ->
        AlertDialog(onDismissRequest = { deletingCashEntry = null }, title = { AqsatiText("حذف حركة الصندوق") },
            text = { AqsatiText("سيتم حذف «${entry.title}» وإعادة حساب رصيد الصندوق.") },
            confirmButton = { TextButton(onClick = {
                vm.deleteCashEntry(entry.id) { result ->
                    status = if (result.getOrDefault(false)) "تم حذف الحركة وتحديث رصيد الصندوق." else "تعذر حذف الحركة."
                }
                deletingCashEntry = null
            }) { AqsatiText("حذف", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingCashEntry = null }) { AqsatiText("إلغاء") } })
    }
    if (showReconcileDialog) CashReconciliationDialog(balance, onDismiss = { showReconcileDialog = false }) { actual ->
        vm.reconcileCashBalance(actual) { result ->
            status = result.fold(
                { if (it == 0L) "الرصيد الفعلي مطابق للرصيد المحسوب، لا توجد تسوية مطلوبة." else "تم تسجيل تسوية بقيمة ${money(kotlin.math.abs(it))} وتحديث الصندوق." },
                { "تعذرت التسوية: ${it.message ?: "خطأ"}" }
            )
        }
        showReconcileDialog = false
    }
    if (showOpeningDialog) OpeningBalanceDialog(initialValue = openingBalance, onDismiss = { showOpeningDialog = false },
        onSave = { amount -> onSetOpeningBalance(amount) { result ->
            status = if (result.isSuccess) "تم حفظ رصيد البداية وتسجيل التعديل في سجل الصندوق."
                else "تعذر حفظ الرصيد: " + (result.exceptionOrNull()?.message ?: "خطأ غير معروف")
            if (result.isSuccess) showOpeningDialog = false
        } })
    status?.let { AqsatiText(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun CashReconciliationDialog(currentBalance: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var actual by remember { mutableStateOf(String.format(Locale.US, "%.2f", currentBalance / 100.0)) }
    val actualPiasters = parseMoney(actual)
    val difference = actualPiasters - currentBalance
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { AqsatiText("تسوية الرصيد الفعلي للصندوق") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AqsatiText("الرصيد المحسوب حاليًا: " + money(currentBalance))
            OutlinedTextField(actual, { actual = it }, modifier = Modifier.fillMaxWidth(),
                label = { AqsatiText("الرصيد الفعلي الموجود بالجنيه") }, singleLine = true)
            AqsatiText(
                if (difference > 0L) "زيادة فعلية سيتم تسجيلها كإيراد تسوية: " + money(difference)
                else if (difference < 0L) "عجز سيتم تسجيله كخروج تسوية: " + money(kotlin.math.abs(difference))
                else "الرصيد الفعلي مطابق للرصيد المحسوب.",
                color = if (difference < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall
            )
            AqsatiText("سيُسجل الفرق كحركة مستقلة في سجل الصندوق، ولن تُحذف أي حركة سابقة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } },
        confirmButton = { Button(onClick = { onSave(actualPiasters) }, enabled = actualPiasters >= 0L) { AqsatiText("تأكيد التسوية") } },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } }
    )
}

@Composable
private fun OpeningBalanceDialog(initialValue: Long?, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var amount by remember(initialValue) {
        mutableStateOf(initialValue?.let { String.format(Locale.US, "%.2f", it / 100.0) } ?: "")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { AqsatiText(if (initialValue == null) "تحديد رصيد افتتاحي اختياري" else "تعديل رصيد البداية") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AqsatiText("يمكنك ترك رصيد البداية غير محدد ومتابعة استخدام الصندوق. وعند إدخاله أو تعديله سيُحفظ كتسوية مستقلة دون حذف التعديلات السابقة.")
                OutlinedTextField(amount, { amount = it }, label = { AqsatiText("المبلغ بالجنيه") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(parseMoney(amount)) }, enabled = amount.isNotBlank() && parseMoney(amount) >= 0L) { AqsatiText("حفظ الرصيد") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } }
    )
}

@Composable
private fun AddCashEntryDialog(
    customers: List<CustomerEntity>, contracts: List<ContractEntity>,
    onDismiss: () -> Unit, onSave: (String, Long, String, String, Long, Long?, Long?) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf("IN") }
    var note by remember { mutableStateOf("") }
    var createdAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var customerId by remember { mutableStateOf<Long?>(null) }
    var contractId by remember { mutableStateOf<Long?>(null) }
    var customerMenu by remember { mutableStateOf(false) }
    var productMenu by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { AqsatiText("تسجيل حركة نقدية") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max=540.dp).verticalScroll(rememberScrollState())) {
            OutlinedTextField(title, { title = it }, label = { AqsatiText("البيان") }, singleLine = true)
            OutlinedTextField(amount, { amount = it }, label = { AqsatiText("المبلغ بالجنيه") }, singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = direction == "IN", onClick = { direction = "IN" }); AqsatiText("وارد")
                Spacer(Modifier.width(16.dp))
                RadioButton(selected = direction == "OUT", onClick = { direction = "OUT" }); AqsatiText("صادر")
            }
            AqsatiDatePickerButton("تاريخ الحركة", createdAt, Modifier.fillMaxWidth()) { createdAt = it }
            OutlinedTextField(note,{note=it},label={AqsatiText("ملاحظات")},modifier=Modifier.fillMaxWidth())
            Box {
                OutlinedButton(onClick = { customerMenu = true }, modifier = Modifier.fillMaxWidth()) { AqsatiText(customers.firstOrNull { it.id == customerId }?.fullName ?: "ربط بعميل (اختياري)") }
                DropdownMenu(expanded = customerMenu, onDismissRequest = { customerMenu = false }) {
                    DropdownMenuItem(text = { AqsatiText("حركة عامة للنشاط") }, onClick = { customerId = null; contractId = null; customerMenu = false })
                    customers.forEach { c -> DropdownMenuItem(text = { AqsatiText(c.fullName) }, onClick = { customerId = c.id; contractId = null; customerMenu = false }) }
                }
            }
            Box {
                OutlinedButton(onClick = { productMenu = true }, modifier = Modifier.fillMaxWidth(), enabled = customerId != null) { AqsatiText(contracts.firstOrNull { it.id == contractId }?.productName ?: "ربط بمنتج (اختياري)") }
                DropdownMenu(expanded = productMenu, onDismissRequest = { productMenu = false }) {
                    DropdownMenuItem(text = { AqsatiText("على العميل فقط") }, onClick = { contractId = null; productMenu = false })
                    contracts.filter { customerId == null || it.customerId == customerId }.forEach { c -> DropdownMenuItem(text = { AqsatiText(c.productName) }, onClick = { customerId = c.customerId; contractId = c.id; productMenu = false }) }
                }
            }
        } },
        confirmButton = { Button(onClick = { onSave(title.trim(), parseMoney(amount), direction, note, createdAt, customerId, contractId) }, enabled = title.isNotBlank() && parseMoney(amount) > 0) { AqsatiText("حفظ الحركة") } },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } })
}

@Composable
private fun CashEntryEditDialog(initial: CashEntryEntity, customers: List<CustomerEntity>, contracts: List<ContractEntity>, onDismiss: () -> Unit, onSave: (CashEntryEntity) -> Unit) {
    val context = LocalContext.current
    var title by remember(initial.id) { mutableStateOf(initial.title) }
    var amount by remember(initial.id) { mutableStateOf(String.format(Locale.US,"%.2f",initial.amountPiasters/100.0)) }
    var direction by remember(initial.id) { mutableStateOf(initial.direction) }
    var note by remember(initial.id) { mutableStateOf(initial.note.orEmpty()) }
    var createdAt by remember(initial.id) { mutableLongStateOf(initial.createdAt) }
    var customerId by remember(initial.id) { mutableStateOf(initial.customerId) }
    var contractId by remember(initial.id) { mutableStateOf(initial.contractId) }
    var customerMenu by remember { mutableStateOf(false) }
    var contractMenu by remember { mutableStateOf(false) }
    val visibleContracts = contracts.filter { customerId == null || it.customerId == customerId }
    AlertDialog(onDismissRequest=onDismiss,title={AqsatiText("تعديل حركة الصندوق")},text={Column(Modifier.heightIn(max=560.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedTextField(title,{title=it},label={AqsatiText("البيان")})
        OutlinedTextField(amount,{amount=it},label={AqsatiText("المبلغ بالجنيه")})
        Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=direction=="IN",onClick={direction="IN"});AqsatiText("وارد");RadioButton(selected=direction=="OUT",onClick={direction="OUT"});AqsatiText("صادر")}
        AqsatiDatePickerButton("تاريخ الحركة", createdAt, Modifier.fillMaxWidth()) { createdAt = it }
        OutlinedTextField(note,{note=it},label={AqsatiText("ملاحظات")})
        Box {
            OutlinedButton(onClick={customerMenu=true},modifier=Modifier.fillMaxWidth()) { AqsatiText(customers.firstOrNull{it.id==customerId}?.fullName ?: "حركة عامة للنشاط") }
            DropdownMenu(expanded=customerMenu,onDismissRequest={customerMenu=false}) {
                DropdownMenuItem(text={AqsatiText("حركة عامة للنشاط")},onClick={customerId=null;contractId=null;customerMenu=false})
                customers.forEach { c -> DropdownMenuItem(text={AqsatiText(c.fullName)},onClick={customerId=c.id;contractId=null;customerMenu=false}) }
            }
        }
        Box {
            OutlinedButton(onClick={contractMenu=true},modifier=Modifier.fillMaxWidth(),enabled=customerId!=null) { AqsatiText(contracts.firstOrNull{it.id==contractId}?.productName ?: "ربط بمنتج (اختياري)") }
            DropdownMenu(expanded=contractMenu,onDismissRequest={contractMenu=false}) {
                DropdownMenuItem(text={AqsatiText("على العميل فقط")},onClick={contractId=null;contractMenu=false})
                visibleContracts.forEach { c -> DropdownMenuItem(text={AqsatiText(c.productName)},onClick={contractId=c.id;customerId=c.customerId;contractMenu=false}) }
            }
        }
    }},confirmButton={Button(onClick={val v=parseMoney(amount);if(title.isNotBlank()&&v>0)onSave(initial.copy(title=title.trim(),amountPiasters=v,direction=direction,note=note.ifBlank{null},createdAt=createdAt,customerId=customerId,contractId=contractId))}){AqsatiText("حفظ التعديلات")}},dismissButton={TextButton(onClick=onDismiss){AqsatiText("إلغاء")}})
}

@Composable
private fun ExpensesPage(vm: AqsatiViewModel, onOpenCustomer: (Long) -> Unit, onOpenContract: (ContractEntity) -> Unit) {
    val customers by vm.customers.collectAsState()
    val contracts by vm.contracts.collectAsState()
    val extraExpenses by vm.expenses.collectAsState()
    var showAdd by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var deletingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var expenseMessage by remember { mutableStateOf("") }
    var selectingExpenses by remember { mutableStateOf(false) }
    var selectedExpenseIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBulkExpenseDelete by remember { mutableStateOf(false) }
    var selectingProducts by remember { mutableStateOf(false) }
    var selectedProductIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBulkProductDelete by remember { mutableStateOf(false) }
    var deletingProduct by remember { mutableStateOf<ContractEntity?>(null) }
    var selectingCustomers by remember { mutableStateOf(false) }
    var selectedCustomerIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBulkCustomerDelete by remember { mutableStateOf(false) }
    var deletingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    val allContracts = contracts.sortedWith(
        compareBy<ContractEntity> { customers.firstOrNull { customer -> customer.id == it.customerId }?.fullName.orEmpty().lowercase(Locale.ROOT) }
            .thenByDescending { it.createdAt }
    )
    val activeContracts = allContracts.filter { it.status != "CANCELLED" }
    val purchaseTotal = allContracts.sumOf { vm.purchaseCostPiasters(it) ?: 0L }
    val extraTotal = extraExpenses.sumOf { it.amountPiasters }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AqsatiText("إدارة المصروفات", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    selectingExpenses = !selectingExpenses
                    selectedExpenseIds = emptySet()
                }) { AqsatiText(if (selectingExpenses) "إلغاء التحديد" else "تحديد") }
            }
            if (selectingExpenses) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    selectedExpenseIds = if (selectedExpenseIds.size == extraExpenses.size) emptySet() else extraExpenses.map { it.id }.toSet()
                }, modifier = Modifier.weight(1f)) { AqsatiText(if (selectedExpenseIds.size == extraExpenses.size) "إلغاء تحديد الكل" else "تحديد الكل") }
                Button(onClick = { confirmBulkExpenseDelete = true }, enabled = selectedExpenseIds.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), modifier = Modifier.weight(1f)) {
                    AqsatiText("حذف المحدد (" + selectedExpenseIds.size + ")")
                }
            }
        }
        item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AqsatiText("إجمالي مصروفات النشاط", fontWeight = FontWeight.Bold)
                    AqsatiText(money(purchaseTotal + extraTotal), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    AqsatiText("تكاليف شراء المنتجات + المصروفات الإضافية", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AqsatiText("مصروفات المنتجات", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = { selectingProducts = !selectingProducts; selectedProductIds = emptySet() }) { AqsatiText(if (selectingProducts) "إلغاء التحديد" else "تحديد المنتجات") }
            }
            if (selectingProducts) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { val ids = allContracts.map { it.id }.toSet(); selectedProductIds = if (selectedProductIds.containsAll(ids)) emptySet() else ids }, modifier = Modifier.weight(1f)) { AqsatiText("تحديد الكل") }
                Button(onClick = { confirmBulkProductDelete = true }, enabled = selectedProductIds.isNotEmpty(), modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("حذف المحدد (${selectedProductIds.size})") }
            }
        }
        items(allContracts, key = { "expense-product-" + it.id }) { c ->
            val cost = vm.purchaseCostPiasters(c) ?: 0L
            val extras = extraExpenses.filter { it.contractId == c.id }
            Surface(Modifier.fillMaxWidth().clickable(enabled = !selectingProducts) { onOpenContract(c) }, shape = MaterialTheme.shapes.medium, color = when ((c.id % 4).toInt()) {
                    0 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.40f)
                    1 -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.36f)
                    2 -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.38f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.70f)
                }, tonalElevation = 2.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectingProducts) Checkbox(checked = c.id in selectedProductIds, onCheckedChange = { checked -> selectedProductIds = if (checked) selectedProductIds + c.id else selectedProductIds - c.id })
                        AqsatiText(c.productName, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        if (!selectingProducts) {
                            IconButton(onClick = { onOpenContract(c) }) { Icon(Icons.Rounded.Edit, contentDescription = "تعديل المنتج") }
                            IconButton(onClick = { deletingProduct = c }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف المنتج", tint = MaterialTheme.colorScheme.error) }
                            Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (c.status == "CANCELLED") AqsatiText("عملية ملغاة — التكلفة تظل ضمن المصروفات التاريخية", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    AqsatiText(customers.firstOrNull { it.id == c.customerId }?.fullName ?: "عميل غير معروف",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyLine("تكلفة الشراء", cost)
                    MoneyLine("مصروفات إضافية", extras.sumOf { it.amountPiasters })
                    MoneyLine("إجمالي مصروفات المنتج", cost + extras.sumOf { it.amountPiasters }, true)
                    AqsatiText(if (c.purchaseCostPaidFromCash) "تكلفة الشراء مدفوعة من الصندوق" else "تكلفة الشراء غير مسجلة كخروج نقدي",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AqsatiText("مصروفات العملاء", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = { selectingCustomers = !selectingCustomers; selectedCustomerIds = emptySet() }) { AqsatiText(if (selectingCustomers) "إلغاء التحديد" else "تحديد العملاء") }
            }
            if (selectingCustomers) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { val ids = customers.map { it.id }.toSet(); selectedCustomerIds = if (selectedCustomerIds.containsAll(ids)) emptySet() else ids }, modifier = Modifier.weight(1f)) { AqsatiText("تحديد الكل") }
                Button(onClick = { confirmBulkCustomerDelete = true }, enabled = selectedCustomerIds.isNotEmpty(), modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("حذف المحدد (${selectedCustomerIds.size})") }
            }
        }
        items(customers, key = { "expense-customer-" + it.id }) { customer ->
            val rows = allContracts.filter { it.customerId == customer.id }
            val ids = rows.map { it.id }.toSet()
            val extras = extraExpenses.filter { it.customerId == customer.id || it.contractId in ids }
            val total = rows.sumOf { vm.purchaseCostPiasters(it) ?: 0L } + extras.sumOf { it.amountPiasters }
            Surface(Modifier.fillMaxWidth().clickable(enabled = !selectingCustomers) { onOpenCustomer(customer.id) }, shape = MaterialTheme.shapes.medium, color = when ((customer.id % 3).toInt()) {
                    0 -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
                    1 -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.36f)
                    else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                }, tonalElevation = 2.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectingCustomers) Checkbox(checked = customer.id in selectedCustomerIds, onCheckedChange = { checked -> selectedCustomerIds = if (checked) selectedCustomerIds + customer.id else selectedCustomerIds - customer.id })
                        AqsatiText(customer.fullName, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        if (!selectingCustomers) {
                            IconButton(onClick = { onOpenCustomer(customer.id) }) { Icon(Icons.Rounded.Edit, contentDescription = "تعديل العميل") }
                            IconButton(onClick = { deletingCustomer = customer }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف العميل", tint = MaterialTheme.colorScheme.error) }
                            Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    AqsatiText(rows.size.toString() + " منتج • " + extras.size + " مصروف إضافي", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AqsatiText(money(total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        item { AqsatiText("المصروفات الإضافية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        if (extraExpenses.isEmpty()) item { EmptyState("لا توجد مصروفات إضافية", "تكلفة شراء المنتج تُضاف تلقائياً ولا تحتاج لإدخالها مرة أخرى") }
        items(extraExpenses, key = { "expense-extra-" + it.id }) { expense ->
            val customer = customers.firstOrNull { it.id == expense.customerId }
            val product = contracts.firstOrNull { it.id == expense.contractId }
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectingExpenses) Checkbox(checked = expense.id in selectedExpenseIds, onCheckedChange = { checked ->
                            selectedExpenseIds = if (checked) selectedExpenseIds + expense.id else selectedExpenseIds - expense.id
                        })
                        AqsatiText(expense.title, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        AqsatiText(money(expense.amountPiasters), fontWeight = FontWeight.Bold)
                        if (!selectingExpenses) {
                            IconButton(onClick = { editingExpense = expense }) { Icon(Icons.Rounded.Edit, contentDescription = "تعديل المصروف") }
                            IconButton(onClick = { deletingExpense = expense }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف المصروف", tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                    AqsatiText(listOfNotNull(customer?.fullName, product?.productName, expense.category).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AqsatiText(if (expense.paidFromCash) "مدفوع من الصندوق" else "غير مدفوع من الصندوق",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (expense.paidFromCash) Color(0xFF247A45) else Color(0xFF8A6100))
                    if (!selectingExpenses && !expense.paidFromCash) OutlinedButton(onClick = { vm.markExpensePaidFromCash(expense.id) }, modifier = Modifier.fillMaxWidth()) {
                        AqsatiText("تسجيل دفعه من الصندوق")
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        FloatingActionButton(onClick = { showAdd = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = localizedAqsatiLabel("إضافة مصروف"))
        }
    }
    if (showAdd || editingExpense != null) AddExpenseDialog(customers, activeContracts, initial = editingExpense,
        onDismiss = { showAdd = false; editingExpense = null },
        onSave = { title, amount, category, note, paidFromCash, customerId, contractId, createdAt ->
            val current = editingExpense
            if (current == null) vm.addExpense(title, amount, category, note, paidFromCash, customerId, contractId, createdAt)
            else vm.updateExpense(current.copy(title = title, amountPiasters = amount, category = category,
                note = note.ifBlank { null }, paidFromCash = paidFromCash, customerId = customerId,
                contractId = contractId, createdAt = createdAt)) { result ->
                expenseMessage = if (result.isSuccess) "تم تعديل المصروف وتحديث الصندوق." else "تعذر تعديل المصروف: ${result.exceptionOrNull()?.message}"
            }
            showAdd = false; editingExpense = null
        })
    if (confirmBulkExpenseDelete) {
        val selected = extraExpenses.filter { it.id in selectedExpenseIds }
        AlertDialog(
            onDismissRequest = { confirmBulkExpenseDelete = false },
            title = { AqsatiText("مراجعة حذف المصروفات المحددة") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AqsatiText("عدد المصروفات: " + selected.size)
                AqsatiText("إجمالي المبلغ: " + money(selected.sumOf { it.amountPiasters }))
                AqsatiText("المدفوع من الصندوق: " + money(selected.filter { it.paidFromCash }.sumOf { it.amountPiasters }))
                AqsatiText("سيتم تحديث رصيد الصندوق والإجماليات تلقائيًا بعد الحذف.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { Button(onClick = {
                vm.deleteExpenses(selectedExpenseIds) { result ->
                    expenseMessage = result.fold({ "تم حذف " + it + " مصروفات وتحديث الإجماليات." }, { "تعذر الحذف: " + (it.message ?: "خطأ") })
                }
                confirmBulkExpenseDelete = false
                selectingExpenses = false
                selectedExpenseIds = emptySet()
            }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("تأكيد الحذف") } },
            dismissButton = { TextButton(onClick = { confirmBulkExpenseDelete = false }) { AqsatiText("إلغاء") } }
        )
    }
    deletingExpense?.let { expense ->
        AlertDialog(onDismissRequest = { deletingExpense = null }, title = { AqsatiText("حذف المصروف") },
            text = { AqsatiText("سيتم حذف «${expense.title}»، وإذا كان مدفوعاً من الصندوق فسيتم تحديث الرصيد تلقائياً. هل تريد المتابعة؟") },
            confirmButton = { Button(onClick = {
                vm.deleteExpense(expense.id) { result ->
                    expenseMessage = if (result.getOrDefault(false)) "تم حذف المصروف وتحديث الصندوق." else "تعذر حذف المصروف."
                }
                deletingExpense = null
            }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("حذف") } },
            dismissButton = { TextButton(onClick = { deletingExpense = null }) { AqsatiText("إلغاء") } })
    }
    if (confirmBulkProductDelete) {
        val selected = allContracts.filter { it.id in selectedProductIds }
        AlertDialog(onDismissRequest = { confirmBulkProductDelete = false }, title = { AqsatiText("حذف المنتجات المحددة") },
            text = { AqsatiText("سيتم حذف ${selected.size} منتج مع جداول الأقساط والدفعات والحركات المرتبطة بها. إجمالي تكلفة الشراء المحددة: ${money(selected.sumOf { vm.purchaseCostPiasters(it) ?: 0L })}.") },
            confirmButton = { Button(onClick = { vm.deleteContracts(selectedProductIds) { result -> expenseMessage = result.fold({ "تم حذف $it منتج." }, { "تعذر الحذف: ${it.message}" }) }; confirmBulkProductDelete = false; selectingProducts = false; selectedProductIds = emptySet() }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("تأكيد الحذف") } },
            dismissButton = { TextButton(onClick = { confirmBulkProductDelete = false }) { AqsatiText("إلغاء") } })
    }
    if (confirmBulkCustomerDelete) {
        val selected = customers.filter { it.id in selectedCustomerIds }
        val linkedCount = allContracts.count { it.customerId in selectedCustomerIds }
        AlertDialog(onDismissRequest = { confirmBulkCustomerDelete = false }, title = { AqsatiText("حذف العملاء المحددين") },
            text = { AqsatiText("سيتم حذف ${selected.size} عميل و${linkedCount} منتج/عملية مع الأقساط والدفعات والسجلات المرتبطة بها.") },
            confirmButton = { Button(onClick = { vm.deleteCustomers(selectedCustomerIds) { result -> expenseMessage = result.fold({ "تم حذف $it عميل." }, { "تعذر الحذف: ${it.message}" }) }; confirmBulkCustomerDelete = false; selectingCustomers = false; selectedCustomerIds = emptySet() }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("تأكيد الحذف") } },
            dismissButton = { TextButton(onClick = { confirmBulkCustomerDelete = false }) { AqsatiText("إلغاء") } })
    }
    deletingProduct?.let { product ->
        AlertDialog(onDismissRequest = { deletingProduct = null }, title = { AqsatiText("حذف المنتج") },
            text = { AqsatiText("سيتم حذف ${product.productName} مع جدول الأقساط والدفعات والحركات المرتبطة. هل تريد المتابعة؟") },
            confirmButton = { Button(onClick = { vm.deleteContract(product.id) { result -> expenseMessage = if (result.getOrDefault(false)) "تم حذف المنتج وسجلاته المرتبطة." else "تعذر حذف المنتج." }; deletingProduct = null }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("حذف") } },
            dismissButton = { TextButton(onClick = { deletingProduct = null }) { AqsatiText("إلغاء") } })
    }
    deletingCustomer?.let { customer ->
        val productCount = allContracts.count { it.customerId == customer.id }
        AlertDialog(onDismissRequest = { deletingCustomer = null }, title = { AqsatiText("حذف العميل") },
            text = { AqsatiText("سيتم حذف العميل ${customer.fullName} وكل المنتجات (${productCount}) والأقساط والدفعات والسجلات المرتبطة به. هل تريد المتابعة؟") },
            confirmButton = { Button(onClick = { vm.deleteCustomer(customer.id) { result -> expenseMessage = if (result.getOrDefault(false)) "تم حذف العميل وسجلاته المرتبطة." else "تعذر حذف العميل." }; deletingCustomer = null }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { AqsatiText("حذف") } },
            dismissButton = { TextButton(onClick = { deletingCustomer = null }) { AqsatiText("إلغاء") } })
    }
    if (expenseMessage.isNotBlank()) AlertDialog(onDismissRequest = { expenseMessage = "" }, title = { AqsatiText("المصروفات") },
        text = { AqsatiText(expenseMessage) }, confirmButton = { TextButton(onClick = { expenseMessage = "" }) { AqsatiText("حسنًا") } })
}

@Composable
private fun AddExpenseDialog(
    customers: List<CustomerEntity>, contracts: List<ContractEntity>,
    initial: ExpenseEntity? = null, onDismiss: () -> Unit,
    onSave: (String, Long, String, String, Boolean, Long?, Long?, Long) -> Unit
) {
    val context = LocalContext.current
    var title by remember(initial?.id) { mutableStateOf(initial?.title ?: "") }
    var amount by remember(initial?.id) { mutableStateOf(initial?.let { String.format(Locale.US, "%.2f", it.amountPiasters / 100.0) } ?: "") }
    var category by remember(initial?.id) { mutableStateOf(initial?.category ?: "مصروفات عامة") }
    var note by remember(initial?.id) { mutableStateOf(initial?.note ?: "") }
    var paidFromCash by remember(initial?.id) { mutableStateOf(initial?.paidFromCash ?: true) }
    var customerId by remember(initial?.id) { mutableStateOf(initial?.customerId) }
    var contractId by remember(initial?.id) { mutableStateOf(initial?.contractId) }
    var createdAt by remember(initial?.id) { mutableLongStateOf(initial?.createdAt ?: System.currentTimeMillis()) }
    var customerMenu by remember { mutableStateOf(false) }
    var productMenu by remember { mutableStateOf(false) }
    val visibleContracts = contracts.filter { customerId == null || it.customerId == customerId }
    AlertDialog(onDismissRequest = onDismiss, title = { AqsatiText(if (initial == null) "إضافة مصروف" else "تعديل المصروف") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("اسم المصروف") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("المبلغ بالجنيه") }, singleLine = true)
                OutlinedTextField(category, { category = it }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("نوع المصروف") }, singleLine = true)
                AqsatiDatePickerButton("تاريخ المصروف", createdAt, Modifier.fillMaxWidth()) { createdAt = it }
                Box {
                    OutlinedButton(onClick = { customerMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        AqsatiText(customers.firstOrNull { it.id == customerId }?.fullName ?: "مصروف عام للنشاط")
                    }
                    DropdownMenu(expanded = customerMenu, onDismissRequest = { customerMenu = false }) {
                        DropdownMenuItem(text = { AqsatiText("مصروف عام للنشاط") }, onClick = { customerId = null; contractId = null; customerMenu = false })
                        customers.forEach { c -> DropdownMenuItem(text = { AqsatiText(c.fullName) }, onClick = { customerId = c.id; contractId = null; customerMenu = false }) }
                    }
                }
                Box {
                    OutlinedButton(onClick = { productMenu = true }, modifier = Modifier.fillMaxWidth(), enabled = customerId != null) {
                        AqsatiText(contracts.firstOrNull { it.id == contractId }?.productName ?: "ربط بمنتج (اختياري)")
                    }
                    DropdownMenu(expanded = productMenu, onDismissRequest = { productMenu = false }) {
                        DropdownMenuItem(text = { AqsatiText("مصروف على العميل فقط") }, onClick = { contractId = null; productMenu = false })
                        visibleContracts.forEach { c -> DropdownMenuItem(text = { AqsatiText(c.productName) }, onClick = { contractId = c.id; customerId = c.customerId; productMenu = false }) }
                    }
                }
                OutlinedTextField(note, { note = it }, modifier = Modifier.fillMaxWidth(), label = { AqsatiText("ملاحظات (اختياري)") }, minLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = paidFromCash, onCheckedChange = { paidFromCash = it })
                    Column(Modifier.weight(1f)) {
                        AqsatiText("خصم المبلغ من الصندوق")
                        AqsatiText("مفعّل افتراضياً؛ أوقفه فقط إذا كان المصروف مسجلاً ولم يُدفع نقداً بعد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(title.trim(), parseMoney(amount), category.trim().ifBlank { "مصروفات عامة" }, note.trim(), paidFromCash, customerId, contractId, createdAt) },
            enabled = title.isNotBlank() && parseMoney(amount) > 0L) { AqsatiText(if (initial == null) "حفظ المصروف" else "حفظ التعديلات") } },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } }
    )
}

@Composable
private fun ProfitsPage(vm: AqsatiViewModel, onOpenCustomer: (Long) -> Unit, onOpenContract: (ContractEntity) -> Unit) {
    val customers by vm.customers.collectAsState()
    val contracts by vm.contracts.collectAsState()
    val installments by vm.installments.collectAsState()
    val payments by vm.payments.collectAsState()
    val expenses by vm.expenses.collectAsState()
    val allContracts = contracts
    val activeContracts = allContracts.filter { it.status != "CANCELLED" }
    fun cost(c: ContractEntity): Long = vm.purchaseCostPiasters(c) ?: 0L
    fun collectedFor(c: ContractEntity): Long {
        val ids = installments.filter { it.contractId == c.id }.map { it.id }.toSet()
        return c.downPaymentPiasters + payments.filter { it.installmentId in ids }.sumOf { it.amountPiasters }
    }
    fun extraFor(c: ContractEntity): Long = expenses.filter { it.contractId == c.id }.sumOf { it.amountPiasters }
    val expected = activeContracts.sumOf { it.totalInstallmentPiasters - cost(it) }
    // Cancelled contracts can still have real collections and purchase costs. Keep those
    // historical amounts in realized profit; only exclude their unearned expected profit.
    val realized = allContracts.sumOf { collectedFor(it) - cost(it) - extraFor(it) } -
        expenses.filter { it.contractId == null }.sumOf { it.amountPiasters }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AqsatiText("إجمالي أرباح النشاط", fontWeight = FontWeight.Bold)
                    AqsatiText("الربح المتوقع قبل المصروفات", style = MaterialTheme.typography.bodySmall)
                    AqsatiText(money(expected), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    AqsatiText("المحصل فعلياً − تكلفة الشراء − المصروفات", style = MaterialTheme.typography.bodySmall)
                    AqsatiText(money(realized), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
        item { AqsatiText("أرباح المنتجات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(allContracts, key = { "profit-product-" + it.id }) { c ->
            val purchase = cost(c)
            val collectedValue = collectedFor(c)
            val extras = extraFor(c)
            Surface(Modifier.fillMaxWidth().clickable { onOpenContract(c) }, shape = MaterialTheme.shapes.medium, color = when ((c.id % 4).toInt()) {
                    0 -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f)
                    1 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                    2 -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.38f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f)
                }, tonalElevation = 2.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AqsatiText(c.productName, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.primary)
                    }
                    if (c.status == "CANCELLED") AqsatiText("عملية ملغاة — الأرباح المتوقعة مستبعدة، والتحصيلات السابقة محفوظة في المحقق.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    AqsatiText(customers.firstOrNull { it.id == c.customerId }?.fullName ?: "عميل غير معروف",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyLine("الربح المتوقع", if (c.status == "CANCELLED") 0L else c.totalInstallmentPiasters - purchase)
                    MoneyLine("المحصل فعلياً", collectedValue)
                    MoneyLine("تكلفة الشراء", purchase)
                    MoneyLine("المصروفات الإضافية", extras)
                    HorizontalDivider()
                    MoneyLine("الربح المحقق بعد التكلفة والمصروفات", collectedValue - purchase - extras, true)
                }
            }
        }
        item { AqsatiText("أرباح العملاء", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(customers, key = { "profit-customer-" + it.id }) { customer ->
            val rows = allContracts.filter { it.customerId == customer.id }
            val earningRows = rows.filter { it.status != "CANCELLED" }
            val customerExtras = expenses.filter { it.customerId == customer.id && it.contractId == null }.sumOf { it.amountPiasters }
            val customerExpected = earningRows.sumOf { it.totalInstallmentPiasters - cost(it) }
            val customerRealized = rows.sumOf { collectedFor(it) - cost(it) - extraFor(it) } - customerExtras
            Surface(Modifier.fillMaxWidth().clickable { onOpenCustomer(customer.id) }, shape = MaterialTheme.shapes.medium, color = when ((customer.id % 3).toInt()) {
                    0 -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.40f)
                    1 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                    else -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.38f)
                }, tonalElevation = 2.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AqsatiText(customer.fullName, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Icon(Icons.Rounded.ChevronLeft, null, tint = MaterialTheme.colorScheme.secondary)
                    }
                    AqsatiText(rows.size.toString() + " منتج / عملية", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyLine("الربح المتوقع", customerExpected)
                    MoneyLine("الربح المحقق", customerRealized, true)
                }
            }
        }
    }
}

@Composable
private fun MoneyLine(label: String, value: Long, emphasized: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        AqsatiText(label, fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal)
        AqsatiText(money(value), fontWeight = FontWeight.Bold,
            color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

private data class FinancialPeriodPoint(
    val label: String,
    val incoming: Long,
    val outgoing: Long,
    val profit: Long
)

@Composable
private fun ReportsPage(vm: AqsatiViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val customers by vm.customers.collectAsState()
    val contracts by vm.contracts.collectAsState()
    val payments by vm.payments.collectAsState()
    val expenses by vm.expenses.collectAsState()
    val cashEntries by vm.cashEntries.collectAsState()
    val cashInTotal by vm.cashIn.collectAsState()
    val cashOutTotal by vm.cashOut.collectAsState()
    val sales by vm.sales.collectAsState()
    val collected by vm.collected.collectAsState()
    val balances by vm.balances.collectAsState()
    val active by vm.activeContracts.collectAsState()
    val completed by vm.completedContracts.collectAsState()
    var reportLanguage by remember { mutableStateOf("ar") }
    var reportPdfLanguage by remember { mutableStateOf("ar") }
    var reportPdfLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var reportPdfStatus by remember { mutableStateOf("") }
    val reportPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            val result = runCatching {
                val bytes = withContext(Dispatchers.IO) { createArabicPdf(reportPdfLines, reportPdfLanguage) }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("تعذر فتح ملف PDF.")
                }
            }
            reportPdfStatus = if (result.isSuccess) "تم حفظ التقرير PDF." else "فشل حفظ PDF: ${result.exceptionOrNull()?.message ?: "خطأ"}"
        }
    }
    var reportPeriod by remember { mutableStateOf("شهري") }
    var selectedMonthIndex by remember(reportPeriod) { mutableIntStateOf(-1) }
    val months = remember(payments, cashEntries, expenses, contracts, reportPeriod) {
        val now = Calendar.getInstance()
        val count = when (reportPeriod) { "يومي" -> 7; "أسبوعي" -> 8; "سنوي" -> 5; else -> 6 }
        (count - 1 downTo 0).map { offset ->
            val startCal = (now.clone() as Calendar).apply {
                when (reportPeriod) {
                    "يومي" -> { add(Calendar.DAY_OF_YEAR, -offset); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                    "أسبوعي" -> {
                        set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                        add(Calendar.WEEK_OF_YEAR, -offset)
                        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    }
                    "سنوي" -> { add(Calendar.YEAR, -offset); set(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                    else -> { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -offset); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                }
            }
            val start = startCal.timeInMillis
            val end = (startCal.clone() as Calendar).apply {
                when (reportPeriod) {
                    "يومي" -> add(Calendar.DAY_OF_YEAR, 1)
                    "أسبوعي" -> add(Calendar.WEEK_OF_YEAR, 1)
                    "سنوي" -> add(Calendar.YEAR, 1)
                    else -> add(Calendar.MONTH, 1)
                }
            }.timeInMillis
            val periodPayments = payments.filter { it.paidAt >= start && it.paidAt < end }.sumOf { it.amountPiasters }
            val periodDownPayments = cashEntries.filter {
                it.title == "مقدم عملية تقسيط" && it.createdAt >= start && it.createdAt < end
            }.sumOf { it.amountPiasters }
            val incoming = periodPayments + cashEntries.filter {
                it.direction == "IN" && it.title != "مقدم عملية تقسيط" && it.createdAt >= start && it.createdAt < end
            }.sumOf { it.amountPiasters } + periodDownPayments
            val outgoing = cashEntries.filter { it.direction == "OUT" && it.createdAt >= start && it.createdAt < end }.sumOf { it.amountPiasters } +
                expenses.filter { it.paidFromCash && it.createdAt >= start && it.createdAt < end }.sumOf { it.amountPiasters } +
                contracts.filter { contract ->
                    contract.purchaseCostPaidFromCash && contract.createdAt >= start && contract.createdAt < end &&
                        cashEntries.none { it.contractId == contract.id && it.direction == "OUT" && it.title == "تكلفة شراء المنتج" }
                }.sumOf { vm.purchaseCostPiasters(it) ?: 0L }
            val periodPurchaseCosts = contracts.filter { it.createdAt >= start && it.createdAt < end }
                .sumOf { vm.purchaseCostPiasters(it) ?: 0L }
            val periodExpenses = expenses.filter { it.createdAt >= start && it.createdAt < end }.sumOf { it.amountPiasters }
            val periodProfit = periodPayments + periodDownPayments - periodPurchaseCosts - periodExpenses
            val label = when (reportPeriod) {
                "يومي" -> SimpleDateFormat("dd/MM", Locale.getDefault()).format(startCal.time)
                "أسبوعي" -> "أسبوع " + SimpleDateFormat("dd/MM", Locale.getDefault()).format(startCal.time)
                "سنوي" -> SimpleDateFormat("yyyy", Locale.getDefault()).format(startCal.time)
                else -> SimpleDateFormat("MM/yy", Locale.getDefault()).format(startCal.time)
            }
            FinancialPeriodPoint(label, incoming, outgoing, periodProfit)
        }
    }
    val incomingColor = MaterialTheme.colorScheme.primary
    val outgoingColor = MaterialTheme.colorScheme.tertiary
    val profitColor = MaterialTheme.colorScheme.secondary
    val latestPeriod = months.lastOrNull()
    val previousPeriod = months.getOrNull(months.lastIndex - 1)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AqsatiText("لغة ملفات التقارير", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    FilterChip(selected = reportLanguage == "ar", onClick = { reportLanguage = "ar" }, label = { AqsatiText("العربية") })
                    FilterChip(selected = reportLanguage == "en", onClick = { reportLanguage = "en" }, label = { AqsatiText("English") })
                }
            }
        }
        item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    AqsatiText("ملخص النشاط المالي", fontWeight = FontWeight.Bold)
                    AqsatiText("قيمة عمليات التقسيط", style = MaterialTheme.typography.bodySmall)
                    AqsatiText(money(sales), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    MoneyLine("إجمالي ما تم تحصيله", collected)
                    MoneyLine("المتبقي على العملاء", balances)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("إجمالي الداخل", money(cashInTotal), Modifier.weight(1f))
                MetricCard("إجمالي الخارج", money(cashOutTotal), Modifier.weight(1f))
            }
        }
        item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AqsatiText("حركة الصندوق حسب الفترة", fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("يومي", "أسبوعي", "شهري", "سنوي").forEach { option ->
                            FilterChip(
                                selected = reportPeriod == option,
                                onClick = { reportPeriod = option },
                                label = { AqsatiText(option) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Surface(Modifier.size(9.dp), shape = CircleShape, color = incomingColor) {}
                            AqsatiText("الداخل", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Surface(Modifier.size(9.dp), shape = CircleShape, color = outgoingColor) {}
                            AqsatiText("الخارج", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Surface(Modifier.size(9.dp), shape = CircleShape, color = profitColor) {}
                            AqsatiText("الربح", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    val minValue = minOf(0L, months.minOfOrNull { it.profit } ?: 0L).toFloat()
                    val maxValue = maxOf(1L, months.maxOfOrNull { maxOf(it.incoming, it.outgoing, it.profit) } ?: 0L).toFloat()
                    val valueRange = (maxValue - minValue).coerceAtLeast(1f)
                    Canvas(Modifier.fillMaxWidth().height(190.dp).pointerInput(months) {
                        detectTapGestures { tap ->
                            val left = 12.dp.toPx()
                            val right = size.width - 12.dp.toPx()
                            if (months.isNotEmpty()) {
                                val fraction = ((tap.x - left) / (right - left).coerceAtLeast(1f)).coerceIn(0f, 1f)
                                selectedMonthIndex = (fraction * (months.size - 1)).toInt().coerceIn(0, months.lastIndex)
                            }
                        }
                    }) {
                        val left = 12.dp.toPx()
                        val right = size.width - 12.dp.toPx()
                        val top = 12.dp.toPx()
                        val bottom = size.height - 12.dp.toPx()
                        fun point(index: Int, value: Long): Offset {
                            val x = if (months.size <= 1) left else left + (right - left) * index / (months.size - 1)
                            val y = bottom - (bottom - top) * ((value.toFloat() - minValue) / valueRange)
                            return Offset(x, y)
                        }
                        for (i in 0 until months.size - 1) {
                            drawLine(incomingColor, point(i, months[i].incoming), point(i + 1, months[i + 1].incoming), strokeWidth = 4.dp.toPx())
                            drawLine(outgoingColor, point(i, months[i].outgoing), point(i + 1, months[i + 1].outgoing), strokeWidth = 4.dp.toPx())
                            drawLine(profitColor, point(i, months[i].profit), point(i + 1, months[i + 1].profit), strokeWidth = 4.dp.toPx())
                        }
                        months.forEachIndexed { index, month ->
                            drawCircle(incomingColor, radius = 4.dp.toPx(), center = point(index, month.incoming))
                            drawCircle(outgoingColor, radius = 4.dp.toPx(), center = point(index, month.outgoing))
                            drawCircle(profitColor, radius = 4.dp.toPx(), center = point(index, month.profit))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        months.forEach { AqsatiText(it.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (selectedMonthIndex in months.indices) {
                        val selected = months[selectedMonthIndex]
                        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primaryContainer) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AqsatiText("تفاصيل الفترة المحددة: ${selected.label}", fontWeight = FontWeight.Bold)
                                MoneyLine("الداخل", selected.incoming)
                                MoneyLine("الخارج", selected.outgoing)
                                MoneyLine("صافي الحركة", selected.incoming - selected.outgoing)
                                MoneyLine("الربح المحقق خلال الفترة", selected.profit, true)
                            }
                        }
                    }
                    AqsatiText("اضغط على أي نقطة في الرسم لعرض تفاصيل الفترة. خط الربح يوضح التحصيلات والمقدمات خلال الفترة مطروحاً منها تكاليف الشراء والمصروفات المسجلة فيها.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (latestPeriod != null && previousPeriod != null) item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.30f), tonalElevation = 1.dp) {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    AqsatiText("مقارنة آخر فترتين", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    AqsatiText("الحالية: ${latestPeriod.label} • السابقة: ${previousPeriod.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyLine("فرق الداخل", latestPeriod.incoming - previousPeriod.incoming)
                    MoneyLine("فرق الخارج", latestPeriod.outgoing - previousPeriod.outgoing)
                    MoneyLine("فرق الربح المحقق", latestPeriod.profit - previousPeriod.profit, true)
                }
            }
        }
        item { AqsatiText("تفاصيل الحركة " + reportPeriod, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        items(months) { month ->
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    AqsatiText(month.label, fontWeight = FontWeight.Bold)
                    MoneyLine("الداخل", month.incoming)
                    MoneyLine("الخارج", month.outgoing)
                    MoneyLine("صافي الحركة", month.incoming - month.outgoing)
                    MoneyLine("الربح المحقق خلال الفترة", month.profit, true)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("العقود النشطة", active.toString(), Modifier.weight(1f))
                MetricCard("العقود المكتملة", completed.toString(), Modifier.weight(1f))
            }
        }
        item {
            OutlinedButton(onClick = {
                reportPdfLanguage = reportLanguage
                reportPdfLines = buildList {
                    add(if (reportLanguage == "en") "Aqsati Financial Report" else "تقرير أقساطي المالي")
                    add((if (reportLanguage == "en") "Report date: " else "تاريخ إعداد التقرير: ") + date(System.currentTimeMillis()))
                    add((if (reportLanguage == "en") "Installment sales: " else "إجمالي قيمة عمليات التقسيط: ") + if (reportLanguage == "en") docMoney(sales) else rawMoney(sales))
                    add((if (reportLanguage == "en") "Total collected: " else "إجمالي التحصيلات: ") + if (reportLanguage == "en") docMoney(collected) else rawMoney(collected))
                    add((if (reportLanguage == "en") "Outstanding balances: " else "الأرصدة المتبقية: ") + if (reportLanguage == "en") docMoney(balances) else rawMoney(balances))
                    add((if (reportLanguage == "en") "Cash in: " else "إجمالي الداخل النقدي: ") + if (reportLanguage == "en") docMoney(cashInTotal) else rawMoney(cashInTotal))
                    add((if (reportLanguage == "en") "Cash out: " else "إجمالي الخارج النقدي: ") + if (reportLanguage == "en") docMoney(cashOutTotal) else rawMoney(cashOutTotal))
                    add((if (reportLanguage == "en") "Active contracts: " else "العقود النشطة: ") + active)
                    add((if (reportLanguage == "en") "Completed contracts: " else "العقود المكتملة: ") + completed)
                    add(if (reportLanguage == "en") "Cash movement — $reportPeriod:" else "حركة الصندوق — $reportPeriod:")
                    months.forEach { add(if (reportLanguage == "en") "${it.label}: In ${docMoney(it.incoming)} — Out ${docMoney(it.outgoing)} — Net ${docMoney(it.incoming - it.outgoing)} — Profit ${docMoney(it.profit)}" else "${it.label}: داخل ${rawMoney(it.incoming)} — خارج ${rawMoney(it.outgoing)} — صافي ${rawMoney(it.incoming - it.outgoing)} — ربح ${rawMoney(it.profit)}") }
                }
                reportPdfLauncher.launch("aqsati-financial-report.pdf")
            }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); AqsatiText("حفظ التقرير PDF")
            }
        }
        if (reportPdfStatus.isNotBlank()) item { AqsatiText(reportPdfStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        item { AqsatiText("عدد العملاء والمنتجات والتفاصيل يظهر من الأقسام المختصة، ولا تُستخدم بيانات تجريبية في هذا التقرير.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun ReceiptsPage(
    contracts: List<ContractEntity>, customers: List<CustomerEntity>,
    installments: List<InstallmentEntity>, payments: List<PaymentEntity>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var documentLanguage by remember { mutableStateOf("ar") }
    var pendingPdf by remember { mutableStateOf<Triple<String, List<String>, String>?>(null) }
    var pdfStatus by remember { mutableStateOf("") }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val content = pendingPdf
        if (uri != null && content != null) scope.launch {
            val result = runCatching {
                val bytes = withContext(Dispatchers.IO) { createArabicPdf(content.second, content.third) }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("تعذر فتح ملف PDF للحفظ.")
                }
            }
            pdfStatus = if (result.isSuccess) "تم حفظ ملف PDF بنجاح." else "تعذر إنشاء PDF: ${result.exceptionOrNull()?.message ?: "خطأ غير معروف"}"
        }
        pendingPdf = null
    }
    fun exportPdf(fileName: String, lines: List<String>) {
        pendingPdf = Triple(fileName, lines, documentLanguage)
        pdfLauncher.launch(fileName)
    }
    val receiptGroups = payments.groupBy { it.receiptNumber ?: "PAY-" + it.id }
        .values.sortedByDescending { rows -> rows.maxOfOrNull { it.paidAt } ?: 0L }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AqsatiText("لغة المستند", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    FilterChip(selected = documentLanguage == "ar", onClick = { documentLanguage = "ar" }, label = { AqsatiText("العربية") })
                    FilterChip(selected = documentLanguage == "en", onClick = { documentLanguage = "en" }, label = { AqsatiText("English") })
                }
            }
        }
        item { AqsatiText(if (documentLanguage == "en") "Contracts" else "العقود", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        if (contracts.isEmpty()) item { EmptyState("لا توجد عقود", "العقود ستظهر هنا بعد تسجيل عمليات التقسيط") }
        items(contracts, key = { "contract-pdf-" + it.id }) { contract ->
            val customer = customers.firstOrNull { it.id == contract.customerId }
            val rows = installments.filter { it.contractId == contract.id }.sortedBy { it.dueAt }
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    AqsatiText("عقد #${contract.id} • ${contract.productName}", fontWeight = FontWeight.Bold)
                    AqsatiText(customer?.fullName ?: "عميل غير معروف", style = MaterialTheme.typography.bodySmall)
                    MoneyLine("إجمالي التقسيط", contract.totalInstallmentPiasters, true)
                    MoneyLine("المقدم", contract.downPaymentPiasters)
                    AqsatiText("${rows.size} قسط • أول استحقاق: ${date(contract.firstDueAt)}", style = MaterialTheme.typography.bodySmall)
                    val contractPaid = rows.sumOf { it.paidPiasters }
                    val contractTotal = rows.sumOf { it.amountPiasters }
                    val paidCount = rows.count { it.paidPiasters >= it.amountPiasters }
                    rows.forEachIndexed { installmentIndex, installment ->
                        val installmentRemaining = (installment.amountPiasters - installment.paidPiasters).coerceAtLeast(0L)
                        val installmentPdfLines = buildList {
                            add("بيان قسط — أقساطي")
                            add("العميل: ${customer?.fullName ?: "غير معروف"}")
                            add("المنتج: ${contract.productName}")
                            add("رقم القسط: ${installmentIndex + 1} من ${rows.size}")
                            add("إجمالي المبلغ المستحق بالتقسيط: ${rawMoney(contractTotal)} جنيه")
                            add("المقدم المدفوع: ${rawMoney(contract.downPaymentPiasters)} جنيه")
                            add("قيمة هذا القسط: ${rawMoney(installment.amountPiasters)} جنيه")
                            add("المدفوع من هذا القسط: ${rawMoney(installment.paidPiasters)} جنيه")
                            add("المتبقي من هذا القسط: ${rawMoney(installmentRemaining)} جنيه")
                            add("إجمالي المدفوع من الأقساط: ${rawMoney(contractPaid)} جنيه")
                            add("إجمالي المتبقي من الأقساط: ${rawMoney((contractTotal - contractPaid).coerceAtLeast(0L))} جنيه")
                            add("الأقساط المدفوعة بالكامل: $paidCount من أصل ${rows.size}")
                            add("تاريخ الاستحقاق: ${date(installment.dueAt)}")
                            add("الحالة: ${if (installmentRemaining == 0L) "مدفوع" else if (installment.paidPiasters > 0L) "مدفوع جزئيًا" else "غير مدفوع"}")
                            add("تاريخ إصدار البيان: ${date(System.currentTimeMillis())}")
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                shareAqsatiPdf(context, "aqsati-installment-${contract.id}-${installmentIndex + 1}.pdf", installmentPdfLines)
                            }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(5.dp))
                                AqsatiText("مشاركة القسط ${installmentIndex + 1}")
                            }
                            OutlinedButton(onClick = {
                                exportPdf("aqsati-installment-${contract.id}-${installmentIndex + 1}.pdf", installmentPdfLines)
                            }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.FileDownload, null); Spacer(Modifier.width(5.dp))
                                AqsatiText("حفظ PDF")
                            }
                        }
                    }
                    OutlinedButton(onClick = {
                        val lines = if (documentLanguage == "en") buildList {
                            add("Installment Contract — Aqsati")
                            add("Contract number: #${contract.id}")
                            add("Customer: ${customer?.fullName ?: "Unknown"}")
                            add("Product: ${contract.productName}")
                            add("Contract date: ${SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(contract.createdAt))}")
                            add("Cash sale price: ${docMoney(contract.cashPricePiasters)}")
                            add("Increase rate: ${contract.increasePercent}%")
                            add("Down payment: ${docMoney(contract.downPaymentPiasters)}")
                            add("Total installment price: ${docMoney(contract.totalInstallmentPiasters)}")
                            add("Status: ${if (contract.status == "CANCELLED") "Cancelled" else if (contract.status == "COMPLETED") "Completed" else "Active"}")
                            add("Monthly installment schedule:")
                            rows.forEachIndexed { index, row ->
                                add("Installment ${index + 1} — Due: ${SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(row.dueAt))} — Amount: ${docMoney(row.amountPiasters)} — Paid: ${docMoney(row.paidPiasters)} — Remaining: ${docMoney(row.amountPiasters - row.paidPiasters)}")
                            }
                            add("Document issue date: ${SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(System.currentTimeMillis()))}")
                        } else buildList {
                            add("عقد تقسيط — أقساطي")
                            add("رقم العقد: #${contract.id}")
                            add("العميل: ${customer?.fullName ?: "غير معروف"}")
                            add("المنتج: ${contract.productName}")
                            add("تاريخ العقد: ${date(contract.createdAt)}")
                            add("سعر البيع النقدي: ${rawMoney(contract.cashPricePiasters)}")
                            add("نسبة الزيادة: ${contract.increasePercent}%")
                            add("المقدم: ${rawMoney(contract.downPaymentPiasters)}")
                            add("إجمالي التقسيط: ${rawMoney(contract.totalInstallmentPiasters)}")
                            add("الحالة: ${if (contract.status == "CANCELLED") "ملغي" else if (contract.status == "COMPLETED") "مكتمل" else "نشط"}")
                            add("جدول الأقساط الشهري:")
                            rows.forEachIndexed { index, row ->
                                add("القسط ${index + 1} — الاستحقاق: ${date(row.dueAt)} — القيمة: ${rawMoney(row.amountPiasters)} — المسدد: ${rawMoney(row.paidPiasters)} — المتبقي: ${rawMoney(row.amountPiasters - row.paidPiasters)}")
                            }
                            add("تاريخ إصدار المستند: ${date(System.currentTimeMillis())}")
                        }
                        exportPdf("aqsati-contract-${contract.id}.pdf", lines)
                    }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); AqsatiText("حفظ العقد PDF")
                    }
                }
            }
        }
        item { AqsatiText("إيصالات التحصيل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        if (receiptGroups.isEmpty()) item { EmptyState("لا توجد إيصالات تحصيل", "سيظهر هنا إيصال مستقل بعد تسجيل كل عملية تحصيل.") }
        items(receiptGroups, key = { "receipt-" + (it.firstOrNull()?.receiptNumber ?: it.first().id.toString()) }) { group ->
            val linked = group.mapNotNull { payment ->
                val installment = installments.firstOrNull { it.id == payment.installmentId }
                val contract = contracts.firstOrNull { it.id == installment?.contractId }
                if (installment == null || contract == null) null else Triple(payment, installment, contract)
            }
            val contract = linked.firstOrNull()?.third
            val customer = customers.firstOrNull { it.id == contract?.customerId }
            val receiptNo = group.firstOrNull()?.receiptNumber ?: "PAY-" + group.first().id
            val total = group.sumOf { it.amountPiasters }
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AqsatiText("إيصال $receiptNo", fontWeight = FontWeight.Bold)
                    AqsatiText((customer?.fullName ?: "عميل") + " • " + (contract?.productName ?: "عملية"), style = MaterialTheme.typography.bodySmall)
                    MoneyLine("المبلغ المستلم", total, true)
                    AqsatiText("التاريخ: ${date(group.maxOf { it.paidAt })}", style = MaterialTheme.typography.bodySmall)
                    linked.forEach { (payment, installment, _) ->
                        AqsatiText("القسط #${installment.id}: ${money(payment.amountPiasters)}", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = {
                        val lines = if (documentLanguage == "en") buildList {
                            add("Payment Receipt — Aqsati")
                            add("Receipt number: $receiptNo")
                            add("Customer: ${customer?.fullName ?: "Unknown"}")
                            add("Product: ${contract?.productName ?: "Unknown"}")
                            add("Payment date and time: ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.US).format(Date(group.maxOf { it.paidAt }))}")
                            add("Total received: ${docMoney(total)}")
                            linked.forEach { (payment, installment, _) ->
                                add("Installment #${installment.id} — Paid: ${docMoney(payment.amountPiasters)} — Remaining after payment: ${docMoney(installment.amountPiasters - installment.paidPiasters)}")
                            }
                        } else buildList {
                            add("إيصال تحصيل — أقساطي")
                            add("رقم الإيصال: $receiptNo")
                            add("العميل: ${customer?.fullName ?: "غير معروف"}")
                            add("المنتج: ${contract?.productName ?: "غير معروف"}")
                            add("تاريخ ووقت التحصيل: ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(group.maxOf { it.paidAt }))}")
                            add("إجمالي المبلغ المستلم: ${rawMoney(total)}")
                            linked.forEach { (payment, installment, _) ->
                                add("القسط #${installment.id} — المبلغ: ${rawMoney(payment.amountPiasters)} — المتبقي بعد التحصيل: ${rawMoney(installment.amountPiasters - installment.paidPiasters)}")
                            }
                        }
                        exportPdf("aqsati-receipt-$receiptNo.pdf", lines)
                    }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); AqsatiText("حفظ إيصال PDF")
                    }
                    OutlinedButton(onClick = {
                        val lines = buildList {
                            add("إيصال تحصيل — أقساطي")
                            add("رقم الإيصال: $receiptNo")
                            add("العميل: ${customer?.fullName ?: "غير معروف"}")
                            add("المنتج: ${contract?.productName ?: "غير معروف"}")
                            add("تاريخ ووقت التحصيل: ${SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale.getDefault()).format(Date(group.maxOf { it.paidAt }))}")
                            add("إجمالي المبلغ المستلم: ${rawMoney(total)} جنيه")
                            linked.forEach { (payment, installment, _) ->
                                val allRows = installments.filter { it.contractId == contract?.id }
                                val number = allRows.sortedBy { it.dueAt }.indexOfFirst { it.id == installment.id } + 1
                                add("القسط $number: المدفوع ${rawMoney(payment.amountPiasters)} جنيه — المتبقي من القسط ${rawMoney((installment.amountPiasters - installment.paidPiasters).coerceAtLeast(0L))} جنيه")
                            }
                        }
                        shareAqsatiPdf(context, "aqsati-receipt-$receiptNo.pdf", lines)
                    }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(8.dp)); AqsatiText("مشاركة الإيصال PDF")
                    }
                }
            }
        }
        if (pdfStatus.isNotBlank()) item { AqsatiText(pdfStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
    }
}

fun createArabicPdf(lines: List<String>, language: String = "ar"): ByteArray {
    val document = PdfDocument()
    val pageWidth = 595
    val pageHeight = 842
    val contentTop = 126f
    val contentBottom = 778f
    val left = 50f
    val contentWidth = 495
    val backgroundPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(246, 248, 252)
    }
    val headerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(36, 87, 166)
    }
    val titlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 20f
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    }
    val cardPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
    }
    val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(224, 230, 239)
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 1f
    }
    val textPaint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(37, 48, 65)
        textSize = 14.5f
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
    }
    val footerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(100, 112, 130)
        textSize = 10f
    }
    val alignment = if (language == "en") Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
    val direction = if (language == "en") TextDirectionHeuristics.LTR else TextDirectionHeuristics.RTL
    val prepared = lines.ifEmpty { listOf("أقساطي") }.map { sourceLine ->
        if (sourceLine.isBlank()) {
            null to null
        } else {
            val statusColor = when {
                sourceLine.startsWith("[[STATUS_PAID]]") -> android.graphics.Color.rgb(24, 122, 59)
                sourceLine.startsWith("[[STATUS_PARTIAL]]") -> android.graphics.Color.rgb(154, 106, 0)
                sourceLine.startsWith("[[STATUS_UNPAID]]") -> android.graphics.Color.rgb(180, 35, 35)
                else -> null
            }
            val line = if (statusColor != null) sourceLine.substringAfter("]]").trimStart() else sourceLine
            val linePaint = TextPaint(textPaint).apply {
                if (statusColor != null) {
                    color = statusColor
                    typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                }
            }
            val layout = StaticLayout.Builder.obtain(line, 0, line.length, linePaint, contentWidth)
                .setAlignment(alignment).setTextDirection(direction).setLineSpacing(9f, 1.12f).build()
            layout to statusColor
        }
    }
    val pages = mutableListOf<List<Pair<StaticLayout?, Int?>>>()
    var current = mutableListOf<Pair<StaticLayout?, Int?>>()
    var usedHeight = 0f
    prepared.forEach { entry ->
        val layout = entry.first
        val height = if (layout == null) 24f else layout.height.toFloat() + 18f
        if (current.isNotEmpty() && usedHeight + height > contentBottom - contentTop) {
            pages.add(current)
            current = mutableListOf()
            usedHeight = 0f
        }
        current.add(entry)
        usedHeight += height
    }
    if (current.isNotEmpty()) pages.add(current)
    pages.forEachIndexed { index, pageLines ->
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas
        canvas.drawColor(backgroundPaint.color)
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 82f, headerPaint)
        val headerTitle = if (language == "en") "Aqsati | Account Statement" else "أقساطي | بيان حساب"
        canvas.drawText(headerTitle, 38f, 51f, titlePaint)
        canvas.drawRoundRect(28f, 98f, 567f, 785f, 16f, 16f, cardPaint)
        canvas.drawRoundRect(28f, 98f, 567f, 785f, 16f, 16f, borderPaint)
        var y = contentTop
        pageLines.forEach { entry ->
            val layout = entry.first
            if (layout == null) {
                y += 24f
            } else {
                canvas.save()
                canvas.translate(left, y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + 18f
            }
        }
        canvas.drawText("Aqsati • ${index + 1}/${pages.size}", 38f, 820f, footerPaint)
        document.finishPage(page)
    }
    val output = ByteArrayOutputStream()
    document.writeTo(output)
    document.close()
    return output.toByteArray()
}
@Composable
private fun SettingsPage(
    vm: AqsatiViewModel, personalDao: PersonalInstallmentsDao, language: String, notificationsEnabled: Boolean, darkMode: Boolean,
    accentColor: Int, notificationPermissionGranted: Boolean, notificationPermissionStatus: String,
    notificationCategoryPrefs: Map<String, Boolean>, gracePeriodDays: Int, onGracePeriodDays: (Int) -> Unit,
    onNotificationCategory: (String, Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit, onAccentColor: (Int) -> Unit,
    onLanguage: (String) -> Unit, onNotifications: (Boolean) -> Unit, onDarkMode: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf("home") }
    var status by remember { mutableStateOf("") }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var pendingAutomaticRestore by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var automaticBackupFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    val privacyPrefs = remember { context.getSharedPreferences("aqsati_settings", android.content.Context.MODE_PRIVATE) }
    var hideFinancialValues by remember { mutableStateOf(privacyPrefs.getBoolean("hide_financial_values", false)) }
    var appLockEnabled by remember { mutableStateOf(privacyPrefs.getBoolean("app_lock_enabled", OwnerVault(context).hasPassword())) }
    var reminderDaysBefore by remember { mutableIntStateOf(privacyPrefs.getInt("commercial_reminder_days_before", 2).coerceIn(0, 30)) }
    var showPinChange by remember { mutableStateOf(false) }
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmNewPin by remember { mutableStateOf("") }
    var pinChangeStatus by remember { mutableStateOf("") }
    var currentCredentialType by remember { mutableStateOf(privacyPrefs.getString("app_lock_type", "pin") ?: "pin") }
    var newCredentialType by remember { mutableStateOf(privacyPrefs.getString("app_lock_type", "pin") ?: "pin") }
    var askNotificationPermission by remember { mutableStateOf(false) }
    var notificationPermissionDeclined by remember { mutableStateOf(false) }
    val english = language == "en"
    fun label(ar: String, en: String) = if (english) en else ar
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = label("جارٍ إنشاء النسخة الاحتياطية...", "Creating backup...")
            val result = runCatching {
                val json = withContext(Dispatchers.IO) { vm.exportBackupJson() }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                        ?: error(label("تعذر فتح ملف الحفظ.", "Could not open the destination file."))
                }
            }
            status = if (result.isSuccess) label("تم حفظ النسخة الاحتياطية بنجاح.", "Backup saved successfully.")
                else label("فشل إنشاء النسخة الاحتياطية.", "Backup creation failed.")
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error(label("تعذر قراءة الملف.", "Could not read the file."))
                }
            }
            if (result.isSuccess) {
                pendingRestore = result.getOrNull()
                status = label("تمت قراءة الملف. راجع التأكيد قبل استبدال بيانات التطبيق.", "File loaded. Confirm before replacing app data.")
            } else status = label("تعذرت قراءة النسخة الاحتياطية.", "Could not read the backup.")
        }
    }
    val colors = listOf(0xFF2457A6.toInt(), 0xFF2563EB.toInt(), 0xFF7C3AED.toInt(), 0xFFBE185D.toInt(),
        0xFFB45309.toInt(), 0xFF0F766E.toInt(), 0xFF475569.toInt(), 0xFF4D7C0F.toInt())
    LaunchedEffect(page) {
        if (page == "backup") {
            automaticBackupFiles = File(context.noBackupFilesDir, "aqsati_auto_backups")
                .listFiles().orEmpty()
                .filter { it.extension == "json" && (it.name.startsWith("commercial-") || it.name.startsWith("personal-")) }
                .sortedByDescending { it.lastModified() }
        }
    }
    BackHandler(enabled = page != "home") { page = "home" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (page != "home") {
                IconButton(onClick = { page = "home" }) {
                    Icon(if (english) Icons.Rounded.ArrowBack else Icons.Rounded.ArrowForward, contentDescription = label("رجوع", "Back"))
                }
            }
            AqsatiText(when (page) {
                "language" -> label("لغة التطبيق", "App language")
                "alerts" -> label("الإشعارات والتنبيهات", "Notifications")
                "grace" -> label("فترة السماح للأقساط", "Installment grace period")
                "activity" -> label("سجل النشاط", "Activity history")
                "appearance" -> label("المظهر والألوان", "Appearance & colors")
                "backup" -> label("النسخ الاحتياطي والاستعادة", "Backup & restore")
                "privacy" -> label("الأمان والخصوصية", "Security & privacy")
                else -> label("الإعدادات", "Settings")
            }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        }
        if (page == "home") {
            AqsatiText(label("تحكم في إعدادات التطبيق من صفحات مستقلة.", "Manage app preferences in dedicated pages."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val rows = listOf(
                Triple("language", label("اللغة", "Language"), label("العربية الفصحى أو اللهجة المصرية أو الإنجليزية", "Standard Arabic, Egyptian Arabic or English")),
                Triple("alerts", label("الإشعارات والتنبيهات", "Notifications"), label("صلاحية الإشعارات والتحكم في كل نوع", "Permission and per-type controls")),
                Triple("grace", label("فترة السماح للأقساط", "Installment grace period"), label("تحديد عدد أيام السماح قبل تسجيل التأخير", "Days allowed before marking an installment late")),
                Triple("activity", label("سجل النشاط", "Activity history"), label("كل الأحداث والتعديلات داخل التطبيق", "All app events and changes")),
                Triple("appearance", label("المظهر والألوان", "Appearance & colors"), label("الوضع الليلي ولون الواجهة", "Dark mode and app accent color")),
                Triple("backup", label("النسخ الاحتياطي والاستعادة", "Backup & restore"), label("حفظ بياناتك أو استعادتها", "Save or restore your data")),
                Triple("privacy", label("الأمان والخصوصية", "Security & privacy"), label("حماية البيانات والتفضيلات", "Data protection and preferences"))
            )
            rows.forEach { row ->
                Surface(Modifier.fillMaxWidth().clickable { page = row.first }, shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val iconAndTint = when (row.first) {
                            "language" -> Icons.Rounded.Language to Color(0xFF2563EB)
                            "alerts" -> Icons.Rounded.NotificationsActive to Color(0xFF0D9488)
                            "grace" -> Icons.Rounded.Schedule to Color(0xFFD97706)
                            "activity" -> Icons.Rounded.History to Color(0xFF7C3AED)
                            "appearance" -> Icons.Rounded.Palette to Color(0xFFDB2777)
                            "backup" -> Icons.Rounded.Backup to Color(0xFF0891B2)
                            else -> Icons.Rounded.Security to Color(0xFF64748B)
                        }
                        Surface(shape = CircleShape, color = iconAndTint.second.copy(alpha = 0.13f), modifier = Modifier.size(46.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(iconAndTint.first, null, tint = iconAndTint.second) }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AqsatiText(row.second, fontWeight = FontWeight.Bold)
                            AqsatiText(row.third, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if (english) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft, null)
                    }
                }
            }
        } else if (page == "language") {
            AqsatiText(label("اختيار لغة واجهة التطبيق", "Choose the app interface language"), fontWeight = FontWeight.Bold)
            listOf("ar" to label("العربية الفصحى", "Standard Arabic"), "eg" to label("اللهجة المصرية", "Egyptian Arabic"), "en" to "English").forEach { option ->
                Surface(Modifier.fillMaxWidth().clickable { onLanguage(option.first) }, shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = language == option.first, onClick = { onLanguage(option.first) })
                        AqsatiText(option.second)
                    }
                }
            }
        } else if (page == "activity") {
            AqsatiText(label("سجل النشاط الكامل موجود في قسم المزيد.", "Full activity history is available under More."), style = MaterialTheme.typography.bodySmall)
        } else if (page == "alerts") {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AqsatiText(label("إذن الإشعارات", "Notification permission"), fontWeight = FontWeight.Bold)
                    AqsatiText(if (notificationPermissionGranted && !notificationPermissionDeclined) label("مسموح: يمكن للتطبيق إرسال الإشعارات.", "Allowed: app notifications are enabled.") else label("غير مسموح: لن تصلك إشعارات حتى تمنح الإذن.", "Not allowed: notifications are blocked until permission is granted."), color = if (notificationPermissionGranted && !notificationPermissionDeclined) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    AqsatiText(notificationPermissionStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { askNotificationPermission = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.NotificationsActive, null); Spacer(Modifier.width(8.dp)); AqsatiText(label("إدارة سماح الإشعارات", "Manage notification permission")) }
                    HorizontalDivider()
                    AqsatiText(label("أنواع إشعارات النشاط التجاري", "Business notification types"), fontWeight = FontWeight.Bold)
                    listOf("customers" to label("العملاء: إضافة وتعديل وحذف", "Customers: add, edit, delete"), "contracts" to label("المنتجات وعمليات التقسيط", "Products and contracts"), "payments" to label("التحصيلات وسداد الأقساط", "Payments and collections"), "installments" to label("تغيير مواعيد الأقساط", "Installment schedule changes"), "expenses" to label("إضافة المصروفات", "Expenses"), "cash" to label("حركات الصندوق", "Cash movements"), "personal" to label("أحداث أقساطي الشخصية", "Personal installment activity")).forEach { (key, title) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { AqsatiText(title, fontWeight = FontWeight.Medium); AqsatiText(if (notificationCategoryPrefs[key] != false) label("مفعّل", "On") else label("متوقف", "Off"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; Switch(checked = notificationCategoryPrefs[key] != false, onCheckedChange = { onNotificationCategory(key, it) }) }
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { AqsatiText(label("تذكيرات الأقساط المستحقة والمتأخرة", "Due and overdue installment reminders"), fontWeight = FontWeight.SemiBold); AqsatiText(label("تشغيل أو إيقاف التذكيرات الدورية.", "Enable or disable scheduled reminders."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Switch(checked = notificationsEnabled, onCheckedChange = onNotifications)
                    }
                    HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AqsatiText(label("موعد التذكير قبل الاستحقاق", "Reminder lead time"), fontWeight = FontWeight.Bold)
                        AqsatiText(
                            if (reminderDaysBefore == 0) label("التذكير في يوم الاستحقاق", "Reminder on the due date")
                            else label("سيصل التذكير قبل الموعد بـ $reminderDaysBefore يوم", "Reminder arrives $reminderDaysBefore days before the due date"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(value = reminderDaysBefore.toFloat(), onValueChange = {
                            reminderDaysBefore = it.toInt()
                            privacyPrefs.edit().putInt("commercial_reminder_days_before", reminderDaysBefore).apply()
                        }, valueRange = 0f..30f, steps = 29)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            AqsatiText(label("يوم الاستحقاق", "Due date"), style = MaterialTheme.typography.labelSmall)
                            AqsatiText(label("30 يومًا", "30 days"), style = MaterialTheme.typography.labelSmall)
                        }
                        if (reminderDaysBefore == 2) AqsatiText(label("يومان — الإعداد الافتراضي", "2 days — default"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        } else if (page == "grace") {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = Color(0xFFD97706).copy(alpha = 0.13f), modifier = Modifier.size(46.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Schedule, null, tint = Color(0xFFD97706)) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            AqsatiText(label("فترة السماح بعد الاستحقاق", "Grace period after due date"), fontWeight = FontWeight.Bold)
                            AqsatiText(label("لا يُصنّف القسط متأخرًا قبل انتهاء هذه المدة.", "An installment is not late until this period ends."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    AqsatiText(label("المدة الحالية: $gracePeriodDays يوم", "Current period: $gracePeriodDays days"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Slider(value = gracePeriodDays.toFloat(), onValueChange = { onGracePeriodDays(it.toInt()) }, valueRange = 0f..7f, steps = 6)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        AqsatiText(label("بدون سماح", "No grace"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AqsatiText(label("7 أيام", "7 days"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (gracePeriodDays == 2) AqsatiText(label("يومان — الإعداد الافتراضي", "2 days — default setting"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                }
            }
        } else if (page == "appearance") {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        AqsatiText(label("الوضع الليلي", "Dark mode"), fontWeight = FontWeight.SemiBold)
                        AqsatiText(label("يتم حفظ اختيارك على الجهاز.", "Your choice is saved on this device."), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = darkMode, onCheckedChange = onDarkMode)
                }
            }
            AqsatiText(label("لون التطبيق", "App accent color"), fontWeight = FontWeight.Bold)
            AqsatiText(label("اختر اللون الذي يناسبك.", "Choose your preferred accent color."), style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                colors.forEach { color ->
                    Surface(Modifier.size(38.dp).clickable { onAccentColor(color) }, shape = CircleShape, color = Color(color)) {
                        Box(contentAlignment = Alignment.Center) { if (accentColor == color) Icon(Icons.Rounded.Check, null, tint = Color.White) }
                    }
                }
            }
        } else if (page == "backup") {
            AqsatiText(label("النسخ التلقائية منفصلة: النشاط التجاري وأقساطي الشخصية. اختر أي نسخة لاستعادتها؛ ستُستبدل بيانات القسم المطابق فقط.", "Automatic backups are separate: business and personal. Choose a backup to restore; only the matching module will be replaced."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (automaticBackupFiles.isEmpty()) {
                EmptyState(label("لا توجد نسخ تلقائية بعد", "No automatic backups yet"), label("ستظهر النسخة الأولى بعد تشغيل مهمة النسخ الاحتياطي.", "The first backup will appear after the backup worker runs."))
            } else {
                AqsatiText(label("النسخ التلقائية المتاحة", "Available automatic backups"), fontWeight = FontWeight.Bold)
                automaticBackupFiles.forEach { backupFile ->
                    val isPersonal = backupFile.name.startsWith("personal-")
                    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Backup, null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                AqsatiText(if (isPersonal) label("أقساطي الشخصية", "Personal installments") else label("النشاط التجاري", "Business data"), fontWeight = FontWeight.SemiBold)
                                AqsatiText(java.text.SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault()).format(Date(backupFile.lastModified())), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    val loaded = runCatching { withContext(Dispatchers.IO) { backupFile.readText(Charsets.UTF_8) } }
                                    loaded.onSuccess { json -> pendingAutomaticRestore = isPersonal to json }
                                        .onFailure { status = label("تعذرت قراءة النسخة التلقائية.", "Could not read the automatic backup.") }
                                }
                            }) { AqsatiText(label("استعادة", "Restore")) }
                        }
                    }
                }
            }
            AqsatiText(label("يمكنك أيضاً إنشاء نسخة يدوية خارجية من بيانات النشاط التجاري واستعادتها من هنا.", "You can also create and restore a separate manual export of commercial data here."),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            OutlinedButton(onClick = { exportLauncher.launch("aqsati-backup.json") }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.CloudDownload, null); Spacer(Modifier.width(8.dp)); AqsatiText(label("إنشاء نسخة احتياطية", "Create backup"))
            }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Restore, null); Spacer(Modifier.width(8.dp)); AqsatiText(label("استعادة نسخة احتياطية", "Restore backup"))
            }
            if (status.isNotBlank()) AqsatiText(status, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        } else if (page == "privacy") {
            InfoCard(label("حماية البيانات", "Data protection"),
                label("بيانات تكلفة الشراء الحساسة محفوظة بصورة مشفرة على الجهاز. قفل التطبيق يطلب رمز الحماية عند فتح التطبيق وبعد مغادرته.", "Sensitive purchase-cost data is encrypted on device. App lock requests your PIN on launch and after leaving the app."),
                label("تفضيلات اللغة والمظهر والتنبيهات محفوظة محلياً.", "Language, appearance and notification preferences are stored locally."))
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AqsatiText(label("إخفاء الأرقام المالية", "Hide financial amounts"), fontWeight = FontWeight.Bold)
                        AqsatiText(label("يخفي المبالغ المعروضة داخل التطبيق دون تغيير البيانات أو الحسابات أو ملفات PDF المصدّرة.", "Masks amounts shown in the app without changing stored data, calculations or exported PDFs."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = hideFinancialValues, onCheckedChange = {
                        hideFinancialValues = it
                        FinancialPrivacy.hidden = it
                        privacyPrefs.edit().putBoolean("hide_financial_values", it).apply()
                        vm.recordExternalActivity("settings", if (it) "تفعيل إخفاء الأرقام المالية" else "إيقاف إخفاء الأرقام المالية")
                    })
                }
            }
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AqsatiText(label("قفل التطبيق", "App lock"), fontWeight = FontWeight.Bold)
                        AqsatiText(label("عند التفعيل سيطلب التطبيق وسيلة الحماية عند فتحه والعودة إليه. عند الإيقاف لن يطلب رمزًا.", "When enabled, the app asks for your security method on launch and return. When disabled, no credential is required."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = appLockEnabled,
                        onCheckedChange = { enabled ->
                            appLockEnabled = enabled
                            privacyPrefs.edit().putBoolean("app_lock_enabled", enabled).apply()
                            status = if (enabled) label("تم تفعيل قفل التطبيق. سيُطلب إعداد وسيلة حماية إذا لم تكن موجودة.", "App lock enabled. Set up a security method if none exists.")
                                else label("تم إيقاف قفل التطبيق.", "App lock disabled.")
                            vm.recordExternalActivity("settings", if (enabled) "تفعيل قفل التطبيق" else "إيقاف قفل التطبيق")
                        }
                    )
                }
            }
            Button(onClick = { showPinChange = true; currentPin = ""; newPin = ""; confirmNewPin = ""; pinChangeStatus = "" }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Password, null); Spacer(Modifier.width(8.dp)); AqsatiText(label("تغيير وسيلة الحماية", "Change security method"))
            }
            AqsatiText(label("رمز الحماية يُخزّن كقيمة مشتقة آمنة، ولا يتم حفظ الرمز نفسه كنص.", "The PIN is stored as a secure derived hash; the PIN itself is not stored as plain text."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (showPinChange) AlertDialog(
        onDismissRequest = { showPinChange = false },
        title = { AqsatiText(label("تغيير وسيلة الحماية", "Change security method")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AqsatiText(label("وسيلة الحماية الحالية", "Current security method"), fontWeight = FontWeight.SemiBold)
                if (currentCredentialType == "pattern") PatternLockInput(onPatternChange = { currentPin = it })
                else OutlinedTextField(currentPin, { currentPin = if (currentCredentialType == "pin") it.filter(Char::isDigit).take(12) else it.take(64) }, label = { AqsatiText(label("بيانات الحماية الحالية", "Current credential")) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                Divider()
                AqsatiText(label("اختر طريقة الحماية الجديدة", "Choose a new security method"), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = newCredentialType == "pin", onClick = { newCredentialType = "pin"; newPin = ""; confirmNewPin = "" }, label = { AqsatiText("PIN") })
                    FilterChip(selected = newCredentialType == "pattern", onClick = { newCredentialType = "pattern"; newPin = ""; confirmNewPin = "" }, label = { AqsatiText("نمط") })
                    FilterChip(selected = newCredentialType == "password", onClick = { newCredentialType = "password"; newPin = ""; confirmNewPin = "" }, label = { AqsatiText(label("كلمة مرور", "Password")) })
                }
                if (newCredentialType == "pattern") {
                    AqsatiText(label("ارسم النمط الجديد (4 نقاط على الأقل)", "Draw the new pattern (at least 4 dots)"), style = MaterialTheme.typography.bodySmall)
                    PatternLockInput(onPatternChange = { newPin = it })
                    AqsatiText(label("أعد رسم النمط للتأكيد", "Draw the pattern again to confirm"), style = MaterialTheme.typography.bodySmall)
                    PatternLockInput(onPatternChange = { confirmNewPin = it })
                } else {
                    OutlinedTextField(newPin, { newPin = if (newCredentialType == "pin") it.filter(Char::isDigit).take(12) else it.take(64) }, label = { AqsatiText(label("وسيلة الحماية الجديدة (4 خانات على الأقل)", "New credential (at least 4 characters)")) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    OutlinedTextField(confirmNewPin, { confirmNewPin = if (newCredentialType == "pin") it.filter(Char::isDigit).take(12) else it.take(64) }, label = { AqsatiText(label("تأكيد وسيلة الحماية", "Confirm credential")) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                }
                if (pinChangeStatus.isNotBlank()) AqsatiText(pinChangeStatus, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (newPin != confirmNewPin) pinChangeStatus = label("الرمزان الجديدان غير متطابقين.", "The new PINs do not match.")
                else scope.launch {
                    val result = vm.changeAppPin(currentPin, newPin)
                    if (result.isSuccess) {
                        showPinChange = false
                        privacyPrefs.edit().putString("app_lock_type", newCredentialType).apply()
                        currentCredentialType = newCredentialType
                        currentPin = ""; newPin = ""; confirmNewPin = ""
                        status = label("تم تغيير وسيلة الحماية بنجاح.", "Security method changed successfully.")
                    } else pinChangeStatus = result.exceptionOrNull()?.message ?: label("تعذر تغيير وسيلة الحماية.", "Could not change security method.")
                }
            }, enabled = currentPin.isNotBlank() && newPin.length >= 4 && confirmNewPin.isNotBlank()) { AqsatiText(label("حفظ وسيلة الحماية الجديدة", "Save new security method")) }
        },
        dismissButton = { TextButton(onClick = { showPinChange = false }) { AqsatiText(label("إلغاء", "Cancel")) } }
    )
    if (askNotificationPermission) AlertDialog(onDismissRequest = { askNotificationPermission = false; notificationPermissionDeclined = true }, title = { AqsatiText(label("السماح بإشعارات أقساطي؟", "Allow Aqsati notifications?")) }, text = { AqsatiText(label("هل تسمح للتطبيق بإرسال إشعارات عند إضافة أو تعديل أو تحصيل أي بيانات؟ عند الموافقة سيطلب أندرويد الإذن، ثم يفتح إعدادات إشعارات التطبيق.", "Allow the app to send notifications for changes and payments? Android will request permission, then open this app's notification settings.")) }, confirmButton = { Button(onClick = { askNotificationPermission = false; notificationPermissionDeclined = false; onRequestNotificationPermission() }) { AqsatiText(label("السماح", "Allow")) } }, dismissButton = { TextButton(onClick = { askNotificationPermission = false; notificationPermissionDeclined = true }) { AqsatiText(label("عدم السماح", "Don't allow")) } })
    pendingAutomaticRestore?.let { (isPersonal, json) ->
        AlertDialog(
            onDismissRequest = { pendingAutomaticRestore = null },
            title = { AqsatiText(label("تأكيد استعادة النسخة التلقائية", "Confirm automatic restore")) },
            text = { AqsatiText(if (isPersonal) label("سيتم استبدال بيانات «أقساطي الشخصية» فقط. لن تتأثر بيانات النشاط التجاري.", "Only Personal Installments data will be replaced. Business data will not be affected.") else label("سيتم استبدال بيانات النشاط التجاري فقط. لن تتأثر بيانات «أقساطي الشخصية».", "Only business data will be replaced. Personal Installments data will not be affected.")) },
            confirmButton = {
                Button(onClick = {
                    pendingAutomaticRestore = null
                    scope.launch {
                        status = label("جارٍ استعادة النسخة التلقائية...", "Restoring automatic backup...")
                        val result = runCatching {
                            if (isPersonal) {
                                val oldPurchases = withContext(Dispatchers.IO) { personalDao.backupPurchases() }
                                vm.restorePersonalBackupJson(json)
                                oldPurchases.forEach { PersonalReminderScheduler.cancelPurchase(context, it.id) }
                                val restoredPurchases = withContext(Dispatchers.IO) { personalDao.backupPurchases() }
                                val restoredInstallments = withContext(Dispatchers.IO) { personalDao.backupInstallments() }
                                restoredPurchases.forEach { purchase ->
                                    restoredInstallments.filter { it.purchaseId == purchase.id && it.paidPiasters < it.amountPiasters }
                                        .forEach { installment ->
                                            PersonalReminderScheduler.schedule(context, purchase.id, installment.id, installment.dueAt,
                                                purchase.reminderDaysBefore, purchase.reminderHour, purchase.reminderMinute)
                                        }
                                }
                            } else vm.restoreBackupJson(json)
                        }
                        status = if (result.isSuccess) label("تمت استعادة النسخة التلقائية بنجاح.", "Automatic backup restored successfully.")
                            else label("فشلت الاستعادة: ", "Restore failed: ") + (result.exceptionOrNull()?.message ?: "")
                        automaticBackupFiles = File(context.noBackupFilesDir, "aqsati_auto_backups").listFiles().orEmpty()
                            .filter { it.extension == "json" && (it.name.startsWith("commercial-") || it.name.startsWith("personal-")) }
                            .sortedByDescending { it.lastModified() }
                    }
                }) { AqsatiText(label("استعادة الآن", "Restore now")) }
            },
            dismissButton = { TextButton(onClick = { pendingAutomaticRestore = null }) { AqsatiText(label("إلغاء", "Cancel")) } }
        )
    }
    pendingRestore?.let { json ->
        AlertDialog(onDismissRequest = { pendingRestore = null },
            title = { AqsatiText(label("تأكيد استعادة البيانات", "Confirm data restore")) },
            text = { AqsatiText(label("استعادة النسخة ستستبدل بيانات التطبيق الحالية. أنشئ نسخة احتياطية قبل المتابعة.", "Restoring this backup replaces current app data. Create a backup before continuing.")) },
            confirmButton = { Button(onClick = {
                pendingRestore = null
                scope.launch {
                    status = label("جارٍ التحقق من النسخة واستعادة البيانات...", "Validating and restoring backup...")
                    val result = runCatching { vm.restoreBackupJson(json) }
                    status = if (result.isSuccess) label("تمت استعادة البيانات بنجاح.", "Data restored successfully.")
                        else label("تعذرت استعادة البيانات. تحقق من ملف النسخة.", "Restore failed. Check the backup file.")
                }
            }) { AqsatiText(label("استعادة واستبدال البيانات", "Restore and replace data")) } },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { AqsatiText(label("إلغاء", "Cancel")) } }
        )
    }
}
@Composable
private fun MorePage(onSelect: (Page) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Page.EXPENSES, Page.REPORTS, Page.RECEIPTS).forEach { page ->
            OutlinedButton(onClick = { onSelect(page) }, modifier = Modifier.fillMaxWidth()) { AqsatiText(page.title) }
        }
    }
}

@Composable
private fun SettingsRow(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        AqsatiText(title, fontWeight = FontWeight.SemiBold)
        AqsatiText(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoCard(title: String, line1: String, line2: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            AqsatiText(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            AqsatiText(line1, style = MaterialTheme.typography.bodyMedium)
            AqsatiText(line2, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(Icons.Rounded.Inbox, null, Modifier.padding(13.dp), tint = MaterialTheme.colorScheme.primary)
            }
            AqsatiText(title, fontWeight = FontWeight.Bold)
            AqsatiText(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AddCustomerDialog(onDismiss: () -> Unit, onSave: (String, String, String, String, String, String?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var nationalId by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { AqsatiText("إضافة عميل") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { AqsatiText("الاسم بالكامل *") }, singleLine = true)
            OutlinedTextField(phone, { phone = it }, label = { AqsatiText("رقم الهاتف (اختياري)") }, singleLine = true)
            OutlinedTextField(address, { address = it }, label = { AqsatiText("العنوان (اختياري)") })
            OutlinedTextField(nationalId, { nationalId = it }, label = { AqsatiText("الرقم القومي (اختياري)") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, label = { AqsatiText("ملاحظات (اختياري)") })
            PhotoPickerRow(photoUri, { photoUri = it })
        }
    }, confirmButton = { Button(onClick = { onSave(name, phone, address, nationalId, notes, photoUri) }, enabled = name.isNotBlank()) { AqsatiText("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } })
}


@Composable
private fun PaymentDialog(item: InstallmentEntity, onDismiss: () -> Unit, onSave: (Long, Boolean) -> Unit) {
    var amount by remember(item.id) { mutableStateOf(String.format(Locale.US, "%.2f", (item.amountPiasters - item.paidPiasters) / 100.0)) }
    var automatic by remember(item.id) { mutableStateOf(true) }
    AlertDialog(onDismissRequest = onDismiss, title = { AqsatiText("تسجيل تحصيل") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AqsatiText("القسط المحدد: #" + item.id)
            AqsatiText("المتبقي في القسط: " + money(item.amountPiasters - item.paidPiasters))
            AqsatiText("طريقة توزيع المبلغ", fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = automatic, onClick = { automatic = true }); AqsatiText("تلقائي: أقدم قسط غير مكتمل أولاً") }
            Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = !automatic, onClick = { automatic = false }); AqsatiText("يدوي: القسط المحدد فقط") }
            OutlinedTextField(amount, { amount = it }, label = { AqsatiText("المبلغ المحصل بالجنيه") }, singleLine = true)
            AqsatiText(if (automatic) "سيتم توزيع المبلغ على أقدم الأقساط غير المكتملة لهذه العملية." else "سيتم توجيه المبلغ للقسط المحدد فقط.", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = {
        Button(onClick = { onSave(parseMoney(amount), automatic) }, enabled = parseMoney(amount) > 0 && (automatic || parseMoney(amount) <= item.amountPiasters - item.paidPiasters)) { AqsatiText("تأكيد التحصيل") }
    }, dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } })
}

@Composable
private fun AddExpenseDialog(onDismiss: () -> Unit, onSave: (String, Long, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("عام") }
    AlertDialog(onDismissRequest = onDismiss, title = { AqsatiText("إضافة مصروف") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { AqsatiText("اسم المصروف") })
            OutlinedTextField(amount, { amount = it }, label = { AqsatiText("المبلغ بالجنيه") })
            OutlinedTextField(category, { category = it }, label = { AqsatiText("التصنيف") })
        }
    }, confirmButton = { Button(onClick = { onSave(title, parseMoney(amount), category) }, enabled = title.isNotBlank() && parseMoney(amount) > 0) { AqsatiText("حفظ المصروف") } },
        dismissButton = { TextButton(onClick = onDismiss) { AqsatiText("إلغاء") } })
}

private fun parseMoney(value: String): Long {
    val normalized = value.trim().replace(',', '.')
    return ((normalized.toDoubleOrNull() ?: 0.0) * 100.0).toLong()
}
private fun money(piasters: Long): String = FinancialPrivacy.display(piasters)
private fun rawMoney(piasters: Long): String = "%,.2f ج.م".format(Locale.US, piasters / 100.0)
private fun docMoney(piasters: Long): String = String.format(Locale.US, "%.2f EGP", piasters / 100.0)
private fun date(time: Long): String = SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(time))

@Composable
private fun AssistantBubble(onClick: () -> Unit) {
    var label by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val phrase = "المساعد الذكي"
        while (true) {
            label = ""
            phrase.forEach { char -> label += char; delay(145) }
            delay(3000)
            while (label.isNotEmpty()) { label = label.dropLast(1); delay(115) }
            delay(1000)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        if (label.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 7.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
            ) {
                AqsatiText(label, Modifier.padding(horizontal = 13.dp, vertical = 10.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(68.dp)) {
            Surface(
                modifier = Modifier.size(66.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {}
            FloatingActionButton(
                onClick = onClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp, pressedElevation = 12.dp),
                modifier = Modifier.size(54.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = "فتح المساعد الذكي", modifier = Modifier.size(28.dp))
            }
        }
    }
}

private data class AssistantAction(val key: String, val title: String, val description: String)
private data class AssistantFolder(
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: Color,
    val actions: List<AssistantAction>
)

@Composable
private fun AssistantDialog(
    vm: AqsatiViewModel,
    customers: List<CustomerEntity>,
    contracts: List<ContractEntity>,
    installments: List<InstallmentEntity>,
    payments: List<PaymentEntity>,
    expenseItems: List<ExpenseEntity>,
    onDismiss: () -> Unit,
    onNavigate: (Page) -> Unit,
    onOpenRecord: (Long, Long?, Long?) -> Unit,
    customerCount: Int,
    contractCount: Int,
    overdueCount: Int,
    todayCount: Int,
    remainingCount: Int,
    activeCount: Int,
    completedCount: Int,
    collectedAmount: Long,
    salesAmount: Long,
    expensesAmount: Long,
    expectedProfitAmount: Long,
    realizedProfitAmount: Long,
    cashBalance: Long,
    graceMillis: Long
) {
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val unpaid = installments.filter { it.status != "CANCELLED" && it.paidPiasters < it.amountPiasters }
    val overdue = unpaid.filter { it.dueAt + graceMillis <= now }.sortedBy { it.dueAt }
    val today = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0) }
    val upcoming = unpaid.filter { it.dueAt >= today.timeInMillis && it.dueAt < today.clone().let { c -> (c as Calendar).apply { add(Calendar.DAY_OF_YEAR, 7) }.timeInMillis } }.sortedBy { it.dueAt }
    val folders = listOf(
        AssistantFolder("لوحة المعلومات", "ملخص النشاط والأرقام الرئيسية", Icons.Rounded.Dashboard, Color(0xFF3978C8), listOf(
            AssistantAction("summary","ملخص النشاط الآن","المبيعات والتحصيلات والمصروفات والأرباح"),
            AssistantAction("sales","إجمالي المبيعات","عرض إجمالي المبيعات المسجلة"),
            AssistantAction("profits","الأرباح المتوقعة والفعلية","مقارنة الربح المتوقع بالمتحقق"),
            AssistantAction("top_products","أكثر المنتجات ربحًا","ترتيب المنتجات حسب الربح المتوقع"),
            AssistantAction("top_expenses","أكبر بنود المصروفات","معرفة أكثر تصنيف تم الصرف عليه")
        )),
        AssistantFolder("الأقساط والمواعيد", "متابعة المتأخر والمستحق والقريب", Icons.Rounded.EventNote, Color(0xFFD45B55), listOf(
            AssistantAction("overdue","الأقساط المتأخرة ($overdueCount)","اسم العميل والمنتج والمبلغ وتاريخ الاستحقاق"),
            AssistantAction("today","الأقساط المستحقة اليوم ($todayCount)","الأقساط المطلوب تحصيلها اليوم"),
            AssistantAction("upcoming","الأقساط خلال 7 أيام","المواعيد القادمة والمبالغ المطلوبة"),
            AssistantAction("unpaid","كل الأقساط غير المكتملة ($remainingCount)","كل المبالغ المتبقية"),
            AssistantAction("paid","الأقساط المكتملة","عرض الأقساط التي تم سدادها بالكامل")
        )),
        AssistantFolder("العملاء", "إضافة العملاء وإدارة ملفاتهم", Icons.Rounded.PeopleAlt, Color(0xFF27966B), listOf(
            AssistantAction("add_customer","إضافة عميل جديد","إدخال البيانات ثم مراجعتها قبل الحفظ"),
            AssistantAction("add_contract","إضافة منتج وعملية تقسيط","اختيار العميل وإدخال بيانات المنتج وجدول الأقساط"),
            AssistantAction("find_customer","البحث عن عميل","اختيار عميل وفتح ملفه"),
            AssistantAction("edit_customer","تعديل اسم عميل","اختيار العميل ومراجعة الاسم الجديد"),
            AssistantAction("delete_customer","حذف عميل","عرض العميل وتأكيد الحذف قبل التنفيذ"),
            AssistantAction("customers","كل العملاء ($customerCount)","فتح إدارة العملاء"),
            AssistantAction("regular","العملاء المنتظمون","متابعة العملاء المنتظمين"),
            AssistantAction("late_customers","العملاء المتأخرون","متابعة العملاء المتأخرين")
        )),
        AssistantFolder("المنتجات والعمليات", "إدارة المنتجات وعمليات التقسيط", Icons.Rounded.Inventory2, Color(0xFFC58A32), listOf(
            AssistantAction("find_product","البحث عن منتج أو عملية","اختيار العملية وفتح تفاصيلها"),
            AssistantAction("edit_product","تعديل اسم منتج","مراجعة الاسم الجديد قبل الحفظ"),
            AssistantAction("delete_product","حذف عملية تقسيط","مراجعة بيانات العملية قبل الحذف"),
            AssistantAction("contracts","كل عمليات التقسيط ($contractCount)","عرض العمليات"),
            AssistantAction("active","العمليات النشطة ($activeCount)","عرض العمليات النشطة"),
            AssistantAction("completed","العمليات المكتملة ($completedCount)","عرض العمليات المكتملة"),
            AssistantAction("receipts","العقود والإيصالات","فتح المستندات والإيصالات")
        )),
        AssistantFolder("التحصيلات والمدفوعات", "تسجيل ومراجعة المبالغ المحصلة", Icons.Rounded.Payments, Color(0xFF248F9A), listOf(
            AssistantAction("record_payment","تسجيل دفعة قسط","اختيار القسط وإدخال المبلغ ثم التأكيد"),
            AssistantAction("payments","سجل التحصيلات: ${money(collectedAmount)}","فتح سجل المدفوعات"),
            AssistantAction("installments","كل الأقساط","فتح جدول الأقساط"),
            AssistantAction("receipts","الإيصالات","فتح الإيصالات")
        )),
        AssistantFolder("المصروفات", "إضافة ومراجعة المصروفات", Icons.Rounded.ReceiptLong, Color(0xFFB56A39), listOf(
            AssistantAction("add_expense","إضافة مصروف جديد","إدخال التفاصيل ومراجعتها قبل التسجيل"),
            AssistantAction("expenses","إجمالي المصروفات: ${money(expensesAmount)}","فتح سجل المصروفات"),
            AssistantAction("reports","تقارير المصروفات","عرض التقارير المالية")
        )),
        AssistantFolder("الأرباح والمبيعات", "تحليل المبيعات والربحية", Icons.Rounded.TrendingUp, Color(0xFF29966B), listOf(
            AssistantAction("sales","إجمالي المبيعات: ${money(salesAmount)}","عرض المبيعات"),
            AssistantAction("profits","الأرباح المتوقعة: ${money(expectedProfitAmount)}","عرض الأرباح المتوقعة والفعلية"),
            AssistantAction("top_products","أكثر المنتجات ربحًا","ترتيب المنتجات حسب الربح"),
            AssistantAction("top_expenses","أكثر المصروفات","ترتيب المصروفات حسب التصنيف")
        )),
        AssistantFolder("الخزينة ورأس المال", "متابعة رصيد وحركة الصندوق", Icons.Rounded.AccountBalanceWallet, Color(0xFF7355B5), listOf(
            AssistantAction("cash","رصيد الصندوق: ${money(cashBalance)}","عرض رصيد الصندوق"),
            AssistantAction("cash","حركة الصندوق","فتح الحركات الواردة والمنصرفة"),
            AssistantAction("payments","إجمالي التحصيلات","فتح سجل التحصيلات")
        )),
        AssistantFolder("الإشعارات والتذكيرات", "إدارة التنبيهات ومواعيدها", Icons.Rounded.NotificationsActive, Color(0xFFB64C82), listOf(
            AssistantAction("notifications","مركز الإشعارات","فتح الإشعارات"),
            AssistantAction("settings","إعدادات الإشعارات","فتح إعدادات التطبيق")
        )),
        AssistantFolder("سجل النشاط والاستعادة", "مراجعة التغييرات والتراجع عنها", Icons.Rounded.History, Color(0xFF557B9D), listOf(
            AssistantAction("activity","سجل النشاط","عرض العمليات السابقة"),
            AssistantAction("undo","التراجع عن آخر تغيير","التراجع متاح ضمن مهلة التطبيق وبشروط الأمان"),
            AssistantAction("trash","سلة المحذوفات","مراجعة العناصر المحذوفة")
        )),
        AssistantFolder("النسخ الاحتياطي والحماية", "حماية البيانات والإعدادات", Icons.Rounded.Security, Color(0xFF687C8D), listOf(
            AssistantAction("backup","النسخ الاحتياطي","إنشاء أو استعادة نسخة احتياطية"),
            AssistantAction("settings","إعدادات التطبيق","فتح إعدادات التطبيق")
        )),
        AssistantFolder("أقساطي الشخصية", "إدارة مشترياتك الشخصية باستقلال تام", Icons.Rounded.Person, Color(0xFF9B68BD), listOf(
            AssistantAction("personal","فتح أقساطي الشخصية","بيانات مستقلة لا تدخل في أرباح النشاط التجاري")
        ))
    )
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedCommand by remember { mutableStateOf<String?>(null) }
    var selectedCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var selectedContract by remember { mutableStateOf<ContractEntity?>(null) }
    var selectedInstallment by remember { mutableStateOf<InstallmentEntity?>(null) }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var customerAddress by remember { mutableStateOf("") }
    var expenseTitle by remember { mutableStateOf("") }
    var expenseAmount by remember { mutableStateOf("") }
    var expenseCategory by remember { mutableStateOf("مصروفات عامة") }
    var paymentAmount by remember { mutableStateOf("") }
    var editedName by remember { mutableStateOf("") }
    var contractProductName by remember { mutableStateOf("") }
    var contractCashPrice by remember { mutableStateOf("") }
    var contractIncrease by remember { mutableStateOf("0") }
    var contractDownPayment by remember { mutableStateOf("0") }
    var contractPurchaseCost by remember { mutableStateOf("") }
    var contractInstallmentCount by remember { mutableStateOf("12") }
    var contractFirstDueAt by remember { mutableLongStateOf(Calendar.getInstance().apply { add(Calendar.MONTH, 1) }.timeInMillis) }
    var showReview by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val selected = folders.firstOrNull { it.title == selectedFolder }
    val command = selectedCommand
    val commandTitle = folders.flatMap { it.actions }.firstOrNull { it.key == command }?.title ?: ""
    val dateLabel: (Long) -> String = { SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(it)) }
    fun clearCommand() {
        selectedCommand = null; selectedCustomer = null; selectedContract = null; selectedInstallment = null
        showReview = false; statusMessage = ""; customerName = ""; customerPhone = ""; customerAddress = ""
        expenseTitle = ""; expenseAmount = ""; expenseCategory = "مصروفات عامة"; paymentAmount = ""; editedName = ""; contractProductName = ""; contractCashPrice = ""; contractIncrease = "0"; contractDownPayment = "0"; contractPurchaseCost = ""; contractInstallmentCount = "12"; contractFirstDueAt = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }.timeInMillis
    }
    fun runNavigation(key: String) {
        val target = when (key) {
            "customers","add_customer","add_contract","find_customer","edit_customer","delete_customer" -> Page.CUSTOMERS
            "regular" -> Page.REGULAR_CUSTOMERS
            "late_customers" -> Page.OVERDUE_CUSTOMERS
            "contracts","active","completed","find_product","edit_product","delete_product" -> Page.CONTRACTS
            "installments","overdue","today","upcoming","unpaid","paid","record_payment" -> Page.INSTALLMENTS
            "payments" -> Page.COLLECTIONS
            "receipts" -> Page.RECEIPTS
            "expenses","add_expense" -> Page.EXPENSES
            "sales","profits","top_products","top_expenses","reports" -> Page.REPORTS
            "cash" -> Page.CASH
            "notifications" -> Page.NOTIFICATIONS
            "activity" -> Page.ACTIVITY_LOG
            "trash" -> Page.TRASH
            "backup" -> Page.BACKUP
            "settings" -> Page.SETTINGS
            "personal" -> Page.PERSONAL_INSTALLMENTS
            else -> Page.HOME
        }
        onNavigate(target)
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(modifier = Modifier.fillMaxWidth().heightIn(max = 760.dp), shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))) {
                        Icon(Icons.Rounded.AutoAwesome, null, Modifier.padding(12.dp).size(27.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        AqsatiText("المساعد الذكي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        AqsatiText("مركز الأوامر والتحكم في أقساطي", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "إغلاق المساعد") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (command == null && selected == null) {
                    AqsatiText("اختر مجلدًا للوصول إلى الأسئلة والأوامر الجاهزة.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 590.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        items(folders.chunked(2)) { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                pair.forEach { folder ->
                                    Card(onClick = { selectedFolder = folder.title }, modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = folder.tint.copy(alpha = 0.09f)),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, folder.tint.copy(alpha = 0.25f))) {
                                        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Surface(shape = RoundedCornerShape(12.dp), color = folder.tint.copy(alpha = 0.15f)) {
                                                Icon(folder.icon, null, Modifier.padding(9.dp).size(23.dp), tint = folder.tint)
                                            }
                                            AqsatiText(folder.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                            AqsatiText(folder.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                            AqsatiText("${folder.actions.size} أوامر", style = MaterialTheme.typography.labelSmall, color = folder.tint, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else if (command == null && selected != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedFolder = null }) { Icon(Icons.Rounded.ArrowForward, contentDescription = "رجوع للمجلدات") }
                        Column(Modifier.weight(1f)) {
                            AqsatiText(selected.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            AqsatiText(selected.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(selected.icon, null, tint = selected.tint, modifier = Modifier.size(28.dp))
                    }
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 590.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(selected.actions) { action ->
                            Card(onClick = { selectedCommand = action.key; statusMessage = "" },
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f))) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        AqsatiText(action.title, fontWeight = FontWeight.SemiBold)
                                        AqsatiText(action.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Rounded.ChevronLeft, null, tint = selected.tint)
                                }
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { clearCommand() }) { Icon(Icons.Rounded.ArrowForward, contentDescription = "رجوع للأوامر") }
                        Column(Modifier.weight(1f)) {
                            AqsatiText(commandTitle, fontWeight = FontWeight.Bold)
                            AqsatiText("اختر البيانات أو راجع الأمر قبل تنفيذه", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    when (command) {
                        "summary","sales","profits" -> {
                            val metrics = when(command) {
                                "sales" -> listOf("إجمالي المبيعات" to salesAmount)
                                "profits" -> listOf("الأرباح المتوقعة" to expectedProfitAmount, "الأرباح الفعلية" to realizedProfitAmount)
                                else -> listOf("إجمالي المبيعات" to salesAmount, "إجمالي التحصيلات" to collectedAmount,
                                    "إجمالي المصروفات" to expensesAmount, "الأرباح المتوقعة" to expectedProfitAmount,
                                    "الأرباح الفعلية" to realizedProfitAmount, "رصيد الصندوق" to cashBalance)
                            }
                            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                metrics.forEach { (label, amount) ->
                                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)) {
                                        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            AqsatiText(label, fontWeight = FontWeight.SemiBold)
                                            AqsatiText(money(amount), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                        "top_products" -> {
                            val ranked = contracts.filter { it.status != "CANCELLED" }.sortedByDescending { it.totalInstallmentPiasters - (vm.purchaseCostPiasters(it) ?: 0L) }.take(10)
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 500.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                items(ranked) { c ->
                                    val customer = customers.firstOrNull { it.id == c.customerId }
                                    Card(onClick = { onOpenRecord(c.customerId, c.id, null) }, modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(12.dp)) {
                                            AqsatiText(c.productName, fontWeight = FontWeight.Bold)
                                            AqsatiText("العميل: ${customer?.fullName ?: "غير معروف"}", style = MaterialTheme.typography.bodySmall)
                                            AqsatiText("الربح المتوقع: ${money(c.totalInstallmentPiasters - (vm.purchaseCostPiasters(c) ?: 0L))}", color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                        "top_expenses" -> {
                            val ranked = expenseItems.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amountPiasters } }.toList().sortedByDescending { it.second }
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 500.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                items(ranked) { (category, amount) ->
                                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)) {
                                        Row(Modifier.fillMaxWidth().padding(13.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            AqsatiText(category, fontWeight = FontWeight.SemiBold)
                                            AqsatiText(money(amount), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        "overdue","today","upcoming","unpaid","paid" -> {
                            val rows = when(command) {
                                "overdue" -> overdue
                                "today" -> unpaid.filter { Calendar.getInstance().apply { timeInMillis=it.dueAt }.let { c -> c.get(Calendar.YEAR)==today.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR)==today.get(Calendar.DAY_OF_YEAR) } }
                                "upcoming" -> upcoming
                                "paid" -> installments.filter { it.status != "CANCELLED" && it.paidPiasters >= it.amountPiasters }.sortedByDescending { it.dueAt }
                                else -> unpaid.sortedBy { it.dueAt }
                            }
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 500.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                items(rows) { row ->
                                    val contract = contracts.firstOrNull { it.id == row.contractId }
                                    val customer = customers.firstOrNull { it.id == contract?.customerId }
                                    Card(onClick = { if (contract != null) onOpenRecord(contract.customerId, contract.id, row.id) }, modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            AqsatiText(customer?.fullName ?: "عميل غير معروف", fontWeight = FontWeight.Bold)
                                            AqsatiText(contract?.productName ?: "منتج غير معروف", style = MaterialTheme.typography.bodySmall)
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                AqsatiText("المستحق: ${money(row.amountPiasters - row.paidPiasters)}")
                                                AqsatiText(dateLabel(row.dueAt), color = if (row.dueAt + graceMillis < now) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                                            }
                                            AqsatiText("مدفوع ${money(row.paidPiasters)} من ${money(row.amountPiasters)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                if (rows.isEmpty()) item { AqsatiText("لا توجد نتائج في هذه القائمة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                        "add_customer" -> {
                            OutlinedTextField(customerName,{customerName=it},Modifier.fillMaxWidth(),label={AqsatiText("اسم العميل")},singleLine=true)
                            OutlinedTextField(customerPhone,{customerPhone=it},Modifier.fillMaxWidth(),label={AqsatiText("رقم الهاتف")},singleLine=true)
                            OutlinedTextField(customerAddress,{customerAddress=it},Modifier.fillMaxWidth(),label={AqsatiText("العنوان")},singleLine=true)
                            if (showReview) {
                                Text("مراجعة: $customerName • $customerPhone • $customerAddress")
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Button(onClick={
                                        busy=true
                                        vm.addCustomer(customerName,customerPhone,customerAddress) { result ->
                                            busy=false
                                            result.onSuccess { statusMessage="تمت إضافة العميل بنجاح."; showReview=false }
                                                .onFailure { statusMessage="تعذر الحفظ: ${it.message}" }
                                        }
                                    },enabled=!busy && customerName.isNotBlank(),modifier=Modifier.weight(1f)){AqsatiText("تأكيد الإضافة")}
                                    OutlinedButton(onClick={clearCommand()},modifier=Modifier.weight(1f)){AqsatiText("إلغاء")}
                                }
                            } else Button(onClick={showReview=true},enabled=customerName.isNotBlank(),modifier=Modifier.fillMaxWidth()){AqsatiText("مراجعة البيانات")}
                        }
                        "add_contract" -> {
                            if (selectedCustomer == null) {
                                AqsatiText("اختر العميل الذي ستُضاف إليه عملية التقسيط.")
                                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 350.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(customers) { customer ->
                                        Card(onClick = { selectedCustomer = customer }, modifier = Modifier.fillMaxWidth()) {
                                            AqsatiText(customer.fullName, Modifier.padding(13.dp), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            } else {
                                AqsatiText("العميل: \${selectedCustomer!!.fullName}", fontWeight = FontWeight.Bold)
                                OutlinedTextField(contractProductName,{contractProductName=it},Modifier.fillMaxWidth(),label={AqsatiText("اسم المنتج")},singleLine=true)
                                OutlinedTextField(contractCashPrice,{contractCashPrice=it},Modifier.fillMaxWidth(),label={AqsatiText("سعر الكاش بالجنيه")},singleLine=true)
                                OutlinedTextField(contractIncrease,{contractIncrease=it},Modifier.fillMaxWidth(),label={AqsatiText("نسبة الزيادة %")},singleLine=true)
                                OutlinedTextField(contractDownPayment,{contractDownPayment=it},Modifier.fillMaxWidth(),label={AqsatiText("المقدم بالجنيه")},singleLine=true)
                                OutlinedTextField(contractPurchaseCost,{contractPurchaseCost=it},Modifier.fillMaxWidth(),label={AqsatiText("تكلفة الشراء الأصلية بالجنيه")},singleLine=true)
                                OutlinedTextField(contractInstallmentCount,{contractInstallmentCount=it.filter(Char::isDigit).take(3)},Modifier.fillMaxWidth(),label={AqsatiText("عدد الأقساط")},singleLine=true)
                                val dueCalendar = Calendar.getInstance().apply { timeInMillis = contractFirstDueAt }
                                OutlinedButton(onClick = {
                                    DatePickerDialog(context, { _, year, month, day ->
                                        contractFirstDueAt = Calendar.getInstance().apply { set(year, month, day, 9, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                                    }, dueCalendar.get(Calendar.YEAR), dueCalendar.get(Calendar.MONTH), dueCalendar.get(Calendar.DAY_OF_MONTH)).show()
                                }, modifier=Modifier.fillMaxWidth()) { AqsatiText("أول موعد استحقاق: \${dateLabel(contractFirstDueAt)}") }
                                if (showReview) {
                                    AqsatiText("مراجعة العملية: العميل \${selectedCustomer!!.fullName} • المنتج $contractProductName • الكاش $contractCashPrice • الزيادة $contractIncrease% • المقدم $contractDownPayment • التكلفة $contractPurchaseCost • عدد الأقساط $contractInstallmentCount • أول استحقاق \${dateLabel(contractFirstDueAt)}")
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                        Button(onClick={
                                            val cash=parseMoney(contractCashPrice); val down=parseMoney(contractDownPayment)
                                            val cost=parseMoney(contractPurchaseCost); val rate=contractIncrease.toDoubleOrNull(); val count=contractInstallmentCount.toIntOrNull()
                                            if (rate==null || count==null || cost<=0L) statusMessage="راجع نسبة الزيادة وعدد الأقساط وتكلفة الشراء."
                                            else {
                                                busy=true
                                                vm.addContract(selectedCustomer!!.id,contractProductName,cash,rate,down,count,contractFirstDueAt,purchaseCostPiasters=cost) { result ->
                                                    busy=false
                                                    result.onSuccess { statusMessage="تمت إضافة المنتج وإنشاء جدول الأقساط."; showReview=false }
                                                        .onFailure { statusMessage="تعذر إنشاء العملية: \${it.message}" }
                                                }
                                            }
                                        },enabled=!busy && contractProductName.isNotBlank() && parseMoney(contractCashPrice)>0 && parseMoney(contractPurchaseCost)>0 && contractInstallmentCount.toIntOrNull() in 1..120,modifier=Modifier.weight(1f)){AqsatiText("تأكيد الإضافة")}
                                        OutlinedButton(onClick={showReview=false},modifier=Modifier.weight(1f)){AqsatiText("تعديل")}
                                    }
                                } else Button(onClick={showReview=true},enabled=contractProductName.isNotBlank()&&parseMoney(contractCashPrice)>0&&parseMoney(contractPurchaseCost)>0&&contractInstallmentCount.toIntOrNull() in 1..120,modifier=Modifier.fillMaxWidth()){AqsatiText("مراجعة بيانات العملية")}
                            }
                        }
                        "add_expense" -> {
                            OutlinedTextField(expenseTitle,{expenseTitle=it},Modifier.fillMaxWidth(),label={AqsatiText("اسم المصروف")},singleLine=true)
                            OutlinedTextField(expenseAmount,{expenseAmount=it},Modifier.fillMaxWidth(),label={AqsatiText("المبلغ بالجنيه")},singleLine=true)
                            OutlinedTextField(expenseCategory,{expenseCategory=it},Modifier.fillMaxWidth(),label={AqsatiText("التصنيف")},singleLine=true)
                            if(showReview){
                                AqsatiText("مراجعة المصروف: $expenseTitle • ${expenseAmount} جنيه • $expenseCategory")
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    Button(onClick={vm.addExpense(expenseTitle,parseMoney(expenseAmount),expenseCategory);statusMessage="تم إرسال المصروف للحفظ.";showReview=false},enabled=expenseTitle.isNotBlank()&&parseMoney(expenseAmount)>0,modifier=Modifier.weight(1f)){AqsatiText("تأكيد الإضافة")}
                                    OutlinedButton(onClick={clearCommand()},modifier=Modifier.weight(1f)){AqsatiText("إلغاء")}
                                }
                            }else Button(onClick={showReview=true},enabled=expenseTitle.isNotBlank()&&parseMoney(expenseAmount)>0,modifier=Modifier.fillMaxWidth()){AqsatiText("مراجعة البيانات")}
                        }
                        "record_payment" -> {
                            if(selectedInstallment==null){
                                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f,fill=false).heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                    items(unpaid){ row ->
                                        val c=contracts.firstOrNull{it.id==row.contractId}
                                        val customer=customers.firstOrNull{it.id==c?.customerId}
                                        Card(onClick={selectedInstallment=row;paymentAmount=((row.amountPiasters-row.paidPiasters)/100.0).toString()},modifier=Modifier.fillMaxWidth()){
                                            Column(Modifier.padding(11.dp)){
                                                AqsatiText(customer?.fullName ?: "عميل غير معروف",fontWeight=FontWeight.Bold)
                                                AqsatiText(c?.productName ?: "منتج غير معروف",style=MaterialTheme.typography.bodySmall)
                                                AqsatiText("المتبقي: ${money(row.amountPiasters-row.paidPiasters)} • ${dateLabel(row.dueAt)}")
                                            }
                                        }
                                    }
                                }
                            }else{
                                val row=selectedInstallment!!
                                OutlinedTextField(paymentAmount,{paymentAmount=it},Modifier.fillMaxWidth(),label={AqsatiText("المبلغ المحصل بالجنيه")},singleLine=true)
                                AqsatiText("القسط: ${money(row.amountPiasters)} • المدفوع: ${money(row.paidPiasters)} • المتبقي: ${money(row.amountPiasters-row.paidPiasters)}")
                                if(showReview){
                                    AqsatiText("سيتم تسجيل دفعة بقيمة $paymentAmount جنيه للقسط المحدد.")
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        Button(onClick={
                                            val contract=contracts.firstOrNull{it.id==row.contractId}
                                            if(contract==null) statusMessage="العملية المرتبطة بالقسط غير موجودة."
                                            else { busy=true; vm.recordContractPayment(contract.id,parseMoney(paymentAmount),row.id){ result -> busy=false; result.onSuccess{statusMessage="تم تسجيل الدفعة بنجاح.";showReview=false;selectedInstallment=null}.onFailure{statusMessage="تعذر تسجيل الدفعة: ${it.message}"} } }
                                        },enabled=!busy&&parseMoney(paymentAmount)>0&&parseMoney(paymentAmount)<=row.amountPiasters-row.paidPiasters,modifier=Modifier.weight(1f)){AqsatiText("تأكيد التحصيل")}
                                        OutlinedButton(onClick={showReview=false},modifier=Modifier.weight(1f)){AqsatiText("رجوع")}
                                    }
                                }else Button(onClick={showReview=true},enabled=parseMoney(paymentAmount)>0&&parseMoney(paymentAmount)<=row.amountPiasters-row.paidPiasters,modifier=Modifier.fillMaxWidth()){AqsatiText("مراجعة التحصيل")}
                            }
                        }
                        "find_customer","edit_customer","delete_customer" -> {
                            if(selectedCustomer==null){
                                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f,fill=false).heightIn(max=440.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                    items(customers){ customer -> Card(onClick={selectedCustomer=customer;editedName=customer.fullName},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){AqsatiText(customer.fullName,fontWeight=FontWeight.Bold);AqsatiText(customer.phone ?: "بدون رقم هاتف",style=MaterialTheme.typography.bodySmall)}} }
                                }
                            }else{
                                AqsatiText("العميل المحدد: ${selectedCustomer!!.fullName}",fontWeight=FontWeight.Bold)
                                when(command){
                                    "find_customer" -> Button(onClick={onOpenRecord(selectedCustomer!!.id,null,null)},modifier=Modifier.fillMaxWidth()){AqsatiText("فتح ملف العميل")}
                                    "edit_customer" -> {
                                        OutlinedTextField(editedName,{editedName=it},Modifier.fillMaxWidth(),label={AqsatiText("الاسم الجديد")})
                                        if(showReview){
                                            AqsatiText("سيتم تعديل الاسم إلى: $editedName")
                                            Button(onClick={vm.updateCustomer(selectedCustomer!!.copy(fullName=editedName)){result->result.onSuccess{statusMessage="تم تعديل بيانات العميل."}.onFailure{statusMessage="تعذر التعديل: ${it.message}"};showReview=false}},enabled=editedName.isNotBlank(),modifier=Modifier.fillMaxWidth()){AqsatiText("تأكيد التعديل")}
                                        }else Button(onClick={showReview=true},enabled=editedName.isNotBlank(),modifier=Modifier.fillMaxWidth()){AqsatiText("مراجعة التعديل")}
                                    }
                                    "delete_customer" -> {
                                        AqsatiText("سيتم حذف العميل وكل السجلات التجارية المرتبطة به. الأقساط الشخصية لن تتأثر.",color=MaterialTheme.colorScheme.error)
                                        if(showReview){
                                            Button(onClick={busy=true;vm.deleteCustomer(selectedCustomer!!.id){result->busy=false;result.onSuccess{statusMessage=if(it)"تم حذف العميل وسجلاته التجارية." else "العميل غير موجود."}.onFailure{statusMessage="تعذر الحذف: ${it.message}"};showReview=false}},enabled=!busy,colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error),modifier=Modifier.fillMaxWidth()){AqsatiText("تأكيد الحذف")}
                                        }else Button(onClick={showReview=true},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){AqsatiText("مراجعة الحذف")}
                                    }
                                }
                            }
                        }
                        "find_product","edit_product","delete_product" -> {
                            if(selectedContract==null){
                                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f,fill=false).heightIn(max=440.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                    items(contracts){ c -> val customer=customers.firstOrNull{it.id==c.customerId}; Card(onClick={selectedContract=c;editedName=c.productName},modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){AqsatiText(c.productName,fontWeight=FontWeight.Bold);AqsatiText(customer?.fullName ?: "عميل غير معروف",style=MaterialTheme.typography.bodySmall)}} }
                                }
                            }else{
                                val c=selectedContract!!
                                AqsatiText("المنتج: ${c.productName}",fontWeight=FontWeight.Bold)
                                when(command){
                                    "find_product" -> Button(onClick={onOpenRecord(c.customerId,c.id,null)},modifier=Modifier.fillMaxWidth()){AqsatiText("فتح تفاصيل المنتج")}
                                    "edit_product" -> {
                                        OutlinedTextField(editedName,{editedName=it},Modifier.fillMaxWidth(),label={AqsatiText("اسم المنتج الجديد")})
                                        if(showReview){
                                            AqsatiText("سيتم تغيير اسم المنتج إلى: $editedName")
                                            Button(onClick={busy=true;vm.updateContractDetails(c.id,editedName,c.notes ?: ""){result->busy=false;result.onSuccess{statusMessage="تم تعديل اسم المنتج."}.onFailure{statusMessage="تعذر التعديل: ${it.message}"};showReview=false}},enabled=editedName.isNotBlank()&&!busy,modifier=Modifier.fillMaxWidth()){AqsatiText("تأكيد التعديل")}
                                        }else Button(onClick={showReview=true},enabled=editedName.isNotBlank(),modifier=Modifier.fillMaxWidth()){AqsatiText("مراجعة التعديل")}
                                    }
                                    "delete_product" -> {
                                        AqsatiText("سيتم حذف عملية التقسيط والأقساط والمدفوعات والسجلات التجارية المرتبطة بها.",color=MaterialTheme.colorScheme.error)
                                        if(showReview) Button(onClick={busy=true;vm.deleteContract(c.id){result->busy=false;result.onSuccess{statusMessage=if(it)"تم حذف العملية المرتبطة بالمنتج." else "العملية غير موجودة."}.onFailure{statusMessage="تعذر الحذف: ${it.message}"};showReview=false}},enabled=!busy,colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error),modifier=Modifier.fillMaxWidth()){AqsatiText("تأكيد الحذف")}
                                        else Button(onClick={showReview=true},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error)){AqsatiText("مراجعة الحذف")}
                                    }
                                }
                            }
                        }
                        else -> {
                            val target = when(command){
                                "regular" -> Page.REGULAR_CUSTOMERS
                                "late_customers" -> Page.OVERDUE_CUSTOMERS
                                "contracts","active","completed" -> Page.CONTRACTS
                                "installments" -> Page.INSTALLMENTS
                                "payments" -> Page.COLLECTIONS
                                "receipts" -> Page.RECEIPTS
                                "expenses" -> Page.EXPENSES
                                "reports" -> Page.REPORTS
                                "cash" -> Page.CASH
                                "notifications" -> Page.NOTIFICATIONS
                                "activity" -> Page.ACTIVITY_LOG
                                "trash" -> Page.TRASH
                                "backup" -> Page.BACKUP
                                "settings" -> Page.SETTINGS
                                "personal" -> Page.PERSONAL_INSTALLMENTS
                                else -> Page.HOME
                            }
                            Button(onClick={onNavigate(target)},modifier=Modifier.fillMaxWidth()){AqsatiText("فتح القسم")}
                        }
                    }
                    if(statusMessage.isNotBlank()){
                        Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.secondaryContainer.copy(alpha=0.45f)){
                            AqsatiText(statusMessage,Modifier.fillMaxWidth().padding(11.dp),color=MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                TextButton(onClick=onDismiss,modifier=Modifier.align(Alignment.End)){AqsatiText("إغلاق")}
            }
        }
    }
}

@Composable
private fun PhotoPickerRow(selectedUri: String?, onSelected: (String?) -> Unit) {
    val context = LocalContext.current
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val file = File(context.filesDir, "aqsati_gallery_${System.currentTimeMillis()}.img")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                } ?: error("تعذر قراءة الصورة")
                onSelected(Uri.fromFile(file).toString())
            }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        if (bitmap != null) {
            val fileName = "aqsati_photo_${System.currentTimeMillis()}.png"
            val file = File(context.filesDir, fileName)
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            onSelected(Uri.fromFile(file).toString())
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AqsatiText(if (selectedUri == null) "صورة اختيارية" else "تم اختيار صورة", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { gallery.launch("image/*") }) { AqsatiText("من المعرض") }
            OutlinedButton(onClick = { camera.launch(null) }) { AqsatiText("تصوير") }
        }
    }
}
