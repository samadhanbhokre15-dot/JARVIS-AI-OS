package com.example.jarvis

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Commands(private val a: Context, private val isHi: () -> Boolean) {
    private fun tr(hi: String, en: String) = if (isHi()) hi else en

    private fun has(t: String, vararg k: String) = k.any { t.contains(it) }

    fun route(text: String): String? {package com.example.jarvis

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Commands(private val a: Context, private val isHi: () -> Boolean) {
    private fun tr(hi: String, en: String) = if (isHi()) hi else en

    private fun has(t: String, vararg k: String) = k.any { t.contains(it) }

    fun route(text: String): String? {
        ScreenCommands.handle(a, text)?.let { return it }
        val t = text.lowercase(Locale.ROOT)
        val short = t.trim().split(" ").size <= 6
        if (!short) return null
        return when {
            has(t, "टॉर्च", "टार्च", "टोर्च", "फ्लैश", "फ़्लैश", "torch", "flash") ->
                torch(!has(t, "बंद", "बन्द", "बुझा", "ऑफ", "off"))
            has(t, "खोल", "ओपन", "लॉन्च", "open", "launch") -> openApp(t)
            has(t, "आवाज", "वॉल्यूम", "साउंड", "volume", "sound") ->
                volume(has(t, "बढ", "ज्यादा", "ज़्यादा", "तेज", "अप", "increase", "up", "louder"))
            has(t, "समय", "टाइम", "बजे", "time") -> {
                val now = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date())
                tr("अभी $now बजे हैं।", "It is $now now.")
            }
            else -> null
        }
    }

    fun torch(on: Boolean): String = try {
        val cm = a.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.first {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        cm.setTorchMode(id, on)
        if (on) tr("टॉर्च चालू है।", "Torch is on.") else tr("टॉर्च बंद है।", "Torch is off.")
    } catch (e: Exception) {
        tr("टॉर्च नहीं चल पाई।", "I could not use the torch.")
    }

    fun volume(up: Boolean): String {
        val am = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
        return if (up) tr("आवाज़ बढ़ा दी।", "Volume increased.") else tr("आवाज़ कम कर दी।", "Volume decreased.")
    }

    fun openApp(t: String): String {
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
        val pm = a.packageManager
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
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        a.startActivity(launch)
        return tr("$name खोल रहा हूँ।", "Opening $name.")
    }
}
        val t = text.lowercase(Locale.ROOT)
        val short = t.trim().split(" ").size <= 6
        if (!short) return null
        return when {
            has(t, "टॉर्च", "टार्च", "टोर्च", "फ्लैश", "फ़्लैश", "torch", "flash") ->
                torch(!has(t, "बंद", "बन्द", "बुझा", "ऑफ", "off"))
            has(t, "खोल", "ओपन", "लॉन्च", "open", "launch") -> openApp(t)
            has(t, "आवाज", "वॉल्यूम", "साउंड", "volume", "sound") ->
                volume(has(t, "बढ", "ज्यादा", "ज़्यादा", "तेज", "अप", "increase", "up", "louder"))
            has(t, "समय", "टाइम", "बजे", "time") -> {
                val now = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date())
                tr("अभी $now बजे हैं।", "It is $now now.")
            }
            else -> null
        }
    }

    fun torch(on: Boolean): String = try {
        val cm = a.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.first {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        cm.setTorchMode(id, on)
        if (on) tr("टॉर्च चालू है।", "Torch is on.") else tr("टॉर्च बंद है।", "Torch is off.")
    } catch (e: Exception) {
        tr("टॉर्च नहीं चल पाई।", "I could not use the torch.")
    }

    fun volume(up: Boolean): String {
        val am = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
        return if (up) tr("आवाज़ बढ़ा दी।", "Volume increased.") else tr("आवाज़ कम कर दी।", "Volume decreased.")
    }

    fun openApp(t: String): String {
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
        val pm = a.packageManager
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
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        a.startActivity(launch)
        return tr("$name खोल रहा हूँ।", "Opening $name.")
    }
}
