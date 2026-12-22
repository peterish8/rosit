package com.peterish8.rosit.features.sharing

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores the short-lived Google ID token encrypted with an Android Keystore key. */
internal class GoogleSessionStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(token: String, expectedUid: String?) {
        val claims = claims(token)
        if (expectedUid != null && claims.optString("sub") != expectedUid) {
            throw SharedRequestException("account_changed")
        }
        require(claims.optString("sub").isNotBlank() && claims.optLong("exp") > System.currentTimeMillis() / 1000) {
            "Google returned an invalid or expired ID token. Try signing in again."
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ciphertext = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val payload = cipher.iv + ciphertext
        check(prefs.edit().putString(TOKEN, Base64.encodeToString(payload, Base64.NO_WRAP)).commit()) {
            "Could not securely save the Google session."
        }
    }

    fun validToken(expectedUid: String): String? = token()?.takeIf { token ->
        val claims = claims(token)
        if (claims.optString("sub") != expectedUid) throw SharedRequestException("account_changed")
        claims.optLong("exp") > System.currentTimeMillis() / 1000 + TOKEN_REFRESH_MARGIN_SECONDS
    }

    fun user(): SharedGoogleUser? = try {
        val token = token() ?: return null
        val claims = claims(token)
        claims.optString("sub").takeIf(String::isNotBlank)?.let { SharedGoogleUser(it, claims.optString("email").ifBlank { null }) }
    } catch (_: Exception) { null }

    fun clear() {
        prefs.edit().remove(TOKEN).commit()
    }

    private fun token(): String? = try {
        val encoded = prefs.getString(TOKEN, null) ?: return null
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        require(payload.size > GCM_IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(GCM_TAG_BITS, payload.copyOfRange(0, GCM_IV_BYTES)))
        String(cipher.doFinal(payload.copyOfRange(GCM_IV_BYTES, payload.size)), Charsets.UTF_8)
    } catch (_: Exception) { null }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }

    private fun claims(token: String): JSONObject {
        val parts = token.split('.')
        require(parts.size == 3) { "Malformed Google ID token" }
        val json = String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        return JSONObject(json)
    }

    private companion object {
        const val PREFS = "shared_google_session"
        const val TOKEN = "encrypted_id_token"
        const val KEY_ALIAS = "rosit.shared.google.oidc.v1"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val TOKEN_REFRESH_MARGIN_SECONDS = 60L
    }
}

data class SharedGoogleUser(val uid: String, val email: String?)
