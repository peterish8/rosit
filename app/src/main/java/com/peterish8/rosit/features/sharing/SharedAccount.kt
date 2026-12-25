package com.peterish8.rosit.features.sharing

import com.peterish8.rosit.v2.V2Store
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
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

    suspend fun signIn(activity: Context, expectedUid: String? = null, chooser: Boolean = false) {
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
        check(clientId.endsWith(".apps.googleusercontent.com")) { "Google sign-in is not configured for this build." }
        // Only show a second picker after an explicit tap. A cancellation may be intentional.
        val option = if (chooser) GetGoogleIdOption.Builder()
            .setServerClientId(clientId).setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false).build()
        else GetSignInWithGoogleOption.Builder(clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (_: GetCredentialCancellationException) {
            throw SharedRequestException(if (chooser) "google_picker" else "google_cancelled")
        } catch (_: GetCredentialProviderConfigurationException) {
            throw SharedRequestException("google_provider")
        } catch (_: NoCredentialException) {
            throw SharedRequestException("google_no_credential")
        } catch (failure: GetCredentialException) {
            throw SharedRequestException(if (chooser) "google_picker" else "google_sign_in")
        }
        require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unsupported sign-in credential"
        }
        try {
            store.save(GoogleIdTokenCredential.createFrom(credential.data).idToken, expectedUid)
            if (store.user() == null) throw SharedRequestException("google_session")
            ChatUpdates.changed()
        } catch (failure: SharedRequestException) {
            throw failure
        } catch (_: Exception) {
            throw SharedRequestException("google_session")
        }
    }

    /** The Google token lasts about an hour. A stored account alone does not mean anything online will work. */
    val signedIn: Boolean get() = currentUser?.let { runCatching { idToken(it.uid) }.isSuccess } == true

    /** Gets a fresh token for the same account. Call only after a tap: Google may show its sheet. */
    suspend fun renew(activity: Context): Boolean {
        val uid = currentUser?.uid ?: return false
        if (signedIn) return true
        val option = GetGoogleIdOption.Builder().setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setFilterByAuthorizedAccounts(true).setAutoSelectEnabled(true).build()
        return try {
            val got = CredentialManager.create(activity).getCredential(activity,
                GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
            store.save(GoogleIdTokenCredential.createFrom(got.data).idToken, uid)
            ChatUpdates.changed()
            signedIn
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            try { signIn(activity, expectedUid = uid); signedIn }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { false }
        } catch (_: Exception) {
            false
        }
    }

    fun idToken(expectedUid: String): String = store.validToken(expectedUid)
        ?: throw SharedRequestException("authentication")

    suspend fun signOut(context: Context) {
        store.clear()
        MomentWidget.clear(appContext)
        V2Store.update(appContext) { it.copy(beside = false, door = "") }
        ChatUpdates.changed()
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
}
