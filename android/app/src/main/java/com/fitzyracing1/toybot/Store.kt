package com.fitzyracing1.toybot

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import com.fitzyracing1.toybot.core.LlmClient
import java.time.LocalDate

/**
 * Everything the app keeps, in one EncryptedSharedPreferences file (AES-256, key in the Android Keystore).
 * Nothing here is ever uploaded. Backups are disabled in the manifest.
 */
class Store(context: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        "toybot_secure",
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
        context.applicationContext,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    var pinSalt: String? get() = prefs.getString("pin_salt", null); set(v) = prefs.edit().putString("pin_salt", v).apply()
    var pinHash: String? get() = prefs.getString("pin_hash", null); set(v) = prefs.edit().putString("pin_hash", v).apply()
    var pinFails: Int get() = prefs.getInt("pin_fails", 0); set(v) = prefs.edit().putInt("pin_fails", v).apply()
    var pinLockedUntil: Long get() = prefs.getLong("pin_locked_until", 0); set(v) = prefs.edit().putLong("pin_locked_until", v).apply()

    var apiKey: String get() = prefs.getString("api_key", "") ?: ""; set(v) = prefs.edit().putString("api_key", v).apply()
    var baseUrl: String
        get() = prefs.getString("base_url", LlmClient.DEFAULT_BASE_URL) ?: LlmClient.DEFAULT_BASE_URL
        set(v) = prefs.edit().putString("base_url", v).apply()
    var model: String
        get() = prefs.getString("model", LlmClient.DEFAULT_MODEL) ?: LlmClient.DEFAULT_MODEL
        set(v) = prefs.edit().putString("model", v).apply()

    var childAge: Int get() = prefs.getInt("child_age", 5); set(v) = prefs.edit().putInt("child_age", v).apply()
    var dailyLimitMinutes: Int get() = prefs.getInt("daily_limit_min", 30); set(v) = prefs.edit().putInt("daily_limit_min", v).apply()
    var onDeviceSpeechOnly: Boolean get() = prefs.getBoolean("on_device_speech", true); set(v) = prefs.edit().putBoolean("on_device_speech", v).apply()

    var enabledSeeds: Set<String>
        get() = prefs.getStringSet("enabled_seeds", emptySet())?.toSet() ?: emptySet()
        set(v) = prefs.edit().putStringSet("enabled_seeds", v).apply()

    /** Fingerprints of signing keys the parent trusts. null = never set (first run). */
    var trustedKeys: Set<String>?
        get() = if (prefs.contains("trusted_keys")) prefs.getStringSet("trusted_keys", emptySet())?.toSet() else null
        set(v) = prefs.edit().putStringSet("trusted_keys", v ?: emptySet()).apply()

    private fun today() = LocalDate.now().toString()

    var usedSecondsToday: Long
        get() = if (prefs.getString("usage_date", "") == today()) prefs.getLong("usage_seconds", 0) else 0
        set(v) = prefs.edit().putString("usage_date", today()).putLong("usage_seconds", v).apply()

    val topicsToday: List<String>
        get() = if (prefs.getString("topics_date", "") == today())
            (prefs.getString("topics", "") ?: "").split('\n').filter { it.isNotBlank() } else emptyList()

    fun addTopic(line: String) {
        val list = (topicsToday + line).takeLast(200)
        prefs.edit().putString("topics_date", today()).putString("topics", list.joinToString("\n")).apply()
    }

    fun clearTopics() = prefs.edit().remove("topics").remove("topics_date").apply()
}
