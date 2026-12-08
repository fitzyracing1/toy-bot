package com.fitzyracing1.toybot.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptAndMiscTest {
    private val seed = Seed.fromJson(sampleSeed(), "k")

    @Test fun safetyRulesComeBeforeSeedInstructions() {
        val p = PromptBuilder.systemPrompt(seed, 5)
        assertTrue(p.indexOf("SAFETY RULES") < p.indexOf("ACTIVITY"))
        assertTrue(p.contains("5 years old"))
        assertTrue(p.contains("Count with the child."))
    }

    @Test fun llmUrlMustBeHttps() {
        assertTrue(LlmClient.isAllowedBaseUrl("https://api.x.ai/v1"))
        assertFalse(LlmClient.isAllowedBaseUrl("http://api.x.ai/v1"))
        assertFalse(LlmClient.isAllowedBaseUrl("https://user:pw@evil.example/v1"))
        assertFalse(LlmClient.isAllowedBaseUrl("file:///etc/passwd"))
    }

    @Test fun requestBodyHasOnlyTextMessages() {
        val body = JSONObject(LlmClient.requestBody("m", "sys", listOf(LlmClient.Turn("user", "hi"), LlmClient.Turn("assistant", "hello")), "why?"))
        assertEquals("m", body.getString("model"))
        assertEquals(4, body.getJSONArray("messages").length())
        assertEquals("why?", body.getJSONArray("messages").getJSONObject(3).getString("content"))
        assertEquals("Hi!", LlmClient.parseReply("""{"choices":[{"message":{"role":"assistant","content":"Hi!"}}]}"""))
        assertEquals(null, LlmClient.parseReply("not json"))
    }

    @Test fun dailyLimit() {
        assertFalse(Usage.isOver(0, 99999))
        assertFalse(Usage.isOver(30, 29 * 60))
        assertTrue(Usage.isOver(30, 30 * 60))
        assertEquals(60, Usage.remainingSeconds(1, 0))
    }

    @Test fun pinHashing() {
        val salt = Pin.newSalt()
        val h = Pin.hash("1234", salt)
        assertTrue(Pin.matches("1234", salt, h))
        assertFalse(Pin.matches("4321", salt, h))
        assertFalse(Pin.isValidFormat("12a4"))
        assertTrue(Pin.isValidFormat("123456"))
    }

    @Test fun permissionsDenyByDefault() {
        assertTrue(Permissions.denied(listOf("voice.input", "llm.chat")).isEmpty())
        assertEquals(listOf("purchases", "location"), Permissions.denied(listOf("purchases", "voice.output", "location")))
    }
}
