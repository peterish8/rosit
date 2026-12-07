package com.peterish8.rosit.features.sharing

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedBackendTest {
    @Test fun mapsServiceFailuresToActionableSafeMessages() {
        assertTrue(sharedErrorMessage("quota").contains("midnight UTC"))
        assertTrue(sharedErrorMessage("authentication").contains("Sign in again"))
        assertTrue(sharedErrorMessage("network").contains("internet connection"))
        assertTrue(sharedErrorMessage("storage").contains("local copy is safe"))
        assertTrue(sharedErrorMessage("not_found").contains("Refresh the bucket"))
    }

    @Test fun mapsWorkerErrorCodesWithoutShowingRawServerDetails() {
        assertTrue(sharedErrorMessage(sharedHttpErrorReason("completion_pending", 503)).contains("retry shortly"))
        assertTrue(sharedErrorMessage(sharedHttpErrorReason("media_not_found", 404)).contains("Refresh the bucket"))
        assertTrue(sharedErrorMessage(sharedHttpErrorReason("upload_conflict", 409)).contains("Refresh the bucket"))
        assertTrue(sharedErrorMessage(sharedHttpErrorReason("authorization_unavailable", 503)).contains("couldn’t complete"))
        assertTrue(sharedHttpErrorReason("unknown_internal_value", 500) == "storage")
    }

    @Test fun rejectsInsecureAndCredentialBearingOrigins() {
        assertThrows(IllegalArgumentException::class.java) { SharedBackend("http://example.com", "https://example.com") { "token" } }
        assertThrows(IllegalArgumentException::class.java) { SharedBackend("https://user@example.com", "https://example.com") { "token" } }
    }

    @Test fun rejectsEmptyUploadBeforeRequestingCredentials() = runBlocking {
        val client = SharedBackend("https://example.com", "https://example.com") { error("Token should not be requested") }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { client.upload("bucket", "image/jpeg", byteArrayOf(), "operation_12345678") }
        }
        Unit
    }

    @Test fun rejectsInvalidMediaIdsBeforeRequestingCredentials() = runBlocking {
        val client = SharedBackend("https://example.com", "https://example.com") { error("Token should not be requested") }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { client.download("../private") }
        }
        Unit
    }
}
