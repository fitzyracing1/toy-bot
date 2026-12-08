package com.fitzyracing1.toybot.core

/** Shows a seed only when the parent enabled it, its signer is trusted, and the child's age is inside its age_range. */
object AgeFilter {
    fun isValidAge(age: Int) = age in Seed.MIN_AGE..Seed.MAX_AGE

    fun visible(seeds: List<Seed>, childAge: Int, enabledIds: Set<String>): List<Seed> {
        if (!isValidAge(childAge)) return emptyList()
        return seeds.filter { it.id in enabledIds && it.ageRange.fits(childAge) }
    }
}
