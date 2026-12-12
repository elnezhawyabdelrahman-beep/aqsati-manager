package com.aqsati.manager.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text as MaterialText
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

val LocalAppLanguage = compositionLocalOf { "ar" }

private val englishUi = mapOf(
    "الرئيسية" to "Home", "العملاء" to "Customers", "العملاء المنتظمون" to "Regular customers", "العملاء المتأخرون" to "Overdue customers",
    "عمليات التقسيط" to "Installment contracts", "الأقساط" to "Installments", "الصندوق" to "Cash box", "المزيد" to "More",
    "المصروفات" to "Expenses", "التحصيلات" to "Collections", "التقارير والإحصائيات" to "Reports & analytics", "الأرباح" to "Profits",
    "العقود والإيصالات" to "Contracts & receipts", "النسخ الاحتياطي" to "Backup", "الإشعارات" to "Notifications", "الإعدادات" to "Settings",
    "إدارة أعمالك بسهولة" to "Manage your business easily", "فتح القائمة" to "Open menu", "بحث شامل" to "Global search", "البحث الشامل" to "Global search",
    "اسم عميل أو هاتف أو منتج أو رقم إيصال" to "Customer, phone, product or receipt number", "لا توجد نتائج مطابقة" to "No matching results",
    "جرّب اسم العميل أو رقم الهاتف أو اسم المنتج أو رقم الإيصال." to "Try a customer name, phone number, product name or receipt number.",
    "ابحث في العملاء والمنتجات وعمليات التقسيط وأرقام الإيصالات والتحصيلات." to "Search customers, products, contracts, receipt numbers and payments.",
    "إغلاق" to "Close", "مرحباً بك في أقساطي" to "Welcome to Aqsati", "ملخص نشاطك المالي في مكان واحد" to "Your business summary in one place",
    "الرصيد الحالي في الصندوق" to "Current cash balance", "نظرة عامة" to "Overview", "العمليات النشطة" to "Active contracts",
    "عمليات مكتملة" to "Completed contracts", "إجمالي التحصيلات" to "Total collections", "المتبقي على العملاء" to "Customer balances",
    "قيمة المبيعات" to "Sales value", "إجمالي المصروفات" to "Total expenses", "أقساط مستحقة اليوم" to "Installments due today",
    "متابعة العملاء" to "Customer follow-up", "عملاء منتظمون" to "Regular customers", "ملتزمون بمواعيد السداد" to "Paying on schedule",
    "عملاء متأخرون" to "Overdue customers", "لديهم أقساط متأخرة" to "Have overdue installments", "الوصول السريع" to "Quick access",
    "متابعة الأقساط" to "Track installments", "كل الأرقام المعروضة مرتبطة بالبيانات المسجلة داخل التطبيق." to "All figures come from data recorded in the app.",
    "عرض العملاء" to "View customers", "أقساطي" to "Aqsati", "القائمة الرئيسية" to "Main menu", "أقسام إضافية" to "More sections",
    "كل الأدوات الإضافية مجمعة هنا للوصول إليها بسهولة." to "Additional tools are grouped here for easy access.",
    "ملخص نشاطك المالي" to "Financial overview", "إجمالي عمليات التقسيط" to "Total installment contracts", "إجمالي المحصل" to "Total collected",
    "المتبقي لدى العملاء" to "Outstanding customer balances", "النقدية بالصندوق" to "Cash on hand", "الربح التقديري" to "Estimated profit",
    "مؤشرات العملاء والعقود" to "Customer and contract metrics", "إجمالي العملاء" to "Total customers", "عملاء نشطون" to "Active customers",
    "عقود نشطة" to "Active contracts", "عقود مكتملة" to "Completed contracts", "أقساط مكتملة" to "Completed installments", "أقساط متبقية" to "Remaining installments",
    "لا يوجد عملاء بعد" to "No customers yet", "أضف أول عميل لبدء تسجيل عمليات التقسيط" to "Add your first customer to start recording contracts",
    "لا يوجد رقم هاتف" to "No phone number", "إضافة منتج / عملية تقسيط" to "Add product / installment contract", "عمليات العميل" to "Customer contracts",
    "لا توجد عمليات" to "No contracts", "يمكنك إضافة أكثر من منتج لهذا العميل" to "You can add multiple products for this customer",
    "لا توجد عمليات تقسيط" to "No installment contracts", "أضف عميلاً ثم سجل منتجاً جديداً" to "Add a customer, then record a new product",
    "عميل غير معروف" to "Unknown customer", "ملغاة" to "Cancelled", "مكتملة" to "Completed", "نشطة" to "Active", "تعديل" to "Edit",
    "لا توجد أقساط متبقية لإعادة الجدولة." to "There are no remaining installments to reschedule.",
    "إعادة جدولة" to "Reschedule", "سداد مبكر" to "Early settlement", "إلغاء العملية" to "Cancel contract",
    "تعديل الشروط المالية للعملية" to "Edit contract financial terms", "اسم المنتج" to "Product name", "ملاحظات العملية" to "Contract notes",
    "سعر الكاش بالجنيه" to "Cash price (EGP)", "نسبة الزيادة %" to "Increase rate %", "المقدم بالجنيه (ثابت)" to "Down payment (EGP, fixed)",
    "لتجنب تسجيل حركة نقدية غير مستلمة، لا يمكن تغيير المقدم من هذه الشاشة." to "To avoid recording money that was not received, the down payment cannot be changed here.",
    "إجمالي عدد الأقساط" to "Number of installments", "قيمة القسط بالجنيه (اختياري)" to "Installment amount (EGP, optional)",
    "اتركه فارغاً للتوزيع التلقائي، وآخر قسط يستوعب فرق التقريب." to "Leave blank for automatic distribution; the final installment absorbs rounding differences.",
    "سيظل سجل كل دفعة سابقة كما هو، وسيتم إعادة توزيع المتبقي على أقساط شهرية فقط." to "Previous payments remain unchanged; the remaining balance is redistributed into monthly installments only.",
    "تم تحديث الشروط المالية وجدول الأقساط. سجل التحصيلات السابقة محفوظ." to "Contract terms and installment schedule updated. Previous payment history is preserved.",
    "تعذر تعديل العملية." to "Could not update the contract.", "جارٍ الحفظ..." to "Saving...", "حفظ التعديلات" to "Save changes",
    "إلغاء" to "Cancel", "إلغاء عملية التقسيط" to "Cancel installment contract",
    "سيتم إلغاء الأقساط غير المدفوعة مع الاحتفاظ بالعملية والتحصيلات السابقة في السجل. هل تريد المتابعة؟" to "Unpaid installments will be cancelled while the contract and previous payments remain in the history. Continue?",
    "تم إلغاء العملية مع الاحتفاظ بسجلها." to "Contract cancelled; its history has been retained.", "تأكيد الإلغاء" to "Confirm cancellation", "رجوع" to "Back",
    "السداد المبكر" to "Early settlement", "تأكيد السداد" to "Confirm settlement", "كل عملية في بطاقة مستقلة. افتح العملية لمراجعة أقساطها واحداً واحداً." to "Each contract has its own card. Open it to review installments individually.",
    "لا توجد أقساط" to "No installments", "ستظهر العمليات هنا بعد إضافة منتجات بالتقسيط للعملاء." to "Contracts will appear here after installment products are added for customers.",
    "عرض التفاصيل" to "View details", "عدد الأقساط" to "Installment count", "المدفوع" to "Paid", "المتأخر" to "Overdue", "المتبقي" to "Remaining",
    "فتح جدول الأقساط" to "Open installment schedule", "جدول الأقساط" to "Installment schedule", "العميل" to "Customer", "ملخص العملية" to "Contract summary",
    "لا يوجد جدول أقساط نشط لهذه العملية." to "No active installment schedule for this contract.", "مدفوع جزئياً" to "Partially paid", "غير مدفوع" to "Unpaid",
    "قيمة القسط" to "Installment amount", "تسجيل تحصيل لهذا القسط" to "Record payment for this installment", "اضغط لعرض تفاصيل القسط والتحصيلات" to "Tap to view installment and payment details",
    "سجل التحصيلات" to "Payment history", "لا توجد تحصيلات مسجلة لهذا القسط." to "No payments recorded for this installment.", "تعديل الموعد" to "Edit due date",
    "تسجيل تحصيل" to "Record payment", "خطأ غير معروف" to "Unknown error", "تحصيل قسط" to "Collect installment", "تكلفة شراء المنتج" to "Product purchase cost",
    "إجمالي الصندوق" to "Total cash", "إضافة رصيد افتتاحي اختياري" to "Add optional opening balance", "تعديل رصيد البداية" to "Edit opening balance",
    "إجمالي الداخل" to "Total inflow", "إجمالي الخارج" to "Total outflow", "رصيد البداية" to "Opening balance", "غير محدد" to "Not set",
    "الرصيد محسوب من الحركات المسجلة فقط، ولا يمثل بالضرورة النقد الموجود قبل بدء التسجيل." to "Balance is calculated only from recorded transactions and may not represent cash held before tracking began.",
    "تسجيل حركة نقدية" to "Record cash movement", "صندوق المنتجات" to "Product cash flow", "الداخل" to "Inflow", "الخارج" to "Outflow",
    "صافي حركة المنتج" to "Product net movement", "صندوق العملاء" to "Customer cash flow", "صافي حركة العميل" to "Customer net movement",
    "سجل الحركات النقدية" to "Cash movement history", "لا توجد حركات مسجلة" to "No recorded movements",
    "ستظهر هنا التحصيلات والمصروفات والحركات النقدية بالتاريخ والوقت." to "Payments, expenses and cash movements will appear here with their dates and times.",
    "تحديد رصيد افتتاحي اختياري" to "Set optional opening balance", "يمكنك ترك رصيد البداية غير محدد ومتابعة استخدام الصندوق." to "You can leave the opening balance unset and continue using the cash box.",
    "المبلغ بالجنيه" to "Amount (EGP)", "حفظ الرصيد" to "Save balance", "البيان" to "Description", "وارد" to "In", "صادر" to "Out",
    "ربط بعميل (اختياري)" to "Link to customer (optional)", "حركة عامة للنشاط" to "General business movement", "ربط بمنتج (اختياري)" to "Link to product (optional)",
    "على العميل فقط" to "Customer only", "حفظ الحركة" to "Save movement", "إجمالي مصروفات النشاط" to "Total business expenses",
    "تكاليف شراء المنتجات + المصروفات الإضافية" to "Product purchase costs + additional expenses", "مصروفات المنتجات" to "Product expenses",
    "تكلفة الشراء" to "Purchase cost", "مصروفات إضافية" to "Additional expenses", "إجمالي مصروفات المنتج" to "Total product expenses",
    "تكلفة الشراء مدفوعة من الصندوق" to "Purchase cost paid from cash", "تكلفة الشراء غير مسجلة كخروج نقدي" to "Purchase cost not recorded as a cash outflow",
    "المصروفات الإضافية" to "Additional expenses", "لا توجد مصروفات إضافية" to "No additional expenses",
    "تكلفة شراء المنتج تُضاف تلقائياً ولا تحتاج لإدخالها مرة أخرى" to "Product purchase cost is added automatically; you do not need to enter it again",
    "مدفوع من الصندوق" to "Paid from cash", "غير مدفوع من الصندوق" to "Not paid from cash", "تسجيل دفعه من الصندوق" to "Record payment from cash",
    "إضافة مصروف" to "Add expense", "مصروفات عامة" to "General expenses", "اسم المصروف" to "Expense name", "التصنيف" to "Category",
    "مصروف عام للنشاط" to "General business expense", "مصروف على العميل فقط" to "Customer-only expense", "ملاحظات (اختياري)" to "Notes (optional)",
    "تم دفع المصروف من الصندوق" to "Expense paid from cash", "فعّل الاختيار فقط إذا خرج المبلغ نقداً بالفعل." to "Enable only if the money was actually paid in cash.", "حفظ المصروف" to "Save expense",
    "إجمالي أرباح النشاط" to "Total business profit", "الربح المتوقع قبل المصروفات" to "Expected profit before expenses", "المحصل فعلياً − تكلفة الشراء − المصروفات" to "Actually collected − purchase cost − expenses",
    "أرباح المنتجات" to "Product profits", "الربح المتوقع" to "Expected profit", "المحصل فعلياً" to "Actually collected", "الربح المحقق بعد التكلفة والمصروفات" to "Realized profit after costs and expenses",
    "أرباح العملاء" to "Customer profits", "الربح المحقق" to "Realized profit", "تعذر فتح ملف Excel." to "Could not open the Excel file.",
    "تم إنشاء ملف Excel بصيغة XLSX." to "Excel XLSX file created.", "تعذر فتح ملف PDF." to "Could not open the PDF file.", "تم حفظ التقرير PDF." to "Report saved as PDF.",
    "تعذر فتح ملف التصدير." to "Could not open the export file.", "تم تصدير التقرير بصيغة CSV المتوافقة مع Excel." to "Report exported as an Excel-compatible CSV file.",
    "شهري" to "Monthly", "يومي" to "Daily", "أسبوعي" to "Weekly", "سنوي" to "Yearly", "لغة ملفات التقارير" to "Report file language",
    "ملخص النشاط المالي" to "Financial activity summary", "قيمة عمليات التقسيط" to "Installment contract value", "إجمالي ما تم تحصيله" to "Total amount collected",
    "حركة الصندوق حسب الفترة" to "Cash movement by period", "صافي الحركة" to "Net movement", "اضغط على أي نقطة في الرسم لعرض تفاصيل الفترة. البيانات مبنية على التحصيلات وحركات الصندوق والمصروفات المدفوعة فعلياً." to "Tap any chart point to view period details. Data reflects collections, cash movements and expenses actually paid.",
    "تفاصيل الحركة " to "Movement details ", "العقود النشطة" to "Active contracts", "العقود المكتملة" to "Completed contracts",
    "التاريخ" to "Date", "النوع" to "Type", "المنتج أو البيان" to "Product or description", "الحالة" to "Status",
    "عملية" to "Contract", "تكلفة شراء" to "Purchase cost", "مدفوعة من الصندوق" to "Paid from cash", "غير مدفوعة من الصندوق" to "Not paid from cash", "مصروف" to "Expense", "تحصيل" to "Payment",
    "تصدير تقرير Excel-compatible (CSV)" to "Export Excel-compatible report (CSV)", "تصدير ملف Excel XLSX" to "Export Excel XLSX",
    "تقرير أقساطي المالي" to "Aqsati financial report", "حفظ التقرير PDF" to "Save report as PDF",
    "لغة المستند" to "Document language", "العقود" to "Contracts", "لا توجد عقود" to "No contracts",
    "العقود ستظهر هنا بعد تسجيل عمليات التقسيط" to "Contracts will appear here after installment contracts are recorded",
    "حفظ العقد PDF" to "Save contract PDF", "إيصالات التحصيل" to "Payment receipts", "لا توجد إيصالات تحصيل" to "No payment receipts",
    "سيظهر هنا إيصال مستقل بعد تسجيل كل عملية تحصيل." to "A separate receipt will appear here after each payment is recorded.",
    "حفظ إيصال PDF" to "Save receipt PDF", "لغة التطبيق" to "App language", "المظهر والألوان" to "Appearance & colors",
    "النسخ الاحتياطي والاستعادة" to "Backup & restore", "الأمان والخصوصية" to "Security & privacy", "تحكم في إعدادات التطبيق من صفحات مستقلة." to "Manage app settings in dedicated pages.",
    "اللغة" to "Language", "العربية الفصحى أو اللهجة المصرية أو الإنجليزية" to "Standard Arabic, Egyptian Arabic or English",
    "تذكيرات الأقساط والمتأخرات" to "Installment and overdue reminders", "الوضع الليلي ولون الواجهة" to "Dark mode and interface color",
    "حفظ بياناتك أو استعادتها" to "Save or restore your data", "حماية البيانات والتفضيلات" to "Data protection and preferences",
    "اختيار لغة واجهة التطبيق" to "Choose the app interface language", "العربية الفصحى" to "Standard Arabic", "اللهجة المصرية" to "Egyptian Arabic",
    "تذكيرات الأقساط" to "Installment reminders", "تنبيه دوري بالأقساط المتأخرة والمستحقة خلال 24 ساعة." to "Periodic alerts for overdue installments and those due within 24 hours.",
    "الوضع الليلي" to "Dark mode", "يتم حفظ اختيارك على الجهاز." to "Your choice is saved on this device.", "لون التطبيق" to "App color", "اختر اللون الذي يناسبك." to "Choose your preferred color.",
    "إنشاء نسخة احتياطية" to "Create backup", "استعادة نسخة احتياطية" to "Restore backup", "حماية البيانات" to "Data protection",
    "بيانات تكلفة الشراء الحساسة محفوظة بصورة مشفرة على الجهاز." to "Sensitive purchase-cost data is stored encrypted on this device.",
    "تفضيلات اللغة والمظهر والتنبيهات محفوظة محلياً." to "Language, appearance and notification preferences are stored locally.",
    "تأكيد استعادة البيانات" to "Confirm data restore", "استعادة واستبدال البيانات" to "Restore and replace data",
    "أقساطي الشخصية" to "Personal installments",
    "إضافة عميل" to "Add customer", "الاسم بالكامل *" to "Full name *", "رقم الهاتف (اختياري)" to "Phone number (optional)",
    "العنوان (اختياري)" to "Address (optional)", "الرقم القومي (اختياري)" to "National ID (optional)", "حفظ" to "Save",
    "طريقة توزيع المبلغ" to "Payment allocation method", "تلقائي: أقدم قسط غير مكتمل أولاً" to "Automatic: oldest unpaid installment first",
    "يدوي: القسط المحدد فقط" to "Manual: selected installment only", "المبلغ المحصل بالجنيه" to "Collected amount (EGP)",
    "سيتم توزيع المبلغ على أقدم الأقساط غير المكتملة لهذه العملية." to "The amount will be allocated to the oldest unpaid installments for this contract.",
    "سيتم توجيه المبلغ للقسط المحدد فقط." to "The amount will be applied only to the selected installment.", "تأكيد التحصيل" to "Confirm payment",
    "عام" to "General", "المساعد الذكي" to "Smart assistant", "اكتب أمرك باللهجة المصرية أو الفصحى" to "Enter a command in Egyptian or Standard Arabic",
    "تنفيذ" to "Run", "تعذر قراءة الصورة" to "Could not read the image", "صورة اختيارية" to "Optional photo", "تم اختيار صورة" to "Photo selected",
    "من المعرض" to "From gallery", "تصوير" to "Take photo", "اتصال" to "Call", "رسالة" to "Message", "البيانات المسجلة" to "Saved details",
    "رقم الهاتف" to "Phone number", "العنوان" to "Address", "الرقم القومي" to "National ID", "ملاحظات" to "Notes", "غير مسجل" to "Not provided",
    "حذف العميل" to "Delete customer", "حذف نهائي" to "Delete permanently", "فهمت" to "Got it", "إضافة منتج لهذا العميل" to "Add product for this customer",
    "تفاصيل الأقساط" to "Installment details", "إجمالي التقسيط" to "Total installment price", "نسبة الزيادة" to "Increase rate", "المقدم" to "Down payment",
    "نظام السداد: شهري" to "Payment schedule: Monthly", "تحصيل" to "Collect payment", "تأكيد التحصيل" to "Confirm collection",
    "بيانات المنتج" to "Product details", "مثال: هاتف سامسونج" to "Example: Samsung phone", "السعر الأصلي للمنتج" to "Original product cost",
    "تم دفع تكلفة المنتج من الصندوق" to "Product cost paid from cash", "فعّلها فقط إذا دفعت تكلفة الشراء فعلياً من أموال النشاط." to "Enable only if the purchase cost was actually paid from business funds.",
    "تفاصيل التقسيط" to "Installment details", "سعر البيع كاش" to "Cash sale price", "عدد الأشهر" to "Number of months", "شهر" to "month",
    "ملخص الحساب" to "Calculation summary", "قيمة الزيادة" to "Increase amount", "المتبقي بعد المقدم" to "Remaining after down payment",
    "القسط الشهري التقريبي" to "Estimated monthly installment", "حفظ العملية وإنشاء الأقساط" to "Save contract and create installments",
    "تفاصيل العميل" to "Customer details", "تعديل بيانات العميل" to "Edit customer details", "عميل منذ " to "Customer since ",
    "إضافة عميل جديد" to "Add new customer", "ملاحظات إضافية" to "Additional notes", "صورة العميل (اختيارية)" to "Customer photo (optional)",
    "المعرض" to "Gallery", "الكاميرا" to "Camera", "إزالة" to "Remove", "حفظ العميل" to "Save customer", "حفظ التعديلات" to "Save changes",
    "العملاء (" to "Customers (", "المنتجات وعمليات التقسيط (" to "Products and contracts (", "الإيصالات والتحصيلات (" to "Receipts and payments (", "إيصال " to "Receipt ",
    "هذا القسم جاهز للتصميم وسيتم إضافة محتواه في المرحلة التالية" to "This section is planned; its content will be added in a later update.",
    "الأرباح هنا تقديرية من بيانات التكلفة المسجلة؛ يلزم استكمال مراجعة محاسبية قبل اعتمادها كتقرير نهائي." to "These profits are estimates based on recorded costs; a full accounting review is required before treating them as a final report.",
    "سيتم تسجيل سداد كامل المبلغ المتبقي \${money(remaining)} وتحديث جميع الأقساط غير المكتملة إلى مدفوعة، مع الاحتفاظ بسجل التحصيلات السابقة." to "The full remaining balance \${money(remaining)} will be recorded as paid. All unfinished installments will be updated while previous payment history is retained.",
    "إجمالي الأقساط: " to "Total installments: ", "تفاصيل القسط " to "Installment details ", "الوارد " to "Inflow ",
    "عملية ملغاة — الحركات النقدية السابقة محفوظة" to "Cancelled contract — previous cash movements are retained",
    "يمكنك ترك رصيد البداية غير محدد ومتابعة استخدام الصندوق. وعند إدخاله أو تعديله سيُحفظ كتسوية مستقلة دون حذف التعديلات السابقة." to "You can leave the opening balance unset and continue using the cash box. Any later opening-balance entry or edit is saved as a separate adjustment without deleting earlier records.",
    "عملية ملغاة — التكلفة تظل ضمن المصروفات التاريخية" to "Cancelled contract — the cost remains in historical expenses", "مصروفات العملاء" to "Customer expenses",
    "عملية ملغاة — الأرباح المتوقعة مستبعدة، والتحصيلات السابقة محفوظة في المحقق." to "Cancelled contract — expected profit is excluded; previous collections remain included in realized results.",
    "العربية" to "Arabic", "تفاصيل الفترة المحددة: \${selected.first}" to "Selected period details: \${selected.first}",
    "عدد العملاء والمنتجات والتفاصيل يظهر من الأقسام المختصة، ولا تُستخدم بيانات تجريبية في هذا التقرير." to "Customer, product and detailed records are available in their respective sections. This report uses no sample data.",
    "عقد #\${contract.id} • \${contract.productName}" to "Contract #\${contract.id} • \${contract.productName}",
    "\${rows.size} قسط • أول استحقاق: \${date(contract.firstDueAt)}" to "\${rows.size} installments • First due date: \${date(contract.firstDueAt)}",
    "إيصال \$receiptNo" to "Receipt \$receiptNo", "التاريخ: \${date(group.maxOf { it.paidAt })}" to "Date: \${date(group.maxOf { it.paidAt })}",
    "القسط #\${installment.id}: \${money(payment.amountPiasters)}" to "Installment #\${installment.id}: \${money(payment.amountPiasters)}",
    "القسط المحدد: #" to "Selected installment: #", "المتبقي في القسط: " to "Remaining on installment: ",
    "\${filtered.size} عميل" to "\${filtered.size} customers", "ابحث بالاسم أو الهاتف أو العنوان أو الرقم القومي" to "Search by name, phone, address or national ID",
    "إضافة أول عميل" to "Add first customer", "لا توجد منتجات مسجلة لهذا العميل. أضف أول منتج لبدء التقسيط." to "No products are registered for this customer. Add the first product to start an installment contract.",
    "تم دفع " to "Paid ", "سعر الكاش: " to "Cash price: ", "تكلفة الشراء الأصلية: " to "Original purchase cost: ",
    "نسبة الزيادة: " to "Increase rate: ", "موعده: " to "Due date: ", "دفعة " to "Payment ",
    "إضافة عملية تقسيط" to "Add installment contract", "للعميل: \${customer.fullName}" to "For customer: \${customer.fullName}", "ج.م" to "EGP",
    "يُحفظ السعر الأصلي داخل بياناتك ولا يظهر في مستندات العميل." to "The original cost is stored in your app data and is not shown on customer documents.",
    "موعد أول قسط: " to "First installment date: ",
    "سيتم توزيع فرق القروش تلقائياً على الأقساط حتى يساوي مجموعها المتبقي بالكامل." to "Any rounding difference will be distributed automatically so the installments add up exactly to the remaining balance.",
    "أكمل الحقول المطلوبة، وتأكد أن المقدم لا يتجاوز إجمالي التقسيط وأن عدد الأشهر من 1 إلى 120." to "Complete the required fields. The down payment must not exceed the total, and the term must be between 1 and 120 months.",
    "* الاسم فقط هو الحقل الإلزامي. باقي البيانات اختيارية ويمكن استكمالها لاحقاً." to "* Only the name is required. All other details are optional and can be added later.",
)

