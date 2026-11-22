package com.example.data.remote

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class AuthUserSession(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String?
)

interface AuthSessionProvider {
    val authStateFlow: Flow<AuthUserSession?>
    fun currentSession(): AuthUserSession?
    suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthUserSession>
    suspend fun signOutFirebase()
}

class FirebaseAuthSessionProvider(
    private val context: Context
) : AuthSessionProvider {

    private fun getAuthOrNull(): FirebaseAuth? = try {
        Firebase.auth
    } catch (e: Exception) {
        Log.w("FirebaseAuthProvider", "FirebaseAuth not initialized in this environment", e)
        null
    }

    override fun currentSession(): AuthUserSession? {
        val user = getAuthOrNull()?.currentUser ?: return null
        return AuthUserSession(
            uid = user.uid,
            displayName = user.displayName ?: "",
            email = user.email ?: "",
            photoUrl = user.photoUrl?.toString()
        )
    }

    override val authStateFlow: Flow<AuthUserSession?> = callbackFlow {
        val auth = getAuthOrNull()
        if (auth == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            trySend(
                user?.let {
                    AuthUserSession(
                        uid = it.uid,
                        displayName = it.displayName ?: "",
                        email = it.email ?: "",
                        photoUrl = it.photoUrl?.toString()
                    )
                }
            )
        }
        auth.addAuthStateListener(listener)
        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthUserSession> = runCatching {
        val auth = Firebase.auth
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = auth.signInWithCredential(credential).await()
        val user = result.user ?: throw IllegalStateException("تعذر استرجاع بيانات حساب Google بعد تسجيل الدخول.")
        AuthUserSession(
            uid = user.uid,
            displayName = user.displayName ?: "",
            email = user.email ?: "",
            photoUrl = user.photoUrl?.toString()
        )
    }

    override suspend fun signOutFirebase() {
        getAuthOrNull()?.signOut()
    }
}
