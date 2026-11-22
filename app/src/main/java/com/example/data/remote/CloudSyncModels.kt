package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.local.entity.DebtStatuses
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserSyncProfile(
    @DocumentId val id: String = "",
    val displayName: String = "",
    val email: String = "",
    val storeName: String = "",
    val currency: String = "ريال",
    @ServerTimestamp val lastSyncedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toWriteMap(): Map<String, Any> = buildMap {
        put("displayName", displayName.take(150))
        put("email", email.take(200))
        put("storeName", storeName.ifBlank { "متجري المحاسبي" }.take(150))
        put("currency", currency.ifBlank { "ريال" }.take(30))
        put("lastSyncedAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class CloudCustomer(
    @DocumentId val id: String = "",
    val accountNumber: String = "",
    val fullName: String = "",
    val phoneNumber: String = "",
    val alternativePhone: String = "",
    val address: String = "",
    val notes: String = "",
    val status: String = "ACTIVE",
    val netBalance: Double = 0.0,
    val localUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toWriteMap(): Map<String, Any> = buildMap {
        put("accountNumber", accountNumber.take(60))
        put("fullName", fullName.take(150))
        put("phoneNumber", phoneNumber.take(40))
        put("alternativePhone", alternativePhone.take(40))
        put("address", address.take(250))
        put("notes", notes.take(1000))
        put("status", if (status == "ARCHIVED") "ARCHIVED" else "ACTIVE")
        put("netBalance", netBalance)
        put("localUpdatedAtMillis", localUpdatedAtMillis.coerceAtLeast(0L))
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class CloudDebt(
    @DocumentId val id: String = "",
    val syncKey: String = "",
    val customerName: String = "",
    val amount: Double = 0.0,
    val dueDateMillis: Long? = null,
    val status: String = DebtStatuses.PENDING,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toWriteMap(): Map<String, Any> = buildMap {
        put("syncKey", syncKey.take(120))
        put("customerName", customerName.take(150))
        put("amount", amount.coerceAtLeast(0.0))
        dueDateMillis?.takeIf { it >= 0L }?.let { put("dueDateMillis", it) }
        put("status", normalizeDebtStatus(status))
        put("updatedAt", FieldValue.serverTimestamp())
    }

    companion object {
        private val allowedStatuses = setOf(
            DebtStatuses.PENDING,
            DebtStatuses.PARTIAL,
            DebtStatuses.PAID,
            DebtStatuses.OVERDUE
        )

        fun normalizeDebtStatus(raw: String): String =
            if (raw in allowedStatuses) raw else DebtStatuses.PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class CloudTransaction(
    @DocumentId val id: String = "",
    val customerAccountNumber: String = "",
    val customerName: String = "",
    val type: String = "DEBT",
    val amount: Double = 0.0,
    val signedImpact: Double = 0.0,
    val currency: String = "ريال",
    val title: String = "",
    val notes: String = "",
    val transactionDateMillis: Long = 0L,
    val dueDateMillis: Long? = null,
    val idempotencyKey: String = "",
    val reversed: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toWriteMap(): Map<String, Any> = buildMap {
        put("customerAccountNumber", customerAccountNumber.take(60))
        put("customerName", customerName.take(150))
        put("type", type)
        put("amount", amount.coerceAtLeast(0.01))
        put("signedImpact", signedImpact)
        put("currency", currency.ifBlank { "ريال" }.take(30))
        put("title", title.ifBlank { type }.take(200))
        put("notes", notes.take(1000))
        put("transactionDateMillis", transactionDateMillis.coerceAtLeast(0L))
        dueDateMillis?.takeIf { it >= 0L }?.let { put("dueDateMillis", it) }
        put("idempotencyKey", idempotencyKey.take(160))
        put("reversed", reversed)
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

data class SyncSummary(
    val customersUploaded: Int = 0,
    val customersDownloaded: Int = 0,
    val debtsUploaded: Int = 0,
    val debtsDownloaded: Int = 0,
    val transactionsUploaded: Int = 0,
    val transactionsDownloaded: Int = 0,
    val syncedAtMillis: Long = System.currentTimeMillis()
)
