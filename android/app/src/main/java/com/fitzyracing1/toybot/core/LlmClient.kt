package com.fitzyracing1.toybot.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal OpenAI-compatible chat client. Only HTTPS. Sends nothing but the text of the conversation
 * (system prompt + recent filtered turns). The API key goes in the Authorization header and is never logged.
 */
class LlmClient(
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String,
    private val timeoutMs: Int = 20000,
) {
    data class Turn(val role: String, val content: String)

    companion object {
        const val DEFAULT_BASE_URL = "https://api.x.ai/v1"
        const val DEFAULT_MODEL = "grok-4.20-0309-non-reasoning"

        fun isAllowedBaseUrl(url: String): Boolean = try {
            val u = URL(url.trim())
            u.protocol == "https" && !u.host.isNullOrBlank() && u.userInfo == null
        } catch (e: Exception) {
            false
        }

        fun requestBody(model: String, system: String, history: List<Turn>, userText: String): String {
            val messages = JSONArray()
            messages.put(JSONObject().put("role", "system").put("content", system))
            history.forEach { messages.put(JSONObject().put("role", it.role).put("content", it.content)) }
            messages.put(JSONObject().put("role", "user").put("content", userText))
            return JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("max_tokens", 220)
                .put("temperature", 0.7)
                .put("stream", false)
                .toString()
        }

        fun parseReply(body: String): String? = try {
            JSONObject(body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "")
                .ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }

    /** Blocking call: run it off the main thread. */
    @Throws(IOException::class)
    fun chat(system: String, history: List<Turn>, userText: String): String? {
        require(isAllowedBaseUrl(baseUrl)) { "The AI address must start with https://" }
        val url = URL(baseUrl.trim().trimEnd('/') + "/chat/completions")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.instanceFollowRedirects = false
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.outputStream.use { it.write(requestBody(model, system, history, userText).toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("AI service answered HTTP $code")
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return parseReply(body)
        } finally {
            conn.disconnect()
        }
    }
}
