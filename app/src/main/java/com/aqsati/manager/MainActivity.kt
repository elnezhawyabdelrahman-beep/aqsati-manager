package com.aqsati.manager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import com.aqsati.manager.data.AqsatiDatabase
import com.aqsati.manager.ui.AqsatiViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = Room.databaseBuilder(applicationContext, AqsatiDatabase::class.java, "aqsati.db").addMigrations(AqsatiDatabase.MIGRATION_1_2).build()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AqsatiViewModel(database.aqsatiDao()) as T
        }
        setContent {
            val vm: AqsatiViewModel = viewModel(factory = factory)
            AqsatiTheme {
                DashboardScreen(vm)
            }
        }
    }
}

@Composable
private fun AqsatiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF176B5B),
            secondary = androidx.compose.ui.graphics.Color(0xFFB88A43),
            background = androidx.compose.ui.graphics.Color(0xFFF5F7F6),
            surface = androidx.compose.ui.graphics.Color.White
        ),
        content = content
    )
}

@Composable
private fun DashboardScreen(vm: AqsatiViewModel) {
    val customers by vm.customerCount.collectAsState()
    val collected by vm.collected.collectAsState()
    val balances by vm.balances.collectAsState()
    val customerList by vm.customers.collectAsState()
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("أقساطي", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("إدارة التقسيط والتحصيلات", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Text("جنيه مصري", modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCard("العملاء", customers.toString(), Icons.Rounded.People, Modifier.weight(1f))
                    MetricCard("المحصل", money(collected), Icons.Rounded.AccountBalanceWallet, Modifier.weight(1f))
                }
            }
            item {
                MetricCard("المتبقي لدى العملاء", money(balances), Icons.Rounded.ReceiptLong, Modifier.fillMaxWidth())
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("العملاء", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    FilledTonalButton(onClick = { showAdd = true }) { Text("إضافة عميل") }
                }
            }
            if (customerList.isEmpty()) {
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.People, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("لسه مفيش عملاء", fontWeight = FontWeight.SemiBold)
                            Text("ابدأ بإضافة أول عميل عندك", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                items(customerList, key = { it.id }) { customer ->
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(customer.fullName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(customer.phone.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (showAdd) AddCustomerDialog(onDismiss = { showAdd = false }, onSave = { name, phone -> vm.addCustomer(name, phone); showAdd = false })
}

@Composable
private fun MetricCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Surface(modifier, color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(20.dp), shadowElevation = 1.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AddCustomerDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة عميل جديد") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("الاسم بالكامل *") }, singleLine = true)
                OutlinedTextField(phone, { phone = it }, label = { Text("رقم الهاتف (اختياري)") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(name, phone) }, enabled = name.isNotBlank()) { Text("حفظ العميل") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

private fun money(piasters: Long): String = "%,.2f ج.م".format(piasters / 100.0)
