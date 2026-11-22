package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.TransferAllocationEntity
import com.example.data.local.entity.TransferCompanyEntity
import com.example.data.local.entity.TransferEntity
import com.example.data.local.entity.TransferStatus
import kotlinx.coroutines.flow.Flow

data class TransferWithCustomer(
    @Embedded val transfer: TransferEntity,
    val matchedCustomerName: String?,
    val matchedCustomerAccount: String?
)

@Dao
interface TransferDao {
    @Query("""
        SELECT tr.*, c.fullName AS matchedCustomerName, c.accountNumber AS matchedCustomerAccount
        FROM transfers tr
        LEFT JOIN customers c ON c.id = tr.customerId
        ORDER BY tr.transferDate DESC, tr.id DESC
    """)
    fun observeAllTransfers(): Flow<List<TransferWithCustomer>>

    @Query("""
        SELECT tr.*, c.fullName AS matchedCustomerName, c.accountNumber AS matchedCustomerAccount
        FROM transfers tr
        LEFT JOIN customers c ON c.id = tr.customerId
        WHERE tr.customerId = :customerId
        ORDER BY tr.transferDate DESC, tr.id DESC
    """)
    fun observeTransfersForCustomer(customerId: Long): Flow<List<TransferWithCustomer>>

    @Query("""
        SELECT tr.*, c.fullName AS matchedCustomerName, c.accountNumber AS matchedCustomerAccount
        FROM transfers tr
        LEFT JOIN customers c ON c.id = tr.customerId
        WHERE tr.id = :transferId
    """)
    fun observeTransferById(transferId: Long): Flow<TransferWithCustomer?>

    @Query("SELECT * FROM transfers WHERE id = :transferId")
    suspend fun getTransferById(transferId: Long): TransferEntity?

    @Query("SELECT * FROM transfers ORDER BY transferDate DESC")
    suspend fun getAllTransfersOnce(): List<TransferEntity>

    @Query("""
        SELECT * FROM transfers
        WHERE normalizedCompanyKey = :companyKey
          AND normalizedReferenceKey = :referenceKey
        LIMIT 1
    """)
    suspend fun findDuplicateTransfer(companyKey: String, referenceKey: String): TransferEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransfer(transfer: TransferEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllTransfersReplace(transfers: List<TransferEntity>)

    @Update
    suspend fun updateTransfer(transfer: TransferEntity)

    @Query("""
        UPDATE transfers
        SET status = :status,
            linkedPaymentTransactionId = :paymentId,
            customerId = :customerId,
            updatedAt = :updatedAt
        WHERE id = :transferId
    """)
    suspend fun markPosted(
        transferId: Long,
        status: TransferStatus,
        paymentId: Long,
        customerId: Long,
        updatedAt: Long
    )

    @Query("UPDATE transfers SET customerId = NULL, linkedPaymentTransactionId = NULL WHERE customerId IN (:customerIds)")
    suspend fun detachCustomersFromTransfers(customerIds: List<Long>)

    @Query("DELETE FROM transfers")
    suspend fun deleteAllTransfers()

    // Transfer Allocations
    @Query("SELECT * FROM transfer_allocations WHERE transferId = :transferId")
    fun observeAllocationsForTransfer(transferId: Long): Flow<List<TransferAllocationEntity>>

    @Query("SELECT * FROM transfer_allocations")
    suspend fun getAllAllocationsOnce(): List<TransferAllocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllocations(allocations: List<TransferAllocationEntity>)

    @Query("DELETE FROM transfer_allocations WHERE transferId = :transferId")
    suspend fun deleteAllocationsForTransfer(transferId: Long)

    @Query("DELETE FROM transfer_allocations")
    suspend fun deleteAllAllocations()

    // Transfer Companies
    @Query("SELECT * FROM transfer_companies ORDER BY isDefault DESC, id ASC")
    fun observeTransferCompanies(): Flow<List<TransferCompanyEntity>>

    @Query("SELECT * FROM transfer_companies ORDER BY isDefault DESC, id ASC")
    suspend fun getAllCompaniesOnce(): List<TransferCompanyEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCompanyIgnore(company: TransferCompanyEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllCompaniesReplace(companies: List<TransferCompanyEntity>)

    @Update
    suspend fun updateCompany(company: TransferCompanyEntity)

    @Query("DELETE FROM transfer_companies")
    suspend fun deleteAllCompanies()
}
