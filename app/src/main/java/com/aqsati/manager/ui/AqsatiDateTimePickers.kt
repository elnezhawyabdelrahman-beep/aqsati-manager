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
                }, selectedDate.get(Calendar.HOUR_OF_DAY), selectedDate.get(Calendar.MINUTE), true).show()
            }, current.get(Calendar.YEAR), current.get(Calendar.MONTH), current.get(Calendar.DAY_OF_MONTH)).show()
        },
        modifier = modifier,
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(Icons.Rounded.CalendarMonth, null)
        Spacer(Modifier.width(7.dp))
        AqsatiText("$label: " + SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(value)))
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
            }, current.get(Calendar.HOUR_OF_DAY), current.get(Calendar.MINUTE), true).show()
        },
        modifier = modifier,
        shape = MaterialTheme.shapes.medium
    ) {
        Icon(Icons.Rounded.AccessTime, null)
        Spacer(Modifier.width(7.dp))
        AqsatiText("$label: " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(value)))
    }
}
