package com.peterish8.rosit.features.sharing

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.peterish8.rosit.BuildConfig

/** Google OIDC session used directly by Convex. */
class SharedAccount(context: Context) {
    private val appContext = context.applicationContext
    private val store = GoogleSessionStore(appContext)

    val currentUser: SharedGoogleUser? get() = store.user()

    suspend fun signIn(activity: Context, expectedUid: String? = null) {
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
        check(clientId.endsWith(".apps.googleusercontent.com")) { "Google sign-in is not configured for this build." }
        val option = GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (cancelled: GetCredentialCancellationException) {
            throw cancelled
        } catch (failure: GetCredentialException) {
            throw SharedRequestException("google_sign_in")
        }
        require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unsupported sign-in credential"
        }
        store.save(GoogleIdTokenCredential.createFrom(credential.data).idToken, expectedUid)
    }

    fun idToken(expectedUid: String): String = store.validToken(expectedUid)
        ?: throw SharedRequestException("authentication")

    fun clearSession() = store.clear()

    suspend fun signOut(context: Context) {
        store.clear()
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
}
