package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.Customer
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerRecordDao {
    @Query("SELECT * FROM customers ORDER BY updatedAt DESC, id DESC")
    fun observeAllCustomers(): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE status = :status ORDER BY name ASC")
    fun observeCustomersByStatus(status: String): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%' ORDER BY name ASC")
    fun searchCustomers(query: String): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE id = :id")
    suspend fun getCustomerById(id: Long): Customer?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: Customer): Long

    @Update
    suspend fun updateCustomer(customer: Customer)

    @Query("UPDATE customers SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateCustomerStatus(id: Long, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM customers WHERE id IN (:ids)")
    suspend fun getCustomersByIds(ids: List<Long>): List<Customer>

    @Delete
    suspend fun deleteCustomer(customer: Customer)

    @Query("DELETE FROM customers WHERE id = :id")
    suspend fun deleteCustomerById(id: Long)

    @Query("DELETE FROM customers WHERE id IN (:ids)")
    suspend fun deleteCustomersByIds(ids: List<Long>)
}
