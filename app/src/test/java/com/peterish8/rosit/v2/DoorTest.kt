package com.peterish8.rosit.v2

import com.peterish8.rosit.features.sharing.DoorAnswer
import com.peterish8.rosit.features.sharing.SharedService
import com.peterish8.rosit.features.sharing.SharedTransport
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DoorTest {
    private fun answer(state: String, seconds: Int = 0) = runBlocking {
        SharedService(object : SharedTransport {
            override suspend fun query(path: String, args: JSONObject): Any = error("The door asks nothing else")
            override suspend fun mutation(path: String, args: JSONObject): Any { assertEquals("door:open", path); assertEquals("made up", args.getString("password")); return JSONObject().put("state", state).put("seconds", seconds) }
            override suspend fun download(mediaId: String): ByteArray = error("The door fetches nothing")
        }).open("made up")
    }
    @Test fun onlyOpenOpens() {
        assertEquals(DoorAnswer.Open, answer("open"))
        assertEquals(DoorAnswer.Wrong, answer("wrong"))
        assertEquals(DoorAnswer.Unset, answer("unset"))
        assertEquals(DoorAnswer.Wait(30), answer("wait", 30))
        assertEquals(true, runCatching { answer("something new") }.isFailure)
    }
}
