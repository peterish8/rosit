package com.peterish8.rosit.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal fun validRositPin(pin: String): Boolean = pin.length in 4..6 && pin.all { it in '0'..'9' }

internal sealed interface PinResult {
    data object Approved : PinResult
    data object Incorrect : PinResult
    data object Unavailable : PinResult
    data class Wait(val seconds: Long) : PinResult
}

internal class RositPinStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("rosit_local_pin", Context.MODE_PRIVATE)

    fun isConfigured(): Boolean = prefs.contains(VERIFIER)

    suspend fun create(pin: String): PinResult = access {
        if (!validRositPin(pin) || isConfigured()) return@access PinResult.Unavailable
        writePin(pin, key(create = true))
    }

    suspend fun verify(pin: String): PinResult = access { verifyPin(pin) }

    suspend fun change(current: String, replacement: String): PinResult = access {
        if (!validRositPin(replacement)) return@access PinResult.Unavailable
        val result = verifyPin(current)
        if (result != PinResult.Approved) return@access result
        writePin(replacement, key(create = false))
    }

    private suspend fun access(block: () -> PinResult): PinResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching(block).getOrDefault(PinResult.Unavailable)
        }
    }

    private fun verifyPin(pin: String): PinResult {
        if (!validRositPin(pin)) return PinResult.Incorrect
        val encoded = prefs.getString(VERIFIER, null) ?: return PinResult.Unavailable
        val stored = Base64.decode(encoded, Base64.NO_WRAP)
        if (stored.size != SALT_BYTES + MAC_BYTES) return PinResult.Unavailable

        val now = SystemClock.elapsedRealtime()
        val wall = System.currentTimeMillis()
        val boot = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1)
        val sameBoot = boot >= 0 && prefs.getInt(BOOT, -1) == boot
        val remaining = if (sameBoot) prefs.getLong(ELAPSED_END, 0) - now else prefs.getLong(WALL_END, 0) - wall
        if (remaining > 0) return PinResult.Wait((remaining.coerceAtMost(MAX_DELAY_MS) + 999) / 1_000)

        val failures = (prefs.getInt(FAILURES, 0) + 1).coerceAtMost(10)
        val delay = cooldownMillis(failures)
        // Book the attempt before checking so interrupting the process cannot skip the limit.
        if (!prefs.edit().putInt(FAILURES, failures).putInt(BOOT, boot)
                .putLong(ELAPSED_END, now + delay).putLong(WALL_END, wall + delay).commit()
        ) return PinResult.Unavailable

        val expected = stored.copyOfRange(SALT_BYTES, stored.size)
        val actual = digest(key(create = false), stored.copyOfRange(0, SALT_BYTES), pin)
        if (!MessageDigest.isEqual(expected, actual)) return PinResult.Incorrect
        return if (clearAttempts(prefs.edit()).commit()) PinResult.Approved else PinResult.Unavailable
    }

    private fun writePin(pin: String, secret: SecretKey): PinResult {
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val verifier = Base64.encodeToString(salt + digest(secret, salt, pin), Base64.NO_WRAP)
        val edit = clearAttempts(prefs.edit()).putString(VERIFIER, verifier)
        return if (edit.commit()) PinResult.Approved else PinResult.Unavailable
    }

    private fun clearAttempts(edit: android.content.SharedPreferences.Editor) =
        edit.remove(FAILURES).remove(BOOT).remove(ELAPSED_END).remove(WALL_END)

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                .setDigests(KeyProperties.DIGEST_SHA256).build())
            generateKey()
        }
    }

    private fun digest(secret: SecretKey, salt: ByteArray, pin: String): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(secret)
            update(salt)
            doFinal(pin.toByteArray(Charsets.US_ASCII))
        }

    private companion object {
        val mutex = Mutex()
        const val KEY_ALIAS = "rosit.local.pin.v1"
        const val SALT_BYTES = 16
        const val MAC_BYTES = 32
        const val VERIFIER = "verifier"
        const val FAILURES = "failures"
        const val BOOT = "boot"
        const val ELAPSED_END = "elapsed_end"
        const val WALL_END = "wall_end"
    }
}

private const val MAX_DELAY_MS = 15 * 60_000L

internal fun cooldownMillis(attempts: Int): Long =
    if (attempts < 5) 0L else (30_000L shl (attempts - 5).coerceAtMost(5)).coerceAtMost(MAX_DELAY_MS)
