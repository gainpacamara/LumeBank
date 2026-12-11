package com.example.notekeeper.data.db

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Salted PBKDF2 hashing, so the database never holds a password in readable form. */
object PasswordHasher {

    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    private val random = SecureRandom()

    fun newSalt(): String = encode(ByteArray(SALT_BYTES).also(random::nextBytes))

    fun hash(password: String, salt: String): String {
        val spec = PBEKeySpec(password.toCharArray(), decode(salt), ITERATIONS, KEY_BITS)
        try {
            return encode(SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded)
        } finally {
            spec.clearPassword()
        }
    }

    /** Constant-time comparison, so timing doesn't reveal how much of the hash matched. */
    fun verify(password: String, salt: String, expectedHash: String): Boolean =
        MessageDigest.isEqual(decode(hash(password, salt)), decode(expectedHash))

    private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    private fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)
}
