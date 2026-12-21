package com.example.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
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
    private lateinit var logBox: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var langBtn: TextView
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
    private var lang = "hi-IN"
    private val cmd = Commands(this) { lang == "hi-IN" }

    private fun tr(hi: String, en: String) = if (lang == "hi-IN") hi else en

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun setListening(on: Boolean) {
        core.listening = on
        mic.listening = on
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        scroll = ScrollView(this)
        logBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        scroll.addView(logBox)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(4) })

        langBtn = chip("भाषा: हिंदी").apply { setOnClickListener { switchLang() } }
        val setBtn = chip("सेटिंग").apply {
            setOnClickListener {
                showSettings(this@MainActivity) {
                    reply(tr("सेटिंग सेव हो गई।", "Settings saved."))
                }
            }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        row.addView(langBtn)
        row.addView(setBtn, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(10) })
        root.addView(row, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })

        status = label("बोलने के लिए बटन दबाएँ", 15f, 0xFF7DF9FF.toInt())
        root.addView(status, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })

        mic = MicView(this).apply { setOnClickListener { listen() } }
        root.addView(mic, LinearLayout.LayoutParams(dp(84), dp(84)).apply { topMargin = dp(6) })
        setContentView(frame)

        tts = TextToSpeech(this) { s ->
            if (s == TextToSpeech.SUCCESS) tts?.language = Locale("hi", "IN")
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

    private fun switchLang() {
        lang = if (lang == "hi-IN") "en-IN" else "hi-IN"
        langBtn.text = if (lang == "hi-IN") "भाषा: हिंदी" else "Language: English"
        tts?.language = if (lang == "hi-IN") Locale("hi", "IN") else Locale("en", "IN")
        status.text = tr("बोलने के लिए बटन दबाएँ", "Tap the button and speak")
    }

    private fun bubble(msg: String, user: Boolean) {
        val tv = TextView(this).apply {
            this.text = msg
            textSize = 15f
            setTextColor(if (user) 0xFFE6FBFF.toInt() else 0xFF7DF9FF.toInt())
            setPadding(dp(14), dp(9), dp(14), dp(9))
            maxWidth = (resources.displayMetrics.widthPixels * 0.7f).toInt()
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(if (user) 0xFF0E3D4D.toInt() else 0xFF071A25.toInt())
                setStroke(dp(1), 0xFF12566A.toInt())
            }
        }
        val lp = LinearLayout.LayoutParams(-2, -2)
        lp.gravity = if (user) Gravity.END else Gravity.START
        lp.topMargin = dp(8)
        logBox.addView(tv, lp)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun reply(msg: String) {
        bubble(msg, false)
        tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            reply(tr("इस फ़ोन में आवाज़ पहचानने की सुविधा नहीं मिली।", "Voice recognition is not available on this device."))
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
                status.text = tr("समझ नहीं आया, फिर से बोलें", "Did not catch that, try again")
            }
            override fun onResults(r: Bundle?) {
                setListening(false)
                status.text = tr("बोलने के लिए बटन दबाएँ", "Tap the button and speak")
                val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t != null) handle(t)
            }
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            .putExtra("android.speech.extra.ADDITIONAL_LANGUAGES", arrayOf("en-IN", "hi-IN"))
        recognizer?.startListening(i)
        status.text = tr("सुन रहा हूँ…", "Listening…")
        setListening(true)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) listen()
    }

    private fun has(t: String, vararg k: String) = k.any { t.contains(it) }

    private fun handle(text: String) {
        bubble(text, true)
        val t = text.lowercase(Locale.ROOT)
        val short = t.trim().split(" ").size <= 6
        val msg: String? = when {
            short && has(t, "टॉर्च", "टार्च", "टोर्च", "फ्लैश", "फ़्लैश", "torch", "flash") ->
                cmd.torch(!has(t, "बंद", "बन्द", "बुझा", "ऑफ", "off"))
            short && has(t, "खोल", "ओपन", "लॉन्च", "open", "launch") -> cmd.openApp(t)
            short && has(t, "आवाज", "वॉल्यूम", "साउंड", "volume", "sound") ->
                cmd.volume(has(t, "बढ", "ज्यादा", "ज़्यादा", "तेज", "अप", "increase", "up", "louder"))
            short && has(t, "समय", "टाइम", "बजे", "time") ->
                tr(
                    "अभी " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date()) + " बजे हैं।",
                    "It is " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date()) + " now."
                )
            else -> null
        }
        if (msg != null) reply(msg) else askAi(text)
    }

    private fun askAi(text: String) {
        status.text = tr("सोच रहा हूँ…", "Thinking…")
        Ai.ask(this, text, lang == "hi-IN") { ans ->
            status.text = tr("बोलने के लिए बटन दबाएँ", "Tap the button and speak")
            reply(ans)
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
