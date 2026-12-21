package com.example.jarvis

import android.app.Activity
import android.app.AlertDialog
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
    box.addView(TextView(a).apply {
        text = "API key सिर्फ़ इसी डिवाइस में रहती है।"
        textSize = 13f
    })
    val keys = HashMap<String, EditText>()
    val models = HashMap<String, EditText>()
    for (p in Ai.all) {
        box.addView(TextView(a).apply {
            text = p.label
            textSize = 16f
            setPadding(0, (14 * d).toInt(), 0, 0)
        })
        val k = EditText(a).apply {
            hint = p.label + " API key"
            setText(Ai.key(a, p.id))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine()
        }
        val m = EditText(a).apply {
            hint = "model: " + p.defModel
            setText(Ai.model(a, p.id))
            setSingleLine()
        }
        keys[p.id] = k
        models[p.id] = m
        box.addView(k)
        box.addView(m)
    }
    var first = Ai.first(a)
    val firstView = TextView(a).apply {
        textSize = 15f
        setPadding(0, (16 * d).toInt(), 0, (6 * d).toInt())
    }
    fun refresh() {
        val name = Ai.all.first { it.id == first }.label
        firstView.text = "लंबे सवालों में पहले: $name (बदलने के लिए टैप करें)"
    }
    refresh()
    firstView.setOnClickListener {
        val i = Ai.all.indexOfFirst { it.id == first }
        first = Ai.all[(i + 1) % Ai.all.size].id
        refresh()
    }
    box.addView(firstView)

    AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setTitle("AI सेटिंग")
        .setView(ScrollView(a).apply { addView(box) })
        .setPositiveButton("सेव") { _, _ ->
            for (p in Ai.all) {
                Ai.save(a, p.id, keys[p.id]!!.text.toString(), models[p.id]!!.text.toString())
            }
            Ai.setFirst(a, first)
            onSaved()
        }
        .setNegativeButton("रद्द", null)
        .show()
}
