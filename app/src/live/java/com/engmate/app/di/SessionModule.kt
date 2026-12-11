package com.engmate.app.di

import android.content.Context
import com.engmate.app.feature.auth.domain.*
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (!continuation.isActive) return@addOnCompleteListener
        if (task.isSuccessful) continuation.resume(task.result)
        else continuation.resumeWithException(task.exception ?: IllegalStateException("Thao tác xác thực thất bại."))
    }
}

/** Words Firebase's errors the way SRS UC02 asks (4a wrong password, 4b no Internet). */
internal fun authFailure(e: Exception): Exception = when (e) {
    is AuthFailure, is IllegalStateException -> e
    is FirebaseNetworkException -> AuthFailure(AuthFailure.NO_INTERNET, e)
    is FirebaseAuthUserCollisionException -> AuthFailure(AuthFailure.EMAIL_IN_USE, e)
    // Recent Firebase projects report an unknown email as invalid credentials too, so both read the same.
    is FirebaseAuthInvalidUserException, is FirebaseAuthInvalidCredentialsException -> AuthFailure(AuthFailure.WRONG_CREDENTIALS, e)
    is FirebaseTooManyRequestsException -> AuthFailure(AuthFailure.TOO_MANY, e)
    else -> AuthFailure(AuthFailure.UNKNOWN, e)
}

private suspend fun <T> mapped(block: suspend () -> T): T =
    try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { throw authFailure(e) }

class FirebaseUserSession(context: Context) : UserSession, AuthService {
    override val isDemo = false
    private val state = MutableStateFlow<SessionUser?>(null)
    override val user = state.asStateFlow()
    private val auth: FirebaseAuth? = if (FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null) FirebaseAuth.getInstance() else null
    private fun firebase() = auth ?: throw IllegalStateException("Chưa cấu hình Firebase cho ứng dụng.")
    init {
        auth?.addAuthStateListener { current ->
            val signedIn = current.currentUser?.takeIf { it.isEmailVerified }
            if (signedIn == null) { state.value = null; return@addAuthStateListener }
            // Keep a known admin flag for the same account while the token is read again.
            val known = state.value?.takeIf { it.uid == signedIn.uid }?.isAdmin ?: false
            state.value = signedIn.toSessionUser(known)
            // A fresh token on every start, so an admin role granted since the last sign-in shows after a restart.
            readAdmin(signedIn, refresh = true)
        }
    }

    private fun FirebaseUser.toSessionUser(isAdmin: Boolean) = SessionUser(uid, email.orEmpty(), displayName.orEmpty(), isAdmin)

    /** Reads the `admin` custom claim; [refresh] fetches a new token so a claim granted since the last sign-in shows up. */
    private fun readAdmin(user: FirebaseUser, refresh: Boolean) {
        fun apply(token: com.google.firebase.auth.GetTokenResult) {
            val admin = token.claims["admin"] == true
            state.update { current -> if (current?.uid == user.uid && current.isAdmin != admin) current.copy(isAdmin = admin) else current }
        }
        // Offline the refresh fails; the cached token still carries the role the admin had last time.
        user.getIdToken(refresh).addOnSuccessListener(::apply)
            .addOnFailureListener { if (refresh) user.getIdToken(false).addOnSuccessListener(::apply) }
    }
    override suspend fun signIn(email: String, password: String): Unit = mapped {
        val firebase = firebase()
        val user = firebase.signInWithEmailAndPassword(email, password).awaitResult().user ?: error("Không tìm thấy tài khoản.")
        user.reload().awaitResult()
        if (!user.isEmailVerified) {
            val sent = try { user.sendEmailVerification().awaitResult(); true } catch (_: Exception) { false }
            firebase.signOut()
            throw IllegalStateException(if (sent) "Email chưa được xác minh. Đã gửi lại email xác minh; hãy kiểm tra hộp thư." else "Email chưa được xác minh. Không gửi lại được email, vui lòng thử sau.")
        }
        state.value = user.toSessionUser(false)
        readAdmin(user, refresh = true)
    }
    override suspend fun signInWithGoogle(idToken: String): Unit = mapped {
        val user = firebase().signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).awaitResult().user
            ?: error("Không tìm thấy tài khoản.")
        // Google has already verified the address, so the account is usable at once.
        state.value = user.toSessionUser(false)
        readAdmin(user, refresh = true)
    }
    override suspend fun register(name: String, email: String, password: String): Unit = mapped {
        val firebase = firebase()
        val user = firebase.createUserWithEmailAndPassword(email, password).awaitResult().user ?: error("Không tạo được tài khoản.")
        try {
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).awaitResult()
            user.sendEmailVerification().awaitResult()
        } catch (e: Exception) {
            throw IllegalStateException("Tài khoản đã tạo nhưng chưa gửi được email xác minh. Hãy đăng nhập lại để nhận hướng dẫn.", e)
        } finally { firebase.signOut() }
    }
    override suspend fun resetPassword(email: String): Unit = mapped {
        try { firebase().sendPasswordResetEmail(email).awaitResult(); Unit }
        // Saying "no such account" would tell strangers which emails are registered; the screen already words it neutrally.
        catch (_: FirebaseAuthInvalidUserException) { Unit }
    }
    override fun signOut() { auth?.signOut(); state.value = null }
}
@Module @InstallIn(SingletonComponent::class)
object SessionModule {
    @Provides @Singleton fun firebaseSession(@ApplicationContext context: Context) = FirebaseUserSession(context)
    @Provides fun session(session: FirebaseUserSession): UserSession = session
    @Provides fun auth(session: FirebaseUserSession): AuthService = session
}
