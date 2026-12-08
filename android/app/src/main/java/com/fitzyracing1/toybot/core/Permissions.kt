package com.fitzyracing1.toybot.core

/**
 * Deny by default. A kids' toy seed may only ask for these. Anything else (network fetches, camera, location,
 * contacts, purchases, messaging, storage) makes the seed un-loadable. There is no way to grant more.
 */
object Permissions {
    val ALLOWED = setOf("voice.input", "voice.output", "llm.chat")

    /** Returns the permissions that are not allowed (empty list = fine). */
    fun denied(required: List<String>): List<String> = required.filter { it !in ALLOWED }
}
