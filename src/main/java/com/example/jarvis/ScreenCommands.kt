package com.example.jarvis

import android.content.Context
import android.content.Intent
import java.text.Normalizer

/** Returns a reply if the text is a screen command, otherwise null. */
object ScreenCommands {
    private val tap = Regex("^(?:tap|click|टैप|क्लिक)\\s+(?:on\\s+)?(.+)$", RegexOption.IGNORE_CASE)
    private val tapHi = Regex("^(.+?)\\s+(?:पर\\s+)?(?:टैप|क्लिक|दबाओ)(?:\\s+करो)?$")
    private val type = Regex("^(?:type|टाइप)\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val agent = Regex("^(?:agent|एजेंट)\\s+(.+)$", RegexOption.IGNORE_CASE)

    // "search X", "X search karo", "X ki jankari do", "X के बारे में जानकारी ढूंढो"
    private const val DO = "(?:karo|kar|karke|kar ke|करो|कर|करके|कर के)"
    private const val TELL = "(?:do|de|dedo|de do|batao|bata|dikhao|lao|chahiye|nikalo|" +
        "दो|दे|दे दो|बताओ|दिखाओ|लाओ|चाहिए|निकालो)"
    private const val FIND = "(?:dhundo|dhoondo|dundo|khojo|ढू[ंँ]ढ़?ो|खोजो)"
    private const val INFO = "(?:jankari|jaankari|information|info|जानकारी)"
    private const val SEARCH = "(?:search|सर्च)"
    private val searchFirst = Regex("^(?:$SEARCH|$FIND)\\s+(?:$DO\\s+|for\\s+)?(.+)$",
        RegexOption.IGNORE_CASE)
    private val searchLast = Regex("^(.+?)\\s+(?:(?:ki|ke|ka|की|के|का)\\s+)?" +
        "(?:(?:bare|baare|बारे)\\s+(?:me|mein|में)\\s+)?(?:(?:puri|poori|proper|sahi|पूरी|सही)\\s+)?" +
        "(?:$INFO(?:\\s+(?:$FIND|$TELL|$SEARCH\\s+$DO))?|$SEARCH(?:\\s+$DO)?|$FIND)(?:\\s+$TELL)?$",
        RegexOption.IGNORE_CASE)
    private val lead = Regex("^(?:(?:mujhe|muje|मुझे)\\s+)?(?:(?:chrome|google|क्रोम|गूगल)\\s+" +
        "(?:(?:me|mein|par|pe|में|पर)\\s+)?(?:(?:open|kholo|khol|kholkar|ओपन|खोलो|खोल|खोलकर)\\s+" +
        "(?:$DO\\s+)?(?:(?:aur|or|और)\\s+)?)?)?", RegexOption.IGNORE_CASE)
    private val otherApp = Regex("youtube|play ?store|amazon|flipkart|instagram|facebook|whatsapp|" +
        "telegram|spotify|\\bmaps?\\b|यूट्यूब|प्ले ?स्टोर|अमेज़?न|फ्लिपकार्ट|इंस्टाग्राम|फेसबुक|" +
        "व्हाट्सएप|टेलीग्राम|मैप", RegexOption.IGNORE_CASE)

    // "niche scroll karo", "scroll up please", "स्क्रीन नीचे स्क्रॉल करो"
    private val quickScroll = Regex("(?=.*(?:scroll|स्क्रॉल))(?:(?:scroll|स्क्रॉल|screen|स्क्रीन|page|पेज|" +
        "ko|को|down|up|डाउन|अप|niche|neeche|niche|नीचे|upar|uper|ऊपर|karo|kar|kare|करो|कर|करें|do|दो|" +
        "please|thoda|थोड़ा|aur|और)(?:\\s+|$))+")
    private val up = Regex("(?:^|\\s)(?:up|upar|uper|ऊपर|अप)(?:\\s|$)")

    fun query(text: String): String? {
        val body = text.replace(lead, "")
        val found = searchLast.find(body) ?: searchFirst.find(body) ?: return null
        return found.groupValues[1].trim().ifEmpty { null }
    }

    fun handle(context: Context, input: String): String? {
        val text = Normalizer.normalize(input, Normalizer.Form.NFC)
            .trim().trimEnd('.', '।', '!', '?')
        val low = text.lowercase()
        val yes = low in setOf("yes", "haan", "han", "हाँ", "हां")
        val no = low in setOf("no", "nahi", "cancel", "नहीं", "रद्द")

        if (low in setOf("stop", "ruko", "रुको", "बंद करो")) {
            if (Research.running) return Research.stop()
            if (Messenger.running) return Messenger.stop()
            if (Agent.running) return Agent.stop()
        }
        if (Messenger.waiting) {
            if (yes) return Messenger.confirm()
            if (no) return Messenger.stop()
        }
        if (Agent.running && Agent.waiting) {
            if (yes) return Agent.confirm()
            if (no) return Agent.stop()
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
            quickScroll.matches(low) -> { s -> s.scroll(!up.containsMatchIn(low)) }
            low in setOf("back", "go back", "बैक", "पीछे जाओ") -> { s -> s.back() }
            low in setOf("home", "go home", "होम", "होम पर जाओ") -> { s -> s.home() }
            type.matches(text) -> { s -> s.type(type.find(text)!!.groupValues[1]) }
            tap.matches(text) -> { s -> s.tap(tap.find(text)!!.groupValues[1]) }
            tapHi.matches(text) -> { s -> s.tap(tapHi.find(text)!!.groupValues[1]) }
            else -> {
                val q = query(text) ?: return null
                if (Agent.running) return "एक काम चल रहा है। रोकने के लिए 'रुको' कहें।"
                return if (otherApp.containsMatchIn(text)) Agent.start(context, text)
                else Research.start(context, q)
            }
        }
        return if (service == null) "Screen Control बंद है। 'screen settings' कहकर चालू करें।"
        else action(service)
    }
}
