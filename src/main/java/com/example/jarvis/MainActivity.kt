package com.example.jarvis

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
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

        langBtn = label("भाषा: हिंदी", 14f, 0xFF7DF9FF.toInt()).apply {
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), CYAN)
            }
            setOnClickListener { switchLang() }
        }
        root.addView(langBtn, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })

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
        val msg = when {
            has(t, "टॉर्च", "टार्च", "टोर्च", "फ्लैश", "फ़्लैश", "लाइट", "torch", "flash") ->
                torch(!has(t, "बंद", "बन्द", "बुझा", "ऑफ", "off"))
            has(t, "खोल", "ओपन", "लॉन्च", "open", "launch") -> openApp(t)
            has(t, "आवाज", "वॉल्यूम", "साउंड", "volume", "sound") ->
                volume(has(t, "बढ", "ज्यादा", "ज़्यादा", "तेज", "अप", "increase", "up", "louder"))
            has(t, "समय", "टाइम", "बजे", "time") ->
                tr(
                    "अभी " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date()) + " बजे हैं।",
                    "It is " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date()) + " now."
                )
            else -> tr("यह कमांड मुझे अभी समझ नहीं आई।", "Sorry, I did not understand that command.")
        }
        reply(msg)
    }

    private fun torch(on: Boolean): String = try {
        val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.first {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        cm.setTorchMode(id, on)
        if (on) tr("टॉर्च चालू है।", "Torch is on.") else tr("टॉर्च बंद है।", "Torch is off.")
    } catch (e: Exception) {
        tr("टॉर्च नहीं चल पाई।", "I could not use the torch.")
    }

    private fun volume(up: Boolean): String {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
        return if (up) tr("आवाज़ बढ़ा दी।", "Volume increased.") else tr("आवाज़ कम कर दी।", "Volume decreased.")
    }

    private fun openApp(t: String): String {
        val aliases = mapOf(
            "यूट्यूब" to "youtube", "युटुब" to "youtube", "युट्यूब" to "youtube",
            "यू ट्यूब" to "youtube", "क्रोम" to "chrome", "कैमरा" to "camera",
            "सेटिंग" to "settings", "गैलरी" to "gallery", "जीमेल" to "gmail",
            "मैप" to "maps", "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp",
            "वाट्सएप" to "whatsapp", "वॉट्सएप" to "whatsapp",
            "कैलकुलेटर" to "calculator", "फोन" to "phone", "फेसबुक" to "facebook",
            "इंस्टाग्राम" to "instagram", "टेलीग्राम" to "telegram",
            "स्पॉटिफाई" to "spotify"
        )
        val stop = setOf(
            "खोलो", "खोल", "ओपन", "लॉन्च", "open", "launch", "please", "कृपया",
            "जारविस", "jarvis", "app", "ऐप", "एप"
        )
        val key = aliases.entries.firstOrNull { t.contains(it.key) }?.value
            ?: t.split(" ").filter { it.isNotBlank() && it !in stop }.joinToString(" ")
        if (key.isBlank()) return tr("कौन सा ऐप खोलूँ?", "Which app should I open?")
        val pm = packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(main, 0)
        var app = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(key)
        }
        val keySk = Sk.skeleton(key)
        if (app == null && keySk.length >= 2) {
            app = apps.firstOrNull { Sk.skeleton(it.loadLabel(pm).toString()) == keySk }
                ?: apps.filter { Sk.skeleton(it.loadLabel(pm).toString()).contains(keySk) }
                    .minByOrNull { Sk.skeleton(it.loadLabel(pm).toString()).length }
        }
        val found = app ?: return tr("$key नाम का ऐप नहीं मिला।", "I could not find an app named $key.")
        val name = found.loadLabel(pm).toString()
        val launch = pm.getLaunchIntentForPackage(found.activityInfo.packageName)
            ?: return tr("यह ऐप खुल नहीं पाया।", "That app could not be opened.")
        startActivity(launch)
        return tr("$name खोल रहा हूँ।", "Opening $name.")
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
