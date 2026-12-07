package com.peterish8.rosit.features.sharing

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedServiceTest {
    private class Fake : SharedTransport {
        var path = ""
        var args = JSONObject()
        var result: Any = "ok"
        override suspend fun query(path: String, args: JSONObject): Any { this.path = path; this.args = args; return result }
        override suspend fun mutation(path: String, args: JSONObject): Any { this.path = path; this.args = args; return result }
        override suspend fun download(mediaId: String) = byteArrayOf()
    }

    @Test fun parsesBucketPagesAndPreservesContinuation() = runBlocking {
        val fake = Fake().apply { result = JSONObject("""{"page":[{"role":"owner","bucket":{"_id":"bucket1","name":"Family"}}],"isDone":false,"continueCursor":"cursor1"}""") }
        val service = SharedService(fake)
        val first = service.buckets()
        assertEquals(listOf(SharedBucket("bucket1", "Family", "owner")), first.items)
        assertEquals("cursor1", first.nextCursor)
        assertTrue(fake.args.getJSONObject("paginationOpts").isNull("cursor"))
        fake.result = JSONObject("""{"page":[],"isDone":true,"continueCursor":""}""")
        assertNull(service.buckets(first.nextCursor).nextCursor)
        assertEquals("cursor1", fake.args.getJSONObject("paginationOpts").getString("cursor"))
    }

    @Test fun invitationCodeIsRandomAndOnlyItsHashIsSent() = runBlocking {
        val fake = Fake()
        val service = SharedService(fake)
        val tokens = (1..50).map { SharedService.newInviteToken() }
        assertEquals(tokens.size, tokens.toSet().size)
        assertTrue(tokens.all { it.matches(Regex("[a-f0-9]{64}")) })
        service.createInvite("bucket", tokens.first())
        assertEquals("invitations:create", fake.path)
        assertTrue(fake.args.getString("tokenHash").matches(Regex("[a-f0-9]{64}")))
        assertTrue(!fake.args.toString().contains(tokens.first()))
    }
}
