package io.github.realmrlogan.treehouse.rules

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Turns a PIN into a salted hash, so the PIN itself is never stored. */
object PinHash {
    private const val ITERATIONS = 120_000

    fun create(pin: String): String {
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val encoder = Base64.getEncoder()
        return "$ITERATIONS:${encoder.encodeToString(salt)}:${encoder.encodeToString(derive(pin, salt, ITERATIONS))}"
    }

    fun matches(pin: String, stored: String): Boolean {
        val (iterations, salt, hash) = stored.split(":")
        val decoder = Base64.getDecoder()
        return MessageDigest.isEqual(derive(pin, decoder.decode(salt), iterations.toInt()), decoder.decode(hash))
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, 256))
            .encoded
}
