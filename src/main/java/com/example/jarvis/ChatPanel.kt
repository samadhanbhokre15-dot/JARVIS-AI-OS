package com.example.jarvis

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class ChatPanel(private val a: Activity, private val isHi: () -> Boolean) : LinearLayout(a) {
    private val list = LinearLayout(a)
    private val scroll = ScrollView(a)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun tr(hi: String, en: String) = if (isHi()) hi else en

    private fun action(t: String, onClick: () -> Unit) = TextView(a).apply {
        text = t
        textSize = 12f
        setTextColor(0xFF7DF9FF.toInt())
        setPadding(dp(10), dp(8), dp(10), dp(8))
        setOnClickListener { onClick() }
    }

    init {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(0xB3030E16.toInt())
            setStroke(dp(1), 0x664FD8FF)
        }
        list.orientation = LinearLayout.VERTICAL
        scroll.addView(list)

        val head = LinearLayout(a)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(a)
        title.text = tr("बातचीत", "Chat")
        title.textSize = 16f
        title.setTextColor(0xFF7DF9FF.toInt())
        head.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(action(tr("सब मिटाएँ", "Clear all")) { list.removeAllViews() })
        addView(head)

        val lp = LinearLayout.LayoutParams(-1, 0, 1f)
        lp.topMargin = dp(8)
        addView(scroll, lp)
    }

    private fun copy(t: String) {
        val cm = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("jarvis", t))
        Toast.makeText(a, tr("कॉपी हो गया", "Copied"), Toast.LENGTH_SHORT).show()
    }

    fun add(msg: String, user: Boolean) {
        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(12), dp(8), dp(12), dp(2))
        card.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (user) 0xFF0E3D4D.toInt() else 0xFF071A25.toInt())
            setStroke(dp(1), 0xFF12566A.toInt())
        }
        val tv = TextView(a)
        tv.text = msg
        tv.textSize = 15f
        tv.setTextColor(if (user) 0xFFE6FBFF.toInt() else 0xFF7DF9FF.toInt())
        card.addView(tv)

        val row = LinearLayout(a)
        row.gravity = Gravity.END
        row.addView(action(tr("कॉपी", "Copy")) { copy(msg) })
        row.addView(action(tr("मिटाएँ", "Delete")) { list.removeView(card) })
        card.addView(row)

        val lp = LinearLayout.LayoutParams(-2, -2)
        lp.gravity = if (user) Gravity.END else Gravity.START
        lp.topMargin = dp(8)
        list.addView(card, lp)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
}
