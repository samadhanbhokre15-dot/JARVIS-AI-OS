package com.example.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var core: CoreView
    private lateinit var mic: MicView
    private lateinit var status: TextView
    private lateinit var dateView: TextView
    private lateinit var timeView: TextView
    private lateinit var chat: ChatPanel
    private val handler = Handler(Looper.getMainLooper())
    private val convo = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val now = Date()
            timeView.text = SimpleDateFormat("hh:mm:ss a", Locale.ENGLISH).format(now)
            dateView.text = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(now)
            handler.postDelayed(this, 1000)
        }
    }
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var hi = true
    private var active = false
    private var recActive = false
    private var visible = false
    private var freeTurn = false
    private val idle = "Tap to speak"
    private val cmd = Commands(this) { hi }
    private val stopWords = setOf(
        "stop", "stop listening", "bye", "bye bye", "goodbye", "exit", "quit", "ruko", "band karo",
        "स्टॉप", "बस", "बस करो", "रुको", "रुक जाओ", "रुक जा", "बंद करो", "बाय", "बाय बाय", "अलविदा"
    )

    private fun continuous() =
        getSharedPreferences("jarvis", MODE_PRIVATE).getBoolean("continuous", true)

    private fun isDeva(s: String) = s.any { it in '\u0900'..'\u097F' }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun setListening(on: Boolean) {
        core.listening = on
        mic.listening = on
    }

    private fun keepScreenOn(on: Boolean) {
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        chat = ChatPanel(this, { hi }) { handle(it, false) }
        val wide = resources.configuration.screenWidthDp >= 600
        val frame = FrameLayout(this).apply { setBackgroundColor(0xFF020A12.toInt()) }
        frame.addView(GridBg(this), FrameLayout.LayoutParams(-1, -1))
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(32), dp(16), dp(24))
        }
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))

        fun label(t: String, size: Float, color: Int) = TextView(this).apply {
            text = t; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        }
        fun chip(t: String) = label(t, 14f, 0xFF7DF9FF.toInt()).apply {
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), CYAN)
            }
        }

        dateView = label("", 14f, 0xFFB6DCEA.toInt())
        timeView = label("", 28f, CYAN).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.05f
            setShadowLayer(14f, 0f, 0f, CYAN)
        }
        root.addView(dateView)
        root.addView(timeView)

        core = CoreView(this).apply { setOnClickListener { onMicTap() } }
        root.addView(core, LinearLayout.LayoutParams(-1, dp(340)).apply { topMargin = dp(8) })

        if (wide) {
            root.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            chat.onFocus = { f -> core.visibility = if (f) View.GONE else View.VISIBLE }
            root.addView(chat, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(4) })
        }

        val setBtn = chip("Settings").apply {
            setOnClickListener {
                showSettings(this@MainActivity) { reply("Settings saved.") }
            }
        }
        val floatBtn = chip("Floating window").apply {
            setOnClickListener { toggleFloating() }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        row.addView(setBtn)
        row.addView(floatBtn, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) })
        root.addView(row, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })

        status = label(idle, 15f, 0xFF7DF9FF.toInt())
        root.addView(status, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })

        mic = MicView(this).apply { setOnClickListener { onMicTap() } }
        root.addView(mic, LinearLayout.LayoutParams(dp(84), dp(84)).apply { topMargin = dp(6) })

        if (wide) {
            val w = dp((resources.configuration.screenWidthDp * 0.28f).toInt().coerceIn(260, 380))
            val lp = FrameLayout.LayoutParams(w, -1)
            lp.leftMargin = dp(12)
            lp.topMargin = dp(28)
            lp.bottomMargin = dp(28)
            frame.addView(chat, lp)
        }
        setContentView(frame)

        tts = TextToSpeech(this) { s ->
            if (s == TextToSpeech.SUCCESS) {
                tts?.language = Locale("hi", "IN")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { resumeListening() }
                    override fun onError(utteranceId: String?) { resumeListening() }
                })
            }
        }
        handleLaunch(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) setIntent(intent)
        handleLaunch(intent)
    }

    private fun handleLaunch(i: Intent?) {
        if (i != null && i.getBooleanExtra("listen", false)) {
            i.removeExtra("listen")
            handler.postDelayed({
                freeTurn = true
                listen()
            }, 700)
        }
    }

    override fun onResume() {
        super.onResume()
        visible = true
        tick.run()
        if (active) resumeListening()
    }

    override fun onPause() {
        visible = false
        handler.removeCallbacks(tick)
        convo.removeCallbacksAndMessages(null)
        stopRecognizer()
        super.onPause()
    }

    private fun onMicTap() {
        if (tts?.isSpeaking == true) {
            tts?.stop()
            freeTurn = true
            listen()
        } else if (active || recActive) {
            endSession()
        } else {
            freeTurn = true
            listen()
        }
    }

    private fun stopRecognizer() {
        recognizer?.destroy()
        recognizer = null
        recActive = false
        setListening(false)
    }

    private fun endSession() {
        active = false
        freeTurn = false
        keepScreenOn(false)
        convo.removeCallbacksAndMessages(null)
        stopRecognizer()
        tts?.stop()
        status.text = idle
    }

    private fun resumeListening() {
        convo.postDelayed({
            if (active && continuous() && visible && !recActive && tts?.isSpeaking != true) {
                listen()
            } else if (!recActive) {
                status.text = idle
            }
        }, 600)
    }

    private fun toggleFloating() {
        if (FloatingService.running) {
            stopService(Intent(this, FloatingService::class.java))
            reply("Floating window closed.")
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            reply("Please allow 'Display over other apps' for Jarvis, then come back and tap Floating window again.")
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        startForegroundService(Intent(this, FloatingService::class.java))
        reply("Floating window is on. Press Home to see it.")
    }

    private fun reply(msg: String) {
        stopRecognizer()
        chat.add(msg, false)
        tts?.language = if (isDeva(msg)) Locale("hi", "IN") else Locale("en", "IN")
        val result = tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "j")
        if (result != TextToSpeech.SUCCESS) resumeListening()
    }

    private fun listen() {
        chat.clearInputFocus()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            active = false
            reply("Voice recognition is not available on this device.")
            return
        }
        stopRecognizer()
        active = continuous()
        keepScreenOn(active)
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() { setListening(false) }
            override fun onError(e: Int) {
                recActive = false
                setListening(false)
                if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    endSession()
                    status.text = "Microphone permission needed"
                    return
                }
                if (!active) {
                    status.text = "Didn't catch that, try again"
                    return
                }
                val quiet = e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    e == SpeechRecognizer.ERROR_NO_MATCH
                status.text = if (quiet) "Listening…" else "Reconnecting…"
                convo.postDelayed({
                    if (active && visible && !recActive && tts?.isSpeaking != true) listen()
                }, if (quiet) 400L else 3000L)
            }
            override fun onResults(r: Bundle?) {
                recActive = false
                setListening(false)
                status.text = idle
                val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t.isNullOrBlank()) resumeListening() else handle(t, true)
            }
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            .putExtra("android.speech.extra.ADDITIONAL_LANGUAGES", arrayOf("en-IN", "hi-IN"))
        recActive = true
        recognizer?.startListening(i)
        status.text = "Listening…"
        setListening(true)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == 1 && res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) listen()
    }

    // Returns the text without the leading "Jarvis", or null if it was not there.
    private fun afterWakeWord(text: String): String? {
        val words = text.trim().split(" ").filter { it.isNotBlank() }
        for (n in 0..1) {
            if (n < words.size && Sk.skeleton(words[n]) == "jrws") {
                return words.drop(n + 1).joinToString(" ")
            }
        }
        return null
    }

    private fun handle(text: String, voice: Boolean) {
        stopRecognizer()
        if (text.any { it.isLetter() }) hi = isDeva(text)
        val wake = afterWakeWord(text)
        val needsWake = voice && continuous() && !freeTurn
        freeTurn = false
        val body = wake ?: text
        val clean = body.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{M}\\p{N} ]"), "")
            .trim()
        if (clean in stopWords) {
            chat.add(text, true)
            endSession()
            reply(if (hi) "ठीक है, बंद कर रहा हूँ।" else "Okay, stopping.")
            return
        }
        val msg = cmd.route(body)
        if (msg != null) {
            chat.add(text, true)
            reply(msg)
            return
        }
        if (needsWake && wake == null) {
            status.text = "Say \"Jarvis\" first"
            resumeListening()
            return
        }
        chat.add(text, true)
        if (body.isBlank()) {
            reply(if (hi) "जी, बोलिए।" else "Yes, tell me.")
            freeTurn = true
        } else {
            askAi(body)
        }
    }

    private fun askAi(text: String) {
        status.text = "Thinking…"
        Ai.ask(this, text, hi) { ans ->
            status.text = idle
            reply(ans)
        }
    }

    override fun onDestroy() {
        convo.removeCallbacksAndMessages(null)
        stopRecognizer()
        tts?.shutdown()
        super.onDestroy()
    }
}
