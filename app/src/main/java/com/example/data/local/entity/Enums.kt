package com.example.data.local.entity

enum class CustomerStatus(val labelAr: String) {
    ACTIVE("نشط"),
    ARCHIVED("مؤرشف")
}

enum class TransactionType(val labelAr: String, val isDebitSide: Boolean) {
    DEBT("دين", true),
    PAYMENT("سداد", false),
    OPENING_BALANCE("رصيد افتتاحي مدين", true),
    DEBIT_ADJUSTMENT("تسوية مدينة", true),
    CREDIT_ADJUSTMENT("تسوية دائنة", false),
    REVERSAL("قيد عكسي", false)
}

enum class TransferStatus(val labelAr: String) {
    NEW("جديدة"),
    PENDING_MATCHING("بانتظار المطابقة"),
    AWAITING_CONFIRMATION("بانتظار التأكيد"),
    CONFIRMED("مؤكدة"),
    POSTED_TO_ACCOUNT("مرحلة لحساب العميل"),
    REJECTED("مرفوضة"),
    DUPLICATE("مكررة"),
    CANCELLED("ملغاة"),
    REVERSED("معكوسة")
}

enum class AllocationType(val labelAr: String) {
    AUTO_FIFO("تخصيص تلقائي لأقدم الديون"),
    MANUAL("تخصيص يدوي"),
    UNALLOCATED("دفعة غير مخصصة"),
    CUSTOMER_CREDIT("رصيد دائن فائض للعميل")
}

enum class ReminderStatus(val labelAr: String) {
    PENDING("معلق"),
    SENT_PREPARED("تم فتح المراسلة"),
    COMPLETED("مكتمل"),
    SNOOZED("مؤجل")
}

enum class PaymentMethod(val labelAr: String) {
    CASH("نقدي"),
    BANK_TRANSFER("تحويل بنكي"),
    CHEQUE("شيك"),
    WALLET("محفظة إلكترونية")
}
