package com.example.jarvis

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date
import java.util.concurrent.ConcurrentHashMap

class RateLimit : Exception()

object Ai {
    class P(
        val id: String,
        val label: String,
        val gemini: Boolean,
        val url: String,
        val defModel: String
    )

    const val SLOTS = 10

    val all = listOf(
        P("gemini", "Gemini", true, "https://generativelanguage.googleapis.com/v1beta/models/", "gemini-flash-latest"),
        P("groq", "Groq", false, "https://api.groq.com/openai/v1/chat/completions", "openai/gpt-oss-120b")
    )

    private val cool = ConcurrentHashMap<String, Long>()
    private val hist = ArrayList<Pair<String, String>>()
    private val ui = Handler(Looper.getMainLooper())

    private fun prefs(c: Context) = c.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun get(c: Context, name: String): String = prefs(c).getString(name, "")?.trim() ?: ""

    fun put(c: Context, name: String, value: String) {
        prefs(c).edit().putString(name, value.trim()).apply()
    }

    fun key(c: Context, id: String): String = get(c, "key_$id")

    fun model(c: Context, id: String): String {
        // Groq shut llama-3.3 down in August 2026: ignore it if it is still saved in Settings.
        val m = get(c, "model_$id").let { if (it == "llama-3.3-70b-versatile") "" else it }
        return if (m.isEmpty()) all.firstOrNull { it.id == id }?.defModel ?: "" else m
    }

    fun save(c: Context, id: String, k: String, m: String) {
        put(c, "key_$id", k)
        put(c, "model_$id", m)
    }

    fun first(c: Context): String = prefs(c).getString("first", "gemini") ?: "gemini"

    fun setFirst(c: Context, id: String) {
        put(c, "first", id)
    }

    private fun extras(c: Context): List<P> = (1..SLOTS).mapNotNull { n ->
        val id = "x$n"
        val url = get(c, "url_$id")
        if (url.startsWith("https://") && model(c, id).isNotEmpty()) {
            P(id, get(c, "name_$id").ifEmpty { "API $n" }, false, url, "")
        } else {
            null
        }
    }

    /** Skips this AI for two minutes after it says its limit is used up. */
    fun limited(id: String) {
        cool[id] = System.currentTimeMillis() + 120000
    }

    /** AIs that have a key, best first, skipping those that just hit their limit. */
    fun order(c: Context, text: String): List<P> {
        val withKey = (all + extras(c)).filter { key(c, it.id).isNotEmpty() }
        val firstId = if (text.trim().split(" ").size <= 6) "groq" else first(c)
        val sorted = withKey.sortedBy { if (it.id == firstId) 0 else 1 }
        val now = System.currentTimeMillis()
        val ready = sorted.filter { (cool[it.id] ?: 0L) < now }
        return if (ready.isNotEmpty()) ready else sorted
    }

    fun ask(c: Context, text: String, hindi: Boolean, done: (String) -> Unit) {
        whatsapp(text)?.let { (name, message) ->
            remember(text, "WhatsApp message to $name: $message")
            done(Messenger.start(c.applicationContext, name, message, done))
            return
        }
        val list = order(c, text)
        if (list.isEmpty()) {
            done(if (hindi) "पहले Settings में कोई API key डालिए।" else "Please add an API key in Settings first.")
            return
        }
        val app = c.applicationContext
        val snap = ArrayList(hist)
        val canSearch = Research.problem(c) == null && !Agent.running
        Thread {
            val limited = ArrayList<String>()
            val errs = ArrayList<String>()
            var ans: String? = null
            for (p in list) {
                try {
                    ans = call(app, p, text, canSearch, snap)
                    break
                } catch (e: RateLimit) {
                    limited.add(p.id)
                    errs.add(p.label + ": limit (429)")
                } catch (e: Exception) {
                    errs.add(p.label + ": " + (e.message ?: "error"))
                }
            }
            val a = ans
            val out = when {
                a != null -> a
                limited.size == list.size ->
                    if (hindi) "अभी सभी AI की सीमा खत्म है, थोड़ी देर बाद कोशिश कीजिए।"
                    else "All AI limits are used up for now. Please try again later."
                else -> errs.take(3).joinToString("\n")
            }
            ui.post {
                val now = System.currentTimeMillis()
                limited.forEach { cool[it] = now + 120000 }
                val task = a?.let { doLine.find(it) }?.groupValues?.get(1)?.trim(' ', '"', '<', '>', '*')
                val query = a?.let { searchLine.find(it) }?.groupValues?.get(1)?.trim(' ', '"', '<', '>', '*')
                val msg = a?.let { msgLine.find(it) }?.let { it.groupValues[1].trim() to it.groupValues[2].trim() }
                    ?: task?.let { whatsapp(it) }
                if (msg != null) {
                    remember(text, "WhatsApp message to ${msg.first}: ${msg.second}")
                    done(Messenger.start(app, msg.first, msg.second, done))
                } else if (task != null) {
                    done(Agent.start(app, "$task (user said: $text)", done))
                } else if (query != null && canSearch) {
                    Research.start(app, query, text, done)
                } else {
                    if (a != null) remember(text, a)
                    done(out)
                }
            }
        }.start()
    }

