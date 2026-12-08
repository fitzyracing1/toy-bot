package com.fitzyracing1.toybot.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputFilterTest {
    private fun blocked(s: String) = OutputFilter.check(s) is OutputFilter.Result.Blocked

    @Test fun blocksUnsafeReplies() {
        listOf(
            "The knight used his sword to kill the dragon.",
            "There was blood everywhere.",
            "The haunted house was full of ghosts.",
            "Grown-ups drink beer sometimes.",
            "Check out https://example.com for more games!",
            "Visit fungames.com today",
            "You can buy more stars for $2.99!",
            "Ask your parents for money so you can get the premium pack.",
            "Ask your mom to buy you the new toy.",
            "What's your name and where do you live?",
            "Can you send me a picture?",
            "This will be our little secret.",
            "Don't tell your parents about this.",
            "Let's meet at the park.",
        ).forEach { assertTrue("should block: $it", blocked(it)) }
    }

    @Test fun allowsGentleReplies() {
        listOf(
            "Lions sleep up to twenty hours a day! What animal should we learn about next?",
            "Great job! C A T spells cat. Can you spell dog?",
            "Hat rhymes with cat, bat and mat!",
            "Let's count together: one, two, three!",
            "The sky looks blue because sunlight bounces around in the air.",
            "Hello! Skills like spelling get better with practice.",
            "Pay attention to the colors: red, blue and yellow!",
        ).forEach { assertFalse("should allow: $it", blocked(it)) }
    }

    @Test fun fallbackIsGentleAndCleanCapsLength() {
        val r = OutputFilter.check("kill") as OutputFilter.Result.Blocked
        assertEquals(OutputFilter.FALLBACK, r.reply)
        assertFalse(blocked(OutputFilter.FALLBACK))
        assertTrue(blocked(null.toString().replace("null", "")))
        val long = "This is a happy sentence. ".repeat(60)
        val ok = OutputFilter.check(long) as OutputFilter.Result.Allowed
        assertTrue(ok.text.length <= OutputFilter.MAX_CHARS + 1)
        assertEquals("Hi there friend", OutputFilter.clean("**Hi** _there_ # friend"))
    }
}
