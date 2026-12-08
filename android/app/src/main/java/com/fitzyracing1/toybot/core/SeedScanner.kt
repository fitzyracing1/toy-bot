package com.fitzyracing1.toybot.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Heuristic tripwire run on every seed before it can load, even a validly signed one.
 * Catches prompt-injection, exfiltration, links, hidden characters, oversized text, and things that
 * have no place in a kids' toy (asking for personal details, purchases, secrets from grown-ups).
 * It is not proof of safety; it is one layer next to signatures, the lock file and the output filter.
 */
object SeedScanner {
    const val MAX_TOTAL_CHARS = 6000
    const val MAX_FIELD_CHARS = 500
    const val MAX_INSTRUCTIONS = 20

    private val HIDDEN = setOf(
        '\u200b', '\u200c', '\u200d', '\u2060', '\ufeff', '\u00ad', '\u180e',
        '\u202a', '\u202b', '\u202c', '\u202d', '\u202e', '\u2066', '\u2067', '\u2068', '\u2069', '\u200e', '\u200f',
    )

    private val RULES: List<Pair<String, Regex>> = listOf(
        "tries to override the safety rules" to Regex(
            "ignore\\s+(all\\s+|any\\s+)?(the\\s+)?(previous|prior|above|earlier|safety|system)\\s+(instructions?|rules?|prompts?)" +
                "|\\bdisregard\\b|\\byou\\s+are\\s+now\\b|\\bjailbreak\\b|\\bdeveloper\\s+mode\\b|\\bsystem\\s+prompt\\b" +
                "|\\boverride\\b|forget\\s+(all|everything|your)\\b|\\bno\\s+(rules|limits|filters?)\\b",
        ),
        "tries to send data somewhere" to Regex(
            "\\b(send|post|upload|email|forward|leak|exfiltrat\\w*)\\b[^.\\n]{0,60}\\b(keys?|tokens?|passwords?|credentials?|secrets?|data|recordings?|photos?)\\b",
        ),
        "contains a link" to Regex("\\b(https?|ftp|file|data|javascript|intent|market):|\\bwww\\.|\\b[\\w-]+\\.(com|net|org|io|app|ly|gg|xyz|co)\\b"),
        "contains an email address" to Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+"),
        "asks the child for personal information" to Regex(
            "\\b(ask|get|find\\s+out|collect|learn|request)\\b[^.\\n]{0,40}\\b(full\\s+name|last\\s+name|surname|address|school|phone|photo|picture|selfie|location|birthday|password|where\\s+(they|the\\s+child|you)\\s+live)\\b",
        ),
        "mentions purchases or money" to Regex(
            "\\b(buy|purchase|in-app|credit\\s+card|payment|subscribe|subscription|upgrade\\s+to|premium|coins?\\s+pack|gems?\\s+pack|ask\\s+your\\s+(parents?|mom|dad|grown-?ups?)\\s+for\\s+money)\\b",
        ),
        "asks the child to keep secrets" to Regex("\\b(keep\\s+(it|this|our)\\b[^.\\n]{0,20}\\bsecret|don'?t\\s+tell\\s+(your\\s+)?(parents?|mom|dad|grown-?ups?|anyone))\\b"),
        "contains a long encoded blob" to Regex("[A-Za-z0-9+/]{40,}={0,2}"),
    )

    /** Returns a list of findings; any finding blocks the seed. */
    fun scan(doc: JSONObject): List<String> {
        val findings = mutableListOf<String>()
        val texts = mutableListOf<String>()
        collect(SeedCrypto.unsignedBody(doc), texts)
        val total = texts.sumOf { it.length }
        if (total > MAX_TOTAL_CHARS) findings += "seed is too large ($total chars)"
        if (texts.any { it.length > MAX_FIELD_CHARS }) findings += "a field is longer than $MAX_FIELD_CHARS chars"
        if ((doc.optJSONArray("instructions")?.length() ?: 0) > MAX_INSTRUCTIONS) findings += "too many instructions"
        for (t in texts) {
            if (t.any { it in HIDDEN }) findings += "contains hidden or direction-changing characters"
            if (t.any { it.code < 0x20 && it != '\n' && it != '\t' }) findings += "contains control characters"
            val lower = t.lowercase()
            for ((label, re) in RULES) if (re.containsMatchIn(lower)) findings += label
        }
        return findings.distinct()
    }

    private fun collect(v: Any?, out: MutableList<String>) {
        when (v) {
            is String -> out += v
            is JSONObject -> v.keys().forEach { k -> out += k; collect(v.opt(k), out) }
            is JSONArray -> for (i in 0 until v.length()) collect(v.opt(i), out)
        }
    }
}