    private const val SEND = "(?:send|bhejo|bhej|bhejdo|bhejna|भेजो|भेज|भेजना|सेंड)" +
        "(?:\\s+(?:karo|kro|kar|kardo|kar do|krdo|do|de|dena|करो|कर|कर दो|दो|देना))?"
    private const val MSG = "(?:message|massage|msg|mesej|मैसेज|मेसेज|संदेश)"
    private val app = Regex("\\b(?:on |in |via |using |through )?whats\\s?app\\b(?:\\s+(?:pe|par|per|me|mein|se))?(?=\\s|$)|" +
        "(?:व्हाट्सएप|व्हाट्सऐप|व्हाट्सअप|वाट्सएप|वॉट्सएप|वॉट्सऐप)(?:\\s+(?:पर|पे|में|से))?(?=\\s|$)",
        RegexOption.IGNORE_CASE)
    private val hindiMsg = Regex("^(.{1,40}?)\\s+(?:ko|को)\\s+(?:(?:ek|ak|एक)\\s+)?(.+?)\\s+" +
        "(?:(?:ka|का)\\s+)?(?:$MSG\\s+)?$SEND$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val englishMsg = Regex("^send\\s+(?:an?\\s+)?(?:$MSG\\s+)?(.+?)\\s+(?:$MSG\\s+)?to\\s+(.{1,40})$",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    /** "whatsapp pe X ko Y message send karo" as (X, Y), or null if it is anything else. */
    fun whatsapp(text: String): Pair<String, String>? {
        val t = text.trim().trimEnd('.', '।', '!')
        if (!app.containsMatchIn(t)) return null
        val rest = t.replaceFirst(app, " ").replace(Regex(" {2,}"), " ").trim()
        val pair = hindiMsg.find(rest)?.let { it.groupValues[1] to it.groupValues[2] }
            ?: englishMsg.find(rest)?.let { it.groupValues[2] to it.groupValues[1] } ?: return null
        val name = pair.first.trim(' ', '"', '\'', '“', '”')
        val message = pair.second.trim(' ', '"', '\'', '“', '”')
        // "send him a photo" or a bare "message bhejo" is not a text message we can write.
        val vague = Regex("(?:$MSG|photo|video|file|pdf|फोटो|वीडियो|image|document)(?:\\s.*)?", RegexOption.IGNORE_CASE)
        return if (name.isEmpty() || message.isEmpty() || vague.matches(message)) null else name to message
    }

    private val msgLine = Regex("^\\W*MSG:\\s*([^|\\n]+)\\|\\s*([\\s\\S]+)", RegexOption.IGNORE_CASE)
    private val doLine = Regex("^\\W*DO:\\s*(.+)", RegexOption.IGNORE_CASE)
    private val searchLine = Regex("^\\W*SEARCH:\\s*(.+)", RegexOption.IGNORE_CASE)

    /** Keeps the last few turns so follow-up questions make sense. Call on the main thread. */
    fun remember(question: String, answer: String) {
        hist.add(Pair(question, answer))
        if (hist.size > 3) hist.removeAt(0)
    }

    private fun prompt(canSearch: Boolean) =
        "You are Jarvis, a friendly and accurate voice assistant. Today is ${Date()}. " +
            "Questions may be indirect, twisted, misspelled, or mix Hindi, Marathi and English. " +
            "First work out what the user really wants, using the earlier turns for words like " +
            "'it' or 'that one', then answer exactly that. Check arithmetic, riddles and trick " +
            "questions step by step silently, and point out a wrong assumption in the question. " +
            "If the meaning is truly unclear, ask one short question. Never invent facts. " +
            (if (canSearch) "If a correct answer needs fresh or exact outside facts (prices, " +
                "weather, news, dates, exams, scores, who holds a post, products, laws, places) " +
                "or you are not sure, do not answer: reply with only one line, " +
                "SEARCH: followed by a clear standalone Google query. "
            else "If you are not sure or it needs fresh facts, say so. ") +
            "You CAN operate this Android tablet and its apps. If the user wants something done on " +
            "the device (open, close, play, tap, type, scroll, new tab, change or find something " +
            "inside an app), never refuse and never say it is done: reply with only one line, " +
            "DO: followed by the complete task in clear English, keeping names and text to type " +
            "exactly as given. Use DO only for what the user asks now. " +
            "But to send a WhatsApp text message, reply with only MSG: contact name | message. " +
            "Example: 'whatsapp pe prem bro ko hi message send karo' gives MSG: prem bro | hi. " +
            "Keep the contact name and the message exactly as the user gave them, and ask only if " +
            "the contact or the message is really missing. The user confirms before it is sent. " +
            "Otherwise reply in the language the user speaks (Hindi in Devanagari script, or " +
            "English), in at most 5 short sentences. Plain text only: no markdown, no lists, no emojis."

    private fun part(role: String, t: String): JSONObject =
        JSONObject().put("role", role)
            .put("parts", JSONArray().put(JSONObject().put("text", t)))

    private fun chat(role: String, t: String): JSONObject =
        JSONObject().put("role", role).put("content", t)

    private fun apiMsg(txt: String): String = try {
        JSONObject(txt).optJSONObject("error")?.optString("message", "")?.take(100) ?: ""
    } catch (e: Exception) {
        ""
    }

    private fun call(
        c: Context, p: P, text: String, canSearch: Boolean, h: List<Pair<String, String>>
    ): String {
        val m = model(c, p.id)
        val models = if (p.gemini) listOf(m, "gemini-flash-lite-latest").distinct() else listOf(m)
        var last: Exception = Exception("no model")
        for (md in models) {
            try {
                return callOne(c, p, md, text, canSearch, h)
            } catch (e: RateLimit) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        throw last
    }

    private fun callOne(
        c: Context, p: P, m: String, text: String, canSearch: Boolean, h: List<Pair<String, String>>
    ): String {
        val k = key(c, p.id)
        val sys = prompt(canSearch)
        val body = JSONObject()
        val url: String
        if (p.gemini) {
            url = p.url + m + ":generateContent"
            val contents = JSONArray()
            for (pair in h) {
                contents.put(part("user", pair.first))
                contents.put(part("model", pair.second))
            }
            contents.put(part("user", text))
            body.put("contents", contents)
            body.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys)))
            )
            body.put("generationConfig", JSONObject().put("maxOutputTokens", 2048))
        } else {
            url = p.url
            val msgs = JSONArray()
            msgs.put(chat("system", sys))
            for (pair in h) {
                msgs.put(chat("user", pair.first))
                msgs.put(chat("assistant", pair.second))
            }
            msgs.put(chat("user", text))
            body.put("model", m)
            body.put("messages", msgs)
            body.put("max_tokens", 1500)
        }
        val con = URL(url).openConnection() as HttpURLConnection
        try {
            con.requestMethod = "POST"
            con.connectTimeout = 10000
            con.readTimeout = 25000
            con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json")
            con.setRequestProperty("User-Agent", "JarvisApp/1.0")
            if (p.gemini) {
                con.setRequestProperty("x-goog-api-key", k)
            } else {
                con.setRequestProperty("Authorization", "Bearer $k")
            }
            con.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = con.responseCode
            if (code == 429) throw RateLimit()
            val stream = if (code in 200..299) con.inputStream else con.errorStream
            val txt = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val detail = apiMsg(txt)
                throw Exception("$code" + (if (detail.isNotEmpty()) " ($detail)" else ""))
            }
            return parse(p, txt)
        } finally {
            con.disconnect()
        }
    }

    private fun parse(p: P, txt: String): String {
        val j = JSONObject(txt)
        val out: String
        if (p.gemini) {
            val parts = j.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            val sb = StringBuilder()
            for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
            out = sb.toString()
        } else {
            val msg = j.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
            out = if (msg.isNull("content")) "" else msg.getString("content")
        }
        val r = out.trim()
        if (r.isEmpty()) throw Exception("empty answer")
        return r
    }
}
