package com.example.jarvis

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo as Node

/** Sends one WhatsApp message. Works on the tablet only: the WhatsApp screen never goes to AI. */
object Messenger {
    private const val APP = "com.whatsapp"
    @Volatile var running = false
    @Volatile var waiting = false
    @Volatile private var run = 0
    private val ui = Handler(Looper.getMainLooper())
    private var report: ((String) -> Unit)? = null
    private var contact = ""
    private var message = ""
    private var askedAt = 0L

    fun start(c: Context, name: String, text: String, done: (String) -> Unit): String {
        val s = ScreenControlService.instance
            ?: return "Screen Control बंद है। 'screen settings' कहकर चालू करें।"
        val allowed = s.getSharedPreferences(ScreenControlService.PREFS, Context.MODE_PRIVATE)
            .getStringSet(ScreenControlService.KEY, emptySet())!!
        if (APP !in allowed) return "'screen settings' में WhatsApp पर टिक करें।"
        if (running || Agent.running) return "एक काम चल रहा है। रोकने के लिए 'रुको' कहें।"
        val launch = c.packageManager.getLaunchIntentForPackage(APP) ?: return "WhatsApp नहीं मिला।"
        report = done
        message = text
        running = true
        waiting = false
        val id = ++run
        background(id) {
            s.startActivity(launch.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            prepare(s, name, id)
        }
        return "WhatsApp में '$name' को ढूँढ रहा हूँ।"
    }

    /** Called for "ruko" and for "nahi". Nothing is sent, and the typed draft is cleared. */
    fun stop(): String {
        val typed = waiting
        run++
        running = false
        waiting = false
        val s = ScreenControlService.instance
        if (typed && s != null) entry(s)?.let { if (text(it) == message) write(it, "") }
        return "ठीक है, message नहीं भेजा।"
    }

    fun confirm(): String {
        val s = ScreenControlService.instance ?: return stop()
        if (SystemClock.elapsedRealtime() - askedAt > 60_000) {
            stop()
            return "समय निकल गया, message नहीं भेजा। दोबारा बोलें।"
        }
        waiting = false
        val id = ++run
        background(id) { send(s, id) }
        return "भेज रहा हूँ।"
    }

    private fun background(id: Int, work: () -> Unit) {
        Thread {
            try {
                work()
            } catch (e: Exception) {
                if (id == run) finish("काम रुक गया: ${e.message}")
            }
        }.start()
    }

    private fun finish(msg: String) {
        running = false
        waiting = false
        tell(msg)
    }

    private fun tell(msg: String) {
        val out = report
        ui.post { out?.invoke(msg) }
    }

    private fun screen(s: ScreenControlService): List<Node> {
        val root = s.windows.mapNotNull { it.root }
            .firstOrNull { it.packageName?.toString() == APP } ?: return emptyList()
        val out = ArrayList<Node>()
        fun walk(n: Node) {
            out.add(n)
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it) }
        }
        walk(root)
        return out.filter { it.isVisibleToUser }
    }

    private fun name(n: Node) = (n.viewIdResourceName ?: "").substringAfter('/')
    private fun text(n: Node) = n.text?.toString()?.trim() ?: ""
    private fun plain(t: String) = t.lowercase().filter { it.isLetterOrDigit() || it.category.code[0] == 'M' }
    private fun entry(s: ScreenControlService) =
        screen(s).firstOrNull { it.isEditable && name(it) == "entry" }

    private fun write(n: Node, value: String): Boolean {
        val args = Bundle()
        args.putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        return n.performAction(Node.ACTION_SET_TEXT, args)
    }

    private fun press(n: Node): Boolean {
        var c: Node? = n
        while (c != null && !c.isClickable) c = c.parent
        return c?.performAction(Node.ACTION_CLICK) == true
    }

    /** Looks at the screen again and again until [find] gives something, for about 6 seconds. */
    private fun <T : Any> await(s: ScreenControlService, id: Int, find: (List<Node>) -> T?): T? {
        for (i in 1..20) {
            if (id != run) return null
            find(screen(s))?.let { return it }
            Thread.sleep(300)
        }
        return null
    }

    /** Names on screen that fit: exact ones if there are any, else the partial ones. */
    fun match(wanted: String, names: List<String>): List<String> {
        val w = plain(wanted)
        if (w.isEmpty()) return emptyList()
        val all = names.filter { plain(it).isNotEmpty() }.distinct()
        val exact = all.filter { plain(it) == w }
        if (exact.isNotEmpty()) return exact
        val part = all.filter { w in plain(it) }
        if (part.isNotEmpty()) return part
        val sound = Sk.skeleton(wanted) // "Prem" and "प्रेम" sound the same
        return if (sound.length < 2) emptyList() else all.filter { Sk.skeleton(it) == sound }
    }

    private fun prepare(s: ScreenControlService, wanted: String, id: Int) {
        val bar = await(s, id) { nodes ->
            nodes.firstOrNull { !it.isEditable && "search" in name(it) && name(it) != "search_icon" }
                ?: nodes.firstOrNull {
                    val t = (it.text ?: it.contentDescription)?.toString()?.trim() ?: ""
                    !it.isEditable && (t.equals("Search", true) || t.endsWith("or Search", true))
                }
        }
        if (id != run) return
        if (bar == null || !press(bar)) return finish("WhatsApp का Search नहीं मिला। (कदम 1)")
        val box = await(s, id) { n -> n.firstOrNull { it.isEditable && name(it) != "entry" } }
        if (id != run) return
        if (box == null || !write(box, wanted)) return finish("Search में नाम नहीं लिख पाया। (कदम 2)")
        Thread.sleep(1200)
        var choices = emptyList<String>()
        val row = await(s, id) { nodes ->
            val marked = nodes.filter { name(it).endsWith("row_contact_name") }
            val rows = marked.ifEmpty { nodes.filter { !it.isEditable && plain(text(it)) == plain(wanted) } }
            choices = match(wanted, rows.map { text(it) })
            rows.firstOrNull { text(it) == choices.firstOrNull() }
        }
        if (id != run) return
        if (row == null) return finish("WhatsApp में '$wanted' नाम नहीं मिला। (कदम 3)")
        if (choices.size > 1) return finish("एक से ज़्यादा नाम मिले: " +
            "${choices.take(5).joinToString()}। पूरा नाम लेकर दोबारा बोलें।")
        contact = choices.first()
        if (!press(row)) return finish("'$contact' की chat नहीं खुली। (कदम 4)")
        val field = await(s, id) { n ->
            n.firstOrNull { it.isEditable && name(it) == "entry" }
                ?.takeIf { title(n).let { t -> t == null || t == contact } }
        }
        if (id != run) return
        if (field == null) return finish("'$contact' की chat नहीं खुली। (कदम 5)")
        val hint = field.hintText?.toString()?.trim()
        val old = text(field)
        if (old.isNotEmpty() && old != hint)
            return finish("'$contact' की chat में पहले से कुछ लिखा है। उसे भेजकर या मिटाकर दोबारा बोलें।")
        if (!write(field, message)) return finish("Message नहीं लिख पाया। (कदम 6)")
        if (id != run) return
        askedAt = SystemClock.elapsedRealtime()
        waiting = true
        val check = if (title(screen(s)) == null) " पहले chat का नाम देख लें।" else ""
        tell("'$contact' को '$message' भेजूँ?$check 'हाँ' या 'नहीं' कहें।")
    }

    private fun title(nodes: List<Node>) =
        nodes.firstOrNull { name(it) == "conversation_contact_name" }?.let { text(it) }

    private fun send(s: ScreenControlService, id: Int) {
        val nodes = screen(s)
        val shown = title(nodes)
        val field = nodes.firstOrNull { it.isEditable && name(it) == "entry" }
        if (field == null || text(field) != message || (shown != null && shown != contact))
            return finish("Screen बदल गई है, इसलिए message नहीं भेजा।")
        val button = nodes.firstOrNull { name(it) == "send" }
            ?: nodes.firstOrNull { it.contentDescription?.toString().equals("Send", true) }
        if (button == null || !press(button)) return finish("Send बटन नहीं दबा। Message लिखा हुआ है।")
        val sent = await(s, id) { n ->
            n.firstOrNull { it.isEditable && name(it) == "entry" }?.takeIf { text(it) != message }
        }
        if (id != run) return
        finish(if (sent != null) "'$contact' को message भेज दिया।"
            else "Send दबाया है, पर पक्का नहीं कि message गया। एक बार देख लें।")
    }
}
