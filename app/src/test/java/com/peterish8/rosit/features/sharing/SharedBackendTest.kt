package com.peterish8.rosit.features.sharing

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Test

class SharedBackendTest {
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
