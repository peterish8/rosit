package com.peterish8.rosit.v2

import android.content.Context
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.features.sharing.SharedAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Permission only lasts for this explicit request. Recovery jobs stay local. */
internal class CloudLetter(private val context:Context, private val requestId:String):LetterWriter {
    override suspend fun write(said:String,voice:Int):Letter? = withContext(Dispatchers.IO) {
        if(BuildConfig.DEBUG || said.isBlank() || said.length>3000) return@withContext null
        val account=SharedAccount(context)
        val uid=account.currentUser?.uid ?: return@withContext null
        val token=account.idToken(uid)
        val payload=JSONObject().put("requestId",requestId).put("words",said).put("voice",voice).toString().toByteArray()
        val connection=URL("https://rosit-letters.fitsync-ojt.workers.dev/letter").openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects=false
            connection.connectTimeout=4000
            connection.readTimeout=16000
            connection.requestMethod="POST"
            connection.setRequestProperty("Authorization","Bearer $token")
            connection.setRequestProperty("Content-Type","application/json")
            connection.doOutput=true
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }
            if(connection.responseCode!=200) return@withContext null
            parseLetter(JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getString("text"),said)
        } finally { connection.disconnect() }
    }
}
