package io.github.x4cesu.ipon.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// An encrypted file is: "IPONENC1", rounds (4 bytes), salt (16), nonce (12), then the AES-256-GCM text and tag.
private val MAGIC = "IPONENC1".encodeToByteArray()
private const val ROUNDS = 600_000
private const val MAX_ROUNDS = 5_000_000
private const val SALT_BYTES = 16
private const val NONCE_BYTES = 12
private const val TAG_BITS = 128
private const val AES = "AES/GCM/NoPadding"
private val HEADER_BYTES = MAGIC.size + Int.SIZE_BYTES + SALT_BYTES + NONCE_BYTES

fun isEncrypted(bytes: ByteArray): Boolean = bytes.size >= MAGIC.size && bytes.copyOf(MAGIC.size).contentEquals(MAGIC)

internal fun encrypt(plain: ByteArray, password: String): ByteArray {
    val salt = randomBytes(SALT_BYTES)
    val nonce = randomBytes(NONCE_BYTES)
    val header = ByteBuffer.allocate(HEADER_BYTES).put(MAGIC).putInt(ROUNDS).put(salt).put(nonce).array()
    val cipher = Cipher.getInstance(AES)
    cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, ROUNDS), GCMParameterSpec(TAG_BITS, nonce))
    cipher.updateAAD(header)
    return header + cipher.doFinal(plain)
}

internal fun decrypt(bytes: ByteArray, password: String): ByteArray {
    val wrong = "The password is wrong, or the file is damaged. Your current data was not changed."
    if (bytes.size <= HEADER_BYTES) throw BackupException(wrong)
    val header = bytes.copyOf(HEADER_BYTES)
    val reader = ByteBuffer.wrap(header, MAGIC.size, HEADER_BYTES - MAGIC.size)
    val rounds = reader.getInt()
    // A changed file could otherwise ask for so many rounds that the app hangs.
    if (rounds !in 1..MAX_ROUNDS) throw BackupException(wrong)
    val salt = ByteArray(SALT_BYTES).also(reader::get)
    val nonce = ByteArray(NONCE_BYTES).also(reader::get)
    try {
        val cipher = Cipher.getInstance(AES)
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt, rounds), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header)
        return cipher.doFinal(bytes, HEADER_BYTES, bytes.size - HEADER_BYTES)
    } catch (e: GeneralSecurityException) {
        throw PasswordNeededException(wrong)
    }
}

private fun randomBytes(size: Int) = ByteArray(size).also(SecureRandom()::nextBytes)

private fun key(password: String, salt: ByteArray, rounds: Int): SecretKey {
    val spec = PBEKeySpec(password.toCharArray(), salt, rounds, 256)
    try {
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    } finally {
        spec.clearPassword()
    }
}

/** Keeps the automatic backup password unreadable outside this app on this device. */
interface SecretBox {
    fun lock(text: String): String

    /** Null when the key is gone, for example after a device reset. */
    fun open(locked: String): String?
}

class KeystoreSecretBox : SecretBox {
    override fun lock(text: String): String {
        val cipher = Cipher.getInstance(AES)
        cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(text.encodeToByteArray()))
    }

    override fun open(locked: String): String? = try {
        val bytes = Base64.getDecoder().decode(locked)
        existingKey()?.let { key ->
            val cipher = Cipher.getInstance(AES)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, NONCE_BYTES))
            cipher.doFinal(bytes, NONCE_BYTES, bytes.size - NONCE_BYTES).decodeToString()
        }
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun existingKey() = KeyStore.getInstance(STORE).apply { load(null) }.getKey(ALIAS, null) as? SecretKey

    private fun createKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "auto-backup-password"
    }
}
