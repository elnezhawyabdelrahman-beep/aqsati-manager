package com.aqsati.manager

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

private fun translatePdfLineToEnglish(line: String): String {
    val marker = Regex("^\\[\\[STATUS_(PAID|PARTIAL|UNPAID)]]\\s*").find(line)?.value.orEmpty()
    val visibleLine = line.removePrefix(marker)
    val replacements = listOf(
        "أقساطي — كشف جميع منتجات العميل" to "Aqsati — Customer Products Statement",
        "أقساطي — إيصال القسط المحدد" to "Aqsati — Selected Installment Receipt",
        "أقساطي — إيصال عملية دفع واحدة" to "Aqsati — Single Payment Receipt",
        "أقساطي — سجل جميع إيصالات المنتج" to "Aqsati — Product Receipt History",
        "أقساطي — إيصال وبيان اتفاق المنتج" to "Aqsati — Product Agreement Statement",
        "تاريخ إصدار الكشف:" to "Statement date:",
        "تاريخ إصدار المستند:" to "Document date:",
        "تاريخ إصدار الإيصال:" to "Receipt date:",
        "تاريخ الاستحقاق:" to "Due date:",
        "تاريخ الاستلام:" to "Payment date:",
        "تاريخ التحصيل:" to "Collection date:",
        "تاريخ الاتفاق:" to "Agreement date:",
        "العميل:" to "Customer:",
        "المنتج:" to "Product:",
        "رقم العملية:" to "Contract number:",
        "رقم القسط:" to "Installment number:",
        "القسط المرتبط:" to "Linked installment:",
        "قيمة هذا القسط:" to "Installment amount:",
        "قيمة القسط:" to "Installment amount:",
        "المدفوع من هذا القسط:" to "Paid on this installment:",
        "إجمالي المدفوع من القسط:" to "Total paid on installment:",
        "المتبقي من هذا القسط:" to "Remaining on this installment:",
        "المتبقي من القسط:" to "Remaining on installment:",
        "حالة القسط:" to "Installment status:",
        "عمليات الدفع المرتبطة بهذا القسط فقط:" to "Payments linked to this installment only:",
        "إجمالي التحصيلات:" to "Total collections:",
        "المبلغ المحصل:" to "Collected amount:",
        "المبلغ المستلم في هذه العملية:" to "Amount received in this transaction:",
        "المبلغ المستلم:" to "Amount received:",
        "رقم الإيصال:" to "Receipt number:",
        "سعر البيع النقدي للمنتج:" to "Product cash sale price:",
        "إجمالي سعر المنتج بالتقسيط:" to "Total installment product price:",
        "عدد الأقساط الكلي للمنتج:" to "Total product installments:",
        "عدد الأقساط الظاهرة في هذا الكشف:" to "Installments shown in this statement:",
        "إجمالي المدفوع للمنتج:" to "Total paid for product:",
        "إجمالي المتبقي للمنتج:" to "Total remaining for product:",
        "تفاصيل أقساط المنتج:" to "Product installment details:",
        "المقدم المحصل:" to "Down payment collected:",
        "تاريخ استلام المقدم:" to "Down payment receipt date:",
        "تحصيل " to "Collection ",
        "قيمة القسط المستحقة:" to "Installment amount due:",
        "تاريخ الدفع الفعلي:" to "Actual payment date:",
        "تاريخ استحقاق القسط:" to "Installment due date:",
        "المبلغ المحصل في هذه العملية:" to "Amount collected in this transaction:",
        "تفاصيل الدفعات وتواريخ السداد:" to "Payment details and payment dates:",
        "المقدم المحصل بتاريخ الاتفاق:" to "Down payment collected on agreement date:",
        "تحصيلات هذا المنتج:" to "Collections for this product:",
        "تاريخ التحصيل الفعلي:" to "Actual collection date:",
        "عدد الأقساط:" to "Number of installments:",
        "سعر البيع النقدي:" to "Cash sale price:",
        "إجمالي الاتفاق:" to "Total agreement:",
        "المقدم:" to "Down payment:",
        "إجمالي المدفوع:" to "Total paid:",
        "إجمالي المدفوع حتى الآن:" to "Total paid to date:",
        "إجمالي المتبقي:" to "Total remaining:",
        "الأقساط المدفوعة بالكامل:" to "Installments fully paid:",
        "جدول الأقساط" to "Installment schedule",
        "سجل الدفعات" to "Payment history",
        "لا توجد دفعات مسجلة لهذا القسط." to "No payments are recorded for this installment.",
        "لا توجد إيصالات تحصيل مسجلة لهذا المنتج." to "No collection receipts are recorded for this product.",
        "مدفوع بالكامل" to "Paid in full",
        "مدفوع جزئيًا" to "Partially paid",
        "حالة القسط:" to "Installment status:",
        "مدفوع" to "Paid",
        "غير مدفوع" to "Unpaid",
        "دفعة " to "Payment ",
        "الإيصال " to "Receipt ",
        "القسط " to "Installment ",
        "المدفوع:" to "Paid:",
        "المتبقي:" to "Remaining:",
        "هذا الإيصال يخص عملية الدفع المحددة فقط، ولا يحتوي على بيانات الهوية أو تكلفة الشراء أو الملاحظات الداخلية." to "This receipt covers only the selected payment and excludes identity data, purchase cost, and internal notes.",
        "هذا الإيصال لا يحتوي على بيانات الهوية أو تكلفة الشراء أو الملاحظات الداخلية." to "This receipt excludes identity data, purchase cost, and internal notes."
    )
    return marker + replacements.fold(visibleLine) { current, pair -> current.replace(pair.first, pair.second) }
}

fun createAqsatiPdf(context: Context, lines: List<String>): ByteArray {
    val language = context.getSharedPreferences("aqsati_settings", Context.MODE_PRIVATE)
        .getString("language", "ar") ?: "ar"
    val outputLines = if (language == "en") lines.map(::translatePdfLineToEnglish) else lines
    return createArabicPdf(outputLines, language)
}

fun shareAqsatiPdf(context: Context, fileName: String, lines: List<String>) {
    val directory = File(context.cacheDir, "shared-pdfs").apply { mkdirs() }
    val base = fileName.substringBeforeLast(".pdf", fileName)
    val suffix = base.substringAfterLast("-").takeIf { it.all(Char::isDigit) }?.let { " - $it" }.orEmpty()
    val arabicBase = when {
        base.startsWith("aqsati-installment-") -> "إيصال القسط"
        base.startsWith("aqsati-payment-") -> "إيصال الدفعة"
        base.contains("overdue") -> "كشف الأقساط المتأخرة"
        base.contains("upcoming") -> "كشف الأقساط القادمة"
        base.contains("collections") -> "كشف التحصيلات"
        base.contains("summary") -> "كشف حساب مختصر"
        base.contains("product-receipts") -> "إيصالات المنتج"
        base.contains("contract") -> "إيصال المنتج"
        base.contains("customer") -> "كشف حساب العميل"
        else -> "مستند أقساطي"
    }
    val safeName = (arabicBase + suffix + ".pdf").replace("/", "_").replace("\\", "_")
    val file = File(directory, safeName)
    file.writeBytes(createAqsatiPdf(context, lines))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, file.nameWithoutExtension, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, if ((context.getSharedPreferences("aqsati_settings", Context.MODE_PRIVATE).getString("language", "ar") ?: "ar") == "en") "Share PDF" else "مشاركة ملف PDF"))
}
