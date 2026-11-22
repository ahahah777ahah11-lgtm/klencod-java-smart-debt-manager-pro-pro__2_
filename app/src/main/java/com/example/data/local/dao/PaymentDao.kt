package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.Payment
import kotlinx.coroutines.flow.Flow

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments ORDER BY paymentDate DESC, id DESC")
    fun observeAllPayments(): Flow<List<Payment>>

    @Query("SELECT * FROM payments WHERE customerName = :customerName ORDER BY paymentDate DESC, id DESC")
    fun observePaymentsForCustomer(customerName: String): Flow<List<Payment>>

    @Query("SELECT * FROM payments WHERE customerId = :customerId ORDER BY paymentDate DESC, id DESC")
    fun observePaymentsByCustomerId(customerId: Long): Flow<List<Payment>>

    @Query("SELECT * FROM payments WHERE debtId = :debtId ORDER BY paymentDate DESC, id DESC")
    fun observePaymentsForDebt(debtId: Long): Flow<List<Payment>>

    @Query("SELECT * FROM payments ORDER BY paymentDate DESC, id DESC")
    suspend fun getAllPaymentsOnce(): List<Payment>

    @Query("SELECT * FROM payments WHERE debtId = :debtId ORDER BY paymentDate DESC, id DESC")
    suspend fun getPaymentsForDebtOnce(debtId: Long): List<Payment>

    @Query("SELECT * FROM payments WHERE customerName = :customerName ORDER BY paymentDate DESC, id DESC")
    suspend fun getPaymentsForCustomerOnce(customerName: String): List<Payment>

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM payments WHERE debtId = :debtId")
    suspend fun getTotalPaidForDebtOnce(debtId: Long): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: Payment): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(payments: List<Payment>)

    @Update
    suspend fun updatePayment(payment: Payment)

    @Delete
    suspend fun deletePayment(payment: Payment)

    @Query("DELETE FROM payments WHERE id = :id")
    suspend fun deletePaymentById(id: Long)

    @Query("DELETE FROM payments")
    suspend fun deleteAll()
}
