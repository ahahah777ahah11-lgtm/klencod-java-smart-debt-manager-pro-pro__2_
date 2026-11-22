package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "debts",
    indices = [
        Index(value = ["customerName"]),
        Index(value = ["status"]),
        Index(value = ["dueDate"])
    ]
)
data class Debt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerName: String,
    val amount: Double,
    val dueDate: Long? = null,
    val status: String = DebtStatuses.PENDING
)

object DebtStatuses {
    const val PENDING = "غير مدفوع"
    const val PARTIAL = "مدفوع جزئياً"
    const val PAID = "مدفوع"
    const val OVERDUE = "متأخر"
}
