package com.fitzyracing1.toybot.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgeFilterTest {
    private fun seed(id: String, min: Int, max: Int) = Seed(
        id, "1.0.0", id, "⭐", "", "fun", AgeRange(min, max), listOf("x"), emptyList(), emptyList(), emptyList(), "k",
    )
    private val all = listOf(seed("toddler", 2, 4), seed("middle", 4, 8), seed("big", 8, 12))
    private val allIds = all.map { it.id }.toSet()

    @Test fun inclusiveBounds() {
        assertEquals(listOf("toddler", "middle"), AgeFilter.visible(all, 4, allIds).map { it.id })
        assertEquals(listOf("middle", "big"), AgeFilter.visible(all, 8, allIds).map { it.id })
    }

    @Test fun onlyParentEnabledSeedsShow() {
        assertEquals(listOf("middle"), AgeFilter.visible(all, 5, setOf("middle", "big")).map { it.id })
        assertTrue(AgeFilter.visible(all, 5, emptySet()).isEmpty())
    }

    @Test fun invalidAgeShowsNothing() {
        assertTrue(AgeFilter.visible(all, 1, allIds).isEmpty())
        assertTrue(AgeFilter.visible(all, 13, allIds).isEmpty())
        assertFalse(AgeFilter.isValidAge(0))
    }
}
