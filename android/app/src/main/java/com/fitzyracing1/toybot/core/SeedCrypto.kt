package com.fitzyracing1.toybot.core

import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Base64

/** Ed25519 seed signatures and sha256 pins. Verification only: the app never holds a private key. */
object SeedCrypto {
    const val ALGORITHM = "ed25519"
    const val SIGNATURE_FIELD = "signature"

    /** Domain separation so a seed signature can't be reused as any other kind of signature. */
    val DOMAIN: ByteArray = "toy-bot-seed-v1\u0000".toByteArray(Charsets.UTF_8)

    fun sha256Hex(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    /** "ed25519:" + first 16 hex chars of sha256(raw 32-byte public key). */
    fun fingerprint(publicKeyB64: String): String =
        "ed25519:" + sha256Hex(Base64.getDecoder().decode(publicKeyB64)).substring(0, 16)

    /** Seed document without its signature field: the exact thing that gets signed. */
    fun unsignedBody(doc: JSONObject): JSONObject {
        val copy = JSONObject(doc.toString())
        copy.remove(SIGNATURE_FIELD)
        return copy
    }

    fun signingPayload(doc: JSONObject): ByteArray = DOMAIN + CanonicalJson.bytes(unsignedBody(doc))

    /** Lock pin: sha256 of the canonical whole document, signature included. */
    fun lockHash(doc: JSONObject): String = sha256Hex(CanonicalJson.bytes(doc))

    sealed class Result {
        data class Valid(val signerPublicKey: String, val fingerprint: String) : Result()
        data class Invalid(val reason: String) : Result()
    }

    /** Checks the embedded signature is mathematically valid. Whether the signer is trusted is checked separately. */
    fun verify(doc: JSONObject): Result {
        val sig = doc.optJSONObject(SIGNATURE_FIELD) ?: return Result.Invalid("unsigned")
        if (sig.optString("algorithm") != ALGORITHM) return Result.Invalid("unsupported signature algorithm")
        return try {
            val pubB64 = sig.getString("public_key")
            val pub = Base64.getDecoder().decode(pubB64)
            val value = Base64.getDecoder().decode(sig.getString("value"))
            if (pub.size != 32 || value.size != 64) return Result.Invalid("malformed signature")
            val verifier = Ed25519Signer()
            verifier.init(false, Ed25519PublicKeyParameters(pub, 0))
            val payload = signingPayload(doc)
            verifier.update(payload, 0, payload.size)
            if (verifier.verifySignature(value)) Result.Valid(pubB64, fingerprint(pubB64))
            else Result.Invalid("invalid signature (seed changed after signing)")
        } catch (e: Exception) {
            Result.Invalid("invalid signature (${e.javaClass.simpleName})")
        }
    }
}
