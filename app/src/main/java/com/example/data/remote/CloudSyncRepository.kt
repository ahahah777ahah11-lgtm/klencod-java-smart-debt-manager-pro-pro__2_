package com.example.data.remote

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.room.withTransaction
import com.example.R
import com.example.data.local.SmartDebtDatabase
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CustomerEntity
import com.example.data.local.entity.CustomerStatus
import com.example.data.local.entity.Debt
import com.example.data.local.entity.TransactionEntity
import com.example.data.local.entity.TransactionType
import com.example.domain.Formatters
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale

class CloudSyncRepository(
    private val context: Context,
    private val db: SmartDebtDatabase,
    val authProvider: AuthSessionProvider = FirebaseAuthSessionProvider(context)
) {
    private val firestore: FirebaseFirestore by lazy {
        val dbId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }

    private fun authOrNull(): FirebaseAuth? = try {
        Firebase.auth
    } catch (_: Exception) {
        null
    }

    fun observeCloudCustomers(uid: String): Flow<List<CloudCustomer>> {
        val path = "users/$uid/customers"
        return firestore.collection("users").document(uid).collection("customers")
            .snapshots()
            .map { snap -> snap.toObjects(CloudCustomer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { err ->
                if (err is CancellationException) {
                    val cause = FirestoreErrorHandler.unwrapFirestoreThrowable(err)
                    if (cause === err) throw err
                    throw FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, path, authOrNull())
                }
                throw FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, path, authOrNull())
            }
    }

    fun observeCloudDebts(uid: String): Flow<List<CloudDebt>> {
        val path = "users/$uid/debts"
        return firestore.collection("users").document(uid).collection("debts")
            .snapshots()
            .map { snap -> snap.toObjects(CloudDebt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { err ->
                if (err is CancellationException) {
                    val cause = FirestoreErrorHandler.unwrapFirestoreThrowable(err)
                    if (cause === err) throw err
                    throw FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, path, authOrNull())
                }
                throw FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, path, authOrNull())
            }
    }

    fun observeCloudTransactions(uid: String): Flow<List<CloudTransaction>> {
        val path = "users/$uid/transactions"
        return firestore.collection("users").document(uid).collection("transactions")
            .snapshots()
            .map { snap -> snap.toObjects(CloudTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { err ->
                if (err is CancellationException) {
                    val cause = FirestoreErrorHandler.unwrapFirestoreThrowable(err)
                    if (cause === err) throw err
                    throw FirestoreErrorHandler.handleFirestoreError(cause, OperationType.LIST, path, authOrNull())
                }
                throw FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, path, authOrNull())
            }
    }

    suspend fun syncBidirectional(
        uid: String,
        displayName: String,
        email: String
    ): Result<SyncSummary> {
        val userDocPath = "users/$uid"
        return try {
            val userRef = firestore.collection("users").document(uid)
            val customersCol = userRef.collection("customers")
            val debtsCol = userRef.collection("debts")
            val txCol = userRef.collection("transactions")

            val customerDao = db.customerDao()
            val accountingDao = db.accountingDao()
            val debtDao = db.debtDao()
            val opsDao = db.operationsDao()
            val settings = opsDao.getAppSettingsOnce()

            // 1. Read current remote snapshot
            val remoteCustomers = try {
                customersCol.get().await().toObjects(CloudCustomer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } catch (e: Exception) {
                throw FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, "$userDocPath/customers", authOrNull())
            }
            val remoteDebts = try {
                debtsCol.get().await().toObjects(CloudDebt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } catch (e: Exception) {
                throw FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, "$userDocPath/debts", authOrNull())
            }
            val remoteTransactions = try {
                txCol.get().await().toObjects(CloudTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } catch (e: Exception) {
                throw FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, "$userDocPath/transactions", authOrNull())
            }

            // 2. Read local snapshot
            val localCustomersWithBalance = customerDao.getCustomersWithBalanceOnce()
            val localCustomerById = localCustomersWithBalance.associateBy { it.customer.id }
            val localDebts = debtDao.getAllDebtsOnce()
            val localTransactions = accountingDao.getAllTransactionsOnce()

            // 3. Download newer/missing remote records into Room inside atomic transaction
            var downloadedCustomers = 0
            var downloadedDebts = 0
            var downloadedTx = 0

            db.withTransaction {
                val customerMapByAcc = customerDao.getAllCustomersOnce()
                    .associateBy { it.accountNumber.trim() }
                    .toMutableMap()

                remoteCustomers.forEach { rc ->
                    val acc = rc.accountNumber.trim()
                    if (acc.isNotEmpty() && rc.fullName.isNotBlank()) {
                        val existing = customerMapByAcc[acc]
                        val targetStatus = if (rc.status == "ARCHIVED") CustomerStatus.ARCHIVED else CustomerStatus.ACTIVE
                        if (existing == null) {
                            val newId = customerDao.insertCustomer(
                                CustomerEntity(
                                    accountNumber = acc,
                                    fullName = rc.fullName.trim(),
                                    phoneNumber = rc.phoneNumber.trim(),
                                    alternativePhone = rc.alternativePhone.trim(),
                                    address = rc.address.trim(),
                                    notes = rc.notes.trim(),
                                    status = targetStatus,
                                    updatedAt = rc.localUpdatedAtMillis.coerceAtLeast(System.currentTimeMillis())
                                )
                            )
                            customerDao.getCustomerById(newId)?.let { customerMapByAcc[acc] = it }
                            downloadedCustomers++
                        } else if (rc.localUpdatedAtMillis > existing.updatedAt) {
                            val updated = existing.copy(
                                fullName = rc.fullName.trim(),
                                phoneNumber = rc.phoneNumber.trim(),
                                alternativePhone = rc.alternativePhone.trim(),
                                address = rc.address.trim(),
                                notes = rc.notes.trim(),
                                status = targetStatus,
                                updatedAt = rc.localUpdatedAtMillis
                            )
                            customerDao.updateCustomer(updated)
                            customerMapByAcc[acc] = updated
                            downloadedCustomers++
                        }
                    }
                }

                // Merge Debts by deterministic syncKey
                val currentDebts = debtDao.getAllDebtsOnce()
                val localDebtByKey = currentDebts.associateBy { debtSyncKey(it) }.toMutableMap()
                remoteDebts.forEach { rd ->
                    val key = rd.syncKey.ifBlank { debtSyncKeyRaw(rd.customerName, rd.amount, rd.dueDateMillis) }
                    val existing = localDebtByKey[key]
                    if (existing == null && rd.customerName.isNotBlank()) {
                        val insertedId = debtDao.insertDebt(
                            Debt(
                                customerName = rd.customerName.trim(),
                                amount = rd.amount,
                                dueDate = rd.dueDateMillis,
                                status = CloudDebt.normalizeDebtStatus(rd.status)
                            )
                        )
                        localDebtByKey[key] = Debt(
                            id = insertedId,
                            customerName = rd.customerName.trim(),
                            amount = rd.amount,
                            dueDate = rd.dueDateMillis,
                            status = CloudDebt.normalizeDebtStatus(rd.status)
                        )
                        downloadedDebts++
                    } else if (existing != null) {
                        val remoteStatus = CloudDebt.normalizeDebtStatus(rd.status)
                        if (existing.status != remoteStatus) {
                            debtDao.updateDebtStatus(existing.id, remoteStatus)
                            downloadedDebts++
                        }
                    }
                }

                // Merge Transactions by idempotencyKey
                val existingTxByKey = accountingDao.getAllTransactionsOnce()
                    .mapNotNull { t -> t.idempotencyKey?.let { it to t } }
                    .toMap()
                    .toMutableMap()

                remoteTransactions.forEach { rt ->
                    val key = rt.idempotencyKey.trim()
                    if (key.isNotEmpty() && key !in existingTxByKey) {
                        val owner = customerMapByAcc[rt.customerAccountNumber.trim()]
                        if (owner != null && rt.amount > 0.0) {
                            val parsedType = runCatching { TransactionType.valueOf(rt.type) }
                                .getOrDefault(TransactionType.DEBT)
                            val insertedId = accountingDao.insertTransactionIgnore(
                                TransactionEntity(
                                    customerId = owner.id,
                                    type = parsedType,
                                    amount = rt.amount,
                                    signedImpact = rt.signedImpact,
                                    currency = rt.currency,
                                    title = rt.title,
                                    notes = rt.notes,
                                    transactionDate = rt.transactionDateMillis,
                                    dueDate = rt.dueDateMillis,
                                    idempotencyKey = key,
                                    isReversed = rt.reversed
                                )
                            )
                            if (insertedId > 0L) {
                                downloadedTx++
                            }
                        }
                    }
                }

                opsDao.insertAuditLog(
                    AuditLogEntity(
                        action = "CLOUD_SYNC",
                        entityType = "FIRESTORE",
                        entityId = null,
                        details = "مزامنة سحابية مع Firestore: تنزيل $downloadedCustomers عميل، $downloadedDebts دين، $downloadedTx معاملة"
                    )
                )
            }

            // 4. Re-read post-merge Room data and upload up-to-date local snapshot in chunked batches
            val mergedCustomers = customerDao.getCustomersWithBalanceOnce()
            val mergedDebts = debtDao.getAllDebtsOnce()
            val mergedTransactions = accountingDao.getAllTransactionsOnce()
            val mergedCustById = mergedCustomers.associateBy { it.customer.id }

            val writes = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            writes += userRef to UserSyncProfile(
                displayName = displayName,
                email = email,
                storeName = settings?.storeName ?: "متجري المحاسبي",
                currency = settings?.defaultCurrency ?: "ريال"
            ).toWriteMap()

            mergedCustomers.forEach { cwb ->
                val c = cwb.customer
                val docId = sanitizeDocId("c_${c.accountNumber}")
                writes += customersCol.document(docId) to CloudCustomer(
                    accountNumber = c.accountNumber,
                    fullName = c.fullName,
                    phoneNumber = c.phoneNumber,
                    alternativePhone = c.alternativePhone,
                    address = c.address,
                    notes = c.notes,
                    status = c.status.name,
                    netBalance = cwb.netBalance,
                    localUpdatedAtMillis = c.updatedAt
                ).toWriteMap()
            }

            mergedDebts.forEach { d ->
                val key = debtSyncKey(d)
                writes += debtsCol.document(key) to CloudDebt(
                    syncKey = key,
                    customerName = d.customerName,
                    amount = d.amount,
                    dueDateMillis = d.dueDate,
                    status = d.status
                ).toWriteMap()
            }

            mergedTransactions.forEach { tx ->
                val cust = mergedCustById[tx.customerId]?.customer
                if (cust != null) {
                    val txKey = tx.idempotencyKey?.takeIf { it.isNotBlank() }
                        ?: transactionSyncKey(cust.accountNumber, tx)
                    val docId = sanitizeDocId(txKey)
                    writes += txCol.document(docId) to CloudTransaction(
                        customerAccountNumber = cust.accountNumber,
                        customerName = cust.fullName,
                        type = tx.type.name,
                        amount = tx.amount,
                        signedImpact = tx.signedImpact,
                        currency = tx.currency,
                        title = tx.title,
                        notes = tx.notes,
                        transactionDateMillis = tx.transactionDate,
                        dueDateMillis = tx.dueDate,
                        idempotencyKey = txKey,
                        reversed = tx.isReversed
                    ).toWriteMap()
                }
            }

            writes.chunked(450).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { (ref, map) ->
                    batch.set(ref, map, SetOptions.merge())
                }
                try {
                    batch.commit().await()
                } catch (e: Exception) {
                    throw FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, userDocPath, authOrNull())
                }
            }

            Result.success(
                SyncSummary(
                    customersUploaded = mergedCustomers.size,
                    customersDownloaded = downloadedCustomers,
                    debtsUploaded = mergedDebts.size,
                    debtsDownloaded = downloadedDebts,
                    transactionsUploaded = mergedTransactions.size,
                    transactionsDownloaded = downloadedTx,
                    syncedAtMillis = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val wrapped = if (e is IllegalStateException && e.cause != null) e
            else FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, userDocPath, authOrNull())
            Result.failure(wrapped)
        }
    }

    suspend fun deleteCloudCustomerAndDebts(
        uid: String,
        accountNumber: String,
        debtSyncKeys: List<String>
    ) {
        try {
            val userRef = firestore.collection("users").document(uid)
            val batch = firestore.batch()
            if (accountNumber.isNotBlank()) {
                batch.delete(userRef.collection("customers").document(sanitizeDocId("c_$accountNumber")))
            }
            debtSyncKeys.forEach { key ->
                batch.delete(userRef.collection("debts").document(sanitizeDocId(key)))
            }
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, "users/$uid/customers", authOrNull())
        }
    }

    suspend fun signOutCompletely() {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (_: Exception) {
                // Credential Manager may have no active state on emulators or test hosts
            }
            authProvider.signOutFirebase()
        }
    }

    companion object {
        fun sanitizeDocId(raw: String): String {
            val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            return cleaned.take(120).ifEmpty { "doc_${System.nanoTime()}" }
        }

        fun debtSyncKey(debt: Debt): String =
            debtSyncKeyRaw(debt.customerName, debt.amount, debt.dueDate)

        fun debtSyncKeyRaw(customerName: String, amount: Double, dueDateMillis: Long?): String {
            val canonical = "${Formatters.normalizeName(customerName)}|${String.format(Locale.US, "%.2f", amount)}|${dueDateMillis ?: 0L}"
            return "d_${sha256Prefix(canonical)}"
        }

        fun transactionSyncKey(customerAccountNumber: String, tx: TransactionEntity): String {
            val canonical = "$customerAccountNumber|${tx.type.name}|${tx.transactionDate}|${String.format(Locale.US, "%.2f", tx.amount)}|${tx.title}"
            return "tx_${sha256Prefix(canonical)}"
        }

        private fun sha256Prefix(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return bytes.take(12).joinToString("") { "%02x".format(it) }
        }
    }
}
