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
    private val tick = object : Runnable {
        override fun run() {
            val now = Date()
            timeView.text = SimpleDateFormat("hh:mm:ss a", Locale.ENGLISH).format(now)
            dateView.text = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("hi", "IN")).format(now)
            handler.postDelayed(this, 1000)
        }
    }
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var hi = true
    private val idle = "बोलने के लिए दबाएँ · Tap to speak"
    private val cmd = Commands(this) { hi }

    private fun tr(h: String, e: String) = if (hi) h else e

    private fun isDeva(s: String) = s.any { it in '\u0900'..'\u097F' }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun setListening(on: Boolean) {
        core.listening = on
        mic.listening = on
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        chat = ChatPanel(this, { hi }) { handle(it) }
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

        core = CoreView(this).apply { setOnClickListener { listen() } }
        root.addView(core, LinearLayout.LayoutParams(-1, dp(340)).apply { topMargin = dp(8) })

        if (wide) {
            root.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            chat.onFocus = { f -> core.visibility = if (f) View.GONE else View.VISIBLE }
            root.addView(chat, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(4) })
        }

        val setBtn = chip("सेटिंग / Settings").apply {
            setOnClickListener {
                showSettings(this@MainActivity) {
                    reply(tr("सेटिंग सेव हो गई।", "Settings saved."))
                }
            }
        }
        val floatBtn = chip("फ्लोटिंग / Floating").apply {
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

        mic = MicView(this).apply { setOnClickListener { listen() } }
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
            if (s == TextToSpeech.SUCCESS) tts?.language = Locale("hi", "IN")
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
            handler.postDelayed({ listen() }, 700)
        }
    }

    override fun onResume() {
        super.onResume()
        tick.run()
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun toggleFloating() {
        if (FloatingService.running) {
            stopService(Intent(this, FloatingService::class.java))
            reply(tr("तैरती खिड़की बंद हो गई।", "Floating window closed."))
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            reply(
                tr(
                    "पहले Jarvis को 'दूसरी ऐप्स के ऊपर दिखाएँ' की अनुमति दीजिए, फिर वापस आकर यह बटन दोबारा दबाइए।",
                    "Please allow 'Display over other apps' for Jarvis, then come back and tap this again."
                )
            )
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
        reply(tr("तैरती खिड़की चालू है। होम बटन दबाकर देखिए।", "Floating window is on. Press Home to see it."))
    }

    private fun reply(msg: String) {
        chat.add(msg, false)
        tts?.language = if (isDeva(msg)) Locale("hi", "IN") else Locale("en", "IN")
        tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    private fun listen() {
        chat.clearInputFocus()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            reply("इस फ़ोन में आवाज़ पहचानने की सुविधा नहीं मिली। Voice recognition is not available.")
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() { setListening(false) }
            override fun onError(e: Int) {
                setListening(false)
                status.text = "समझ नहीं आया · Try again"
            }
            override fun onResults(r: Bundle?) {
                setListening(false)
                status.text = idle
                val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t != null) handle(t)
            }
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            .putExtra("android.speech.extra.ADDITIONAL_LANGUAGES", arrayOf("en-IN", "hi-IN"))
        recognizer?.startListening(i)
        status.text = "सुन रहा हूँ… · Listening…"
        setListening(true)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == 1 && res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) listen()
    }

    private fun handle(text: String) {
        if (text.any { it.isLetter() }) hi = isDeva(text)
        chat.add(text, true)
        val msg = cmd.route(text)
        if (msg != null) reply(msg) else askAi(text)
    }

    private fun askAi(text: String) {
        status.text = "सोच रहा हूँ… · Thinking…"
        Ai.ask(this, text, hi) { ans ->
            status.text = idle
            reply(ans)
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
