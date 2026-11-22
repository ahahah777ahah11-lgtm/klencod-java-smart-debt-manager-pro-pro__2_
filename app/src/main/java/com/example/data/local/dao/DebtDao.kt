package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.Debt
import kotlinx.coroutines.flow.Flow

@Dao
interface DebtDao {
    @Query("SELECT * FROM debts ORDER BY id DESC")
    fun observeAllDebts(): Flow<List<Debt>>

    @Query("SELECT * FROM debts WHERE status = :status ORDER BY dueDate ASC, id DESC")
    fun observeDebtsByStatus(status: String): Flow<List<Debt>>

    @Query("SELECT * FROM debts WHERE customerName LIKE '%' || :query || '%' ORDER BY dueDate ASC, id DESC")
    fun searchDebtsByCustomerName(query: String): Flow<List<Debt>>

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM debts WHERE status != :paidStatus")
    fun observeTotalOutstandingDebtAmount(paidStatus: String = "مدفوع"): Flow<Double>

    @Query("SELECT * FROM debts ORDER BY id DESC")
    suspend fun getAllDebtsOnce(): List<Debt>

    @Query("SELECT * FROM debts WHERE id = :id")
    suspend fun getDebtById(id: Long): Debt?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: Debt): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(debts: List<Debt>)

    @Update
    suspend fun updateDebt(debt: Debt)

    @Query("UPDATE debts SET status = :status WHERE id = :id")
    suspend fun updateDebtStatus(id: Long, status: String)

    @Query("UPDATE debts SET status = :status WHERE id IN (:ids)")
    suspend fun updateDebtsStatus(ids: List<Long>, status: String)

    @Delete
    suspend fun deleteDebt(debt: Debt)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun deleteDebtById(id: Long)

    @Query("DELETE FROM debts WHERE id IN (:ids)")
    suspend fun deleteDebtsByIds(ids: List<Long>)

    @Query("DELETE FROM debts")
    suspend fun deleteAll()
}
