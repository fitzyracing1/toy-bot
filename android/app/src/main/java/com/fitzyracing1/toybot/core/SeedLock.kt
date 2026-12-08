package com.fitzyracing1.toybot.core

import org.json.JSONObject

/** seeds.lock.json: pins each seed's sha256, version and signer fingerprint. */
class SeedLock(private val entries: Map<String, Entry>) {
    data class Entry(val version: String, val sha256: String, val signer: String)

    fun check(id: String, sha256: String, version: String, signer: String): String? {
        val e = entries[id] ?: return "not pinned in the lock file"
        val problems = buildList {
            if (e.sha256 != sha256) add("sha256 mismatch (seed was modified or swapped)")
            if (e.version != version) add("version mismatch (locked ${e.version}, found $version)")
            if (e.signer != signer) add("signer mismatch")
        }
        return if (problems.isEmpty()) null else problems.joinToString("; ")
    }

    companion object {
        fun parse(text: String): SeedLock {
            val doc = JSONObject(text)
            require(doc.optInt("lock_version") == 1) { "unknown lock file version" }
            val seeds = doc.getJSONObject("seeds")
            val map = seeds.keys().asSequence().associateWith { id ->
                val e = seeds.getJSONObject(id)
                Entry(e.getString("version"), e.getString("sha256"), e.getString("signer"))
            }
            return SeedLock(map)
        }
    }
}
