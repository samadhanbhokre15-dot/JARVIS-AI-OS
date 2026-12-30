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
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName && !ScreenControlService.isBlocked(this, it.first) }
            .sortedBy { it.second.lowercase() }
            .forEach { (pkg, name) ->
                box.addView(CheckBox(this).apply {
                    text = name
                    textSize = 18f
                    isChecked = pkg in allowed
                    setOnCheckedChangeListener { _, on ->
                        if (on) allowed.add(pkg) else allowed.remove(pkg)
                        prefs.edit().putStringSet(ScreenControlService.KEY, HashSet(allowed)).apply()
                    }
                })
            }
        setContentView(ScrollView(this).apply { addView(box) })
    }
}
