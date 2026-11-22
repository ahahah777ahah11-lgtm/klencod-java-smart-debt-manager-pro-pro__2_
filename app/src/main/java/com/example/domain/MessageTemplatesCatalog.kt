package com.example.domain

import com.example.data.local.entity.SmsTemplateEntity

object TemplateCategories {
    const val ALL = "ALL"
    const val FRIENDLY = "FRIENDLY"
    const val BALANCE = "BALANCE"
    const val OVERDUE = "OVERDUE"
    const val PAYMENT_CONFIRMATION = "PAYMENT_CONFIRMATION"
    const val DISTINCTIVE = "DISTINCTIVE"

    fun labelAr(category: String): String = when (category) {
        ALL -> "الكل"
        FRIENDLY, "REMINDER" -> "ودي"
        BALANCE -> "متعلق بالرصيد"
        OVERDUE -> "تذكير بالتأخير"
        PAYMENT_CONFIRMATION -> "تأكيد سداد"
        DISTINCTIVE -> "قوالب مميزة"
        else -> "أخرى"
    }
}

object MessageTemplatesCatalog {
    val variedDefaultTemplates: List<SmsTemplateEntity> = listOf(
        SmsTemplateEntity(
            name = "تذكير ودي بالرصيد",
            body = "الأخ الكريم {اسم_العميل}، نأمل أن تكونوا بخير. نود تذكيركم بلطف بأن رصيدكم الحالي لدى {اسم_المتجر} هو {الرصيد}. شاكرين حسن تعاونكم.",
            category = TemplateCategories.FRIENDLY,
            isDefault = true
        ),
        SmsTemplateEntity(
            name = "سؤال مطمئن ومرن",
            body = "مرحباً أخي {اسم_العميل}، تحية طيبة من {اسم_المتجر}. يسعدنا تواصلكم متى ما تيسر لكم ترتيب سداد رصيدكم البالغ {الرصيد}. دمتم بود.",
            category = TemplateCategories.FRIENDLY,
            isDefault = false
        ),
        SmsTemplateEntity(
            name = "إشعار رصيد الحساب الحالي",
            body = "عميلنا العزيز {اسم_العميل}، نفيدكم بأن إجمالي الرصيد المستحق في حسابكم رقم {رقم_الحساب} لدى {اسم_المتجر} حتى {تاريخ_اليوم} هو {الرصيد}.",
            category = TemplateCategories.BALANCE,
            isDefault = false
        ),
        SmsTemplateEntity(
            name = "ملخص الفواتير والرصيد",
            body = "تقرير سريع للعميل {اسم_العميل}: إجمالي الديون ({إجمالي_الديون})، المدفوعات ({إجمالي_المدفوعات})، والرصيد الصافي المتبقي عليكم هو {الرصيد} - {اسم_المتجر}.",
            category = TemplateCategories.BALANCE,
            isDefault = false
        ),
        SmsTemplateEntity(
            name = "تذكير عاجل بمستحق متأخر",
            body = "تنبيه مهم للعميل {اسم_العميل}: نرجو سرعة سداد المبلغ المتأخر وقدره {الرصيد} المستحق لصالح {اسم_المتجر} لتجنب أي تأخير إضافي.",
            category = TemplateCategories.OVERDUE,
            isDefault = false
        ),
        SmsTemplateEntity(
            name = "متابعة موعد استحقاق فائت",
            body = "الأخ {اسم_العميل}، تم تجاوز موعد سداد الرصيد المستحق ({الرصيد}). نرجو التفضل بالسداد أو التواصل معنا اليوم في {اسم_المتجر} على {هاتف_المتجر}.",
            category = TemplateCategories.OVERDUE,
            isDefault = false
        ),
        SmsTemplateEntity(
            name = "إشعار استلام دفعة جزئية",
            body = "شكراً لكم أخي {اسم_العميل}! تم قيد دفعتكم بنجاح لدى {اسم_المتجر} بتاريخ {تاريخ_اليوم}. رصيدكم المتبقي حالياً هو {الرصيد}.",
            category = TemplateCategories.PAYMENT_CONFIRMATION,
            isDefault = false
        ),
        SmsTemplateEntity(
            name = "شكر وتقدير لإغلاق الحساب",
            body = "عميلنا الفاضل {اسم_العميل}، نشكركم جزيل الشكر على التزامكم بالسداد لدى {اسم_المتجر}. رصيدكم الحالي {الرصيد} ونتشرف بخدمتكم دائماً.",
            category = TemplateCategories.PAYMENT_CONFIRMATION,
            isDefault = false
        ),
        SmsTemplateEntity(
            name = "رسالة تهنئة ومباركة مع إشعار رصيد",
            body = "أسعد الله أوقاتكم بكل خير أخي {اسم_العميل}. يطيب لنا في {اسم_المتجر} تهنئتكم وتذكيركم بأن رصيدكم القائم هو {الرصيد}. بارك الله في رزقكم.",
            category = TemplateCategories.DISTINCTIVE,
            isDefault = false
        ),
        SmsTemplateEntity(
            name = "إشعار خدمة كبار العملاء",
            body = "عميلنا المميز {اسم_العميل}، تقديراً لتعاملكم الدائم مع {اسم_المتجر} نرفق لكم ملخص حسابكم (الرصيد: {الرصيد}) مع أولوية خاصة لطلباتكم القادمة.",
            category = TemplateCategories.DISTINCTIVE,
            isDefault = false
        )
    )
}
