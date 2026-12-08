package com.fitzyracing1.toybot.core

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64

/** Test-only signer: a fresh random key per test run. Never a real key. */
class TestKey {
    private val priv = Ed25519PrivateKeyParameters(SecureRandom())
    val publicB64: String = Base64.getEncoder().encodeToString(priv.generatePublicKey().encoded)
    val fingerprint: String = SeedCrypto.fingerprint(publicB64)

    fun sign(body: JSONObject): JSONObject {
        val doc = SeedCrypto.unsignedBody(body)
        val payload = SeedCrypto.signingPayload(doc)
        val s = Ed25519Signer().apply { init(true, priv); update(payload, 0, payload.size) }
        doc.put(
            "signature",
            JSONObject().put("algorithm", "ed25519").put("public_key", publicB64)
                .put("value", Base64.getEncoder().encodeToString(s.generateSignature())),
        )
        return doc
    }
}

fun sampleSeed(id: String = "counting", min: Int = 3, max: Int = 7, instructions: List<String> = listOf("Count with the child.")): JSONObject =
    JSONObject()
        .put("id", id).put("version", "1.0.0").put("title", "Counting").put("icon", "🔢")
        .put("description", "Counting games.").put("category", "numbers")
        .put("age_range", JSONObject().put("min", min).put("max", max))
        .put("instructions", JSONArray(instructions))
        .put("tags", JSONArray(listOf("math"))).put("triggers", JSONArray(listOf("count")))
        .put("required_permissions", JSONArray(listOf("voice.input", "voice.output", "llm.chat")))

fun lockFor(vararg docs: JSONObject, signer: String): String {
    val seeds = JSONObject()
    docs.forEach { d ->
        seeds.put(d.getString("id"), JSONObject().put("version", d.getString("version")).put("sha256", SeedCrypto.lockHash(d)).put("signer", signer))
    }
    return JSONObject().put("lock_version", 1).put("seeds", seeds).toString()
}
