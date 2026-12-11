package com.engmate.app.feature.auth.presentation

import android.annotation.SuppressLint
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.engmate.app.feature.auth.domain.AuthFailure
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * Opens the Google account picker and returns the account's ID token for Firebase.
 *
 * The web client ID is generated from google-services.json only once the Google provider is enabled in the Firebase
 * project; until then this fails with [AuthFailure.GOOGLE_NOT_CONFIGURED] instead of breaking the build.
 */
@SuppressLint("DiscouragedApi")
suspend fun requestGoogleIdToken(activityContext: Context): String {
    val res = activityContext.resources.getIdentifier("default_web_client_id", "string", activityContext.packageName)
    if (res == 0) throw AuthFailure(AuthFailure.GOOGLE_NOT_CONFIGURED)
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(activityContext.getString(res)).build())
        .build()
    val credential = try {
        CredentialManager.create(activityContext).getCredential(activityContext, request).credential
    } catch (e: GetCredentialCancellationException) {
        throw AuthFailure(AuthFailure.GOOGLE_CANCELLED, e)
    } catch (e: NoCredentialException) {
        throw AuthFailure("Chưa có tài khoản Google nào trên máy.", e)
    } catch (e: GetCredentialException) {
        throw AuthFailure(AuthFailure.UNKNOWN, e)
    }
    if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        return try { GoogleIdTokenCredential.createFrom(credential.data).idToken } catch (e: Exception) { throw AuthFailure(AuthFailure.UNKNOWN, e) }
    throw AuthFailure(AuthFailure.UNKNOWN)
}
