package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "payments",
    indices = [
        Index(value = ["debtId"]),
        Index(value = ["customerId"]),
        Index(value = ["customerName"]),
        Index(value = ["paymentDate"])
    ]
)
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long? = null,
    val customerId: Long? = null,
    val customerName: String,
    val amount: Double,
    val paymentDate: Long = System.currentTimeMillis(),
    val paymentMethod: String = "نقدي",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
