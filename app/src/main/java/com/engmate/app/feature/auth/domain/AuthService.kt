package com.engmate.app.feature.auth.domain

interface AuthService {
    suspend fun signIn(email: String, password: String)
    suspend fun register(name: String, email: String, password: String)
    suspend fun resetPassword(email: String)
    /** Signs in with the ID token Credential Manager returned for a Google account (UC02 alternative flow 2a). */
    suspend fun signInWithGoogle(idToken: String)
    fun signOut()
}
