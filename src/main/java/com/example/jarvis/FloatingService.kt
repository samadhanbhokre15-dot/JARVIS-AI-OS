package com.example.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.math.abs

class FloatingService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var box: LinearLayout
    private lateinit var bubble: CoreView
    private lateinit var panel: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var lp: WindowManager.LayoutParams
    private lateinit var cmd: Commands
    private var tts: TextToSpeech? = null
    private var hi = true

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = notif()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
        if (!::box.isInitialized) buildUi()
        return START_NOT_STICKY
    }

    private fun notif(): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("jarvis_float", "Jarvis", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 5, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, "jarvis_float")
            .setContentTitle("Jarvis")
            .setContentText("तैरती खिड़की चालू है · Floating window is on")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun btn(t: String, onClick: () -> Unit): TextView {
        val v = TextView(this)
        v.text = t
        v.textSize = 13f
        v.setTextColor(0xFF7DF9FF.toInt())
        v.setPadding(dp(10), dp(8), dp(10), dp(8))
        v.setOnClickListener { onClick() }
        return v
    }

    private fun buildPanel(): LinearLayout {
        val p = LinearLayout(this)
        p.orientation = LinearLayout.VERTICAL
        p.setPadding(dp(12), dp(10), dp(12), dp(10))
        p.background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(0xF2030E16.toInt())
            setStroke(dp(1), 0xAA4FD8FF.toInt())
        }

        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = "JARVIS"
        title.textSize = 15f
        title.letterSpacing = 0.25f
        title.setTextColor(CYAN)
        head.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(btn("ऐप") { openJarvis(false) })
        head.addView(btn("—") { collapse() })
        head.addView(btn("✕") { stopSelf() })
        p.addView(head)

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        scroll = ScrollView(this)
        scroll.addView(list)
        p.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        input = EditText(this)
        input.hint = "यहाँ लिखिए · Type here"
        input.setHintTextColor(0x887DF9FF.toInt())
        input.setTextColor(0xFFE6FBFF.toInt())
        input.textSize = 14f
        input.setSingleLine()
        input.imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        input.setPadding(dp(10), dp(8), dp(10), dp(8))
        input.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), 0x664FD8FF)
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                send()
                true
            } else {
                false
            }
        }

        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(btn("भेजें") { send() })
        bar.addView(btn("माइक") { openJarvis(true) })
        val blp = LinearLayout.LayoutParams(-1, -2)
        blp.topMargin = dp(8)
        p.addView(bar, blp)
        return p
    }

    private fun buildUi() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        cmd = Commands(this) { hi }
        tts = TextToSpeech(this) { s ->
            if (s == TextToSpeech.SUCCESS) tts?.language = Locale("hi", "IN")
        }

        box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        bubble = CoreView(this)
        box.addView(bubble, LinearLayout.LayoutParams(dp(110), dp(110)))
        panel = buildPanel()
        panel.visibility = View.GONE
        val ph = minOf(dp(380), (resources.displayMetrics.heightPixels * 0.8f).toInt())
        box.addView(panel, LinearLayout.LayoutParams(dp(300), ph))

        lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = dp(16)
        lp.y = dp(120)
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE

        bubble.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0
            var sy = 0
            var tx = 0f
            var ty = 0f
            var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = lp.x
                        sy = lp.y
                        tx = e.rawX
                        ty = e.rawY
                        moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt()
                        val dy = (e.rawY - ty).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) moved = true
                        lp.x = sx + dx
                        lp.y = sy + dy
                        wm.updateViewLayout(box, lp)
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) expand()
                    }
                }
                return true
            }
        })

        try {
            wm.addView(box, lp)
            running = true
        } catch (e: Exception) {
            stopSelf()
        }
    }

    private fun expand() {
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        lp.x = lp.x.coerceIn(0, maxOf(0, w - dp(310)))
        lp.y = lp.y.coerceIn(0, maxOf(0, h - panel.layoutParams.height - dp(10)))
        bubble.visibility = View.GONE
        panel.visibility = View.VISIBLE
        lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        wm.updateViewLayout(box, lp)
    }

    private fun collapse() {
        hideKeyboard()
        panel.visibility = View.GONE
        bubble.visibility = View.VISIBLE
        lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        wm.updateViewLayout(box, lp)
    }

    private fun hideKeyboard() {
        val im = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        im.hideSoftInputFromWindow(input.windowToken, 0)
    }

    private fun openJarvis(listen: Boolean) {
        val i = Intent(this, MainActivity::class.java)
        i.putExtra("listen", listen)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        collapse()
    }

    private fun add(msg: String, user: Boolean): View {
        val tv = TextView(this)
        tv.text = msg
        tv.textSize = 14f
        tv.setTextColor(if (user) 0xFFE6FBFF.toInt() else 0xFF7DF9FF.toInt())
        tv.setPadding(dp(12), dp(8), dp(12), dp(8))
        tv.maxWidth = dp(240)
        tv.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(if (user) 0xFF0E3D4D.toInt() else 0xFF071A25.toInt())
            setStroke(dp(1), 0xFF12566A.toInt())
        }
        val p = LinearLayout.LayoutParams(-2, -2)
        p.gravity = if (user) Gravity.END else Gravity.START
        p.topMargin = dp(6)
        list.addView(tv, p)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        return tv
    }

    private fun say(msg: String) {
        add(msg, false)
        val deva = msg.any { it in '\u0900'..'\u097F' }
        tts?.language = if (deva) Locale("hi", "IN") else Locale("en", "IN")
        tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "f")
    }

    private fun send() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        input.setText("")
        if (t.any { it.isLetter() }) hi = t.any { it in '\u0900'..'\u097F' }
        add(t, true)
        val m = cmd.route(t)
        if (m != null) {
            say(m)
        } else {
            val wait = add(if (hi) "सोच रहा हूँ…" else "Thinking…", false)
            Ai.ask(this, t, hi) { ans ->
                list.removeView(wait)
                say(ans)
            }
        }
    }

    override fun onDestroy() {
        running = false
        if (::box.isInitialized) {
            try {
                wm.removeView(box)
            } catch (e: Exception) {
            }
        }
        tts?.shutdown()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var running = false
    }
}
