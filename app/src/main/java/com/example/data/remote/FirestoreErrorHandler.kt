package com.example.data.remote

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

enum class OperationType {
    CREATE, UPDATE, DELETE, LIST, GET, WRITE
}

data class AuthProviderSummary(
    val providerId: String,
    val displayName: String?,
    val email: String?,
    val photoUrl: String?
)

data class AuthSnapshotInfo(
    val userId: String?,
    val email: String?,
    val emailVerified: Boolean?,
    val isAnonymous: Boolean?,
    val tenantId: String?,
    val providerInfo: List<AuthProviderSummary>
)

data class FirestoreErrorInfo(
    val error: String,
    val operationType: OperationType,
    val path: String?,
    val authInfo: AuthSnapshotInfo
) {
    fun toJsonString(): String {
        return JSONObject().apply {
            put("error", error)
            put("operationType", operationType.name.lowercase())
            put("path", path ?: JSONObject.NULL)
            put("authInfo", JSONObject().apply {
                put("userId", authInfo.userId ?: JSONObject.NULL)
                put("email", authInfo.email ?: JSONObject.NULL)
                put("emailVerified", authInfo.emailVerified ?: JSONObject.NULL)
                put("isAnonymous", authInfo.isAnonymous ?: JSONObject.NULL)
                put("tenantId", authInfo.tenantId ?: JSONObject.NULL)
            })
        }.toString()
    }
}

object FirestoreErrorHandler {
    private const val TAG = "FirestoreSyncError"

    fun handleFirestoreError(
        exception: Throwable,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth? = null
    ): IllegalStateException {
        if (exception is CancellationException) {
            throw exception
        }
        val currentUser = try {
            auth?.currentUser
        } catch (_: Exception) {
            null
        }
        val info = FirestoreErrorInfo(
            error = exception.message ?: exception::class.java.simpleName,
            operationType = operationType,
            path = path,
            authInfo = AuthSnapshotInfo(
                userId = currentUser?.uid,
                email = currentUser?.email,
                emailVerified = currentUser?.isEmailVerified,
                isAnonymous = currentUser?.isAnonymous,
                tenantId = currentUser?.tenantId,
                providerInfo = currentUser?.providerData?.map { p ->
                    AuthProviderSummary(
                        providerId = p.providerId,
                        displayName = p.displayName,
                        email = p.email,
                        photoUrl = p.photoUrl?.toString()
                    )
                } ?: emptyList()
            )
        )
        Log.e(TAG, "Firestore Error: ${info.toJsonString()}", exception)
        return IllegalStateException(mapFriendlyArabicMessage(exception), exception)
    }

    fun unwrapFirestoreThrowable(error: Throwable): Throwable {
        var cur: Throwable? = error
        while (cur is CancellationException && cur.cause != null) {
            cur = cur.cause
        }
        return cur ?: error
    }

    fun mapFriendlyArabicMessage(exception: Throwable): String {
        val unwrapped = unwrapFirestoreThrowable(exception)
        if (unwrapped is FirebaseFirestoreException) {
            return when (unwrapped.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "تعذر الوصول إلى البيانات السحابية بسبب صلاحيات الحساب. يرجى تسجيل الدخول بحسابك والمحاولة مرة أخرى."
                FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    "انتهت جلسة تسجيل الدخول. يرجى تسجيل الدخول بحساب Google لإكمال المزامنة."
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "السحابة غير متاحة حالياً أو الاتصال بطيء. يمكنك متابعة العمل محلياً وستُحفظ بياناتك للمزامنة لاحقاً."
                FirebaseFirestoreException.Code.NOT_FOUND ->
                    "قاعدة البيانات السحابية أو المستند المطلوب غير متاح."
                else ->
                    "حدث خطأ في المزامنة السحابية: ${unwrapped.localizedMessage ?: unwrapped.code.name}"
            }
        }
        return unwrapped.localizedMessage ?: "حدث خطأ غير متوقع أثناء المزامنة السحابية"
    }
}
