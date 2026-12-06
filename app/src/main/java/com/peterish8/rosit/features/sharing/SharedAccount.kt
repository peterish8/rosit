package com.peterish8.rosit.features.sharing

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await

/** Authentication is requested only when the user enters a sharing flow. */
class SharedAccount(private val auth: FirebaseAuth = FirebaseAuth.getInstance()) {
    val currentUser get() = auth.currentUser

    suspend fun signIn(activity: Context) {
        val resource = activity.resources.getIdentifier("default_web_client_id", "string", activity.packageName)
        check(resource != 0) { "Google sign-in is not configured for this build." }
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(activity.getString(resource))
            .setFilterByAuthorizedAccounts(false)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activity).getCredential(activity, request).credential
        require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unsupported sign-in credential"
        }
        val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
    }

    suspend fun idToken(): String {
        val user = checkNotNull(auth.currentUser) { "Sign in required" }
        return checkNotNull(user.getIdToken(false).await().token) { "Unable to obtain an identity token" }
    }

    suspend fun signOut(context: Context) {
        auth.signOut()
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
}
