package com.peterish8.rosit.features.sharing

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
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
        } catch (_: GetCredentialCancellationException) {
            throw SharedRequestException("google_cancelled")
        } catch (_: GetCredentialProviderConfigurationException) {
            throw SharedRequestException("google_provider")
        } catch (_: NoCredentialException) {
            throw SharedRequestException("google_no_credential")
        } catch (failure: GetCredentialException) {
            throw SharedRequestException("google_sign_in")
        }
        require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unsupported sign-in credential"
        }
        try {
            store.save(GoogleIdTokenCredential.createFrom(credential.data).idToken, expectedUid)
            if (store.user() == null) throw SharedRequestException("google_session")
        } catch (failure: SharedRequestException) {
            throw failure
        } catch (_: Exception) {
            throw SharedRequestException("google_session")
        }
    }

    fun idToken(expectedUid: String): String = store.validToken(expectedUid)
        ?: throw SharedRequestException("authentication")

    fun clearSession() = store.clear()

    suspend fun signOut(context: Context) {
        store.clear()
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
}
