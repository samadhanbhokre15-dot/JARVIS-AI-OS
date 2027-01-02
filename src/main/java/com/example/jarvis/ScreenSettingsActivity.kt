package com.example.jarvis

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView

class ScreenSettingsActivity : Activity() {
    // "Select all" skips mail and SMS apps: tick those one by one if you really want them.
    private val personal = listOf("mms", "messaging", "messages", "sms", "mail", "android.gm", "outlook")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 64, 32, 64)
        }
        box.addView(Button(this).apply {
            text = "Open Accessibility Settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })

        val prefs = getSharedPreferences(ScreenControlService.PREFS, MODE_PRIVATE)
        val allowed = prefs.getStringSet(ScreenControlService.KEY, emptySet())!!.toMutableSet()
        val boxes = LinkedHashMap<String, CheckBox>()
        box.addView(Button(this).apply {
            text = "Select all"
            setOnClickListener {
                boxes.forEach { (pkg, check) ->
                    if (personal.none { it in pkg }) check.isChecked = true
                }
            }
        })
        box.addView(Button(this).apply {
            text = "Clear all"
            setOnClickListener { boxes.values.forEach { it.isChecked = false } }
        })

        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName && !ScreenControlService.isBlocked(this, it.first) }
            .sortedBy { it.second.lowercase() }
            .forEach { (pkg, name) ->
                val check = CheckBox(this).apply {
                    text = name
                    textSize = 18f
                    isChecked = pkg in allowed
                    setOnCheckedChangeListener { _, on ->
                        if (on) allowed.add(pkg) else allowed.remove(pkg)
                        prefs.edit().putStringSet(ScreenControlService.KEY, HashSet(allowed)).apply()
                    }
                }
                boxes[pkg] = check
                box.addView(check)
            }
        setContentView(ScrollView(this).apply { addView(box) })
    }
}
