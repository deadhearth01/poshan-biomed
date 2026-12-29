package com.teamposhan.biomed.data.remote

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.teamposhan.biomed.login.OfflineCode
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** What makes this phone itself: made on the first day, without internet, and kept in it. */
interface PhoneKeys {
    val deviceId: String

    /** DER, in base64. */
    val publicKey: String

    /** The key of the six-digit codes. */
    val codeKey: ByteArray

    fun sign(message: String): String
}

internal fun ByteArray.base64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

/**
 * The private key is made inside the phone's Keystore and cannot leave it. The key of the codes
 * lies in the settings, wrapped with another Keystore key. Copied to a different phone, neither
 * works there, and that phone makes its own.
 */
class KeystorePhoneKeys(private val memory: SharedPreferences) : PhoneKeys {
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    init {
        val whole = memory.contains(ID) && store.containsAlias(SIGNER) && store.containsAlias(WRAPPER) && runCatching { open() }.isSuccess
        if (!whole) make()
    }

    private fun make() {
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
            initialize(KeyGenParameterSpec.Builder(SIGNER, KeyProperties.PURPOSE_SIGN).setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).build())
        }.generateKeyPair()
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(WRAPPER, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build(),
            )
        }.generateKey()
        val key = ByteArray(OfflineCode.KEY_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(AES).apply { init(Cipher.ENCRYPT_MODE, store.getKey(WRAPPER, null) as SecretKey) }
        val wrapped = cipher.doFinal(key)
        memory.edit().putString(ID, UUID.randomUUID().toString()).putString(KEY, wrapped.base64()).putString(IV, cipher.iv.base64()).apply()
    }

    private fun open(): ByteArray {
        val iv = Base64.decode(memory.getString(IV, null)!!, Base64.NO_WRAP)
        return Cipher.getInstance(AES).apply { init(Cipher.DECRYPT_MODE, store.getKey(WRAPPER, null) as SecretKey, GCMParameterSpec(128, iv)) }
            .doFinal(Base64.decode(memory.getString(KEY, null)!!, Base64.NO_WRAP))
    }

    override val deviceId: String get() = memory.getString(ID, null)!!
    override val publicKey: String get() = store.getCertificate(SIGNER).publicKey.encoded.base64()
    override val codeKey: ByteArray by lazy { open() }
    override fun sign(message: String): String =
        Signature.getInstance("SHA256withECDSA").apply { initSign(store.getKey(SIGNER, null) as PrivateKey); update(message.toByteArray()) }.sign().base64()

    private companion object {
        const val SIGNER = "poshan-phone"
        const val WRAPPER = "poshan-wrap"
        const val AES = "AES/GCM/NoPadding"
        const val ID = "device"
        const val KEY = "code-key"
        const val IV = "code-iv"
    }
}
