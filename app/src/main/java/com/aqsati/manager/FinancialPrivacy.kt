package com.aqsati.manager

/**
 * Process-wide presentation flag for masking monetary values on screen.
 * It never changes stored amounts or exported customer documents.
 */
object FinancialPrivacy {
    @Volatile
    var hidden: Boolean = false

    fun display(value: Long): String =
        if (hidden) "••••••" else "%,.2f ج.م".format(java.util.Locale.US, value / 100.0)
}
