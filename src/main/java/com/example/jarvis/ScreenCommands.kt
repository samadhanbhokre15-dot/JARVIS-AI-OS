package com.example.jarvis

import android.content.Context
import android.content.Intent

/** Returns a reply if the text is a screen command, otherwise null. */
object ScreenCommands {
    private val tap = Regex("^(?:tap|click|टैप|क्लिक)\\s+(?:on\\s+)?(.+)$", RegexOption.IGNORE_CASE)
    private val tapHi = Regex("^(.+?)\\s+(?:पर\\s+)?(?:टैप|क्लिक|दबाओ)(?:\\s+करो)?$")
    private val type = Regex("^(?:type|टाइप)\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val agent = Regex("^(?:agent|एजेंट)\\s+(.+)$", RegexOption.IGNORE_CASE)

    fun handle(context: Context, input: String): String? {
        val text = input.trim().trimEnd('.', '।', '!', '?')
        val low = text.lowercase()
        val yes = low in setOf("yes", "haan", "han", "हाँ", "हां")
        val no = low in setOf("no", "nahi", "cancel", "नहीं", "रद्द")

        if (Agent.running) {
            if (low in setOf("stop", "ruko", "रुको", "बंद करो")) return Agent.stop()
            if (Agent.waiting && yes) return Agent.confirm()
            if (Agent.waiting && no) return Agent.stop()
        }
        agent.find(text)?.let { return Agent.start(context, it.groupValues[1]) }

        if (low in setOf("screen settings", "screen setting", "स्क्रीन सेटिंग", "स्क्रीन सेटिंग्स")) {
            context.startActivity(Intent(context, ScreenSettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Screen settings खोल रहा हूँ।"
        }

        val service = ScreenControlService.instance
        if (service?.hasPending() == true) {
            if (yes) return service.confirm()
            service.clearPending()
            if (no) return "ठीक है, रद्द कर दिया।"
        }

        val action: (ScreenControlService) -> String = when {
            low in setOf("scroll down", "स्क्रॉल डाउन", "नीचे स्क्रॉल करो") -> { s -> s.scroll(true) }
            low in setOf("scroll up", "स्क्रॉल अप", "ऊपर स्क्रॉल करो") -> { s -> s.scroll(false) }
            low in setOf("back", "go back", "बैक", "पीछे जाओ") -> { s -> s.back() }
            low in setOf("home", "go home", "होम", "होम पर जाओ") -> { s -> s.home() }
            type.matches(text) -> { s -> s.type(type.find(text)!!.groupValues[1]) }
            tap.matches(text) -> { s -> s.tap(tap.find(text)!!.groupValues[1]) }
            tapHi.matches(text) -> { s -> s.tap(tapHi.find(text)!!.groupValues[1]) }
            else -> return null
        }
        return if (service == null) "Screen Control बंद है। 'screen settings' कहकर चालू करें।"
        else action(service)
    }
}
