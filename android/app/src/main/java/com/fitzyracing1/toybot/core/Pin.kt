package com.fitzyracing1.toybot.core

import java.security.SecureRandom
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Parent PIN: stored only as a salted PBKDF2 hash. */
object Pin {
    private const val ITERATIONS = 20000

    fun isValidFormat(pin: String) = pin.length in 4..8 && pin.all { it.isDigit() }

    fun newSalt(): String = Base64.getEncoder().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })

    fun hash(pin: String, saltB64: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), Base64.getDecoder().decode(saltB64), ITERATIONS, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun matches(pin: String, saltB64: String, expectedHash: String): Boolean =
        MessageDigest.isEqual(hash(pin, saltB64).toByteArray(), expectedHash.toByteArray())
}
