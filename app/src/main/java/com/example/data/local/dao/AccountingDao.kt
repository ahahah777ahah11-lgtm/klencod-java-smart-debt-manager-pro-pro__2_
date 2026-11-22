package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

data class TransactionWithCustomer(
    @Embedded val transaction: TransactionEntity,
    val customerName: String,
    val customerAccountNumber: String
)

data class DebtWithAllocatedPaid(
    @Embedded val transaction: TransactionEntity,
    val allocatedPaid: Double
) {
    val remainingUnallocated: Double
        get() = (transaction.amount - allocatedPaid).coerceAtLeast(0.0)
}

@Dao
interface AccountingDao {
    @Query("""
        SELECT t.*, c.fullName AS customerName, c.accountNumber AS customerAccountNumber
        FROM transactions t
        INNER JOIN customers c ON c.id = t.customerId
        ORDER BY t.transactionDate DESC, t.id DESC
    """)
    fun observeAllTransactionsWithCustomer(): Flow<List<TransactionWithCustomer>>

    @Query("""
        SELECT t.*, c.fullName AS customerName, c.accountNumber AS customerAccountNumber
        FROM transactions t
        INNER JOIN customers c ON c.id = t.customerId
        WHERE t.customerId = :customerId
        ORDER BY t.transactionDate ASC, t.id ASC
    """)
    fun observeCustomerTransactionsAsc(customerId: Long): Flow<List<TransactionWithCustomer>>

    @Query("""
        SELECT t.*, c.fullName AS customerName, c.accountNumber AS customerAccountNumber
        FROM transactions t
        INNER JOIN customers c ON c.id = t.customerId
        WHERE t.customerId = :customerId
        ORDER BY t.transactionDate ASC, t.id ASC
    """)
    suspend fun getCustomerTransactionsAscOnce(customerId: Long): List<TransactionWithCustomer>

    @Query("SELECT * FROM transactions ORDER BY transactionDate ASC, id ASC")
    suspend fun getAllTransactionsOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getTransactionById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getByIdempotencyKey(key: String): TransactionEntity?

    @Query("SELECT COALESCE(SUM(signedImpact), 0.0) FROM transactions WHERE customerId = :customerId")
    suspend fun getCustomerBalanceOnce(customerId: Long): Double

    @Query("""
        SELECT t.*, COALESCE(SUM(ta.allocatedAmount), 0.0) AS allocatedPaid
        FROM transactions t
        LEFT JOIN transfer_allocations ta ON ta.debtTransactionId = t.id
        WHERE t.customerId = :customerId
          AND t.isReversed = 0
          AND (t.type = 'DEBT' OR t.type = 'OPENING_BALANCE')
        GROUP BY t.id
        ORDER BY t.transactionDate ASC, t.id ASC
    """)
    suspend fun getUnreversedDebtsWithAllocations(customerId: Long): List<DebtWithAllocatedPaid>

    @Query("""
        SELECT t.*, COALESCE(SUM(ta.allocatedAmount), 0.0) AS allocatedPaid
        FROM transactions t
        LEFT JOIN transfer_allocations ta ON ta.debtTransactionId = t.id
        WHERE t.customerId = :customerId
          AND t.isReversed = 0
          AND (t.type = 'DEBT' OR t.type = 'OPENING_BALANCE')
        GROUP BY t.id
        ORDER BY t.transactionDate ASC, t.id ASC
    """)
    fun observeCustomerDebtsWithAllocations(customerId: Long): Flow<List<DebtWithAllocatedPaid>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactionIgnore(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllReplace(transactions: List<TransactionEntity>)

    @Query("UPDATE transactions SET isReversed = 1 WHERE id = :transactionId")
    suspend fun markReversed(transactionId: Long)

    @Query("DELETE FROM transactions WHERE customerId IN (:customerIds) AND reversesTransactionId IS NOT NULL")
    suspend fun deleteReversedTransactionsForCustomers(customerIds: List<Long>)

    @Query("DELETE FROM transactions WHERE customerId IN (:customerIds)")
    suspend fun deleteTransactionsForCustomers(customerIds: List<Long>)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}
