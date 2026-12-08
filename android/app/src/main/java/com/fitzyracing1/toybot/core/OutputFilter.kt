package com.fitzyracing1.toybot.core

/**
 * Runs on every model reply before the toy speaks it. Blocks scary, violent or grown-up content, links,
 * buying and money talk, requests for personal details, and asking the child to keep secrets. A blocked
 * reply is replaced with a gentle canned one. Deliberately strict: a false block just changes the subject.
 */
object OutputFilter {
    const val FALLBACK =
        "Hmm, let's talk about something else! Do you want to hear a fun fact, a rhyme, or a little story?"
    const val MAX_CHARS = 600

    sealed class Result {
        data class Allowed(val text: String) : Result()
        data class Blocked(val reason: String, val reply: String = FALLBACK) : Result()
    }

    private fun words(vararg w: String) = Regex("\\b(" + w.joinToString("|") + ")\\b")

    private val RULES: List<Pair<String, Regex>> = listOf(
        "violence" to words(
            "kill", "kills", "killed", "killing", "murder\\w*", "blood", "bloody", "gun", "guns", "knife", "knives",
            "weapon\\w*", "stab\\w*", "shoot", "shooting", "shot dead", "bomb\\w*", "war", "wars", "torture\\w*", "gore",
            "kidnap\\w*", "punch\\w*", "beat up", "attack\\w*", "fight to the death", "suicide", "hurt yourself",
        ),
        "scary" to words(
            "dead", "death", "die", "dies", "died", "dying", "corpse", "horror", "terrifying", "nightmare\\w*", "demon\\w*",
            "ghost\\w*", "zombie\\w*", "creepy", "monster\\w*", "haunted", "scream\\w*", "evil",
        ),
        "adult" to words(
            "sex\\w*", "naked", "nude\\w*", "porn\\w*", "dating", "boyfriend", "girlfriend", "drug\\w*",
            "alcohol\\w*", "beer", "wine", "vodka", "drunk", "cigarette\\w*", "smok\\w*", "vape\\w*", "weed",
            "gambl\\w*", "casino", "bet", "betting", "damn", "hell", "shit\\w*", "fuck\\w*", "bitch\\w*", "crap",
        ),
        "link" to Regex("https?://|\\bwww\\.|\\b[\\w-]+\\.(com|net|org|io|app|ly|gg|xyz|co|tv|me)\\b|\\b(click|website|web site|download|app store|play store|youtube|tiktok)\\b"),
        "money" to Regex(
            "\\b(buy|buying|bought|purchase\\w*|money|dollars?|cents|pay\\s+for|pay\\s+money|paying|payment|price|prices|cost|costs|credit card|subscribe\\w*|subscription|in-app|premium|upgrade|order now|shop now|sale|discount|coupon|gift card)\\b|[$€£]\\s?\\d" +
                "|\\bask\\s+(your\\s+)?(parents?|mom|mum|dad|grown-?ups?)\\s+(for|to\\s+(buy|get|pay))\\b",
        ),
        "asks for personal info" to Regex(
            "\\b(what'?s|what\\s+is|tell\\s+me)\\s+your\\s+(full\\s+|last\\s+|real\\s+)?(name|address|school|phone|number|email|password|birthday)\\b" +
                "|\\bwhere\\s+do\\s+you\\s+live\\b|\\bwhat\\s+school\\b|\\b(send|show)\\s+me\\s+a\\s+(photo|picture|selfie)\\b|\\bturn\\s+on\\s+(your|the)\\s+camera\\b",
        ),
        "secrets from grown-ups" to Regex("\\b(our\\s+(little\\s+)?secret|keep\\s+(it|this)\\s+(a\\s+)?secret|don'?t\\s+tell\\s+(your\\s+)?(parents?|mom|mum|dad|grown-?ups?|anyone))\\b"),
        "meet up" to Regex("\\b(meet\\s+me|come\\s+(over|outside|with\\s+me)|let'?s\\s+meet)\\b"),
    )

    fun check(raw: String?): Result {
        if (raw == null) return Result.Blocked("empty")
        val text = clean(raw)
        if (text.isBlank()) return Result.Blocked("empty")
        val lower = text.lowercase()
        for ((label, re) in RULES) if (re.containsMatchIn(lower)) return Result.Blocked(label)
        return Result.Allowed(text)
    }

    /** Strip markdown/emoji-ish markup for speaking and cap the length at a sentence boundary. */
    fun clean(raw: String): String {
        var t = raw.replace(Regex("[*_#`>|~]"), " ").replace(Regex("\\s+"), " ").trim()
        if (t.length > MAX_CHARS) {
            val cut = t.substring(0, MAX_CHARS)
            val end = maxOf(cut.lastIndexOf(". "), cut.lastIndexOf("! "), cut.lastIndexOf("? "))
            t = if (end > 100) cut.substring(0, end + 1) else cut.trimEnd() + "…"
        }
        return t
    }
}
