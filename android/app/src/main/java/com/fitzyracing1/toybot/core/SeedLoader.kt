package com.fitzyracing1.toybot.core

import org.json.JSONObject

/**
 * Loads seeds and refuses anything that fails a check. Order: parse, signature valid, signer trusted
 * by the parent, lock pin (sha256 + version + signer), permissions, scanner, field validation.
 */
object SeedLoader {
    data class Rejected(val file: String, val reason: String)
    data class Result(val accepted: List<Seed>, val rejected: List<Rejected>)

    /**
     * @param files file name -> JSON text
     * @param lockText contents of seeds.lock.json (if it can't be read, every seed is refused)
     * @param trustedKeys fingerprint -> base64 public key, already filtered to the keys the parent trusts
     */
    fun load(files: Map<String, String>, lockText: String?, trustedKeys: Map<String, String>): Result {
        val lock = try {
            lockText?.let { SeedLock.parse(it) }
        } catch (e: Exception) {
            null
        }
        val accepted = mutableListOf<Seed>()
        val rejected = mutableListOf<Rejected>()
        for ((name, text) in files.toSortedMap()) {
            val reason = check(text, lock, trustedKeys) { accepted += it }
            if (reason != null) rejected += Rejected(name, reason)
        }
        // Duplicate ids: keep none of them, a swap attempt shouldn't win by file order.
        val dupes = accepted.groupBy { it.id }.filterValues { it.size > 1 }.keys
        if (dupes.isNotEmpty()) {
            accepted.removeAll { it.id in dupes }
            dupes.forEach { rejected += Rejected(it, "duplicate seed id") }
        }
        return Result(accepted.sortedBy { it.title }, rejected)
    }

    private inline fun check(text: String, lock: SeedLock?, trusted: Map<String, String>, ok: (Seed) -> Unit): String? {
        val doc = try {
            JSONObject(text)
        } catch (e: Exception) {
            return "not valid JSON"
        }
        val sig = when (val r = SeedCrypto.verify(doc)) {
            is SeedCrypto.Result.Invalid -> return r.reason
            is SeedCrypto.Result.Valid -> r
        }
        val trustedPub = trusted[sig.fingerprint]
        if (trustedPub == null || trustedPub != sig.signerPublicKey) return "signer ${sig.fingerprint} is not trusted by the parent"
        if (lock == null) return "lock file missing or unreadable"
        val hash = try {
            SeedCrypto.lockHash(doc)
        } catch (e: Exception) {
            return "not canonical JSON (${e.message})"
        }
        lock.check(doc.optString("id"), hash, doc.optString("version"), sig.fingerprint)?.let { return it }
        val seed = try {
            Seed.fromJson(doc, sig.fingerprint)
        } catch (e: IllegalArgumentException) {
            return e.message ?: "invalid seed"
        }
        val denied = Permissions.denied(seed.requiredPermissions)
        if (denied.isNotEmpty()) return "asks for permissions a toy can't have: ${denied.joinToString()}"
        val findings = SeedScanner.scan(doc)
        if (findings.isNotEmpty()) return "safety scan: ${findings.joinToString()}"
        ok(seed)
        return null
    }

    /** Parse trusted_keys.json into fingerprint -> (public key, display name). Entries whose fingerprint doesn't match are dropped. */
    fun parseKeys(text: String): Map<String, Pair<String, String>> {
        val arr = JSONObject(text).getJSONArray("keys")
        val out = linkedMapOf<String, Pair<String, String>>()
        for (i in 0 until arr.length()) {
            val k = arr.getJSONObject(i)
            val pub = k.getString("public_key")
            val fp = try {
                SeedCrypto.fingerprint(pub)
            } catch (e: Exception) {
                continue
            }
            if (fp == k.optString("fingerprint")) out[fp] = pub to k.optString("name", fp)
        }
        return out
    }
}