fun translateAqsatiText(value: String, language: String): String {
    if (language != "en") return value
    englishUi[value]?.let { return it }
    val dynamicPrefixes = listOf(
        "الهاتف: " to "Phone: ", "العنوان: " to "Address: ", "الرقم القومي: " to "National ID: ",
        "ملاحظات: " to "Notes: ", "إجمالي التقسيط: " to "Total installment price: ", "المتبقي: " to "Remaining: ",
        "المقدم: " to "Down payment: ", "القسط " to "Installment ", "الاستحقاق: " to "Due: ", "موعد الاستحقاق: " to "Due date: ",
        "قيمة القسط: " to "Installment amount: ", "المدفوع: " to "Paid: ", "المحصل: " to "Collected: ",
        "المبلغ بالجنيه" to "Amount (EGP)", "تفاصيل الفترة المحددة: " to "Selected period details: ",
        "سيتم تسجيل سداد كامل المبلغ المتبقي " to "The full remaining balance ", "عقد #" to "Contract #",
        "التاريخ: " to "Date: ", "القسط #" to "Installment #", "للعميل: " to "For customer: ",
        "سعر الكاش: " to "Cash price: ", "تكلفة الشراء الأصلية: " to "Original purchase cost: ",
        "نسبة الزيادة: " to "Increase rate: ", "موعده: " to "Due date: ", "دفعة " to "Payment ",
        "موعد أول قسط: " to "First installment date: ", "إجمالي التقسيط الجديد: " to "New installment total: ",
        "تعذر حفظ العميل: " to "Could not save customer: ", "تعذر تحديث بيانات العميل: " to "Could not update customer: ",
        "تعذر تسجيل التحصيل: " to "Could not record payment: ", "عميل منذ " to "Customer since ", "مصروف إضافي" to "Additional expense", "منتج" to "Product", "عميل" to "Customer"
    )
    dynamicPrefixes.firstOrNull { value.startsWith(it.first) }?.let { return it.second + value.removePrefix(it.first) }
    Regex("^(\\d+) عميل$").matchEntire(value)?.let { return it.groupValues[1] + " customers" }
    Regex("^تم دفع (\\d+) من (\\d+) قسط$").matchEntire(value)?.let { return "Paid " + it.groupValues[1] + " of " + it.groupValues[2] + " installments" }
    Regex("^(\\d+) منتج / عملية$").matchEntire(value)?.let { return it.groupValues[1] + " products / contracts" }
    Regex("^(\\d+) منتج • (\\d+) مصروف إضافي$").matchEntire(value)?.let { return it.groupValues[1] + " products • " + it.groupValues[2] + " additional expenses" }
    return value.replace(" • الإيصال المحدد", " • Selected receipt")
        .replace(" • المدفوع: ", " • Paid: ").replace(" • المتبقي: ", " • Remaining: ")
        .replace(" • الصادر ", " • Outflow ").replace(" • مصروف إضافي", " • additional expense")
    return value
}

@Composable
fun localizedAqsatiLabel(value: String): String = translateAqsatiText(value, LocalAppLanguage.current)

@Composable
fun AqsatiText(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null, fontWeight: FontWeight? = null, fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified, textDecoration: TextDecoration? = null, textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified, overflow: TextOverflow = TextOverflow.Clip, softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE, minLines: Int = 1, onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,

) {
    val language = LocalAppLanguage.current
    MaterialText(text = translateAqsatiText(text, language), modifier = modifier, color = color, fontSize = fontSize,
        fontStyle = fontStyle, fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing,
        textDecoration = textDecoration, textAlign = textAlign, lineHeight = lineHeight, overflow = overflow,
        softWrap = softWrap, maxLines = maxLines, minLines = minLines, onTextLayout = onTextLayout, style = style)
}