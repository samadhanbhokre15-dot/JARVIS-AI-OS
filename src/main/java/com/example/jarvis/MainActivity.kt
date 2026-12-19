package com.example.jarvis

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val CYAN = 0xFF4FD8FF.toInt()

class CoreView(ctx: Context) : View(ctx) {
    var listening = false
        set(v) { field = v; invalidate() }
    private var angle = 0f
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = CYAN; strokeWidth = 3f
    }
    private val dash = Paint(line).apply {
        strokeWidth = 2f; pathEffect = DashPathEffect(floatArrayOf(10f, 16f), 0f)
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFBFF6FF.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 20000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { angle = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 12f
        c.drawCircle(cx, cy, r, line)
        c.save()
        c.rotate(angle, cx, cy)
        c.drawCircle(cx, cy, r * 0.88f, dash)
        c.drawCircle(cx + r * 0.88f, cy, 7f, dot)
        c.drawCircle(cx - r * 0.88f, cy, 5f, dot)
        c.restore()
        c.drawCircle(cx, cy, r * 0.62f, line)
        fill.color = if (listening) 0xFF0E6F8C.toInt() else 0xFF062A38.toInt()
        c.drawCircle(cx, cy, r * 0.5f, fill)
    }
}

class MainActivity : Activity() {
    private lateinit var core: CoreView
    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var scroll: ScrollView
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(0xFF020A12.toInt())
            setPadding(dp(20), dp(48), dp(20), dp(28))
        }
        fun label(t: String, size: Float, color: Int) = TextView(this).apply {
            text = t; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        }
        root.addView(label("JARVIS", 32f, CYAN).apply { letterSpacing = 0.3f })
        root.addView(label("AI CORE", 13f, 0xFF7DF9FF.toInt()).apply { letterSpacing = 0.4f })
        core = CoreView(this)
        root.addView(core, LinearLayout.LayoutParams(dp(260), dp(260)).apply { topMargin = dp(16) })

        scroll = ScrollView(this)
        logView = label("", 15f, 0xFFE6FBFF.toInt()).apply { gravity = Gravity.START }
        scroll.addView(logView)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(12) })

        status = label("बोलने के लिए बटन दबाएँ", 15f, 0xFF7DF9FF.toInt())
        root.addView(status)
        val mic = label("बोलें", 16f, CYAN).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF062A38.toInt())
                setStroke(dp(2), CYAN)
            }
            setOnClickListener { listen() }
        }
        root.addView(mic, LinearLayout.LayoutParams(dp(88), dp(88)).apply { topMargin = dp(10) })
        setContentView(root)

        tts = TextToSpeech(this) { s ->
            if (s == TextToSpeech.SUCCESS) tts?.language = Locale("hi", "IN")
        }
    }

    private fun log(line: String) {
        logView.append(line + "\n\n")
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun reply(msg: String) {
        log("जारविस: $msg")
        tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "j")
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            reply("इस फ़ोन में आवाज़ पहचानने की सुविधा नहीं मिली।")
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() { core.listening = false }
            override fun onError(e: Int) {
                core.listening = false
                status.text = "समझ नहीं आया, फिर से बोलें"
            }
            override fun onResults(r: Bundle?) {
                core.listening = false
                status.text = "बोलने के लिए बटन दबाएँ"
                val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t != null) handle(t)
            }
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        recognizer?.startListening(i)
        status.text = "सुन रहा हूँ…"
        core.listening = true
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) listen()
    }

    private fun has(t: String, vararg k: String) = k.any { t.contains(it) }

    private fun handle(text: String) {
        log("आप: $text")
        val t = text.lowercase(Locale.ROOT)
        val msg = when {
            has(t, "टॉर्च", "टार्च", "फ्लैशलाइट", "torch", "flashlight") -> torch(!has(t, "बंद", "off"))
            has(t, "खोल", "open") -> openApp(t)
            has(t, "आवाज", "वॉल्यूम", "volume") -> volume(has(t, "बढ", "up", "increase"))
            has(t, "समय", "टाइम", "time") ->
                "अभी " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date()) + " बजे हैं।"
            else -> "यह कमांड मुझे अभी समझ नहीं आई।"
        }
        reply(msg)
    }

    private fun torch(on: Boolean): String = try {
        val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.first {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        cm.setTorchMode(id, on)
        if (on) "टॉर्च चालू है।" else "टॉर्च बंद है।"
    } catch (e: Exception) {
        "टॉर्च नहीं चल पाई।"
    }

    private fun volume(up: Boolean): String {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
        return if (up) "आवाज़ बढ़ा दी।" else "आवाज़ कम कर दी।"
    }

    private fun openApp(t: String): String {
        val aliases = mapOf(
            "यूट्यूब" to "youtube", "क्रोम" to "chrome", "कैमरा" to "camera",
            "सेटिंग" to "settings", "गैलरी" to "gallery", "जीमेल" to "gmail",
            "मैप" to "maps", "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp",
            "कैलकुलेटर" to "calculator", "फोन" to "phone"
        )
        val key = aliases.entries.firstOrNull { t.contains(it.key) }?.value
            ?: t.replace("खोलो", "").replace("खोल", "").replace("open", "")
                .replace("जारविस", "").trim()
        if (key.isBlank()) return "कौन सा ऐप खोलूँ?"
        val pm = packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = pm.queryIntentActivities(main, 0).firstOrNull {
            it.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(key)
        } ?: return "$key नाम का ऐप नहीं मिला।"
        val launch = pm.getLaunchIntentForPackage(app.activityInfo.packageName)
            ?: return "यह ऐप खुल नहीं पाया।"
        startActivity(launch)
        return "$key खोल रहा हूँ।"
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}
