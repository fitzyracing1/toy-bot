package com.fitzyracing1.toybot

import android.content.Context
import com.fitzyracing1.toybot.core.SeedLoader

/** Reads the bundled seed pack from assets and runs every check in SeedLoader. */
class SeedRepository(private val context: Context) {
    private fun asset(path: String): String? = try {
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: Exception) {
        null
    }

    /** fingerprint -> (public key, name) for keys shipped with the app. Trust is still up to the parent. */
    fun knownKeys(): Map<String, Pair<String, String>> =
        asset("trusted_keys.json")?.let { runCatching { SeedLoader.parseKeys(it) }.getOrNull() } ?: emptyMap()

    fun load(trustedFingerprints: Set<String>): SeedLoader.Result {
        val files = (context.assets.list("seeds") ?: emptyArray())
            .filter { it.endsWith(".seed.json") }
            .associateWith { asset("seeds/$it") ?: "" }
        val keys = knownKeys().filterKeys { it in trustedFingerprints }.mapValues { it.value.first }
        return SeedLoader.load(files, asset("seeds.lock.json"), keys)
    }

    /** First run: trust the keys bundled with the app. The parent can turn them off in the parent area. */
    fun trusted(store: Store): Set<String> =
        store.trustedKeys ?: knownKeys().keys.also { store.trustedKeys = it }
}
