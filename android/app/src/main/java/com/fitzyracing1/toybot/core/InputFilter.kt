package com.fitzyracing1.toybot.core

/**
 * Runs on the device before anything the child says can leave the phone. If the child shares personal
 * information (names, address, school, phone, email, birthday, passwords, photos) the turn is NOT sent:
 * the toy answers with a gentle reminder instead.
 */
object InputFilter {
    const val PRIVATE_REPLY =
        "Ooh, that sounds like private information! Let's keep that just for you and your grown-ups. Want to play something else?"
    const val MAX_CHARS = 300

    sealed class Result {
        data class Allowed(val text: String) : Result()
        data class Blocked(val reason: String, val reply: String = PRIVATE_REPLY) : Result()
    }

    private val RULES: List<Pair<String, Regex>> = listOf(
        "email" to Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+|\\b\\w+\\s+at\\s+\\w+\\s+dot\\s+(com|net|org)\\b"),
        "phone number" to Regex("\\b\\d{3}[\\s.-]?\\d{3}[\\s.-]?\\d{4}\\b|\\b\\d{3}[\\s.-]\\d{4}\\b|\\b\\d{7,}\\b|\\b(my|mom'?s|mum'?s|dad'?s|our|home)\\s+(phone|cell|mobile)(\\s+number)?\\b|\\bphone\\s+number\\b"),
        "address" to Regex("\\b\\d{1,5}\\s+(\\w+\\s+){1,3}(street|st|road|rd|avenue|ave|lane|ln|drive|dr|court|ct|boulevard|blvd|way|place|pl|terrace|circle)\\b|\\bi\\s+live\\s+(at|on|in)\\b|\\b(my|our)\\s+(home\\s+)?address\\b|\\bzip\\s*code\\b|\\bpost\\s*code\\b|\\bmy\\s+house\\s+is\\s+(at|on)\\b"),
        "name" to Regex("\\bmy\\s+(full\\s+|last\\s+|real\\s+|first\\s+)?name\\s+is\\b|\\bmy\\s+name'?s\\b|\\bmy\\s+(last|full|real)\\s+name\\b|\\bmy\\s+(mom|mum|dad|teacher)'?s?\\s+name\\b|\\bi'?m\\s+called\\b"),
        "school" to Regex("\\bmy\\s+school\\b|\\bi\\s+go\\s+to\\s+(\\w+\\s+){1,4}(school|academy|elementary|kindergarten|preschool)\\b|\\b\\w+\\s+(elementary|primary|middle)\\s+school\\b|\\bmy\\s+teacher\\s+is\\b|\\bmy\\s+class\\s+is\\b"),
        "birthday" to Regex("\\bmy\\s+birthday\\s+is\\b|\\bi\\s+was\\s+born\\s+(on|in)\\b"),
        "password" to Regex("\\b(password|passcode|pin\\s+code|pin\\s+number)\\b"),
        "photo" to Regex("\\b(photo|photos|picture of me|pictures of me|selfie|take a picture|send a picture|camera|video of me)\\b"),
        "link" to Regex("https?://|\\bwww\\.|\\b[\\w-]+\\s*(\\.|dot)\\s*(com|net|org)\\b"),
    )

    fun check(raw: String): Result {
        val text = raw.trim().take(MAX_CHARS)
        if (text.isEmpty()) return Result.Blocked("empty", "I didn't quite hear that. Can you say it again?")
        val lower = text.lowercase()
        for ((label, re) in RULES) if (re.containsMatchIn(lower)) return Result.Blocked(label)
        return Result.Allowed(text)
    }
}
