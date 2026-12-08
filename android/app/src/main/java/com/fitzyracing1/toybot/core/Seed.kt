package com.fitzyracing1.toybot.core

import org.json.JSONArray
import org.json.JSONObject

data class AgeRange(val min: Int, val max: Int) {
    fun fits(age: Int) = age in min..max
}

/** A data-only capability package. Seeds never contain code: only text the prompt builder reads. */
data class Seed(
    val id: String,
    val version: String,
    val title: String,
    val icon: String,
    val description: String,
    val category: String,
    val ageRange: AgeRange,
    val instructions: List<String>,
    val tags: List<String>,
    val triggers: List<String>,
    val requiredPermissions: List<String>,
    val signer: String,
) {
    companion object {
        private val ID_RE = Regex("^[a-z0-9][a-z0-9-]{1,47}$")
        private val VERSION_RE = Regex("^\\d+\\.\\d+\\.\\d+$")
        const val MIN_AGE = 2
        const val MAX_AGE = 12

        /** Parses and validates fields. Throws IllegalArgumentException with a readable reason. */
        fun fromJson(doc: JSONObject, signer: String): Seed {
            val id = doc.optString("id")
            require(ID_RE.matches(id)) { "bad or missing id" }
            val version = doc.optString("version")
            require(VERSION_RE.matches(version)) { "bad or missing version" }
            val ar = doc.optJSONObject("age_range") ?: throw IllegalArgumentException("missing age_range")
            val min = ar.opt("min") as? Int ?: throw IllegalArgumentException("age_range.min must be an integer")
            val max = ar.opt("max") as? Int ?: throw IllegalArgumentException("age_range.max must be an integer")
            require(min in MIN_AGE..MAX_AGE && max in MIN_AGE..MAX_AGE && min <= max) { "age_range must be within $MIN_AGE..$MAX_AGE with min <= max" }
            val instructions = strings(doc.optJSONArray("instructions"))
            require(instructions.isNotEmpty()) { "no instructions" }
            return Seed(
                id = id,
                version = version,
                title = doc.optString("title", id).take(40),
                icon = doc.optString("icon", "⭐").take(8),
                description = doc.optString("description").take(200),
                category = doc.optString("category", "fun"),
                ageRange = AgeRange(min, max),
                instructions = instructions,
                tags = strings(doc.optJSONArray("tags")),
                triggers = strings(doc.optJSONArray("triggers")),
                requiredPermissions = strings(doc.optJSONArray("required_permissions")),
                signer = signer,
            )
        }

        private fun strings(a: JSONArray?): List<String> {
            if (a == null) return emptyList()
            return (0 until a.length()).map {
                a.opt(it) as? String ?: throw IllegalArgumentException("lists must contain only text")
            }
        }
    }
}
