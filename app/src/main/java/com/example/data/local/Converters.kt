package com.example.data.local

import androidx.room.TypeConverter
import com.example.data.local.entity.AllocationType
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.ReminderStatus
import com.example.data.local.entity.TransactionType
import com.example.data.local.entity.TransferStatus

class Converters {
    @TypeConverter
    fun fromCustomerStatus(value: CustomerStatus): String = value.name

    @TypeConverter
    fun toCustomerStatus(value: String): CustomerStatus =
        runCatching { CustomerStatus.valueOf(value) }.getOrDefault(CustomerStatus.ACTIVE)

    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType =
        runCatching { TransactionType.valueOf(value) }.getOrDefault(TransactionType.DEBT)

    @TypeConverter
    fun fromTransferStatus(value: TransferStatus): String = value.name

    @TypeConverter
    fun toTransferStatus(value: String): TransferStatus =
        runCatching { TransferStatus.valueOf(value) }.getOrDefault(TransferStatus.NEW)

    @TypeConverter
    fun fromAllocationType(value: AllocationType): String = value.name

    @TypeConverter
    fun toAllocationType(value: String): AllocationType =
        runCatching { AllocationType.valueOf(value) }.getOrDefault(AllocationType.AUTO_FIFO)

    @TypeConverter
    fun fromReminderStatus(value: ReminderStatus): String = value.name

    @TypeConverter
    fun toReminderStatus(value: String): ReminderStatus =
        runCatching { ReminderStatus.valueOf(value) }.getOrDefault(ReminderStatus.PENDING)
}
