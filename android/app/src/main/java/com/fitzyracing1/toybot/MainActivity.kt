package com.fitzyracing1.toybot

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.widget.Button
import android.widget.GridLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.fitzyracing1.toybot.core.AgeFilter
import com.fitzyracing1.toybot.core.InputFilter
import com.fitzyracing1.toybot.core.LlmClient
import com.fitzyracing1.toybot.core.OutputFilter
import com.fitzyracing1.toybot.core.PromptBuilder
import com.fitzyracing1.toybot.core.Seed
import com.fitzyracing1.toybot.core.Usage
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

/** Kid mode: pick an activity, hold the big button, talk, hear the answer. */
class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private lateinit var store: Store
    private lateinit var bubble: TextView
    private lateinit var talk: Button
    private lateinit var grid: GridLayout
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var seeds: List<Seed> = emptyList()
    private var current: Seed? = null
    private val history = ArrayDeque<LlmClient.Turn>()
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var resumedAt = 0L
    private var busy = false

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) say(getString(R.string.need_mic))
    }

    private val tick = object : Runnable {
        override fun run() {
            flushUsage()
            updateTimeState()
            main.postDelayed(this, 30_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = Store(this)
        bubble = findViewById(R.id.bubble)
        talk = findViewById(R.id.talk)
        grid = findViewById(R.id.seed_grid)
        findViewById<Button>(R.id.grown_ups).setOnClickListener {
            startActivity(Intent(this, ParentActivity::class.java))
        }
        setupTalkButton()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        tts?.language = Locale.US
        tts?.setSpeechRate(0.9f)
        tts?.setPitch(1.15f)
    }

    override fun onResume() {
        super.onResume()
        resumedAt = SystemClock.elapsedRealtime()
        loadSeeds()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
        updateTimeState()
        main.postDelayed(tick, 30_000)
    }

    override fun onPause() {
        super.onPause()
        main.removeCallbacks(tick)
        flushUsage()
        recognizer?.cancel()
        tts?.stop()
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        io.shutdownNow()
        super.onDestroy()
    }

    private fun flushUsage() {
        val now = SystemClock.elapsedRealtime()
        if (resumedAt > 0) store.usedSecondsToday = store.usedSecondsToday + (now - resumedAt) / 1000
        resumedAt = now
    }

    private fun timeIsUp() = Usage.isOver(store.dailyLimitMinutes, store.usedSecondsToday)

    private fun updateTimeState() {
        val up = timeIsUp()
        talk.isEnabled = !up && current != null
        if (up) bubble.text = getString(R.string.time_up)
    }

    private fun loadSeeds() {
        val repo = SeedRepository(this)
        val result = repo.load(repo.trusted(store))
        seeds = AgeFilter.visible(result.accepted, store.childAge, store.enabledSeeds)
        if (current != null && seeds.none { it.id == current?.id }) current = null
        grid.removeAllViews()
        for (s in seeds) {
            val b = Button(this).apply {
                text = getString(R.string.seed_button, s.icon, s.title)
                textSize = 20f
                isAllCaps = false
                minHeight = (110 * resources.displayMetrics.density).toInt()
                background = GradientDrawable().apply {
                    cornerRadius = 36f
                    setColor(if (s.id == selectedId()) Color.parseColor("#FFD54F") else Color.parseColor("#E3F2FD"))
                }
                setOnClickListener { pick(s) }
            }
            grid.addView(b, GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(12, 12, 12, 12)
            })
        }
        if (seeds.isEmpty()) bubble.text = getString(R.string.not_set_up)
        else if (current == null) bubble.text = getString(R.string.pick_one)
        talk.isEnabled = current != null && !timeIsUp()
    }

    private fun selectedId(): String? = current?.id

    private fun pick(s: Seed) {
        current = s
        history.clear()
        loadSeeds()
        say(getString(R.string.lets_play, s.title))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTalkButton() {
        talk.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { startListening(); true }
                MotionEvent.ACTION_UP -> { recognizer?.stopListening(); v.performClick(); true }
                MotionEvent.ACTION_CANCEL -> { recognizer?.stopListening(); true }
                else -> false
            }
        }
        talk.setOnClickListener { /* push-to-talk is handled on touch */ }
    }

    private fun startListening() {
        if (busy || current == null || timeIsUp()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            askMic.launch(Manifest.permission.RECORD_AUDIO); return
        }
        tts?.stop()
        val r = recognizer ?: createRecognizer() ?: return
        recognizer = r
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        bubble.text = getString(R.string.listening)
        r.startListening(intent)
    }

    /** Prefers on-device recognition. With "on-device speech only" on (the default), never falls back to a cloud recognizer. */
    private fun createRecognizer(): SpeechRecognizer? {
        val onDevice = Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        val r = when {
            onDevice -> SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            store.onDeviceSpeechOnly -> { say(getString(R.string.no_on_device_speech)); return null }
            SpeechRecognizer.isRecognitionAvailable(this) -> SpeechRecognizer.createSpeechRecognizer(this)
            else -> { say(getString(R.string.no_speech)); return null }
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                handleChild(text)
            }
            override fun onError(error: Int) {
                bubble.text = getString(R.string.didnt_hear)
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        return r
    }

    private fun handleChild(raw: String) {
        val seed = current ?: return
        if (timeIsUp()) { updateTimeState(); say(getString(R.string.time_up)); return }
        when (val input = InputFilter.check(raw)) {
            is InputFilter.Result.Blocked -> say(input.reply) // never sent anywhere, never logged
            is InputFilter.Result.Allowed -> {
                store.addTopic(Usage.topicLine(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), seed.title, input.text))
                if (store.apiKey.isBlank()) { say(getString(R.string.no_key)); return }
                busy = true
                bubble.text = getString(R.string.thinking)
                val client = LlmClient(store.baseUrl, store.model, store.apiKey)
                val system = PromptBuilder.systemPrompt(seed, store.childAge)
                val past = history.toList()
                io.execute {
                    val reply = try {
                        client.chat(system, past, input.text)
                    } catch (e: Exception) {
                        null
                    }
                    main.post {
                        busy = false
                        if (reply == null) { say(getString(R.string.cant_reach)); return@post }
                        when (val out = OutputFilter.check(reply)) {
                            is OutputFilter.Result.Allowed -> {
                                remember(LlmClient.Turn("user", input.text), LlmClient.Turn("assistant", out.text))
                                say(out.text)
                            }
                            is OutputFilter.Result.Blocked -> say(out.reply)
                        }
                    }
                }
            }
        }
    }

    /** Short memory for this session only (RAM, cleared when the activity changes or the app closes). */
    private fun remember(vararg turns: LlmClient.Turn) {
        turns.forEach { history.addLast(it) }
        while (history.size > 6) history.removeFirst()
    }

    private fun say(text: String) {
        bubble.text = text
        bubble.gravity = Gravity.CENTER
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "toybot")
    }
}
