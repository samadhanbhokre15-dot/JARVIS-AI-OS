package com.example.jarvis

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class RateLimit : Exception()

object Ai {
    class P(
        val id: String,
        val label: String,
        val gemini: Boolean,
        val url: String,
        val defModel: String
    )

    val all = listOf(
        P("gemini", "Gemini", true, "https://generativelanguage.googleapis.com/v1beta/models/", "gemini-flash-latest"),
        P("groq", "Groq", false, "https://api.groq.com/openai/v1/chat/completions", "llama-3.3-70b-versatile")
    )

    private val cool = HashMap<String, Long>()
    private val cache = LinkedHashMap<String, String>()
    private val hist = ArrayList<Pair<String, String>>()
    private val ui = Handler(Looper.getMainLooper())

    private fun prefs(c: Context) = c.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun key(c: Context, id: String): String = prefs(c).getString("key_$id", "")?.trim() ?: ""

    fun model(c: Context, id: String): String {
        val m = prefs(c).getString("model_$id", "")?.trim() ?: ""
        return if (m.isEmpty()) all.first { it.id == id }.defModel else m
    }

    fun save(c: Context, id: String, k: String, m: String) {
        prefs(c).edit().putString("key_$id", k.trim()).putString("model_$id", m.trim()).apply()
    }

    fun first(c: Context): String = prefs(c).getString("first", "gemini") ?: "gemini"

    fun setFirst(c: Context, id: String) {
        prefs(c).edit().putString("first", id).apply()
    }

    private fun order(c: Context, text: String): List<P> {
        val withKey = all.filter { key(c, it.id).isNotEmpty() }
        val firstId = if (text.trim().split(" ").size <= 6) "groq" else first(c)
        val sorted = withKey.sortedBy { if (it.id == firstId) 0 else 1 }
        val now = System.currentTimeMillis()
        val ready = sorted.filter { (cool[it.id] ?: 0L) < now }
        return if (ready.isNotEmpty()) ready else sorted
    }

    fun ask(c: Context, text: String, hindi: Boolean, done: (String) -> Unit) {
        val q = text.trim().lowercase()
        val hit = cache[q]
        if (hit != null) {
            done(hit)
            return
        }
        val list = order(c, text)
        if (list.isEmpty()) {
            done(if (hindi) "पहले सेटिंग में कोई API key डालिए।" else "Please add an API key in settings first.")
            return
        }
        val app = c.applicationContext
        val snap = ArrayList(hist)
        Thread {
            val limited = ArrayList<String>()
            var err = ""
            var ans: String? = null
            for (p in list) {
                try {
                    ans = call(app, p, text, hindi, snap)
                    break
                } catch (e: RateLimit) {
                    limited.add(p.id)
                } catch (e: Exception) {
                    err = p.label + ": " + (e.message ?: "error")
                }
            }
            val a = ans
            val out = when {
                a != null -> a
                limited.size == list.size ->
                    if (hindi) "अभी सभी AI की सीमा खत्म है, थोड़ी देर बाद कोशिश कीजिए।"
                    else "All AI limits are used up for now. Please try again later."
                else -> err
            }
            ui.post {
                val now = System.currentTimeMillis()
                limited.forEach { cool[it] = now + 120000 }
                if (a != null) {
                    cache[q] = a
                    if (cache.size > 30) cache.remove(cache.keys.first())
                    hist.add(Pair(text, a))
                    if (hist.size > 3) hist.removeAt(0)
                }
                done(out)
            }
        }.start()
    }

    private fun part(role: String, t: String): JSONObject =
        JSONObject().put("role", role)
            .put("parts", JSONArray().put(JSONObject().put("text", t)))

    private fun chat(role: String, t: String): JSONObject =
        JSONObject().put("role", role).put("content", t)

    private fun call(
        c: Context, p: P, text: String, hindi: Boolean, h: List<Pair<String, String>>
    ): String {
        val k = key(c, p.id)
        val m = model(c, p.id)
        val sys = "You are Jarvis, a friendly voice assistant. Reply in the same language " +
            "the user speaks (Hindi in Devanagari script, or English). Keep the answer to " +
            "at most 3 short sentences. Plain text only: no markdown, no lists, no emojis."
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
            body.put("generationConfig", JSONObject().put("maxOutputTokens", 800))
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
            body.put("max_tokens", 300)
        }
        val con = URL(url).openConnection() as HttpURLConnection
        try {
            con.requestMethod = "POST"
            con.connectTimeout = 15000
            con.readTimeout = 30000
            con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json")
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
                throw Exception(
                    if (hindi) "त्रुटि $code: key या model का नाम जाँचिए"
                    else "error $code: check the key or model name"
                )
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
            out = j.getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content")
        }
        val r = out.trim()
        if (r.isEmpty()) throw Exception("empty answer")
        return r
    }
}
