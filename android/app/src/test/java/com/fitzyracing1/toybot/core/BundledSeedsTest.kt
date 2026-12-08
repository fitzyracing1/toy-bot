package com.fitzyracing1.toybot.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The seed pack that ships in the APK must pass every check with the bundled key (catches canonical-JSON drift vs the Python signer). */
class BundledSeedsTest {
    private val assets = File("src/main/assets")

    @Test fun everyBundledSeedLoads() {
        val files = File(assets, "seeds").listFiles { f -> f.name.endsWith(".seed.json") }!!.associate { it.name to it.readText() }
        val keys = SeedLoader.parseKeys(File(assets, "trusted_keys.json").readText()).mapValues { it.value.first }
        val r = SeedLoader.load(files, File(assets, "seeds.lock.json").readText(), keys)
        assertTrue("refused: ${r.rejected}", r.rejected.isEmpty())
        assertTrue(r.accepted.size in 8..12)
        assertEquals(files.size, r.accepted.size)
        r.accepted.forEach { assertTrue(it.ageRange.min >= Seed.MIN_AGE && it.ageRange.max <= Seed.MAX_AGE) }
    }

    @Test fun bundledSeedsRefusedWhenKeyNotTrusted() {
        val files = File(assets, "seeds").listFiles { f -> f.name.endsWith(".seed.json") }!!.associate { it.name to it.readText() }
        val r = SeedLoader.load(files, File(assets, "seeds.lock.json").readText(), emptyMap())
        assertTrue(r.accepted.isEmpty())
    }
}
