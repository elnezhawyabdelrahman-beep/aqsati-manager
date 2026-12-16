package com.aqsati.manager.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Shared date-only picker used by all Aqsati screens. */
@Composable
fun AqsatiDatePickerButton(
    label: String,
    value: Long,
    modifier: Modifier = Modifier,
    onValueChange: (Long) -> Unit
) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            val current = Calendar.getInstance().apply { timeInMillis = value }
            DatePickerDialog(context, { _, year, month, day ->
                val updated = Calendar.getInstance().apply {
                    timeInMillis = value
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                onValueChange(updated)
            }, current.get(Calendar.YEAR), current.get(Calendar.MONTH), current.get(Calendar.DAY_OF_MONTH)).show()
        },
        modifier = modifier,
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(Icons.Rounded.CalendarMonth, null)
        Spacer(Modifier.width(7.dp))
        AqsatiText("$label: " + SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(value)))
    }
}

/** Shared date + time picker. The time dialog opens after a date is selected. */
@Composable
fun AqsatiDateTimePickerButton(
    label: String,
    value: Long,
    modifier: Modifier = Modifier,
    onValueChange: (Long) -> Unit
) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            val current = Calendar.getInstance().apply { timeInMillis = value }
            DatePickerDialog(context, { _, year, month, day ->
                val selectedDate = Calendar.getInstance().apply {
                    timeInMillis = value
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                }
                TimePickerDialog(context, { _, hour, minute ->
                    selectedDate.set(Calendar.HOUR_OF_DAY, hour)
                    selectedDate.set(Calendar.MINUTE, minute)
                    selectedDate.set(Calendar.SECOND, 0)
                    selectedDate.set(Calendar.MILLISECOND, 0)
                    onValueChange(selectedDate.timeInMillis)
                }, selectedDate.get(Calendar.HOUR_OF_DAY), selectedDate.get(Calendar.MINUTE), false).show()
            }, current.get(Calendar.YEAR), current.get(Calendar.MONTH), current.get(Calendar.DAY_OF_MONTH)).show()
        },
        modifier = modifier,
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(Icons.Rounded.CalendarMonth, null)
        Spacer(Modifier.width(7.dp))
        AqsatiText("$label: " + SimpleDateFormat("yyyy/MM/dd hh:mm a", Locale("ar","EG")).format(Date(value)))
    }
}

/** Shared time-only picker. */
@Composable
fun AqsatiTimePickerButton(
    label: String,
    value: Long,
    modifier: Modifier = Modifier,
    onValueChange: (Long) -> Unit
) {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            val current = Calendar.getInstance().apply { timeInMillis = value }
            TimePickerDialog(context, { _, hour, minute ->
                current.set(Calendar.HOUR_OF_DAY, hour)
                current.set(Calendar.MINUTE, minute)
                current.set(Calendar.SECOND, 0)
                current.set(Calendar.MILLISECOND, 0)
                onValueChange(current.timeInMillis)
            }, current.get(Calendar.HOUR_OF_DAY), current.get(Calendar.MINUTE), false).show()
        },
        modifier = modifier,
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(Icons.Rounded.AccessTime, null)
        Spacer(Modifier.width(7.dp))
        AqsatiText("$label: " + SimpleDateFormat("hh:mm a", Locale("ar","EG")).format(Date(value)))
    }
}


/** Lightweight live countdown; the worker persists the actual delivery state. */
@Composable
fun AqsatiReminderCountdown(value: Long, sentPreferenceKey: String) {
    val context = LocalContext.current
    val prefs = androidx.compose.runtime.remember(context) {
        context.getSharedPreferences(
            if (sentPreferenceKey.startsWith("personal_")) "aqsati_personal_settings" else "aqsati_settings",
            android.content.Context.MODE_PRIVATE
        )
    }
    val nowState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    val sentState = androidx.compose.runtime.remember(sentPreferenceKey) {
        androidx.compose.runtime.mutableStateOf(sentPreferenceKey.isNotBlank() && prefs.getBoolean(sentPreferenceKey, false))
    }
    androidx.compose.runtime.LaunchedEffect(value, sentPreferenceKey) {
        while (!sentState.value && value > System.currentTimeMillis()) {
            nowState.longValue = System.currentTimeMillis()
            sentState.value = sentPreferenceKey.isNotBlank() && prefs.getBoolean(sentPreferenceKey, false)
            val remaining = value - nowState.longValue
            kotlinx.coroutines.delay(if (remaining in 1..3_600_000L) 15_000L else 60_000L)
        }
    }
    val now = nowState.longValue
    val sent = sentState.value
    val label = when {
        sent -> "تم الإرسال"
        value <= now -> if (sentPreferenceKey.isBlank()) "موعد الإشعار الآن" else "موعد الإشعار حان"
        else -> {
            val minutes = ((value - now) + 59_999L) / 60_000L
            val days = minutes / 1440L
            val hours = (minutes % 1440L) / 60L
            val rest = minutes % 60L
            val remaining = when {
                days > 0 && hours > 0 -> "$days يوم و$hours ساعة"
                days > 0 -> "$days يوم"
                hours > 0 && rest > 0 -> "$hours ساعة و$rest دقيقة"
                hours > 0 -> "$hours ساعة"
                else -> "$minutes دقيقة"
            }
            "متبقي على الإشعار: $remaining"
        }
    }
    androidx.compose.material3.Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (sent) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    )
}
