package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.AppSettingsEntity
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.BackupHistoryEntity
import com.example.data.local.entity.ImportHistoryEntity
import com.example.data.local.entity.ReminderEntity
import com.example.data.local.entity.ReminderStatus
import com.example.data.local.entity.SmsLogEntity
import com.example.data.local.entity.SmsTemplateEntity
import kotlinx.coroutines.flow.Flow

data class ReminderWithCustomer(
    @Embedded val reminder: ReminderEntity,
    val customerName: String,
    val customerPhone: String
)

@Dao
interface OperationsDao {
    // Reminders
    @Query("""
        SELECT r.*, c.fullName AS customerName, c.phoneNumber AS customerPhone
        FROM reminders r
        INNER JOIN customers c ON c.id = r.customerId
        ORDER BY r.dueDate ASC
    """)
    fun observeRemindersWithCustomer(): Flow<List<ReminderWithCustomer>>

    @Query("SELECT * FROM reminders")
    suspend fun getAllRemindersOnce(): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: ReminderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllRemindersReplace(reminders: List<ReminderEntity>)

    @Query("UPDATE reminders SET status = :status WHERE id = :id")
    suspend fun updateReminderStatus(id: Long, status: ReminderStatus)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: Long)

    @Query("DELETE FROM reminders")
    suspend fun deleteAllReminders()

    // SMS Templates
    @Query("SELECT * FROM sms_templates ORDER BY isDefault DESC, id ASC")
    fun observeSmsTemplates(): Flow<List<SmsTemplateEntity>>

    @Query("SELECT * FROM sms_templates")
    suspend fun getAllSmsTemplatesOnce(): List<SmsTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmsTemplate(template: SmsTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSmsTemplateIgnore(template: SmsTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllTemplatesReplace(templates: List<SmsTemplateEntity>)

    @Query("UPDATE sms_templates SET isDefault = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setDefaultTemplate(id: Long)

    @Query("DELETE FROM sms_templates WHERE id = :id")
    suspend fun deleteSmsTemplate(id: Long)

    @Query("DELETE FROM sms_templates")
    suspend fun deleteAllTemplates()

    // SMS Logs
    @Query("SELECT * FROM sms_logs ORDER BY createdAt DESC")
    fun observeSmsLogs(): Flow<List<SmsLogEntity>>

    @Query("SELECT * FROM sms_logs ORDER BY createdAt DESC")
    suspend fun getAllSmsLogsOnce(): List<SmsLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmsLog(log: SmsLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllSmsLogsReplace(logs: List<SmsLogEntity>)

    @Query("DELETE FROM sms_logs")
    suspend fun deleteAllSmsLogs()

    // Import History
    @Query("SELECT * FROM import_history ORDER BY createdAt DESC")
    fun observeImportHistory(): Flow<List<ImportHistoryEntity>>

    @Query("SELECT * FROM import_history ORDER BY createdAt DESC")
    suspend fun getAllImportHistoryOnce(): List<ImportHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImportHistory(history: ImportHistoryEntity): Long

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 500")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC")
    suspend fun getAllAuditLogsOnce(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllAuditLogsReplace(logs: List<AuditLogEntity>)

    @Query("DELETE FROM audit_logs")
    suspend fun deleteAllAuditLogs()

    // App Settings
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeAppSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getAppSettingsOnce(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppSettings(settings: AppSettingsEntity)

    // Backup History
    @Query("SELECT * FROM backup_history ORDER BY createdAt DESC")
    fun observeBackupHistory(): Flow<List<BackupHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBackupHistory(history: BackupHistoryEntity): Long
}
