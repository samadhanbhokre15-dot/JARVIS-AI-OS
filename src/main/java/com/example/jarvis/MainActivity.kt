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
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

const val CYAN = 0xFF4FD8FF.toInt()

class GridBg(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F3A4F.toInt() }
    override fun onDraw(c: Canvas) {
        val step = 24f * resources.displayMetrics.density
        var y = step / 2
        while (y < height) {
            var x = step / 2
            while (x < width) {
                c.drawCircle(x, y, 1.6f, p)
                x += step
            }
            y += step
        }
    }
}

class CoreView(ctx: Context) : View(ctx) {
    var listening = false
        set(v) { field = v; invalidate() }
    private var phase = 0f
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val oval = RectF()
    private val dotted = DashPathEffect(floatArrayOf(2f, 9f), 0f)
    private val orbits = arrayOf(
        floatArrayOf(1.55f, 0.46f, -18f, 1f),
        floatArrayOf(1.40f, 0.66f, 22f, -1f),
        floatArrayOf(1.50f, 0.20f, 0f, 2f)
    )
    private val dots = java.util.Random(7).let { rnd ->
        List(18) { floatArrayOf((rnd.nextFloat() - 0.5f) * 2.4f, rnd.nextFloat() * 6.2832f) }
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 24000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { phase = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun node(c: Canvas, x: Float, y: Float, big: Boolean) {
        fillP.color = 0xFFEAFBFF.toInt()
        fillP.setShadowLayer(16f, 0f, 0f, CYAN)
        c.drawCircle(x, y, if (big) 6f else 4f, fillP)
        fillP.clearShadowLayer()
    }

    private fun drawNodes(c: Canvas, cx: Float, cy: Float, r: Float, t: Float, front: Boolean) {
        for (i in orbits.indices) {
            val o = orbits[i]
            c.save()
            c.rotate(o[2], cx, cy)
            for (j in 0..1) {
                val a = t * o[3] + j * 3.1415927f + i
                if ((sin(a) > 0f) == front) {
                    node(c, cx + r * o[0] * cos(a), cy + r * o[1] * sin(a), j == 0)
                }
            }
            c.restore()
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h * 0.46f
        val r = minOf(w, h * 0.9f) * 0.30f
        val t = phase * 6.2831855f
        val pulse = if (listening) 0.5f + 0.5f * sin(t * 24f) else 0f

        line.pathEffect = dotted
        line.strokeCap = Paint.Cap.ROUND
        line.strokeWidth = 3f
        line.color = 0x994FD8FF.toInt()
        line.clearShadowLayer()
        for (i in 0..2) {
            val rx = r * (1.3f - i * 0.25f)
            val cyp = cy + r * 0.98f
            oval.set(cx - rx, cyp - rx * 0.12f, cx + rx, cyp + rx * 0.12f)
            c.drawOval(oval, line)
        }
        line.pathEffect = null

        for (o in orbits) {
            c.save()
            c.rotate(o[2], cx, cy)
            line.color = 0x8035A0C8.toInt()
            line.strokeWidth = 1.5f
            oval.set(cx - r * o[0], cy - r * o[1], cx + r * o[0], cy + r * o[1])
            c.drawOval(oval, line)
            c.restore()
        }
        drawNodes(c, cx, cy, r, t, false)

        fillP.shader = RadialGradient(
            cx - r * 0.3f, cy - r * 0.3f, r * 1.4f,
            intArrayOf(if (listening) 0xFF11607D.toInt() else 0xFF0B3A52.toInt(), 0xFF04121C.toInt()),
            null, Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, r, fillP)
        fillP.shader = null

        line.strokeWidth = 1.2f
        for (k in -2..2) {
            val off = k * r * 0.36f
            val rx = sqrt(r * r - off * off)
            line.color = 0x594FD8FF.toInt()
            oval.set(cx - rx, cy + off - rx * 0.22f, cx + rx, cy + off + rx * 0.22f)
            c.drawOval(oval, line)
        }
        for (k in 0..5) {
            val a = t + k * 0.5235988f
            val cs = abs(cos(a))
            line.color = CYAN
            line.alpha = (50 + 90 * cs).toInt()
            oval.set(cx - r * cs, cy - r, cx + r * cs, cy + r)
            c.drawOval(oval, line)
        }

        fillP.color = 0xFFBFF6FF.toInt()
        for (d in dots) {
            val lat = d[0]
            val lon = d[1] + t
            val z = cos(lon) * cos(lat)
            if (z > 0f) {
                c.drawCircle(cx + r * cos(lat) * sin(lon), cy + r * sin(lat), 1.5f + 2f * z, fillP)
            }
        }

        line.color = CYAN
        line.strokeWidth = 3f
        line.setShadowLayer(20f + 14f * pulse, 0f, 0f, CYAN)
        c.drawCircle(cx, cy, r, line)
        line.clearShadowLayer()
        if (listening) {
            line.color = 0x884FD8FF.toInt()
            line.strokeWidth = 2f
            c.drawCircle(cx, cy, r * (1.06f + 0.08f * pulse), line)
        }

        txt.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        txt.textSize = r * 0.34f
        txt.letterSpacing = 0.22f
        txt.color = 0xFF4FE8FF.toInt()
        txt.setShadowLayer(18f, 0f, 0f, CYAN)
        c.drawText("JARVIS", cx + txt.textSize * 0.11f, cy + txt.textSize * 0.12f, txt)
        txt.clearShadowLayer()
        txt.typeface = Typeface.DEFAULT
        txt.textSize = r * 0.12f
        txt.letterSpacing = 0.5f
        txt.color = 0xFF9DEBFF.toInt()
        c.drawText("AI CORE", cx + txt.textSize * 0.25f, cy + r * 0.3f, txt)

        drawNodes(c, cx, cy, r, t, true)
    }
}

class MicView(ctx: Context) : View(ctx) {
    var listening = false
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 5f; color = CYAN
    }
    private val f = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 14f
        val pulse = if (listening) 0.5f + 0.5f * sin(System.currentTimeMillis() / 200.0).toFloat() else 0f
        f.color = if (listening) 0xFF0E6F8C.toInt() else 0xFF062A38.toInt()
        c.drawCircle(cx, cy, r, f)
        p.setShadowLayer(14f + 12f * pulse, 0f, 0f, CYAN)
        c.drawCircle(cx, cy, r, p)
        val s = r * 0.5f
        rect.set(cx - s * 0.34f, cy - s * 1.0f, cx + s * 0.34f, cy + s * 0.25f)
        c.drawRoundRect(rect, s * 0.34f, s * 0.34f, p)
        rect.set(cx - s * 0.7f, cy - s * 0.6f, cx + s * 0.7f, cy + s * 0.75f)
        c.drawArc(rect, 0f, 180f, false, p)
        c.drawLine(cx, cy + s * 0.75f, cx, cy + s * 1.1f, p)
        c.drawLine(cx - s * 0.35f, cy + s * 1.1f, cx + s * 0.35f, cy + s * 1.1f, p)
        if (listening) postInvalidateOnAnimation()
    }
}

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

