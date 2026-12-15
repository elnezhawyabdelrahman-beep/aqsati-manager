package com.aqsati.manager

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Process-wide presentation flag for masking monetary values on screen.
 * It never changes stored amounts or exported customer documents.
 */
object FinancialPrivacy {
    var hidden: Boolean by mutableStateOf(false)

    fun display(value: Long): String =
        if (hidden) "••••••" else "%,.2f ج.م".format(java.util.Locale.US, value / 100.0)
}
