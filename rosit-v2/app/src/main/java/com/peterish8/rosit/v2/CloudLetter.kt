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
        val payload=JSONObject().put("requestId",requestId).put("words",said).put("voice",voice).apply { if(V2Store.now(context).helpers) put("allowGroq",true).put("allowRouter",true) }.toString().toByteArray()
        post(context,"letter","application/json",payload,42000)?.optString("text")?.let { parseLetter(it,said) }
    }
}

internal sealed interface Heard { data class Words(val text:String):Heard; data object Silence:Heard; data object Failed:Heard }

/** Up to two minutes, only when the owner asks for this one recording. */
internal suspend fun transcribeRecording(context: Context, file: java.io.File): Heard = withContext(Dispatchers.IO) {
    if(BuildConfig.DEBUG || file.length() !in 46L..LONGEST_ONLINE) return@withContext Heard.Failed
    val reply=try { post(context,"transcribe","audio/wav",file.readBytes(),55000) } catch(e:kotlinx.coroutines.CancellationException) { throw e } catch(_:Exception) { null } ?: return@withContext Heard.Failed
    val words=reply.optString("text").trim()
    when { words.isNotEmpty() && words.length<=6000 -> Heard.Words(words); reply.optBoolean("silent") -> Heard.Silence; else -> Heard.Failed }
}
internal const val LONGEST_ONLINE=3840044L

private suspend fun post(context:Context,path:String,type:String,payload:ByteArray,timeout:Int): JSONObject? {
        val account=SharedAccount(context)
        val uid=account.currentUser?.uid ?: return null
        val token=account.idToken(uid)
        val connection=URL("https://rosit-letters.fitsync-ojt.workers.dev/$path").openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects=false
            connection.connectTimeout=4000
            connection.readTimeout=timeout
            connection.requestMethod="POST"
            connection.setRequestProperty("Authorization","Bearer $token")
            connection.setRequestProperty("Content-Type",type)
            connection.doOutput=true
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }
            if(connection.responseCode!=200 || account.currentUser?.uid!=uid) return null
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
}
