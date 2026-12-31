package com.example.jarvis

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

fun showSettings(a: Activity, onSaved: () -> Unit) {
    val d = a.resources.displayMetrics.density
    val box = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding((20 * d).toInt(), (12 * d).toInt(), (20 * d).toInt(), (4 * d).toInt())
    }

    fun label(t: String): TextView {
        val v = TextView(a)
        v.text = t
        v.textSize = 15f
        v.setPadding(0, (14 * d).toInt(), 0, (4 * d).toInt())
        box.addView(v)
        return v
    }

    fun field(h: String, value: String, secret: Boolean): EditText {
        val e = EditText(a)
        e.hint = h
        e.setText(value)
        e.inputType = InputType.TYPE_CLASS_TEXT or
            (if (secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_VARIATION_URI)
        box.addView(e)
        return e
    }

    label("API keys stay on this device only.")
    val saves = ArrayList<() -> Unit>()

    for (p in Ai.all) {
        label(p.label)
        val k = field(p.label + " API key", Ai.key(a, p.id), true)
        val m = field("model", Ai.model(a, p.id), false)
        saves.add { Ai.save(a, p.id, k.text.toString(), m.text.toString()) }
    }

    var first = Ai.first(a)
    val firstView = label("")
    fun refresh() {
        val name = Ai.all.firstOrNull { it.id == first }?.label ?: "Gemini"
        firstView.text = "Long questions go first to: $name (tap to change)"
    }
    refresh()
    firstView.setOnClickListener {
        first = if (first == "gemini") "groq" else "gemini"
        refresh()
    }

    val sp = a.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
    var cont = sp.getBoolean("continuous", true)
    val contView = label("")
    fun refreshCont() {
        val state = if (cont) "ON" else "OFF"
        contView.text = "Continuous conversation: $state (tap to change)"
    }
    refreshCont()
    contView.setOnClickListener {
        cont = !cont
        refreshCont()
    }

    val presets = listOf(
        Triple("OpenRouter", "https://openrouter.ai/api/v1/chat/completions", "openrouter/free"),
        Triple(
            "Cloudflare",
            "https://api.cloudflare.com/client/v4/accounts/ACCOUNT_ID/ai/v1/chat/completions",
            "@cf/openai/gpt-oss-20b"
        ),
        Triple("Z.AI", "https://api.z.ai/api/paas/v4/chat/completions", "glm-4.7-flash")
    )

    for (n in 1..Ai.SLOTS) {
        val id = "x$n"
        val head = label("Extra API $n (tap here to fill a preset)")
        val name = field("name", Ai.get(a, "name_$id"), false)
        val url = field("URL (https://…/chat/completions)", Ai.get(a, "url_$id"), false)
        val model = field("model", Ai.get(a, "model_$id"), false)
        val key = field("API key", Ai.key(a, id), true)
        var next = 0
        head.setOnClickListener {
            val pre = presets[next % presets.size]
            next++
            name.setText(pre.first)
            url.setText(pre.second)
            model.setText(pre.third)
        }
        saves.add {
            Ai.put(a, "name_$id", name.text.toString())
            Ai.put(a, "url_$id", url.text.toString())
            Ai.save(a, id, key.text.toString(), model.text.toString())
        }
    }

    AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setTitle("AI Settings")
        .setView(ScrollView(a).apply { addView(box) })
        .setPositiveButton("Save") { _, _ ->
            saves.forEach { it() }
            Ai.setFirst(a, first)
            sp.edit().putBoolean("continuous", cont).apply()
            onSaved()
        }
        .setNegativeButton("Cancel", null)
        .show()
}
