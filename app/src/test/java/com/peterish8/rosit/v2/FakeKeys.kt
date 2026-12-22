package com.peterish8.rosit.v2

import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/** A computer has no Android key store, so PIN tests keep their one key in memory. The PIN rules themselves are the real ones. */
object FakeKeys : Provider("AndroidKeyStore", 1.0, "In-memory keys for tests") {
    private fun readResolve(): Any = FakeKeys
    @JvmField var key: Key? = null
    init { put("KeyStore.AndroidKeyStore", Store::class.java.name); put("KeyGenerator.HmacSHA256", Maker::class.java.name) }
    fun install() { if (Security.getProvider(name) == null) Security.addProvider(this) }

    class Maker : KeyGeneratorSpi() {
        override fun engineInit(random: SecureRandom?) = Unit
        override fun engineInit(spec: AlgorithmParameterSpec?, random: SecureRandom?) = Unit
        override fun engineInit(size: Int, random: SecureRandom?) = Unit
        override fun engineGenerateKey(): SecretKey = SecretKeySpec(ByteArray(32).also(SecureRandom()::nextBytes), "HmacSHA256").also { key = it }
    }
    class Store : KeyStoreSpi() {
        override fun engineGetKey(alias: String?, password: CharArray?) = key
        override fun engineContainsAlias(alias: String?) = key != null
        override fun engineIsKeyEntry(alias: String?) = key != null
        override fun engineSize() = if (key == null) 0 else 1
        override fun engineLoad(from: InputStream?, password: CharArray?) = Unit
        override fun engineStore(to: OutputStream?, password: CharArray?) = Unit
        override fun engineDeleteEntry(alias: String?) { key = null }
        override fun engineAliases() = Collections.emptyEnumeration<String>()
        override fun engineGetCertificateChain(alias: String?): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String?): Certificate? = null
        override fun engineGetCertificateAlias(cert: Certificate?): String? = null
        override fun engineGetCreationDate(alias: String?): Date? = null
        override fun engineIsCertificateEntry(alias: String?) = false
        override fun engineSetKeyEntry(alias: String?, key: Key?, password: CharArray?, chain: Array<out Certificate>?) = throw UnsupportedOperationException()
        override fun engineSetKeyEntry(alias: String?, key: ByteArray?, chain: Array<out Certificate>?) = throw UnsupportedOperationException()
        override fun engineSetCertificateEntry(alias: String?, cert: Certificate?) = throw UnsupportedOperationException()
    }
}