    private val devaMap = mapOf(
        'क' to "k", 'ख' to "k", 'ग' to "g", 'घ' to "g", 'ङ' to "n",
        'च' to "k", 'छ' to "k", 'ज' to "j", 'झ' to "j", 'ञ' to "n",
        'ट' to "t", 'ठ' to "t", 'ड' to "d", 'ढ' to "d", 'ण' to "n",
        'त' to "t", 'थ' to "t", 'द' to "d", 'ध' to "d", 'न' to "n",
        'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "b", 'म' to "m",
        'र' to "r", 'ल' to "l", 'व' to "w", 'श' to "s", 'ष' to "s", 'स' to "s",
        'ं' to "n",
        '\u0958' to "k", '\u0959' to "k", '\u095A' to "g", '\u095B' to "j",
        '\u095C' to "d", '\u095D' to "d", '\u095E' to "f"
    )

    private fun skeleton(s: String): String {
        val low = s.lowercase(Locale.ROOT).replace("ph", "f").replace("x", "ks")
        val sb = StringBuilder()
        for (ch in low) {
            val m: String? = when {
                ch in 'a'..'z' -> when (ch) {
                    'a', 'e', 'i', 'o', 'u', 'y', 'h' -> null
                    'c', 'q' -> "k"
                    'v' -> "w"
                    'z' -> "j"
                    else -> ch.toString()
                }
                else -> devaMap[ch]
            }
            if (m != null) sb.append(m)
        }
        return sb.toString().replace(Regex("(.)\\1+"), "\$1")
    }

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
        logBox.addView(
            tv,
            LinearLayout.LayoutParams(-2, -2).apply {
                gravity = if (user) Gravity.END else Gravity.START
                topMargin = dp(8)
            }
        )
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
            ?: t.
