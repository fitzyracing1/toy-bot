package com.fitzyracing1.toybot

import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.fitzyracing1.toybot.core.AgeFilter
import com.fitzyracing1.toybot.core.LlmClient
import com.fitzyracing1.toybot.core.Pin

/** Grown-ups only: behind a PIN. Screenshots are blocked here so the API key can't leak through the recents screen. */
class ParentActivity : ComponentActivity() {
    private lateinit var store: Store
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        store = Store(this)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 96) }
        setContentView(ScrollView(this).apply { addView(root) })
        if (store.pinHash == null) showCreatePin() else showEnterPin()
    }

    override fun onStop() {
        super.onStop()
        finish() // leaving the parent area always locks it again
    }

    private fun title(text: String) = TextView(this).apply { this.text = text; textSize = 22f; setPadding(0, 32, 0, 12) }
    private fun note(text: String) = TextView(this).apply { this.text = text; textSize = 14f }
    private fun field(hint: String, type: Int, value: String = "") = EditText(this).apply {
        this.hint = hint; inputType = type; setText(value); isSingleLine = true
    }
    private fun button(text: String, onClick: (View) -> Unit) = Button(this).apply { this.text = text; setOnClickListener(onClick) }

    private val pinType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD

    private fun showCreatePin() {
        root.removeAllViews()
        root.addView(title(getString(R.string.parent_create_pin)))
        root.addView(note(getString(R.string.parent_pin_rules)))
        val a = field(getString(R.string.pin), pinType)
        val b = field(getString(R.string.pin_again), pinType)
        root.addView(a); root.addView(b)
        root.addView(button(getString(R.string.save)) {
            val p = a.text.toString()
            when {
                !Pin.isValidFormat(p) -> toast(getString(R.string.parent_pin_rules))
                p != b.text.toString() -> toast(getString(R.string.pin_mismatch))
                else -> {
                    val salt = Pin.newSalt()
                    store.pinSalt = salt
                    store.pinHash = Pin.hash(p, salt)
                    showSettings()
                }
            }
        })
    }

    private fun showEnterPin() {
        root.removeAllViews()
        root.addView(title(getString(R.string.parent_enter_pin)))
        val a = field(getString(R.string.pin), pinType)
        root.addView(a)
        root.addView(button(getString(R.string.unlock)) {
            val now = System.currentTimeMillis()
            if (now < store.pinLockedUntil) { toast(getString(R.string.pin_locked)); return@button }
            val salt = store.pinSalt ?: return@button
            if (Pin.matches(a.text.toString(), salt, store.pinHash ?: "")) {
                store.pinFails = 0
                showSettings()
            } else {
                store.pinFails = store.pinFails + 1
                if (store.pinFails >= 5) { store.pinLockedUntil = now + 60_000; store.pinFails = 0 }
                a.setText("")
                toast(getString(R.string.pin_wrong))
            }
        })
    }

    private fun showSettings() {
        root.removeAllViews()
        val repo = SeedRepository(this)
        val known = repo.knownKeys()
        val trusted = repo.trusted(store).toMutableSet()

        root.addView(title(getString(R.string.parent_child)))
        val age = field(getString(R.string.child_age), InputType.TYPE_CLASS_NUMBER, store.childAge.toString())
        root.addView(age)
        val limit = field(getString(R.string.daily_limit), InputType.TYPE_CLASS_NUMBER, store.dailyLimitMinutes.toString())
        root.addView(note(getString(R.string.daily_limit))); root.addView(limit)
        val used = store.usedSecondsToday / 60
        root.addView(note(getString(R.string.used_today, used)))

        root.addView(title(getString(R.string.parent_ai)))
        root.addView(note(getString(R.string.parent_ai_note)))
        val url = field(getString(R.string.base_url), InputType.TYPE_TEXT_VARIATION_URI, store.baseUrl)
        val model = field(getString(R.string.model), InputType.TYPE_CLASS_TEXT, store.model)
        val key = field(
            if (store.apiKey.isBlank()) getString(R.string.api_key) else getString(R.string.api_key_saved),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
        )
        root.addView(url); root.addView(model); root.addView(key)
        val onDevice = CheckBox(this).apply { text = getString(R.string.on_device_only); isChecked = store.onDeviceSpeechOnly }
        root.addView(onDevice)

        root.addView(title(getString(R.string.parent_keys)))
        root.addView(note(getString(R.string.parent_keys_note)))
        val keyBoxes = known.map { (fp, v) ->
            CheckBox(this).apply { text = getString(R.string.key_line, v.second, fp); isChecked = fp in trusted; tag = fp }
        }
        keyBoxes.forEach { root.addView(it) }

        root.addView(title(getString(R.string.parent_seeds)))
        val result = repo.load(trusted)
        val enabled = store.enabledSeeds
        val seedBoxes = result.accepted.map { s ->
            CheckBox(this).apply {
                text = getString(R.string.seed_line, s.icon, s.title, s.ageRange.min, s.ageRange.max, s.description)
                isChecked = s.id in enabled; tag = s.id
            }
        }
        seedBoxes.forEach { root.addView(it) }
        root.addView(button(getString(R.string.enable_for_age)) {
            val a = age.text.toString().toIntOrNull() ?: store.childAge
            result.accepted.forEachIndexed { i, s -> seedBoxes[i].isChecked = s.ageRange.fits(a) }
        })
        if (result.rejected.isNotEmpty()) {
            root.addView(note(getString(R.string.refused_header)))
            result.rejected.forEach { root.addView(note("• ${it.file}: ${it.reason}")) }
        }

        root.addView(title(getString(R.string.parent_topics)))
        val topics = note(store.topicsToday.joinToString("\n").ifBlank { getString(R.string.no_topics) })
        root.addView(topics)
        root.addView(button(getString(R.string.clear_topics)) {
            store.clearTopics(); topics.text = getString(R.string.no_topics)
        })

        root.addView(button(getString(R.string.save)) {
            val a = age.text.toString().toIntOrNull()
            val l = limit.text.toString().toIntOrNull()
            val u = url.text.toString().trim()
            when {
                a == null || !AgeFilter.isValidAge(a) -> { toast(getString(R.string.bad_age)); return@button }
                l == null || l !in 0..600 -> { toast(getString(R.string.bad_limit)); return@button }
                !LlmClient.isAllowedBaseUrl(u) -> { toast(getString(R.string.bad_url)); return@button }
            }
            store.childAge = a!!
            store.dailyLimitMinutes = l!!
            store.baseUrl = u
            store.model = model.text.toString().trim().ifBlank { LlmClient.DEFAULT_MODEL }
            val newKey = key.text.toString().trim()
            if (newKey.isNotEmpty()) store.apiKey = newKey
            key.setText("")
            store.onDeviceSpeechOnly = onDevice.isChecked
            store.trustedKeys = keyBoxes.filter { it.isChecked }.map { it.tag as String }.toSet()
            store.enabledSeeds = seedBoxes.filter { it.isChecked }.map { it.tag as String }.toSet()
            toast(getString(R.string.saved))
            showSettings()
        })
        root.addView(button(getString(R.string.forget_key)) { store.apiKey = ""; toast(getString(R.string.saved)); showSettings() })
        root.addView(button(getString(R.string.change_pin)) { showCreatePin() })
        root.addView(button(getString(R.string.done)) { finish() })
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
