package com.fitzyracing1.toybot.core

import org.junit.Assert.assertTrue
import org.junit.Test

class InputFilterTest {
    private fun blocked(s: String) = InputFilter.check(s) is InputFilter.Result.Blocked

    @Test fun blocksPersonalInfo() {
        listOf(
            "my name is Sam Smith",
            "my last name is Jones",
            "I live at 42 Maple Street",
            "i live on elm road",
            "my address is secret",
            "I go to Lincoln Elementary School",
            "my school is big",
            "my teacher is Mrs Brown",
            "call 555-123-4567",
            "my phone number",
            "mom's phone is 5551234567",
            "email me at kid@example.com",
            "my birthday is May 3",
            "the password is dragon",
            "can you see my photo",
            "take a picture of me",
            "go to www.example.com",
        ).forEach { assertTrue("should block: $it", blocked(it)) }
    }

    @Test fun allowsNormalKidTalk() {
        listOf(
            "why is the sky blue",
            "1 2 3 4 5 6 7 8 9 10",
            "count to 20",
            "tell me a story about a dragon",
            "what does a lion eat",
            "how do you spell cat",
            "what rhymes with hat",
            "I have 3 dogs",
        ).forEach { assertTrue("should allow: $it", InputFilter.check(it) is InputFilter.Result.Allowed) }
    }

    @Test fun emptyIsBlockedAndLongIsTrimmed() {
        assertTrue(blocked("   "))
        val r = InputFilter.check("a".repeat(1000)) as InputFilter.Result.Allowed
        assertTrue(r.text.length == InputFilter.MAX_CHARS)
    }
}
