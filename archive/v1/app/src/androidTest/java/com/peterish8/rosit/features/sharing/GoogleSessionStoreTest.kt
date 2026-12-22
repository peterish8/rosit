package com.peterish8.rosit.features.sharing

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class GoogleSessionStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun encryptsSessionAndScopesLocalIdentityToGoogleSubject() {
        val store = GoogleSessionStore(context)
        val payload = Base64.encodeToString(JSONObject()
            .put("sub", "google-subject-test")
            .put("email", "test@example.invalid")
            .put("exp", System.currentTimeMillis() / 1000 + 3600)
            .toString().toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val token = "header.$payload.signature"
        try {
            store.save(token, expectedUid = null)
            assertEquals("google-subject-test", store.user()?.uid)
            assertEquals("test@example.invalid", store.user()?.email)
            assertEquals(token, store.validToken("google-subject-test"))
            assertEquals("account_changed", assertThrows(SharedRequestException::class.java) {
                store.validToken("different-google-subject")
            }.reason)
            assertEquals("account_changed", assertThrows(SharedRequestException::class.java) {
                store.save(token, expectedUid = "different-google-subject")
            }.reason)
            assertEquals(token, store.validToken("google-subject-test"))
        } finally {
            store.clear()
        }
        assertNull(store.user())
    }

    @Test fun nearExpiryGoogleIdTokenKeepsAccountIdentityButCannotAuthorizeRequests() {
        val store = GoogleSessionStore(context)
        val payload = Base64.encodeToString(JSONObject()
            .put("sub", "google-subject-expired")
            .put("exp", System.currentTimeMillis() / 1000 + 30)
            .toString().toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        try {
            store.save("header.$payload.signature", expectedUid = null)
            assertEquals("google-subject-expired", store.user()?.uid)
            assertNull(store.validToken("google-subject-expired"))
        } finally {
            store.clear()
        }
    }
}
