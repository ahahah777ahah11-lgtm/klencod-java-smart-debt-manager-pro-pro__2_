package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.SmartDebtDatabase
import com.example.data.remote.AuthUserSession
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.DriveSyncSnapshotResult
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.GoogleDriveLinkState
import com.example.data.remote.GoogleDriveSyncManager
import com.example.data.remote.SyncSummary
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    data object SignedOut : AuthUiState
    data class SignedIn(val session: AuthUserSession) : AuthUiState
}

sealed interface CloudSyncStatus {
    data object Idle : CloudSyncStatus
    data object Syncing : CloudSyncStatus
    data class Success(val summary: SyncSummary) : CloudSyncStatus
    data class Error(val message: String) : CloudSyncStatus
}

data class CloudLiveCounts(
    val customersCount: Int = 0,
    val debtsCount: Int = 0,
    val transactionsCount: Int = 0,
    val errorMessage: String? = null
)

class CloudSyncViewModel(
    private val syncRepository: CloudSyncRepository
) : ViewModel() {

    private var activeSyncJob: Job? = null
    private var silentSignInAttempted = false

    val authState: StateFlow<AuthUiState> = syncRepository.authProvider.authStateFlow
        .let { flow ->
            kotlinx.coroutines.flow.flow {
                flow.collect { session ->
                    emit(if (session == null) AuthUiState.SignedOut else AuthUiState.SignedIn(session))
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = syncRepository.authProvider.currentSession()
                ?.let { AuthUiState.SignedIn(it) } ?: AuthUiState.SignedOut
        )

    private val _authInProgress = MutableStateFlow(false)
    val authInProgress: StateFlow<Boolean> = _authInProgress.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _syncStatus = MutableStateFlow<CloudSyncStatus>(CloudSyncStatus.Idle)
    val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    private val _driveLinkState = MutableStateFlow(GoogleDriveLinkState())
    val driveLinkState: StateFlow<GoogleDriveLinkState> = _driveLinkState.asStateFlow()

    private val _driveSyncMessage = MutableStateFlow<String?>(null)
    val driveSyncMessage: StateFlow<String?> = _driveSyncMessage.asStateFlow()

    private val _driveSyncInProgress = MutableStateFlow(false)
    val driveSyncInProgress: StateFlow<Boolean> = _driveSyncInProgress.asStateFlow()

    private val _lastDriveSnapshot = MutableStateFlow<DriveSyncSnapshotResult?>(null)
    val lastDriveSnapshot: StateFlow<DriveSyncSnapshotResult?> = _lastDriveSnapshot.asStateFlow()

    fun refreshDriveState(context: Context) {
        _driveLinkState.value = GoogleDriveSyncManager.getState(context)
        GoogleDriveSyncManager.syncScheduleIfLinked(context)
    }

    fun linkGoogleDriveWithEmail(context: Context, email: String, displayName: String = "") {
        runCatching {
            val state = GoogleDriveSyncManager.linkAccount(
                context = context,
                email = email,
                displayName = displayName,
                enableDailyAutoSync = true
            )
            _driveLinkState.value = state
            _authError.value = null
            _driveSyncMessage.value = "تم ربط حساب Google Drive (${state.accountEmail}) وتفعيل المزامنة اليومية التلقائية."
        }.onFailure { err ->
            _authError.value = err.localizedMessage ?: "تعذر ربط حساب Google Drive."
        }
    }

    fun launchGoogleDriveAccountLinking(activityContext: Context) {
        if (_authInProgress.value) return
        viewModelScope.launch {
            _authInProgress.value = true
            _authError.value = null
            try {
                val webClientId = activityContext.getString(R.string.default_web_client_id)
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val credentialManager = CredentialManager.create(activityContext)
                val response = credentialManager.getCredential(activityContext, request)
                val credential = response.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleIdCred = GoogleIdTokenCredential.createFrom(credential.data)
                    val email = googleIdCred.id
                    val name = googleIdCred.displayName.orEmpty()
                    val linked = GoogleDriveSyncManager.linkAccount(
                        context = activityContext,
                        email = email,
                        displayName = name,
                        enableDailyAutoSync = true
                    )
                    _driveLinkState.value = linked
                    _driveSyncMessage.value = "تم ربط حساب Google Drive (${linked.accountEmail}) وتفعيل المزامنة اليومية التلقائية."
                    runCatching { syncRepository.authProvider.signInWithGoogleIdToken(googleIdCred.idToken) }
                } else {
                    _authError.value = "تعذر قراءة حساب Google لربطه مع Google Drive."
                }
            } catch (_: GetCredentialCancellationException) {
                _authError.value = "تم إلغاء اختيار حساب Google Drive."
            } catch (_: NoCredentialException) {
                _authError.value = "لا يوجد حساب Google مسجّل على الجهاز. يمكنك إدخال بريد حساب Google Drive يدوياً بالأسفل للربط والمزامنة."
            } catch (e: GetCredentialException) {
                _authError.value = "تعذر اختيار حساب Google: ${e.localizedMessage ?: "أدخل بريد Google Drive يدوياً"}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _authError.value = e.localizedMessage ?: "تعذر ربط حساب Google Drive."
            } finally {
                _authInProgress.value = false
            }
        }
    }

    fun unlinkGoogleDrive(context: Context) {
        _driveLinkState.value = GoogleDriveSyncManager.unlinkAccount(context)
        _driveSyncMessage.value = "تم فك ارتباط حساب Google Drive وإيقاف المزامنة اليومية."
        viewModelScope.launch {
            runCatching { syncRepository.signOutCompletely() }
        }
    }

    fun setGoogleDriveDailyAutoSync(context: Context, enabled: Boolean) {
        _driveLinkState.value = GoogleDriveSyncManager.setDailyAutoSyncEnabled(context, enabled)
        _driveSyncMessage.value = if (enabled) {
            "تم تفعيل المزامنة اليومية التلقائية عبر Google Drive (كل 24 ساعة)."
        } else {
            "تم إيقاف المزامنة اليومية التلقائية عبر Google Drive."
        }
    }

    fun syncGoogleDriveNow(context: Context) {
        if (_driveSyncInProgress.value) return
        viewModelScope.launch {
            _driveSyncInProgress.value = true
            _authError.value = null
            val res = GoogleDriveSyncManager.performDriveBackupSync(
                context = context,
                db = SmartDebtDatabase.getInstance(context.applicationContext)
            )
            res.onSuccess { snapshot ->
                _driveLinkState.value = GoogleDriveSyncManager.getState(context)
                _lastDriveSnapshot.value = snapshot
                _driveSyncMessage.value = "تمت مزامنة نسخة Google Drive (${snapshot.fileName}): ${snapshot.customersCount} عميل، ${snapshot.debtsCount} دين، ${snapshot.paymentsCount} دفعة."
            }.onFailure { err ->
                _authError.value = err.localizedMessage ?: "فشلت المزامنة عبر Google Drive"
            }
            _driveSyncInProgress.value = false
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val cloudCounts: StateFlow<CloudLiveCounts> = authState.flatMapLatest { state ->
        when (state) {
            is AuthUiState.SignedOut -> flowOf(CloudLiveCounts())
            is AuthUiState.SignedIn -> {
                val uid = state.session.uid
                combine(
                    syncRepository.observeCloudCustomers(uid),
                    syncRepository.observeCloudDebts(uid),
                    syncRepository.observeCloudTransactions(uid)
                ) { customers, debts, txs ->
                    CloudLiveCounts(
                        customersCount = customers.size,
                        debtsCount = debts.size,
                        transactionsCount = txs.size,
                        errorMessage = null
                    )
                }.catch { err ->
                    val realErr = FirestoreErrorHandler.unwrapFirestoreThrowable(err)
                    if (realErr is CancellationException) throw realErr
                    emit(CloudLiveCounts(errorMessage = FirestoreErrorHandler.mapFriendlyArabicMessage(realErr)))
                }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CloudLiveCounts()
    )

    fun trySilentGoogleSignIn(activityContext: Context) {
        if (silentSignInAttempted) return
        silentSignInAttempted = true
        if (syncRepository.authProvider.currentSession() != null) return

        viewModelScope.launch {
            try {
                val webClientId = activityContext.getString(R.string.default_web_client_id)
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(true)
                    .setServerClientId(webClientId)
                    .setAutoSelectEnabled(true)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val credentialManager = CredentialManager.create(activityContext)
                val response = credentialManager.getCredential(activityContext, request)
                handleCredentialResponse(response.credential)
            } catch (e: GetCredentialCancellationException) {
                Log.w("CloudSyncViewModel", "Silent Google sign-in cancelled by user", e)
            } catch (_: NoCredentialException) {
                // Expected on first launch before explicit Google Sign-In
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CloudSyncViewModel", "Silent sign-in unavailable: ${e.message}")
            }
        }
    }

    fun launchInteractiveGoogleSignIn(activityContext: Context) {
        if (_authInProgress.value) return
        viewModelScope.launch {
            _authInProgress.value = true
            _authError.value = null
            try {
                val webClientId = activityContext.getString(R.string.default_web_client_id)
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val credentialManager = CredentialManager.create(activityContext)
                val response = credentialManager.getCredential(activityContext, request)
                handleCredentialResponse(response.credential)
            } catch (e: GetCredentialCancellationException) {
                Log.w("CloudSyncViewModel", "User cancelled Google Sign-In dialog", e)
                _authError.value = "تم إلغاء تسجيل الدخول بحساب Google."
            } catch (e: NoCredentialException) {
                _authError.value = "لم يتم العثور على حساب Google مسجّل على هذا الجهاز. أضف حساب Google في إعدادات الجهاز ثم أعد المحاولة."
            } catch (e: GetCredentialException) {
                _authError.value = "تعذر إتمام المصادقة عبر Google: ${e.localizedMessage ?: "يرجى المحاولة لاحقاً"}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _authError.value = e.localizedMessage ?: "تعذر تسجيل الدخول بحساب Google."
            } finally {
                _authInProgress.value = false
            }
        }
    }

    private suspend fun handleCredentialResponse(credential: androidx.credentials.Credential) {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdCred = GoogleIdTokenCredential.createFrom(credential.data)
            syncRepository.authProvider.signInWithGoogleIdToken(googleIdCred.idToken)
                .onSuccess { session ->
                    _authError.value = null
                    triggerBidirectionalSync(session)
                }
                .onFailure { err ->
                    _authError.value = err.localizedMessage ?: "فشل التحقق من جلسة Google عبر Firebase."
                }
        } else {
            _authError.value = "نوع بيانات الاعتماد المستلم غير مدعوم لتسجيل الدخول."
        }
    }

    fun syncNow() {
        val current = (authState.value as? AuthUiState.SignedIn)?.session
            ?: syncRepository.authProvider.currentSession()
        if (current == null) {
            _syncStatus.value = CloudSyncStatus.Error("يرجى تسجيل الدخول بحساب Google أولاً لبدء المزامنة.")
            return
        }
        triggerBidirectionalSync(current)
    }

    private fun triggerBidirectionalSync(session: AuthUserSession) {
        if (activeSyncJob?.isActive == true) return
        activeSyncJob = viewModelScope.launch {
            _syncStatus.value = CloudSyncStatus.Syncing
            val result = syncRepository.syncBidirectional(
                uid = session.uid,
                displayName = session.displayName,
                email = session.email
            )
            _syncStatus.value = result.fold(
                onSuccess = { CloudSyncStatus.Success(it) },
                onFailure = { err -> CloudSyncStatus.Error(err.localizedMessage ?: "تعذر إتمام المزامنة السحابية") }
            )
        }
    }

    fun signOut() {
        activeSyncJob?.cancel()
        activeSyncJob = null
        viewModelScope.launch {
            _syncStatus.value = CloudSyncStatus.Idle
            _authError.value = null
            syncRepository.signOutCompletely()
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }
}

class CloudSyncViewModelFactory(
    private val syncRepository: CloudSyncRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CloudSyncViewModel::class.java)) {
            return CloudSyncViewModel(syncRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
