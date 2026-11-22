package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.CustomerStatus
import kotlinx.coroutines.flow.Flow

data class CustomerWithBalance(
    @Embedded val customer: CustomerEntity,
    val openingBalance: Double,
    val totalDebts: Double,
    val totalDebitAdjustments: Double,
    val totalPayments: Double,
    val totalCreditAdjustments: Double,
    val netBalance: Double,
    val transactionCount: Int,
    val lastTransactionDate: Long?
)

@Dao
interface CustomerDao {
    @Query("""
        SELECT c.*,
               COALESCE(SUM(CASE WHEN t.type = 'OPENING_BALANCE' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS openingBalance,
               COALESCE(SUM(CASE WHEN t.type = 'DEBT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalDebts,
               COALESCE(SUM(CASE WHEN t.type = 'DEBIT_ADJUSTMENT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalDebitAdjustments,
               COALESCE(SUM(CASE WHEN t.type = 'PAYMENT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalPayments,
               COALESCE(SUM(CASE WHEN t.type = 'CREDIT_ADJUSTMENT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalCreditAdjustments,
               COALESCE(SUM(t.signedImpact), 0.0) AS netBalance,
               COUNT(t.id) AS transactionCount,
               MAX(t.transactionDate) AS lastTransactionDate
        FROM customers c
        LEFT JOIN transactions t ON t.customerId = c.id
        GROUP BY c.id
        ORDER BY c.updatedAt DESC
    """)
    fun observeCustomersWithBalance(): Flow<List<CustomerWithBalance>>

    @Query("""
        SELECT c.*,
               COALESCE(SUM(CASE WHEN t.type = 'OPENING_BALANCE' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS openingBalance,
               COALESCE(SUM(CASE WHEN t.type = 'DEBT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalDebts,
               COALESCE(SUM(CASE WHEN t.type = 'DEBIT_ADJUSTMENT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalDebitAdjustments,
               COALESCE(SUM(CASE WHEN t.type = 'PAYMENT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalPayments,
               COALESCE(SUM(CASE WHEN t.type = 'CREDIT_ADJUSTMENT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalCreditAdjustments,
               COALESCE(SUM(t.signedImpact), 0.0) AS netBalance,
               COUNT(t.id) AS transactionCount,
               MAX(t.transactionDate) AS lastTransactionDate
        FROM customers c
        LEFT JOIN transactions t ON t.customerId = c.id
        WHERE c.id = :customerId
        GROUP BY c.id
    """)
    fun observeCustomerWithBalance(customerId: Long): Flow<CustomerWithBalance?>

    @Query("""
        SELECT c.*,
               COALESCE(SUM(CASE WHEN t.type = 'OPENING_BALANCE' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS openingBalance,
               COALESCE(SUM(CASE WHEN t.type = 'DEBT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalDebts,
               COALESCE(SUM(CASE WHEN t.type = 'DEBIT_ADJUSTMENT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalDebitAdjustments,
               COALESCE(SUM(CASE WHEN t.type = 'PAYMENT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalPayments,
               COALESCE(SUM(CASE WHEN t.type = 'CREDIT_ADJUSTMENT' AND t.isReversed = 0 THEN t.amount ELSE 0 END), 0.0) AS totalCreditAdjustments,
               COALESCE(SUM(t.signedImpact), 0.0) AS netBalance,
               COUNT(t.id) AS transactionCount,
               MAX(t.transactionDate) AS lastTransactionDate
        FROM customers c
        LEFT JOIN transactions t ON t.customerId = c.id
        GROUP BY c.id
    """)
    suspend fun getCustomersWithBalanceOnce(): List<CustomerWithBalance>

    @Query("SELECT * FROM customers ORDER BY fullName ASC")
    suspend fun getAllCustomersOnce(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id")
    suspend fun getCustomerById(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE accountNumber = :accountNumber LIMIT 1")
    suspend fun getCustomerByAccountNumber(accountNumber: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE phoneNumber = :phone OR alternativePhone = :phone LIMIT 1")
    suspend fun getCustomerByPhone(phone: String): CustomerEntity?

    @Query("SELECT COALESCE(MAX(id), 0) FROM customers")
    suspend fun getMaxCustomerId(): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustomer(customer: CustomerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllReplace(customers: List<CustomerEntity>)

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Query("SELECT * FROM customers WHERE id IN (:ids)")
    suspend fun getCustomersByIds(ids: List<Long>): List<CustomerEntity>

    @Query("UPDATE customers SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: CustomerStatus, updatedAt: Long)

    @Query("DELETE FROM customers WHERE id IN (:ids)")
    suspend fun deleteCustomersByIds(ids: List<Long>)

    @Query("DELETE FROM customers")
    suspend fun deleteAll()
}
